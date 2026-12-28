package com.nendo.argosy.data.emulator

import com.nendo.argosy.util.PermissionHelper
import com.nendo.argosy.util.UsageStatsAvailability
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class PlayTimeMeterTest {

    private var wall = START
    private var boot = 5 * HOUR
    private var boots = 12
    private var access = true

    private val events = mutableListOf<UsageRecord>()
    private val stored = mutableMapOf<Instant, SessionNote>()

    private val clock: DeviceClock = mockk {
        every { wallMs() } answers { wall }
        every { sinceBootMs() } answers { boot }
        every { bootCount() } answers { boots }
    }
    private val notes: SessionNoteStore = mockk {
        every { write(any(), any()) } answers { stored[firstArg()] = secondArg() }
        every { read(any()) } answers { stored[firstArg()] }
    }
    private val permissions: PermissionHelper = mockk {
        every { usageStatsAvailability(any()) } answers {
            if (access) UsageStatsAvailability.AVAILABLE else UsageStatsAvailability.DENIED
        }
        every { usageRecords(any(), any(), any(), any()) } answers {
            val until = lastArg<Long>()
            if (access) events.filter { it.at <= until } else null
        }
    }

    private val startTime = Instant.ofEpochMilli(START)

    private fun meter() =
        PlayTimeMeter(mockk(relaxed = true), permissions, notes, clock, TestScope(UnconfinedTestDispatcher()))

    private fun PlayTimeMeter.startNoted(emulatorPackage: String) = start(startTime, emulatorPackage)

    private fun pass(ms: Long) {
        wall += ms
        boot += ms
    }

    private fun happens(signal: UsageSignal) {
        events += UsageRecord(wall, signal, if (signal.isOfGame) "Game" else "")
    }

    private fun PlayTimeMeter.measureNow(emulatorPackage: String) = measure(startTime, emulatorPackage)

    @Test
    fun `sleep during an external game is standby, not play`() {
        val meter = meter().apply { startNoted(EMULATOR) }
        happens(UsageSignal.GAME_IN_FRONT)
        pass(20 * MINUTE)
        happens(UsageSignal.SCREEN_OFF)
        pass(8 * HOUR)
        happens(UsageSignal.SCREEN_ON)
        pass(10 * MINUTE)
        happens(UsageSignal.GAME_LEFT)

        val playTime = meter.measureNow(EMULATOR)!!

        assertEquals(PlayTime(8 * HOUR + 30 * MINUTE, 30 * MINUTE, measured = true), playTime)
        assertEquals(8 * HOUR, playTime.standbyMs)
    }

    @Test
    fun `an external game without usage access has no play time`() {
        access = false
        val meter = meter().apply { startNoted(EMULATOR) }
        pass(HOUR)

        assertNull(meter.measureNow(EMULATOR))
        assertNull(meter.measureRecovered(startTime, EMULATOR))
    }

    @Test
    fun `usage access turned off during the game leaves no play time`() {
        val meter = meter().apply { startNoted(EMULATOR) }
        happens(UsageSignal.GAME_IN_FRONT)
        pass(HOUR)
        access = false

        assertNull(meter.measureNow(EMULATOR))
    }

    @Test
    fun `usage access that was missing at the start gives a time that isn't measured`() {
        access = false
        val meter = meter().apply { startNoted(EMULATOR) }
        happens(UsageSignal.GAME_IN_FRONT)
        pass(30 * MINUTE)
        access = true

        assertEquals(PlayTime(30 * MINUTE, 30 * MINUTE, measured = false), meter.measureNow(EMULATOR))
    }

    @Test
    fun `usage access that went away and came back gives a time that isn't measured`() {
        val meter = meter().apply { startNoted(EMULATOR) }
        happens(UsageSignal.GAME_IN_FRONT)
        pass(10 * MINUTE)
        access = false
        meter.noteProgress()
        pass(10 * MINUTE)
        access = true

        assertEquals(PlayTime(20 * MINUTE, 20 * MINUTE, measured = false), meter.measureNow(EMULATOR))
    }

    @Test
    fun `an external game Android never saw in front has no play time`() {
        val meter = meter().apply { startNoted(EMULATOR) }
        pass(HOUR)

        assertNull(meter.measureNow(EMULATOR))
    }

    @Test
    fun `a real session of over twelve hours is counted in full`() {
        val meter = meter().apply { startNoted(EMULATOR) }
        happens(UsageSignal.GAME_IN_FRONT)
        pass(13 * HOUR)

        assertEquals(PlayTime(13 * HOUR, 13 * HOUR, measured = true), meter.measureNow(EMULATOR))
    }

    @Test
    fun `a built-in game is timed by its own clock without usage access`() {
        access = false
        val meter = meter().apply { startNoted(BUILTIN) }
        pass(40 * MINUTE)
        meter.onBuiltInPaused()
        pass(3 * HOUR)
        meter.onBuiltInResumed()
        pass(5 * MINUTE)

        assertEquals(PlayTime(3 * HOUR + 45 * MINUTE, 45 * MINUTE, measured = true), meter.measureNow(BUILTIN))
    }

    @Test
    fun `spectating is not play`() {
        val meter = meter().apply { startNoted(BUILTIN) }
        pass(10 * MINUTE)
        meter.onSpectatingChanged(true)
        pass(30 * MINUTE)
        meter.onSpectatingChanged(false)
        pass(5 * MINUTE)

        assertEquals(PlayTime(45 * MINUTE, 15 * MINUTE, measured = true), meter.measureNow(BUILTIN))
    }

    @Test
    fun `a killed built-in game ends at its last note, whatever Argosy did since`() {
        meter().apply {
            startNoted(BUILTIN)
            pass(25 * MINUTE)
            noteProgress()
        }
        pass(20_000)
        happens(UsageSignal.GAME_IN_FRONT)
        pass(6 * HOUR)

        assertEquals(PlayTime(25 * MINUTE, 25 * MINUTE, measured = false), meter().measureRecovered(startTime, BUILTIN))
    }

    @Test
    fun `a killed built-in game with no note has no play time`() {
        pass(6 * HOUR)

        assertNull(meter().measureRecovered(startTime, BUILTIN))
    }

    @Test
    fun `a paused built-in game isn't noted as still going`() {
        val meter = meter().apply { startNoted(BUILTIN) }
        pass(10 * MINUTE)
        meter.noteProgress()
        meter.onBuiltInPaused()
        val paused = stored.getValue(startTime)
        pass(2 * HOUR)
        meter.noteProgress()
        meter.measureNow(BUILTIN)

        assertEquals(10 * MINUTE, paused.totalMs)
        assertEquals(paused, stored[startTime])
    }

    @Test
    fun `nothing told during a game is lost when Argosy is killed right after`() {
        val told = meter().run {
            startNoted(BUILTIN)
            pass(50_000)
            measureNow(BUILTIN)!!
        }
        pass(HOUR)

        assertEquals(told.copy(measured = false), meter().measureRecovered(startTime, BUILTIN))
    }

    @Test
    fun `nothing told during an external game is lost when Android's records are`() {
        val told = meter().run {
            startNoted(EMULATOR)
            happens(UsageSignal.GAME_IN_FRONT)
            pass(15 * MINUTE)
            measureNow(EMULATOR)!!
        }
        events.clear()
        pass(HOUR)
        boot = 30_000
        boots++

        assertEquals(told.copy(measured = false), meter().measureRecovered(startTime, EMULATOR))
    }

    @Test
    fun `a session held open for a game that left ends when it left`() {
        val meter = meter().apply { startNoted(EMULATOR) }
        happens(UsageSignal.GAME_IN_FRONT)
        pass(10 * MINUTE)
        happens(UsageSignal.GAME_LEFT)
        meter.onGameAway()
        pass(4 * MINUTE)
        wall += 24 * HOUR
        events.replaceAll { it.copy(at = it.at + 24 * HOUR) }

        assertEquals(PlayTime(10 * MINUTE, 10 * MINUTE, measured = true), meter.measureNow(EMULATOR))

        meter.onGameBack()
        happens(UsageSignal.GAME_IN_FRONT)
        pass(MINUTE)
        assertEquals(PlayTime(15 * MINUTE, 11 * MINUTE, measured = true), meter.measureNow(EMULATOR))
    }

    @Test
    fun `a clock moved while Argosy was gone doesn't change a session picked up again`() {
        meter().startNoted(EMULATOR)
        happens(UsageSignal.GAME_IN_FRONT)
        pass(30 * MINUTE)
        wall += 24 * HOUR
        events.replaceAll { it.copy(at = it.at + 24 * HOUR) }
        val restarted = meter().apply { resume(startTime, EMULATOR) }
        pass(MINUTE)

        assertEquals(PlayTime(31 * MINUTE, 31 * MINUTE, measured = true), restarted.measureNow(EMULATOR))
    }

    @Test
    fun `a built-in session picked up with its game gone ends at the last note`() {
        meter().apply {
            startNoted(BUILTIN)
            pass(25 * MINUTE)
            noteProgress()
        }
        pass(2 * HOUR)
        val restarted = meter().apply { resume(startTime, BUILTIN) }
        pass(HOUR)

        assertEquals(PlayTime(25 * MINUTE, 25 * MINUTE, measured = false), restarted.measureNow(BUILTIN))
    }

    @Test
    fun `a built-in session picked up with its game still there goes on from the last note`() {
        meter().apply {
            startNoted(BUILTIN)
            pass(25 * MINUTE)
            noteProgress()
        }
        pass(MINUTE)
        val restarted = meter().apply { resume(startTime, BUILTIN) }
        restarted.onBuiltInResumed()
        pass(10 * MINUTE)

        assertEquals(PlayTime(36 * MINUTE, 35 * MINUTE, measured = false), restarted.measureNow(BUILTIN))
    }

    @Test
    fun `an external session picked up after a restart keeps its whole time`() {
        meter().startNoted(EMULATOR)
        happens(UsageSignal.GAME_IN_FRONT)
        pass(30 * MINUTE)
        val restarted = meter().apply { resume(startTime, EMULATOR) }
        pass(15 * MINUTE)

        assertEquals(PlayTime(45 * MINUTE, 45 * MINUTE, measured = true), restarted.measureNow(EMULATOR))
    }

    @Test
    fun `a killed external session ends when its game left the front`() {
        meter().startNoted(EMULATOR)
        happens(UsageSignal.GAME_IN_FRONT)
        pass(50 * MINUTE)
        happens(UsageSignal.GAME_LEFT)
        pass(9 * HOUR)

        assertEquals(PlayTime(50 * MINUTE, 50 * MINUTE, measured = false), meter().measureRecovered(startTime, EMULATOR))
    }

    @Test
    fun `an external session cut off by a dead battery ends at the last note`() {
        meter().apply {
            startNoted(EMULATOR)
            happens(UsageSignal.GAME_IN_FRONT)
            pass(42 * MINUTE)
            noteProgress()
        }
        pass(5 * HOUR)
        boot = 30_000
        boots++

        assertEquals(PlayTime(42 * MINUTE, 42 * MINUTE, measured = false), meter().measureRecovered(startTime, EMULATOR))
    }

    @Test
    fun `a clock moved forward during a built-in game doesn't lengthen it`() {
        val meter = meter().apply { startNoted(BUILTIN) }
        pass(20 * MINUTE)
        wall += 400 * 24 * HOUR
        access = false
        pass(10 * MINUTE)

        assertEquals(PlayTime(30 * MINUTE, 30 * MINUTE, measured = true), meter.measureNow(BUILTIN))
    }

    @Test
    fun `a clock moved back during an external game doesn't shorten it`() {
        val meter = meter().apply { startNoted(EMULATOR) }
        happens(UsageSignal.GAME_IN_FRONT)
        pass(20 * MINUTE)
        val moved = -3 * HOUR
        wall += moved
        events.replaceAll { it.copy(at = it.at + moved) }
        pass(10 * MINUTE)

        assertEquals(PlayTime(30 * MINUTE, 30 * MINUTE, measured = true), meter.measureNow(EMULATOR))
    }

    @Test
    fun `usage records that can't be read leave no play time instead of failing the session end`() {
        every { permissions.usageRecords(any(), any(), any(), any()) } throws IllegalStateException("gone")
        val meter = meter().apply { startNoted(EMULATOR) }
        pass(HOUR)

        assertNull(meter.measureNow(EMULATOR))
        assertNull(meter.measureRecovered(startTime, EMULATOR))
    }

    private companion object {
        const val EMULATOR = "test.emulator"
        const val BUILTIN = EmulatorRegistry.BUILTIN_PACKAGE
        const val MINUTE = 60_000L
        const val HOUR = 60 * MINUTE
        const val START = 1_798_000_000_000L
    }
}
