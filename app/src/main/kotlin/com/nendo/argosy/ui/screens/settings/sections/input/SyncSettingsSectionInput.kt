package com.nendo.argosy.ui.screens.settings.sections.input

import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.routeShowSyncFiltersModal
import com.nendo.argosy.ui.screens.settings.sections.syncSettingsList

internal class SyncSettingsSectionInput(
    private val viewModel: SettingsViewModel
) : InputHandler by SectionListInput(viewModel, syncSettingsList, pastLastGroup = InputResult.HANDLED) {

    override fun onContextMenu(): InputResult {
        routeShowSyncFiltersModal(viewModel)
        return InputResult.HANDLED
    }

    override fun onPrevSection(): InputResult = InputResult.HANDLED

    override fun onNextSection(): InputResult = InputResult.HANDLED
}
