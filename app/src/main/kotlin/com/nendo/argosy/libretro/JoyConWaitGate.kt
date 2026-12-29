package com.nendo.argosy.libretro

import android.view.InputDevice
import android.view.InputEvent
import android.view.KeyEvent
import com.nendo.argosy.core.input.pads.JoyCons

/**
 * Keeps a Joy-Con that waits for its other half out of the game. Its presses reach menus, and Back,
 * plus or minus opens the menu when none is open, so a player left with one half isn't stuck.
 */
class JoyConWaitGate(
    private val isMenuOpen: () -> Boolean,
    private val openMenu: () -> Unit,
    private val isWaiting: (InputDevice) -> Boolean = JoyCons::isWaiting
) {
    fun holdsBack(event: InputEvent): Boolean {
        if (isMenuOpen()) return false
        if (event.device?.let(isWaiting) != true) return false
        if (event is KeyEvent && event.action == KeyEvent.ACTION_DOWN && event.keyCode in MENU_KEYS) openMenu()
        return true
    }

    private companion object {
        val MENU_KEYS = setOf(
            KeyEvent.KEYCODE_BUTTON_B,
            KeyEvent.KEYCODE_BUTTON_START,
            KeyEvent.KEYCODE_BUTTON_SELECT
        )
    }
}
