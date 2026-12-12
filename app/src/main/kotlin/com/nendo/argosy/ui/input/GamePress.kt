package com.nendo.argosy.ui.input

import android.view.KeyEvent
import com.nendo.argosy.data.model.GameButtonAction
import com.nendo.argosy.data.model.GameButtonView
import com.nendo.argosy.data.model.GameButtons

/**
 * The device a Confirm came from. A remote's OK and a keyboard's Enter are [REMOTE]; a pad's
 * confirm button is [GAMEPAD].
 */
enum class ConfirmSource { GAMEPAD, REMOTE }

fun confirmSourceOf(keyCode: Int): ConfirmSource = when (keyCode) {
    KeyEvent.KEYCODE_DPAD_CENTER,
    KeyEvent.KEYCODE_ENTER -> ConfirmSource.REMOTE
    else -> ConfirmSource.GAMEPAD
}

/**
 * A press aimed at a game in a list or grid. [TOUCH_TAP] is a tap on the game that already holds
 * focus.
 */
enum class GamePress {
    CONFIRM,
    HOLD_GAMEPAD,
    HOLD_REMOTE,
    X,
    HOLD_X,
    Y,
    HOLD_Y,
    SELECT,
    TOUCH_TAP,
    TOUCH_LONG_PRESS
}

/**
 * What [press] does to a game in [view], read from the player's [buttons]. A null [view] is a
 * game list that has no overrides of its own. A remote has no X or Y, so its long OK and a touch
 * long press always open Options, and a tap does what A does.
 */
fun gamePressAction(buttons: GameButtons, view: GameButtonView?, press: GamePress): GameButtonAction =
    when (press) {
        GamePress.CONFIRM, GamePress.TOUCH_TAP -> buttons.actionFor(GameButtons.A_PRESS, view)
        GamePress.HOLD_GAMEPAD -> buttons.actionFor(GameButtons.A_HOLD, view)
        GamePress.X -> buttons.actionFor(GameButtons.X_PRESS, view)
        GamePress.HOLD_X -> buttons.actionFor(GameButtons.X_HOLD, view)
        GamePress.Y -> buttons.actionFor(GameButtons.Y_PRESS, view)
        GamePress.HOLD_Y -> buttons.actionFor(GameButtons.Y_HOLD, view)
        GamePress.SELECT -> buttons.actionFor(GameButtons.SELECT_PRESS, view)
        GamePress.HOLD_REMOTE, GamePress.TOUCH_LONG_PRESS -> GameButtonAction.OPTIONS
    }

fun holdPress(source: ConfirmSource): GamePress = when (source) {
    ConfirmSource.GAMEPAD -> GamePress.HOLD_GAMEPAD
    ConfirmSource.REMOTE -> GamePress.HOLD_REMOTE
}

/**
 * Whether [view] binds a hold to the face button behind [event], so the press waits for release.
 * Glyph X is [GamepadEvent.ContextMenu] and glyph Y is [GamepadEvent.SecondaryAction].
 */
fun armsFaceHold(buttons: GameButtons, view: GameButtonView?, event: GamepadEvent): Boolean {
    val slot = when (event) {
        GamepadEvent.ContextMenu -> GameButtons.X_HOLD
        GamepadEvent.SecondaryAction -> GameButtons.Y_HOLD
        else -> return false
    }
    return buttons.actionFor(slot, view) != GameButtonAction.NOTHING
}
