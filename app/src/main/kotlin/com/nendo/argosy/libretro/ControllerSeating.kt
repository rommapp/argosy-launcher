package com.nendo.argosy.libretro

import com.nendo.argosy.data.local.entity.ControllerOrderEntity

data class SeatedPad(
    val controllerId: String,
    val isBuiltIn: Boolean
)

object ControllerSeating {
    const val PORT_COUNT = 4

    /**
     * Session seats for the pad that pressed Play while an external display is docked. When that
     * pad is not built in and a built-in pad holds player one, the launching pad takes player one
     * and the built-in pad moves to the lowest free port above it. Empty when the rule does not
     * apply. [seats] are the seats in force before the rule, keyed by controller id.
     */
    fun launchPadSeats(
        docked: Boolean,
        launchPadId: String?,
        connected: List<SeatedPad>,
        seats: Map<String, Int>
    ): Map<String, Int> {
        if (!docked || launchPadId == null) return emptyMap()
        val launchPad = connected.firstOrNull { it.controllerId == launchPadId } ?: return emptyMap()
        if (launchPad.isBuiltIn) return emptyMap()
        val playerOne = seats.entries.firstOrNull { it.value == 0 }?.key ?: return emptyMap()
        if (playerOne == launchPadId) return emptyMap()
        val builtInIds = connected.filter { it.isBuiltIn }.map { it.controllerId }.toSet()
        if (playerOne !in builtInIds) return emptyMap()
        val taken = seats.filterKeys { it != launchPadId && it != playerOne }.values.toSet()
        var port = 1
        while (port in taken) port++
        return mapOf(launchPadId to 0, playerOne to port)
    }

    /**
     * The saved seats a session starts with: pads that are not connected are dropped and the
     * remaining pads close up in their saved order, so a missing player one never leaves the
     * game listening to an empty port. The saved order itself is left as it is, and a pad that
     * returns later in the session takes the lowest free port.
     */
    fun presentSeats(saved: List<ControllerOrderEntity>, connectedIds: Set<String>): List<ControllerOrderEntity> =
        saved.filter { it.controllerId in connectedIds }
            .sortedBy { it.port }
            .mapIndexed { seat, order -> order.copy(port = seat) }

    /**
     * Whether a session should ask every pad for a seat before play starts: two or more pads are
     * connected, built-in pads included, and they are not exactly the [roster] present when seats
     * were last chosen, or seats are [stale] because Argosy restarted or the device slept since.
     * A pad added, removed or swapped for another since then asks again; a pad that was present
     * and left unseated does not.
     */
    fun shouldPromptForSeats(connected: List<SeatedPad>, roster: Set<String>, stale: Boolean = false): Boolean =
        connected.size >= 2 && (stale || connected.mapTo(mutableSetOf()) { it.controllerId } != roster)

    /**
     * The pad a session seats alone as player one, so the saved order and roster shrink to it: the
     * only connected pad, when the pads [known] from the saved order and roster are anything else.
     * Null when no rewrite is due.
     */
    fun soloSeat(connected: List<SeatedPad>, known: Set<String>): SeatedPad? =
        connected.singleOrNull()?.takeIf { known != setOf(it.controllerId) }
}
