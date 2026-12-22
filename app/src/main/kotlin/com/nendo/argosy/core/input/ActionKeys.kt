package com.nendo.argosy.core.input

import android.view.InputDevice
import android.view.KeyEvent
import com.nendo.argosy.hardware.vpad.ActionCodes

/**
 * A raw, pre-remap press the pad daemon forwards for hotkeys: [keyCode] on the pad seated as
 * player [seat].
 */
data class ActionKey(val seat: Int, val keyCode: Int) {
    /**
     * The controller id of the physical pad behind [seat], for per-controller hotkey rules.
     */
    val controllerId: String? get() = VirtualPads.status.value.padOf(seat)?.controllerId

    /**
     * The input device id of the Argosy Pn for [seat], or null when Android does not list it.
     */
    val padDeviceId: Int?
        get() = InputDevice.getDeviceIds().firstOrNull { id ->
            InputDevice.getDevice(id)?.let { it.isArgosyVirtual() && it.productId == seat } == true
        }
}

/**
 * The raw hotkey this event carries on `Argosy Keys`, or null for any other event.
 */
fun KeyEvent.actionKey(): ActionKey? {
    if (keyCode != KeyEvent.KEYCODE_UNKNOWN) return null
    if (device?.isArgosyKeys() != true) return null
    return ActionCodes.decode(scanCode)?.let { (seat, key) -> ActionKey(seat, key) }
}

/**
 * Whether this event comes from an Argosy Pn while in-game hotkey readers take the raw channel, so
 * hotkey matching skips it.
 */
fun KeyEvent.isRemappedPadKey(): Boolean =
    VirtualPads.status.value.readsActionKeys && device?.isArgosyVirtual() == true
