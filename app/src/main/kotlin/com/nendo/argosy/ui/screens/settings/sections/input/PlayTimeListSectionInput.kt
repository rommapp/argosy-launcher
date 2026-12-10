package com.nendo.argosy.ui.screens.settings.sections.input

import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.settings.PlayTimeListKind
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.sections.PlayTimeListLayoutInfo
import com.nendo.argosy.ui.screens.settings.sections.createPlayTimeListLayoutInfo
import com.nendo.argosy.ui.screens.settings.sections.playTimeDeleteRecordsFocused
import com.nendo.argosy.ui.screens.settings.sections.playTimeListFocusedGameId
import com.nendo.argosy.ui.screens.settings.sections.playTimeListKindOf
import com.nendo.argosy.ui.screens.settings.sections.playTimeListMaxFocusIndex
import com.nendo.argosy.ui.screens.settings.sections.playTimeListSections
import com.nendo.argosy.ui.screens.settings.sections.playTimeListSortFocused

internal class PlayTimeListSectionInput(
    private val viewModel: SettingsViewModel
) : InputHandler {

    private fun kind(): PlayTimeListKind? =
        playTimeListKindOf(viewModel.uiState.value.currentSection)

    private fun layoutInfo(kind: PlayTimeListKind): PlayTimeListLayoutInfo =
        createPlayTimeListLayoutInfo(viewModel.uiState.value, kind)

    private fun deleteFocused(): Boolean = playTimeDeleteRecordsFocused(viewModel.uiState.value)

    private fun leaveDelete() = viewModel.playTimeDelegate.setDeleteRecordsFocus(null)

    override fun onUp(): InputResult = move(-1)

    override fun onDown(): InputResult = move(1)

    private fun move(delta: Int): InputResult {
        val kind = kind() ?: return InputResult.UNHANDLED
        leaveDelete()
        return if (viewModel.moveFocusWrapped(delta, playTimeListMaxFocusIndex(layoutInfo(kind)))) {
            InputResult.HANDLED
        } else {
            InputResult.handled(SoundType.BOUNDARY)
        }
    }

    override fun onLeft(): InputResult {
        if (!deleteFocused()) return InputResult.UNHANDLED
        leaveDelete()
        return InputResult.HANDLED
    }

    override fun onRight(): InputResult {
        val state = viewModel.uiState.value
        if (playTimeListFocusedGameId(state) == null) return InputResult.UNHANDLED
        if (deleteFocused()) return InputResult.handled(SoundType.BOUNDARY)
        viewModel.playTimeDelegate.setDeleteRecordsFocus(state.focusedIndex)
        return InputResult.HANDLED
    }

    override fun onConfirm(): InputResult {
        val state = viewModel.uiState.value
        if (deleteFocused()) {
            val gameId = playTimeListFocusedGameId(state) ?: return InputResult.handled(SoundType.SILENT)
            viewModel.requestPlayTimeGameDelete(gameId)
            return InputResult.handled(SoundType.OPEN_MODAL)
        }
        if (!playTimeListSortFocused(state)) return InputResult.handled(SoundType.SILENT)
        viewModel.togglePlayTimeGamesSortMode()
        return InputResult.HANDLED
    }

    override fun onPrevSection(): InputResult {
        val kind = kind() ?: return InputResult.UNHANDLED
        leaveDelete()
        if (viewModel.jumpToPrevSection(playTimeListSections(layoutInfo(kind)))) {
            return InputResult.HANDLED
        }
        return InputResult.UNHANDLED
    }

    override fun onNextSection(): InputResult {
        val kind = kind() ?: return InputResult.UNHANDLED
        leaveDelete()
        if (viewModel.jumpToNextSection(playTimeListSections(layoutInfo(kind)))) {
            return InputResult.HANDLED
        }
        return InputResult.UNHANDLED
    }

    override fun onSecondaryAction(): InputResult {
        val gameId = playTimeListFocusedGameId(viewModel.uiState.value) ?: return InputResult.UNHANDLED
        viewModel.requestPlayTimeGameDelete(gameId)
        return InputResult.handled(SoundType.OPEN_MODAL)
    }

    override fun onContextMenu(): InputResult {
        if (kind() != PlayTimeListKind.GAMES) return InputResult.UNHANDLED
        viewModel.togglePlayTimeGamesSortMode()
        return InputResult.HANDLED
    }
}
