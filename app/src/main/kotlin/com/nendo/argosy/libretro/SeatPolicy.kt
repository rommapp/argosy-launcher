package com.nendo.argosy.libretro

import java.util.concurrent.CopyOnWriteArrayList

/**
 * One pad as seating sees it: its controller id and whether it is the handheld's own pad.
 */
data class PadFacts(
    val controllerId: String,
    val isBuiltIn: Boolean
)

/**
 * Seats each pad on its session seat, its saved port, or the port its first input claims, in that
 * order. A built-in pad yields player one to an unseated external pad and takes it back when it is
 * the only pad and the saved player one is absent. Session seats never change saved assignments.
 *
 * Reads no Android input state: [connectedPads] supplies the gamepads present right now, so the
 * same rules run in the app and in the root pad daemon.
 */
class SeatPolicy(private val connectedPads: () -> List<PadFacts>) {
    private var savedOrder: Map<String, Int> = emptyMap()
    private var benched: Set<String> = emptySet()
    private val claimedPorts = mutableMapOf<String, Int>()
    private val seatTakers = mutableMapOf<Int, String>()
    private var sessionSeats: Map<String, Int> = emptyMap()
    private var launchPadId: String? = null
    private var docked = false
    private val portClaimedListeners = CopyOnWriteArrayList<(controllerId: String, port: Int) -> Unit>()

    fun addPortClaimedListener(listener: (controllerId: String, port: Int) -> Unit) {
        portClaimedListeners += listener
    }

    fun removePortClaimedListener(listener: (controllerId: String, port: Int) -> Unit) {
        portClaimedListeners -= listener
    }

    fun setSavedOrder(order: Map<String, Int>) {
        savedOrder = order
        claimedPorts.keys.removeAll(savedOrder.keys)
        val savedSeats = savedOrder.values.toSet()
        val displaced = claimedPorts.filterValues { it in savedSeats }.entries.sortedBy { it.value }.map { it.key }
        displaced.forEach { claimedPorts.remove(it) }
        displaced.forEach { claimPort(it, lowestPort = 0) }
        reseatLaunchPad()
    }

    /**
     * Pads present when seats were last chosen and left unseated. Their input claims no seat and
     * they never take player one from a built-in pad, until a seat is given to them.
     */
    fun setBenched(controllerIds: Set<String>) {
        benched = controllerIds
    }

    /**
     * Forgets the seats these pads claimed with their own input. Their saved assignments stay.
     */
    fun releaseClaims(controllerIds: Set<String>) {
        claimedPorts.keys.removeAll(controllerIds)
        seatTakers.values.removeAll(controllerIds)
        reseatLaunchPad()
    }

    fun clearSavedOrder() {
        savedOrder = emptyMap()
        claimedPorts.clear()
        seatTakers.clear()
        reseatLaunchPad()
    }

    fun setLaunchPad(controllerId: String?, isDocked: Boolean) {
        launchPadId = controllerId
        docked = isDocked
        reseatLaunchPad()
    }

    /**
     * Drops the claims of disconnected pads, and of built-in pads once no external pad remains.
     * Saved assignments are kept. Returns the seats the disconnected pads held before the release.
     */
    fun releaseDisconnected(connectedControllerIds: Set<String>): Map<String, Int> {
        val released = (sessionSeats.keys + claimedPorts.keys)
            .filter { it !in connectedControllerIds }
            .mapNotNull { id -> seatOf(id)?.let { id to it } }
            .toMap()
        claimedPorts.keys.retainAll(connectedControllerIds)
        seatTakers.values.retainAll(connectedControllerIds)
        val pads = connectedPads()
        if (pads.none { !it.isBuiltIn }) {
            pads.filter { it.isBuiltIn }.forEach { claimedPorts.remove(it.controllerId) }
        }
        reseatLaunchPad()
        return released
    }

    fun takeSeat(controllerId: String, port: Int) {
        claimedPorts.entries.removeAll { it.value == port && it.key != controllerId }
        seatTakers.entries.removeAll { it.value == controllerId }
        claimedPorts[controllerId] = port
        seatTakers[port] = controllerId
        reseatLaunchPad()
        notifyClaimed(controllerId, seatOf(controllerId) ?: port)
    }

    fun playerOneControllerId(): String? =
        sessionSeats.entries.firstOrNull { it.value == 0 }?.key
            ?: seatTakers[0]
            ?: savedOrder.entries.firstOrNull { it.value == 0 }?.key
            ?: claimedPorts.entries.firstOrNull { it.value == 0 }?.key

    /**
     * The seat of [pad], claiming the lowest free one on its first input, or [NO_SEAT] for a
     * benched pad. [isGamepad] is false for a device that is not a physical gamepad; such a device
     * never yields player one.
     */
    fun claim(pad: PadFacts, isGamepad: Boolean): Int {
        if (sessionSeats.isNotEmpty() && !pad.isBuiltIn) reseatLaunchPad()
        seatOf(pad.controllerId)?.let { return it }
        if (pad.controllerId in benched) return NO_SEAT
        claimPort(pad.controllerId, lowestPort = if (isGamepad && yieldsPlayerOne(pad)) 1 else 0)
        return seatOf(pad.controllerId) ?: 0
    }

    fun hasSavedOrder(): Boolean = savedOrder.isNotEmpty()

    /**
     * The seat this pad holds right now. A saved assignment whose seat another pad has taken for
     * the session does not count.
     */
    fun seatOf(controllerId: String): Int? =
        sessionSeats[controllerId]
            ?: savedOrder[controllerId]?.takeIf { port -> seatTakers[port].let { it == null || it == controllerId } }
            ?: claimedPorts[controllerId]

    private fun claimPort(controllerId: String, lowestPort: Int) {
        val taken = savedOrder.values.toSet() + claimedPorts.values.toSet() + sessionSeats.values.toSet()
        var port = lowestPort
        while (port in taken) port++
        claimedPorts[controllerId] = port
        reseatLaunchPad()
        notifyClaimed(controllerId, seatOf(controllerId) ?: port)
    }

    private fun notifyClaimed(controllerId: String, port: Int) {
        portClaimedListeners.forEach { it(controllerId, port) }
    }

    private fun reseatLaunchPad() {
        val pads = connectedPads()
        val loneBuiltIn = pads.singleOrNull { it.isBuiltIn }?.takeIf { pads.none { pad -> !pad.isBuiltIn } }
        val playerOneHeldByAbsentPad = savedOrder.entries.firstOrNull { it.value == 0 }?.key
            ?.let { seated -> pads.none { it.controllerId == seated } } == true
        if (loneBuiltIn != null && playerOneHeldByAbsentPad) {
            sessionSeats = mapOf(loneBuiltIn.controllerId to 0)
            return
        }
        if (!docked || launchPadId == null) {
            sessionSeats = emptyMap()
            return
        }
        sessionSeats = ControllerSeating.launchPadSeats(
            docked = docked,
            launchPadId = launchPadId,
            connected = pads.map { SeatedPad(it.controllerId, it.isBuiltIn) },
            seats = claimedPorts + savedOrder
        )
    }

    private fun yieldsPlayerOne(pad: PadFacts): Boolean {
        if (!pad.isBuiltIn) return false
        return connectedPads().any { !it.isBuiltIn && it.controllerId !in benched && seatOf(it.controllerId) == null }
    }

    companion object {
        const val NO_SEAT = -1
    }
}
