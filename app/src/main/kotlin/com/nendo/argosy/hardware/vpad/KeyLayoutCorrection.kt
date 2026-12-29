package com.nendo.argosy.hardware.vpad

import android.view.KeyEvent
import com.nendo.argosy.core.input.pads.HoriSwitchPads

/**
 * This layout with the buttons of a HORI Switch pad as printed on it, by the table the app reads the
 * same pads with. Any other [node] gets this layout back; [JoyConLayouts] has those of a Joy-Con.
 */
fun KeyLayout.correctedFor(node: NodeFacts): KeyLayout {
    val corrected = node.keys.mapNotNull { scanCode ->
        val arrived = keyLabel(scanCode)?.let(AndroidCodes::keyCodeOf) ?: KeyEvent.KEYCODE_UNKNOWN
        HoriSwitchPads.keyCodeFor(node.vendor, node.product, node.name, scanCode, arrived)?.let { scanCode to it }
    }.toMap()
    return if (corrected.isEmpty()) this else withKeyLabels(corrected.mapValues { (_, keyCode) -> AndroidCodes.labelOf(keyCode) })
}
