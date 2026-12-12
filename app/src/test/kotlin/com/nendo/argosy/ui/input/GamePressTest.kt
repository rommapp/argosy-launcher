package com.nendo.argosy.ui.input

import android.view.KeyEvent
import com.nendo.argosy.data.model.GameButtonAction
import com.nendo.argosy.data.model.GameButtonView
import com.nendo.argosy.data.model.GameButtons
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GamePressTest {

    private val defaults = GameButtons()

    private val detailsOnA = checkNotNull(
        defaults.withGlobal(GameButtons.A_PRESS, GameButtonAction.DETAILS)
            ?.withGlobal(GameButtons.A_HOLD, GameButtonAction.PLAY)
    )

    @Test
    fun `each press reads its own slot of the table`() {
        assertEquals(GameButtonAction.PLAY, gamePressAction(defaults, null, GamePress.CONFIRM))
        assertEquals(GameButtonAction.DETAILS, gamePressAction(defaults, null, GamePress.HOLD_GAMEPAD))
        assertEquals(GameButtonAction.FAVORITE, gamePressAction(defaults, null, GamePress.X))
        assertEquals(GameButtonAction.NOTHING, gamePressAction(defaults, null, GamePress.HOLD_X))
        assertEquals(GameButtonAction.DETAILS, gamePressAction(defaults, null, GamePress.Y))
        assertEquals(GameButtonAction.NOTHING, gamePressAction(defaults, null, GamePress.HOLD_Y))
        assertEquals(GameButtonAction.OPTIONS, gamePressAction(defaults, null, GamePress.SELECT))
    }

    @Test
    fun `a changed slot changes only that press`() {
        assertEquals(GameButtonAction.DETAILS, gamePressAction(detailsOnA, null, GamePress.CONFIRM))
        assertEquals(GameButtonAction.PLAY, gamePressAction(detailsOnA, null, GamePress.HOLD_GAMEPAD))
        assertEquals(GameButtonAction.FAVORITE, gamePressAction(detailsOnA, null, GamePress.X))
    }

    @Test
    fun `a tap on the focused game does what A press does`() {
        listOf(defaults, detailsOnA).forEach { buttons ->
            assertEquals(
                gamePressAction(buttons, null, GamePress.CONFIRM),
                gamePressAction(buttons, null, GamePress.TOUCH_TAP)
            )
        }
    }

    @Test
    fun `a held remote confirm and a touch long press open options whatever the table says`() {
        listOf(defaults, detailsOnA).forEach { buttons ->
            assertEquals(GameButtonAction.OPTIONS, gamePressAction(buttons, null, GamePress.HOLD_REMOTE))
            assertEquals(GameButtonAction.OPTIONS, gamePressAction(buttons, null, GamePress.TOUCH_LONG_PRESS))
        }
    }

    @Test
    fun `a view override applies to that view and no other`() {
        val filterOnY = checkNotNull(
            defaults.withOverride(GameButtonView.LIBRARY, GameButtons.Y_PRESS, GameButtonAction.FILTER)
        )
        assertEquals(GameButtonAction.FILTER, gamePressAction(filterOnY, GameButtonView.LIBRARY, GamePress.Y))
        assertEquals(GameButtonAction.DETAILS, gamePressAction(filterOnY, GameButtonView.HOME, GamePress.Y))
        assertEquals(GameButtonAction.DETAILS, gamePressAction(filterOnY, null, GamePress.Y))
    }

    @Test
    fun `a face button defers to release only where its hold is bound`() {
        assertFalse(armsFaceHold(defaults, null, GamepadEvent.ContextMenu))
        assertFalse(armsFaceHold(defaults, null, GamepadEvent.SecondaryAction))
        val holdX = checkNotNull(
            defaults.withOverride(GameButtonView.HOME, GameButtons.X_HOLD, GameButtonAction.ADD_TO_COLLECTION)
        )
        assertTrue(armsFaceHold(holdX, GameButtonView.HOME, GamepadEvent.ContextMenu))
        assertFalse(armsFaceHold(holdX, GameButtonView.HOME, GamepadEvent.SecondaryAction))
        assertFalse(armsFaceHold(holdX, GameButtonView.LIBRARY, GamepadEvent.ContextMenu))
    }

    @Test
    fun `no event but the two face buttons arms a hold`() {
        val allHeld = checkNotNull(
            defaults.withGlobal(GameButtons.X_HOLD, GameButtonAction.DETAILS)
                ?.withGlobal(GameButtons.Y_HOLD, GameButtonAction.DETAILS)
        )
        assertFalse(armsFaceHold(allHeld, null, GamepadEvent.Confirm))
        assertFalse(armsFaceHold(allHeld, null, GamepadEvent.Select))
        assertTrue(armsFaceHold(allHeld, null, GamepadEvent.ContextMenu))
        assertTrue(armsFaceHold(allHeld, null, GamepadEvent.SecondaryAction))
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
