package com.nendo.argosy.ui.screens.settings.sections.input

import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.settings.SettingsSection
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.sections.PerformanceEditorItem
import com.nendo.argosy.ui.screens.settings.sections.PerformanceProfilesItem
import com.nendo.argosy.ui.screens.settings.sections.performanceEditorItemAtFocusIndex
import com.nendo.argosy.ui.screens.settings.sections.performanceProfilesItemAtFocusIndex

internal class PerformanceProfilesSectionInput(
    private val viewModel: SettingsViewModel
) : InputHandler {

    override fun onLeft(): InputResult = adjust(-1)

    override fun onRight(): InputResult = adjust(1)

    override fun onContextMenu(): InputResult {
        val state = viewModel.uiState.value
        if (state.currentSection != SettingsSection.PERFORMANCE_PROFILES) return InputResult.UNHANDLED
        val item = performanceProfilesItemAtFocusIndex(state.focusedIndex, state.performanceProfiles)
            as? PerformanceProfilesItem.Profile ?: return InputResult.handled(SoundType.SILENT)
        viewModel.openPerformanceProfileOptions(item.row.id)
        return InputResult.handled(SoundType.OPEN_MODAL)
    }

    private fun adjust(direction: Int): InputResult {
        val state = viewModel.uiState.value
        return when (state.currentSection) {
            SettingsSection.PERFORMANCE_PROFILES -> adjustList(state, direction)
            SettingsSection.PERFORMANCE_PROFILE_EDITOR -> adjustEditor(state, direction)
            else -> InputResult.UNHANDLED
        }
    }

    private fun adjustList(state: SettingsUiState, direction: Int): InputResult {
        val performance = state.performanceProfiles
        return when (performanceProfilesItemAtFocusIndex(state.focusedIndex, performance)) {
            PerformanceProfilesItem.Tuning -> {
                val target = direction > 0
                if (target == performance.tuningEnabled) return InputResult.handled(SoundType.SILENT)
                viewModel.setPerformanceTuning(target)
                InputResult.toggled(target)
            }
            PerformanceProfilesItem.DefaultProfile -> {
                viewModel.cyclePerformanceDefault(direction)
                InputResult.HANDLED
            }
            else -> InputResult.UNHANDLED
        }
    }

    private fun adjustEditor(state: SettingsUiState, direction: Int): InputResult {
        val item = performanceEditorItemAtFocusIndex(state.focusedIndex, state.performanceProfiles.editor)
            as? PerformanceEditorItem.Limit ?: return InputResult.UNHANDLED
        return if (viewModel.stepPerformanceLimit(item.row, direction)) {
            InputResult.HANDLED
        } else {
            InputResult.handled(SoundType.BOUNDARY)
        }
    }
}
