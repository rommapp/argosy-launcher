package com.nendo.argosy.data.emulator

import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.preferences.PersistedSession
import com.nendo.argosy.data.preferences.SessionPreferencesRepository
import com.nendo.argosy.data.remote.romm.RomMRepository
import com.nendo.argosy.data.social.SocialRepository
import com.nendo.argosy.data.sync.SaveRecoveryGate
import com.nendo.argosy.domain.usecase.achievement.ReconcileAchievementsOnSessionEndUseCase
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.temporal.ChronoUnit

class PlaySessionTrackerLinkMatchTest {
    private val gameDao: GameDao = mockk(relaxed = true)
    private val recorder: PlaySessionRecorder = mockk(relaxed = true)
    private val finalizer: SessionSaveFinalizer = mockk(relaxed = true)
    private val stored: SessionPreferencesRepository = mockk(relaxed = true)
    private val achievements: ReconcileAchievementsOnSessionEndUseCase = mockk(relaxed = true)
    private val social: SocialRepository = mockk(relaxed = true)
    private val romM: RomMRepository = mockk(relaxed = true)
    private val meter: PlayTimeMeter = mockk(relaxed = true) {
        every { measure(any(), any()) } returns FIVE_HOURS
        every { measureRecovered(any(), any()) } returns FIVE_HOURS
    }

    @Before
    fun setUp() {
        coEvery { gameDao.getById(GAME_ID) } returns GameEntity(
            id = GAME_ID, platformId = 1L, platformSlug = "gba", title = "Emerald", sortTitle = "emerald", localPath = null,
            rommId = 5L, igdbId = 1517L, source = GameSource.ROMM_SYNCED
        )
        coEvery { finalizer.finalize(any()) } returns SessionSaveOutcome.NothingToSave
        coEvery { recorder.record(any(), any()) } returns SessionRecord.RECORDED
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
        playSessionRecorder = recorder,
        syncStatesOnSessionEndUseCase = lazyMock(),
        saveSyncRepository = lazyMock(),
        romMRepository = { romM },
        sessionPreferences = stored,
        permissionHelper = mockk(relaxed = true),
        gameUpdateBus = mockk(relaxed = true),
        emulatorResolver = mockk(relaxed = true),
        fileAccessLayer = mockk(relaxed = true),
        socialRepository = { social },
        saveRecoveryGate = SaveRecoveryGate(),
        reconcileAchievementsOnSessionEndUseCase = { achievements },
        savePathAuthority = mockk(relaxed = true),
        sessionSaveFinalizer = finalizer,
        sessionEndNotices = mockk(relaxed = true),
        sessionScreenshotScanner = mockk(relaxed = true),
        streamClaimReleaser = lazyMock(),
        processUptime = mockk { every { sinceStartMs() } returns 0L }
    )

    private suspend fun play(isLinkMatch: Boolean, isNetplayGuest: Boolean = false) = tracker().run {
        startSession(
            GAME_ID, EmulatorRegistry.BUILTIN_PACKAGE, coreName = "gpsp", isNewGame = true,
            isNetplayGuest = isNetplayGuest, isLinkMatch = isLinkMatch
        )
        screenOnForFiveHours()
        coVerify(timeout = TIMEOUT_MS) {
            stored.persistActiveSession(
                gameId = GAME_ID, emulatorPackage = any(), startTime = any(), coreName = any(), isHardcore = any(),
                channelName = any(), variantFileId = any(), origin = any(), isNetplayGuest = any(), isLinkMatch = isLinkMatch,
                streamClaim = any()
            )
        }
        markSaveObserved()
        endSession(stopService = false)
    }

    private fun PlaySessionTracker.screenOnForFiveHours() {
        PlaySessionTracker::class.java.getDeclaredField("lastScreenOnTime")
            .apply { isAccessible = true }
            .set(this, Instant.now().minus(5, ChronoUnit.HOURS))
    }

    private suspend fun recover(isLinkMatch: Boolean) {
        coEvery { stored.getPersistedSession() } returns PersistedSession(
            gameId = GAME_ID,
            emulatorPackage = EmulatorRegistry.BUILTIN_PACKAGE,
            startTime = Instant.now().minus(5, ChronoUnit.HOURS),
            coreName = "gpsp",
            isHardcore = false,
            isLinkMatch = isLinkMatch
        )
        tracker().endSession(stopService = false)
    }

    private fun assertRecordedOnceWithoutAchievements() {
        coVerify(exactly = 1) { recorder.record(match { it.gameId == GAME_ID && !it.asksForAchievements }, FIVE_HOURS) }
        coVerify(exactly = 1) { recorder.addPlayTime(GAME_ID, FIVE_HOURS.activeMs) }
        assertNoAchievementsPostsOrStatus()
    }

    private fun assertNoAchievementsPostsOrStatus() {
        Thread.sleep(300)
        coVerify(exactly = 0) { achievements.invoke(any()) }
        coVerify(exactly = 0) { social.emitStartedPlaying(any()) }
        coVerify(exactly = 0) { social.emitMarathonSession(any(), any()) }
        coVerify(exactly = 0) { romM.updateUserStatus(any(), any()) }
    }

    @Test
    fun `a link match counts as time played, with no achievements, posts or status`() = runTest {
        play(isLinkMatch = true)
        verify(exactly = 1) { recorder.onSessionStarted(GAME_ID, EmulatorRegistry.BUILTIN_PACKAGE, any()) }
        assertRecordedOnceWithoutAchievements()
        coVerify(exactly = 1) { finalizer.finalize(match { it.gameId == GAME_ID }) }
    }

    @Test
    fun `a link match whose app died counts the same`() = runTest {
        recover(isLinkMatch = true)
        assertRecordedOnceWithoutAchievements()
        coVerify(exactly = 1) { finalizer.finalize(match { it.gameId == GAME_ID }) }
    }

    @Test
    fun `a link match that is over at once adds no session`() = runTest {
        tracker().run {
            startSession(GAME_ID, EmulatorRegistry.BUILTIN_PACKAGE, isLinkMatch = true)
            endSession(stopService = false)
        }
        coVerify(exactly = 0) { recorder.record(any(), any()) }
    }

    @Test
    fun `any other session also asks for achievements and posts`() = runTest {
        play(isLinkMatch = false)
        recover(isLinkMatch = false)
        coVerify(timeout = TIMEOUT_MS, exactly = 2) { recorder.record(match { it.asksForAchievements }, FIVE_HOURS) }
        coVerify(exactly = 2) { recorder.addPlayTime(GAME_ID, FIVE_HOURS.activeMs) }
        coVerify(timeout = TIMEOUT_MS, exactly = 2) { achievements.invoke(GAME_ID) }
        coVerify(exactly = 1) { social.emitStartedPlaying(any()) }
        verify(exactly = 1) { recorder.onSessionStarted(GAME_ID, any(), any()) }
        coVerify(exactly = 1) { social.emitMarathonSession(any(), any()) }
    }

    @Test
    fun `a link match leaves the game's status alone, where the same time in another session sets it`() = runTest {
        play(isLinkMatch = true, isNetplayGuest = true)
        assertNoAchievementsPostsOrStatus()
        play(isLinkMatch = false, isNetplayGuest = true)
        coVerify(exactly = 1) { romM.updateUserStatus(GAME_ID, "incomplete") }
    }

    private companion object {
        const val GAME_ID = 11L
        const val TIMEOUT_MS = 5_000L
        val FIVE_HOURS = PlayTime(totalMs = 18_000_000L, activeMs = 17_000_000L, measured = true)
    }
}
