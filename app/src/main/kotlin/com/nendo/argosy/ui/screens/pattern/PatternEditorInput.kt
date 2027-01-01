package com.nendo.argosy.ui.screens.pattern

import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.dualscreen.selectSwapsRoles
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult

/**
 * The gamepad on the pattern editor. [layout] is how the screen is laid out now.
 */
class PatternEditorInput(
    private val viewModel: PatternEditorViewModel,
    private val layout: () -> PatternLayout
) : InputHandler {
    private val state: PatternEditorState get() = viewModel.state.value

    override fun onUp(): InputResult = move(PatternMove.UP)

    override fun onDown(): InputResult = move(PatternMove.DOWN)

    override fun onLeft(): InputResult = move(PatternMove.LEFT)

    override fun onRight(): InputResult = move(PatternMove.RIGHT)

    private fun move(move: PatternMove): InputResult {
        val state = state
        when {
            state.picker != null -> if (move.dy != 0) viewModel.movePicker(move.dy)
            state.discardFocus != null -> if (move.dy != 0) viewModel.moveDiscard(move.dy)
            state.editing != null && move.dx != 0 -> viewModel.stepValue(state.editing, move.dx)
            state.focus == PatternFocus.Canvas && !state.sketch.leaves(move.dx, move.dy) -> viewModel.stepCursor(move)
            else -> viewModel.focus(state.focus.after(move, layout()) ?: return InputResult.handled(SoundType.BOUNDARY))
        }
        return InputResult.HANDLED
    }

    override fun onConfirm(): InputResult {
        val state = state
        when {
            state.picker != null -> viewModel.confirmPicker()
            state.discardFocus != null -> viewModel.answerDiscard()
            else -> when (val focus = state.focus) {
                PatternFocus.Canvas -> viewModel.pressCanvas()
                is PatternFocus.Tool -> viewModel.press(focus.button)
                is PatternFocus.Stamp -> viewModel.holdStamp(focus.index)
                is PatternFocus.Option -> viewModel.press(focus.option)
            }
        }
        return InputResult.HANDLED
    }

    override fun onBack(): InputResult {
        val state = state
        when {
            state.picker != null -> viewModel.closePicker()
            state.discardFocus != null -> viewModel.answerDiscard(PatternEditorViewModel.KEEP_EDITING)
            state.editing != null -> viewModel.endEditing()
            state.sketch.isDown -> viewModel.lift()
            else -> state.focus.drawerIn(layout())?.let { viewModel.focus(PatternFocus.Tool(it.opener)) } ?: viewModel.leave()
        }
        return InputResult.HANDLED
    }

    private fun shortcut(action: () -> Unit): InputResult {
        if (!state.hasModal) action()
        return InputResult.HANDLED
    }

    override fun onMenu(): InputResult = shortcut(viewModel::finish)

    override fun onContextMenu(): InputResult = shortcut(viewModel::cycleTool)

    override fun onSecondaryAction(): InputResult = shortcut(viewModel::cycleInk)

    override fun onPrevSection(): InputResult = shortcut { viewModel.flipSample(-1) }

    override fun onNextSection(): InputResult = shortcut { viewModel.flipSample(1) }

    override fun onPrevTrigger(): InputResult = shortcut(viewModel::undo)

    override fun onNextTrigger(): InputResult = shortcut(viewModel::redo)

    override fun onSelect(): InputResult {
        if (!state.hasModal && selectSwapsRoles()) return InputResult.UNHANDLED
        return shortcut { viewModel.focus(state.focus.nextPart()) }
    }

    override fun onLongConfirm(): InputResult = behindModal()

    override fun onLeftStickClick(): InputResult = behindModal()

    override fun onRightStickClick(): InputResult = behindModal()

    private fun behindModal(): InputResult = if (state.hasModal) InputResult.HANDLED else InputResult.UNHANDLED
}
