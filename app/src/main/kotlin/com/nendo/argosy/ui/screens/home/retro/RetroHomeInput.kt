package com.nendo.argosy.ui.screens.home.retro

import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.input.GamepadEvent
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.navigation.AppPages
import com.nendo.argosy.ui.navigation.Screen
import com.nendo.argosy.ui.retro.RetroBarControls
import com.nendo.argosy.ui.retro.RetroBarFocus
import com.nendo.argosy.ui.screens.home.HomeUiState
import com.nendo.argosy.ui.screens.home.carousel.CarouselFocusRow
import com.nendo.argosy.ui.screens.home.delegates.HomeInputActions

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
    pages: () -> AppPages
) : InputHandler by home {

    private val controls = RetroBarControls(bar, Screen.Home.route, pages = pages)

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
        return controls.enter()
    }

    override fun onDown(): InputResult = when {
        controls.slot != null -> controls.leave()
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
        controls.slot?.let { return controls.step(it, delta) }
        val here = state
        val last = here.currentItems.lastIndex
        val atEnd = here.focusedGameIndex == if (delta < 0) 0 else last
        if (!onCovers(here) || !atEnd || last < RETRO_LOOP_FROM - 1) return null
        moveTo(if (delta < 0) last else 0)
        return InputResult.handled(SoundType.SILENT)
    }

    override fun onConfirm(): InputResult = controls.slot?.let(controls::open) ?: home.onConfirm()

    /**
     * Opens the page at [slot] of the top bar, or the quick panel for the clock after the last page.
     */
    fun openSlot(slot: Int) {
        controls.open(slot)
    }

    override fun onBack(): InputResult = if (controls.slot != null) controls.leave() else home.onBack()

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
