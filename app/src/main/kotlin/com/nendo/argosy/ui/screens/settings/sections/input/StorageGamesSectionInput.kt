package com.nendo.argosy.ui.screens.settings.sections.input

import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.sections.StorageGamesLayoutInfo
import com.nendo.argosy.ui.screens.settings.sections.createStorageGamesLayoutInfo
import com.nendo.argosy.ui.screens.settings.sections.storageGamesMaxFocusIndex
import com.nendo.argosy.ui.screens.settings.sections.storageGamesSections

internal class StorageGamesSectionInput(
    private val viewModel: SettingsViewModel
) : InputHandler {

    private fun layoutInfo(): StorageGamesLayoutInfo =
        createStorageGamesLayoutInfo(viewModel.uiState.value)

    override fun onUp(): InputResult = move(-1)

    override fun onDown(): InputResult = move(1)

    private fun move(delta: Int): InputResult {
        return if (viewModel.moveFocusWrapped(delta, storageGamesMaxFocusIndex(layoutInfo()))) {
            InputResult.HANDLED
        } else {
            InputResult.handled(SoundType.BOUNDARY)
        }
    }

    override fun onPrevSection(): InputResult {
        if (viewModel.jumpToPrevSection(storageGamesSections(layoutInfo()))) {
            return InputResult.HANDLED
        }
        return InputResult.UNHANDLED
    }

    override fun onNextSection(): InputResult {
        if (viewModel.jumpToNextSection(storageGamesSections(layoutInfo()))) {
            return InputResult.HANDLED
        }
        return InputResult.UNHANDLED
    }

    override fun onContextMenu(): InputResult {
        viewModel.toggleGamesSortMode()
        return InputResult.HANDLED
    }
}
