package com.nendo.argosy.hardware.vpad

import android.view.KeyEvent

/**
 * The raw hotkey channel on `Argosy Keys`: each pad key that takes part in a configured combo is
 * forwarded before any remap as one evdev code from a block AOSP `Generic.kl` maps to no keycode,
 * so Android reports it as [KeyEvent.KEYCODE_UNKNOWN] with the code as the scan code. The code
 * names the seat (1..[VirtualPadLayout.PAD_COUNT]) and the Android keycode together.
 */
object ActionCodes {
    const val BASE = 0x2a0
    const val SLOTS_PER_SEAT = 20

    /**
     * The Android keycodes a combo may forward, in slot order. Appending keeps every code already
     * in use; reordering moves them.
     */
    val KEYCODES: List<Int> = listOf(
        KeyEvent.KEYCODE_BUTTON_A,
        KeyEvent.KEYCODE_BUTTON_B,
        KeyEvent.KEYCODE_BUTTON_C,
        KeyEvent.KEYCODE_BUTTON_X,
        KeyEvent.KEYCODE_BUTTON_Y,
        KeyEvent.KEYCODE_BUTTON_Z,
        KeyEvent.KEYCODE_BUTTON_L1,
        KeyEvent.KEYCODE_BUTTON_R1,
        KeyEvent.KEYCODE_BUTTON_L2,
        KeyEvent.KEYCODE_BUTTON_R2,
        KeyEvent.KEYCODE_BUTTON_SELECT,
        KeyEvent.KEYCODE_BUTTON_START,
        KeyEvent.KEYCODE_BUTTON_MODE,
        KeyEvent.KEYCODE_BUTTON_THUMBL,
        KeyEvent.KEYCODE_BUTTON_THUMBR,
        KeyEvent.KEYCODE_DPAD_UP,
        KeyEvent.KEYCODE_DPAD_DOWN,
        KeyEvent.KEYCODE_DPAD_LEFT,
        KeyEvent.KEYCODE_DPAD_RIGHT
    )

    /**
     * Every code `Argosy Keys` declares for the channel.
     */
    val ALL: List<Int> = (0 until VirtualPadLayout.PAD_COUNT * SLOTS_PER_SEAT).map { BASE + it }

    fun encode(seat: Int, keyCode: Int): Int? {
        if (seat !in 1..VirtualPadLayout.PAD_COUNT) return null
        val slot = KEYCODES.indexOf(keyCode).takeIf { it >= 0 } ?: return null
        return BASE + (seat - 1) * SLOTS_PER_SEAT + slot
    }

    /**
     * The seat and Android keycode [scanCode] carries, or null for a code outside the channel.
     */
    fun decode(scanCode: Int): Pair<Int, Int>? {
        val offset = scanCode - BASE
        if (offset < 0 || offset >= ALL.size) return null
        val keyCode = KEYCODES.getOrNull(offset % SLOTS_PER_SEAT) ?: return null
        return (offset / SLOTS_PER_SEAT + 1) to keyCode
    }
}
