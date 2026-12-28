package com.nendo.argosy.ui.notification.milestones

import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import kotlin.math.max
import kotlin.math.min

private val Tokens = ComponentDefaults.Milestone

private const val LAND_MS = 280
private const val LAND_FADE_MS = 120
private const val LEAVE_MS = 200
private const val OVERLAP_ROOM = 0.4f
private const val PILE_DEPTH = 3
private const val PILE_SCALE_STEP = 0.05f
private const val PILE_LEAVE_SCALE = 0.12f
private const val PILE_WAITING_FADE = 0.5f

internal interface MilestoneMotion {
    fun alpha(index: Int, elapsedMs: Float): Float
    fun shift(index: Int, elapsedMs: Float): Float
    fun scale(index: Int, elapsedMs: Float): Float = 1f
    fun drawingAlpha(index: Int, elapsedMs: Float): Float = 1f
    fun slotWidth(elapsedMs: Float): Float
    fun barLeft(elapsedMs: Float): Float

    /**
     * How long the icon at [index] has been lighting up, or null once it is simply lit.
     */
    fun litForMs(index: Int, elapsedMs: Float): Float?
    fun drawOrder(index: Int): Float
}

internal class DealtRow(
    private val timeline: MilestoneTimeline,
    private val behind: Int,
    private val pitch: Int,
    private val isStill: Boolean
) : MilestoneMotion {
    private val landsAtOnce = isStill || !timeline.namesFirst

    private fun landed(index: Int, elapsedMs: Float): Float = when {
        index == 0 || !timeline.namesFirst -> 1f
        isStill -> if (elapsedMs >= timeline.starts[index]) 1f else 0f
        else -> Motion.emphasizedDecelerate.transform(progress(elapsedMs, timeline.starts[index], LAND_MS))
    }

    private fun landedAfter(index: Int, elapsedMs: Float): Float =
        (index + 1 until timeline.icons).fold(0f) { sum, later -> sum + landed(later, elapsedMs) }

    override fun alpha(index: Int, elapsedMs: Float): Float {
        val arrived = if (index == 0 || landsAtOnce) {
            landed(index, elapsedMs)
        } else {
            progress(elapsedMs, timeline.starts[index], LAND_FADE_MS)
        }
        return arrived * (1f - (landedAfter(index, elapsedMs) - behind).coerceIn(0f, 1f))
    }

    override fun shift(index: Int, elapsedMs: Float): Float =
        pitch * min(behind + OVERLAP_ROOM, landedAfter(index, elapsedMs)) -
            Tokens.noticeArriveDp * (1f - landed(index, elapsedMs))

    override fun slotWidth(elapsedMs: Float): Float =
        Tokens.noticeMedalDp + pitch * min(behind.toFloat(), landedAfter(0, elapsedMs))

    override fun barLeft(elapsedMs: Float): Float = (1f - elapsedMs / timeline.totalMs).coerceIn(0f, 1f)

    override fun litForMs(index: Int, elapsedMs: Float): Float? =
        if (landsAtOnce) null else elapsedMs - timeline.starts[index]

    override fun drawOrder(index: Int): Float = index.toFloat()
}

internal class NamedPile(
    private val timeline: MilestoneTimeline,
    private val isStill: Boolean
) : MilestoneMotion {
    private fun turn(elapsedMs: Float): Int = timeline.starts.indexOfLast { elapsedMs >= it }.coerceAtLeast(0)

    private fun front(elapsedMs: Float): Float {
        val turn = turn(elapsedMs)
        if (turn == 0 || isStill) return turn.toFloat()
        return turn - 1 + Motion.standardEase.transform(progress(elapsedMs, timeline.starts[turn], LAND_MS))
    }

    private fun depth(index: Int, elapsedMs: Float): Float = max(0f, index - front(elapsedMs))

    private fun gone(index: Int, elapsedMs: Float): Float {
        val turn = turn(elapsedMs)
        return when {
            index >= turn -> 0f
            turn - index > 1 || isStill -> 1f
            else -> progress(elapsedMs, timeline.starts[turn], LEAVE_MS)
        }
    }

    override fun alpha(index: Int, elapsedMs: Float): Float {
        val gone = gone(index, elapsedMs)
        if (gone > 0f) return 1f - gone
        return (PILE_DEPTH + 1 - depth(index, elapsedMs)).coerceIn(0f, 1f)
    }

    override fun shift(index: Int, elapsedMs: Float): Float =
        Tokens.noticePilePitchDp * min(depth(index, elapsedMs), PILE_DEPTH.toFloat())

    override fun scale(index: Int, elapsedMs: Float): Float =
        (1f - PILE_SCALE_STEP * min(depth(index, elapsedMs), PILE_DEPTH.toFloat())) *
            (1f - PILE_LEAVE_SCALE * gone(index, elapsedMs))

    override fun drawingAlpha(index: Int, elapsedMs: Float): Float =
        1f - PILE_WAITING_FADE * min(1f, depth(index, elapsedMs))

    override fun slotWidth(elapsedMs: Float): Float {
        val waiting = (timeline.icons - 1 - front(elapsedMs)).coerceIn(0f, PILE_DEPTH.toFloat())
        return Tokens.noticeMedalDp + Tokens.noticePilePitchDp * waiting
    }

    override fun barLeft(elapsedMs: Float): Float {
        val closing = timeline.closingAt
        val from: Int
        val to: Int
        if (closing != null && elapsedMs >= closing) {
            from = closing
            to = timeline.totalMs
        } else {
            val turn = turn(elapsedMs)
            from = timeline.starts[turn]
            to = timeline.starts.getOrNull(turn + 1) ?: closing ?: timeline.totalMs
        }
        return 1f - progress(elapsedMs, from, to - from)
    }

    override fun litForMs(index: Int, elapsedMs: Float): Float? =
        if (isStill && elapsedMs >= timeline.starts[index]) null else elapsedMs - timeline.starts[index]

    override fun drawOrder(index: Int): Float = -index.toFloat()
}

internal data class MilestoneRowFit(val behind: Int, val showsTally: Boolean)

internal fun fitMilestoneRow(
    most: Int,
    fewest: Int,
    widthWithTally: Float,
    widthWithout: Float,
    room: (behind: Int) -> Float
): MilestoneRowFit {
    val withTally = (most downTo minOf(fewest, most)).firstOrNull { room(it) >= widthWithTally }
    if (withTally != null) return MilestoneRowFit(withTally, showsTally = true)
    return MilestoneRowFit((most downTo 0).firstOrNull { room(it) >= widthWithout } ?: 0, showsTally = false)
}
