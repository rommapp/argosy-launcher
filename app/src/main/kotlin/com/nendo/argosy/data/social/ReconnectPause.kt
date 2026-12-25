package com.nendo.argosy.data.social

import kotlin.random.Random

internal class ReconnectPause(
    private val now: () -> Long,
    private val random: Random = Random.Default
) {
    private var attempts = 0
    private var connectedAt: Long? = null

    val isRetrying: Boolean @Synchronized get() = attempts > 0

    @Synchronized
    fun reset() {
        attempts = 0
        connectedAt = null
    }

    @Synchronized
    fun onConnected() {
        connectedAt = now()
    }

    @Synchronized
    fun next(): Long {
        connectedAt?.let { if (now() - it >= HELD_MS) attempts = 0 }
        connectedAt = null
        val pause = (FIRST_MS shl attempts.coerceAtMost(MAX_DOUBLINGS)).coerceAtMost(LONGEST_MS)
        attempts++
        return pause + random.nextLong(maxOf(LEAST_SPREAD_MS, pause / 2))
    }

    companion object {
        const val FIRST_MS = 1_000L
        const val LONGEST_MS = 60_000L
        const val LEAST_SPREAD_MS = 2_000L
        const val HELD_MS = 60_000L
        private const val MAX_DOUBLINGS = 6
    }
}
