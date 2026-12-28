package com.nendo.argosy.data.emulator

import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.social.SocialRepository
import com.nendo.argosy.data.sync.SaveRecoveryGate
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import java.time.Duration
import java.time.Instant

class PlaySessionTrackerMarathonTest {
    private val gameDao: GameDao = mockk(relaxed = true)
    private val finalizer: SessionSaveFinalizer = mockk(relaxed = true)
    private val social: SocialRepository = mockk(relaxed = true)
    private val meter: PlayTimeMeter = mockk(relaxed = true)

    @Before
    fun setUp() {
        coEvery { gameDao.getById(GAME_ID) } returns GameEntity(
            id = GAME_ID, platformId = 1L, platformSlug = "gba", title = "Emerald", sortTitle = "emerald", localPath = null,
            rommId = 5L, igdbId = 1517L, source = GameSource.ROMM_SYNCED
        )
        coEvery { finalizer.finalize(any()) } returns SessionSaveOutcome.NothingToSave
    }

    private inline fun <reified T : Any> lazyMock(): dagger.Lazy<T> {
        val instance = mockk<T>(relaxed = true)
        return dagger.Lazy { instance }
    }

    private fun tracker() = PlaySessionTracker(
        application = mockk(relaxed = true),
        gameDao = gameDao,
        sessionVersions = mockk(relaxed = true),
        playTimeMeter = meter,
        playSessionRecorder = mockk(relaxed = true) {
            coEvery { record(any(), any()) } returns SessionRecord.RECORDED
        },
        syncStatesOnSessionEndUseCase = lazyMock(),
        saveSyncRepository = lazyMock(),
        romMRepository = lazyMock(),
        sessionPreferences = mockk(relaxed = true),
        permissionHelper = mockk(relaxed = true),
        gameUpdateBus = mockk(relaxed = true),
        emulatorResolver = mockk(relaxed = true),
        fileAccessLayer = mockk(relaxed = true),
        socialRepository = { social },
        saveRecoveryGate = SaveRecoveryGate(),
        reconcileAchievementsOnSessionEndUseCase = lazyMock(),
        savePathAuthority = mockk(relaxed = true),
        sessionSaveFinalizer = finalizer,
        sessionEndNotices = mockk(relaxed = true),
        sessionScreenshotScanner = mockk(relaxed = true),
        streamClaimReleaser = lazyMock(),
        processUptime = mockk { every { sinceStartMs() } returns 0L }
    )

    private suspend fun fiveHoursOfScreenTime(played: Duration?) {
        every { meter.measure(any(), any()) } returns
            played?.let { PlayTime(totalMs = Duration.ofHours(5).toMillis(), activeMs = it.toMillis(), measured = true) }
        tracker().run {
            startSession(GAME_ID, "com.example.emulator")
            PlaySessionTracker::class.java.getDeclaredField("lastScreenOnTime")
                .apply { isAccessible = true }
                .set(this, Instant.now().minus(Duration.ofHours(5)))
            markSaveObserved()
            endSession(stopService = false)
        }
    }

    @Test
    fun `four hours of play is a marathon, reported with the time played`() = runTest {
        fiveHoursOfScreenTime(played = Duration.ofHours(4))
        coVerify(exactly = 1) { social.emitMarathonSession(any(), 240) }
    }

    @Test
    fun `a minute short of four hours of play is no marathon, however long the screen was on`() = runTest {
        fiveHoursOfScreenTime(played = Duration.ofMinutes(239))
        coVerify(exactly = 0) { social.emitMarathonSession(any(), any()) }
    }

    @Test
    fun `a session whose play time can't be measured is no marathon`() = runTest {
        fiveHoursOfScreenTime(played = null)
        coVerify(exactly = 0) { social.emitMarathonSession(any(), any()) }
    }

    private companion object {
        const val GAME_ID = 11L
    }
}
