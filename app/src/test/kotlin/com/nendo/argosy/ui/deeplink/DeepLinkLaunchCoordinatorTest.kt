package com.nendo.argosy.ui.deeplink

import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.preferences.SyncPreferences
import com.nendo.argosy.data.preferences.UserPreferences
import com.nendo.argosy.data.preferences.UserPreferencesRepository
import com.nendo.argosy.data.remote.romm.ConnectionState
import com.nendo.argosy.data.remote.romm.RomMRepository
import com.nendo.argosy.data.remote.romm.ServerState
import com.nendo.argosy.data.repository.GameRepository
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DeepLinkLaunchCoordinatorTest {
    private val romMRepository = mockk<RomMRepository>(relaxed = true)
    private val preferencesRepository = mockk<UserPreferencesRepository>(relaxed = true)
    private val gameRepository = mockk<GameRepository>(relaxed = true)
    private val coordinator = DeepLinkLaunchCoordinator(mockk(relaxed = true), romMRepository, preferencesRepository, gameRepository)

    private fun game(rommId: Long?) = GameEntity(
        id = GAME_ID, title = "Game", sortTitle = "game", platformId = 1L, platformSlug = "snes",
        rommId = rommId, igdbId = null, localPath = "/roms/game.sfc",
        source = if (rommId == null) GameSource.LOCAL_ONLY else GameSource.ROMM_SYNCED
    )

    @Before
    fun setUp() {
        every { preferencesRepository.userPreferences } returns MutableStateFlow(UserPreferences(sync = SyncPreferences(saveSyncEnabled = true)))
        coEvery { romMRepository.isConnected() } returns false
        every { romMRepository.connectionState } returns MutableStateFlow(ConnectionState.Disconnected)
        every { romMRepository.serverState } returns MutableStateFlow(ServerState.CONFIGURED_OFFLINE)
    }

    @Test
    fun `no configured server launches a server-backed game without waiting`() = runTest {
        every { romMRepository.serverState } returns MutableStateFlow(ServerState.NOT_CONFIGURED)
        coEvery { gameRepository.getById(GAME_ID) } returns game(rommId = 5L)

        coordinator.awaitConnectionIfSyncing(GAME_ID)

        assertEquals(0L, currentTime)
        verify(exactly = 0) { romMRepository.connectionState }
    }

    @Test
    fun `a local game launches without waiting for a server`() = runTest {
        coEvery { gameRepository.getById(GAME_ID) } returns game(rommId = null)

        coordinator.awaitConnectionIfSyncing(GAME_ID)

        assertEquals(0L, currentTime)
        verify(exactly = 0) { romMRepository.connectionState }
    }

    @Test
    fun `a server-backed game still waits for the connection as before`() = runTest {
        coEvery { gameRepository.getById(GAME_ID) } returns game(rommId = 5L)

        coordinator.awaitConnectionIfSyncing(GAME_ID)

        assertTrue("waited for the connect timeout", currentTime >= 10_000L)
    }

    private companion object {
        const val GAME_ID = 3L
    }
}
