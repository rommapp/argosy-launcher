package com.nendo.argosy.data.model

import java.time.Instant
import java.time.LocalDate

data class GamePlaySession(val startedAt: Instant, val activeMs: Long, val device: String?)

data class GamePlayDay(val date: LocalDate, val sessions: List<GamePlaySession>) {
    val activeMs: Long get() = sessions.sumOf { it.activeMs }
}

enum class PlayBarUnit { HOUR, DAY, WEEK, MONTH, YEAR }

/**
 * Play over time from the first session to the last: one entry of [activeMs] per [unit], empty
 * ones included. [startsAt] and [endsAt] are where the first and the last bar begin.
 */
data class PlayBars(
    val unit: PlayBarUnit,
    val activeMs: List<Long>,
    val startsAt: Instant,
    val endsAt: Instant
)

/**
 * One game's recorded play. [days] holds only days with play, oldest first, and [weekHourMs] runs
 * Monday to Sunday, each row 0 to 23.
 */
data class GamePlayHistory(
    val days: List<GamePlayDay> = emptyList(),
    val weekHourMs: List<List<Long>> = emptyList(),
    val bars: PlayBars? = null
) {
    val totalMs: Long = days.sumOf { it.activeMs }
    val sessionCount: Int = days.sumOf { it.sessions.size }
    val longestSessionMs: Long = days.maxOfOrNull { day -> day.sessions.maxOf { it.activeMs } } ?: 0L
}
