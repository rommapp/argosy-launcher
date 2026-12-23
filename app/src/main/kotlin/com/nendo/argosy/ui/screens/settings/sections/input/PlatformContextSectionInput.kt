package com.nendo.argosy.ui.screens.settings.sections.input

import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.menu.SettingsSectionList

internal class PlatformContextSectionInput(
    private val viewModel: SettingsViewModel,
    section: SettingsSectionList
) : InputHandler by SectionListInput(viewModel, section, pastLastGroup = InputResult.UNHANDLED) {

    override fun onPrevSection(): InputResult = cyclePlatform(-1)

    override fun onNextSection(): InputResult = cyclePlatform(1)

    private fun cyclePlatform(direction: Int): InputResult {
        if (viewModel.uiState.value.builtinVideo.availablePlatforms.isEmpty()) return InputResult.UNHANDLED
        viewModel.cyclePlatformContext(direction)
        return InputResult.HANDLED
    }
}
