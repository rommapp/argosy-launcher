package com.nendo.argosy.data.model

import com.nendo.argosy.data.model.GameButtons.Companion.A_HOLD
import com.nendo.argosy.data.model.GameButtons.Companion.A_PRESS
import com.nendo.argosy.data.model.GameButtons.Companion.SELECT_PRESS
import com.nendo.argosy.data.model.GameButtons.Companion.X_PRESS
import com.nendo.argosy.data.model.GameButtons.Companion.Y_PRESS
import com.nendo.argosy.data.preferences.GameConfirmAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class GameButtonsTest {

    private val noOverrides = emptyMap<GameButtonView, String?>()

    @Test
    fun `defaults play on A, details on hold A and Y, favorite on X, options on Select`() {
        val buttons = GameButtons()
        assertEquals(GameButtonAction.PLAY, buttons.actionFor(A_PRESS, null))
        assertEquals(GameButtonAction.DETAILS, buttons.actionFor(A_HOLD, null))
        assertEquals(GameButtonAction.FAVORITE, buttons.actionFor(X_PRESS, null))
        assertEquals(GameButtonAction.DETAILS, buttons.actionFor(Y_PRESS, null))
        assertEquals(GameButtonAction.OPTIONS, buttons.actionFor(SELECT_PRESS, null))
        assertEquals(GameButtonAction.NOTHING, buttons.actionFor(GameButtons.Y_HOLD, null))
    }

    @Test
    fun `select has a press slot and no hold slot`() {
        val selectSlots = GameButtonSlot.ALL.filter { it.button == GameButton.SELECT }
        assertEquals(listOf(SELECT_PRESS), selectSlots)
        assertNull(GameButtonSlot.fromToken("SELECT_HOLD"))
    }

    @Test
    fun `with nothing stored a saved confirm of details swaps A press and hold`() {
        val buttons = GameButtons.decode(null, noOverrides, GameConfirmAction.DETAILS)
        assertEquals(GameButtonAction.DETAILS, buttons.actionFor(A_PRESS, null))
        assertEquals(GameButtonAction.PLAY, buttons.actionFor(A_HOLD, null))
        assertEquals(GameButtonAction.DETAILS, buttons.actionFor(Y_PRESS, null))
    }

    @Test
    fun `with nothing stored a saved confirm of play keeps the defaults`() {
        assertEquals(GameButtons(), GameButtons.decode(null, noOverrides, GameConfirmAction.PLAY))
        assertEquals(GameButtons(), GameButtons.decode(null, noOverrides, null))
    }

    @Test
    fun `a stored table wins over the saved confirm`() {
        val stored = GameButtons().withGlobal(Y_PRESS, GameButtonAction.ADD_TO_COLLECTION)!!
        val decoded = GameButtons.decode(stored.encodeGlobal(), noOverrides, GameConfirmAction.DETAILS)
        assertEquals(GameButtonAction.PLAY, decoded.actionFor(A_PRESS, null))
        assertEquals(GameButtonAction.ADD_TO_COLLECTION, decoded.actionFor(Y_PRESS, null))
    }

    @Test
    fun `a table survives encoding with its overrides`() {
        val buttons = GameButtons()
            .withGlobal(X_PRESS, GameButtonAction.ADD_TO_COLLECTION)!!
            .withOverride(GameButtonView.LIBRARY, Y_PRESS, GameButtonAction.FILTER)!!
        val decoded = GameButtons.decode(
            buttons.encodeGlobal(),
            GameButtonView.entries.associateWith { buttons.encodeOverride(it) },
            null
        )
        assertEquals(buttons, decoded)
    }

    @Test
    fun `unknown tokens are skipped and the rest of the table is kept`() {
        val decoded = GameButtons.decode("Y_PRESS:FAVORITE;Z_PRESS:PLAY;X_PRESS:TELEPORT", noOverrides, null)
        assertEquals(GameButtonAction.FAVORITE, decoded.actionFor(Y_PRESS, null))
        assertEquals(GameButtonAction.FAVORITE, decoded.actionFor(X_PRESS, null))
    }

    @Test
    fun `a stored table that fails the guards falls back to the defaults`() {
        val decoded = GameButtons.decode("A_PRESS:NOTHING", noOverrides, null)
        assertEquals(GameButtons(), decoded)
    }

    @Test
    fun `an override that fails the guards is dropped and the other views kept`() {
        val decoded = GameButtons.decode(
            null,
            mapOf(
                GameButtonView.HOME to "SELECT_PRESS:FAVORITE",
                GameButtonView.LIBRARY to "Y_PRESS:FILTER"
            ),
            null
        )
        assertEquals(GameButtonAction.OPTIONS, decoded.actionFor(SELECT_PRESS, GameButtonView.HOME))
        assertEquals(GameButtonAction.FILTER, decoded.actionFor(Y_PRESS, GameButtonView.LIBRARY))
    }

    @Test
    fun `a view follows the global table until it overrides a slot`() {
        val buttons = GameButtons().withOverride(GameButtonView.HOME, Y_PRESS, GameButtonAction.FAVORITE)!!
        assertEquals(GameButtonAction.FAVORITE, buttons.actionFor(Y_PRESS, GameButtonView.HOME))
        assertEquals(GameButtonAction.DETAILS, buttons.actionFor(Y_PRESS, GameButtonView.LIBRARY))
        assertEquals(GameButtonAction.DETAILS, buttons.actionFor(Y_PRESS, null))
    }

    @Test
    fun `clearing an override returns the slot to the global table`() {
        val buttons = GameButtons()
            .withOverride(GameButtonView.HOME, Y_PRESS, GameButtonAction.FAVORITE)!!
            .withOverride(GameButtonView.HOME, Y_PRESS, null)!!
        assertEquals(GameButtons(), buttons)
    }

    @Test
    fun `A press can never do nothing`() {
        assertNull(GameButtons().withGlobal(A_PRESS, GameButtonAction.NOTHING))
        assertNull(GameButtons().withOverride(GameButtonView.LIBRARY, A_PRESS, GameButtonAction.NOTHING))
    }

    @Test
    fun `options cannot lose its last slot globally or in a view`() {
        assertNull(GameButtons().withGlobal(SELECT_PRESS, GameButtonAction.FAVORITE))
        assertNull(GameButtons().withOverride(GameButtonView.HOME, SELECT_PRESS, GameButtonAction.FAVORITE))
        val moved = GameButtons().withGlobal(Y_PRESS, GameButtonAction.OPTIONS)
        assertNotNull(moved)
        assertNotNull(moved!!.withGlobal(SELECT_PRESS, GameButtonAction.FAVORITE))
    }

    @Test
    fun `a view override cannot strand options that the global table moved`() {
        val moved = GameButtons()
            .withGlobal(Y_PRESS, GameButtonAction.OPTIONS)!!
            .withGlobal(SELECT_PRESS, GameButtonAction.FAVORITE)!!
        assertNull(moved.withOverride(GameButtonView.LIBRARY, Y_PRESS, GameButtonAction.FILTER))
    }

    @Test
    fun `the global table refuses view-only actions`() {
        assertNull(GameButtons().withGlobal(Y_PRESS, GameButtonAction.FILTER))
        assertNull(GameButtons().withGlobal(Y_PRESS, GameButtonAction.VIEW_SETTINGS))
    }

    @Test
    fun `home offers view settings but not filter`() {
        assertNull(GameButtons().withOverride(GameButtonView.HOME, Y_PRESS, GameButtonAction.FILTER))
        assertNotNull(GameButtons().withOverride(GameButtonView.HOME, Y_PRESS, GameButtonAction.VIEW_SETTINGS))
        assertNotNull(GameButtons().withOverride(GameButtonView.COLLECTIONS, Y_PRESS, GameButtonAction.FILTER))
    }

    @Test
    fun `a stored global view-only action is dropped on read`() {
        val decoded = GameButtons.decode("Y_PRESS:FILTER", noOverrides, null)
        assertEquals(GameButtonAction.DETAILS, decoded.actionFor(Y_PRESS, null))
    }
}
