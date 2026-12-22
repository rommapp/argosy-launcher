package com.nendo.argosy.data.repository

import android.view.KeyEvent

/**
 * How a resolved controller mapping turns a pressed keycode into the keycode a game receives. The
 * built-in cores and the pad daemon both read it, so a remap means the same thing on every path.
 */
object MappedKeys {
    /**
     * A resolved mapping is the complete binding set for that controller, so a bindable button the
     * user left unbound reaches the game as [KeyEvent.KEYCODE_UNKNOWN]. A null or empty mapping, and
     * a keycode outside [InputPresets.BINDABLE_KEYCODES], keep the raw keycode. A six-button pad's C
     * and Z reach the button [platformSlug] labels C or Z ([InputPresets.sixButtonTarget]) when
     * unbound, before the empty-mapping check.
     */
    fun resolve(mapping: Map<InputSource, Int>?, keyCode: Int, platformSlug: String? = null): Int {
        val bound = mapping?.get(InputSource.Button(keyCode))
        if (bound != null) return keyCodeOf(bound)
        InputPresets.sixButtonTarget(keyCode, platformSlug)?.let { return keyCodeOf(it) }
        if (mapping.isNullOrEmpty()) return keyCode
        return if (keyCode in InputPresets.BINDABLE_KEYCODES) KeyEvent.KEYCODE_UNKNOWN else keyCode
    }

    fun keyCodeOf(retroButton: Int): Int = when (retroButton) {
        RetroButton.A -> KeyEvent.KEYCODE_BUTTON_A
        RetroButton.B -> KeyEvent.KEYCODE_BUTTON_B
        RetroButton.X -> KeyEvent.KEYCODE_BUTTON_X
        RetroButton.Y -> KeyEvent.KEYCODE_BUTTON_Y
        RetroButton.START -> KeyEvent.KEYCODE_BUTTON_START
        RetroButton.SELECT -> KeyEvent.KEYCODE_BUTTON_SELECT
        RetroButton.L -> KeyEvent.KEYCODE_BUTTON_L1
        RetroButton.R -> KeyEvent.KEYCODE_BUTTON_R1
        RetroButton.L2 -> KeyEvent.KEYCODE_BUTTON_L2
        RetroButton.R2 -> KeyEvent.KEYCODE_BUTTON_R2
        RetroButton.L3 -> KeyEvent.KEYCODE_BUTTON_THUMBL
        RetroButton.R3 -> KeyEvent.KEYCODE_BUTTON_THUMBR
        RetroButton.UP -> KeyEvent.KEYCODE_DPAD_UP
        RetroButton.DOWN -> KeyEvent.KEYCODE_DPAD_DOWN
        RetroButton.LEFT -> KeyEvent.KEYCODE_DPAD_LEFT
        RetroButton.RIGHT -> KeyEvent.KEYCODE_DPAD_RIGHT
        else -> KeyEvent.KEYCODE_UNKNOWN
    }

    /**
     * The retro buttons [mapping] presses from one analog direction, keyed by that direction.
     */
    fun analogBindings(mapping: Map<InputSource, Int>?): Map<InputSource.AnalogDirection, Int> =
        mapping.orEmpty().entries
            .mapNotNull { (source, button) -> (source as? InputSource.AnalogDirection)?.let { it to button } }
            .toMap()
}
