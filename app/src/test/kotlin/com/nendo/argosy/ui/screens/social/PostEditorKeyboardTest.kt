package com.nendo.argosy.ui.screens.social

import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.data.social.SocialConnectionState
import com.nendo.argosy.data.social.SocialRepository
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PostEditorKeyboardTest {

    private val dispatcher = StandardTestDispatcher()
    private val socialRepository = mockk<SocialRepository>(relaxed = true) {
        every { connectionState } returns MutableStateFlow(SocialConnectionState.Disconnected)
    }
    private val gameRepository = mockk<GameRepository>(relaxed = true) {
        coEvery { getRecentlyPlayed(any()) } returns emptyList()
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun PostEditorViewModel.handler() =
        PostEditorInputHandler(viewModel = this, onNavigateBack = {}, onNavigateToDoodle = {})

    @Test
    fun `confirm on the post text opens the controller keyboard`() = runTest(dispatcher) {
        val viewModel = PostEditorViewModel(socialRepository, gameRepository)
        advanceUntilIdle()
        assertEquals(PostEditorSection.BODY, viewModel.uiState.value.currentSection)

        viewModel.handler().onConfirm()

        assertTrue(viewModel.uiState.value.bodyKeyboardOpen)
    }

    @Test
    fun `opening the keyboard from another section moves focus to the post text`() = runTest(dispatcher) {
        val viewModel = PostEditorViewModel(socialRepository, gameRepository)
        advanceUntilIdle()
        viewModel.focusSection(PostEditorSection.POST)

        viewModel.openBodyKeyboard()

        val state = viewModel.uiState.value
        assertEquals(PostEditorSection.BODY, state.currentSection)
        assertTrue(state.bodyKeyboardOpen)
    }

    @Test
    fun `closing the keyboard keeps the typed text`() = runTest(dispatcher) {
        val viewModel = PostEditorViewModel(socialRepository, gameRepository)
        advanceUntilIdle()
        viewModel.openBodyKeyboard()
        viewModel.setBody("line one")

        viewModel.closeBodyKeyboard()

        val state = viewModel.uiState.value
        assertEquals("line one", state.body)
        assertFalse(state.bodyKeyboardOpen)
    }

    @Test
    fun `text past the length limit is still refused`() = runTest(dispatcher) {
        val viewModel = PostEditorViewModel(socialRepository, gameRepository)
        advanceUntilIdle()
        viewModel.setBody("a".repeat(POST_BODY_MAX_LENGTH))

        viewModel.setBody("a".repeat(POST_BODY_MAX_LENGTH + 1))

        assertEquals(POST_BODY_MAX_LENGTH, viewModel.uiState.value.body.length)
    }

    @Test
    fun `confirm on the game search opens its keyboard instead of picking a game`() = runTest(dispatcher) {
        val viewModel = PostEditorViewModel(socialRepository, gameRepository)
        viewModel.showGamePicker()
        advanceUntilIdle()

        viewModel.handler().onConfirm()

        val state = viewModel.uiState.value
        assertTrue(state.showGamePicker)
        assertTrue(state.gamePickerKeyboardOpen)
    }

    @Test
    fun `hiding the game picker closes its keyboard`() = runTest(dispatcher) {
        val viewModel = PostEditorViewModel(socialRepository, gameRepository)
        viewModel.showGamePicker()
        advanceUntilIdle()
        viewModel.openGamePickerKeyboard()

        viewModel.hideGamePicker()

        assertFalse(viewModel.uiState.value.gamePickerKeyboardOpen)
    }
}
