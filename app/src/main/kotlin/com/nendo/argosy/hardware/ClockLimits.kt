package com.nendo.argosy.hardware

import com.nendo.argosy.data.model.PerformanceProfile
import java.io.File

data class ClockLimits(val cpuMaxKhz: List<Int>, val gpuMaxHz: Int)

val PerformanceProfile.limits: ClockLimits get() = ClockLimits(cpuMaxKhz, gpuMaxHz)

/**
 * The index of the highest step in [ascending] at or below [value], or 0 when every step is above it.
 */
fun stepIndexAtOrBelow(ascending: List<Int>, value: Int): Int =
    ascending.indexOfLast { it <= value }.coerceAtLeast(0)

/**
 * The steps each limit can sit on, ascending. [cpuGroups] holds one entry per cpufreq policy with
 * the cores it covers.
 */
data class ClockSteps(val cpuGroups: List<CpuGroupSteps>, val gpuHz: List<Int>)

data class CpuGroupSteps(val cpus: List<Int>, val stepsKhz: List<Int>)

internal sealed interface CpuCeilingRoute {
    data class CoolingDevices(val statePaths: List<String>) : CpuCeilingRoute
    data class MsmPerformance(val path: String) : CpuCeilingRoute
}

internal object GpuCeiling {
    fun commands(gpuDir: String, hz: Int): List<String> =
        listOf("echo $hz > $gpuDir/devfreq/max_freq", "echo $hz > $gpuDir/max_gpuclk")
}

internal const val UNLIMITED_KHZ = 4_294_967_295L

internal class ClockLimitWriter(
    private val root: File,
    val tables: QualcommClockTables,
    val cpusByPolicy: List<List<Int>>,
    val cpuRoute: CpuCeilingRoute
) {
    val stock = ClockLimits(tables.policies.map { it.maxKhz }, tables.gpuHz.last())

    val steps = ClockSteps(
        cpuGroups = tables.policies.mapIndexed { i, policy -> CpuGroupSteps(cpusByPolicy[i], policy.frequenciesKhz) },
        gpuHz = tables.gpuHz
    )

    fun commands(limits: ClockLimits): List<String> {
        require(limits.cpuMaxKhz.size == tables.policies.size) {
            "expected ${tables.policies.size} CPU ceilings, got ${limits.cpuMaxKhz.size}"
        }
        val cpu = when (cpuRoute) {
            is CpuCeilingRoute.CoolingDevices -> tables.policies.mapIndexed { i, policy ->
                "echo ${stepsBelowTop(policy.frequenciesKhz, limits.cpuMaxKhz[i])} > ${cpuRoute.statePaths[i]}"
            }
            is CpuCeilingRoute.MsmPerformance -> {
                val entries = tables.policies.flatMapIndexed { i, policy ->
                    val cap = limits.cpuMaxKhz[i]
                    val value = if (cap >= policy.maxKhz) UNLIMITED_KHZ else snapDown(policy.frequenciesKhz, cap).toLong()
                    cpusByPolicy[i].map { cpu -> "$cpu:$value" }
                }
                listOf("echo ${entries.joinToString(" ")} > ${cpuRoute.path}")
            }
        }
        return cpu + GpuCeiling.commands(File(root, GPU).path, snapDown(tables.gpuHz, limits.gpuMaxHz))
    }

    fun apply(limits: ClockLimits, execute: (String) -> Result<*>): Boolean =
        commands(limits).map { execute(it).isSuccess }.all { it }

    fun clear(execute: (String) -> Result<*>): Boolean = apply(stock, execute)

    companion object {
        private const val GPU = "sys/class/kgsl/kgsl-3d0"
        private const val CPUFREQ = "sys/devices/system/cpu/cpufreq"
        private const val THERMAL = "sys/class/thermal"
        private const val MSM_CPU_MAX = "sys/module/msm_performance/parameters/cpu_max_freq"
        private val CPUFREQ_COOLING = Regex("cpufreq-cpu(\\d+)")

        fun detect(root: File): ClockLimitWriter? {
            val tables = RootedQualcommPerformance.readTables(root) ?: return null
            val route = coolingDevices(root, tables) ?: msmPerformance(root) ?: return null
            return ClockLimitWriter(root, tables, relatedCpus(root, tables), route)
        }

        internal fun stepsBelowTop(steps: List<Int>, capKhz: Int): Int =
            steps.lastIndex - stepIndexAtOrBelow(steps, capKhz)

        internal fun snapDown(ascending: List<Int>, cap: Int): Int =
            ascending[stepIndexAtOrBelow(ascending, cap)]

        private fun coolingDevices(root: File, tables: QualcommClockTables): CpuCeilingRoute.CoolingDevices? {
            val byCpu = File(root, THERMAL)
                .listFiles { file -> file.name.startsWith("cooling_device") }
                .orEmpty()
                .mapNotNull { dir ->
                    val type = readText(File(dir, "type")) ?: return@mapNotNull null
                    CPUFREQ_COOLING.matchEntire(type)?.groupValues?.get(1)?.toIntOrNull()?.let { it to dir }
                }
                .toMap()
            val paths = tables.policies.map { policy ->
                val dir = byCpu[policy.id] ?: return null
                val maxState = readText(File(dir, "max_state"))?.toIntOrNull() ?: return null
                if (maxState != policy.frequenciesKhz.lastIndex) return null
                File(dir, "cur_state").path
            }
            return CpuCeilingRoute.CoolingDevices(paths)
        }

        private fun msmPerformance(root: File): CpuCeilingRoute.MsmPerformance? {
            val file = File(root, MSM_CPU_MAX)
            return if (file.exists()) CpuCeilingRoute.MsmPerformance(file.path) else null
        }

        private fun relatedCpus(root: File, tables: QualcommClockTables): List<List<Int>> =
            tables.policies.map { policy ->
                readText(File(root, "$CPUFREQ/policy${policy.id}/related_cpus"))
                    ?.split(Regex("\\s+"))
                    ?.mapNotNull { it.toIntOrNull() }
                    ?.takeIf { it.isNotEmpty() }
                    ?: listOf(policy.id)
            }

        private fun readText(file: File): String? =
            runCatching { file.readText().trim() }.getOrNull()?.takeIf { it.isNotEmpty() }
    }
}
