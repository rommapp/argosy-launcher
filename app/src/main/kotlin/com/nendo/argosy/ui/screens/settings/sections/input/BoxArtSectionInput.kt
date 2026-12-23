package com.nendo.argosy.ui.screens.settings.sections.input

import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.routeCycleNextPreviewGame
import com.nendo.argosy.ui.screens.settings.routeCyclePrevPreviewGame
import com.nendo.argosy.ui.screens.settings.sections.boxArtSettings
import com.nendo.argosy.ui.screens.settings.sections.stepBoxArtShape

internal class BoxArtSectionInput(
    private val viewModel: SettingsViewModel
) : InputHandler by SectionListInput(viewModel, boxArtSettings, pastLastGroup = InputResult.UNHANDLED) {

    override fun onPrevSection(): InputResult = stepBoxArtShape(viewModel, viewModel.uiState.value, -1)

    override fun onNextSection(): InputResult = stepBoxArtShape(viewModel, viewModel.uiState.value, 1)

    override fun onPrevTrigger(): InputResult {
        routeCyclePrevPreviewGame(viewModel)
        return InputResult.HANDLED
    }

    override fun onNextTrigger(): InputResult {
        routeCycleNextPreviewGame(viewModel)
        return InputResult.HANDLED
    }
}
