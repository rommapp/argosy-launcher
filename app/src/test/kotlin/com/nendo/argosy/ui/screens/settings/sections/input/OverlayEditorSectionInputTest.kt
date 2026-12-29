package com.nendo.argosy.ui.screens.settings.sections.input

import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.model.OverlayDetail
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.settings.OverlaySettingsState
import com.nendo.argosy.ui.screens.settings.SettingsSection
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Test

class OverlayEditorSectionInputTest {

    private fun inputOnDetailRow(detail: OverlayDetail): Pair<OverlayEditorSectionInput, SettingsViewModel> {
        val vm = mockk<SettingsViewModel>(relaxed = true)
        val overlay = OverlaySettingsState()
        every { vm.uiState } returns MutableStateFlow(
            SettingsUiState(
                currentSection = SettingsSection.GAME_OVERLAY,
                focusedIndex = 0,
                overlay = overlay.copy(layout = overlay.layout.copy(enabled = true, detail = detail))
            )
        )
        return OverlayEditorSectionInput(vm) to vm
    }

    @Test
    fun `a pill at its first option answers left with the boundary sound and changes nothing`() {
        val (input, vm) = inputOnDetailRow(OverlayDetail.COMPACT)

        assertEquals(InputResult.handled(SoundType.BOUNDARY), input.onLeft())
        verify(exactly = 0) { vm.runOverlayCommand(any()) }
    }

    @Test
    fun `a pill at its last option answers right with the boundary sound and changes nothing`() {
        val (input, vm) = inputOnDetailRow(OverlayDetail.EXPANDED)

        assertEquals(InputResult.handled(SoundType.BOUNDARY), input.onRight())
        verify(exactly = 0) { vm.runOverlayCommand(any()) }
    }

    @Test
    fun `a pill with an option beyond it steps there`() {
        val (input, vm) = inputOnDetailRow(OverlayDetail.COMPACT)

        assertEquals(InputResult.HANDLED, input.onRight())
        verify(exactly = 1) { vm.runOverlayCommand(any()) }
    }
}
