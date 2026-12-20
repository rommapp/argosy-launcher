package com.nendo.argosy.hardware.vpad

import com.nendo.argosy.libretro.PadFacts
import com.nendo.argosy.padshim.PadShim

/**
 * One grabbed `/dev/input/event*` node of a physical pad, with its translator.
 */
class SourceNode(
    val path: String,
    val fd: Int,
    val translator: PadTranslator,
    val hasRumble: Boolean
)

/**
 * One physical pad: every grabbed node Android groups under one descriptor, seated on at most one
 * Pn. [player] is 0 until the pad's first press claims a seat.
 */
class SourcePad(
    val descriptor: String,
    val controllerId: String,
    val name: String,
    val isBuiltIn: Boolean,
    val nodes: MutableList<SourceNode>,
    hasSelect: Boolean
) {
    var player: Int = 0
    val chord = PanicChord(hasSelect)

    val held: Set<String> get() = nodes.flatMapTo(mutableSetOf()) { it.translator.held }

    val rumbleFd: Int get() = nodes.firstOrNull { it.hasRumble }?.fd ?: -1

    fun facts() = PadFacts(controllerId, isBuiltIn)

    fun release() {
        nodes.forEach { node ->
            PadShim.grab(node.fd, false)
            PadShim.closeFd(node.fd)
        }
        nodes.clear()
    }
}
