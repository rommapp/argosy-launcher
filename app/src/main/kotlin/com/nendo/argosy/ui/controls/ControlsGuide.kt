package com.nendo.argosy.ui.controls

import androidx.annotation.StringRes
import com.nendo.argosy.R
import com.nendo.argosy.data.model.GameButton
import com.nendo.argosy.data.model.GameButtonAction
import com.nendo.argosy.data.model.GameButtonGesture
import com.nendo.argosy.data.model.GameButtonSlot
import com.nendo.argosy.data.model.GameButtonView
import com.nendo.argosy.data.model.GameButtons
import com.nendo.argosy.data.preferences.SelectSwapMode
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.input.GamepadEvent
import com.nendo.argosy.ui.input.SelectModifier

/**
 * The player's settings the Controls page reads. A null [view] is the global game button table.
 */
data class ControlsGuideState(
    val buttons: GameButtons = GameButtons(),
    val view: GameButtonView? = null,
    val quickNavigation: Boolean = true,
    val selectLCombo: String = "quick_menu",
    val selectRCombo: String = "quick_settings"
)

/**
 * How a job's buttons are used: each pressed alone, held down, or all pressed together.
 */
enum class BindingGesture { PRESS, HOLD, TOGETHER }

data class ControlBinding(val buttons: List<InputButton>, val gesture: BindingGesture = BindingGesture.PRESS)

/**
 * One thing the player can do and every way to do it.
 */
data class ControlJob(@StringRes val label: Int, val bindings: List<ControlBinding>)

data class ControllerGuide(
    val moving: List<ControlJob>,
    val games: List<ControlJob>,
    val menus: List<ControlJob>
)

data class RemoteJob(@StringRes val key: Int, @StringRes val job: Int)

private val GAME_INPUTS = mapOf(
    GameButton.A to InputButton.A,
    GameButton.X to InputButton.X,
    GameButton.Y to InputButton.Y,
    GameButton.SELECT to InputButton.SELECT
)

/**
 * What a gamepad can do under [state], each job listed once. [selectSwap] is the Select gesture
 * that swaps the two screens, or null on a device with one.
 */
fun controllerGuide(state: ControlsGuideState, selectSwap: SelectSwapMode?): ControllerGuide = ControllerGuide(
    moving = movingJobs(state),
    games = gameJobs(state, selectSwap),
    menus = menuJobs(state, selectSwap)
)

/**
 * What a TV remote's keys do under [state].
 */
fun remoteGuide(state: ControlsGuideState): List<RemoteJob> = listOf(
    RemoteJob(R.string.controls_guide_remote_arrows, R.string.controls_guide_job_move),
    RemoteJob(R.string.controls_guide_remote_ok, state.buttons.actionFor(GameButtons.A_PRESS, state.view).labelRes),
    RemoteJob(R.string.controls_guide_remote_hold_ok, GameButtonAction.OPTIONS.labelRes),
    RemoteJob(R.string.controls_guide_remote_back, R.string.controls_guide_job_back),
    RemoteJob(R.string.controls_guide_remote_hold_back, R.string.controls_guide_job_quick_panel),
    RemoteJob(R.string.controls_guide_remote_back_home, R.string.controls_guide_job_navigation),
    RemoteJob(R.string.controls_guide_remote_left_edge, R.string.controls_guide_job_navigation)
)

private fun movingJobs(state: ControlsGuideState): List<ControlJob> {
    val shoulders = press(InputButton.LB, InputButton.RB)
    val triggers = press(InputButton.LT, InputButton.RT)
    val move = ControlJob(R.string.controls_guide_job_move, listOf(press(InputButton.DPAD)))
    if (!state.quickNavigation) {
        return listOf(
            move,
            ControlJob(R.string.controls_guide_job_change_section, listOf(shoulders)),
            ControlJob(R.string.controls_guide_job_jump_list, listOf(triggers))
        )
    }
    return listOfNotNull(
        move,
        ControlJob(R.string.controls_guide_job_change_page, listOf(shoulders)),
        ControlJob(R.string.controls_guide_job_change_section, listOf(triggers)),
        ControlJob(R.string.controls_guide_job_jump_list, listOf(press(InputButton.RIGHT_STICK_VERTICAL)))
            .takeIf { state.view != GameButtonView.HOME }
    )
}

private fun gameJobs(state: ControlsGuideState, selectSwap: SelectSwapMode?): List<ControlJob> {
    val slots = GameButtonSlot.ALL.filterNot { it.button == GameButton.SELECT && selectSwap == SelectSwapMode.TAP }
    return GameButtonAction.entries.filter { it != GameButtonAction.NOTHING }.mapNotNull { action ->
        val bindings = slots.filter { state.buttons.actionFor(it, state.view) == action }.map { slot ->
            val gesture = if (slot.gesture == GameButtonGesture.HOLD) BindingGesture.HOLD else BindingGesture.PRESS
            ControlBinding(listOf(GAME_INPUTS.getValue(slot.button)), gesture)
        }
        ControlJob(action.labelRes, bindings.sortedBy { it.gesture }).takeIf { bindings.isNotEmpty() }
    }
}

private fun menuJobs(state: ControlsGuideState, selectSwap: SelectSwapMode?): List<ControlJob> = listOfNotNull(
    ControlJob(R.string.controls_guide_job_back, listOf(press(InputButton.B))),
    ControlJob(R.string.controls_guide_job_navigation, listOf(press(InputButton.START))),
    ControlJob(
        R.string.controls_guide_job_quick_menu,
        listOf(press(InputButton.LEFT_STICK_CLICK)) + combosTo(GamepadEvent.LeftStickClick, state)
    ),
    ControlJob(
        R.string.controls_guide_job_quick_panel,
        listOf(press(InputButton.RIGHT_STICK_CLICK)) + combosTo(GamepadEvent.RightStickClick, state) +
            hold(InputButton.B)
    ),
    selectSwap?.let { mode ->
        val select = if (mode == SelectSwapMode.HOLD) hold(InputButton.SELECT) else press(InputButton.SELECT)
        ControlJob(R.string.controls_guide_job_swap_screens, listOf(select))
    }
)

/**
 * The Select combos [state] binds to [target]: Select with LB, Select with RB, or neither.
 */
internal fun combosTo(target: GamepadEvent, state: ControlsGuideState): List<ControlBinding> {
    val map = SelectModifier.comboMapFrom(state.selectLCombo, state.selectRCombo)
    return listOf(InputButton.LB to GamepadEvent.PrevSection, InputButton.RB to GamepadEvent.NextSection)
        .filter { (_, trigger) -> map[trigger] == target }
        .map { (button, _) -> ControlBinding(listOf(InputButton.SELECT, button), BindingGesture.TOGETHER) }
}

private fun press(vararg buttons: InputButton) = ControlBinding(buttons.toList())

private fun hold(button: InputButton) = ControlBinding(listOf(button), BindingGesture.HOLD)
