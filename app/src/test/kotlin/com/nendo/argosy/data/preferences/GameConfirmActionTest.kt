package com.nendo.argosy.data.preferences

import com.nendo.argosy.data.model.GameButtons
import org.junit.Assert.assertEquals
import org.junit.Test

class GameConfirmActionTest {

    @Test
    fun `a device that never chose gets the default game buttons`() {
        assertEquals(GameConfirmAction.PLAY, GameConfirmAction.fromString(null))
        assertEquals(GameButtons(), ControlsPreferences().gameButtons)
        assertEquals(GameButtons(), UserPreferences().controls.gameButtons)
    }

    @Test
    fun `an unknown stored token falls back to play`() {
        assertEquals(GameConfirmAction.PLAY, GameConfirmAction.fromString("OPEN_MENU"))
    }

    @Test
    fun `each stored token reads back as its own action`() {
        GameConfirmAction.entries.forEach {
            assertEquals(it, GameConfirmAction.fromString(it.name))
        }
    }
}
