package com.nendo.argosy.data.repository

import com.nendo.argosy.data.local.entity.PlaySessionEntity
import com.nendo.argosy.data.model.GamePlayDay
import com.nendo.argosy.data.model.GamePlayHistory
import com.nendo.argosy.data.model.GamePlaySession
import com.nendo.argosy.data.model.PlayBarUnit
import com.nendo.argosy.data.model.PlayBars
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

object GamePlayHistoryCalculator {
    private const val MAX_DAY_BARS = 21L
    private const val MAX_WEEK_BARS = 30L
    private const val MAX_MONTH_BARS = 36L
    private const val MAX_HOUR_BARS = 24

    /**
     * The history of one game's [sessions]. Sessions shorter than [MIN_DISPLAY_MS] are left out,
     * and a session belongs to the day it started on.
     */
    fun build(sessions: List<PlaySessionEntity>, zone: ZoneId): GamePlayHistory {
        val counted = sessions.filter { it.activePlayMs >= MIN_DISPLAY_MS }.sortedBy { it.startTime }
        if (counted.isEmpty()) return GamePlayHistory()
        val days = counted
            .groupBy { it.startTime.atZone(zone).toLocalDate() }
            .map { (date, rows) ->
                GamePlayDay(
                    date = date,
                    sessions = rows.map {
                        GamePlaySession(it.startTime, it.activePlayMs, GamePlayActivityCalculator.deviceName(it))
                    }
                )
            }
        return GamePlayHistory(
            days = days,
            weekHourMs = PlayWeekHourMatrix.build(counted, zone),
            bars = if (days.size == 1) hourBars(counted, zone) else dateBars(days, zone)
        )
    }

    private fun hourBars(sessions: List<PlaySessionEntity>, zone: ZoneId): PlayBars {
        val first = sessions.first().startTime.atZone(zone).truncatedTo(ChronoUnit.HOURS)
        val lastEnd = sessions.maxOf { it.endTime }.atZone(zone)
        val lastHour = ChronoUnit.HOURS.between(first, lastEnd.minusNanos(1)).toInt().coerceIn(0, MAX_HOUR_BARS - 1)
        val totals = LongArray(lastHour + 1)
        sessions.forEach { session -> spread(session, first, totals) }
        return PlayBars(
            unit = PlayBarUnit.HOUR,
            activeMs = totals.toList(),
            startsAt = first.toInstant(),
            endsAt = first.plusHours(lastHour.toLong()).toInstant()
        )
    }

    private fun spread(session: PlaySessionEntity, first: ZonedDateTime, totals: LongArray) {
        val from = session.startTime.toEpochMilli()
        val origin = first.toInstant().toEpochMilli()
        val hourMs = ChronoUnit.HOURS.duration.toMillis()
        val span = (minOf(session.endTime.toEpochMilli(), origin + totals.size * hourMs) - from).coerceAtLeast(1L)
        var given = 0L
        var cursor = from
        while (cursor < from + span) {
            val hour = (cursor - origin) / hourMs
            val next = minOf(origin + (hour + 1) * hourMs, from + span)
            val upTo = (session.activePlayMs.toDouble() * (next - from) / span).toLong()
            totals[hour.coerceIn(0L, totals.lastIndex.toLong()).toInt()] += upTo - given
            given = upTo
            cursor = next
        }
    }

    private fun dateBars(days: List<GamePlayDay>, zone: ZoneId): PlayBars {
        val first = days.first().date
        val last = days.last().date
        val unit = unitFor(first, last)
        val start = unit.floor(first)
        val totals = LongArray(unit.between(start, unit.floor(last)).toInt() + 1)
        days.forEach { day -> totals[unit.between(start, unit.floor(day.date)).toInt()] += day.activeMs }
        return PlayBars(
            unit = unit,
            activeMs = totals.toList(),
            startsAt = first.atStartOfDay(zone).toInstant(),
            endsAt = last.atStartOfDay(zone).toInstant()
        )
    }

    private fun unitFor(first: LocalDate, last: LocalDate): PlayBarUnit = when {
        PlayBarUnit.DAY.between(first, last) < MAX_DAY_BARS -> PlayBarUnit.DAY
        PlayBarUnit.WEEK.spans(first, last, MAX_WEEK_BARS) -> PlayBarUnit.WEEK
        PlayBarUnit.MONTH.spans(first, last, MAX_MONTH_BARS) -> PlayBarUnit.MONTH
        else -> PlayBarUnit.YEAR
    }

    private fun PlayBarUnit.spans(first: LocalDate, last: LocalDate, limit: Long): Boolean =
        between(floor(first), floor(last)) < limit

    private fun PlayBarUnit.floor(date: LocalDate): LocalDate = when (this) {
        PlayBarUnit.HOUR, PlayBarUnit.DAY -> date
        PlayBarUnit.WEEK -> date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        PlayBarUnit.MONTH -> date.withDayOfMonth(1)
        PlayBarUnit.YEAR -> date.withDayOfYear(1)
    }

    private fun PlayBarUnit.between(from: LocalDate, to: LocalDate): Long = when (this) {
        PlayBarUnit.HOUR, PlayBarUnit.DAY -> ChronoUnit.DAYS
        PlayBarUnit.WEEK -> ChronoUnit.WEEKS
        PlayBarUnit.MONTH -> ChronoUnit.MONTHS
        PlayBarUnit.YEAR -> ChronoUnit.YEARS
    }.between(from, to)
}
