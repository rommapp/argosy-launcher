package com.nendo.argosy.data.emulator

import com.nendo.argosy.data.preferences.PersistedSession
import com.nendo.argosy.data.preferences.SessionPreferencesRepository
import com.nendo.argosy.data.sync.SaveRecoveryGate
import com.nendo.argosy.util.PermissionHelper
import com.nendo.argosy.util.ProcessUptime
import com.nendo.argosy.util.UsageStatsAvailability
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/**
 * Runs whole sessions through the tracker, asks for the play time at every step and ends the
 * session at the last one.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PlayTimeSoFarTest {

    private var wall = 1_798_000_000_000L
    private var boot = 5 * HOUR
    private var access = true
    private val events = mutableListOf<UsageRecord>()
    private val stored = mutableMapOf<Instant, SessionNote>()
    private val told = mutableListOf<PlayTime?>()
    private val recorded = mutableListOf<Pair<FinishedSession, PlayTime?>>()

    private val permissions: PermissionHelper = mockk(relaxed = true) {
        every { isPackageOnScreenOrRecent(any(), any(), any()) } returns true
        every { usageStatsAvailability(any()) } answers {
            if (access) UsageStatsAvailability.AVAILABLE else UsageStatsAvailability.DENIED
        }
        every { usageRecords(any(), any(), any(), any()) } answers {
            val until = lastArg<Long>()
            if (access) events.filter { it.at <= until } else null
        }
    }
    private val recorder: PlaySessionRecorder = mockk(relaxed = true) {
        coEvery { record(any(), any()) } answers {
            recorded += firstArg<FinishedSession>() to secondArg()
            SessionRecord.RECORDED
        }
    }
    private val preferences: SessionPreferencesRepository = mockk(relaxed = true) {
        coEvery { getPersistedSession() } returns null
    }

    private fun tracker(): PlaySessionTracker {
        val meter = PlayTimeMeter(
            application = mockk(relaxed = true),
            permissionHelper = permissions,
            notes = mockk {
                every { write(any(), any()) } answers { stored[firstArg()] = secondArg() }
                every { read(any()) } answers { stored[firstArg()] }
            },
            deviceClock = mockk {
                every { wallMs() } answers { wall }
                every { sinceBootMs() } answers { boot }
                every { bootCount() } returns 3
            },
            scope = TestScope(UnconfinedTestDispatcher())
        )
        return PlaySessionTracker(
            application = mockk(relaxed = true),
            gameDao = mockk(relaxed = true) { coEvery { getById(any()) } returns null },
            sessionVersions = mockk(relaxed = true),
            playTimeMeter = meter,
            playSessionRecorder = recorder,
            syncStatesOnSessionEndUseCase = lazyMock(),
            saveSyncRepository = lazyMock(),
            romMRepository = lazyMock(),
            sessionPreferences = preferences,
            permissionHelper = permissions,
            gameUpdateBus = mockk(relaxed = true),
            emulatorResolver = mockk(relaxed = true),
            fileAccessLayer = mockk(relaxed = true),
            socialRepository = lazyMock(),
            saveRecoveryGate = SaveRecoveryGate(),
            reconcileAchievementsOnSessionEndUseCase = lazyMock(),
            savePathAuthority = mockk(relaxed = true),
            sessionSaveFinalizer = mockk { coEvery { finalize(any()) } returns SessionSaveOutcome.NothingToSave },
            sessionEndNotices = mockk(relaxed = true),
            sessionScreenshotScanner = mockk(relaxed = true),
            streamClaimReleaser = lazyMock(),
            processUptime = mockk { every { sinceStartMs() } returns ProcessUptime.VERDICT_GRACE_MS }
        )
    }

    private inline fun <reified T : Any> lazyMock(): dagger.Lazy<T> {
        val instance = mockk<T>(relaxed = true)
        return dagger.Lazy<T> { instance }
    }

    private fun begin(emulatorPackage: String) = tracker().apply { startSession(GAME_ID, emulatorPackage) }

    private suspend fun PlaySessionTracker.afterRestart(): PlaySessionTracker {
        val session = activeSession.value!!
        coEvery { preferences.getPersistedSession() } returns PersistedSession(
            gameId = session.gameId, emulatorPackage = session.emulatorPackage, startTime = session.startTime,
            coreName = null, isHardcore = false
        )
        return tracker().apply { checkOrphanedSession() }
    }

    private fun PlaySessionTracker.goOn(ms: Long) {
        repeat(4) {
            wall += ms / 4
            boot += ms / 4
            ask()
        }
    }

    private fun PlaySessionTracker.ask() {
        told += playTimeSoFar(activeSession.value!!)
    }

    private fun happens(signal: UsageSignal) {
        events += UsageRecord(wall, signal, if (signal.isOfGame) "Game" else "")
    }

    private fun moveClock(ms: Long, androidShiftsItsRecords: Boolean) {
        wall += ms
        if (androidShiftsItsRecords) events.replaceAll { it.copy(at = it.at + ms) }
    }

    private suspend fun PlaySessionTracker.endAndCompare(): PlayTime? {
        val session = activeSession.value!!
        ask()
        markSaveObserved()
        endSession(stopService = false)

        val (finished, final) = recorded.single()
        assertEquals(told.last(), final)
        assertEquals(session.startTime, finished.startTime)
        assertEquals(session.startTime, Instant.ofEpochMilli(session.startTime.toEpochMilli()))
        val values = told.filterNotNull()
        values.zipWithNext { earlier, later -> assertTrue("$later after $earlier", later.activeMs >= earlier.activeMs) }
        values.zipWithNext { earlier, later -> assertTrue("$later after $earlier", later.totalMs >= earlier.totalMs) }
        return final
    }

    @Test
    fun `an external game with sleep, a trip elsewhere and a hold`() = runTest {
        val tracker = begin(EMULATOR)
        happens(UsageSignal.GAME_IN_FRONT)
        tracker.goOn(20 * MINUTE)
        happens(UsageSignal.SCREEN_OFF)
        tracker.goOn(6 * HOUR)
        happens(UsageSignal.SCREEN_ON)
        tracker.goOn(4 * MINUTE)
        happens(UsageSignal.GAME_LEFT)
        tracker.goOn(MINUTE)
        tracker.holdWhileAway {}
        tracker.goOn(2 * MINUTE)
        tracker.onGameReturned()
        happens(UsageSignal.GAME_IN_FRONT)
        tracker.goOn(8 * MINUTE)
        happens(UsageSignal.GAME_LEFT)
        tracker.holdWhileAway {}
        tracker.goOn(4 * MINUTE)

        assertEquals(PlayTime(6 * HOUR + 35 * MINUTE, 32 * MINUTE, measured = true), tracker.endAndCompare())
    }

    @Test
    fun `a built-in game with pauses, spectating and a restart of Argosy`() = runTest {
        val before = begin(BUILTIN)
        before.goOn(10 * MINUTE)
        before.onBuiltInGamePaused()
        before.goOn(HOUR)
        before.onBuiltInGameResumed()
        before.goOn(6 * MINUTE)
        before.onSpectatingChanged(true)
        before.goOn(12 * MINUTE)
        before.onSpectatingChanged(false)
        before.goOn(4 * MINUTE)

        val after = before.afterRestart()
        after.goOn(2 * MINUTE)
        after.onBuiltInGameResumed()
        after.goOn(8 * MINUTE)

        assertEquals(PlayTime(HOUR + 42 * MINUTE, 28 * MINUTE, measured = false), after.endAndCompare())
    }

    @Test
    fun `an external game with a restart of Argosy`() = runTest {
        val before = begin(EMULATOR)
        happens(UsageSignal.GAME_IN_FRONT)
        before.goOn(20 * MINUTE)

        val after = before.afterRestart()
        after.goOn(20 * MINUTE)

        assertEquals(PlayTime(40 * MINUTE, 40 * MINUTE, measured = true), after.endAndCompare())
    }

    @Test
    fun `a clock that jumps, both ways and with both players`() = runTest {
        for (emulator in listOf(EMULATOR, BUILTIN)) {
            listOf(events, told, recorded).forEach { it.clear() }
            val tracker = begin(emulator)
            happens(UsageSignal.GAME_IN_FRONT)
            tracker.goOn(12 * MINUTE)
            moveClock(-5 * HOUR, androidShiftsItsRecords = true)
            tracker.goOn(12 * MINUTE)
            moveClock(90 * 24 * HOUR, androidShiftsItsRecords = true)
            tracker.goOn(12 * MINUTE)

            assertEquals(PlayTime(36 * MINUTE, 36 * MINUTE, measured = true), tracker.endAndCompare())
        }
    }

    @Test
    fun `a clock nudged back by less than Android corrects for never takes play time back`() = runTest {
        val tracker = begin(EMULATOR)
        happens(UsageSignal.GAME_IN_FRONT)
        tracker.goOn(12 * MINUTE)
        moveClock(-1_500, androidShiftsItsRecords = false)
        tracker.ask()
        tracker.goOn(1_000)

        assertEquals(12 * MINUTE, told.last()?.activeMs)
        tracker.goOn(MINUTE)
        assertTrue(tracker.endAndCompare()!!.activeMs > 12 * MINUTE)
        assertTrue(told.none { it == null })
    }

    @Test
    fun `usage access that comes and goes reads as not measured in both`() = runTest {
        val tracker = begin(EMULATOR)
        happens(UsageSignal.GAME_IN_FRONT)
        tracker.goOn(8 * MINUTE)
        access = false
        tracker.goOn(8 * MINUTE)

        assertEquals(List(4) { null }, told.takeLast(4))
        assertEquals(null, tracker.endAndCompare())
    }

    private companion object {
        const val GAME_ID = 7L
        const val EMULATOR = "test.emulator"
        const val BUILTIN = EmulatorRegistry.BUILTIN_PACKAGE
        const val MINUTE = 60_000L
        const val HOUR = 60 * MINUTE
    }
}
