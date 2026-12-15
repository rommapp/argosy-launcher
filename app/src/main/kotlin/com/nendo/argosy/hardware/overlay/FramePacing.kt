package com.nendo.argosy.hardware.overlay

import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.roundToLong

data class FrameBar(val frameNs: Long, val onTarget: Boolean)

/**
 * The last frames a game presented. [targetNs] is the frame time the game is pacing to: each frame
 * snapped to whole refresh intervals, the most common one winning. [fps] counts the frames of the
 * last second.
 */
data class FramePacingWindow(
    val bars: List<FrameBar> = emptyList(),
    val targetNs: Long? = null,
    val fps: Int? = null
)

object FramePacing {
    const val WINDOW_FRAMES = 90
    private const val NS_PER_SECOND = 1_000_000_000L
    private const val FALLBACK_REFRESH_NS = 16_666_667L

    fun analyze(presentTimesNs: List<Long>, refreshPeriodNs: Long?): FramePacingWindow {
        val intervals = presentTimesNs.zipWithNext { a, b -> b - a }.filter { it > 0 }.takeLast(WINDOW_FRAMES)
        if (intervals.isEmpty()) return FramePacingWindow()
        val refresh = refreshPeriodNs?.takeIf { it > 0 } ?: FALLBACK_REFRESH_NS
        val targetIntervals = intervals
            .groupingBy { max(1L, (it.toDouble() / refresh).roundToLong()) }
            .eachCount()
            .maxWith(compareBy<Map.Entry<Long, Int>> { it.value }.thenByDescending { it.key })
            .key
        val target = targetIntervals * refresh
        val slack = refresh / 2
        return FramePacingWindow(
            bars = intervals.map { FrameBar(it, it <= target + slack) },
            targetNs = target,
            fps = fpsOverLastSecond(presentTimesNs)
        )
    }

    private fun fpsOverLastSecond(presentTimesNs: List<Long>): Int? {
        val last = presentTimesNs.lastOrNull() ?: return null
        val recent = presentTimesNs.filter { last - it < NS_PER_SECOND }
        if (recent.size < 2) return null
        val span = recent.last() - recent.first()
        if (span <= 0) return null
        return ((recent.size - 1) * NS_PER_SECOND.toDouble() / span).roundToInt()
    }
}
