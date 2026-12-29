package com.nendo.argosy.core.input

import android.view.InputDevice
import android.view.InputEvent
import android.view.KeyEvent
import com.nendo.argosy.core.input.pads.JoyConIds
import com.nendo.argosy.core.input.pads.JoyCons
import com.nendo.argosy.hardware.pad.MutedPadDevices
import com.nendo.argosy.hardware.pad.PadDeviceIdentity
import com.nendo.argosy.hardware.vpad.VirtualPadLayout

private const val OEM_VIRTUAL_DEVICE_PREFIX = "uinput-"
private const val OWN_CONTROLS = "own"

/**
 * Firmware that re-injects its built-in controls through Android's virtual device. The device
 * describes itself as a keyboard, so it counts as a pad only once it sends pad input: an event
 * that carries a pad source, or a gamepad button code.
 */
object VirtualPad {
    @Volatile
    var seen: Boolean = false
        private set

    fun observe(event: InputEvent): Boolean {
        if (seen || event.device?.isVirtual != true) return false
        if (!event.hasPadSource() && !(event is KeyEvent && event.keyCode.isGamepadButtonCode())) {
            return false
        }
        seen = true
        return true
    }

    private fun InputEvent.hasPadSource(): Boolean =
        source and InputDevice.SOURCE_GAMEPAD == InputDevice.SOURCE_GAMEPAD ||
            source and InputDevice.SOURCE_JOYSTICK == InputDevice.SOURCE_JOYSTICK

    private fun Int.isGamepadButtonCode(): Boolean =
        this in KeyEvent.KEYCODE_BUTTON_A..KeyEvent.KEYCODE_BUTTON_MODE
}

/**
 * The `Argosy Keys` device the pad daemon emits Home, Back and the other system keys on. It
 * carries no player input, so it never holds a controller seat.
 */
fun InputDevice.isArgosyKeys(): Boolean =
    vendorId == VirtualPadLayout.VENDOR_ID && productId == VirtualPadLayout.KEYS_PRODUCT_ID

/**
 * Whether this is one of the pad daemon's Argosy P1-P4. `Argosy Keys` is not.
 */
fun InputDevice.isArgosyVirtual(): Boolean = isArgosyVirtual(vendorId, productId)

internal fun isArgosyVirtual(vendorId: Int, productId: Int): Boolean =
    vendorId == VirtualPadLayout.VENDOR_ID && productId in 1..VirtualPadLayout.PAD_COUNT

/**
 * Whether input from this device is pad input: a connected pad, or any Argosy Pn, seated or not.
 */
fun InputDevice.actsAsGamepad(): Boolean = isConnectedGamepad() || (hasGamepadSource() && isArgosyVirtual())

/**
 * Whether this device counts as a connected pad: a physical gamepad, or firmware's virtual pad
 * once it has sent pad input. An Argosy Pn counts only while a physical pad is seated behind it.
 */
fun InputDevice.isConnectedGamepad(): Boolean = isPhysicalGamepad() || (isVirtual && VirtualPad.seen)

/**
 * Whether a device is a pad the launcher should act on: a gamepad source, not virtual, not an OEM
 * `uinput-` device, not muted by the pad daemon. While the gatekeeper runs, each seated pad counts
 * once, as its Argosy Pn. A seated Joy-Con pair counts once, as its left half.
 */
fun InputDevice.isPhysicalGamepad(): Boolean =
    isPhysicalGamepadUnder(VirtualPads.status.value, MutedPadDevices.devices.value) && !JoyCons.isHidden(this)

internal fun InputDevice.isPhysicalGamepadUnder(status: VirtualPadStatus, muted: Set<PadDeviceIdentity>): Boolean {
    if (!hasGamepadSource() || isVirtual) return false
    if (name.orEmpty().startsWith(OEM_VIRTUAL_DEVICE_PREFIX, ignoreCase = true)) return false
    if (isMutedByPadDriver(muted)) return false
    if (!status.running) return true
    if (isArgosyVirtual()) return status.padOf(productId) != null
    if (JoyConIds.sideOf(vendorId, productId) != null) return hardwareIdOf(this) !in status.seatedJoyCons
    if (ControllerDetector.isMapperId(vendorId, productId)) {
        if (name in status.silentCopies) return false
        if (status.pads.any { it.isCopy && it.player > 0 && it.descriptor == descriptor }) return false
    }
    return !isMutedByPadDriver(status.seatedIdentities)
}

private fun InputDevice.hasGamepadSource(): Boolean =
    sources and InputDevice.SOURCE_GAMEPAD == InputDevice.SOURCE_GAMEPAD

/**
 * The player whose keys add up to a system button combo with those of this device: one per external
 * controller, one for the handheld's own controls, or null for a key of no controller, such as a
 * volume key.
 */
fun comboPlayerOf(device: InputDevice?): String? {
    if (device == null || device.isVirtual || !device.hasGamepadSource()) return null
    return if (ControllerDetector.isBuiltInPad(device)) OWN_CONTROLS else seatedControllerIdOf(device)
}

internal fun InputDevice.isMutedByPadDriver(muted: Set<PadDeviceIdentity>): Boolean =
    muted.isNotEmpty() &&
        MutedPadDevices.isDriverMuted(PadDeviceIdentity(vendorId, productId, name.orEmpty()), muted)

/**
 * Whether this pointer device is the touchpad of a connected game controller: a mouse or
 * touchpad device that is itself a physical gamepad, or that belongs to one. A connected gamepad
 * owns it when the two share vendor and product ids, as a DualShock 4 or DualSense touchpad does,
 * or when the pointer carries the gamepad's name, alone or with a suffix ("DualSense Wireless
 * Controller Touchpad"), which still holds where the system re-registers the pad under other ids.
 */
fun InputDevice.isControllerTouchpad(): Boolean {
    val pointer = supportsSource(InputDevice.SOURCE_MOUSE) ||
        supportsSource(InputDevice.SOURCE_MOUSE_RELATIVE) ||
        supportsSource(InputDevice.SOURCE_TOUCHPAD)
    if (!pointer) return false
    if (isPhysicalGamepad()) return true
    val pointerName = name.orEmpty()
    return InputDevice.getDeviceIds().any { otherId ->
        otherId != id && InputDevice.getDevice(otherId)?.let { other ->
            other.isPhysicalGamepad() && (
                (vendorId != 0 && other.vendorId == vendorId && other.productId == productId) ||
                    other.ownsPointerNamed(pointerName)
                )
        } == true
    }
}

private fun InputDevice.ownsPointerNamed(pointerName: String): Boolean {
    val padName = name.orEmpty()
    return padName.isNotBlank() && (pointerName == padName || pointerName.startsWith("$padName "))
}
