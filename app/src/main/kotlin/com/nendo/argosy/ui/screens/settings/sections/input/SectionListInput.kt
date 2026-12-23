package com.nendo.argosy.ui.screens.settings.sections.input

import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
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
    private val unusedButton: InputResult = InputResult.UNHANDLED
) : InputHandler {

    override fun onLeft(): InputResult = adjust(-1)

    override fun onRight(): InputResult = adjust(1)

    override fun onContextMenu(): InputResult {
        val state = viewModel.uiState.value
        return section.focusedRow(state)?.contextMenu(viewModel, state) ?: unusedButton
    }

    override fun onSecondaryAction(): InputResult {
        val state = viewModel.uiState.value
        return section.focusedRow(state)?.secondaryAction(viewModel, state) ?: unusedButton
    }

    override fun onPrevSection(): InputResult = jumpResult(viewModel.jumpToPrevSection(groups()))

    override fun onNextSection(): InputResult = jumpResult(viewModel.jumpToNextSection(groups()))

    private fun adjust(direction: Int): InputResult =
        section.adjust(viewModel, viewModel.uiState.value, direction)

    private fun groups() = section.layout.buildSections(viewModel.uiState.value)

    private fun jumpResult(jumped: Boolean): InputResult = if (jumped) InputResult.HANDLED else pastLastGroup
}
