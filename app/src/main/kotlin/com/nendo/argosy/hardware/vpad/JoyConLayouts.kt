package com.nendo.argosy.hardware.vpad

import com.nendo.argosy.core.input.pads.JoyConButtons
import com.nendo.argosy.core.input.pads.JoyConSide

/**
 * Key layouts of seated Joy-Cons, made from the tables the app reads them with. A pair is one
 * layout for both halves: the right half's codes count from [RIGHT_HALF_SHIFT] up, clear of the
 * codes the left half shares with it.
 */
object JoyConLayouts {
    const val RIGHT_HALF_SHIFT = 0x1000
    const val ABS_RX = 0x03
    const val ABS_RY = 0x04

    val pair: KeyLayout = KeyLayout(
        labels(JoyConSide.LEFT, turned = false) +
            labels(JoyConSide.RIGHT, turned = false).mapKeys { (scanCode, _) -> scanCode + RIGHT_HALF_SHIFT },
        mapOf(
            VirtualPadLayout.ABS_X to AxisMapping("X"),
            VirtualPadLayout.ABS_Y to AxisMapping("Y"),
            ABS_RX + RIGHT_HALF_SHIFT to AxisMapping("Z"),
            ABS_RY + RIGHT_HALF_SHIFT to AxisMapping("RZ")
        )
    )

    private val sideways = JoyConSide.entries.associateWith { side ->
        val (x, y) = stickCodes(side)
        KeyLayout(
            labels(side, turned = true),
            mapOf(x to turnedAxis(side, 1f, 0f), y to turnedAxis(side, 0f, 1f))
        )
    }

    fun sideways(side: JoyConSide): KeyLayout = sideways.getValue(side)

    private fun stickCodes(side: JoyConSide): Pair<Int, Int> = when (side) {
        JoyConSide.LEFT -> VirtualPadLayout.ABS_X to VirtualPadLayout.ABS_Y
        JoyConSide.RIGHT -> ABS_RX to ABS_RY
    }

    private fun turnedAxis(side: JoyConSide, x: Float, y: Float): AxisMapping {
        val (turnedX, turnedY) = JoyConButtons.turnedStick(side, x, y)
        val isX = turnedX != 0f
        val isInverted = if (isX) turnedX < 0f else turnedY < 0f
        return AxisMapping(if (isX) "X" else "Y", if (isInverted) AxisMode.INVERT else AxisMode.NORMAL)
    }

    private fun labels(side: JoyConSide, turned: Boolean): Map<Int, String> =
        JoyConButtons.keyCodesOf(side, turned)
            .mapNotNull { (scanCode, keyCode) -> AndroidCodes.labelOf(keyCode)?.let { scanCode to it } }
            .toMap()
}
