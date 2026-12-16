package com.nendo.argosy.ui.screens.gamedetail

import io.mockk.coEvery
import io.mockk.every
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

private const val GAME_ID = 5L

class GameDetailRequestedDownloadTest {

    private val dispatcher = StandardTestDispatcher()
    private val harness = GameDetailViewModelHarness(MutableStateFlow(emptyList()))

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        harness.stub()
        coEvery { harness.gameRepository.getById(any()) } returns null
        coEvery { harness.downloadDelegate.buildFilePickerRows(any()) } returns null
        every { harness.siblingChoice.requestDownload(any(), any(), any()) } answers {
            thirdArg<(Long) -> Unit>().invoke(secondArg())
        }
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `a download asked for on another screen starts as soon as the page opens`() = runTest(dispatcher) {
        val viewModel = harness.viewModel()
        viewModel.loadGame(GAME_ID)

        viewModel.primaryAction(requestedElsewhere = true)
        advanceUntilIdle()

        verify(exactly = 1) { harness.downloadDelegate.downloadGame(any(), GAME_ID, 0L, any()) }
    }

    @Test
    fun `a download pressed on the page is still measured from the page load`() = runTest(dispatcher) {
        val viewModel = harness.viewModel()
        viewModel.loadGame(GAME_ID)

        viewModel.primaryAction()
        advanceUntilIdle()

        verify(exactly = 1) { harness.downloadDelegate.downloadGame(any(), GAME_ID, more(0L), any()) }
    }
}
