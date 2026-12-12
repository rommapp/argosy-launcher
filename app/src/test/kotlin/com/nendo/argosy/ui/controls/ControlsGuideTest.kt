package com.nendo.argosy.ui.controls

import com.nendo.argosy.R
import com.nendo.argosy.data.model.GameButtonAction
import com.nendo.argosy.data.model.GameButtonView
import com.nendo.argosy.data.model.GameButtons
import com.nendo.argosy.data.preferences.SelectSwapMode
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.ui.components.InputButton
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ControlsGuideTest {

    private fun guide(state: ControlsGuideState = ControlsGuideState(), selectSwap: SelectSwapMode? = null) =
        controllerGuide(state, selectSwap)

    private fun ControllerGuide.all() = moving + games + menus

    private fun ControllerGuide.waysTo(label: Int): List<ControlBinding>? = all().find { it.label == label }?.bindings

    private fun press(vararg buttons: InputButton) = ControlBinding(buttons.toList())

    private fun hold(button: InputButton) = ControlBinding(listOf(button), BindingGesture.HOLD)

    private fun together(vararg buttons: InputButton) = ControlBinding(buttons.toList(), BindingGesture.TOGETHER)

    @Test
    fun `every job is listed once`() {
        val states = GameButtonView.entries.flatMap { view ->
            listOf(true, false).map { ControlsGuideState(view = view, quickNavigation = it) }
        }
        states.forEach { state ->
            (SelectSwapMode.entries + null).forEach { swap ->
                val labels = guide(state, swap).all().map { it.label }
                assertEquals(labels.distinct(), labels)
            }
        }
    }

    @Test
    fun `the default game buttons list each action with every way to run it`() {
        val guide = guide()
        assertEquals(listOf(press(InputButton.A)), guide.waysTo(GameButtonAction.PLAY.labelRes))
        assertEquals(
            listOf(press(InputButton.Y), hold(InputButton.A)),
            guide.waysTo(GameButtonAction.DETAILS.labelRes)
        )
        assertEquals(listOf(press(InputButton.SELECT)), guide.waysTo(GameButtonAction.OPTIONS.labelRes))
    }

    @Test
    fun `the quick menu and quick panel carry their stick, combo and hold`() {
        val guide = guide()
        assertEquals(
            listOf(press(InputButton.LEFT_STICK_CLICK), together(InputButton.SELECT, InputButton.LB)),
            guide.waysTo(R.string.controls_guide_job_quick_menu)
        )
        assertEquals(
            listOf(
                press(InputButton.RIGHT_STICK_CLICK),
                together(InputButton.SELECT, InputButton.RB),
                hold(InputButton.B)
            ),
            guide.waysTo(R.string.controls_guide_job_quick_panel)
        )
    }

    @Test
    fun `a select combo turned off is not listed`() {
        val guide = guide(ControlsGuideState(selectLCombo = "none", selectRCombo = "none"))
        assertEquals(
            listOf(press(InputButton.LEFT_STICK_CLICK)),
            guide.waysTo(R.string.controls_guide_job_quick_menu)
        )
    }

    @Test
    fun `a screen with its own button shows that job there and nowhere else`() {
        val buttons = GameButtons().withOverride(GameButtonView.LIBRARY, GameButtons.X_PRESS, GameButtonAction.FILTER)!!
        val library = guide(ControlsGuideState(buttons = buttons, view = GameButtonView.LIBRARY))
        val home = guide(ControlsGuideState(buttons = buttons, view = GameButtonView.HOME))
        assertEquals(listOf(press(InputButton.X)), library.waysTo(GameButtonAction.FILTER.labelRes))
        assertNull(library.waysTo(GameButtonAction.FAVORITE.labelRes))
        assertEquals(listOf(press(InputButton.X)), home.waysTo(GameButtonAction.FAVORITE.labelRes))
        assertNull(home.waysTo(GameButtonAction.FILTER.labelRes))
    }

    @Test
    fun `quick navigation decides what the shoulders, triggers and right stick do`() {
        val on = guide(ControlsGuideState(view = GameButtonView.LIBRARY, quickNavigation = true))
        assertEquals(
            listOf(press(InputButton.LB, InputButton.RB)),
            on.waysTo(R.string.controls_guide_job_change_page)
        )
        assertEquals(
            listOf(press(InputButton.LT, InputButton.RT)),
            on.waysTo(R.string.controls_guide_job_change_section)
        )
        assertEquals(
            listOf(press(InputButton.RIGHT_STICK_VERTICAL)),
            on.waysTo(R.string.controls_guide_job_jump_list)
        )

        val off = guide(ControlsGuideState(view = GameButtonView.LIBRARY, quickNavigation = false))
        assertNull(off.waysTo(R.string.controls_guide_job_change_page))
        assertEquals(
            listOf(press(InputButton.LB, InputButton.RB)),
            off.waysTo(R.string.controls_guide_job_change_section)
        )
        assertEquals(
            listOf(press(InputButton.LT, InputButton.RT)),
            off.waysTo(R.string.controls_guide_job_jump_list)
        )
    }

    @Test
    fun `home with quick navigation never lists the right stick`() {
        assertNull(
            guide(ControlsGuideState(view = GameButtonView.HOME)).waysTo(R.string.controls_guide_job_jump_list)
        )
    }

    @Test
    fun `the screen swap takes the gesture the player chose`() {
        assertNull(guide().waysTo(R.string.controls_guide_job_swap_screens))

        val held = guide(selectSwap = SelectSwapMode.HOLD)
        assertEquals(listOf(hold(InputButton.SELECT)), held.waysTo(R.string.controls_guide_job_swap_screens))
        assertEquals(listOf(press(InputButton.SELECT)), held.waysTo(GameButtonAction.OPTIONS.labelRes))

        val tapped = guide(selectSwap = SelectSwapMode.TAP)
        assertEquals(listOf(press(InputButton.SELECT)), tapped.waysTo(R.string.controls_guide_job_swap_screens))
        assertNull(tapped.waysTo(GameButtonAction.OPTIONS.labelRes))
    }

    @Test
    fun `the remote keeps Options on a held OK whatever A hold does`() {
        val buttons = GameButtons().withGlobal(GameButtons.A_PRESS, GameButtonAction.DETAILS)!!
        val jobs = remoteGuide(ControlsGuideState(buttons = buttons)).associate { it.key to it.job }
        assertEquals(GameButtonAction.DETAILS.labelRes, jobs[R.string.controls_guide_remote_ok])
        assertEquals(GameButtonAction.OPTIONS.labelRes, jobs[R.string.controls_guide_remote_hold_ok])
    }
}
