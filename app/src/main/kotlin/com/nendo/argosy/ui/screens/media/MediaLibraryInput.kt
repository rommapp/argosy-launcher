package com.nendo.argosy.ui.screens.media

import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.model.GameButtonAction
import com.nendo.argosy.ui.components.filter.FilterPanelPress
import com.nendo.argosy.ui.dualscreen.selectSwapsRoles
import com.nendo.argosy.ui.gamesview.GamesViewDirection
import com.nendo.argosy.ui.input.GamePress
import com.nendo.argosy.ui.input.GamepadEvent
import com.nendo.argosy.ui.input.InputDispatcher
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.input.holdPress

/**
 * Buttons on the media library. An open filter drawer takes every press, then search, then the
 * library in view. What a button does to a title comes from the player's button table.
 */
class MediaLibraryInputHandler(
    private val viewModel: MediaLibraryViewModel,
    private val onExit: () -> Unit,
    private val onItemSelect: (String) -> Unit,
    private val onPlay: (String) -> Unit
) : InputHandler {

    private val state: MediaLibraryUiState get() = viewModel.uiState.value
    private val filtering: Boolean get() = viewModel.filter.state.value.isOpen
    private val boundary: InputResult get() = InputResult.handled(SoundType.BOUNDARY)

    private fun result(moved: Boolean): InputResult = if (moved) InputResult.HANDLED else boundary

    private fun filterPress(press: FilterPanelPress): InputResult = result(viewModel.filter.press(press))

    private fun move(direction: GamesViewDirection, press: FilterPanelPress): InputResult {
        val before = state
        return when {
            filtering -> filterPress(press)
            before.search != null -> result(viewModel.search.move(direction))
            !viewModel.move(direction, loops = !InputDispatcher.currentIsRepeat) -> boundary
            before.zone == MediaLibraryZone.JUMP_LIST && state.focusedIndex != before.focusedIndex ->
                InputResult.handled(SoundType.SECTION_CHANGE)
            else -> InputResult.HANDLED
        }
    }

    override fun onUp(): InputResult = move(GamesViewDirection.UP, FilterPanelPress.UP)

    override fun onDown(): InputResult = move(GamesViewDirection.DOWN, FilterPanelPress.DOWN)

    override fun onLeft(): InputResult = move(GamesViewDirection.LEFT, FilterPanelPress.LEFT)

    override fun onRight(): InputResult = move(GamesViewDirection.RIGHT, FilterPanelPress.RIGHT)

    override fun onConfirm(): InputResult {
        val current = state
        return when {
            filtering -> filterPress(FilterPanelPress.CONFIRM)
            current.search?.onField == true -> {
                viewModel.search.openKeyboard()
                InputResult.HANDLED
            }
            current.search == null && current.zone != MediaLibraryZone.CONTENT ->
                current.focusedHeaderButton?.let(::pressHeaderButton) ?: result(viewModel.enterContent())
            else -> press(GamePress.CONFIRM)
        }
    }

    private fun pressHeaderButton(button: MediaHeaderButton): InputResult {
        viewModel.pressHeaderButton(button)
        return InputResult.HANDLED
    }

    /**
     * Runs what [press] does to the focused title. Search and Filter need no title.
     */
    fun press(press: GamePress): InputResult {
        val item = state.takeIf { it.holdsItemFocus }?.focusedItem
        return when (viewModel.buttons.actionFor(press)) {
            GameButtonAction.SEARCH -> openSearch()
            GameButtonAction.FILTER -> openFilter()
            GameButtonAction.OPTIONS -> openMenu()
            GameButtonAction.PLAY -> onItem(item) { viewModel.play(it, onPlay, onItemSelect) }
            GameButtonAction.DETAILS -> onItem(item) { onItemSelect(it.detailItemId) }
            GameButtonAction.FAVORITE -> onItem(item, viewModel::toggleFavorite)
            GameButtonAction.ADD_TO_COLLECTION,
            GameButtonAction.VIEW_SETTINGS,
            GameButtonAction.NOTHING -> boundary
        }
    }

    private fun onItem(item: MediaItemUi?, run: (MediaItemUi) -> Unit): InputResult {
        if (item == null) return boundary
        run(item)
        return InputResult.HANDLED
    }

    private fun openSearch(): InputResult {
        if (state.search == null) viewModel.search.open() else viewModel.search.openKeyboard()
        return InputResult.HANDLED
    }

    private fun openFilter(): InputResult {
        if (state.search != null || !viewModel.openFilter()) return boundary
        return InputResult.handled(SoundType.OPEN_MODAL)
    }

    private fun openMenu(): InputResult {
        if (state.search?.onField == true) return boundary
        viewModel.openMenu()
        return InputResult.HANDLED
    }

    override fun onBack(): InputResult {
        val current = state
        when {
            filtering -> viewModel.filter.press(FilterPanelPress.BACK)
            current.search != null -> viewModel.search.close()
            current.zone != MediaLibraryZone.CONTENT && viewModel.enterContent() -> Unit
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
        if (!filtering) return press(GamePress.Y)
        viewModel.filter.resetCategory()
        return InputResult.HANDLED
    }

    override fun onContextMenu(): InputResult {
        if (!filtering) return press(GamePress.X)
        viewModel.filter.close()
        return InputResult.HANDLED
    }

    override fun onLongSecondaryAction(): InputResult = held(GamePress.HOLD_Y)

    override fun onLongContextMenu(): InputResult = held(GamePress.HOLD_X)

    override fun onLongConfirm(): InputResult = held(holdPress(InputDispatcher.currentConfirmSource))

    private fun held(press: GamePress): InputResult = if (filtering) InputResult.HANDLED else press(press)

    override fun armsHold(event: GamepadEvent): Boolean = !filtering && viewModel.buttons.armsHold(event)

    override fun onSelect(): InputResult = when {
        filtering -> InputResult.HANDLED
        selectSwapsRoles() -> InputResult.UNHANDLED
        else -> press(GamePress.SELECT)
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
        else -> stepTab(delta)
    }

    override fun onPrevTrigger(): InputResult = trigger(-1)

    override fun onNextTrigger(): InputResult = trigger(1)

    private fun trigger(delta: Int): InputResult = when {
        filtering -> InputResult.HANDLED
        viewModel.quickNavigationEnabled.value -> stepTab(delta)
        else -> jump(delta)
    }

    private fun stepTab(delta: Int): InputResult {
        if (state.search != null) return boundary
        viewModel.cycleTab(delta)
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
