package com.nendo.argosy.ui.screens.settings.sections.input

import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.settings.RomMAuthMethod
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.components.rommConfigIndices
import com.nendo.argosy.ui.screens.settings.sections.rommSettings

internal class RomMSectionInput(
    private val viewModel: SettingsViewModel,
    private val rows: InputHandler = SectionListInput(
        viewModel,
        rommSettings,
        pastLastGroup = InputResult.HANDLED,
        formOpen = { it.server.rommConfiguring }
    )
) : InputHandler by rows {

    override fun onLeft(): InputResult = stepAuthMethod(-1) ?: rows.onLeft()

    override fun onRight(): InputResult = stepAuthMethod(1) ?: rows.onRight()

    private fun stepAuthMethod(direction: Int): InputResult? {
        val state = viewModel.uiState.value
        if (!isOnAuthMethod(state)) return null
        val methods = RomMAuthMethod.entries
        val next = methods[(methods.indexOf(state.server.rommAuthMethod) + direction).mod(methods.size)]
        viewModel.setRommAuthMethod(next)
        return InputResult.HANDLED
    }

    private fun isOnAuthMethod(state: SettingsUiState): Boolean =
        state.server.rommConfiguring && !state.server.rommDevicePairing &&
            state.focusedIndex == rommConfigIndices(state.server).authMethodIndex
}
