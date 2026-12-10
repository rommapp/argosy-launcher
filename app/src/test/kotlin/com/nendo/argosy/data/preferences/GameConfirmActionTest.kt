package com.nendo.argosy.data.preferences

import org.junit.Assert.assertEquals
import org.junit.Test

class GameConfirmActionTest {

    @Test
    fun `a device that never chose plays on confirm`() {
        assertEquals(GameConfirmAction.PLAY, GameConfirmAction.fromString(null))
        assertEquals(GameConfirmAction.PLAY, ControlsPreferences().gameConfirmAction)
        assertEquals(GameConfirmAction.PLAY, UserPreferences().gameConfirmAction)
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

    @Test
    fun `the other action of each value is the remaining one`() {
        assertEquals(GameConfirmAction.DETAILS, GameConfirmAction.PLAY.other)
        assertEquals(GameConfirmAction.PLAY, GameConfirmAction.DETAILS.other)
    }
}
