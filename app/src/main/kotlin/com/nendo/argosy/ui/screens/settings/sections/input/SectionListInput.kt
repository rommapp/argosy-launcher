package com.nendo.argosy.ui.screens.settings.sections.input

import com.nendo.argosy.ui.components.ListSection
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.menu.SettingsSectionList

/**
 * Left, Right, X, Y and group jumps for a section described by a [SettingsSectionList].
 * [pastLastGroup] answers a group jump that has nowhere to go, and [unusedButton] an X or Y press
 * the focused row has nothing on.
 */
internal class SectionListInput(
    private val viewModel: SettingsViewModel,
    private val section: SettingsSectionList,
    private val pastLastGroup: InputResult,
    private val unusedButton: InputResult = InputResult.UNHANDLED,
    private val formOpen: (SettingsUiState) -> Boolean = { false }
) : InputHandler {

    override fun onLeft(): InputResult = adjust(-1)

    override fun onRight(): InputResult = adjust(1)

    override fun onContextMenu(): InputResult {
        val state = viewModel.uiState.value
        if (formOpen(state)) return unusedButton
        return section.focusedRow(state)?.contextMenu(viewModel, state) ?: unusedButton
    }

    override fun onSecondaryAction(): InputResult {
        val state = viewModel.uiState.value
        if (formOpen(state)) return unusedButton
        return section.focusedRow(state)?.secondaryAction(viewModel, state) ?: unusedButton
    }

    override fun onPrevSection(): InputResult = jump(viewModel::jumpToPrevSection)

    override fun onNextSection(): InputResult = jump(viewModel::jumpToNextSection)

    private fun adjust(direction: Int): InputResult {
        val state = viewModel.uiState.value
        return if (formOpen(state)) InputResult.UNHANDLED else section.adjust(viewModel, state, direction)
    }

    private fun jump(move: (List<ListSection>) -> Boolean): InputResult {
        val state = viewModel.uiState.value
        if (formOpen(state)) return pastLastGroup
        return if (move(section.layout.buildSections(state))) InputResult.HANDLED else pastLastGroup
    }
}
