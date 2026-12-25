package com.nendo.argosy.ui.screens.gamedetail

import com.nendo.argosy.data.emulator.DiscOption
import com.nendo.argosy.ui.screens.common.CollectionModalDelegate
import com.nendo.argosy.ui.screens.common.DiscPickerState
import com.nendo.argosy.ui.screens.common.GameStart
import com.nendo.argosy.ui.screens.common.LaunchRequest
import com.nendo.argosy.ui.screens.gamedetail.delegates.DownloadUiState
import com.nendo.argosy.ui.screens.gamedetail.delegates.PickerModalState
import com.nendo.argosy.ui.screens.gamedetail.delegates.RatingsStatusState
import io.mockk.every
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

class GameDetailSelectDismissTest {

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
    fun `select closes the add to collection popup`() = runTest(dispatcher) {
        every { harness.collectionModalDelegate.state } returns
            MutableStateFlow(CollectionModalDelegate.State(isVisible = true))

        pressSelect()

        verify(exactly = 1) { harness.collectionModalDelegate.reset() }
        verify(exactly = 0) { harness.moreOptionsDelegate.toggleMoreOptions() }
    }

    @Test
    fun `select closes the failed extraction prompt`() = runTest(dispatcher) {
        every { harness.downloadDelegate.state } returns
            MutableStateFlow(DownloadUiState(showExtractionFailedPrompt = true))

        pressSelect()

        verify(exactly = 1) { harness.downloadDelegate.resetPrompts() }
        verify(exactly = 0) { harness.moreOptionsDelegate.toggleMoreOptions() }
    }

    @Test
    fun `select closes the ratings menu`() = runTest(dispatcher) {
        every { harness.ratingsStatus.state } returns
            MutableStateFlow(RatingsStatusState(showRatingsStatusMenu = true))

        pressSelect()

        verify(exactly = 1) { harness.ratingsStatus.reset() }
        verify(exactly = 0) { harness.moreOptionsDelegate.toggleMoreOptions() }
    }

    @Test
    fun `select closes the disc picker and drops the launch waiting for an answer`() = runTest(dispatcher) {
        val discs = listOf(DiscOption("disc1.chd", "/roms/disc1.chd", 1))
        every { harness.gameLaunchDelegate.discPickerState } returns
            MutableStateFlow(DiscPickerState(gameId = 1L, discs = discs, request = LaunchRequest(GameStart(1L))))
        every { harness.pickerModalDelegate.state } returns
            MutableStateFlow(PickerModalState(showDiscPicker = true, discPickerOptions = discs))

        pressSelect()

        verify(exactly = 1) { harness.gameLaunchDelegate.dismissDiscPicker() }
        verify(exactly = 1) { harness.pickerModalDelegate.reset() }
        verify(exactly = 0) { harness.moreOptionsDelegate.toggleMoreOptions() }
    }

    @Test
    fun `select on another popup leaves the launch alone when no disc is being asked for`() = runTest(dispatcher) {
        every { harness.ratingsStatus.state } returns
            MutableStateFlow(RatingsStatusState(showRatingsStatusMenu = true))

        pressSelect()

        verify(exactly = 0) { harness.gameLaunchDelegate.dismissDiscPicker() }
    }

    @Test
    fun `select opens more options when nothing is open`() = runTest(dispatcher) {
        pressSelect()

        verify(exactly = 1) { harness.moreOptionsDelegate.toggleMoreOptions() }
    }

    private fun TestScope.pressSelect() {
        val viewModel = harness.viewModel()
        advanceUntilIdle()
        viewModel.createInputHandler(onBack = {}).onSelect()
    }
}
