package com.nendo.argosy.data.wallpaper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset

class LockScreenFactPickerTest {

    private val now = Instant.parse("2026-12-14T12:00:00Z")

    private fun minutes(count: Long) = Duration.ofMinutes(count).toMillis()

    private fun hours(count: Long) = Duration.ofHours(count).toMillis()

    private fun played(daysAgo: Long, activeMinutes: Long = 30): PastPlay {
        val start = now.minus(Duration.ofDays(daysAgo))
        return PastPlay(start, start.plus(Duration.ofMinutes(activeMinutes)), minutes(activeMinutes))
    }

    private fun pick(
        trophy: String? = null,
        place: String? = null,
        earlier: List<PastPlay> = listOf(played(daysAgo = 5)),
        activeMinutes: Long = 20,
        playedBeforeMs: Long = hours(2)
    ) = LockScreenFactPicker.pick(
        trophy = trophy,
        place = place,
        earlier = earlier,
        session = SessionSoFar(now.minus(Duration.ofMinutes(activeMinutes)), now, minutes(activeMinutes)),
        playedBeforeMs = playedBeforeMs,
        zone = ZoneOffset.UTC
    )

    @Test
    fun `nothing to say gives no fact`() {
        assertNull(pick())
    }

    @Test
    fun `a trophy comes before the place, and the place before play history`() {
        assertEquals(LockScreenFact.Trophy("Boss down"), pick(trophy = "Boss down", place = "Level 2", earlier = emptyList()))
        assertEquals(LockScreenFact.Place("Level 2"), pick(place = " Level 2 ", earlier = emptyList()))
    }

    @Test
    fun `a blank place is skipped`() {
        assertNull(pick(place = " "))
    }

    @Test
    fun `a game with no sessions and no play time is a first play`() {
        assertEquals(LockScreenFact.FirstTime, pick(earlier = emptyList(), playedBeforeMs = 0))
        assertNull(pick(earlier = emptyList(), playedBeforeMs = hours(2)))
    }

    @Test
    fun `a break counts from two weeks on`() {
        assertNull(pick(earlier = listOf(played(daysAgo = 13))))
        assertEquals(LockScreenFact.BackAfter(weeks = 3), pick(earlier = listOf(played(daysAgo = 23), played(daysAgo = 80))))
    }

    @Test
    fun `an hour mark counts only in the session that passes it`() {
        assertEquals(LockScreenFact.PassedHours(50), pick(playedBeforeMs = hours(50) - minutes(5)))
        assertNull(pick(playedBeforeMs = hours(50)))
        assertNull(pick(playedBeforeMs = hours(50) - minutes(30)))
        assertEquals(LockScreenFact.PassedHours(300), pick(playedBeforeMs = hours(300) - minutes(1)))
        assertNull(pick(playedBeforeMs = hours(125) - minutes(1)))
    }

    @Test
    fun `the longest session needs five earlier ones and has to beat them all`() {
        val five = listOf(3L, 5L, 7L, 9L, 11L).map { played(daysAgo = it, activeMinutes = 40) }
        assertEquals(LockScreenFact.LongestSession, pick(earlier = five, activeMinutes = 41))
        assertNull(pick(earlier = five, activeMinutes = 40))
        assertNull(pick(earlier = five.drop(1), activeMinutes = 41))
    }

    @Test
    fun `days in a row count today and stop at a gap`() {
        assertEquals(LockScreenFact.DaysInARow(4), pick(earlier = listOf(1L, 2L, 3L, 5L).map { played(it) }))
        assertNull(pick(earlier = listOf(played(1))))
        assertNull(pick(earlier = listOf(played(1), played(3), played(4))))
    }

    @Test
    fun `a play with no measured time is neither the first time nor a break`() {
        fun pickAfterUncounted(earlier: List<PastPlay>) = LockScreenFactPicker.pick(
            trophy = null,
            place = null,
            earlier = earlier,
            session = SessionSoFar(now, now, 0L),
            playedBeforeMs = 0L,
            zone = ZoneOffset.UTC,
            uncountedPlayEnd = now.minus(Duration.ofDays(2))
        )

        assertNull(pickAfterUncounted(emptyList()))
        assertNull(pickAfterUncounted(listOf(played(daysAgo = 40))))
    }

    @Test
    fun `sessions under a minute do not count`() {
        assertNull(pick(earlier = listOf(played(1), played(2, activeMinutes = 0), played(5))))
    }
}
