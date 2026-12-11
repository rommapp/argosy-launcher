package com.nendo.argosy.ui.input

import androidx.compose.runtime.staticCompositionLocalOf
import com.nendo.argosy.ui.components.InputButton

/**
 * The gamepad event a tapped hint or button stands for, or null for a glyph that names a
 * direction or a pair of buttons.
 */
fun InputButton.toGamepadEvent(): GamepadEvent? = when (this) {
    InputButton.A -> GamepadEvent.Confirm
    InputButton.B -> GamepadEvent.Back
    InputButton.X -> GamepadEvent.ContextMenu
    InputButton.Y -> GamepadEvent.SecondaryAction
    InputButton.LB -> GamepadEvent.PrevSection
    InputButton.RB -> GamepadEvent.NextSection
    InputButton.LT -> GamepadEvent.PrevTrigger
    InputButton.RT -> GamepadEvent.NextTrigger
    InputButton.START -> GamepadEvent.Menu
    InputButton.SELECT -> GamepadEvent.Select
    else -> null
}

/**
 * A tap handler that sends the tapped button's event through [dispatcher] to the active input
 * handler, so a tap does what the press does.
 */
fun hintTapDispatch(dispatcher: InputDispatcher): (InputButton) -> Unit = { button ->
    button.toGamepadEvent()?.let { dispatcher.dispatch(GamepadInput(it)) }
}

/**
 * The tap handler of the window's input dispatcher, or null in a window that has none, where a
 * modal's buttons take a tap only through the handler its caller passes.
 */
val LocalHintTapDispatch = staticCompositionLocalOf<((InputButton) -> Unit)?> { null }
