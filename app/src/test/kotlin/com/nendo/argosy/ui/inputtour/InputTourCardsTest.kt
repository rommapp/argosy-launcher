package com.nendo.argosy.ui.inputtour

import com.nendo.argosy.R
import com.nendo.argosy.data.model.GameButtonAction
import com.nendo.argosy.data.model.GameButtonView
import com.nendo.argosy.data.model.GameButtons
import com.nendo.argosy.data.preferences.SelectSwapMode
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.controls.BindingGesture
import com.nendo.argosy.ui.controls.ControlBinding
import com.nendo.argosy.ui.controls.ControlsGuideState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InputTourCardsTest {

    private fun content(card: TourCard, guide: ControlsGuideState = ControlsGuideState(), swap: SelectSwapMode? = null) =
        tourCardContent(card, guide, swap)

    private fun TourCardContent.keyFor(button: InputButton): TourKey? = keys.find { it.buttons.first() == button }

    private fun TourCardContent.labels(): List<Pair<InputButton, Int>> = keys.map { it.buttons.first() to it.label }

    @Test
    fun `the tour is the intro then five cards in order`() {
        assertEquals(
            listOf(
                TourCard.INTRO,
                TourCard.FACE_BUTTONS,
                TourCard.SHOULDERS,
                TourCard.TRIGGERS,
                TourCard.QUICK_MENU,
                TourCard.QUICK_PANEL
            ),
            TourCard.entries
        )
    }

    @Test
    fun `the counter numbers the five cards after the intro and skips the intro`() {
        assertNull(TourCard.INTRO.pageNumber)
        assertEquals(
            listOf(1, 2, 3, 4, 5),
            listOf(
                TourCard.FACE_BUTTONS,
                TourCard.SHOULDERS,
                TourCard.TRIGGERS,
                TourCard.QUICK_MENU,
                TourCard.QUICK_PANEL
            ).map { it.pageNumber }
        )
        assertEquals(5, TOUR_PAGES.size)
    }

    @Test
    fun `the default table calls out Details, Back, Play, Favorite and Options`() {
        val face = content(TourCard.FACE_BUTTONS)
        assertEquals(
            mapOf(
                InputButton.Y to R.string.game_buttons_action_details,
                InputButton.A to R.string.game_buttons_action_play,
                InputButton.X to R.string.game_buttons_action_favorite,
                InputButton.SELECT to R.string.game_buttons_action_options,
                InputButton.B to R.string.input_tour_face_back
            ),
            face.keys.associate { it.buttons.first() to it.label }
        )
        assertEquals(
            listOf(TourAlternate(ControlBinding(listOf(InputButton.A), BindingGesture.HOLD), R.string.game_buttons_action_details)),
            face.keyFor(InputButton.A)?.alternates
        )
        assertEquals(
            listOf(TourAlternate(ControlBinding(listOf(InputButton.B), BindingGesture.HOLD), R.string.input_tour_face_hold_back)),
            face.keyFor(InputButton.B)?.alternates
        )
        assertEquals(setOf(InputButton.Y, InputButton.A, InputButton.X, InputButton.SELECT, InputButton.B), face.taught)
    }

    @Test
    fun `a button set to Nothing is left out`() {
        val buttons = GameButtons().withGlobal(GameButtons.X_PRESS, GameButtonAction.NOTHING)
        assertNotNull(buttons)
        val face = content(TourCard.FACE_BUTTONS, ControlsGuideState(buttons = buttons!!))
        assertNull(face.keyFor(InputButton.X))
        assertTrue(InputButton.X !in face.taught)
    }

    @Test
    fun `a swapped table follows the player`() {
        val buttons = GameButtons()
            .withGlobal(GameButtons.A_PRESS, GameButtonAction.DETAILS)!!
            .withGlobal(GameButtons.A_HOLD, GameButtonAction.PLAY)!!
        val a = content(TourCard.FACE_BUTTONS, ControlsGuideState(buttons = buttons)).keyFor(InputButton.A)
        assertEquals(R.string.game_buttons_action_details, a?.label)
        assertEquals(R.string.game_buttons_action_play, a?.alternates?.single()?.label)
    }

    @Test
    fun `an override on Home shows only under the Home view`() {
        val buttons = GameButtons().withOverride(GameButtonView.HOME, GameButtons.X_PRESS, GameButtonAction.ADD_TO_COLLECTION)!!
        fun xLabel(view: GameButtonView?) =
            content(TourCard.FACE_BUTTONS, ControlsGuideState(buttons = buttons, view = view)).keyFor(InputButton.X)?.label
        assertEquals(R.string.game_buttons_action_favorite, xLabel(null))
        assertEquals(GameButtonAction.ADD_TO_COLLECTION.labelRes, xLabel(GameButtonView.HOME))
        assertEquals(R.string.game_buttons_action_favorite, xLabel(GameButtonView.LIBRARY))
        assertEquals(R.string.game_buttons_action_favorite, xLabel(GameButtonView.COLLECTIONS))
    }

    @Test
    fun `a Select tap that swaps screens leaves Select out`() {
        assertNull(content(TourCard.FACE_BUTTONS, swap = SelectSwapMode.TAP).keyFor(InputButton.SELECT))
        assertNotNull(content(TourCard.FACE_BUTTONS, swap = SelectSwapMode.HOLD).keyFor(InputButton.SELECT))
    }

    @Test
    fun `with Quick Navigation off the shoulders change section and the triggers jump`() {
        val off = ControlsGuideState(quickNavigation = false)
        assertEquals(
            listOf(
                InputButton.LB to R.string.input_tour_shoulders_previous,
                InputButton.RB to R.string.input_tour_shoulders_next
            ),
            content(TourCard.SHOULDERS, off).labels()
        )
        assertEquals(
            listOf(
                InputButton.LT to R.string.input_tour_triggers_back,
                InputButton.RT to R.string.input_tour_triggers_ahead
            ),
            content(TourCard.TRIGGERS, off).labels()
        )
    }

    @Test
    fun `with Quick Navigation on the shoulders page, the triggers change section and the right stick jumps`() {
        val on = ControlsGuideState(quickNavigation = true)
        assertEquals(
            listOf(
                InputButton.LB to R.string.input_tour_shoulders_previous_page,
                InputButton.RB to R.string.input_tour_shoulders_next_page
            ),
            content(TourCard.SHOULDERS, on).labels()
        )
        assertEquals(
            listOf(
                InputButton.LT to R.string.input_tour_triggers_previous_section,
                InputButton.RT to R.string.input_tour_triggers_next_section,
                InputButton.RIGHT_STICK_VERTICAL to R.string.input_tour_triggers_stick_jump
            ),
            content(TourCard.TRIGGERS, on).labels()
        )
    }

    @Test
    fun `the quick menu key reads Open with Change Tab after it`() {
        assertEquals(
            listOf(
                InputButton.LEFT_STICK_CLICK to R.string.input_tour_menu_open,
                InputButton.LB to R.string.input_tour_menu_change_tab
            ),
            content(TourCard.QUICK_MENU).labels()
        )
    }

    @Test
    fun `the quick panel teaches only Open, with holding system Back left to the row under the preview`() {
        val panel = content(TourCard.QUICK_PANEL)
        assertEquals(listOf(InputButton.RIGHT_STICK_CLICK to R.string.input_tour_panel_open), panel.labels())
        assertEquals(BindingGesture.PRESS, panel.keyFor(InputButton.RIGHT_STICK_CLICK)?.gesture)
        assertNull(panel.keyFor(InputButton.SYSTEM_BACK))
        assertEquals(setOf(InputButton.RIGHT_STICK_CLICK, InputButton.B), panel.taught)
    }

    @Test
    fun `the section strip opens on the middle section, rounded down`() {
        assertEquals(listOf(0, 0, 0, 1, 1, 2, 2, 3), (0..7).map { stripStartSection(it) })
    }

    @Test
    fun `bound Select combos add their lines`() {
        val menu = content(TourCard.QUICK_MENU).keyFor(InputButton.LEFT_STICK_CLICK)
        val panel = content(TourCard.QUICK_PANEL).keyFor(InputButton.RIGHT_STICK_CLICK)
        assertEquals(
            listOf(ControlBinding(listOf(InputButton.SELECT, InputButton.LB), BindingGesture.TOGETHER)),
            menu?.alternates?.map { it.binding }
        )
        assertEquals(
            listOf(
                ControlBinding(listOf(InputButton.SELECT, InputButton.RB), BindingGesture.TOGETHER),
                ControlBinding(listOf(InputButton.B), BindingGesture.HOLD)
            ),
            panel?.alternates?.map { it.binding }
        )
    }

    @Test
    fun `unbound Select combos leave their lines out`() {
        val unbound = ControlsGuideState(selectLCombo = "none", selectRCombo = "none")
        assertEquals(emptyList<TourAlternate>(), content(TourCard.QUICK_MENU, unbound).keyFor(InputButton.LEFT_STICK_CLICK)?.alternates)
        assertEquals(
            listOf(ControlBinding(listOf(InputButton.B), BindingGesture.HOLD)),
            content(TourCard.QUICK_PANEL, unbound).keyFor(InputButton.RIGHT_STICK_CLICK)?.alternates?.map { it.binding }
        )
    }

    @Test
    fun `a combo bound to the other overlay moves to that card`() {
        val crossed = ControlsGuideState(selectLCombo = "quick_settings", selectRCombo = "quick_menu")
        assertEquals(
            listOf(ControlBinding(listOf(InputButton.SELECT, InputButton.RB), BindingGesture.TOGETHER)),
            content(TourCard.QUICK_MENU, crossed).keyFor(InputButton.LEFT_STICK_CLICK)?.alternates?.map { it.binding }
        )
    }

    @Test
    fun `the intro card comes first, has no key rows and lights the five taught areas`() {
        assertEquals(TourCard.INTRO, TourCard.entries.first())
        val intro = content(TourCard.INTRO)
        assertEquals(emptyList<TourKey>(), intro.keys)
        assertEquals(
            setOf(
                InputButton.A, InputButton.B, InputButton.X, InputButton.Y,
                InputButton.LB, InputButton.RB, InputButton.LT, InputButton.RT,
                InputButton.LEFT_STICK_CLICK, InputButton.RIGHT_STICK_CLICK
            ),
            intro.taught
        )
        assertNull(demoStepMs(TourCard.INTRO, stepMs = 1L, singleStepMs = 2L))
    }

    @Test
    fun `each lit button on the intro names the card that teaches it`() {
        assertEquals(
            mapOf(
                InputButton.A to TourCard.FACE_BUTTONS,
                InputButton.B to TourCard.FACE_BUTTONS,
                InputButton.X to TourCard.FACE_BUTTONS,
                InputButton.Y to TourCard.FACE_BUTTONS,
                InputButton.LB to TourCard.SHOULDERS,
                InputButton.RB to TourCard.SHOULDERS,
                InputButton.LT to TourCard.TRIGGERS,
                InputButton.RT to TourCard.TRIGGERS,
                InputButton.LEFT_STICK_CLICK to TourCard.QUICK_MENU,
                InputButton.RIGHT_STICK_CLICK to TourCard.QUICK_PANEL
            ),
            INTRO_LIT.associateWith { introTarget(it) }
        )
        assertNull(introTarget(InputButton.SELECT))
        assertNull(introTarget(InputButton.START))
        assertNull(introTarget(InputButton.DPAD))
    }

    @Test
    fun `the intro's first paragraph follows Quick Navigation and carries the A and B glyphs`() {
        assertEquals(R.string.input_tour_intro_actions, introActionsRes(quickNavigation = false))
        assertEquals(R.string.input_tour_intro_actions_quick_nav, introActionsRes(quickNavigation = true))
        assertEquals(listOf(InputButton.A, InputButton.B), INTRO_ACTION_GLYPHS)
    }

    @Test
    fun `the intro footer is Next only and every later card adds Back`() {
        assertEquals(listOf(TourFocus.NEXT), InputTourState(card = TourCard.INTRO).footer)
        TourCard.entries.drop(1).forEach { card ->
            assertEquals(TourFocus.BACK, InputTourState(card = card).footer.first())
        }
    }

    @Test
    fun `the Quick Panel footer is Back, Controls and Done`() {
        val panel = InputTourState(card = TourCard.QUICK_PANEL)
        assertTrue(panel.isLastCard)
        assertEquals(listOf(TourFocus.BACK, TourFocus.CONTROLS, TourFocus.NEXT), panel.footer)
        assertEquals(listOf(TourFocus.PANEL_TOGGLE, TourFocus.BACK, TourFocus.CONTROLS, TourFocus.NEXT), panel.focusables)
    }

    @Test
    fun `Face Buttons holds the icon and view pills above Back and Next`() {
        assertEquals(
            listOf(TourFocus.ICONS, TourFocus.VIEW, TourFocus.BACK, TourFocus.NEXT),
            InputTourState(card = TourCard.FACE_BUTTONS).focusables
        )
    }

    @Test
    fun `the view pill offers Everywhere then each view`() {
        assertEquals(
            listOf(null, GameButtonView.HOME, GameButtonView.LIBRARY, GameButtonView.COLLECTIONS),
            TOUR_VIEWS
        )
    }
}
