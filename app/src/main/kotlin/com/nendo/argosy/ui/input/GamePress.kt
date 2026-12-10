package com.nendo.argosy.ui.input

import android.view.KeyEvent
import com.nendo.argosy.data.preferences.GameConfirmAction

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
    SELECT,
    TOUCH_TAP,
    TOUCH_LONG_PRESS
}

enum class GamePressAction { PLAY, DETAILS, OPTIONS }

/**
 * What [press] does to a game when Confirm is set to [setting]. One answer for every Home layout
 * and the Library.
 */
fun gamePressAction(setting: GameConfirmAction, press: GamePress): GamePressAction = when (press) {
    GamePress.CONFIRM, GamePress.TOUCH_TAP -> setting.asPressAction()
    GamePress.HOLD_GAMEPAD -> setting.other.asPressAction()
    GamePress.HOLD_REMOTE, GamePress.SELECT, GamePress.TOUCH_LONG_PRESS -> GamePressAction.OPTIONS
}

fun holdPress(source: ConfirmSource): GamePress = when (source) {
    ConfirmSource.GAMEPAD -> GamePress.HOLD_GAMEPAD
    ConfirmSource.REMOTE -> GamePress.HOLD_REMOTE
}

private fun GameConfirmAction.asPressAction(): GamePressAction = when (this) {
    GameConfirmAction.PLAY -> GamePressAction.PLAY
    GameConfirmAction.DETAILS -> GamePressAction.DETAILS
}
