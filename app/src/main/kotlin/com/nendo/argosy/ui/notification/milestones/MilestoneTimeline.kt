package com.nendo.argosy.ui.notification.milestones

import com.nendo.argosy.data.preferences.MilestoneNoticeMode

private const val ALONE_MS = 4000
private const val INTRODUCTION_MS = 6000
private const val MOST_NAMED_IN_GAME = 3
private const val INTRODUCTION_ICONS = 3
private const val INTRODUCTION_ICONS_NARROW = 2
private const val LONG_PILE = 5

/**
 * When a milestone notice shows what, in milliseconds from its start. Each of [starts] brings one
 * more milestone. [closingAt] is when the count takes over from the names, or null when it never
 * does. [icons] is how many are drawn, and [namesFirst] whether the starts name anything.
 */
data class MilestoneTimeline(
    val starts: List<Int>,
    val closingAt: Int?,
    val totalMs: Int,
    val icons: Int = starts.size,
    val namesFirst: Boolean = true
) {
    /**
     * How many milestones have been named [elapsedMs] into the notice.
     */
    fun namedBy(elapsedMs: Float): Int = if (namesFirst) starts.count { it <= elapsedMs } else 0

    companion object {
        /**
         * [count] milestones shown [inGame] or in the launcher. [isNarrow] is a tiny screen.
         */
        fun of(count: Int, mode: MilestoneNoticeMode, inGame: Boolean, isNarrow: Boolean): MilestoneTimeline = when {
            count == 1 -> run(named = 1, first = ALONE_MS)
            inGame && mode != MilestoneNoticeMode.COMPACT && isNarrow -> onlyCount(icons = 1, totalMs = ALONE_MS)
            inGame && mode != MilestoneNoticeMode.COMPACT ->
                run(named = minOf(count, MOST_NAMED_IN_GAME), first = 1100, each = 900, closing = 2000)
            inGame && count == 2 -> run(named = 2, first = 2000, each = 2000)
            inGame && count == 3 -> run(named = 3, first = 1600, each = 1600)
            inGame -> run(named = MOST_NAMED_IN_GAME, first = 1100, each = 1100, closing = 1700)
            mode != MilestoneNoticeMode.COMPACT -> run(named = count, first = 1200, each = 1000, closing = 2200)
            count > LONG_PILE -> run(named = count, first = 1500, each = 1500)
            else -> run(named = count, first = 2000, each = 2000)
        }

        fun introduction(count: Int, isNarrow: Boolean): MilestoneTimeline = onlyCount(
            icons = minOf(count, if (isNarrow) INTRODUCTION_ICONS_NARROW else INTRODUCTION_ICONS),
            totalMs = INTRODUCTION_MS
        )

        private fun run(named: Int, first: Int, each: Int = 0, closing: Int = 0): MilestoneTimeline {
            val end = first + each * (named - 1)
            return MilestoneTimeline(
                starts = List(named) { index -> if (index == 0) 0 else first + each * (index - 1) },
                closingAt = end.takeIf { closing > 0 },
                totalMs = end + closing
            )
        }

        private fun onlyCount(icons: Int, totalMs: Int) =
            MilestoneTimeline(starts = List(icons) { 0 }, closingAt = 0, totalMs = totalMs, icons = icons, namesFirst = false)
    }
}

internal fun progress(elapsedMs: Float, fromMs: Int, lengthMs: Int): Float =
    ((elapsedMs - fromMs) / lengthMs).coerceIn(0f, 1f)
