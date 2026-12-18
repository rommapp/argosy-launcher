package com.nendo.argosy.hardware.autotune

import android.content.Context
import com.nendo.argosy.util.RootShell

/**
 * One probe tick. [cpuCurKhz] follows the probed CPU groups' order; [presentTimesNs] holds only the
 * frames presented since the previous tick's latency clear.
 */
data class TuningSnapshot(
    val cpuJiffies: Map<Int, CpuJiffies>,
    val gpuBusyPercent: Int?,
    val cpuCurKhz: List<Int?>,
    val gpuHz: Long?,
    val presentTimesNs: List<Long>,
    val refreshPeriodNs: Long?
) {
    val fps: Double? get() = SurfaceFlingerLatency.fps(presentTimesNs)
}

object TuningProbeScript {
    private const val MARKER = "@@probe:"
    private const val STAT = "stat"
    private const val GPU_BUSY = "gpu_busy"
    private const val CPU_FREQ = "cpu_freq:"
    private const val GPU_CLK = "gpu_clk"
    private const val LATENCY = "latency"
    private const val KGSL_DIR = "/sys/class/kgsl/kgsl-3d0"
    private const val CPUFREQ_DIR = "/sys/devices/system/cpu/cpufreq"
    private val FIRST_NUMBER = Regex("\\d+")

    /**
     * The probe script for [cpuGroups] (cpufreq policy N is the group's lowest CPU). The latency
     * section reads [layer] and then clears its history; it is omitted when [layer] is null.
     */
    fun build(cpuGroups: List<List<Int>>, layer: String?): String = buildList {
        section(STAT, "grep '^cpu[0-9]' /proc/stat 2>/dev/null")
        section(GPU_BUSY, "cat $KGSL_DIR/gpu_busy_percentage 2>/dev/null")
        cpuGroups.mapNotNull { it.minOrNull() }.forEach { policy ->
            section("$CPU_FREQ$policy", "cat $CPUFREQ_DIR/policy$policy/scaling_cur_freq 2>/dev/null")
        }
        section(GPU_CLK, "cat $KGSL_DIR/gpuclk 2>/dev/null")
        if (layer != null) {
            val quoted = RootShell.quote(layer)
            section(LATENCY, "dumpsys SurfaceFlinger --latency $quoted 2>/dev/null")
            add("dumpsys SurfaceFlinger --latency-clear $quoted >/dev/null 2>&1")
        }
    }.joinToString("\n")

    fun parse(lines: List<String>, cpuGroups: List<List<Int>>): TuningSnapshot {
        val sections = split(lines)
        val latency = sections[LATENCY]?.let { SurfaceFlingerLatency.parse(it) }
        return TuningSnapshot(
            cpuJiffies = sections[STAT]?.let { ProcStat.parse(it) }.orEmpty(),
            gpuBusyPercent = sections[GPU_BUSY]?.firstNumber()?.toIntOrNull(),
            cpuCurKhz = cpuGroups.map { cpus ->
                cpus.minOrNull()?.let { sections["$CPU_FREQ$it"] }?.firstNumber()?.toIntOrNull()
            },
            gpuHz = sections[GPU_CLK]?.firstNumber()?.toLongOrNull(),
            presentTimesNs = latency?.presentTimesNs.orEmpty(),
            refreshPeriodNs = latency?.refreshPeriodNs
        )
    }

    private fun MutableList<String>.section(name: String, command: String) {
        add("echo '$MARKER$name'")
        add(command)
    }

    private fun split(lines: List<String>): Map<String, List<String>> {
        val sections = mutableMapOf<String, MutableList<String>>()
        var current: MutableList<String>? = null
        lines.forEach { line ->
            val trimmed = line.trim()
            if (trimmed.startsWith(MARKER)) {
                current = mutableListOf<String>().also { sections[trimmed.removePrefix(MARKER)] = it }
            } else {
                current?.add(line)
            }
        }
        return sections
    }

    private fun List<String>.firstNumber(): String? =
        firstOrNull { it.isNotBlank() }?.let { FIRST_NUMBER.find(it)?.value }
}

/**
 * The reads Auto takes each tick. Every call blocks; callers run it off main.
 */
interface TuningSampler {
    fun sample(layer: String?): TuningSnapshot?

    fun resolveLayer(windowMatches: (String) -> Boolean): String?
}

class TuningProbe(private val context: Context, private val cpuGroups: List<List<Int>>) : TuningSampler {

    override fun sample(layer: String?): TuningSnapshot? =
        RootShell.run(context, TuningProbeScript.build(cpuGroups, layer))
            ?.let { TuningProbeScript.parse(it.output, cpuGroups) }

    override fun resolveLayer(windowMatches: (String) -> Boolean): String? = findGameLayer(context, windowMatches)
}

/**
 * The game's SurfaceFlinger layer by [GameLayer.resolve], preferring one with presented frames.
 * Reads through root and blocks; null without root or a matching layer.
 */
fun findGameLayer(context: Context, windowMatches: (String) -> Boolean): String? {
    val list = RootShell.run(context, "dumpsys SurfaceFlinger --list") ?: return null
    return GameLayer.resolve(
        list.output,
        drawsFrames = { layer -> presentsFrames(context, layer) },
        windowMatches = windowMatches
    )
}

private const val MIN_PRESENTED_FRAMES = 2

private fun presentsFrames(context: Context, layer: String): Boolean =
    RootShell.run(context, "dumpsys SurfaceFlinger --latency ${RootShell.quote(layer)}")
        ?.let { SurfaceFlingerLatency.parse(it.output).presentTimesNs.size >= MIN_PRESENTED_FRAMES } == true
