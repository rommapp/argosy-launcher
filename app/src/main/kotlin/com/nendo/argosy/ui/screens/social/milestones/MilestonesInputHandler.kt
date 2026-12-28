package com.nendo.argosy.ui.screens.social.milestones

import com.nendo.argosy.ui.input.ConfirmSource
import com.nendo.argosy.ui.input.InputDispatcher
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.social.NavDirection

/**
 * [opensDetail] is true where one milestone has a page of its own, on a small screen. [onScroll]
 * moves that page and the pane. A TV remote has no X or Y, so its OK pins and holding OK lifts a pin.
 */
class MilestonesInputHandler(
    private val viewModel: MilestonesViewModel,
    private val opensDetail: () -> Boolean,
    private val onScroll: (Int) -> Unit,
    private val onBack: () -> Unit
) : InputHandler {

    private val state: MilestonePageState get() = viewModel.uiState.value

    private val isRemote: Boolean get() = InputDispatcher.currentConfirmSource == ConfirmSource.REMOTE

    private fun move(direction: NavDirection): InputResult = handled {
        when {
            !state.isDetailOpen -> viewModel.move(direction)
            direction == NavDirection.UP -> onScroll(-1)
            direction == NavDirection.DOWN -> onScroll(1)
        }
    }

    override fun onUp(): InputResult = move(NavDirection.UP)

    override fun onDown(): InputResult = move(NavDirection.DOWN)

    override fun onLeft(): InputResult = move(NavDirection.LEFT)

    override fun onRight(): InputResult = move(NavDirection.RIGHT)

    override fun onRightStickUp(): InputResult = scroll(-1)

    override fun onRightStickDown(): InputResult = scroll(1)

    private fun scroll(step: Int): InputResult {
        onScroll(step)
        return InputResult.HANDLED
    }

    override fun onConfirm(): InputResult = when {
        state.isLifted -> handled { viewModel.drop() }
        opensDetail() && !state.isDetailOpen -> handled { viewModel.openDetail() }
        isRemote -> onSecondaryAction()
        else -> InputResult.UNHANDLED
    }

    override fun onLongConfirm(): InputResult = if (isRemote) onContextMenu() else InputResult.UNHANDLED

    override fun onSecondaryAction(): InputResult = when {
        state.isLifted -> InputResult.HANDLED
        state.canPin -> handled { viewModel.togglePin() }
        else -> InputResult.UNHANDLED
    }

    override fun onContextMenu(): InputResult = when {
        state.isLifted -> InputResult.HANDLED
        state.canReorder -> handled { viewModel.lift() }
        else -> InputResult.UNHANDLED
    }

    override fun onMenu(): InputResult = if (state.isLifted) InputResult.HANDLED else InputResult.UNHANDLED

    override fun onBack(): InputResult = handled {
        when {
            state.isLifted -> viewModel.cancelLift()
            state.isDetailOpen -> viewModel.closeDetail()
            else -> onBack.invoke()
        }
    }

    private inline fun handled(action: () -> Unit): InputResult {
        viewModel.exitTouchMode()
        action()
        return InputResult.HANDLED
    }
}
