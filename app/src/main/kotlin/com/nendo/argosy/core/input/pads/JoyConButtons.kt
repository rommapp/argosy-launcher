package com.nendo.argosy.core.input.pads

import android.view.KeyEvent

enum class JoyConSide(val productId: Int) { LEFT(0x2006), RIGHT(0x2007) }

/**
 * What each Joy-Con button does, by the code the kernel's hid-nintendo driver gives it. SL and SR
 * arrive as the shoulder codes of the other half: TR and TR2 on the left one, TL and TL2 on the
 * right one. A turned half is held sideways with its rail up.
 */
object JoyConButtons {
    private val uprightLeft = mapOf(
        PadScanCodes.TL to KeyEvent.KEYCODE_BUTTON_L1,
        PadScanCodes.TL2 to KeyEvent.KEYCODE_BUTTON_L2,
        PadScanCodes.SELECT to KeyEvent.KEYCODE_BUTTON_SELECT,
        PadScanCodes.THUMBL to KeyEvent.KEYCODE_BUTTON_THUMBL,
        PadScanCodes.DPAD_UP to KeyEvent.KEYCODE_DPAD_UP,
        PadScanCodes.DPAD_DOWN to KeyEvent.KEYCODE_DPAD_DOWN,
        PadScanCodes.DPAD_LEFT to KeyEvent.KEYCODE_DPAD_LEFT,
        PadScanCodes.DPAD_RIGHT to KeyEvent.KEYCODE_DPAD_RIGHT
    )

    private val uprightRight = mapOf(
        PadScanCodes.EAST to KeyEvent.KEYCODE_BUTTON_A,
        PadScanCodes.SOUTH to KeyEvent.KEYCODE_BUTTON_B,
        PadScanCodes.NORTH to KeyEvent.KEYCODE_BUTTON_X,
        PadScanCodes.WEST to KeyEvent.KEYCODE_BUTTON_Y,
        PadScanCodes.TR to KeyEvent.KEYCODE_BUTTON_R1,
        PadScanCodes.TR2 to KeyEvent.KEYCODE_BUTTON_R2,
        PadScanCodes.START to KeyEvent.KEYCODE_BUTTON_START,
        PadScanCodes.MODE to KeyEvent.KEYCODE_BUTTON_MODE,
        PadScanCodes.THUMBR to KeyEvent.KEYCODE_BUTTON_THUMBR
    )

    private val turnedLeft = mapOf(
        PadScanCodes.DPAD_RIGHT to KeyEvent.KEYCODE_BUTTON_X,
        PadScanCodes.DPAD_DOWN to KeyEvent.KEYCODE_BUTTON_A,
        PadScanCodes.DPAD_LEFT to KeyEvent.KEYCODE_BUTTON_B,
        PadScanCodes.DPAD_UP to KeyEvent.KEYCODE_BUTTON_Y,
        PadScanCodes.TR to KeyEvent.KEYCODE_BUTTON_L1,
        PadScanCodes.TR2 to KeyEvent.KEYCODE_BUTTON_R1,
        PadScanCodes.SELECT to KeyEvent.KEYCODE_BUTTON_START,
        PadScanCodes.TL to KeyEvent.KEYCODE_BUTTON_SELECT,
        PadScanCodes.THUMBL to KeyEvent.KEYCODE_BUTTON_THUMBL
    )

    private val turnedRight = mapOf(
        PadScanCodes.WEST to KeyEvent.KEYCODE_BUTTON_X,
        PadScanCodes.NORTH to KeyEvent.KEYCODE_BUTTON_A,
        PadScanCodes.EAST to KeyEvent.KEYCODE_BUTTON_B,
        PadScanCodes.SOUTH to KeyEvent.KEYCODE_BUTTON_Y,
        PadScanCodes.TL to KeyEvent.KEYCODE_BUTTON_L1,
        PadScanCodes.TL2 to KeyEvent.KEYCODE_BUTTON_R1,
        PadScanCodes.START to KeyEvent.KEYCODE_BUTTON_START,
        PadScanCodes.TR to KeyEvent.KEYCODE_BUTTON_SELECT,
        PadScanCodes.MODE to KeyEvent.KEYCODE_BUTTON_MODE,
        PadScanCodes.THUMBR to KeyEvent.KEYCODE_BUTTON_THUMBL
    )

    private val rails = mapOf(
        JoyConSide.LEFT to setOf(PadScanCodes.TR, PadScanCodes.TR2),
        JoyConSide.RIGHT to setOf(PadScanCodes.TL, PadScanCodes.TL2)
    )

    private val shoulders = mapOf(
        JoyConSide.LEFT to setOf(PadScanCodes.TL, PadScanCodes.TL2),
        JoyConSide.RIGHT to setOf(PadScanCodes.TR, PadScanCodes.TR2)
    )

    /**
     * The keycode for a press of [scanCode], or [KeyEvent.KEYCODE_UNKNOWN] for a button without a
     * job, such as Capture, or the rail of a half that isn't [turned].
     */
    fun keyCodeFor(side: JoyConSide, scanCode: Int, turned: Boolean): Int =
        keyCodesOf(side, turned)[scanCode] ?: KeyEvent.KEYCODE_UNKNOWN

    /**
     * Every button of the half with a job, by scan code.
     */
    fun keyCodesOf(side: JoyConSide, turned: Boolean): Map<Int, Int> = when (side) {
        JoyConSide.LEFT -> if (turned) turnedLeft else uprightLeft
        JoyConSide.RIGHT -> if (turned) turnedRight else uprightRight
    }

    /**
     * The codes of SL and SR on this half.
     */
    fun railOf(side: JoyConSide): Set<Int> = rails.getValue(side)

    /**
     * The codes of L and ZL on the left half, R and ZR on the right one.
     */
    fun shouldersOf(side: JoyConSide): Set<Int> = shoulders.getValue(side)

    /**
     * A stick reading as the player sees it while the half is held sideways, rail up.
     */
    fun turnedStick(side: JoyConSide, x: Float, y: Float): Pair<Float, Float> = when (side) {
        JoyConSide.LEFT -> y to -x
        JoyConSide.RIGHT -> -y to x
    }
}
