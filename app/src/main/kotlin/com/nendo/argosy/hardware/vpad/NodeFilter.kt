package com.nendo.argosy.hardware.vpad

import com.nendo.argosy.core.input.ControllerDetector
import com.nendo.argosy.hardware.pad.NsoPadModel

/**
 * What the daemon reads about one `/dev/input/event*` node before deciding to grab it.
 */
data class NodeFacts(
    val path: String,
    val name: String,
    val phys: String,
    val vendor: Int,
    val product: Int,
    val keys: Set<Int>,
    val hasAbs: Boolean,
    val underVirtualSysfs: Boolean
)

enum class NodeVerdict {
    CANDIDATE,
    NOT_GAMEPAD,
    HAS_LETTER_KEYS,
    OURS,
    OTHER_VIRTUAL,
    MAPPER_CLONE,
    NSO_PAD
}

/**
 * Rules 1 to 3 of which nodes the gatekeeper grabs. Rule 5 (one seat per Android descriptor) runs
 * over the candidates this returns. An NSO pad's nodes are never candidates; [NsoPads] grabs them.
 */
object NodeFilter {
    private val GAMEPAD_BUTTONS = 0x130..0x13e
    private val DPAD_KEYS = 0x220..0x223
    private val LETTER_KEYS = (16..25) + (30..38) + (44..50)
    private const val OTHER_VIRTUAL_PREFIX = "uinput-"

    fun verdict(node: NodeFacts, deviceModel: String?, manufacturer: String?): NodeVerdict = when {
        node.phys.startsWith(VirtualPadLayout.PHYS_PREFIX) || node.vendor == VirtualPadLayout.VENDOR_ID -> NodeVerdict.OURS
        node.vendor == NsoPadModel.VENDOR_ID && NsoPadModel.forProduct(node.product) != null -> NodeVerdict.NSO_PAD
        node.keys.none { it in GAMEPAD_BUTTONS } || !(node.hasAbs || node.keys.any { it in DPAD_KEYS }) -> NodeVerdict.NOT_GAMEPAD
        node.keys.any { it in LETTER_KEYS } -> NodeVerdict.HAS_LETTER_KEYS
        node.name.startsWith(OTHER_VIRTUAL_PREFIX) -> NodeVerdict.OTHER_VIRTUAL
        isMapperClone(node, deviceModel, manufacturer) -> NodeVerdict.MAPPER_CLONE
        else -> NodeVerdict.CANDIDATE
    }

    fun isBuiltIn(node: NodeFacts, deviceModel: String?, manufacturer: String?): Boolean =
        ControllerDetector.isOwnPad(node.vendor, node.product, node.name, false, deviceModel, manufacturer)

    private fun isMapperClone(node: NodeFacts, deviceModel: String?, manufacturer: String?): Boolean =
        clonesOurPad(node) || node.underVirtualSysfs &&
            ControllerDetector.isMapperClone(node.vendor, node.product, node.name, deviceModel, manufacturer)

    private fun clonesOurPad(node: NodeFacts): Boolean =
        node.name.startsWith(VirtualPadLayout.NAME_PREFIX) || node.name == VirtualPadLayout.KEYS_NAME
}
