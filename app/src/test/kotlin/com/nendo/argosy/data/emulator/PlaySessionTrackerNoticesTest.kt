package com.nendo.argosy.data.emulator

import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.preferences.PersistedSession
import com.nendo.argosy.data.preferences.SessionPreferencesRepository
import com.nendo.argosy.data.repository.SaveCacheManager
import com.nendo.argosy.data.repository.SaveSyncResult
import com.nendo.argosy.data.sync.SaveRecoveryGate
import com.nendo.argosy.data.sync.SaveVersion
import com.nendo.argosy.data.sync.SaveVersionKeys
import com.nendo.argosy.domain.usecase.save.SyncSaveOnSessionEndUseCase
import com.nendo.argosy.domain.usecase.state.StateSyncResult
import com.nendo.argosy.domain.usecase.state.SyncStatesOnSessionEndUseCase
import com.nendo.argosy.util.PermissionHelper
import com.nendo.argosy.util.ProcessUptime
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class PlaySessionTrackerNoticesTest {
    private val gameId = 7L
    private val emulatorPackage = "test.emulator"

    private val gameDao: GameDao = mockk(relaxed = true)
    private val sessionPreferences: SessionPreferencesRepository = mockk(relaxed = true)
    private val permissionHelper: PermissionHelper = mockk(relaxed = true)
    private val sessionSaveFinalizer: SessionSaveFinalizer = mockk()
    private val notices: SessionEndNotices = mockk(relaxed = true)
    private val screenshotScanner: SessionScreenshotScanner = mockk(relaxed = true)
    private val processUptime: ProcessUptime = mockk()
    private val meter: PlayTimeMeter = mockk(relaxed = true)
    private val recorder: PlaySessionRecorder = mockk(relaxed = true)
    private val stateSync: SyncStatesOnSessionEndUseCase = mockk {
        coEvery { this@mockk.invoke(any(), any(), any()) } returns StateSyncResult.NoStatesFound
    }
    private val french = SaveVersion(gameId, 62L)
    private val sessionVersions: SessionVersions = mockk(relaxed = true) {
        coEvery { versionOf(gameId, null) } returns SaveVersionKeys.mainOf(gameId)
        coEvery { versionOf(gameId, FRENCH_ROW) } returns french
    }

    private val persisted = PersistedSession(
        gameId = gameId,
        emulatorPackage = emulatorPackage,
        startTime = Instant.now(),
        coreName = null,
        isHardcore = false
    )

    @Before
    fun setup() {
        coEvery { gameDao.getById(any()) } returns null
        every { meter.measure(any(), any()) } returns PLAYED
        every { meter.measureRecovered(any(), any()) } returns PLAYED
        coEvery { recorder.record(any(), any()) } answers {
            if (secondArg<PlayTime?>() == null) SessionRecord.NOT_MEASURED else SessionRecord.RECORDED
        }
        coEvery { sessionPreferences.getPersistedSession() } returns null
        every { processUptime.sinceStartMs() } returns ProcessUptime.VERDICT_GRACE_MS
    }

    private inline fun <reified T : Any> lazyMock(): dagger.Lazy<T> {
        val instance = mockk<T>(relaxed = true)
        return dagger.Lazy<T> { instance }
    }

    private fun tracker() = PlaySessionTracker(
        application = mockk(relaxed = true),
        gameDao = gameDao,
        sessionVersions = sessionVersions,
        playTimeMeter = meter,
        playSessionRecorder = recorder,
        syncStatesOnSessionEndUseCase = dagger.Lazy { stateSync },
        saveSyncRepository = lazyMock(),
        romMRepository = lazyMock(),
        sessionPreferences = sessionPreferences,
        permissionHelper = permissionHelper,
        gameUpdateBus = mockk(relaxed = true),
        emulatorResolver = mockk(relaxed = true),
        fileAccessLayer = mockk(relaxed = true),
        socialRepository = lazyMock(),
        saveRecoveryGate = SaveRecoveryGate(),
        reconcileAchievementsOnSessionEndUseCase = lazyMock(),
        savePathAuthority = mockk(relaxed = true),
        sessionSaveFinalizer = sessionSaveFinalizer,
        sessionEndNotices = notices,
        sessionScreenshotScanner = screenshotScanner,
        streamClaimReleaser = lazyMock(),
        processUptime = processUptime
    )

    @Test
    fun `a session too short to count is not recorded as play but its save is still checked`() = runTest {
        coEvery { sessionSaveFinalizer.finalize(any()) } returns SessionSaveOutcome.NothingToSave

        trackerWithLiveSession().endSession(stopService = false)

        coVerify(exactly = 0) { recorder.record(any(), any()) }
        coVerify(exactly = 1) { sessionSaveFinalizer.finalize(any()) }
    }

    @Test
    fun `a session with no measured time still finalizes its save and states and gives the same result`() = runTest {
        val synced = SessionSaveOutcome.Synced(
            SaveCacheManager.CacheResult.Created(timestamp = 1L), SyncSaveOnSessionEndUseCase.Result.Uploaded(), conflictId = null
        )
        coEvery { sessionSaveFinalizer.finalize(any()) } returns synced
        val startTime = Instant.now().minusSeconds(600)
        val results = listOf(PLAYED, null).map { playTime ->
            every { meter.measure(any(), any()) } returns playTime
            trackerWithLiveSession(startTime).endSession(stopService = false)
        }

        assertEquals(listOf(SessionEndResult.Success, SessionEndResult.Success), results)
        coVerify(exactly = 2) { sessionSaveFinalizer.finalize(match { it.gameId == gameId && it.startTime == startTime }) }
        coVerify(exactly = 2) { stateSync.invoke(SaveVersionKeys.mainOf(gameId), emulatorPackage, any()) }
        coVerify(exactly = 2) { screenshotScanner.queueSessionScreenshots(gameId, emulatorPackage, startTime, any()) }
        coVerify(exactly = 2) { sessionPreferences.clearActiveSession(startTime) }
        coVerify(exactly = 1) { recorder.addPlayTime(gameId, PLAYED.activeMs) }
    }

    @Test
    fun `a session with no measured time says so once it ends, and a measured one doesn't`() = runTest {
        coEvery { sessionSaveFinalizer.finalize(any()) } returns SessionSaveOutcome.NothingToSave
        val startTime = Instant.now().minusSeconds(600)
        val told = mutableListOf<String>()

        val measured = trackerWithLiveSession(startTime)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { measured.uncountedSessions.collect { told += "measured" } }
        measured.endSession(stopService = false)

        every { meter.measure(any(), any()) } returns null
        val uncounted = trackerWithLiveSession(startTime)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { uncounted.uncountedSessions.collect { told += "uncounted" } }
        uncounted.endSession(stopService = false)

        assertEquals(listOf("uncounted"), told)
    }

    @Test
    fun `a killed session with no measured time is still recovered`() = runTest {
        coEvery { sessionSaveFinalizer.finalize(any()) } returns SessionSaveOutcome.NothingToSave
        every { meter.measureRecovered(any(), any()) } returns null
        coEvery { sessionPreferences.getPersistedSession() } returns persisted.copy(startTime = Instant.now().minusSeconds(600))
        every { permissionHelper.isPackageOnScreenOrRecent(any(), any(), any()) } returns false

        tracker().checkOrphanedSession()

        coVerify(exactly = 1) { sessionSaveFinalizer.finalize(any()) }
        coVerify(exactly = 1) { stateSync.invoke(any(), emulatorPackage, any()) }
        coVerify(exactly = 0) { recorder.addPlayTime(any(), any()) }
    }

    @Test
    fun `a session picked up after a restart goes on being timed`() = runTest {
        trackerWithLiveSession()

        coVerify(exactly = 1) { meter.resume(persisted.startTime, emulatorPackage) }
        coVerify(exactly = 0) { meter.start(any(), any()) }
    }

    @Test
    fun `a longer session, or a short one that wrote a save, is recorded as play`() = runTest {
        coEvery { sessionSaveFinalizer.finalize(any()) } returns SessionSaveOutcome.NothingToSave

        trackerWithLiveSession(startTime = Instant.now().minusSeconds(60)).endSession(stopService = false)
        coVerify(exactly = 1) { recorder.record(any(), any()) }

        trackerWithLiveSession().apply { markSaveObserved() }.endSession(stopService = false)
        coVerify(exactly = 2) { recorder.record(any(), any()) }
    }

    private suspend fun trackerWithLiveSession(startTime: Instant = persisted.startTime): PlaySessionTracker {
        coEvery { sessionPreferences.getPersistedSession() } returns persisted.copy(startTime = startTime)
        every { permissionHelper.isPackageOnScreenOrRecent(any(), any(), any()) } returns true
        val tracker = tracker()
        tracker.checkOrphanedSession()
        coEvery { sessionPreferences.getPersistedSession() } returns null
        return tracker
    }

    @Test
    fun `a live session end whose save could not be cached posts the not-kept notice`() = runTest {
        coEvery { sessionSaveFinalizer.finalize(any()) } returns SessionSaveOutcome.CacheFailed
        val tracker = trackerWithLiveSession()

        tracker.endSession(stopService = false)

        coVerify(exactly = 1) { notices.sessionSaveNotKept(gameId) }
        coVerify(exactly = 0) { notices.sessionSaveSynced(any(), any()) }
    }

    @Test
    fun `a live session end with no save for the game posts no notice and keeps no record`() = runTest {
        coEvery { sessionSaveFinalizer.finalize(any()) } returns SessionSaveOutcome.NothingToSave
        val tracker = trackerWithLiveSession()

        tracker.endSession(stopService = false)

        coVerify(exactly = 0) { notices.sessionSaveNotKept(any()) }
        coVerify(exactly = 0) { notices.sessionSaveSynced(any(), any()) }
        coVerify(exactly = 0) { sessionPreferences.keepSessionForRetry(any(), any()) }
    }

    @Test
    fun `a cancel while the not-kept notice posts counts the failed capture once`() = runTest {
        coEvery { sessionSaveFinalizer.finalize(any()) } returns SessionSaveOutcome.CacheFailed
        coEvery { notices.sessionSaveNotKept(gameId) } throws CancellationException("left")
        val tracker = trackerWithLiveSession()

        runCatching { tracker.endSession(stopService = false) }

        coVerify(exactly = 1) { sessionPreferences.keepSessionForRetry(any(), any()) }
    }

    @Test
    fun `a session cut short sends its states, never its save, and surfaces their conflict`() = runTest {
        val conflict = SyncSaveOnSessionEndUseCase.Result.Conflict(
            gameId, "test-emulator", null, SaveSyncResult.Conflict(gameId, Instant.EPOCH, Instant.EPOCH)
        )
        coEvery { sessionSaveFinalizer.finalizeStates(any()) } returns
            SessionSaveOutcome.Synced(SaveCacheManager.CacheResult.Absent, conflict, conflictId = 3L)
        val tracker = trackerWithLiveSession()

        tracker.cancelSession()
        withContext(Dispatchers.Default) {
            withTimeout(5_000L) { tracker.pendingSessionConflict.first { it != null } }
        }

        assertEquals(3L, tracker.pendingSessionConflict.value?.conflictId)
        coVerify(exactly = 0) { sessionSaveFinalizer.finalize(any()) }
    }

    @Test
    fun `a live session end whose save work throws posts no notice`() = runTest {
        coEvery { sessionSaveFinalizer.finalize(any()) } throws IOException("db")
        val tracker = trackerWithLiveSession()

        tracker.endSession(stopService = false)

        coVerify(exactly = 0) { notices.sessionSaveNotKept(any()) }
        coVerify(exactly = 0) { notices.sessionSaveSynced(any(), any()) }
        coVerify(exactly = 0) { notices.orphanSaveRecovered(any(), any()) }
    }

    @Test
    fun `sessionEnding holds through the save work and its conflict is pending when it clears`() = runTest {
        val tracker = trackerWithLiveSession()
        val conflict = SyncSaveOnSessionEndUseCase.Result.Conflict(
            gameId = gameId,
            emulatorId = "test-emulator",
            channelName = null,
            upload = SaveSyncResult.Conflict(gameId, Instant.EPOCH, Instant.EPOCH)
        )
        var endingDuringSave = false
        coEvery { sessionSaveFinalizer.finalize(any()) } coAnswers {
            endingDuringSave = tracker.sessionEnding.value
            SessionSaveOutcome.Synced(SaveCacheManager.CacheResult.Created(timestamp = 1L), conflict, conflictId = 1L)
        }
        val pendingWhenCleared = mutableListOf<SaveConflictEvent?>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            tracker.sessionEnding.drop(1).filter { !it }.collect {
                pendingWhenCleared += tracker.pendingSessionConflict.value
            }
        }

        tracker.endSession(stopService = false)

        assertTrue(endingDuringSave)
        assertEquals(gameId, pendingWhenCleared.single()?.gameId)
    }

    @Test
    fun `a live session end whose save synced posts the sync result`() = runTest {
        val uploaded = SyncSaveOnSessionEndUseCase.Result.Uploaded()
        coEvery { sessionSaveFinalizer.finalize(any()) } returns
            SessionSaveOutcome.Synced(SaveCacheManager.CacheResult.Created(timestamp = 1L), uploaded, conflictId = null)
        val tracker = trackerWithLiveSession()

        tracker.endSession(stopService = false)

        coVerify(exactly = 1) { notices.sessionSaveSynced(gameId, uploaded) }
        coVerify(exactly = 0) { notices.sessionSaveNotKept(any()) }
    }

    @Test
    fun `a session end with only a persisted record reports through orphan recovery`() = runTest {
        val outcome = SessionSaveOutcome.Synced(
            SaveCacheManager.CacheResult.Created(timestamp = 1L),
            SyncSaveOnSessionEndUseCase.Result.Queued,
            conflictId = null
        )
        coEvery { sessionSaveFinalizer.finalize(any()) } returns outcome
        coEvery { sessionPreferences.getPersistedSession() } returns persisted

        tracker().endSession(stopService = false)

        coVerify(exactly = 1) { notices.orphanSaveRecovered(gameId, outcome) }
        coVerify(exactly = 0) { notices.sessionSaveSynced(any(), any()) }
        coVerify(exactly = 0) { notices.sessionSaveNotKept(any()) }
    }

    @Test
    fun `startup recovery of a killed session scans no screenshots, since its end is unknown`() = runTest {
        coEvery { sessionSaveFinalizer.finalize(any()) } returns SessionSaveOutcome.NothingToSave
        coEvery { sessionPreferences.getPersistedSession() } returns persisted
        every { permissionHelper.isPackageOnScreenOrRecent(any(), any(), any()) } returns false

        tracker().checkOrphanedSession()

        coVerify(exactly = 0) { screenshotScanner.queueSessionScreenshots(any(), any(), any(), any()) }
    }

    @Test
    fun `a live session end scans the session's window for screenshots`() = runTest {
        coEvery { sessionSaveFinalizer.finalize(any()) } returns SessionSaveOutcome.NothingToSave
        val tracker = trackerWithLiveSession()

        tracker.endSession(stopService = false)

        coVerify(exactly = 1) {
            screenshotScanner.queueSessionScreenshots(gameId, persisted.emulatorPackage, persisted.startTime, any())
        }
    }

    @Test
    fun `a failing screenshot scan does not change how the session end turns out`() = runTest {
        val uploaded = SyncSaveOnSessionEndUseCase.Result.Uploaded()
        coEvery { sessionSaveFinalizer.finalize(any()) } returns
            SessionSaveOutcome.Synced(SaveCacheManager.CacheResult.Created(timestamp = 1L), uploaded, conflictId = null)
        coEvery { screenshotScanner.queueSessionScreenshots(any(), any(), any(), any()) } throws IOException("disk")
        val tracker = trackerWithLiveSession()

        tracker.endSession(stopService = false)

        coVerify(exactly = 1) { notices.sessionSaveSynced(gameId, uploaded) }
    }

    @Test
    fun `an orphan check with usage stats unavailable keeps the session open and archives nothing`() = runTest {
        coEvery { sessionPreferences.getPersistedSession() } returns persisted
        every { permissionHelper.isPackageOnScreenOrRecent(any(), any(), any()) } returns null
        val tracker = tracker()

        tracker.checkOrphanedSession()

        assertEquals(gameId, tracker.activeSession.value?.gameId)
        coVerify(exactly = 0) { sessionSaveFinalizer.finalize(any()) }
        coVerify(exactly = 0) { notices.orphanSaveRecovered(any(), any()) }
    }

    @Test
    fun `an orphan check whose emulator is reported gone recovers the save`() = runTest {
        coEvery { sessionSaveFinalizer.finalize(any()) } returns SessionSaveOutcome.NothingToSave
        coEvery { sessionPreferences.getPersistedSession() } returns persisted
        every { permissionHelper.isPackageOnScreenOrRecent(any(), any(), any()) } returns false
        val tracker = tracker()

        tracker.checkOrphanedSession()

        assertNull(tracker.activeSession.value)
        coVerify(exactly = 1) { sessionSaveFinalizer.finalize(any()) }
    }

    @Test
    fun `an orphan check inside the process-start grace keeps a session whose emulator is reported gone`() = runTest {
        coEvery { sessionSaveFinalizer.finalize(any()) } returns SessionSaveOutcome.NothingToSave
        coEvery { sessionPreferences.getPersistedSession() } returns persisted
        every { permissionHelper.isPackageOnScreenOrRecent(any(), any(), any()) } returns false
        every { processUptime.sinceStartMs() } returns 1_000L
        val tracker = tracker()

        tracker.checkOrphanedSession()

        assertNull(tracker.activeSession.value)
        coVerify(exactly = 0) { sessionSaveFinalizer.finalize(any()) }
        coVerify(exactly = 0) { sessionPreferences.clearActiveSession(any()) }
        coVerify(exactly = 0) { sessionPreferences.keepSessionForRetry(any(), any()) }
        coVerify(exactly = 0) { notices.orphanSaveRecovered(any(), any()) }
    }

    @Test
    fun `an orphan kept by the grace is ended by the recheck once the grace has passed`() = runTest {
        coEvery { sessionSaveFinalizer.finalize(any()) } returns SessionSaveOutcome.NothingToSave
        coEvery { sessionPreferences.getPersistedSession() } returns persisted
        every { permissionHelper.isPackageOnScreenOrRecent(any(), any(), any()) } returns false
        every { processUptime.sinceStartMs() } returnsMany listOf(
            ProcessUptime.VERDICT_GRACE_MS - 1,
            ProcessUptime.VERDICT_GRACE_MS
        )
        val tracker = tracker()

        tracker.checkOrphanedSession()

        coVerify(exactly = 1, timeout = 5_000L) { sessionSaveFinalizer.finalize(any()) }
        assertNull(tracker.activeSession.value)
    }

    @Test
    fun `an orphan kept by the grace resumes on the recheck when the emulator shows up`() = runTest {
        coEvery { sessionPreferences.getPersistedSession() } returns persisted
        every { permissionHelper.isPackageOnScreenOrRecent(any(), any(), any()) } returnsMany listOf(false, true)
        every { processUptime.sinceStartMs() } returnsMany listOf(
            ProcessUptime.VERDICT_GRACE_MS - 1,
            ProcessUptime.VERDICT_GRACE_MS
        )
        val tracker = tracker()

        tracker.checkOrphanedSession()

        withContext(Dispatchers.Default) {
            withTimeout(5_000L) { tracker.activeSession.first { it != null } }
        }
        assertEquals(gameId, tracker.activeSession.value?.gameId)
        coVerify(exactly = 0) { sessionSaveFinalizer.finalize(any()) }
    }

    @Test
    fun `a hardcore answer for another version of the game leaves the session alone`() = runTest {
        val tracker = trackerWithLiveSession()

        tracker.updateSessionHardcore(gameId, variantFileId = 40L, isHardcore = true)
        withContext(Dispatchers.Default) { delay(300L) }
        assertEquals(false, tracker.activeSession.value?.isHardcore)

        tracker.updateSessionHardcore(gameId, variantFileId = null, isHardcore = true)
        withContext(Dispatchers.Default) {
            withTimeout(5_000L) { tracker.activeSession.first { it?.isHardcore == true } }
        }
    }

    @Test
    fun `a matching session resumes when usage stats cannot answer`() = runTest {
        val tracker = trackerWithLiveSession()
        every { permissionHelper.isPackageOnScreenOrRecent(any(), any(), any()) } returns null

        assertTrue(tracker.canResumeSession(gameId))
    }

    @Test
    fun `a matching session does not resume once usage stats report the emulator gone`() = runTest {
        val tracker = trackerWithLiveSession()
        every { permissionHelper.isPackageOnScreenOrRecent(any(), any(), any()) } returns false

        assertFalse(tracker.canResumeSession(gameId))
    }

    @Test
    fun `an orphan recovery whose save work throws posts no notice`() = runTest {
        coEvery { sessionSaveFinalizer.finalize(any()) } throws IOException("db")
        coEvery { sessionPreferences.getPersistedSession() } returns persisted

        tracker().endSession(stopService = false)

        coVerify(exactly = 0) { notices.orphanSaveRecovered(any(), any()) }
        coVerify(exactly = 0) { notices.sessionSaveNotKept(any()) }
    }

    @Test
    fun `a version's session ends like the main one's, with its own save, states and conflict`() = runTest {
        val conflict = SyncSaveOnSessionEndUseCase.Result.Conflict(
            gameId, "test-emulator", null, SaveSyncResult.Conflict(gameId, Instant.EPOCH, Instant.EPOCH)
        )
        coEvery { sessionSaveFinalizer.finalize(any()) } returns
            SessionSaveOutcome.Synced(SaveCacheManager.CacheResult.Created(timestamp = 1L), conflict, conflictId = 4L)
        coEvery { sessionPreferences.getPersistedSession() } returns persisted.copy(variantFileId = FRENCH_ROW)
        every { permissionHelper.isPackageOnScreenOrRecent(any(), any(), any()) } returns true
        val tracker = tracker().apply { checkOrphanedSession() }

        tracker.endSession(stopService = false)

        coVerify(exactly = 1) { sessionSaveFinalizer.finalize(match { it.variantFileId == FRENCH_ROW }) }
        coVerify(exactly = 1) { stateSync.invoke(french, emulatorPackage, any()) }
        assertEquals(french, tracker.pendingSessionConflict.value?.version)
    }

    @Test
    fun `a version's session left behind by a crash is recovered for that version`() = runTest {
        coEvery { sessionSaveFinalizer.finalize(any()) } returns SessionSaveOutcome.NothingToSave
        coEvery { sessionPreferences.getPersistedSession() } returns persisted.copy(variantFileId = FRENCH_ROW)
        every { permissionHelper.isPackageOnScreenOrRecent(any(), any(), any()) } returns false

        tracker().checkOrphanedSession()

        coVerify(exactly = 1) { sessionSaveFinalizer.finalize(match { it.variantFileId == FRENCH_ROW }) }
        coVerify(exactly = 1) { stateSync.invoke(french, emulatorPackage, any()) }
    }

    @Test
    fun `quitting a version caches its save and states before the core goes`() = runTest {
        coEvery { sessionSaveFinalizer.cacheForQuit(any()) } returns SaveCacheManager.CacheResult.Created(timestamp = 1L)
        coEvery { sessionPreferences.getPersistedSession() } returns persisted.copy(variantFileId = FRENCH_ROW)
        every { permissionHelper.isPackageOnScreenOrRecent(any(), any(), any()) } returns true
        val tracker = tracker().apply { checkOrphanedSession() }

        assertTrue(tracker.cacheCurrentSessionForQuit()?.success == true)
        tracker.cacheCurrentSessionStatesForQuit()

        coVerify(exactly = 1) { sessionSaveFinalizer.cacheForQuit(match { it.variantFileId == FRENCH_ROW }) }
        coVerify(exactly = 1) { stateSync.invoke(french, emulatorPackage, false) }
    }

    private companion object {
        const val FRENCH_ROW = 40L
        val PLAYED = PlayTime(totalMs = 600_000L, activeMs = 540_000L, measured = true)
    }
}
