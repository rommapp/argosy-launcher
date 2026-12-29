package com.nendo.argosy.hardware.vpad

import com.nendo.argosy.core.input.pads.JoyConIds
import com.nendo.argosy.core.input.pads.JoyConRole
import com.nendo.argosy.core.input.pads.JoyConSeating
import com.nendo.argosy.core.input.pads.JoyConSide
import com.nendo.argosy.padshim.PadShim
import kotlin.math.abs

/**
 * One Joy-Con half's open `/dev/input` node. [grabbed] says its events come here alone; until then
 * the app reads them itself.
 */
class JoyConNode(
    val path: String,
    val fd: Int,
    val side: JoyConSide,
    val controllerId: String,
    val name: String,
    val ranges: Map<Int, AbsRange>,
    val hasRumble: Boolean
) {
    var grabbed = false
    var heldSince: Long? = null

    companion object {
        /**
         * The half behind [facts], or null for any other pad and for a half another driver reports.
         * hid-nintendo gives a half its own stick and no hat.
         */
        fun of(facts: NodeFacts, fd: Int, descriptor: String, ranges: Map<Int, AbsRange>, hasRumble: Boolean): JoyConNode? {
            val side = JoyConIds.sideOf(facts.vendor, facts.product) ?: return null
            val leftStick = VirtualPadLayout.ABS_X in ranges
            val rightStick = JoyConLayouts.ABS_RX in ranges
            val ownStickOnly = if (side == JoyConSide.LEFT) leftStick && !rightStick else rightStick && !leftStick
            if (!ownStickOnly || VirtualPadLayout.ABS_HAT0X in ranges) return null
            return JoyConNode(facts.path, fd, side, "${facts.vendor}:${facts.product}:$descriptor", facts.name, ranges, hasRumble)
        }
    }
}

/**
 * What [JoyConPads] asks of the daemon: [unseat] releases everything a pad holds on its Pn and
 * frees it, [release] only does the first, and [configure] applies the session to a new pad. A pad
 * without a Pn may come to the first two.
 */
interface JoyConHost {
    fun unseat(pad: SourcePad)
    fun release(pad: SourcePad)
    fun configure(pad: SourcePad)
    fun log(message: String)
}

/**
 * The kernel calls [JoyConPads] makes on a node.
 */
interface JoyConNodeAccess {
    fun grab(fd: Int, on: Boolean): Boolean
    fun heldKeys(fd: Int): Set<Int>
    fun axisValue(fd: Int, code: Int): Int?
    fun close(fd: Int)

    object Kernel : JoyConNodeAccess {
        override fun grab(fd: Int, on: Boolean): Boolean = PadShim.grab(fd, on) == 0
        override fun heldKeys(fd: Int): Set<Int> = NodeReader.heldKeys(fd)
        override fun axisValue(fd: Int, code: Int): Int? = PadShim.absInfo(fd, code)?.firstOrNull()
        override fun close(fd: Int) = PadShim.closeFd(fd)
    }
}

/**
 * The Joy-Con halves among the daemon's [pads]. The saved order decides, as in the app: a pair with
 * both halves here is one pad, a half saved alone is one held sideways, and any other half is loose.
 * Only a seated one is grabbed, once its buttons and stick are at rest, and none is while a seat
 * screen is open, so the app reads every other half itself.
 */
class JoyConPads(
    private val pads: MutableList<SourcePad>,
    private val host: JoyConHost,
    private val access: JoyConNodeAccess = JoyConNodeAccess.Kernel
) {
    private data class Group(val controllerId: String, val role: Role, val paths: List<String>)

    private enum class Role { PAIR, SIDEWAYS, LOOSE }

    private val halves = linkedMapOf<String, JoyConNode>()
    private val groups = linkedMapOf<SourcePad, Group>()
    private var seating = JoyConSeating()

    var seatScreenOpen = false

    val isEmpty: Boolean get() = halves.isEmpty()

    fun owns(path: String): Boolean = path in halves

    fun adopt(half: JoyConNode) {
        halves[half.path] = half
        regroup()
    }

    /**
     * Closes the half at [path], which is gone. Its pair ends, and the other half is loose until it
     * returns.
     */
    fun drop(path: String) {
        val half = halves.remove(path) ?: return
        pads.filter { pad -> pad.nodes.any { it.path == path } }.forEach(::retire)
        access.close(half.fd)
        host.log("released $path (${half.name})")
        regroup()
    }

    /**
     * The nodes read here alone, which stay readable when the mapper removes them from `/dev/input`.
     */
    val grabbedPaths: List<String> get() = halves.values.filter { it.grabbed }.map { it.path }

    fun missingFrom(present: Set<String>): List<String> = halves.keys.filter { it !in present }

    fun onSavedOrder(controllerIds: Collection<String>) {
        seating = seating.withOrder(controllerIds)
        regroup()
    }

    /**
     * Grabs halves that got a seat and lets go of those that should not be held now.
     */
    fun update(nowNanos: Long) {
        groups.keys.forEach { pad ->
            val nodes = pad.nodes.mapNotNull { halves[it.path] }
            if (pad.player > 0 && !seatScreenOpen) grab(pad, nodes, nowNanos) else letGo(pad, nodes)
        }
    }

    private fun grab(pad: SourcePad, nodes: List<JoyConNode>, nowNanos: Long) {
        val open = nodes.filter { !it.grabbed }
        if (open.isEmpty() || open.any { isHeld(it, nowNanos) }) return
        open.forEach { it.grabbed = access.grab(it.fd, true) }
        if (nodes.all { it.grabbed }) {
            host.log("grabbed ${pad.name} for P${pad.player}")
        } else {
            nodes.forEach(::ungrab)
        }
    }

    private fun isHeld(half: JoyConNode, nowNanos: Long): Boolean {
        if (access.heldKeys(half.fd).none { it in PAD_KEYS } && !isStickAway(half)) {
            half.heldSince = null
            return false
        }
        val since = half.heldSince ?: nowNanos.also { half.heldSince = it }
        return nowNanos - since < STALE_HOLD_NANOS
    }

    private fun isStickAway(half: JoyConNode): Boolean = half.ranges.any { (code, range) ->
        access.axisValue(half.fd, code)?.let { abs(AxisScale.centered(it, range, PERCENT)) > REST_PERCENT } == true
    }

    private fun letGo(pad: SourcePad, nodes: List<JoyConNode>) {
        nodes.forEach { it.heldSince = null }
        if (nodes.none { it.grabbed }) return
        host.release(pad)
        nodes.forEach(::ungrab)
        host.log("let go of ${pad.name}")
    }

    private fun ungrab(half: JoyConNode) {
        if (half.grabbed) access.grab(half.fd, false)
        half.grabbed = false
        half.heldSince = null
    }

    private fun regroup() {
        val wanted = wantedGroups()
        groups.filterValues { it !in wanted }.keys.toList().forEach(::retire)
        (wanted - groups.values.toSet()).forEach { group ->
            val pad = padOf(group)
            groups[pad] = group
            pads += pad
            host.configure(pad)
        }
    }

    private fun wantedGroups(): Set<Group> {
        val connected = halves.values.associate { it.controllerId to it.fd }
        return halves.values.mapTo(linkedSetOf()) { half ->
            when (val role = seating.roleOf(half.controllerId, connected)) {
                is JoyConRole.Paired -> Group(role.pairId, Role.PAIR, pathsOf(role.pairId))
                JoyConRole.Sideways -> Group(half.controllerId, Role.SIDEWAYS, listOf(half.path))
                JoyConRole.Loose, is JoyConRole.Waiting -> Group(half.controllerId, Role.LOOSE, listOf(half.path))
            }
        }
    }

    private fun pathsOf(pairId: String): List<String> =
        JoyConIds.padsOf(pairId).map { id -> halves.values.first { it.controllerId == id }.path }

    private fun retire(pad: SourcePad) {
        host.unseat(pad)
        groups.remove(pad)
        pads.remove(pad)
    }

    private fun padOf(group: Group): SourcePad {
        val nodes = group.paths.map(halves::getValue)
        val first = nodes.first()
        val (layout, name) = when (group.role) {
            Role.PAIR -> JoyConLayouts.pair to JoyConIds.PAIR_NAME
            Role.SIDEWAYS -> JoyConLayouts.sideways(first.side) to first.name
            Role.LOOSE -> NO_LAYOUT to first.name
        }
        val shifts = nodes.map { if (group.role == Role.PAIR && it.side == JoyConSide.RIGHT) JoyConLayouts.RIGHT_HALF_SHIFT else 0 }
        val ranges = nodes.zip(shifts).flatMap { (half, shift) -> half.ranges.map { (code, range) -> code + shift to range } }
        val translator = PadTranslator(layout, ranges.toMap())
        return SourcePad(
            descriptor = group.controllerId.split(':', limit = 3).last(),
            controllerId = group.controllerId,
            name = name,
            isBuiltIn = false,
            nodes = nodes.zip(shifts).mapTo(mutableListOf()) { (half, shift) ->
                SourceNode(half.path, half.fd, translator, half.hasRumble, codeShift = shift, half = half)
            },
            hasSelect = layout.scanCodeFor("BUTTON_SELECT") != null,
            isJoyCon = true
        )
    }

    private companion object {
        const val STALE_HOLD_NANOS = 2_000_000_000L
        const val PERCENT = 100
        const val REST_PERCENT = 40
        val PAD_KEYS = (304..318) + (544..547)
        val NO_LAYOUT = KeyLayout(emptyMap(), emptyMap())
    }
}
