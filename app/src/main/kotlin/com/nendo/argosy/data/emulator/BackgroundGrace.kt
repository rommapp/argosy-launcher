package com.nendo.argosy.data.emulator

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.Instant
import java.util.concurrent.atomic.AtomicReference

/**
 * Holds back the end of a session whose game has left the front for [graceMs] of wall-clock time,
 * sleep included. A [clear] inside that time keeps the session; a grace that runs out runs the end
 * action passed to [begin] once.
 */
class BackgroundGrace(
    private val scope: CoroutineScope,
    private val nowMs: () -> Long = System::currentTimeMillis,
    private val graceMs: Long = GRACE_MS,
    private val pollMs: Long = POLL_MS
) {
    private class Hold(val sessionStart: Instant, val sinceMs: Long, val endsMs: Long)

    private val hold = AtomicReference<Hold?>(null)
    private val _holding = MutableStateFlow(false)

    val holding: StateFlow<Boolean> = _holding.asStateFlow()

    private fun publish() {
        _holding.value = hold.get() != null
    }

    /**
     * Starts a grace of [holdMs] for the session that began at [sessionStart]. [onExpired] runs when
     * the grace passes without [clear], only while [isLive] still reports the session as live. With
     * a grace already running for that session, the one that ends sooner stays, and the departure
     * time stays the first one. True only when no grace was running.
     */
    fun begin(
        sessionStart: Instant,
        isLive: () -> Boolean,
        holdMs: Long = graceMs,
        onExpired: suspend () -> Unit
    ): Boolean {
        val now = nowMs()
        val current = hold.get()
        val running = current?.takeIf { it.sessionStart == sessionStart }
        if (running != null && running.endsMs <= now + holdMs) return false
        val mine = Hold(sessionStart, running?.sinceMs ?: now, now + holdMs)
        if (!hold.compareAndSet(current, mine)) return false
        publish()
        scope.launch {
            while (hold.get() === mine && nowMs() < mine.endsMs) delay(pollMs)
            if (hold.get() !== mine) return@launch
            if (!isLive()) {
                hold.compareAndSet(mine, null)
                publish()
                return@launch
            }
            onExpired()
        }
        return running == null
    }

    fun clear() {
        hold.set(null)
        publish()
    }

    fun leftAt(sessionStart: Instant): Instant? =
        hold.get()?.takeIf { it.sessionStart == sessionStart }?.let { Instant.ofEpochMilli(it.sinceMs) }

    val isHolding: Boolean get() = hold.get() != null

    companion object {
        const val GRACE_MS = 5 * 60 * 1000L
        const val RETURN_TO_LAUNCHER_MS = 5_000L
        private const val POLL_MS = 1_000L
    }
}
