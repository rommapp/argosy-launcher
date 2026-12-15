package com.nendo.argosy.data.wallpaper

import com.nendo.argosy.util.generated.MotionDurations

internal const val REVEAL_HOLD_MS = MotionDurations.pageMs.toLong()
internal const val REVEAL_SWEEP_MS = MotionDurations.drawerMs.toLong()
internal const val REVEAL_LATEST_MS = 1_000L

internal class LockScreenReveal(private val wokeAt: Long) {
    private var shotReadyAt: Long? = null

    fun shotReady(now: Long) {
        if (shotReadyAt == null) shotReadyAt = now
    }

    fun sweptFraction(now: Long): Float {
        val start = sweepStart() ?: return 0f
        return ((now - start).toFloat() / REVEAL_SWEEP_MS).coerceIn(0f, 1f)
    }

    fun isRunning(now: Long): Boolean {
        val start = sweepStart() ?: return false
        return now < start + REVEAL_SWEEP_MS
    }

    val reaches: Boolean get() = sweepStart() != null

    private fun sweepStart(): Long? =
        shotReadyAt?.takeIf { it <= wokeAt + REVEAL_LATEST_MS }?.let { maxOf(it, wokeAt + REVEAL_HOLD_MS) }
}
