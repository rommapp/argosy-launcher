package com.nendo.argosy.core.input.pads

import android.view.InputDevice
import android.view.MotionEvent
import com.nendo.argosy.core.input.hardwareIdOf
import com.nendo.argosy.core.input.isConnectedGamepad
import com.nendo.argosy.core.input.seatedControllerIdOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * The Joy-Con halves Android lists, and how they are seated in this process. Only halves the
 * kernel's hid-nintendo driver reports count; a half behind another driver stays an ordinary pad.
 * While the gatekeeper runs, a seated half plays through its Argosy Pn, and only a half it hasn't
 * grabbed sends keys of its own.
 */
object JoyCons {
    private val _seating = MutableStateFlow(JoyConSeating())
    val seating: StateFlow<JoyConSeating> = _seating.asStateFlow()

    /**
     * Takes the saved controller order, which decides the pairs and the halves held sideways.
     */
    fun onSavedOrder(controllerIds: Collection<String>) {
        _seating.update { it.withOrder(controllerIds) }
        noteWholePairs()
    }

    /**
     * Forgets the pairs of an earlier game, as a new one starts.
     */
    fun onGameStarted() = _seating.update { it.copy(played = emptySet()) }

    fun setInGame(inGame: Boolean) {
        _seating.update { it.copy(inGame = inGame) }
        noteWholePairs()
    }

    fun noteWholePairs() {
        if (_seating.value.pairs.isEmpty()) return
        val connected = connectedHalves().keys
        _seating.update { it.notingWhole(connected) }
    }

    /**
     * [device] as a Joy-Con half, or null for any other device, a half's motion sensors included.
     * hid-nintendo reports a half's only stick on X and Y or on RX and RY, and never a hat.
     */
    fun halfOf(device: InputDevice): JoyConHalf? {
        val side = JoyConIds.sideOf(device.vendorId, device.productId) ?: return null
        if (device.sources and InputDevice.SOURCE_GAMEPAD != InputDevice.SOURCE_GAMEPAD) return null
        val hasLeftStick = device.reports(MotionEvent.AXIS_X)
        val hasRightStick = device.reports(MotionEvent.AXIS_RX) || device.reports(MotionEvent.AXIS_Z)
        val ownStickOnly = if (side == JoyConSide.LEFT) hasLeftStick && !hasRightStick else hasRightStick && !hasLeftStick
        if (!ownStickOnly || device.reports(MotionEvent.AXIS_HAT_X)) return null
        return JoyConHalf(side, hardwareIdOf(device), device.id)
    }

    fun roleOf(half: JoyConHalf): JoyConRole {
        val current = _seating.value
        val connected = if (current.pairs.isEmpty()) emptyMap() else connectedHalves()
        return current.roleOf(half.controllerId, connected)
    }

    /**
     * The id of the seated pair [device] is half of, while both halves are connected.
     */
    fun pairIdOf(device: InputDevice): String? = pairedRoleOf(device)?.pairId

    /**
     * The pair [device] waits to be whole again in this game, or null when it doesn't wait.
     */
    fun waitingPairOf(device: InputDevice): String? {
        if (_seating.value.played.isEmpty()) return null
        return (halfOf(device)?.let(::roleOf) as? JoyConRole.Waiting)?.pairId
    }

    fun isWaiting(device: InputDevice): Boolean = waitingPairOf(device) != null

    /**
     * Whether [device] never counts as a pad of its own: the right half of a seated pair, which
     * plays as the left one, and a half waiting for its other half unless a seat screen is open.
     */
    fun isHidden(device: InputDevice): Boolean {
        if (_seating.value.pairs.isEmpty()) return false
        val half = halfOf(device) ?: return false
        return when (val role = roleOf(half)) {
            is JoyConRole.Paired -> half.deviceId != role.leftDeviceId
            is JoyConRole.Waiting -> !SeatScreens.open.value
            else -> false
        }
    }

    /**
     * Whether [half] reads as held sideways: seated alone, or the only controller connected.
     */
    fun isTurned(half: JoyConHalf, role: JoyConRole = roleOf(half)): Boolean = when (role) {
        is JoyConRole.Paired -> false
        JoyConRole.Sideways -> true
        JoyConRole.Loose, is JoyConRole.Waiting -> isOnlyPad(half)
    }

    fun isOnlyPad(half: JoyConHalf): Boolean =
        devices().none { it.id != half.deviceId && it.isConnectedGamepad() && seatedControllerIdOf(it) != half.controllerId }

    /**
     * The input devices a player holds as [device]: both halves of a pair, left first, else itself.
     */
    fun devicesOf(device: InputDevice): List<InputDevice> {
        val role = pairedRoleOf(device) ?: return listOf(device)
        return listOfNotNull(InputDevice.getDevice(role.leftDeviceId), InputDevice.getDevice(role.rightDeviceId))
    }

    fun nameOf(device: InputDevice): String? =
        if (pairIdOf(device) != null) JoyConIds.PAIR_NAME else JoyConIds.padName(device.name)

    /**
     * The product id mappings are shared by, which for a seated pair is the pair's own.
     */
    fun productIdOf(device: InputDevice): Int =
        if (pairIdOf(device) != null) JoyConIds.PAIR_PRODUCT_ID else device.productId

    /**
     * The pads among [controllerIds] that are Joy-Con halves this app can seat.
     */
    fun halvesAmong(controllerIds: Set<String>): Set<String> =
        if (controllerIds.none { JoyConIds.sideOf(it) != null }) emptySet() else controllerIds intersect connectedHalves().keys

    private fun pairedRoleOf(device: InputDevice): JoyConRole.Paired? {
        if (_seating.value.pairs.isEmpty()) return null
        return halfOf(device)?.let(::roleOf) as? JoyConRole.Paired
    }

    private fun connectedHalves(): Map<String, Int> =
        devices().mapNotNull(::halfOf).associate { it.controllerId to it.deviceId }

    private fun devices(): List<InputDevice> =
        InputDevice.getDeviceIds().toList().mapNotNull { InputDevice.getDevice(it) }

    private fun InputDevice.reports(axis: Int): Boolean = getMotionRange(axis) != null
}
