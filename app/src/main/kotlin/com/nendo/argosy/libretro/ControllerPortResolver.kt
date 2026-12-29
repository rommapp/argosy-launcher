package com.nendo.argosy.libretro

import android.view.InputDevice
import com.nendo.argosy.core.input.ControllerDetector
import com.nendo.argosy.core.input.VirtualPadStatus
import com.nendo.argosy.core.input.VirtualPads
import com.nendo.argosy.core.input.controllerIdOf
import com.nendo.argosy.core.input.isArgosyKeys
import com.nendo.argosy.core.input.isArgosyVirtual
import com.nendo.argosy.core.input.isPhysicalGamepad
import com.nendo.argosy.core.input.isUntakenPad
import com.nendo.argosy.core.input.pads.JoyCons
import com.nendo.argosy.data.local.entity.ControllerOrderEntity
import com.swordfish.libretrodroid.PortResolver

/**
 * Applies [SeatPolicy] to Android input devices for the built-in cores.
 */
class ControllerPortResolver : PortResolver {
    private val policy = SeatPolicy(::connectedPads)
    private val untaken = UntakenPadPorts()

    /**
     * Runs [listener] on the input path each time a pad takes a seat, with the seat it holds. A
     * listener must return at once and hand any further work off.
     */
    fun addPortClaimedListener(listener: (controllerId: String, port: Int) -> Unit) =
        policy.addPortClaimedListener(listener)

    fun removePortClaimedListener(listener: (controllerId: String, port: Int) -> Unit) =
        policy.removePortClaimedListener(listener)

    fun setControllerOrder(orders: List<ControllerOrderEntity>) =
        policy.setSavedOrder(orders.associate { it.controllerId to it.port })

    fun clearControllerOrder() = policy.clearSavedOrder()

    fun setBenched(controllerIds: Set<String>) = policy.setBenched(controllerIds)

    /**
     * Names the pad that launched this session and whether an external display was docked when it
     * started. Read once at session start.
     */
    fun setLaunchPad(controllerId: String?, isDocked: Boolean) = policy.setLaunchPad(controllerId, isDocked)

    /**
     * Drops the claims of disconnected pads, and of built-in pads once no external pad remains.
     * Settings assignments are kept. Returns the seats the disconnected pads held before the
     * release, by controller id.
     */
    fun releaseDisconnected(connectedControllerIds: Set<String>): Map<String, Int> =
        policy.releaseDisconnected(connectedControllerIds)

    /**
     * Seats this pad on [port] for the rest of the session, ahead of a settings assignment that
     * names another pad for it. Settings assignments themselves are kept.
     */
    fun takeSeat(controllerId: String, port: Int) = policy.takeSeat(controllerId, port)

    /**
     * The pad hotkeys limited to player one listen to: the physical pad seated as Argosy P1 while the
     * gatekeeper runs.
     */
    fun playerOneControllerId(): String? =
        if (VirtualPads.running) {
            VirtualPads.status.value.padOf(1)?.controllerId
                ?: (untaken.deviceOn(0)?.let { InputDevice.getDevice(it) } ?: virtualPlayerOne())?.let(::controllerIdOf)
        } else {
            policy.playerOneControllerId()
        }

    override fun getPort(device: InputDevice): Int {
        if (device.id == android.view.KeyCharacterMap.VIRTUAL_KEYBOARD) return 0
        if (device.isArgosyKeys()) return NO_PORT
        if (device.isUntakenPad()) return untakenPortOf(device)
        val isGamepad = device.isPhysicalGamepad()
        gatekeeperPortOf(device, isGamepad)?.let { return it }
        JoyCons.waitingPairOf(device)?.let { pair -> return policy.seatOf(pair) ?: NO_PORT }
        return policy.claim(factsOf(device), isGamepad)
    }

    /**
     * The port this pad holds right now. Never seats the pad, so it never takes player one.
     */
    fun peekPort(device: InputDevice): Int? {
        val seat = policy.seatOf(controllerIdOf(device))
        if (device.isUntakenPad()) return untaken.peek(device.id, seat, VirtualPads.status.value.heldPorts)
        return gatekeeperPortOf(device, device.isPhysicalGamepad())?.takeIf { it >= 0 } ?: seat
    }

    /**
     * Moves the gamepads the gatekeeper can't take off the ports its Pn hold in [status].
     * [beforeMove] gets the input device id of each while its old port is still in force.
     */
    fun settleUntaken(status: VirtualPadStatus, beforeMove: (deviceId: Int) -> Unit) =
        untaken.settle(status.heldPorts, InputDevice.getDeviceIds().toSet(), beforeMove)

    private fun untakenPortOf(device: InputDevice): Int {
        val controllerId = controllerIdOf(device)
        val isNew = !untaken.holds(device.id)
        val port = untaken.portOf(device.id, policy.seatOf(controllerId), VirtualPads.status.value.heldPorts)
        if (isNew && port != NO_PORT) policy.notifyClaimed(controllerId, port)
        return port
    }

    private fun gatekeeperPortOf(device: InputDevice, isGamepad: Boolean): Int? {
        if (!VirtualPads.running) return null
        return gatekeeperPort(true, device.vendorId, device.productId, isGamepad)
    }

    private fun virtualPlayerOne(): InputDevice? =
        InputDevice.getDeviceIds().asSequence()
            .mapNotNull { InputDevice.getDevice(it) }
            .firstOrNull { it.isArgosyVirtual() && it.productId == 1 }

    fun getPort(controllerId: String, fallbackControllerNumber: Int): Int {
        return policy.seatOf(controllerId) ?: (fallbackControllerNumber - 1).coerceAtLeast(0)
    }

    fun hasCustomOrder(): Boolean = policy.hasSavedOrder()

    /**
     * The seat this pad holds right now, by controller id. A settings assignment whose seat another
     * pad has taken for the session does not count.
     */
    fun seatOf(controllerId: String): Int? = policy.seatOf(controllerId)

    private fun factsOf(device: InputDevice) =
        PadFacts(controllerIdOf(device), ControllerDetector.isBuiltInPad(device))

    private fun connectedPads(): List<PadFacts> =
        InputDevice.getDeviceIds().toList()
            .mapNotNull { InputDevice.getDevice(it) }
            .filter { it.isPhysicalGamepad() }
            .map(::factsOf)

    internal companion object {
        const val NO_PORT = -1

        /**
         * The fixed port while the gatekeeper is [running]: n-1 for Argosy Pn, [NO_PORT] for any
         * other gamepad. Null leaves the device to [SeatPolicy].
         */
        fun gatekeeperPort(running: Boolean, vendorId: Int, productId: Int, isGamepad: Boolean): Int? = when {
            !running -> null
            isArgosyVirtual(vendorId, productId) -> productId - 1
            isGamepad -> NO_PORT
            else -> null
        }
    }
}
