package com.nendo.argosy.hardware

import android.view.KeyEvent

/**
 * Sends each key to the Back gate or to the combo detector of the player [playerOf] names for its
 * device, so keys held by two players never add up to one combo. While a seat screen is open no
 * combo fires, and none held before it opened carries over.
 */
class SystemKeyFilter(
    private val backGate: BackHoldGate,
    private val newHotkeys: () -> SystemHotkeyDetector,
    private val playerOf: (deviceId: Int) -> String = { "" }
) {
    private val hotkeysByPlayer = mutableMapOf<String, SystemHotkeyDetector>()
    private val pressedOn = mutableMapOf<Pair<Int, Int>, SystemHotkeyDetector>()
    private var seatScreenOpen = false

    fun onKey(keyCode: Int, action: Int, repeatCount: Int, deviceId: Int): Boolean {
        val isRepeat = repeatCount > 0
        val isBack = keyCode == KeyEvent.KEYCODE_BACK
        return when (action) {
            KeyEvent.ACTION_DOWN -> if (isBack) backGate.onDown(isRepeat) else onHotkeyDown(keyCode, isRepeat, deviceId)
            KeyEvent.ACTION_UP -> if (isBack) backGate.onUp() else onHotkeyUp(keyCode, deviceId)
            else -> false
        }
    }

    fun onSeatScreen(open: Boolean) {
        if (open == seatScreenOpen) return
        seatScreenOpen = open
        resetHotkeys()
    }

    fun reset() {
        backGate.reset()
        resetHotkeys()
    }

    private fun onHotkeyDown(keyCode: Int, isRepeat: Boolean, deviceId: Int): Boolean {
        if (seatScreenOpen) return false
        val button = deviceId to keyCode
        val hotkeys = pressedOn[button]?.takeIf { isRepeat }
            ?: hotkeysByPlayer.getOrPut(playerOf(deviceId), newHotkeys).also { pressedOn[button] = it }
        return hotkeys.onKeyDown(keyCode, isRepeat, deviceId)
    }

    private fun onHotkeyUp(keyCode: Int, deviceId: Int): Boolean =
        pressedOn.remove(deviceId to keyCode)?.onKeyUp(keyCode) ?: false

    private fun resetHotkeys() {
        hotkeysByPlayer.values.forEach { it.reset() }
        pressedOn.clear()
    }
}
