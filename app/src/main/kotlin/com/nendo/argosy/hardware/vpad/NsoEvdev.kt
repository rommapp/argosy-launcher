package com.nendo.argosy.hardware.vpad

import com.nendo.argosy.hardware.pad.Hat
import com.nendo.argosy.hardware.pad.VirtualButton
import com.nendo.argosy.hardware.pad.VirtualPadState

/**
 * The evdev events the kernel's hid-input emits for Argosy's NSO uhid gamepad when its report
 * moves from one [VirtualPadState] to the next: button usage n as `BTN_GAMEPAD + n - 1`, the hat
 * as HAT0X/HAT0Y, the sticks as X, Y, Z and RZ over 0..255. A [PadTranslator] over `Generic.kl`
 * then reads an NSO pad exactly as Android reads that gamepad.
 */
object NsoEvdev {
    private const val BTN_GAMEPAD = 0x130
    private const val AXIS_MAX = 255
    private val NEUTRAL = VirtualPadState(buttons = 0, hat = Hat.CENTER)

    val RANGES: Map<Int, AbsRange> = mapOf(
        VirtualPadLayout.ABS_X to AbsRange(0, AXIS_MAX),
        VirtualPadLayout.ABS_Y to AbsRange(0, AXIS_MAX),
        VirtualPadLayout.ABS_Z to AbsRange(0, AXIS_MAX),
        VirtualPadLayout.ABS_RZ to AbsRange(0, AXIS_MAX),
        VirtualPadLayout.ABS_HAT0X to AbsRange(-1, 1),
        VirtualPadLayout.ABS_HAT0Y to AbsRange(-1, 1)
    )

    fun buttonCode(button: VirtualButton): Int = BTN_GAMEPAD + button.usage - 1

    /**
     * (type, code, value) triples for the change from [previous] (neutral when null) to [next],
     * closed by SYN_REPORT.
     */
    fun encode(previous: VirtualPadState?, next: VirtualPadState): IntArray {
        val from = previous ?: NEUTRAL
        val out = mutableListOf<Int>()
        fun add(type: Int, code: Int, value: Int) {
            out += type
            out += code
            out += value
        }
        VirtualButton.entries.forEach { button ->
            val down = next.buttons and button.bit != 0
            if (down != (from.buttons and button.bit != 0)) add(VirtualPadLayout.EV_KEY, buttonCode(button), if (down) 1 else 0)
        }
        if (next.hat.x != from.hat.x) add(VirtualPadLayout.EV_ABS, VirtualPadLayout.ABS_HAT0X, next.hat.x)
        if (next.hat.y != from.hat.y) add(VirtualPadLayout.EV_ABS, VirtualPadLayout.ABS_HAT0Y, next.hat.y)
        if (next.leftX != from.leftX) add(VirtualPadLayout.EV_ABS, VirtualPadLayout.ABS_X, next.leftX)
        if (next.leftY != from.leftY) add(VirtualPadLayout.EV_ABS, VirtualPadLayout.ABS_Y, next.leftY)
        if (next.rightX != from.rightX) add(VirtualPadLayout.EV_ABS, VirtualPadLayout.ABS_Z, next.rightX)
        if (next.rightY != from.rightY) add(VirtualPadLayout.EV_ABS, VirtualPadLayout.ABS_RZ, next.rightY)
        add(VirtualPadLayout.EV_SYN, VirtualPadLayout.SYN_REPORT, 0)
        return out.toIntArray()
    }
}
