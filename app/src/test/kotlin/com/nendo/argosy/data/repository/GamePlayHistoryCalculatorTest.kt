package com.nendo.argosy.data.repository

import com.nendo.argosy.data.local.entity.PlaySessionEntity
import com.nendo.argosy.data.model.PlayBarUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class GamePlayHistoryCalculatorTest {

    private val zone: ZoneId = ZoneId.of("UTC")

    private fun minutes(n: Long): Long = Duration.ofMinutes(n).toMillis()

    private fun session(start: String, activeMinutes: Long, spanMinutes: Long = activeMinutes): PlaySessionEntity {
        val startTime = LocalDateTime.parse(start).atZone(zone).toInstant()
        return PlaySessionEntity(
            userId = null,
            gameId = 1L,
            igdbId = null,
            gameTitle = "Game",
            platformSlug = "snes",
            startTime = startTime,
            endTime = startTime.plus(Duration.ofMinutes(spanMinutes)),
            deviceId = "device",
            deviceManufacturer = "Ayn",
            deviceModel = "Odin3",
            activePlayMs = minutes(activeMinutes)
        )
    }

    private fun build(vararg sessions: PlaySessionEntity) = GamePlayHistoryCalculator.build(sessions.toList(), zone)

    @Test
    fun `sessions under a minute leave no history`() {
        val blink = session("2026-06-11T10:00", 1).copy(activePlayMs = 59_000L)

        assertTrue(build(blink).days.isEmpty())
        assertNull(build(blink).bars)
    }

    @Test
    fun `days hold their own sessions, oldest first`() {
        val history = build(
            session("2026-06-13T09:00", 30),
            session("2026-06-11T21:00", 20),
            session("2026-06-11T10:00", 10)
        )

        assertEquals(listOf(LocalDate.of(2026, 6, 11), LocalDate.of(2026, 6, 13)), history.days.map { it.date })
        assertEquals(listOf(minutes(10), minutes(20)), history.days.first().sessions.map { it.activeMs })
        assertEquals(minutes(60), history.totalMs)
        assertEquals(3, history.sessionCount)
        assertEquals(minutes(30), history.longestSessionMs)
    }

    @Test
    fun `one day of play is drawn by the hour and keeps every minute`() {
        val bars = build(session("2026-06-11T10:30", 60), session("2026-06-11T13:00", 15)).bars!!

        assertEquals(PlayBarUnit.HOUR, bars.unit)
        assertEquals(listOf(minutes(30), minutes(30), 0L, minutes(15)), bars.activeMs)
    }

    @Test
    fun `a session left asleep for days stays inside one day of bars`() {
        val bars = build(session("2026-06-11T10:00", 60, spanMinutes = 5 * 24 * 60)).bars!!

        assertEquals(24, bars.activeMs.size)
        assertEquals(minutes(60), bars.activeMs.sum())
        assertTrue(bars.activeMs.all { it in 1..minutes(3) })
    }

    @Test
    fun `the unit grows with the time between the first and the last day`() {
        fun unitUntil(last: String) = build(session("2026-01-05T10:00", 10), session(last, 10)).bars!!

        assertEquals(PlayBarUnit.DAY, unitUntil("2026-01-06T10:00").unit)
        assertEquals(PlayBarUnit.WEEK, unitUntil("2026-03-01T10:00").unit)
        assertEquals(PlayBarUnit.MONTH, unitUntil("2027-05-01T10:00").unit)
        assertEquals(PlayBarUnit.YEAR, unitUntil("2032-05-01T10:00").unit)
        assertEquals(17, unitUntil("2027-05-01T10:00").activeMs.size)
        assertEquals(7, unitUntil("2032-05-01T10:00").activeMs.size)
    }

    @Test
    fun `weeks run Monday to Sunday and empty ones stay in place`() {
        val bars = build(
            session("2026-06-07T10:00", 10),
            session("2026-06-08T10:00", 20),
            session("2026-07-01T10:00", 30)
        ).bars!!

        assertEquals(PlayBarUnit.WEEK, bars.unit)
        assertEquals(listOf(minutes(10), minutes(20), 0L, 0L, minutes(30)), bars.activeMs)
    }
}
