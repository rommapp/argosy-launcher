package com.nendo.argosy.ui.screens.settings.sections.input

import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.common.OverlayPageActions
import com.nendo.argosy.ui.common.OverlayPageFocus
import com.nendo.argosy.ui.common.OverlayPageNavigation
import com.nendo.argosy.ui.common.OverlayPageUi
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.overlayEditorFocus

internal class OverlayEditorSectionInput(
    private val viewModel: SettingsViewModel
) : InputHandler {

    override fun onUp(): InputResult =
        move { page, focus -> OverlayPageNavigation.up(page, focus, viewModel.uiState.value.controls.menuWrapMode) }

    override fun onDown(): InputResult =
        move { page, focus -> OverlayPageNavigation.down(page, focus, viewModel.uiState.value.controls.menuWrapMode) }

    override fun onLeft(): InputResult = adjustOrMove(-1)

    override fun onRight(): InputResult = adjustOrMove(1)

    private fun move(step: (OverlayPageUi, OverlayPageFocus) -> OverlayPageFocus?): InputResult {
        val state = viewModel.uiState.value
        val next = step(state.overlay.page, state.overlayEditorFocus) ?: return InputResult.handled(SoundType.BOUNDARY)
        viewModel.focusOverlayEditor(next)
        return InputResult.HANDLED
    }

    private fun adjustOrMove(delta: Int): InputResult {
        val state = viewModel.uiState.value
        val page = state.overlay.page
        val focus = state.overlayEditorFocus
        val chipMove = if (delta < 0) OverlayPageNavigation.left(page, focus) else OverlayPageNavigation.right(page, focus)
        if (chipMove != null) {
            viewModel.focusOverlayEditor(chipMove)
            return InputResult.HANDLED
        }
        val command = OverlayPageActions.adjust(page, focus, delta, state.controls.menuWrapMode)
            ?: return InputResult.handled(SoundType.BOUNDARY)
        viewModel.runOverlayCommand(command)
        return InputResult.HANDLED
    }
}
