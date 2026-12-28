package com.nendo.argosy.data.wallpaper

import com.nendo.argosy.data.repository.MIN_DISPLAY_MS
import com.nendo.argosy.data.repository.PlayStreakCalculator
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

private const val HOUR_MS = 3_600_000L
private const val AWAY_DAYS = 14L
private const val DAYS_PER_WEEK = 7L
private const val LONGEST_MIN_EARLIER = 5
private const val STREAK_MIN_DAYS = 3
private const val HOURS_STEP = 100L
private val FIRST_HOUR_MARKS = listOf(10L, 25L, 50L)

/**
 * The one line under the session time on the in-game lock screen.
 */
sealed interface LockScreenFact {
    data class Trophy(val title: String) : LockScreenFact
    data class Place(val text: String) : LockScreenFact
    data object FirstTime : LockScreenFact
    data class BackAfter(val weeks: Int) : LockScreenFact
    data class PassedHours(val hours: Int) : LockScreenFact
    data object LongestSession : LockScreenFact
    data class DaysInARow(val days: Int) : LockScreenFact
}

/**
 * Text for the in-game lock screen in the player's language.
 */
interface LockScreenCopy {
    fun sessionTime(activeMs: Long): String
    fun fact(fact: LockScreenFact): String
    fun newTrophies(count: Int): String
    fun trophiesEarned(count: Int): String
    fun trophiesInAll(count: Int): String
}

internal data class PastPlay(val start: Instant, val end: Instant, val activeMs: Long)

internal data class SessionSoFar(val start: Instant, val now: Instant, val activeMs: Long)

internal object LockScreenFactPicker {

    fun pick(
        trophy: String?,
        place: String?,
        earlier: List<PastPlay>,
        session: SessionSoFar,
        playedBeforeMs: Long,
        zone: ZoneId,
        uncountedPlayEnd: Instant? = null
    ): LockScreenFact? {
        val counted = earlier.filter { it.activeMs >= MIN_DISPLAY_MS && it.start < session.start }
        return trophy?.let(LockScreenFact::Trophy)
            ?: place?.takeIf { it.isNotBlank() }?.let { LockScreenFact.Place(it.trim()) }
            ?: LockScreenFact.FirstTime.takeIf {
                counted.isEmpty() && uncountedPlayEnd == null && playedBeforeMs < MIN_DISPLAY_MS
            }
            ?: backAfter(uncountedPlayEnd ?: counted.maxOfOrNull { it.end }, session)
            ?: passedHours(playedBeforeMs, session)
            ?: longest(counted, session)
            ?: daysInARow(counted, session, zone)
    }

    private fun backAfter(lastEnd: Instant?, session: SessionSoFar): LockScreenFact? {
        if (lastEnd == null) return null
        val days = Duration.between(lastEnd, session.start).toDays()
        return if (days >= AWAY_DAYS) LockScreenFact.BackAfter((days / DAYS_PER_WEEK).toInt()) else null
    }

    private fun passedHours(playedBeforeMs: Long, session: SessionSoFar): LockScreenFact? {
        val before = playedBeforeMs / HOUR_MS
        val after = (playedBeforeMs + session.activeMs) / HOUR_MS
        val mark = (after / HOURS_STEP * HOURS_STEP).takeIf { it > 0 }
            ?: FIRST_HOUR_MARKS.lastOrNull { it <= after }
            ?: return null
        return if (before < mark) LockScreenFact.PassedHours(mark.toInt()) else null
    }

    private fun longest(counted: List<PastPlay>, session: SessionSoFar): LockScreenFact? =
        LockScreenFact.LongestSession.takeIf {
            counted.size >= LONGEST_MIN_EARLIER && session.activeMs > counted.maxOf { it.activeMs }
        }

    private fun daysInARow(counted: List<PastPlay>, session: SessionSoFar, zone: ZoneId): LockScreenFact? {
        val today = session.now.atZone(zone).toLocalDate()
        val days = counted.map { it.start.atZone(zone).toLocalDate() } + session.start.atZone(zone).toLocalDate() + today
        val run = PlayStreakCalculator.compute(days, today).current
        return if (run >= STREAK_MIN_DAYS) LockScreenFact.DaysInARow(run) else null
    }
}
