package com.nendo.argosy.ui.screens.common

import com.nendo.argosy.data.emulator.ActiveSession
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.EmulatorResolver
import com.nendo.argosy.data.emulator.GameLauncher
import com.nendo.argosy.data.emulator.LaunchProgressTracker
import com.nendo.argosy.data.emulator.PlaySessionTracker
import com.nendo.argosy.data.emulator.SavePathRegistry
import com.nendo.argosy.data.emulator.SavePathValidator
import com.nendo.argosy.data.emulator.SessionEndResult
import com.nendo.argosy.data.preferences.AppPreferences
import com.nendo.argosy.data.preferences.AppPreferencesRepository
import com.nendo.argosy.data.preferences.SyncPreferences
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.sync.SaveLookup
import com.nendo.argosy.domain.model.SyncProgress
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import com.nendo.argosy.data.emulator.background.KeepAlivePolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Duration
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class SessionEndCoordinatorTest {
    private val emulatorPackage = "com.example.testemulator"
    private val emulatorId = "test-emulator"
    private val session = ActiveSession(gameId = 7L, startTime = Instant.EPOCH, emulatorPackage = emulatorPackage)

    private val playSessionTracker: PlaySessionTracker = mockk(relaxed = true)
    private val emulatorResolver: EmulatorResolver = mockk(relaxed = true)
    private val appPreferencesRepository: AppPreferencesRepository = mockk(relaxed = true)
    private val syncPreferencesRepository: SyncPreferencesRepository = mockk(relaxed = true)
    private val savePathValidator: SavePathValidator = mockk(relaxed = true)
    private val syncPreferences = MutableStateFlow(SyncPreferences(saveSyncEnabled = true))
    private val appPreferences = MutableStateFlow(AppPreferences(closeEmulatorOnSessionEnd = true))
    private val activeSession = MutableStateFlow<ActiveSession?>(session)
    private val gameLauncher: GameLauncher = mockk(relaxed = true)
    private val launchLive = MutableStateFlow(false)
    private val launchProgressTracker: LaunchProgressTracker = mockk(relaxed = true) {
        every { launchLive } returns this@SessionEndCoordinatorTest.launchLive
    }

    @Before
    fun setup() {
        Dispatchers.setMain(StandardTestDispatcher())
        mockkObject(SavePathRegistry)
        mockkObject(EmulatorRegistry)
        every { SavePathRegistry.canSyncWithSettings(emulatorId, true, any()) } returns true
        every { SavePathRegistry.canSyncWithSettings(emulatorId, false, any()) } returns false
        every { playSessionTracker.activeSession } returns activeSession
        every { playSessionTracker.getSessionDuration() } returns Duration.ofMinutes(10)
        every { playSessionTracker.sawSaveActivity() } returns false
        every { playSessionTracker.sawStartupWrite() } returns false
        coEvery { emulatorResolver.resolveEmulatorId(emulatorPackage) } returns emulatorId
        every { syncPreferencesRepository.preferences } returns syncPreferences
        every { appPreferencesRepository.preferences } returns appPreferences
        coEvery { savePathValidator.validateAccess(emulatorId, emulatorPackage) } returns SavePathValidator.Result.Valid
        coEvery { playSessionTracker.endSession() } returns SessionEndResult.Success
    }

    @After
    fun tearDown() {
        unmockkObject(SavePathRegistry)
        unmockkObject(EmulatorRegistry)
        Dispatchers.resetMain()
    }

    private val keepAlivePolicy: KeepAlivePolicy = mockk(relaxed = true)

    private fun coordinator() = SessionEndCoordinator(
        application = mockk(relaxed = true),
        playSessionTracker = playSessionTracker,
        emulatorResolver = emulatorResolver,
        appPreferencesRepository = appPreferencesRepository,
        syncPreferencesRepository = syncPreferencesRepository,
        gameRepository = mockk(relaxed = true) { coEvery { getById(any()) } returns null },
        savePathValidator = savePathValidator,
        gameLauncher = gameLauncher,
        launchProgressTracker = launchProgressTracker,
        keepAlivePolicy = keepAlivePolicy
    )

    @Test
    fun `an emulator Argosy can keep alive waits before its session ends`() = runTest {
        coEvery { keepAlivePolicy.keepsAlive(emulatorPackage) } returns true

        assertTrue(coordinator().holdsWhileAway(emulatorPackage))
    }

    @Test
    fun `an emulator Argosy cannot keep alive also waits before its session ends`() = runTest {
        coEvery { keepAlivePolicy.keepsAlive(emulatorPackage) } returns false

        assertTrue(coordinator().holdsWhileAway(emulatorPackage))
    }

    @Test
    fun `a built-in game never goes on hold when the player returns to Argosy`() = runTest {
        coEvery { keepAlivePolicy.keepsAlive(EmulatorRegistry.BUILTIN_PACKAGE) } returns true

        assertFalse(coordinator().holdsWhileAway(EmulatorRegistry.BUILTIN_PACKAGE))
    }

    private fun TestScope.recordRunning(coordinator: SessionEndCoordinator): List<Boolean> {
        val values = mutableListOf<Boolean>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            coordinator.sessionEndRunning.toList(values)
        }
        return values
    }

    private fun TestScope.recordOverlay(coordinator: SessionEndCoordinator): List<SyncOverlayState?> {
        val values = mutableListOf<SyncOverlayState?>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            coordinator.syncOverlayState.toList(values)
        }
        return values
    }

    @Test
    fun `a very short session that wrote a save while starting ends in full, so the save is kept`() = runTest {
        every { playSessionTracker.getSessionDuration() } returns Duration.ofSeconds(18)
        every { playSessionTracker.sawStartupWrite() } returns true

        coordinator().endClosedSession().join()

        coVerify(exactly = 1) { playSessionTracker.endSession() }
        verify(exactly = 0) { playSessionTracker.cancelSession() }
    }

    @Test
    fun `a very short session that wrote nothing is cancelled`() = runTest {
        every { playSessionTracker.getSessionDuration() } returns Duration.ofSeconds(18)

        coordinator().endClosedSession().join()

        coVerify(exactly = 0) { playSessionTracker.endSession() }
        verify(exactly = 1) { playSessionTracker.cancelSession() }
    }

    @Test
    fun `a clean session end publishes no overlay`() = runTest {
        val coordinator = coordinator()
        val overlay = recordOverlay(coordinator)

        coordinator.endClosedSession().join()

        coVerify(exactly = 1) { playSessionTracker.endSession() }
        assertEquals(listOf<SyncOverlayState?>(null), overlay)
    }

    @Test
    fun `a failed session end publishes no overlay`() = runTest {
        coEvery { playSessionTracker.endSession() } returns SessionEndResult.Error("Failed to cache save")
        val coordinator = coordinator()
        val overlay = recordOverlay(coordinator)

        coordinator.endClosedSession().join()

        coVerify(exactly = 1) { playSessionTracker.endSession() }
        assertEquals(listOf<SyncOverlayState?>(null), overlay)
    }

    @Test
    fun `session end running covers exactly the synced session end`() = runTest {
        val coordinator = coordinator()
        val running = recordRunning(coordinator)
        var runningDuringEnd: Boolean? = null
        coEvery { playSessionTracker.endSession() } coAnswers {
            runningDuringEnd = coordinator.sessionEndRunning.value
            SessionEndResult.Success
        }

        coordinator.endClosedSession().join()

        assertEquals(true, runningDuringEnd)
        assertEquals(listOf(false, true, false), running)
    }

    @Test
    fun `a short session never reports a running session end`() = runTest {
        every { playSessionTracker.getSessionDuration() } returns Duration.ofSeconds(5)
        val coordinator = coordinator()
        val running = recordRunning(coordinator)

        coordinator.endClosedSession().join()

        verify(exactly = 1) { playSessionTracker.cancelSession() }
        coVerify(exactly = 0) { playSessionTracker.endSession() }
        assertEquals(listOf(false), running)
    }

    @Test
    fun `an unresolved emulator or sync turned off never reports a running session end`() = runTest {
        val coordinator = coordinator()
        val running = recordRunning(coordinator)

        coEvery { emulatorResolver.resolveEmulatorId(emulatorPackage) } returns null
        coordinator.endClosedSession().join()
        coEvery { emulatorResolver.resolveEmulatorId(emulatorPackage) } returns emulatorId
        syncPreferences.value = SyncPreferences(saveSyncEnabled = false)
        appPreferences.value = AppPreferences()
        coordinator.endClosedSession().join()

        coVerify(exactly = 2) { playSessionTracker.endSession() }
        assertEquals(listOf(false), running)
    }

    @Test
    fun `running clears when the session end throws`() = runTest {
        coEvery { playSessionTracker.endSession() } throws IllegalStateException("capture failed")
        val coordinator = coordinator()
        val running = recordRunning(coordinator)

        coordinator.endClosedSession().join()

        assertEquals(listOf(false, true, false), running)
        assertNull(coordinator.syncOverlayState.value)
        verify(exactly = 1) { playSessionTracker.endSessionInBackground() }
    }

    @Test
    fun `permission required publishes the blocked prompt and ends the session only once answered`() = runTest {
        coEvery { savePathValidator.validateAccess(emulatorId, emulatorPackage) } returns
            SavePathValidator.Result.PermissionRequired
        val coordinator = coordinator()
        val running = recordRunning(coordinator)

        coordinator.endClosedSession().join()

        val prompt = coordinator.syncOverlayState.value
        assertNotNull(prompt)
        assertTrue(prompt!!.syncProgress is SyncProgress.BlockedReason.PermissionRequired)
        coVerify(exactly = 0) { playSessionTracker.endSession() }

        prompt.onSkip!!.invoke()
        advanceUntilIdle()

        assertNull(coordinator.syncOverlayState.value)
        coVerify(exactly = 1) { playSessionTracker.endSession() }
        assertEquals(listOf(false), running)
    }

    @Test
    fun `an unreadable save publishes access denied`() = runTest {
        val coordinator = coordinator()
        val running = recordRunning(coordinator)
        coEvery { playSessionTracker.endSession() } returns
            SessionEndResult.SaveUnreadable(SaveLookup.Unreadable("/saves/test"), emulatorId)

        coordinator.endClosedSession().join()

        val prompt = coordinator.syncOverlayState.value
        assertTrue(prompt?.syncProgress is SyncProgress.BlockedReason.AccessDenied)
        assertEquals("/saves/test", (prompt!!.syncProgress as SyncProgress.BlockedReason.AccessDenied).path)
        assertEquals(listOf(false, true, false), running)
        assertFalse(coordinator.sessionEndRunning.value)
    }

    @Test
    fun `a save Sigil found damaged names the file instead of blaming access`() = runTest {
        val coordinator = coordinator()
        coEvery { playSessionTracker.endSession() } returns
            SessionEndResult.SaveUnreadable(
                SaveLookup.Unreadable("/saves/test", damagedFile = "memcards/mcd001.ps2"), emulatorId
            )

        coordinator.endClosedSession().join()

        val reason = coordinator.syncOverlayState.value?.syncProgress
        assertTrue(reason is SyncProgress.BlockedReason.SaveDamaged)
        assertEquals("memcards/mcd001.ps2", (reason as SyncProgress.BlockedReason.SaveDamaged).file)
    }

    @Test
    fun `a game without a save id says so instead of blaming access`() = runTest {
        val coordinator = coordinator()
        coEvery { playSessionTracker.endSession() } returns
            SessionEndResult.SaveUnreadable(SaveLookup.Unreadable("/saves/test", missingSaveId = true), emulatorId)

        coordinator.endClosedSession().join()

        val reason = coordinator.syncOverlayState.value?.syncProgress
        assertTrue("got $reason", reason is SyncProgress.BlockedReason.SaveIdMissing)
    }

    private fun endingClearsTheLiveSession(result: SessionEndResult) {
        every { EmulatorRegistry.getById(emulatorId) } returns mockk(relaxed = true)
        coEvery { playSessionTracker.endSession() } coAnswers {
            activeSession.value = null
            result
        }
    }

    @Test
    fun `an external emulator leaving its screen stays in the background unless the user closes emulators`() = runTest {
        every { EmulatorRegistry.getById(emulatorId) } returns mockk(relaxed = true)

        appPreferences.value = appPreferences.value.copy(closeEmulatorOnSessionEnd = false)
        assertFalse(coordinator().stopsAfterLeavingScreen(emulatorPackage))

        appPreferences.value = appPreferences.value.copy(closeEmulatorOnSessionEnd = true)
        assertTrue(coordinator().stopsAfterLeavingScreen(emulatorPackage))
    }

    @Test
    fun `a failed session end still stops the emulator the user closes on session end`() = runTest {
        endingClearsTheLiveSession(SessionEndResult.Error("Failed to cache save"))

        coordinator().endClosedSession().join()

        coVerify(timeout = 2_000) { gameLauncher.forceStopEmulator(emulatorPackage) }
    }

    @Test
    fun `a launch that waits on the session end still lets the closed emulator stop first`() = runTest {
        endingClearsTheLiveSession(SessionEndResult.Success)
        coEvery { playSessionTracker.endSession() } coAnswers {
            activeSession.value = null
            launchLive.value = true
            SessionEndResult.Success
        }
        val coordinator = coordinator()
        var runningAtStop: Boolean? = null
        coEvery { gameLauncher.forceStopEmulator(emulatorPackage) } coAnswers {
            runningAtStop = coordinator.sessionEndRunning.value
        }

        coordinator.endClosedSession().join()

        coVerify(exactly = 1) { gameLauncher.forceStopEmulator(emulatorPackage) }
        assertEquals(true, runningAtStop)
    }

    @Test
    fun `a launch already live when the session end starts leaves the emulator running`() = runTest {
        endingClearsTheLiveSession(SessionEndResult.Success)
        launchLive.value = true

        coordinator().endClosedSession().join()
        advanceUntilIdle()

        coVerify(exactly = 0) { gameLauncher.forceStopEmulator(any()) }
    }

    @Test
    fun `answering a permission prompt ends the session and then stops the emulator`() = runTest {
        coEvery { savePathValidator.validateAccess(emulatorId, emulatorPackage) } returns
            SavePathValidator.Result.PermissionRequired
        endingClearsTheLiveSession(SessionEndResult.Success)
        val coordinator = coordinator()

        coordinator.endClosedSession().join()
        coordinator.syncOverlayState.value!!.onSkip!!.invoke()
        advanceUntilIdle()

        coVerify(timeout = 2_000) { gameLauncher.forceStopEmulator(emulatorPackage) }
    }

    @Test
    fun `an unreadable save raises its prompt before running turns false`() = runTest {
        coEvery { playSessionTracker.endSession() } returns
            SessionEndResult.SaveUnreadable(SaveLookup.Unreadable("/saves/test"), emulatorId)
        val coordinator = coordinator()
        val overlayWhenIdle = mutableListOf<SyncOverlayState?>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            coordinator.sessionEndRunning.collect { running ->
                if (!running) overlayWhenIdle += coordinator.syncOverlayState.value
            }
        }

        coordinator.endClosedSession().join()

        assertEquals(2, overlayWhenIdle.size)
        assertTrue(overlayWhenIdle.last()?.syncProgress is SyncProgress.BlockedReason.AccessDenied)
    }

    @Test
    fun `a cancelled session end clears running and is not ended again in the background`() = runTest {
        coEvery { playSessionTracker.endSession() } coAnswers { awaitCancellation() }
        val coordinator = coordinator()

        val job = coordinator.endClosedSession()
        runCurrent()
        assertTrue(coordinator.sessionEndRunning.value)
        job.cancelAndJoin()

        assertFalse(coordinator.sessionEndRunning.value)
        assertTrue(job.isCancelled)
        verify(exactly = 0) { playSessionTracker.endSessionInBackground() }
    }

    @Test
    fun `a session of exactly the short-session limit is ended and synced`() = runTest {
        every { playSessionTracker.getSessionDuration() } returns Duration.ofSeconds(30)

        coordinator().endClosedSession().join()

        verify(exactly = 0) { playSessionTracker.cancelSession() }
        coVerify(exactly = 1) { playSessionTracker.endSession() }
    }
}
