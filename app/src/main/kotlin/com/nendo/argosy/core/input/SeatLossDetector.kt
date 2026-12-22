package com.nendo.argosy.core.input

/**
 * Decides when a seated pad has gone long enough to ask the players to reseat, from the pad
 * daemon's status. A seat counts as lost while the pad that held it is missing from the grabbed
 * pads and no present pad holds that player. A loss is due after [graceMs] of absence, once per
 * absence, at most once per [seatCooldownMs] per seat, never while the screen is off and never
 * within [quietMs] of the screen coming on or of [reset]. Times are monotonic milliseconds.
 */
class SeatLossDetector(
    private val graceMs: Long = GRACE_MS,
    private val seatCooldownMs: Long = SEAT_COOLDOWN_MS,
    private val quietMs: Long = QUIET_MS
) {
    private var seated: Map<Int, String> = emptyMap()
    private val absentSince = mutableMapOf<Int, Long>()
    private val prompted = mutableSetOf<Int>()
    private val lastPromptAt = mutableMapOf<Int, Long>()
    private var screenOn = true
    private var quietUntil = 0L

    /**
     * Starts a new watch from [status]: the pads seated in it are the baseline, earlier absences
     * are forgotten, and nothing is due before [quietMs] has passed. Per-seat cooldowns are kept.
     */
    fun reset(status: VirtualPadStatus, nowMs: Long) {
        seated = if (status.running) seatsOf(status) else emptyMap()
        absentSince.clear()
        prompted.clear()
        quietUntil = nowMs + quietMs
    }

    fun onScreen(on: Boolean, nowMs: Long) {
        if (on && !screenOn) quietUntil = nowMs + quietMs
        screenOn = on
    }

    fun onStatus(status: VirtualPadStatus, nowMs: Long) {
        if (!status.running) {
            seated = emptyMap()
            absentSince.clear()
            prompted.clear()
            return
        }
        val present = status.pads.mapTo(mutableSetOf()) { it.controllerId }
        val current = seatsOf(status)
        val held = seated.filter { (player, controllerId) -> controllerId !in present && player !in current }
        held.keys.forEach { absentSince.putIfAbsent(it, nowMs) }
        (absentSince.keys - held.keys).forEach { player ->
            absentSince.remove(player)
            prompted.remove(player)
        }
        seated = held + current
    }

    /**
     * The earliest time a lost seat can come due, or null when none can until the next status or
     * screen change.
     */
    fun nextCheckAt(): Long? {
        if (!screenOn) return null
        return waiting().minOfOrNull(::dueAt)
    }

    /**
     * The lowest player whose seat is due now, or null. Every seat due now is marked asked, so one
     * prompt covers pads that left together.
     */
    fun takeDue(nowMs: Long): Int? {
        if (!screenOn) return null
        val due = waiting().filter { dueAt(it) <= nowMs }.sorted()
        due.forEach { player ->
            prompted += player
            lastPromptAt[player] = nowMs
        }
        return due.firstOrNull()
    }

    private fun waiting(): List<Int> = absentSince.keys.filter { it !in prompted }

    private fun dueAt(player: Int): Long = maxOf(
        (absentSince[player] ?: 0L) + graceMs,
        quietUntil,
        lastPromptAt[player]?.plus(seatCooldownMs) ?: 0L
    )

    private fun seatsOf(status: VirtualPadStatus): Map<Int, String> =
        status.pads.filter { it.player > 0 }.associate { it.player to it.controllerId }

    companion object {
        const val GRACE_MS = 2_000L
        const val SEAT_COOLDOWN_MS = 30_000L
        const val QUIET_MS = 5_000L
    }
}
