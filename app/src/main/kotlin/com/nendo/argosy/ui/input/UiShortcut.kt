package com.nendo.argosy.ui.input

import android.view.KeyEvent
import com.nendo.argosy.libretro.HotkeyManager

enum class UiShortcut { OPEN_NAVIGATION, OPEN_QUICK_PANEL }

/**
 * Decides, at the moment a press begins, whether Argosy's own screens may take a UI shortcut.
 * [longBackAllowed] also stands down while the drawer, Quick Settings or the quick menu own Back.
 * [faceHoldArmed] is true when holding the button behind the [GamepadEvent] does something, for X,
 * Y, Back and Menu; that press then acts on release.
 */
interface UiShortcutGate {
    fun hotkeysAllowed(): Boolean
    fun longBackAllowed(): Boolean
    fun faceHoldArmed(event: GamepadEvent): Boolean = false
}

object UiShortcutKeys {
    private val NAVIGATION_KEYS: Set<Int> = setOf(
        KeyEvent.KEYCODE_BUTTON_A,
        KeyEvent.KEYCODE_BUTTON_B,
        KeyEvent.KEYCODE_BACK,
        KeyEvent.KEYCODE_ESCAPE,
        KeyEvent.KEYCODE_ENTER,
        KeyEvent.KEYCODE_DPAD_UP,
        KeyEvent.KEYCODE_DPAD_DOWN,
        KeyEvent.KEYCODE_DPAD_LEFT,
        KeyEvent.KEYCODE_DPAD_RIGHT,
        KeyEvent.KEYCODE_DPAD_CENTER
    )

    fun isBindable(keyCode: Int): Boolean =
        HotkeyManager.isHotkeyKey(keyCode) && keyCode !in NAVIGATION_KEYS
}
