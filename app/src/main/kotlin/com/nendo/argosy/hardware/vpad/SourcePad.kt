package com.nendo.argosy.hardware.vpad

import com.nendo.argosy.hardware.pad.NsoHidPad
import com.nendo.argosy.hardware.pad.VirtualPadState
import com.nendo.argosy.libretro.PadFacts
import com.nendo.argosy.padshim.PadShim

/**
 * One `/dev/input/event*` node of a physical pad, with its translator. A Joy-Con [half] sends
 * nothing until it is grabbed, and shares its translator with the other half of its pair, which
 * tells their codes apart by [codeShift]. [copyOf] is the hidden node of the pad a mapper's copy
 * stands for.
 */
class SourceNode(
    val path: String,
    val fd: Int,
    val translator: PadTranslator,
    val hasRumble: Boolean,
    private val codeShift: Int = 0,
    private val half: JoyConNode? = null,
    val copyOf: String? = null
) {
    fun onEvent(type: Int, code: Int, value: Int): List<OutEvent> = when {
        half?.grabbed == false -> emptyList()
        type == VirtualPadLayout.EV_SYN -> translator.onEvent(type, code, value)
        else -> translator.onEvent(type, code + codeShift, value)
    }
}

/**
 * An NSO pad read through its hidraw node, translated as Android would read Argosy's uhid gamepad
 * for it. [NsoPads] owns [pad]; this only translates its states.
 */
class HidSource(val pad: NsoHidPad, private val translator: PadTranslator) {
    private var last: VirtualPadState? = null

    val held: Set<String> get() = translator.held

    fun onState(state: VirtualPadState): List<OutEvent> {
        val raw = NsoEvdev.encode(last, state)
        last = state
        val out = mutableListOf<OutEvent>()
        for (i in raw.indices step PadShim.EVENT_FIELDS) out += translator.onEvent(raw[i], raw[i + 1], raw[i + 2])
        return out
    }

    fun neutral(): List<OutEvent> {
        last = null
        return translator.neutral()
    }

    fun configure(remap: PadRemap?, actionKeys: Set<Int>, liveCombos: List<EatenCombo>): List<OutEvent> {
        translator.actionKeys = actionKeys
        translator.liveCombos = liveCombos
        return translator.applyRemap(remap)
    }
}

/**
 * One physical pad: every grabbed node Android groups under one descriptor, or an NSO pad's
 * [hid] source, seated on at most one Pn. [player] is 0 until the pad's first press claims a seat.
 * A pad that [isJoyCon] never claims one by a press; [JoyConPads] seats it by the saved order.
 */
class SourcePad(
    val descriptor: String,
    val controllerId: String,
    val name: String,
    val isBuiltIn: Boolean,
    val nodes: MutableList<SourceNode>,
    hasSelect: Boolean,
    val hid: HidSource? = null,
    val isJoyCon: Boolean = false
) {
    var player: Int = 0
    val chord = PanicChord(hasSelect)

    private val translators: List<PadTranslator> get() = nodes.map { it.translator }.distinct()

    val held: Set<String>
        get() = nodes.flatMapTo(mutableSetOf()) { it.translator.held }.apply { hid?.let { addAll(it.held) } }

    val rumbleFd: Int get() = nodes.firstOrNull { it.hasRumble }?.fd ?: -1

    fun facts() = PadFacts(controllerId, isBuiltIn)

    /**
     * Releases everything every source of this pad holds on its Pn and `Argosy Keys`.
     */
    fun neutral(): List<OutEvent> = translators.flatMap { it.neutral() } + hid?.neutral().orEmpty()

    /**
     * Applies the session [remap], null for identity, the raw hotkey [actionKeys] and the
     * [liveCombos] kept off the Pn to every source of this pad, returning what changes on its Pn now.
     */
    fun configure(remap: PadRemap?, actionKeys: Set<Int>, liveCombos: List<EatenCombo>): List<OutEvent> =
        translators.flatMap { translator ->
            translator.actionKeys = actionKeys
            translator.liveCombos = liveCombos
            translator.applyRemap(remap)
        } + hid?.configure(remap, actionKeys, liveCombos).orEmpty()

    fun release() {
        nodes.forEach { node ->
            PadShim.grab(node.fd, false)
            PadShim.closeFd(node.fd)
        }
        nodes.clear()
    }
}
