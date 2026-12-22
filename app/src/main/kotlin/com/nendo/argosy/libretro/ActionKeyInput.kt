package com.nendo.argosy.libretro

import android.view.KeyEvent
import com.nendo.argosy.core.input.ActionKey
import com.nendo.argosy.core.input.HomeKeys

/**
 * Feeds raw hotkey presses from `Argosy Keys` to a game screen's hotkeys, its gameplay-priority
 * gate and its guide hold, in place of the Pn keys a remap may have changed. A raw press never
 * reaches the core.
 */
class ActionKeyInput(
    private val keyPressGate: KeyPressGate,
    private val hotkeys: () -> LibretroHotkeyDispatcher?,
    private val menuOpen: () -> Boolean,
    private val onGuide: (pressed: Boolean) -> Unit
) {
    fun onKey(key: ActionKey, event: KeyEvent): Boolean {
        val dispatcher = hotkeys() ?: return true
        val gateDevice = GATE_DEVICE_BASE - key.seat
        when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                if (event.repeatCount > 0 || menuOpen()) return true
                val unclaimed = keyPressGate.onDown(gateDevice, key.keyCode, KeyPressGate.Source.Key, coreBound = true) {
                    dispatcher.onKeyDown(key.keyCode, key.controllerId)
                }
                if (unclaimed && HomeKeys.isGuide(key.keyCode)) onGuide(true)
            }
            KeyEvent.ACTION_UP -> {
                if (HomeKeys.isGuide(key.keyCode)) onGuide(false)
                val release = keyPressGate.onUp(gateDevice, key.keyCode, KeyPressGate.Source.Key)
                if (release.toHotkeys) dispatcher.onKeyUp(key.keyCode)
            }
        }
        return true
    }

    private companion object {
        const val GATE_DEVICE_BASE = -1000
    }
}
