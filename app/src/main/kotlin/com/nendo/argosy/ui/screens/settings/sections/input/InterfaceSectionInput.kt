package com.nendo.argosy.ui.screens.settings.sections.input

import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.sections.InterfaceItem
import com.nendo.argosy.ui.screens.settings.sections.InterfaceLayoutState
import com.nendo.argosy.ui.screens.settings.sections.interfaceItemAtFocusIndex
import com.nendo.argosy.ui.screens.settings.sections.interfaceMaxFocusIndex
import com.nendo.argosy.ui.screens.settings.sections.interfaceSections
import com.nendo.argosy.ui.screens.settings.sections.overlayRowAdjust

internal class InterfaceSectionInput(
    private val viewModel: SettingsViewModel
) : InputHandler {

    private fun layoutState() = InterfaceLayoutState.from(viewModel.uiState.value)

    override fun onUp(): InputResult {
        return if (viewModel.moveFocusWrapped(-1, interfaceMaxFocusIndex(layoutState()))) {
            InputResult.HANDLED
        } else {
            InputResult.handled(SoundType.BOUNDARY)
        }
    }

    override fun onDown(): InputResult {
        return if (viewModel.moveFocusWrapped(1, interfaceMaxFocusIndex(layoutState()))) {
            InputResult.HANDLED
        } else {
            InputResult.handled(SoundType.BOUNDARY)
        }
    }

    override fun onLeft(): InputResult = cycle(-1)

    override fun onRight(): InputResult = cycle(1)

    override fun onPrevSection(): InputResult {
        val layoutState = layoutState()
        if (viewModel.jumpToPrevSection(interfaceSections(layoutState))) {
            return InputResult.HANDLED
        }
        return InputResult.UNHANDLED
    }

    override fun onNextSection(): InputResult {
        val layoutState = layoutState()
        if (viewModel.jumpToNextSection(interfaceSections(layoutState))) {
            return InputResult.HANDLED
        }
        return InputResult.UNHANDLED
    }

    private fun cycle(direction: Int): InputResult {
        val state = viewModel.uiState.value
        val layoutState = layoutState()
        when (val item = interfaceItemAtFocusIndex(state.focusedIndex, layoutState)) {
            is InterfaceItem.OverlayRow -> {
                val row = layoutState.overlayRowFor(item) ?: return InputResult.UNHANDLED
                return overlayRowAdjust(viewModel, row, state.overlay.layout, direction)
            }
            InterfaceItem.Language -> { viewModel.cycleAppLanguage(direction); return InputResult.HANDLED }
            InterfaceItem.UiScale -> { viewModel.cycleUiScaleStep(direction); return InputResult.HANDLED }
            InterfaceItem.ScreenOrientation -> {
                viewModel.cycleScreenOrientation(direction)
                return InputResult.HANDLED
            }
            InterfaceItem.FilePicker -> {
                viewModel.cycleFilePicker(direction)
                return InputResult.HANDLED
            }
            InterfaceItem.LockScreenStyle -> {
                viewModel.cycleLockScreenStyle(direction)
                return InputResult.HANDLED
            }
            InterfaceItem.NoticeCorner -> {
                viewModel.cycleNoticeCorner(direction)
                return InputResult.HANDLED
            }
            else -> {}
        }
        return InputResult.UNHANDLED
    }
}
