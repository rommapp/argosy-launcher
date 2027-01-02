package com.nendo.argosy.ui.screens.audiobooks

import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.components.filter.FilterPanelPress
import com.nendo.argosy.ui.dualscreen.selectSwapsRoles
import com.nendo.argosy.ui.gamesview.GamesViewDirection
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult

/**
 * Buttons on the Audiobooks page. An open filter drawer takes every press, then search, then the
 * library. Confirm plays a book and opens its page, and Y opens the page alone.
 */
class BooksInputHandler(
    private val viewModel: BooksViewModel,
    private val onExit: () -> Unit,
    private val onOpenBook: (BookKey) -> Unit
) : InputHandler {

    private val state: BooksUiState get() = viewModel.uiState.value
    private val filtering: Boolean get() = viewModel.filter.state.value.isOpen
    private val boundary: InputResult get() = InputResult.handled(SoundType.BOUNDARY)

    private fun result(moved: Boolean): InputResult = if (moved) InputResult.HANDLED else boundary

    private fun filterPress(press: FilterPanelPress): InputResult = result(viewModel.filter.press(press))

    private fun move(direction: GamesViewDirection, press: FilterPanelPress): InputResult {
        if (filtering) return filterPress(press)
        val jumps = state.search == null && state.zone == BooksZone.JUMP_LIST
        if (!viewModel.move(direction)) return boundary
        return if (jumps && state.zone == BooksZone.JUMP_LIST) InputResult.handled(SoundType.SECTION_CHANGE) else InputResult.HANDLED
    }

    override fun onUp(): InputResult = move(GamesViewDirection.UP, FilterPanelPress.UP)

    override fun onDown(): InputResult = move(GamesViewDirection.DOWN, FilterPanelPress.DOWN)

    override fun onLeft(): InputResult = move(GamesViewDirection.LEFT, FilterPanelPress.LEFT)

    override fun onRight(): InputResult = move(GamesViewDirection.RIGHT, FilterPanelPress.RIGHT)

    override fun onConfirm(): InputResult {
        val current = state
        when {
            filtering -> return filterPress(FilterPanelPress.CONFIRM)
            current.search?.onField == true -> viewModel.openKeyboard()
            current.search == null && current.zone == BooksZone.HEADER -> viewModel.pressHeaderButton(current.headerButton)
            current.search == null && current.zone == BooksZone.JUMP_LIST -> viewModel.move(GamesViewDirection.RIGHT)
            else -> return open(plays = true)
        }
        return InputResult.HANDLED
    }

    /**
     * Opens the focused series, author or book, and plays a book if [plays].
     */
    fun open(plays: Boolean): InputResult {
        when (val tile = state.takeIf { it.holdsTileFocus }?.focusedTile) {
            null -> return boundary
            is BookTile.Group -> viewModel.openGroup(tile.group)
            is BookTile.Book -> {
                if (plays) viewModel.play(tile.book)
                onOpenBook(tile.book.key)
            }
        }
        return InputResult.HANDLED
    }

    override fun onBack(): InputResult {
        when {
            filtering -> viewModel.filter.press(FilterPanelPress.BACK)
            state.search == null && state.zone == BooksZone.HEADER && viewModel.enterContent() -> Unit
            viewModel.back() -> Unit
            else -> onExit()
        }
        return InputResult.HANDLED
    }

    override fun onMenu(): InputResult {
        if (!filtering) return InputResult.UNHANDLED
        viewModel.filter.close()
        return InputResult.HANDLED
    }

    override fun onSecondaryAction(): InputResult {
        if (!filtering) return open(plays = false)
        viewModel.filter.resetCategory()
        return InputResult.HANDLED
    }

    override fun onContextMenu(): InputResult {
        if (filtering) {
            viewModel.filter.close()
            return InputResult.HANDLED
        }
        if (state.search != null) return boundary
        viewModel.openFilter()
        return InputResult.handled(SoundType.OPEN_MODAL)
    }

    override fun onSelect(): InputResult = when {
        filtering -> InputResult.HANDLED
        selectSwapsRoles() -> InputResult.UNHANDLED
        else -> boundary
    }

    override fun onLongSelect(): InputResult = heldByFilter()

    override fun onLeftStickClick(): InputResult = heldByFilter()

    override fun onRightStickClick(): InputResult = heldByFilter()

    private fun heldByFilter(): InputResult = if (filtering) InputResult.HANDLED else InputResult.UNHANDLED

    override fun onPrevSection(): InputResult = bumper(-1, FilterPanelPress.PAGE_UP)

    override fun onNextSection(): InputResult = bumper(1, FilterPanelPress.PAGE_DOWN)

    private fun bumper(delta: Int, press: FilterPanelPress): InputResult = when {
        filtering -> filterPress(press)
        viewModel.quickNavigationEnabled.value -> InputResult.UNHANDLED
        else -> stepView(delta)
    }

    override fun onPrevTrigger(): InputResult = trigger(-1)

    override fun onNextTrigger(): InputResult = trigger(1)

    private fun trigger(delta: Int): InputResult = when {
        filtering -> InputResult.HANDLED
        viewModel.quickNavigationEnabled.value -> stepView(delta)
        else -> jump(delta)
    }

    private fun stepView(delta: Int): InputResult {
        if (state.search != null) return boundary
        viewModel.cycleView(delta)
        return InputResult.HANDLED
    }

    override fun onRightStickUp(): InputResult = jump(-1)

    override fun onRightStickDown(): InputResult = jump(1)

    override fun onRightStickLeft(): InputResult = jump(-1)

    override fun onRightStickRight(): InputResult = jump(1)

    private fun jump(delta: Int): InputResult = when {
        filtering -> InputResult.HANDLED
        state.search != null || !viewModel.jumpSection(delta) -> boundary
        else -> InputResult.handled(SoundType.SECTION_CHANGE)
    }
}
