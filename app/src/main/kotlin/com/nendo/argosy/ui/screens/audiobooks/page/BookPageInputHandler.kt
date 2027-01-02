package com.nendo.argosy.ui.screens.audiobooks.page

import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.dualscreen.selectSwapsRoles
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult

/**
 * Buttons on a book's page. Y goes between its buttons and its chapters.
 */
class BookPageInputHandler(
    private val viewModel: BookPageViewModel,
    private val onExit: () -> Unit
) : InputHandler {

    private fun result(moved: Boolean): InputResult =
        if (moved) InputResult.HANDLED else InputResult.handled(SoundType.BOUNDARY)

    override fun onUp(): InputResult = result(viewModel.moveDown(-1))

    override fun onDown(): InputResult = result(viewModel.moveDown(1))

    override fun onLeft(): InputResult = result(viewModel.moveAcross(-1))

    override fun onRight(): InputResult = result(viewModel.moveAcross(1))

    override fun onConfirm(): InputResult {
        viewModel.confirm()
        return InputResult.HANDLED
    }

    override fun onBack(): InputResult {
        if (!viewModel.back()) onExit()
        return InputResult.HANDLED
    }

    override fun onSecondaryAction(): InputResult = result(viewModel.back() || viewModel.showChapters())

    override fun onSelect(): InputResult {
        if (selectSwapsRoles()) return InputResult.UNHANDLED
        viewModel.openOptions()
        return InputResult.HANDLED
    }
}
