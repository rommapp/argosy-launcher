package com.nendo.argosy.ui.input

import android.view.KeyEvent
import com.nendo.argosy.data.preferences.GameConfirmAction
import org.junit.Assert.assertEquals
import org.junit.Test

class GamePressTest {

    @Test
    fun `confirm runs the chosen action`() {
        assertEquals(GamePressAction.PLAY, gamePressAction(GameConfirmAction.PLAY, GamePress.CONFIRM))
        assertEquals(GamePressAction.DETAILS, gamePressAction(GameConfirmAction.DETAILS, GamePress.CONFIRM))
    }

    @Test
    fun `a tap on the focused game follows the same setting as confirm`() {
        GameConfirmAction.entries.forEach { setting ->
            assertEquals(
                gamePressAction(setting, GamePress.CONFIRM),
                gamePressAction(setting, GamePress.TOUCH_TAP)
            )
        }
    }

    @Test
    fun `a held gamepad confirm runs the action confirm is not set to`() {
        assertEquals(GamePressAction.DETAILS, gamePressAction(GameConfirmAction.PLAY, GamePress.HOLD_GAMEPAD))
        assertEquals(GamePressAction.PLAY, gamePressAction(GameConfirmAction.DETAILS, GamePress.HOLD_GAMEPAD))
    }

    @Test
    fun `a held remote confirm, a long press and select open options under either setting`() {
        val optionsPresses = listOf(GamePress.HOLD_REMOTE, GamePress.TOUCH_LONG_PRESS, GamePress.SELECT)
        GameConfirmAction.entries.forEach { setting ->
            optionsPresses.forEach { press ->
                assertEquals("$setting $press", GamePressAction.OPTIONS, gamePressAction(setting, press))
            }
        }
    }

    @Test
    fun `no press runs the same action as the held gamepad confirm under one setting`() {
        GameConfirmAction.entries.forEach { setting ->
            val confirm = gamePressAction(setting, GamePress.CONFIRM)
            val hold = gamePressAction(setting, GamePress.HOLD_GAMEPAD)
            assertEquals(setOf(GamePressAction.PLAY, GamePressAction.DETAILS), setOf(confirm, hold))
        }
    }

    @Test
    fun `ok and enter are remote confirms and pad buttons are gamepad confirms`() {
        assertEquals(ConfirmSource.REMOTE, confirmSourceOf(KeyEvent.KEYCODE_DPAD_CENTER))
        assertEquals(ConfirmSource.REMOTE, confirmSourceOf(KeyEvent.KEYCODE_ENTER))
        assertEquals(ConfirmSource.GAMEPAD, confirmSourceOf(KeyEvent.KEYCODE_BUTTON_A))
        assertEquals(ConfirmSource.GAMEPAD, confirmSourceOf(KeyEvent.KEYCODE_BUTTON_B))
    }

    @Test
    fun `the hold kind follows where the confirm came from`() {
        assertEquals(GamePress.HOLD_GAMEPAD, holdPress(ConfirmSource.GAMEPAD))
        assertEquals(GamePress.HOLD_REMOTE, holdPress(ConfirmSource.REMOTE))
    }

    @Test
    fun `both confirm keys still map to the confirm event`() {
        assertEquals(GamepadEvent.Confirm, mapKeycodeToGamepadEvent(KeyEvent.KEYCODE_BUTTON_A))
        assertEquals(GamepadEvent.Confirm, mapKeycodeToGamepadEvent(KeyEvent.KEYCODE_DPAD_CENTER))
        assertEquals(GamepadEvent.Confirm, mapKeycodeToGamepadEvent(KeyEvent.KEYCODE_ENTER))
    }
}
