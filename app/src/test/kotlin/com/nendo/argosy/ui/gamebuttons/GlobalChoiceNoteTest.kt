package com.nendo.argosy.ui.gamebuttons

import com.nendo.argosy.R
import com.nendo.argosy.data.model.GameButton
import com.nendo.argosy.data.model.GameButtonAction
import com.nendo.argosy.data.model.GameButtonView
import com.nendo.argosy.data.model.GameButtons
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GlobalChoiceNoteTest {

    private val defaults = GameButtons()

    @Test
    fun `an action every list has carries no note`() {
        assertNull(globalChoiceNoteRes(defaults, GameButtons.Y_PRESS, GameButtonAction.FAVORITE))
    }

    @Test
    fun `filter and view settings name their screens, on A press too`() {
        listOf(GameButtons.Y_PRESS, GameButtons.A_PRESS).forEach { slot ->
            assertEquals(
                R.string.game_buttons_scope_filter,
                globalChoiceNoteRes(defaults, slot, GameButtonAction.FILTER)
            )
            assertEquals(
                R.string.game_buttons_scope_view_settings,
                globalChoiceNoteRes(defaults, slot, GameButtonAction.VIEW_SETTINGS)
            )
        }
    }

    @Test
    fun `a refused choice says why`() {
        assertEquals(
            R.string.game_buttons_picker_refused_a_press,
            globalChoiceNoteRes(defaults, GameButtons.A_PRESS, GameButtonAction.NOTHING)
        )
        assertEquals(
            R.string.game_buttons_picker_refused_options,
            globalChoiceNoteRes(defaults, GameButtons.SELECT_PRESS, GameButtonAction.FILTER)
        )
    }

    @Test
    fun `a global filter is hinted in the library and not on home or in search`() {
        val buttons = defaults.withGlobal(GameButtons.Y_PRESS, GameButtonAction.FILTER)!!
        assertEquals(GameButtonAction.FILTER, hintedGameButtons(buttons, GameButtonView.LIBRARY).toMap()[GameButton.Y])
        assertNull(hintedGameButtons(buttons, GameButtonView.HOME).toMap()[GameButton.Y])
        assertNull(hintedGameButtons(buttons, null).toMap()[GameButton.Y])
    }

    @Test
    fun `a screen without the filter drops its hint and keeps the other one`() {
        val buttons = defaults.withGlobal(GameButtons.Y_PRESS, GameButtonAction.FILTER)!!
        val inside = hintedGameButtons(buttons, GameButtonView.COLLECTIONS).toMap()
        val shelves = hintedGameButtons(buttons, GameButtonView.COLLECTIONS, setOf(GameButtonAction.FILTER)).toMap()

        assertEquals(GameButtonAction.FILTER, inside[GameButton.Y])
        assertEquals(mapOf(GameButton.X to GameButtonAction.FAVORITE), shelves)
    }

    @Test
    fun `the collections picker says where the filter runs`() {
        assertEquals(
            R.string.game_buttons_scope_filter,
            viewChoiceNoteRes(GameButtonView.COLLECTIONS, GameButtonAction.FILTER)
        )
        assertNull(viewChoiceNoteRes(GameButtonView.LIBRARY, GameButtonAction.FILTER))
        assertNull(viewChoiceNoteRes(GameButtonView.COLLECTIONS, GameButtonAction.VIEW_SETTINGS))
    }
}
