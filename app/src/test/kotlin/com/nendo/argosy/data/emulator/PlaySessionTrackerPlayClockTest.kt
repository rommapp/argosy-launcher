package com.nendo.argosy.data.emulator

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Intent
import com.nendo.argosy.data.preferences.PersistedSession
import com.nendo.argosy.data.preferences.SessionPreferencesRepository
import com.nendo.argosy.data.preferences.SyncPreferences
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.sync.SaveRecoveryGate
import com.nendo.argosy.util.PermissionHelper
import com.nendo.argosy.util.ProcessUptime
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class PlaySessionTrackerPlayClockTest {
    private val start = Instant.now()
    private val application: Application = mockk(relaxed = true)
    private val receiver = slot<BroadcastReceiver>()
    private val sessionPreferences: SessionPreferencesRepository = mockk(relaxed = true)
    private val permissionHelper: PermissionHelper = mockk(relaxed = true)

    private inline fun <reified T : Any> lazyMock(): dagger.Lazy<T> {
        val instance = mockk<T>(relaxed = true)
        return dagger.Lazy<T> { instance }
    }

    private fun screen(action: String) = mockk<Intent> { every { this@mockk.action } returns action }

    private suspend fun trackerWithLiveSession(): PlaySessionTracker {
        every { application.registerReceiver(capture(receiver), any()) } returns null
        val syncPreferences = mockk<SyncPreferencesRepository> {
            every { preferences } returns kotlinx.coroutines.flow.flowOf(SyncPreferences())
        }
        val uptime = mockk<ProcessUptime> { every { sinceStartMs() } returns ProcessUptime.VERDICT_GRACE_MS }
        coEvery { sessionPreferences.getPersistedSession() } returns
            PersistedSession(gameId = 7L, emulatorPackage = "test.emulator", startTime = start, coreName = null, isHardcore = false)
        every { permissionHelper.isPackageOnScreenOrRecent(any(), any(), any()) } returns true
        val tracker = PlaySessionTracker(
            application = application,
            gameDao = mockk(relaxed = true),
            overlayWriter = mockk(relaxed = true),
            activeSaveRepository = mockk(relaxed = true),
            playSessionDao = mockk(relaxed = true),
            syncStatesOnSessionEndUseCase = lazyMock(),
            saveCacheManager = lazyMock(),
            saveSyncRepository = lazyMock(),
            romMRepository = lazyMock(),
            sessionPreferences = sessionPreferences,
            syncPreferencesRepository = syncPreferences,
            permissionHelper = permissionHelper,
            gameUpdateBus = mockk(relaxed = true),
            emulatorResolver = mockk(relaxed = true),
            fileAccessLayer = mockk(relaxed = true),
            socialRepository = lazyMock(),
            saveRecoveryGate = SaveRecoveryGate(),
            reconcileAchievementsOnSessionEndUseCase = lazyMock(),
            savePathAuthority = mockk(relaxed = true),
            sessionSaveFinalizer = mockk(relaxed = true),
            sessionEndNotices = mockk(relaxed = true),
            snapshotRouter = lazyMock(),
            sessionRecapFactsRecorder = mockk(relaxed = true),
            sessionScreenshotScanner = mockk(relaxed = true),
            streamClaimReleaser = lazyMock(),
            processUptime = uptime
        )
        tracker.checkOrphanedSession()
        coEvery { sessionPreferences.getPersistedSession() } returns null
        return tracker
    }

    @Test
    fun `the play clock starts with the session and moves later by the time the screen was off`() = runBlocking {
        val tracker = trackerWithLiveSession()
        withTimeout(5_000) { tracker.playClockStart.first { it == start } }

        receiver.captured.onReceive(application, screen(Intent.ACTION_SCREEN_OFF))
        Thread.sleep(SLEEP_MS)
        receiver.captured.onReceive(application, screen(Intent.ACTION_SCREEN_ON))

        val moved = withTimeout(5_000) { tracker.playClockStart.first { it != null && it != start } }!!
        assertTrue("moved $moved from $start", moved.toEpochMilli() - start.toEpochMilli() >= SLEEP_MS)
    }

    private companion object {
        const val SLEEP_MS = 120L
    }
}
