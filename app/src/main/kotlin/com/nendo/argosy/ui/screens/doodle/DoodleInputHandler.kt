package com.nendo.argosy.ui.screens.doodle

import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult

class DoodleInputHandler(
    private val viewModel: DoodleViewModel,
    private val onNavigateBack: () -> Unit
) : InputHandler {

    private fun moveInModal(state: DoodleUiState, move: DoodleMove): Boolean {
        if (!state.anyModal) return false
        val delta = when (move) {
            DoodleMove.UP -> -1
            DoodleMove.DOWN -> 1
            else -> return true
        }
        when {
            state.showGamePicker && delta > 0 && state.gamePickerSearchFocused -> viewModel.focusGamePickerList()
            state.showGamePicker && delta < 0 && !state.gamePickerSearchFocused && state.gamePickerFocusIndex == 0 ->
                viewModel.focusGamePickerSearch()
            state.showGamePicker -> if (!state.gamePickerSearchFocused) viewModel.moveGamePickerFocus(delta)
            else -> viewModel.moveDiscardDialogFocus(delta)
        }
        return true
    }

    private fun moveInSection(state: DoodleUiState, move: DoodleMove): Boolean {
        val dx = when (move) {
            DoodleMove.LEFT -> -1
            DoodleMove.RIGHT -> 1
            else -> 0
        }
        val dy = when (move) {
            DoodleMove.UP -> -1
            DoodleMove.DOWN -> 1
            else -> 0
        }
        return when (state.currentSection) {
            DoodleSection.CANVAS -> {
                val last = state.canvasSize.pixels - 1
                val leaves = !state.isDrawing && ((dx < 0 && state.cursorX == 0) || (dx > 0 && state.cursorX == last))
                if (!leaves) viewModel.moveCursor(dx, dy)
                !leaves
            }
            DoodleSection.TOOL -> dy != 0 && viewModel.moveToolFocus(dy)
            DoodleSection.PALETTE -> viewModel.movePaletteFocus(dx, dy)
            DoodleSection.SIZE -> {
                if (dx != 0) viewModel.moveSizeFocus(dx)
                dx != 0
            }
            else -> false
        }
    }

    private fun move(move: DoodleMove): InputResult {
        val state = viewModel.uiState.value
        if (moveInModal(state, move) || moveInSection(state, move)) return InputResult.HANDLED
        doodleSectionNeighbor(state.currentSection, move, state.avatarMode)?.let(viewModel::setSection)
        return InputResult.HANDLED
    }

    override fun onUp(): InputResult = move(DoodleMove.UP)

    override fun onDown(): InputResult = move(DoodleMove.DOWN)

    override fun onLeft(): InputResult = move(DoodleMove.LEFT)

    override fun onRight(): InputResult = move(DoodleMove.RIGHT)

    fun discard() {
        val state = viewModel.uiState.value
        if (state.hasContent) viewModel.showDiscardDialog() else onNavigateBack()
    }

    override fun onConfirm(): InputResult {
        val state = viewModel.uiState.value
        when {
            state.showGamePicker ->
                if (state.gamePickerSearchFocused) viewModel.openGamePickerKeyboard() else viewModel.selectGame()
            state.showDiscardDialog -> {
                val shouldDiscard = viewModel.confirmDiscardDialogSelection()
                viewModel.hideDiscardDialog()
                if (shouldDiscard) onNavigateBack()
            }
            else -> when (state.currentSection) {
                DoodleSection.CANVAS -> if (state.isDrawing) viewModel.stopDrawing() else viewModel.drawAtCursor()
                DoodleSection.TOOL -> viewModel.confirmToolSelection()
                DoodleSection.PALETTE -> viewModel.selectPaletteColor()
                DoodleSection.SIZE -> viewModel.confirmSizeSelection()
                DoodleSection.UNDO -> viewModel.undo()
                DoodleSection.REDO -> viewModel.redo()
                DoodleSection.GAME -> viewModel.showGamePicker()
                DoodleSection.CLEAR -> viewModel.clearCanvas()
                DoodleSection.DISCARD -> discard()
                DoodleSection.DONE -> if (state.canFinish) viewModel.done()
            }
        }
        return InputResult.HANDLED
    }

    override fun onBack(): InputResult {
        val state = viewModel.uiState.value
        when {
            state.showGamePicker -> viewModel.hideGamePicker()
            state.showDiscardDialog -> viewModel.hideDiscardDialog()
            state.isDrawing -> viewModel.cancelDrawing()
            else -> discard()
        }
        return InputResult.HANDLED
    }

    private fun shortcut(action: () -> Unit): InputResult {
        if (!viewModel.uiState.value.anyModal) action()
        return InputResult.HANDLED
    }

    override fun onMenu(): InputResult = shortcut { if (viewModel.uiState.value.canFinish) viewModel.done() }

    override fun onContextMenu(): InputResult = shortcut(viewModel::cycleTool)

    override fun onSecondaryAction(): InputResult = shortcut(viewModel::cycleColor)

    override fun onPrevTrigger(): InputResult = shortcut(viewModel::undo)

    override fun onNextTrigger(): InputResult = shortcut(viewModel::redo)

    override fun onPrevSection(): InputResult = shortcut(viewModel::previousSection)

    override fun onNextSection(): InputResult = shortcut(viewModel::nextSection)

    override fun onRightStickClick(): InputResult = shortcut(viewModel::cycleZoom)

    override fun onSelect(): InputResult = swallowWhenModalOpen()

    override fun onLongConfirm(): InputResult = swallowWhenModalOpen()

    override fun onLeftStickClick(): InputResult = swallowWhenModalOpen()

    private fun swallowWhenModalOpen(): InputResult =
        if (viewModel.uiState.value.anyModal) InputResult.HANDLED else InputResult.UNHANDLED
}
