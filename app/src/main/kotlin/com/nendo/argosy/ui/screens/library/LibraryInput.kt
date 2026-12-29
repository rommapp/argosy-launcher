package com.nendo.argosy.ui.screens.library

import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.components.filter.FilterPanelPress
import com.nendo.argosy.ui.gamesview.GamesViewConfirm
import com.nendo.argosy.ui.gamesview.GamesViewDirection
import com.nendo.argosy.ui.gamesview.GamesViewRegion
import com.nendo.argosy.ui.input.GamePress
import com.nendo.argosy.ui.input.GamepadEvent
import com.nendo.argosy.ui.input.InputDispatcher
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.input.holdPress

internal class LibraryInputHandler(
    private val viewModel: LibraryViewModel,
    private val isDefaultView: Boolean,
    private val onGameSelect: (Long) -> Unit,
    private val onMediaLibrarySelect: (String) -> Unit,
    private val onNavigateToDefault: () -> Unit,
    private val onDrawerToggle: () -> Unit
) : InputHandler {

    private val state: LibraryUiState get() = viewModel.uiState.value

    private val isLiftingPlatform: Boolean
        get() = state.let { it.isPlatformGrid && it.isReorderingPlatforms }

    private val LibraryUiState.hasInternalFocus: Boolean
        get() = isPlatformGrid || hasOverlay || isJumpListFocused

    private val LibraryUiState.isOnPlatformLanding: Boolean
        get() = isPlatformGrid && !hasOverlay

    private fun move(direction: FocusMove): InputResult {
        val current = state
        return when {
            isLiftingPlatform ->
                if (viewModel.moveHeldPlatformCell(direction)) InputResult.HANDLED else InputResult.handled(SoundType.BOUNDARY)
            current.isPlatformGrid ->
                if (viewModel.movePlatformGridFocus(direction)) InputResult.HANDLED else InputResult.UNHANDLED
            current.showAddToCollectionModal -> {
                when (direction) {
                    FocusMove.UP -> viewModel.moveCollectionFocusUp()
                    FocusMove.DOWN -> viewModel.moveCollectionFocusDown()
                    FocusMove.LEFT, FocusMove.RIGHT -> Unit
                }
                InputResult.HANDLED
            }
            current.showSetSwitcher -> {
                when (direction) {
                    FocusMove.UP -> viewModel.moveSetSwitcherFocus(-1)
                    FocusMove.DOWN -> viewModel.moveSetSwitcherFocus(1)
                    FocusMove.LEFT, FocusMove.RIGHT -> Unit
                }
                InputResult.HANDLED
            }
            current.showFilterMenu -> filterPress(direction.toFilterPress())
            current.showQuickMenu -> InputResult.HANDLED
            else -> moveInGamesView(direction, current.isJumpListFocused)
        }
    }

    private fun filterPress(press: FilterPanelPress): InputResult =
        if (viewModel.pressFilterPanel(press)) InputResult.HANDLED else InputResult.handled(SoundType.BOUNDARY)

    private fun moveInGamesView(direction: FocusMove, wasOnJumpList: Boolean): InputResult {
        val focusedBefore = state.focusedIndex
        if (!viewModel.gamesNavigator.move(direction.toGamesViewDirection())) return InputResult.UNHANDLED
        val jumped = wasOnJumpList && state.focusedIndex != focusedBefore
        return if (jumped) InputResult.handled(SoundType.SECTION_CHANGE) else InputResult.HANDLED
    }

    override fun onUp(): InputResult = move(FocusMove.UP)

    override fun onDown(): InputResult = move(FocusMove.DOWN)

    override fun onLeft(): InputResult = move(FocusMove.LEFT)

    override fun onRight(): InputResult = move(FocusMove.RIGHT)

    override fun onConfirm(): InputResult {
        val current = state
        return when {
            isLiftingPlatform -> {
                viewModel.dropPlatformCell()
                InputResult.handled(SoundType.SELECT)
            }
            current.isPlatformGrid -> {
                val headerStop = current.landingHeaderStop
                if (headerStop != null) {
                    viewModel.openFilterFrom(headerStop)
                } else {
                    viewModel.openLandingCell(current.platformGridFocusedIndex, onMediaLibrarySelect)
                }
                InputResult.HANDLED
            }
            current.showAddToCollectionModal -> {
                viewModel.confirmCollectionSelection()
                InputResult.HANDLED
            }
            current.showSetSwitcher -> {
                viewModel.selectSet(current.setSwitcherFocusIndex)
                InputResult.HANDLED
            }
            current.showFilterMenu -> {
                viewModel.pressFilterPanel(FilterPanelPress.CONFIRM)
                InputResult.HANDLED
            }
            current.showQuickMenu -> InputResult.HANDLED
            else -> when (viewModel.gamesNavigator.confirm()) {
                GamesViewConfirm.GAME -> viewModel.pressGame(GamePress.CONFIRM, onGameSelect)
                GamesViewConfirm.SWITCHER -> {
                    viewModel.openSetSwitcher()
                    InputResult.HANDLED
                }
                GamesViewConfirm.SEARCH -> {
                    viewModel.openFilterFrom(GamesViewRegion.SEARCH_BUTTON)
                    InputResult.HANDLED
                }
                GamesViewConfirm.FILTER -> {
                    viewModel.openFilterFrom(GamesViewRegion.FILTER_BUTTON)
                    InputResult.HANDLED
                }
                GamesViewConfirm.VIEW -> {
                    viewModel.openViewSettings()
                    InputResult.HANDLED
                }
                GamesViewConfirm.ACTION, GamesViewConfirm.CONSUMED -> InputResult.HANDLED
            }
        }
    }

    override fun onBack(): InputResult {
        val current = state
        return when {
            isLiftingPlatform -> {
                viewModel.cancelPlatformCellLift()
                InputResult.handled(SoundType.BACK)
            }
            current.showAddToCollectionModal -> {
                viewModel.dismissAddToCollectionModal()
                InputResult.HANDLED
            }
            current.showSetSwitcher -> {
                viewModel.closeSetSwitcher()
                InputResult.HANDLED
            }
            current.showFilterMenu -> {
                viewModel.pressFilterPanel(FilterPanelPress.BACK)
                InputResult.HANDLED
            }
            current.showQuickMenu -> {
                viewModel.toggleQuickMenu()
                InputResult.HANDLED
            }
            current.isPlatformGrid && viewModel.leaveLandingHeader() -> InputResult.HANDLED
            !current.isPlatformGrid && viewModel.gamesNavigator.back() -> InputResult.HANDLED
            current.canReturnToPlatformGrid && !current.isPlatformGrid -> {
                viewModel.returnToPlatformGrid()
                InputResult.HANDLED
            }
            isDefaultView -> InputResult.UNHANDLED
            else -> {
                onNavigateToDefault()
                InputResult.HANDLED
            }
        }
    }

    override fun onMenu(): InputResult {
        val current = state
        if (isLiftingPlatform) return InputResult.HANDLED
        if (current.showAddToCollectionModal) return InputResult.HANDLED
        if (current.showQuickMenu) {
            viewModel.toggleQuickMenu()
            return InputResult.UNHANDLED
        }
        if (current.showSetSwitcher) {
            viewModel.closeSetSwitcher()
            return InputResult.HANDLED
        }
        if (current.showFilterMenu) {
            viewModel.closeFilterMenu()
            return InputResult.HANDLED
        }
        onDrawerToggle()
        return InputResult.HANDLED
    }

    override fun onSecondaryAction(): InputResult {
        val current = state
        if (isLiftingPlatform) {
            viewModel.dropPlatformCell()
            return InputResult.handled(SoundType.SELECT)
        }
        if (current.isPlatformGrid) {
            return if (viewModel.liftPlatformCell()) InputResult.handled(SoundType.SELECT) else InputResult.HANDLED
        }
        if (current.showFilterMenu) {
            viewModel.clearCurrentCategoryFilters()
            return InputResult.HANDLED
        }
        if (current.hasOverlay) return InputResult.HANDLED
        return pressFocusedGame(GamePress.Y) ?: InputResult.UNHANDLED
    }

    override fun onLongSecondaryAction(): InputResult =
        if (state.hasOverlay) InputResult.HANDLED else pressFocusedGame(GamePress.HOLD_Y) ?: InputResult.HANDLED

    override fun onContextMenu(): InputResult {
        val current = state
        if (current.isPlatformGrid) {
            if (isLiftingPlatform || current.hasOverlay) return InputResult.HANDLED
            return if (viewModel.openCardArt()) InputResult.handled(SoundType.OPEN_MODAL) else InputResult.HANDLED
        }
        if (current.showAddToCollectionModal || current.showQuickMenu || current.showSetSwitcher) {
            return InputResult.HANDLED
        }
        if (current.showFilterMenu) {
            viewModel.closeFilterMenu()
            return InputResult.HANDLED
        }
        pressFocusedGame(GamePress.X)?.let { return it }
        viewModel.gamesNavigator.focusGames()
        viewModel.toggleFilterMenu()
        return InputResult.HANDLED
    }

    override fun onLongContextMenu(): InputResult =
        if (state.hasOverlay) InputResult.HANDLED else pressFocusedGame(GamePress.HOLD_X) ?: InputResult.HANDLED

    override fun armsHold(event: GamepadEvent): Boolean {
        val current = state
        if (current.hasOverlay || isLiftingPlatform || !onFocusedGame(current)) return false
        return viewModel.armsGameHold(event)
    }

    private fun onFocusedGame(current: LibraryUiState): Boolean =
        !current.isPlatformGrid && current.gamesFocus.onGames && current.focusedGame != null

    private fun pressFocusedGame(press: GamePress): InputResult? =
        if (onFocusedGame(state)) viewModel.pressGame(press, onGameSelect) else null

    override fun onSelect(): InputResult {
        val current = state
        if (isLiftingPlatform) return InputResult.HANDLED
        if (current.showAddToCollectionModal || current.showFilterMenu || current.showSetSwitcher) {
            return InputResult.HANDLED
        }
        if (com.nendo.argosy.ui.dualscreen.selectSwapsRoles()) return InputResult.UNHANDLED
        if (current.isPlatformGrid || !current.gamesFocus.onGames) return InputResult.HANDLED
        if (current.focusedGame != null) viewModel.pressGame(GamePress.SELECT, onGameSelect)
        return InputResult.HANDLED
    }

    override fun onLongSelect(): InputResult =
        if (state.hasOverlay || isLiftingPlatform) InputResult.HANDLED else InputResult.UNHANDLED

    override fun onLongConfirm(): InputResult {
        val current = state
        if (current.hasOverlay) return InputResult.HANDLED
        if (current.isPlatformGrid || current.focusedGame == null || !current.gamesFocus.onGames) {
            return InputResult.handled(SoundType.BOUNDARY)
        }
        return viewModel.pressGame(holdPress(InputDispatcher.currentConfirmSource), onGameSelect)
    }

    override fun onPrevSection(): InputResult = bumper(-1)

    override fun onNextSection(): InputResult = bumper(1)

    override fun onPrevTrigger(): InputResult = trigger(-1)

    override fun onNextTrigger(): InputResult = trigger(1)

    override fun onRightStickUp(): InputResult = sectionJump(-1)

    override fun onRightStickDown(): InputResult = sectionJump(1)

    private fun bumper(direction: Int): InputResult {
        val current = state
        return when {
            isLiftingPlatform -> InputResult.HANDLED
            current.showFilterMenu -> filterPress(
                if (direction < 0) FilterPanelPress.PAGE_UP else FilterPanelPress.PAGE_DOWN
            )
            !viewModel.quickNavigationEnabled.value -> switchPlatform(direction)
            current.hasInternalFocus && !current.isOnPlatformLanding -> InputResult.HANDLED
            else -> InputResult.UNHANDLED
        }
    }

    private fun trigger(direction: Int): InputResult {
        if (viewModel.quickNavigationEnabled.value) return switchPlatform(direction)
        return sectionJump(direction)
    }

    private fun sectionJump(direction: Int): InputResult {
        val current = state
        if (current.hasInternalFocus || isLiftingPlatform) return InputResult.HANDLED
        if (current.sectionLabels.isEmpty()) return InputResult.UNHANDLED
        viewModel.jumpToAdjacentSection(direction)
        return InputResult.handled(SoundType.SECTION_CHANGE)
    }

    private fun switchPlatform(direction: Int): InputResult {
        if (state.hasInternalFocus) return InputResult.HANDLED
        if (direction < 0) viewModel.previousPlatform() else viewModel.nextPlatform()
        return InputResult.HANDLED
    }
}

private fun FocusMove.toGamesViewDirection(): GamesViewDirection = when (this) {
    FocusMove.UP -> GamesViewDirection.UP
    FocusMove.DOWN -> GamesViewDirection.DOWN
    FocusMove.LEFT -> GamesViewDirection.LEFT
    FocusMove.RIGHT -> GamesViewDirection.RIGHT
}

private fun FocusMove.toFilterPress(): FilterPanelPress = when (this) {
    FocusMove.UP -> FilterPanelPress.UP
    FocusMove.DOWN -> FilterPanelPress.DOWN
    FocusMove.LEFT -> FilterPanelPress.LEFT
    FocusMove.RIGHT -> FilterPanelPress.RIGHT
}
