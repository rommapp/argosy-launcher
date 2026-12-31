package com.nendo.argosy.ui.screens.home.retro

import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.input.GamepadEvent
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.navigation.AppPages
import com.nendo.argosy.ui.navigation.NavRing
import com.nendo.argosy.ui.navigation.Screen
import com.nendo.argosy.ui.screens.home.HomeUiState
import com.nendo.argosy.ui.screens.home.carousel.CarouselFocusRow
import com.nendo.argosy.ui.screens.home.delegates.HomeInputActions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The highlighted slot of the top bar, or null while the bar has no focus.
 */
class RetroBarFocus {
    private val _slot = MutableStateFlow<Int?>(null)
    val slot: StateFlow<Int?> = _slot.asStateFlow()

    fun focus(slot: Int) {
        _slot.value = slot
    }

    fun release() {
        _slot.value = null
    }
}

val AppPages.homeIndex: Int
    get() = items.indexOfFirst { NavRing.routeMatches(it.route, Screen.Home.route) }.coerceAtLeast(0)

/**
 * The 16-bit Home's buttons: [home]'s own, plus the top bar above the sections, the drawer under the
 * games, a row that goes round, and triggers that jump between letters. [openDrawer] is false for
 * something the drawer has nothing on.
 */
class RetroHomeInput(
    private val home: InputHandler,
    private val actions: HomeInputActions,
    private val bar: RetroBarFocus,
    private val moveTo: (Int) -> Unit,
    private val openDrawer: () -> Boolean,
    private val pages: () -> AppPages
) : InputHandler by home {

    private val state: HomeUiState get() = actions.uiState.value

    private fun isOpen(state: HomeUiState): Boolean =
        !state.showGameMenu && !state.showAddToCollectionModal && state.appBarMenu == null &&
            !state.appBarFocused && !focusPickerOpen()

    private fun focusPickerOpen(): Boolean =
        com.nendo.argosy.DualScreenManagerHolder.instance?.focusPickerOpen?.value == true

    private fun onCovers(state: HomeUiState): Boolean = isOpen(state) && state.carouselRow == CarouselFocusRow.COVERS

    override fun onUp(): InputResult {
        if (bar.slot.value != null) return InputResult.handled(SoundType.BOUNDARY)
        if (!isOpen(state) || state.carouselRow != CarouselFocusRow.SECTIONS) return home.onUp()
        bar.focus(pages().homeIndex)
        return InputResult.handled(SoundType.SECTION_CHANGE)
    }

    override fun onDown(): InputResult = when {
        bar.slot.value != null -> leaveBar()
        onCovers(state) && openDrawer() -> InputResult.handled(SoundType.OPEN_MODAL)
        onCovers(state) && !actions.appBarIsDrawn() -> InputResult.handled(SoundType.BOUNDARY)
        else -> home.onDown()
    }

    override fun onLeft(): InputResult = sideways(-1) ?: home.onLeft()

    override fun onRight(): InputResult = sideways(1) ?: home.onRight()

    /**
     * A swipe across the games, which moves them wherever the focus was.
     */
    fun swipeGames(delta: Int) {
        bar.release()
        actions.setCarouselRow(CarouselFocusRow.COVERS)
        if (delta < 0) onLeft() else onRight()
    }

    private fun sideways(delta: Int): InputResult? {
        bar.slot.value?.let { return moveBar(it + delta) }
        val here = state
        val last = here.currentItems.lastIndex
        val atEnd = here.focusedGameIndex == if (delta < 0) 0 else last
        if (!onCovers(here) || !atEnd || last < RETRO_LOOP_FROM - 1) return null
        moveTo(if (delta < 0) last else 0)
        return InputResult.handled(SoundType.SILENT)
    }

    private fun moveBar(slot: Int): InputResult {
        if (slot !in 0..pages().items.size) return InputResult.handled(SoundType.BOUNDARY)
        bar.focus(slot)
        return InputResult.HANDLED
    }

    private fun leaveBar(): InputResult {
        bar.release()
        return InputResult.handled(SoundType.SECTION_CHANGE)
    }

    override fun onConfirm(): InputResult {
        val slot = bar.slot.value ?: return home.onConfirm()
        openSlot(slot)
        return InputResult.handled(SoundType.SELECT)
    }

    /**
     * Opens the page at [slot] of the top bar, or the quick panel for the clock after the last page.
     */
    fun openSlot(slot: Int) {
        bar.release()
        val here = pages()
        when (slot) {
            here.homeIndex -> Unit
            in here.items.indices -> here.open(here.items[slot].route)
            else -> here.openQuickPanel()
        }
    }

    override fun onBack(): InputResult = if (bar.slot.value != null) leaveBar() else home.onBack()

    override fun onMenu(): InputResult {
        bar.release()
        return home.onMenu()
    }

    override fun onPrevTrigger(): InputResult = jump(-1) ?: home.onPrevTrigger()

    override fun onNextTrigger(): InputResult = jump(1) ?: home.onNextTrigger()

    private fun jump(delta: Int): InputResult? {
        val here = state
        if (bar.slot.value != null || !isOpen(here) || !triggersJump()) return null
        val group = retroGroups(here).beside(here.focusedGameIndex, delta)
            ?: return InputResult.handled(SoundType.BOUNDARY)
        actions.setCarouselRow(CarouselFocusRow.COVERS)
        moveTo(group.range.first)
        return InputResult.handled(SoundType.SECTION_CHANGE)
    }

    /**
     * False while the triggers change sections, as they do with Quick Navigation on or a second
     * screen up.
     */
    fun triggersJump(): Boolean = !actions.quickNavigation() && !actions.rowsFollowTriggers()

    override fun onPrevSection(): InputResult = offBar { home.onPrevSection() }

    override fun onNextSection(): InputResult = offBar { home.onNextSection() }

    private fun offBar(press: () -> InputResult): InputResult {
        bar.release()
        return press()
    }

    override fun onSecondaryAction(): InputResult = gameButton { home.onSecondaryAction() }

    override fun onLongSecondaryAction(): InputResult = gameButton { home.onLongSecondaryAction() }

    override fun onContextMenu(): InputResult = gameButton { home.onContextMenu() }

    override fun onLongContextMenu(): InputResult = gameButton { home.onLongContextMenu() }

    override fun onLongConfirm(): InputResult = gameButton { home.onLongConfirm() }

    override fun onSelect(): InputResult = gameButton { home.onSelect() }

    private fun gameButton(press: () -> InputResult): InputResult =
        if (bar.slot.value != null) InputResult.handled(SoundType.BOUNDARY) else press()

    override fun armsHold(event: GamepadEvent): Boolean = bar.slot.value == null && home.armsHold(event)
}
