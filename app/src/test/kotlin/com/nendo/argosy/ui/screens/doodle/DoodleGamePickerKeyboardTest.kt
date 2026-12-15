package com.nendo.argosy.ui.screens.doodle

import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.repository.GameRepository
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DoodleGamePickerKeyboardTest {

    private val dispatcher = StandardTestDispatcher()
    private val gameRepository = mockk<GameRepository>(relaxed = true) {
        coEvery { getRecentlyPlayed(any()) } returns emptyList()
    }
    private val syncPreferences = mockk<SyncPreferencesRepository>(relaxed = true)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `confirm on the game search opens its keyboard`() = runTest(dispatcher) {
        val viewModel = DoodleViewModel(gameRepository, syncPreferences)
        viewModel.showGamePicker()
        advanceUntilIdle()

        DoodleInputHandler(viewModel, onNavigateBack = {}).onConfirm()

        val state = viewModel.uiState.value
        assertTrue(state.showGamePicker)
        assertTrue(state.gamePickerKeyboardOpen)
    }

    @Test
    fun `confirm on the list picks a game and leaves the keyboard closed`() = runTest(dispatcher) {
        val viewModel = DoodleViewModel(gameRepository, syncPreferences)
        viewModel.showGamePicker()
        advanceUntilIdle()
        viewModel.focusGamePickerList()

        DoodleInputHandler(viewModel, onNavigateBack = {}).onConfirm()

        assertFalse(viewModel.uiState.value.gamePickerKeyboardOpen)
    }

    @Test
    fun `back closes the picker and its keyboard`() = runTest(dispatcher) {
        val viewModel = DoodleViewModel(gameRepository, syncPreferences)
        viewModel.showGamePicker()
        advanceUntilIdle()
        viewModel.openGamePickerKeyboard()

        DoodleInputHandler(viewModel, onNavigateBack = {}).onBack()

        val state = viewModel.uiState.value
        assertFalse(state.showGamePicker)
        assertFalse(state.gamePickerKeyboardOpen)
    }
}
