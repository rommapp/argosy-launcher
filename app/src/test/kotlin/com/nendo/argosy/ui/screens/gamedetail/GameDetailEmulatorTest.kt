package com.nendo.argosy.ui.screens.gamedetail

import com.nendo.argosy.data.emulator.EmulatorDef
import com.nendo.argosy.data.emulator.LaunchConfig
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.model.GameSource
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

private const val GAME_ID = 5L

class GameDetailEmulatorTest {

    private val dispatcher = StandardTestDispatcher()
    private val harness = GameDetailViewModelHarness(MutableStateFlow(emptyList()))

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        harness.stub()
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `the page names the emulator the game launches with`() = runTest(dispatcher) {
        val launching = mockk<EmulatorDef>(relaxed = true) {
            every { displayName } returns "Launching Emulator"
            every { launchConfig } returns LaunchConfig.FileUri
        }
        coEvery { harness.emulatorResolver.resolveEmulatorForGame(GAME_ID, 7L, "snes") } returns launching
        coEvery { harness.gameRepository.getById(GAME_ID) } returns GameEntity(
            id = GAME_ID,
            title = "Game",
            sortTitle = "game",
            platformId = 7L,
            platformSlug = "snes",
            rommId = null,
            igdbId = null,
            localPath = null,
            source = GameSource.LOCAL_ONLY
        )

        val viewModel = harness.viewModel()
        viewModel.loadGame(GAME_ID)
        advanceUntilIdle()

        assertEquals("Launching Emulator", viewModel.uiState.value.game?.emulatorName)
    }
}
