package com.nendo.argosy.ui.screens.settings.sections.input

import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.domain.usecase.storage.GameStorageBreakdown
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.StoragePlatformFocusZone
import com.nendo.argosy.ui.screens.settings.sections.StoragePlatformDetailStop
import com.nendo.argosy.ui.screens.settings.sections.createStoragePlatformGamesLayoutInfo
import com.nendo.argosy.ui.screens.settings.sections.storagePlatformDetailStops
import com.nendo.argosy.ui.screens.settings.sections.storagePlatformFocusedGame
import com.nendo.argosy.ui.screens.settings.sections.storagePlatformGamesMaxFocusIndex
import com.nendo.argosy.ui.screens.settings.sections.storagePlatformZoneAbove
import com.nendo.argosy.ui.screens.settings.sections.storagePlatformZoneBelow

internal class StoragePlatformGamesSectionInput(
    private val viewModel: SettingsViewModel
) : InputHandler {

    private fun zone(): StoragePlatformFocusZone = viewModel.uiState.value.storagePlatformGames.focusZone

    private fun focusedGame(): GameStorageBreakdown? = storagePlatformFocusedGame(viewModel.uiState.value)

    override fun onUp(): InputResult = when (zone()) {
        StoragePlatformFocusZone.DETAIL -> moveDetail(-1)
        StoragePlatformFocusZone.LIST -> {
            val state = viewModel.uiState.value
            if (state.focusedIndex <= 0) moveZone(storagePlatformZoneAbove(state.storagePlatformGames)) else moveGame(-1)
        }
        else -> moveZone(storagePlatformZoneAbove(viewModel.uiState.value.storagePlatformGames))
    }

    override fun onDown(): InputResult = when (zone()) {
        StoragePlatformFocusZone.DETAIL -> moveDetail(1)
        StoragePlatformFocusZone.LIST -> moveGame(1)
        else -> moveZone(storagePlatformZoneBelow(viewModel.uiState.value.storagePlatformGames))
    }

    private fun moveZone(target: StoragePlatformFocusZone?): InputResult {
        if (target == null) return InputResult.handled(SoundType.BOUNDARY)
        viewModel.setStoragePlatformFocusZone(target)
        return InputResult.HANDLED
    }

    private fun moveGame(delta: Int): InputResult {
        val maxIndex = storagePlatformGamesMaxFocusIndex(createStoragePlatformGamesLayoutInfo(viewModel.uiState.value))
        return if (viewModel.moveFocusWrapped(delta, maxIndex)) {
            viewModel.resetStoragePlatformHighlightedCategory()
            InputResult.HANDLED
        } else {
            InputResult.handled(SoundType.BOUNDARY)
        }
    }

    private fun moveDetail(delta: Int): InputResult {
        val game = focusedGame() ?: return InputResult.handled(SoundType.BOUNDARY)
        val last = storagePlatformDetailStops(game).lastIndex
        val current = viewModel.uiState.value.storagePlatformGames.highlightedCategoryIndex.coerceIn(0, last)
        val next = (current + delta).coerceIn(0, last)
        if (next == current) return InputResult.handled(SoundType.BOUNDARY)
        viewModel.setStoragePlatformHighlightedCategory(next)
        return InputResult.HANDLED
    }

    override fun onLeft(): InputResult = when (zone()) {
        StoragePlatformFocusZone.DETAIL -> {
            viewModel.setStoragePlatformFocusZone(StoragePlatformFocusZone.LIST)
            InputResult.HANDLED
        }
        StoragePlatformFocusZone.TABS -> cycleLocationFilter(-1)
        else -> InputResult.UNHANDLED
    }

    override fun onRight(): InputResult = when (zone()) {
        StoragePlatformFocusZone.LIST -> {
            if (focusedGame() == null) {
                InputResult.handled(SoundType.BOUNDARY)
            } else {
                viewModel.setStoragePlatformFocusZone(StoragePlatformFocusZone.DETAIL)
                InputResult.HANDLED
            }
        }
        StoragePlatformFocusZone.TABS -> cycleLocationFilter(1)
        else -> InputResult.handled(SoundType.BOUNDARY)
    }

    override fun onPrevTrigger(): InputResult = cycleLocationFilter(-1)

    override fun onNextTrigger(): InputResult = cycleLocationFilter(1)

    private fun cycleLocationFilter(delta: Int): InputResult {
        if (!viewModel.uiState.value.storagePlatformGames.showsLocationTabs) return InputResult.UNHANDLED
        viewModel.cycleStorageLocationFilter(delta)
        return InputResult.HANDLED
    }

    override fun onContextMenu(): InputResult {
        viewModel.cycleStoragePlatformGamesSort()
        return InputResult.HANDLED
    }

    override fun onSecondaryAction(): InputResult {
        val game = focusedGame() ?: return InputResult.UNHANDLED
        val state = viewModel.uiState.value.storagePlatformGames
        val stops = storagePlatformDetailStops(game)
        val stop = if (state.focusZone == StoragePlatformFocusZone.DETAIL) {
            stops[state.highlightedCategoryIndex.coerceIn(0, stops.lastIndex)]
        } else {
            StoragePlatformDetailStop.DeleteGame
        }
        return when (stop) {
            is StoragePlatformDetailStop.Group -> {
                if (!stop.row.selectable) return InputResult.handled(SoundType.SILENT)
                viewModel.requestStoragePlatformCategoryDelete(game.gameId, stop.row.bucket)
                InputResult.handled(SoundType.OPEN_MODAL)
            }
            StoragePlatformDetailStop.DeleteGame -> {
                viewModel.requestStoragePlatformGameDelete(game.gameId)
                InputResult.handled(SoundType.OPEN_MODAL)
            }
        }
    }
}
