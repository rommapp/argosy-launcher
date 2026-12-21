package com.nendo.argosy.ui.input

/**
 * The shortest time between two accepted presses of one button. Separate navigation taps pass at
 * [TAP_SPACING_MS]; a held trigger repeats at [TRIGGER_HOLD_SPACING_MS]; every other held button's
 * repeats and every action button wait [HOLD_SPACING_MS]. Times are when the press happened, so
 * presses that queue behind a slow frame all count.
 */
class PressSpacing {

    private val lastAccepted = mutableMapOf<GamepadEvent, Long>()

    fun accept(event: GamepadEvent, isRepeat: Boolean, pressedAtMs: Long): Boolean {
        val spacing = when {
            !isRepeat && event in NAVIGATION -> TAP_SPACING_MS
            event in TRIGGERS -> TRIGGER_HOLD_SPACING_MS
            else -> HOLD_SPACING_MS
        }
        val last = lastAccepted[event]
        if (last != null && pressedAtMs - last < spacing) return false
        lastAccepted[event] = pressedAtMs
        return true
    }

    companion object {
        const val TAP_SPACING_MS = 40L
        const val HOLD_SPACING_MS = 140L
        const val TRIGGER_HOLD_SPACING_MS = 190L

        private val TRIGGERS = setOf(GamepadEvent.PrevTrigger, GamepadEvent.NextTrigger)

        private val NAVIGATION = setOf(
            GamepadEvent.Up,
            GamepadEvent.Down,
            GamepadEvent.Left,
            GamepadEvent.Right,
            GamepadEvent.PrevSection,
            GamepadEvent.NextSection,
            GamepadEvent.PrevTrigger,
            GamepadEvent.NextTrigger,
            GamepadEvent.RightStickUp,
            GamepadEvent.RightStickDown,
            GamepadEvent.RightStickLeft,
            GamepadEvent.RightStickRight
        )
    }
}
