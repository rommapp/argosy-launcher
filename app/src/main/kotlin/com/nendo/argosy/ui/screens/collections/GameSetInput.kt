package com.nendo.argosy.ui.screens.collections

import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.dualscreen.selectSwapsRoles
import com.nendo.argosy.ui.gamesview.GamesViewConfirm
import com.nendo.argosy.ui.gamesview.GamesViewDirection
import com.nendo.argosy.ui.gamesview.GamesViewNavigator
import com.nendo.argosy.ui.input.GamePress
import com.nendo.argosy.ui.input.GamepadEvent
import com.nendo.argosy.ui.input.InputDispatcher
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.input.holdPress

internal interface GameSetInputScreen {
    val focusedGameId: Long?
    val isOnGames: Boolean
    val isBlocked: Boolean
    val isOptionsOpen: Boolean
    fun moveOptions(delta: Int)
    fun confirmOption()
    fun openSetOptions()
    fun dismissTop(): Boolean
    fun jumpSection(direction: Int): Boolean
}

internal fun gameSetInput(
    screen: GameSetInputScreen,
    navigator: GamesViewNavigator,
    actions: GameSetGameActions,
    hooks: GameSetGameHooks,
    onBack: () -> Unit
): InputHandler = object : InputHandler {
    private val held: Boolean
        get() = screen.isBlocked || screen.isOptionsOpen

    private fun heldOr(result: InputResult): InputResult = if (held) InputResult.HANDLED else result

    private fun move(direction: GamesViewDirection): InputResult {
        if (screen.isBlocked) return InputResult.HANDLED
        if (screen.isOptionsOpen) {
            when (direction) {
                GamesViewDirection.UP -> screen.moveOptions(-1)
                GamesViewDirection.DOWN -> screen.moveOptions(1)
                GamesViewDirection.LEFT, GamesViewDirection.RIGHT -> Unit
            }
            return InputResult.HANDLED
        }
        return if (navigator.move(direction)) InputResult.HANDLED else InputResult.UNHANDLED
    }

    private fun pressGame(press: GamePress): InputResult {
        val gameId = screen.focusedGameId
        if (!screen.isOnGames || gameId == null) return InputResult.handled(SoundType.BOUNDARY)
        return actions.press(gameId, press, hooks)
    }

    private fun heldPress(press: GamePress): InputResult = if (held) InputResult.HANDLED else pressGame(press)

    private fun sectionJump(direction: Int): InputResult = when {
        held -> InputResult.HANDLED
        screen.jumpSection(direction) -> InputResult.HANDLED
        else -> InputResult.UNHANDLED
    }

    override fun onUp(): InputResult = move(GamesViewDirection.UP)

    override fun onDown(): InputResult = move(GamesViewDirection.DOWN)

    override fun onLeft(): InputResult = move(GamesViewDirection.LEFT)

    override fun onRight(): InputResult = move(GamesViewDirection.RIGHT)

    override fun onConfirm(): InputResult {
        if (screen.isBlocked) return InputResult.HANDLED
        if (screen.isOptionsOpen) {
            screen.confirmOption()
            return InputResult.HANDLED
        }
        return when (navigator.confirm()) {
            GamesViewConfirm.GAME -> pressGame(GamePress.CONFIRM)
            GamesViewConfirm.ACTION -> {
                screen.openSetOptions()
                InputResult.handled(SoundType.OPEN_MODAL)
            }
            GamesViewConfirm.VIEW -> actions.openViewSettings()
            GamesViewConfirm.SWITCHER,
            GamesViewConfirm.SEARCH,
            GamesViewConfirm.FILTER,
            GamesViewConfirm.CONSUMED -> InputResult.HANDLED
        }
    }

    override fun onBack(): InputResult {
        if (screen.dismissTop() || screen.isBlocked || navigator.back()) return InputResult.HANDLED
        onBack()
        return InputResult.HANDLED
    }

    override fun onMenu(): InputResult = heldOr(InputResult.UNHANDLED)

    override fun onContextMenu(): InputResult = heldPress(GamePress.X)

    override fun onLongContextMenu(): InputResult = heldPress(GamePress.HOLD_X)

    override fun onSecondaryAction(): InputResult = heldPress(GamePress.Y)

    override fun onLongSecondaryAction(): InputResult = heldPress(GamePress.HOLD_Y)

    override fun onSelect(): InputResult {
        if (held) return InputResult.HANDLED
        if (selectSwapsRoles()) return InputResult.UNHANDLED
        return pressGame(GamePress.SELECT)
    }

    override fun onLongConfirm(): InputResult = heldPress(holdPress(InputDispatcher.currentConfirmSource))

    override fun armsHold(event: GamepadEvent): Boolean =
        !held && screen.isOnGames && screen.focusedGameId != null && actions.armsHold(event)

    override fun onPrevTrigger(): InputResult = sectionJump(-1)

    override fun onNextTrigger(): InputResult = sectionJump(1)

    override fun onPrevSection(): InputResult = heldOr(InputResult.UNHANDLED)

    override fun onNextSection(): InputResult = heldOr(InputResult.UNHANDLED)

    override fun onLongSelect(): InputResult = heldOr(InputResult.UNHANDLED)

    override fun onLeftStickClick(): InputResult = heldOr(InputResult.UNHANDLED)

    override fun onRightStickClick(): InputResult = heldOr(InputResult.UNHANDLED)

    override fun onRightStickUp(): InputResult = heldOr(InputResult.UNHANDLED)

    override fun onRightStickDown(): InputResult = heldOr(InputResult.UNHANDLED)

    override fun onRightStickLeft(): InputResult = heldOr(InputResult.UNHANDLED)

    override fun onRightStickRight(): InputResult = heldOr(InputResult.UNHANDLED)
}
