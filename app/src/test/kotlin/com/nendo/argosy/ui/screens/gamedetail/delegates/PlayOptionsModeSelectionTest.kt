package com.nendo.argosy.ui.screens.gamedetail.delegates

import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.preferences.BuiltinEmulatorPreferencesRepository
import com.nendo.argosy.data.preferences.BuiltinEmulatorSettings
import com.nendo.argosy.data.preferences.SyncPreferences
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.repository.ActiveVersionRepository
import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.data.repository.RetroAchievementsRepository
import com.nendo.argosy.data.repository.StateCacheManager
import com.nendo.argosy.data.sync.SaveVersion
import com.nendo.argosy.data.sync.SaveVersionKeys
import com.nendo.argosy.domain.usecase.save.GetUnifiedSavesUseCase
import com.nendo.argosy.util.NetworkUtils
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PlayOptionsModeSelectionTest {

    private val gameId = 934L
    private val gameRepository = mockk<GameRepository>()
    private val unifiedSaves = mockk<GetUnifiedSavesUseCase>()
    private val raRepository = mockk<RetroAchievementsRepository>()
    private val syncPreferences = mockk<SyncPreferencesRepository>()
    private val builtinPreferences = mockk<BuiltinEmulatorPreferencesRepository>()
    private val stateCacheManager = mockk<StateCacheManager>()
    private val activeVersions = mockk<ActiveVersionRepository> {
        coEvery { of(gameId) } returns SaveVersionKeys.mainOf(gameId)
    }

    private val delegate = PlayOptionsDelegate(
        context = mockk(relaxed = true),
        gameRepository = gameRepository,
        getUnifiedSavesUseCase = unifiedSaves,
        raRepository = raRepository,
        launchGameUseCase = mockk(relaxed = true),
        soundManager = mockk(relaxed = true),
        syncPreferencesRepository = syncPreferences,
        builtinEmulatorPreferencesRepository = builtinPreferences,
        emulatorResolver = mockk(relaxed = true),
        stateSupportResolver = mockk(relaxed = true),
        stateCacheManager = stateCacheManager,
        activeVersions = activeVersions,
        versionNames = mockk { coEvery { nameOf(any()) } returns null }
    )

    private fun game(achievementCount: Int) = GameEntity(
        id = gameId,
        platformId = 18L,
        title = "Super Mario Bros.",
        sortTitle = "super mario bros.",
        localPath = null,
        rommId = 6789L,
        igdbId = null,
        source = GameSource.ROMM_SYNCED,
        achievementCount = achievementCount
    )

    @Before
    fun setup() {
        mockkObject(NetworkUtils)
        every { NetworkUtils.isOnline(any()) } returns true
        coEvery { gameRepository.getById(gameId) } returns game(achievementCount = 30)
        coEvery { raRepository.isLoggedIn() } returns true
        every { syncPreferences.preferences } returns flowOf(SyncPreferences(secureSaves = true))
        every { builtinPreferences.getBuiltinEmulatorSettings() } returns
            flowOf(BuiltinEmulatorSettings(defaultToHardcore = "ask"))
        coEvery { unifiedSaves(SaveVersionKeys.mainOf(gameId), any(), any()) } returns emptyList()
        coEvery { stateCacheManager.hasStatesForGame(SaveVersionKeys.mainOf(gameId)) } returns false
    }

    @After
    fun teardown() {
        unmockkObject(NetworkUtils)
    }

    @Test
    fun `a game with no save and no state is offered the mode prompt`() = runTest {
        assertTrue(delegate.shouldShowModeSelection(gameId))
    }

    @Test
    fun `a game played on states alone is not offered a new game`() = runTest {
        coEvery { stateCacheManager.hasStatesForGame(SaveVersionKeys.mainOf(gameId)) } returns true

        assertFalse(delegate.shouldShowModeSelection(gameId))
    }

    @Test
    fun `the saves and states asked about are the active version's`() = runTest {
        val japan = SaveVersion(gameId, 12L)
        coEvery { activeVersions.of(gameId) } returns japan
        coEvery { stateCacheManager.hasStatesForGame(japan) } returns true

        assertFalse(delegate.shouldShowModeSelection(gameId))
    }

    @Test
    fun `a game without achievements is not offered the mode prompt`() = runTest {
        coEvery { gameRepository.getById(gameId) } returns game(achievementCount = 0)

        assertFalse(delegate.shouldShowModeSelection(gameId))
    }
}
