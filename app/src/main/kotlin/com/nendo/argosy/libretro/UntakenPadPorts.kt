package com.nendo.argosy.libretro

/**
 * Ports for the gamepads the gatekeeper leaves alone, by input device id. Each keeps its port until
 * an Argosy Pn holds it, and then moves to the lowest free one, so no two pads play as one player.
 */
class UntakenPadPorts {
    private val ports = linkedMapOf<Int, Int>()

    fun portOf(deviceId: Int, savedSeat: Int?, heldByPn: Set<Int>): Int =
        ports[deviceId] ?: freePort(savedSeat, heldByPn)?.also { ports[deviceId] = it } ?: ControllerPortResolver.NO_PORT

    fun peek(deviceId: Int, savedSeat: Int?, heldByPn: Set<Int>): Int? = ports[deviceId] ?: freePort(savedSeat, heldByPn)

    fun holds(deviceId: Int): Boolean = deviceId in ports

    fun deviceOn(port: Int): Int? = ports.entries.firstOrNull { it.value == port }?.key

    /**
     * Forgets the pads not in [connected] and moves those on a port in [heldByPn], after
     * [beforeMove] has released what the pad still holds there.
     */
    fun settle(heldByPn: Set<Int>, connected: Set<Int>, beforeMove: (deviceId: Int) -> Unit) {
        ports.keys.retainAll(connected)
        val displaced = ports.filterValues { it in heldByPn }.keys
        displaced.forEach { deviceId ->
            beforeMove(deviceId)
            ports -= deviceId
        }
        displaced.forEach { portOf(it, savedSeat = null, heldByPn) }
    }

    private fun freePort(savedSeat: Int?, heldByPn: Set<Int>): Int? {
        val taken = heldByPn + ports.values
        return savedSeat?.takeIf { it !in taken } ?: (0 until ControllerSeating.PORT_COUNT).firstOrNull { it !in taken }
    }
}
