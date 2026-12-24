package com.nendo.argosy.ui.screens.running

import com.nendo.argosy.data.emulator.ActiveSession
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.PlaySessionTracker
import com.nendo.argosy.data.emulator.VariantResolver
import com.nendo.argosy.data.emulator.background.BackgroundGame
import com.nendo.argosy.data.emulator.background.RunningApp
import com.nendo.argosy.data.emulator.background.RunningGames
import com.nendo.argosy.data.emulator.background.RunningGamesSnapshot
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.GameFileEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.data.repository.SaveCacheManager
import com.nendo.argosy.data.sync.SaveVersionKeys
import com.nendo.argosy.ui.screens.common.GameLaunchDelegate
import com.nendo.argosy.ui.screens.common.LaunchVersion
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class RunningVersionTest {

    private val game = GameEntity(
        id = GAME,
        platformId = 1L,
        platformSlug = "gba",
        title = "Emerald",
        sortTitle = "emerald",
        localPath = "/roms/gba/Emerald (USA).gba",
        rommId = null,
        igdbId = null,
        source = GameSource.ROMM_SYNCED
    )
    private val apps = listOf(copy(MAIN_TASK, null, slotIndex = 1), copy(FRENCH_TASK, FRENCH, slotIndex = 2))
    private val gameRepository: GameRepository = mockk(relaxed = true) { coEvery { getById(GAME) } returns game }
    private val runningGames: RunningGames = mockk(relaxed = true) {
        every { state } returns MutableStateFlow(RunningGamesSnapshot(apps = this@RunningVersionTest.apps))
        coEvery { refresh() } returns this@RunningVersionTest.apps
    }
    private val variantResolver: VariantResolver = mockk { coEvery { resolveVariant(any()) } returns null }

    private fun copy(taskId: Int, variantFileId: Long?, slotIndex: Int) = RunningApp(
        taskId = taskId,
        packageName = EmulatorRegistry.BUILTIN_PACKAGE,
        displayId = 0,
        rssKb = null,
        game = BackgroundGame(EmulatorRegistry.BUILTIN_PACKAGE, GAME, variantFileId, pid = taskId, endedAtMillis = 0L),
        runStartedAtMillis = null,
        hardcore = false,
        slotIndex = slotIndex,
        platformSlug = "gba"
    )

    private fun session(variantFileId: Long?) = ActiveSession(
        gameId = GAME,
        startTime = Instant.EPOCH,
        emulatorPackage = EmulatorRegistry.BUILTIN_PACKAGE,
        variantFileId = variantFileId
    )

    @Test
    fun `switching to a running copy launches its own version and waits for that one`() = runTest {
        val activeSession = MutableStateFlow<ActiveSession?>(session(FRENCH))
        val launches: GameLaunchDelegate = mockk(relaxed = true) {
            every { discPickerState } returns MutableStateFlow(null)
            every { variantPickerState } returns MutableStateFlow(null)
            every { memcardPickerState } returns MutableStateFlow(null)
        }
        val tracker: PlaySessionTracker = mockk(relaxed = true)
        every { tracker.activeSession } returns activeSession
        val saves: SaveCacheManager = mockk(relaxed = true) { coEvery { getMostRecentSave(any()) } returns null }
        var dismissed = 0
        val scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler) + Job())
        val controller = RunningAppsController.Factory(
            context = mockk(relaxed = true),
            streamSessions = mockk(relaxed = true),
            backgroundGames = mockk(relaxed = true),
            runningGames = runningGames,
            appsRepository = mockk(relaxed = true),
            gameRepository = gameRepository,
            platformRepository = mockk(relaxed = true),
            saveCacheManager = saves,
            saveVersionKeys = mockk { coEvery { versionOfSession(any(), any()) } returns SaveVersionKeys.mainOf(GAME) },
            socialRepository = mockk(relaxed = true),
            screenCatalog = mockk(relaxed = true),
            playSessionTracker = tracker,
            notificationManager = mockk(relaxed = true),
            soundManager = mockk(relaxed = true),
            resumePlayers = mockk(relaxed = true),
            showcaseSource = mockk(relaxed = true),
            gameLaunchDelegates = { launches }
        ).create(scope, dismissOverlay = { dismissed++ })
        controller.onVisible()
        controller.uiState.first { it.apps.size == apps.size }
        controller.onHidden()

        controller.switchTo(0)
        controller.onResumeZoomFinished(MAIN_TASK)
        advanceTimeBy(1_000)

        verify(exactly = 1) {
            launches.launchGame(any(), match { it.version == LaunchVersion.Picked(null) }, any(), false, any())
        }
        assertEquals(0, dismissed)

        activeSession.value = session(null)
        advanceTimeBy(1_000)
        assertEquals(1, dismissed)

        controller.onResumeZoomFinished(FRENCH_TASK)
        verify(exactly = 1) {
            launches.launchGame(any(), match { it.version == LaunchVersion.Picked(FRENCH) }, any(), false, any())
        }
        scope.cancel()
    }

    @Test
    fun `with two versions running, the game's menu acts on the active one`() = runTest {
        val menu = RunningGameMenu(
            runningGames = runningGames,
            screenCatalog = mockk(relaxed = true),
            playSessionTracker = mockk(relaxed = true),
            notificationManager = mockk(relaxed = true),
            gameRepository = gameRepository,
            variantResolver = variantResolver
        )

        assertEquals(MAIN_TASK, menu.markFor(GAME)?.taskId)

        val french = mockk<GameFileEntity> { every { id } returns FRENCH }
        coEvery { variantResolver.resolveVariant(any()) } returns french
        assertEquals(FRENCH_TASK, menu.markFor(GAME)?.taskId)
    }

    private companion object {
        const val GAME = 7L
        const val FRENCH = 40L
        const val MAIN_TASK = 11
        const val FRENCH_TASK = 12
    }
}
