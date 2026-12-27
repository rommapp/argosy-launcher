package com.nendo.argosy.ui.quickmenu

import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.gameoptions.GameOptionHandlers
import com.nendo.argosy.ui.gameoptions.GameOptionId
import com.nendo.argosy.ui.gameoptions.GameOptionRow
import com.nendo.argosy.data.model.GameButtonAction
import com.nendo.argosy.ui.input.GamePress
import com.nendo.argosy.ui.input.GamepadEvent
import com.nendo.argosy.ui.input.InputDispatcher
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.armsFaceHold
import com.nendo.argosy.ui.input.holdPress
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.common.PlayGameRoute

/**
 * Gamepad input for the quick menu, plus the touch entry points that share its actions.
 * [onOpenSearch] takes the query to open Search with, null for an empty field.
 */
class QuickMenuInputHandler(
    private val viewModel: QuickMenuViewModel,
    private val onGameSelect: (Long) -> Unit,
    private val onGamePlay: PlayGameRoute,
    private val onOpenSearch: (String?) -> Unit,
    private val onDismiss: () -> Unit
) : InputHandler {

    private inline fun whenVisible(block: (QuickMenuUiState) -> InputResult): InputResult {
        val state = viewModel.uiState.value
        if (!state.isVisible) return InputResult.UNHANDLED
        viewModel.exitTouchMode()
        if (state.picker != null) return InputResult.HANDLED
        return block(state)
    }

    private inline fun outsideActionsMenu(state: QuickMenuUiState, block: () -> InputResult): InputResult =
        if (state.actionsMenu != null) InputResult.HANDLED else block()

    private fun moved(result: Boolean): InputResult =
        if (result) InputResult.HANDLED else InputResult.handled(SoundType.BOUNDARY)

    override fun onUp(): InputResult = whenVisible { state ->
        outsideActionsMenu(state) { moved(viewModel.step(FocusStep.UP)) }
    }

    override fun onDown(): InputResult = whenVisible { state ->
        outsideActionsMenu(state) { moved(viewModel.step(FocusStep.DOWN)) }
    }

    override fun onLeft(): InputResult = horizontal(-1)

    override fun onRight(): InputResult = horizontal(1)

    private fun horizontal(delta: Int): InputResult = whenVisible { state ->
        outsideActionsMenu(state) {
            when {
                state.isHeaderFocused -> stepHeader(state, delta)
                else -> moved(viewModel.step(if (delta < 0) FocusStep.LEFT else FocusStep.RIGHT))
            }
        }
    }

    private fun stepHeader(state: QuickMenuUiState, delta: Int): InputResult =
        if (state.isHeaderPill && viewModel.stepHeaderEnum(delta)) {
            InputResult.handled(SoundType.TOGGLE)
        } else {
            InputResult.handled(SoundType.BOUNDARY)
        }

    override fun onConfirm(): InputResult = whenVisible { state ->
        if (state.actionsMenu != null) return@whenVisible InputResult.HANDLED
        if (state.tabsFocused) return@whenVisible moved(viewModel.step(FocusStep.DOWN))
        when (state.selectedOrb) {
            QuickMenuOrb.SEARCH -> confirmSearch(state, state.focusIndex)
            QuickMenuOrb.RANDOM -> confirmRandom(state, state.random.focus)
            else -> confirmGame(state)
        }
    }

    /**
     * Acts on Search tab stop [index], which [state] holds focus on: the field at
     * [SEARCH_FIELD_INDEX], then a recent search or a game. [press] is what reached a game.
     */
    fun confirmSearch(state: QuickMenuUiState, index: Int, press: GamePress = GamePress.CONFIRM): InputResult {
        if (index == SEARCH_FIELD_INDEX) {
            onOpenSearch(null)
            return InputResult.HANDLED
        }
        if (state.search.showsRecentlyAdded) return pressGame(state, press)
        val search = state.search.recentSearches.getOrNull(index - 1) ?: return InputResult.handled(SoundType.BOUNDARY)
        onOpenSearch(search.query)
        return InputResult.HANDLED
    }

    /**
     * Acts on Random [stop] the way A does, and the way a tap on it does.
     */
    fun confirmRandom(state: QuickMenuUiState, stop: RandomStop): InputResult {
        val random = state.random
        if (!random.isEnabled(stop)) return InputResult.handled(SoundType.BOUNDARY)
        val current = random.current
        return when (stop) {
            RandomStop.PLAY -> {
                current?.let { onGamePlay(it.id) }
                InputResult.HANDLED
            }
            RandomStop.ROLL -> {
                viewModel.rollAgain()
                InputResult.handled(SoundType.TOGGLE)
            }
            RandomStop.HISTORY -> {
                viewModel.pickRandom(random.historyFocus)
                InputResult.handled(SoundType.SELECT)
            }
            RandomStop.PLATFORM -> {
                viewModel.openPicker(QuickMenuPicker.PLATFORM)
                InputResult.handled(SoundType.OPEN_MODAL)
            }
            RandomStop.INSTALLED -> {
                viewModel.toggleRandomInstalledOnly()
                InputResult.handled(SoundType.TOGGLE)
            }
        }
    }

    private fun confirmGame(state: QuickMenuUiState): InputResult {
        if (state.isHeaderFocused) {
            if (state.isHeaderPill) return InputResult.handled(SoundType.SILENT)
            val picker = when (state.selectedOrb) {
                QuickMenuOrb.MOST_PLAYED -> QuickMenuPicker.RANKING
                QuickMenuOrb.FAVORITES -> QuickMenuPicker.SORT
                else -> return InputResult.handled(SoundType.BOUNDARY)
            }
            viewModel.openPicker(picker)
            return InputResult.handled(SoundType.OPEN_MODAL)
        }
        return pressGame(state, GamePress.CONFIRM)
    }

    /**
     * Runs what [press] does to the game the cursor is on, read from the player's game buttons.
     */
    fun pressGame(state: QuickMenuUiState, press: GamePress): InputResult {
        val game = state.actionGame() ?: return InputResult.handled(SoundType.BOUNDARY)
        return when (quickMenuPressAction(state.selectedOrb, state.gameButtons, press)) {
            GameButtonAction.PLAY -> {
                onGamePlay(game.id)
                InputResult.HANDLED
            }
            GameButtonAction.DETAILS -> {
                onGameSelect(game.id)
                InputResult.handled(SoundType.SELECT)
            }
            GameButtonAction.OPTIONS -> {
                viewModel.openActions(game)
                InputResult.handled(SoundType.OPEN_MODAL)
            }
            GameButtonAction.FAVORITE -> {
                viewModel.toggleFavorite(game.id)
                InputResult.HANDLED
            }
            GameButtonAction.ADD_TO_COLLECTION,
            GameButtonAction.SEARCH,
            GameButtonAction.FILTER,
            GameButtonAction.VIEW_SETTINGS,
            GameButtonAction.NOTHING -> InputResult.handled(SoundType.BOUNDARY)
        }
    }

    override fun onContextMenu(): InputResult = whenVisible { state ->
        outsideActionsMenu(state) {
            if (state.selectedOrb == QuickMenuOrb.RANDOM) confirmRandom(state, RandomStop.ROLL) else facePress(GamePress.X)
        }
    }

    override fun onLongContextMenu(): InputResult = facePress(GamePress.HOLD_X)

    override fun onSecondaryAction(): InputResult = facePress(GamePress.Y)

    override fun onLongSecondaryAction(): InputResult = facePress(GamePress.HOLD_Y)

    override fun armsHold(event: GamepadEvent): Boolean {
        val state = viewModel.uiState.value
        if (!state.isVisible || state.actionsMenu != null || state.actionGame() == null) return false
        return armsFaceHold(state.gameButtons, null, event)
    }

    private fun facePress(press: GamePress): InputResult = whenVisible { state ->
        outsideActionsMenu(state) {
            if (state.actionGame() == null) return@outsideActionsMenu InputResult.HANDLED
            pressGame(state, press)
        }
    }

    override fun onLongConfirm(): InputResult = whenVisible { state ->
        outsideActionsMenu(state) {
            if (state.actionGame() == null) return@outsideActionsMenu InputResult.HANDLED
            pressGame(state, holdPress(InputDispatcher.currentConfirmSource))
        }
    }

    /**
     * Runs [row] of the Options menu open on [menu]'s game, then closes the menu.
     */
    fun runGameOption(menu: GameActionsMenuState, row: GameOptionRow): InputResult = gameOptionHandlers(menu).run(row)

    internal fun gameOptionHandlers(menu: GameActionsMenuState): GameOptionHandlers {
        val gameId = menu.game.id
        return GameOptionHandlers(
            closeMenu = viewModel::closeActions,
            handlers = viewModel.playOptions.handlers(gameId, menu.playRows, onGamePlay) { viewModel.reload() } + mapOf(
                GameOptionId.FAVORITE to { _ -> viewModel.toggleFavorite(gameId) },
                GameOptionId.DETAILS to { _ -> onGameSelect(gameId) },
                GameOptionId.NOT_INTERESTED to { _ -> viewModel.toggleNotInterested(gameId) }
            )
        )
    }

    override fun onBack(): InputResult = whenVisible { state ->
        if (state.actionsMenu != null) {
            viewModel.closeActions()
            return@whenVisible InputResult.handled(SoundType.CLOSE_MODAL)
        }
        onDismiss()
        InputResult.HANDLED
    }

    override fun onLeftStickClick(): InputResult = whenVisible {
        onDismiss()
        InputResult.HANDLED
    }

    override fun onPrevSection(): InputResult = whenVisible { state ->
        outsideActionsMenu(state) {
            viewModel.moveSection(-1)
            InputResult.handled(SoundType.SECTION_CHANGE)
        }
    }

    override fun onNextSection(): InputResult = whenVisible { state ->
        outsideActionsMenu(state) {
            viewModel.moveSection(1)
            InputResult.handled(SoundType.SECTION_CHANGE)
        }
    }

    override fun onPrevTrigger(): InputResult = whenVisible { InputResult.HANDLED }

    override fun onNextTrigger(): InputResult = whenVisible { InputResult.HANDLED }

    override fun onMenu(): InputResult = whenVisible { state ->
        outsideActionsMenu(state) {
            if (state.selectedOrb == QuickMenuOrb.RANDOM) confirmRandom(state, RandomStop.PLAY) else InputResult.HANDLED
        }
    }

    override fun onSelect(): InputResult = whenVisible { state ->
        outsideActionsMenu(state) {
            if (state.actionGame() == null) return@outsideActionsMenu InputResult.HANDLED
            pressGame(state, GamePress.SELECT)
        }
    }
}
