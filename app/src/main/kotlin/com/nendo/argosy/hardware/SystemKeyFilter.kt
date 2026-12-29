package com.nendo.argosy.hardware

import android.view.KeyEvent

/**
 * Sends each key to the Back gate or to the combo detector of the player [playerOf] names for its
 * device, so keys held by two players never add up to one combo. A key of no player, such as a
 * volume key, counts for whoever holds the rest. While a seat screen is open no combo fires, and
 * none held before it opened carries over.
 */
class SystemKeyFilter(
    private val backGate: BackHoldGate,
    private val newHotkeys: () -> SystemHotkeyDetector,
    private val playerOf: (deviceId: Int) -> String? = { "" }
) {
    private val hotkeysByPlayer = mutableMapOf<String, SystemHotkeyDetector>()
    private val sharedHotkeys by lazy(newHotkeys)
    private var sharedWith: String? = null
    private val pressedOn = mutableMapOf<Pair<Int, Int>, List<SystemHotkeyDetector>>()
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
        val targets = pressedOn[button]?.takeIf { isRepeat }
            ?: targetsFor(playerOf(deviceId)).also { pressedOn[button] = it }
        return targets.map { it.onKeyDown(keyCode, isRepeat, deviceId) }.any { it }
    }

    private fun targetsFor(player: String?): List<SystemHotkeyDetector> {
        val holding = pressedOn.values.flatten().distinct()
        if (sharedHotkeys !in holding) sharedWith = null
        if (player == null) return holding.ifEmpty { listOf(sharedHotkeys) }
        val own = hotkeysByPlayer.getOrPut(player, newHotkeys)
        val joinsShared = sharedHotkeys in holding && own !in holding && (sharedWith ?: player) == player
        if (!joinsShared) return listOf(own)
        sharedWith = player
        return listOf(sharedHotkeys)
    }

    private fun onHotkeyUp(keyCode: Int, deviceId: Int): Boolean =
        pressedOn.remove(deviceId to keyCode).orEmpty().map { it.onKeyUp(keyCode) }.any { it }

    private fun resetHotkeys() {
        hotkeysByPlayer.values.forEach { it.reset() }
        sharedHotkeys.reset()
        pressedOn.clear()
    }
}
