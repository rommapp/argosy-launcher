package com.nendo.argosy.ui.screens.social

import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.data.social.FeedComment
import com.nendo.argosy.data.social.FeedEventDto
import com.nendo.argosy.data.social.SocialRepository
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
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

class FeedEventDetailCommentKeyboardTest {

    private val dispatcher = StandardTestDispatcher()
    private val event = FeedEventDto(id = EVENT_ID, userId = "author", type = "post", createdAt = "2026-12-01T00:00:00Z")
    private val socialRepository = mockk<SocialRepository>(relaxed = true) {
        every { feedEvents } returns MutableStateFlow(listOf(event))
        every { eventComments } returns MutableStateFlow(emptyMap<String, List<FeedComment>>())
    }
    private val gameRepository = mockk<GameRepository>(relaxed = true)
    private val syncPreferences = mockk<SyncPreferencesRepository>(relaxed = true) {
        every { preferences } returns emptyFlow()
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun loadedViewModel(): FeedEventDetailViewModel {
        val viewModel = FeedEventDetailViewModel(socialRepository, gameRepository, syncPreferences)
        viewModel.loadEvent(EVENT_ID)
        return viewModel
    }

    private fun FeedEventDetailViewModel.handler(onBack: () -> Unit = {}) =
        createInputHandler(onBack = onBack, onNavigateToGame = {})

    @Test
    fun `confirm on the add comment stop opens the controller keyboard`() = runTest(dispatcher) {
        val viewModel = loadedViewModel()
        advanceUntilIdle()
        viewModel.setFocus(PostPageFocus(onComments = true, commentIndex = 0))

        viewModel.handler().onConfirm()

        val state = viewModel.uiState.value
        assertTrue(state.commentKeyboardOpen)
        assertTrue(state.onAddComment)
    }

    @Test
    fun `submitting from the keyboard sends the trimmed comment and closes the keyboard`() = runTest(dispatcher) {
        every { socialRepository.commentEvent(EVENT_ID, "nice run") } returns true
        val viewModel = loadedViewModel()
        advanceUntilIdle()
        viewModel.openCommentKeyboard()
        viewModel.updateCommentText("  nice run  ")

        viewModel.submitComment()

        verify { socialRepository.commentEvent(EVENT_ID, "nice run") }
        val state = viewModel.uiState.value
        assertEquals("", state.commentText)
        assertFalse(state.commentKeyboardOpen)
    }

    @Test
    fun `a comment the server refuses keeps the draft and the keyboard`() = runTest(dispatcher) {
        every { socialRepository.commentEvent(any(), any()) } returns false
        val viewModel = loadedViewModel()
        advanceUntilIdle()
        viewModel.openCommentKeyboard()
        viewModel.updateCommentText("draft")

        viewModel.submitComment()

        val state = viewModel.uiState.value
        assertEquals("draft", state.commentText)
        assertTrue(state.commentKeyboardOpen)
    }

    @Test
    fun `closing the keyboard keeps the draft`() = runTest(dispatcher) {
        val viewModel = loadedViewModel()
        advanceUntilIdle()
        viewModel.openCommentKeyboard()
        viewModel.updateCommentText("draft")

        viewModel.closeCommentKeyboard()

        val state = viewModel.uiState.value
        assertEquals("draft", state.commentText)
        assertFalse(state.commentKeyboardOpen)
    }

    @Test
    fun `back while the keyboard is open closes it and stays on the post`() = runTest(dispatcher) {
        val viewModel = loadedViewModel()
        advanceUntilIdle()
        viewModel.openCommentKeyboard()
        var leftScreen = false

        viewModel.handler(onBack = { leftScreen = true }).onBack()

        assertFalse(viewModel.uiState.value.commentKeyboardOpen)
        assertFalse(leftScreen)
    }

    private companion object {
        const val EVENT_ID = "event-1"
    }
}
