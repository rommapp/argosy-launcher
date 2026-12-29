package com.nendo.argosy.hardware.vpad

import android.view.KeyEvent
import com.nendo.argosy.core.input.pads.HoriSwitchPads
import com.nendo.argosy.core.input.pads.JoyConButtons
import com.nendo.argosy.core.input.pads.JoyConIds
import com.nendo.argosy.core.input.pads.JoyConSide

private const val ABS_RX = 0x03

/**
 * This layout with the buttons of a HORI Switch pad or a Joy-Con half as printed on them, by the
 * tables the app reads the same pads with. Any other [node] gets this layout back. [absCodes] are
 * the absolute axes the node reports. A half's rail buttons keep the shoulder codes they arrive as.
 */
fun KeyLayout.correctedFor(node: NodeFacts, absCodes: Set<Int>): KeyLayout {
    val side = JoyConIds.sideOf(node.vendor, node.product)
    val corrected = when {
        side == null -> horiKeys(node)
        side.isReportedByNintendoDriver(absCodes) -> joyConKeys(side, node)
        else -> emptyMap()
    }
    return if (corrected.isEmpty()) this else withKeyLabels(corrected.mapValues { (_, keyCode) -> AndroidCodes.labelOf(keyCode) })
}

private fun KeyLayout.horiKeys(node: NodeFacts): Map<Int, Int> = node.keys.mapNotNull { scanCode ->
    val arrived = keyLabel(scanCode)?.let(AndroidCodes::keyCodeOf) ?: KeyEvent.KEYCODE_UNKNOWN
    HoriSwitchPads.keyCodeFor(node.vendor, node.product, node.name, scanCode, arrived)?.let { scanCode to it }
}.toMap()

private fun joyConKeys(side: JoyConSide, node: NodeFacts): Map<Int, Int> =
    (node.keys - JoyConButtons.railOf(side)).associateWith { JoyConButtons.keyCodeFor(side, it, turned = false) }

private fun JoyConSide.isReportedByNintendoDriver(absCodes: Set<Int>): Boolean {
    val leftStick = VirtualPadLayout.ABS_X
    val (own, other) = if (this == JoyConSide.LEFT) leftStick to ABS_RX else ABS_RX to leftStick
    return own in absCodes && other !in absCodes && VirtualPadLayout.ABS_HAT0X !in absCodes
}
