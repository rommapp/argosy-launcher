package com.nendo.argosy.ui.screens.settings.sections.input

import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.input.InputDispatcher
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.sections.StorageCachesColumn
import com.nendo.argosy.ui.screens.settings.sections.StorageCachesItem
import com.nendo.argosy.ui.screens.settings.sections.StorageCachesLayoutInfo
import com.nendo.argosy.ui.screens.settings.sections.createStorageCachesLayoutInfo
import com.nendo.argosy.ui.screens.settings.sections.storageCachesColumnStep
import com.nendo.argosy.ui.screens.settings.sections.storageCachesCrossTarget
import com.nendo.argosy.ui.screens.settings.sections.storageCachesItemAtFocusIndex
import com.nendo.argosy.ui.screens.settings.sections.storageCachesMaxFocusIndex
import com.nendo.argosy.ui.screens.settings.sections.storageCachesSections

internal class StorageCachesSectionInput(
    private val viewModel: SettingsViewModel
) : InputHandler {

    private fun layoutInfo(): StorageCachesLayoutInfo =
        createStorageCachesLayoutInfo(viewModel.uiState.value)

    override fun onUp(): InputResult = move(-1)

    override fun onDown(): InputResult = move(1)

    private fun move(delta: Int): InputResult {
        val state = viewModel.uiState.value
        if (state.storageCaches.twoColumns) return moveInColumn(delta)
        return if (viewModel.moveFocusWrapped(delta, storageCachesMaxFocusIndex(layoutInfo()))) {
            InputResult.HANDLED
        } else {
            InputResult.handled(SoundType.BOUNDARY)
        }
    }

    private fun moveInColumn(delta: Int): InputResult {
        val state = viewModel.uiState.value
        val target = storageCachesColumnStep(layoutInfo(), state.focusedIndex) { position, lastPosition ->
            InputDispatcher.computeWrappedIndex(position, delta, lastPosition, state.controls.menuWrapMode)
        }
        if (target == null || target == state.focusedIndex) return InputResult.handled(SoundType.BOUNDARY)
        viewModel.setFocusIndex(target)
        return InputResult.HANDLED
    }

    override fun onLeft(): InputResult = horizontal(-1)

    override fun onRight(): InputResult = horizontal(1)

    private fun horizontal(direction: Int): InputResult {
        val state = viewModel.uiState.value
        val info = layoutInfo()
        if (storageCachesItemAtFocusIndex(state.focusedIndex, info) == StorageCachesItem.SaveCacheLimit) {
            viewModel.cycleSaveCacheLimit(direction)
            return InputResult.HANDLED
        }
        if (!state.storageCaches.twoColumns) return InputResult.UNHANDLED
        val toward = if (direction > 0) StorageCachesColumn.CLEARABLE else StorageCachesColumn.KEPT
        val target = storageCachesCrossTarget(info, state.focusedIndex, toward)
            ?: return if (direction > 0) InputResult.handled(SoundType.BOUNDARY) else InputResult.UNHANDLED
        viewModel.setFocusIndex(target)
        return InputResult.HANDLED
    }

    override fun onPrevSection(): InputResult {
        if (viewModel.jumpToPrevSection(storageCachesSections(layoutInfo()))) {
            return InputResult.HANDLED
        }
        return InputResult.UNHANDLED
    }

    override fun onNextSection(): InputResult {
        if (viewModel.jumpToNextSection(storageCachesSections(layoutInfo()))) {
            return InputResult.HANDLED
        }
        return InputResult.UNHANDLED
    }
}
