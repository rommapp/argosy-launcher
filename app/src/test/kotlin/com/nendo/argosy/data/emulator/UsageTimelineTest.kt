package com.nendo.argosy.data.emulator

import android.app.usage.UsageEvents
import com.nendo.argosy.util.PermissionHelper
import org.junit.Assert.assertEquals
import org.junit.Test

class UsageTimelineTest {

    private fun front(at: Long, activity: String = "Game") = UsageRecord(at, UsageSignal.GAME_IN_FRONT, activity)
    private fun left(at: Long, activity: String = "Game") = UsageRecord(at, UsageSignal.GAME_LEFT, activity)
    private fun stopped(at: Long, activity: String = "Game") = UsageRecord(at, UsageSignal.GAME_STOPPED, activity)
    private fun signal(at: Long, signal: UsageSignal) = UsageRecord(at, signal)

    private fun played(vararg records: UsageRecord, from: Long = 1_000, to: Long = 100_000, alive: Long? = null) =
        UsageTimeline.playedSpans(records.toList(), from, to, alive)

    private fun recovered(vararg records: UsageRecord, from: Long = 1_000, to: Long = 10_000_000) =
        UsageTimeline.recoveredSpans(records.toList(), from, to, aliveAtMs = null)

    @Test
    fun `a game nothing was seen of has no spans`() {
        assertEquals(emptyList<LongRange>(), played())
        assertEquals(emptyList<LongRange>(), played(signal(5_000, UsageSignal.SCREEN_OFF), signal(9_000, UsageSignal.SCREEN_ON)))
    }

    @Test
    fun `a game already in front when the session starts counts from its start`() {
        assertEquals(listOf(1_000L..30_000L), played(front(200), left(30_000)))
    }

    @Test
    fun `an activity handing over to another is one game`() {
        assertEquals(
            listOf(2_000L..5_000L, 5_200L..40_000L),
            played(front(2_000, "Menu"), left(5_000, "Menu"), front(5_200, "Game"), stopped(6_000, "Menu"), left(40_000, "Game"))
        )
    }

    @Test
    fun `the late stop of a replaced activity of the same class doesn't end the game`() {
        assertEquals(
            listOf(2_000L..5_000L, 5_100L..60_000L),
            played(front(2_000), left(5_000), front(5_100), stopped(6_000), left(60_000))
        )
    }

    @Test
    fun `a game that crashes stops counting with no pause seen`() {
        assertEquals(listOf(2_000L..50_000L), played(front(2_000), stopped(50_000)))
    }

    @Test
    fun `a screen that goes off with the game still in front stops the count`() {
        assertEquals(
            listOf(2_000L..20_000L, 70_000L..90_000L),
            played(front(2_000), signal(20_000, UsageSignal.SCREEN_OFF), signal(70_000, UsageSignal.SCREEN_ON), left(90_000))
        )
    }

    @Test
    fun `a shutdown ends the count at the shutdown`() {
        assertEquals(
            listOf(2_000L..20_000L),
            played(front(2_000), signal(20_000, UsageSignal.SHUTDOWN), signal(60_000, UsageSignal.STARTUP))
        )
    }

    @Test
    fun `a startup with no shutdown ends the count at the last sign of life`() {
        val records = arrayOf(front(2_000), signal(8_000, UsageSignal.OTHER), signal(60_000, UsageSignal.STARTUP))

        assertEquals(listOf(2_000L..8_000L), played(*records))
        assertEquals(listOf(2_000L..8_000L), played(*records, alive = 5_000))
        assertEquals(listOf(2_000L..25_000L), played(*records, alive = 25_000))
        assertEquals(listOf(2_000L..8_000L), played(*records, alive = 70_000))
    }

    @Test
    fun `a recovered session ends when the game stays away with the screen on`() {
        assertEquals(
            listOf(2_000L..20_000L, 60_000L..90_000L),
            recovered(front(2_000), left(20_000), front(60_000), left(90_000), front(5_000_000), left(6_000_000))
        )
    }

    @Test
    fun `a recovered session goes on over a night's sleep`() {
        assertEquals(
            listOf(2_000L..20_000L, 5_000_500L..6_000_000L),
            recovered(
                front(2_000), left(20_000), signal(20_050, UsageSignal.SCREEN_OFF),
                signal(5_000_000, UsageSignal.SCREEN_ON), front(5_000_500), left(6_000_000)
            )
        )
    }

    @Test
    fun `a recovered session doesn't go on after a restart`() {
        assertEquals(
            listOf(2_000L..20_000L),
            recovered(
                front(2_000), left(20_000), signal(21_000, UsageSignal.SHUTDOWN),
                signal(40_000, UsageSignal.STARTUP), front(50_000), left(90_000)
            )
        )
    }

    @Test
    fun `android's events map to the signals they stand for`() {
        fun of(type: Int, ofGame: Boolean = true) = PermissionHelper.usageSignalOf(type, ofGame)

        assertEquals(UsageSignal.GAME_IN_FRONT, of(UsageEvents.Event.ACTIVITY_RESUMED))
        assertEquals(UsageSignal.GAME_LEFT, of(UsageEvents.Event.ACTIVITY_PAUSED))
        assertEquals(UsageSignal.GAME_STOPPED, of(UsageEvents.Event.ACTIVITY_STOPPED))
        assertEquals(UsageSignal.OTHER, of(UsageEvents.Event.ACTIVITY_RESUMED, ofGame = false))
        assertEquals(UsageSignal.SCREEN_ON, of(UsageEvents.Event.SCREEN_INTERACTIVE, ofGame = false))
        assertEquals(UsageSignal.SCREEN_OFF, of(UsageEvents.Event.SCREEN_NON_INTERACTIVE, ofGame = false))
        assertEquals(UsageSignal.SHUTDOWN, of(UsageEvents.Event.DEVICE_SHUTDOWN, ofGame = false))
        assertEquals(UsageSignal.STARTUP, of(UsageEvents.Event.DEVICE_STARTUP, ofGame = false))
    }
}
