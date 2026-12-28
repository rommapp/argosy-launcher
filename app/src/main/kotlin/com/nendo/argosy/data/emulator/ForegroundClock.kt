package com.nendo.argosy.data.emulator

import android.os.SystemClock

/**
 * Time a built-in game has spent on screen during the current session, leaving out time spent
 * spectating someone else's. Resuming while already running and pausing while already paused
 * change nothing.
 */
class ForegroundClock(private val now: () -> Long = SystemClock::elapsedRealtime) {
    private val lock = Any()
    private var accumulatedMs = 0L
    private var resumedAt: Long? = null
    private var onScreen = false
    private var spectating = false
    private var hasRun = false

    fun resume() = synchronized(lock) {
        onScreen = true
        startOrStop()
    }

    fun pause() = synchronized(lock) {
        onScreen = false
        startOrStop()
    }

    fun setSpectating(value: Boolean) = synchronized(lock) {
        spectating = value
        startOrStop()
    }

    /**
     * Starts over from [playedMs], stopped unless [running].
     */
    fun reset(running: Boolean, playedMs: Long = 0L) = synchronized(lock) {
        accumulatedMs = playedMs
        resumedAt = null
        spectating = false
        hasRun = false
        onScreen = running
        startOrStop()
    }

    private fun startOrStop() {
        val counts = onScreen && !spectating
        if (counts && resumedAt == null) {
            resumedAt = now()
            hasRun = true
        }
        if (!counts) {
            resumedAt?.let { accumulatedMs += now() - it }
            resumedAt = null
        }
    }

    fun elapsedMs(): Long = synchronized(lock) {
        accumulatedMs + (resumedAt?.let { now() - it } ?: 0L)
    }

    val isRunning: Boolean get() = synchronized(lock) { resumedAt != null }

    /**
     * Whether the clock has run since the last [reset].
     */
    val hasRunSinceReset: Boolean get() = synchronized(lock) { hasRun }
}
