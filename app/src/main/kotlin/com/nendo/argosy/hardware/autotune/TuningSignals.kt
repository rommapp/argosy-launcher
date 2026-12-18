package com.nendo.argosy.hardware.autotune

import kotlin.math.roundToInt

/**
 * One CPU's cumulative jiffies from /proc/stat. [total] sums user through steal; [busy] is
 * [total] minus idle and iowait.
 */
data class CpuJiffies(val busy: Long, val total: Long)

object ProcStat {
    private val CPU_LINE = Regex("^cpu(\\d+)\\s+(.*)$")
    private const val IDLE = 3
    private const val IOWAIT = 4
    private const val COUNTED_FIELDS = 8
    private const val MIN_FIELDS = 4

    fun parse(lines: List<String>): Map<Int, CpuJiffies> =
        lines.mapNotNull { line ->
            val match = CPU_LINE.matchEntire(line.trim()) ?: return@mapNotNull null
            val cpu = match.groupValues[1].toIntOrNull() ?: return@mapNotNull null
            val fields = match.groupValues[2].split(WHITESPACE).map { it.toLongOrNull() ?: return@mapNotNull null }
            if (fields.size < MIN_FIELDS) return@mapNotNull null
            val counted = fields.take(COUNTED_FIELDS)
            val total = counted.sum()
            val idle = counted[IDLE] + (counted.getOrNull(IOWAIT) ?: 0L)
            cpu to CpuJiffies(busy = total - idle, total = total)
        }.toMap()

    /**
     * Busy percent (0-100) per group in [cpuGroups] order between two samples. A group reads as
     * its busiest CPU; null when none of its CPUs has data in both samples with elapsed jiffies.
     */
    fun groupBusyPercent(
        previous: Map<Int, CpuJiffies>,
        current: Map<Int, CpuJiffies>,
        cpuGroups: List<List<Int>>
    ): List<Int?> = cpuGroups.map { cpus ->
        cpus.mapNotNull { cpu -> cpuBusyPercent(previous[cpu], current[cpu]) }.maxOrNull()
    }

    private fun cpuBusyPercent(previous: CpuJiffies?, current: CpuJiffies?): Int? {
        if (previous == null || current == null) return null
        val elapsed = current.total - previous.total
        val busy = current.busy - previous.busy
        if (elapsed <= 0 || busy < 0) return null
        return (busy * 100.0 / elapsed).roundToInt().coerceIn(0, 100)
    }
}

data class FrameLatency(val refreshPeriodNs: Long?, val presentTimesNs: List<Long>)

object SurfaceFlingerLatency {
    private const val PENDING = Long.MAX_VALUE
    private const val NS_PER_SECOND = 1_000_000_000.0

    fun parse(lines: List<String>): FrameLatency {
        val rows = lines.map { it.trim() }.filter { it.isNotEmpty() }
        val refresh = rows.firstOrNull()
            ?.split(WHITESPACE)
            ?.singleOrNull()
            ?.toLongOrNull()
            ?.takeIf { it > 0 }
        val presents = rows.mapNotNull { row ->
            val fields = row.split(WHITESPACE)
            if (fields.size < 3) return@mapNotNull null
            val timestamps = fields.take(3).map { it.toLongOrNull() ?: return@mapNotNull null }
            timestamps[1].takeIf { it != 0L && it != PENDING }
        }
        return FrameLatency(refresh, presents.sorted())
    }

    /**
     * Frames per second across [presentTimesNs] as (frames - 1) over the span between the first
     * and last present; null under two frames or with no elapsed time.
     */
    fun fps(presentTimesNs: List<Long>): Double? {
        if (presentTimesNs.size < 2) return null
        val span = presentTimesNs.max() - presentTimesNs.min()
        if (span <= 0) return null
        return (presentTimesNs.size - 1) / (span / NS_PER_SECOND)
    }
}

object GameLayer {
    private val SURFACE_VIEW = Regex("^SurfaceView\\[([^\\]]+)\\](?:@\\d+)?(\\(BLAST\\))?#(\\d+)$")
    private val REQUESTED_STATE = Regex("^RequestedLayerState\\{(.+?#\\d+)(?:\\s.*)?\\}$")
    private val WINDOW = Regex("^([^\\s\\[\\]{}]+/[^\\s#\\[\\]{}]+)#(\\d+)$")
    private val NAMED = Regex("^([^\\s/#\\[\\]{}]+)#(\\d+)$")

    /**
     * The full name of the game's layer in `dumpsys SurfaceFlinger --list` output whose window
     * satisfies [windowMatches]: the first candidate [drawsFrames] accepts, else the first
     * candidate, else null. Candidates are layers whose bare name [windowMatches] accepts, highest
     * id first, then the window's SurfaceView layers, (BLAST) before plain
     * and then the highest id, followed by the window's own layers, highest id first. Lines in the
     * `RequestedLayerState{...}`
     * form some builds print are read as the layer name they wrap.
     */
    fun resolve(
        listLines: List<String>,
        drawsFrames: (String) -> Boolean = { true },
        windowMatches: (String) -> Boolean
    ): String? {
        val names = listLines.map { line ->
            val trimmed = line.trim()
            REQUESTED_STATE.matchEntire(trimmed)?.groupValues?.get(1) ?: trimmed
        }
        val surfaceViews = names.mapNotNull { name ->
            val match = SURFACE_VIEW.matchEntire(name) ?: return@mapNotNull null
            if (!windowMatches(match.groupValues[1])) return@mapNotNull null
            val id = match.groupValues[3].toLongOrNull() ?: return@mapNotNull null
            Candidate(name, match.groupValues[2].isNotEmpty(), id)
        }.sortedWith(compareByDescending<Candidate> { it.blast }.thenByDescending { it.id })
        val windows = names.mapNotNull { name ->
            val match = WINDOW.matchEntire(name) ?: return@mapNotNull null
            if (!windowMatches(match.groupValues[1])) return@mapNotNull null
            val id = match.groupValues[2].toLongOrNull() ?: return@mapNotNull null
            Candidate(name, blast = false, id)
        }.sortedByDescending { it.id }
        val named = names.mapNotNull { name ->
            val match = NAMED.matchEntire(name) ?: return@mapNotNull null
            if (!windowMatches(match.groupValues[1])) return@mapNotNull null
            val id = match.groupValues[2].toLongOrNull() ?: return@mapNotNull null
            Candidate(name, blast = false, id)
        }.sortedByDescending { it.id }
        val candidates = (named + surfaceViews + windows).map { it.name }
        return candidates.firstOrNull(drawsFrames) ?: candidates.firstOrNull()
    }

    private data class Candidate(val name: String, val blast: Boolean, val id: Long)
}

private val WHITESPACE = Regex("\\s+")
