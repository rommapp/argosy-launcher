package com.nendo.argosy.ui.screens.gamedetail

import androidx.lifecycle.ViewModelStore
import io.mockk.coEvery
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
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

private const val FIRST_GAME = 1L
private const val SECOND_GAME = 2L

class GameDetailSavesOwnerTest {

    private val dispatcher = StandardTestDispatcher()
    private val harness = GameDetailViewModelHarness(MutableStateFlow(emptyList()))
    private val viewModels = ViewModelStore()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        harness.stub()
        coEvery { harness.gameRepository.getById(any()) } returns null
    }

    @After
    fun tearDown() {
        viewModels.clear()
        Dispatchers.resetMain()
    }

    @Test
    fun `saves open on the page of the game they were opened for`() = runTest(dispatcher) {
        val page = page(FIRST_GAME)

        openSaves(FIRST_GAME)

        assertTrue(page.uiState.value.saveChannel.isVisible)
        assertEquals("slot", page.uiState.value.saveChannel.activeChannel)
    }

    @Test
    fun `saves left open on one game stay off the page of another`() = runTest(dispatcher) {
        page(FIRST_GAME)
        openSaves(FIRST_GAME)

        val other = page(SECOND_GAME)

        assertFalse(other.uiState.value.saveChannel.isVisible)
        assertEquals(null, other.uiState.value.saveChannel.activeChannel)
    }

    @Test
    fun `a page that switches to another game drops the first game's saves`() = runTest(dispatcher) {
        val page = page(FIRST_GAME)
        openSaves(FIRST_GAME)

        page.loadGame(SECOND_GAME)
        advanceUntilIdle()

        assertFalse(page.uiState.value.saveChannel.isVisible)
        assertFalse(harness.saveChannelDelegate.state.value.isVisible)
    }

    @Test
    fun `leaving a game's page closes its saves`() = runTest(dispatcher) {
        page(FIRST_GAME)
        openSaves(FIRST_GAME)

        viewModels.clear()

        assertFalse(harness.saveChannelDelegate.state.value.isVisible)
    }

    @Test
    fun `clearing one game's page leaves another game's saves open`() = runTest(dispatcher) {
        page(FIRST_GAME)
        openSaves(SECOND_GAME)

        viewModels.clear()

        assertTrue(harness.saveChannelDelegate.state.value.isVisible)
    }

    @Test
    fun `the modal reset closes the saves everywhere`() = runTest(dispatcher) {
        val page = page(FIRST_GAME)
        openSaves(FIRST_GAME)

        harness.modalResetSignal.emit()
        advanceUntilIdle()

        assertFalse(harness.saveChannelDelegate.state.value.isVisible)
        assertFalse(page.uiState.value.saveChannel.isVisible)
    }

    @Test
    fun `saves stay open behind the timeline through a modal reset`() = runTest(dispatcher) {
        val page = page(FIRST_GAME)
        openSaves(FIRST_GAME)
        page.snapshotViewActions.openTimeline()

        harness.modalResetSignal.emit()
        advanceUntilIdle()

        assertTrue(page.uiState.value.saveChannel.isVisible)
    }

    private fun TestScope.page(gameId: Long): GameDetailViewModel {
        val viewModel = harness.viewModel()
        viewModels.put("detail-$gameId", viewModel)
        viewModel.loadGame(gameId)
        advanceUntilIdle()
        return viewModel
    }

    private fun TestScope.openSaves(gameId: Long) {
        harness.saveChannelDelegate.show(scope = this, gameId = gameId, activeChannel = "slot")
        advanceUntilIdle()
    }
}
