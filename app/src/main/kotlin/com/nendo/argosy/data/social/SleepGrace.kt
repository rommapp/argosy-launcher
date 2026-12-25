package com.nendo.argosy.data.social

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Whether the player counts as being at the device. Sleep and the lock screen each start a fresh
 * countdown of [graceMs], and only an unlock ends it or brings back a player who is already away.
 */
class SleepGrace(
    private val scope: CoroutineScope,
    startsPresent: Boolean,
    private val elapsedMs: () -> Long,
    val graceMs: Long = GRACE_MS
) {
    private val _present = MutableStateFlow(startsPresent)
    val present: StateFlow<Boolean> = _present.asStateFlow()

    private var deadline: Long? = null
    private var countdown: Job? = null

    @Synchronized
    fun onLocked() {
        if (!_present.value) return
        countdown?.cancel()
        val now = elapsedMs()
        if (deadline?.let { now >= it } == true) {
            leave()
            return
        }
        val end = now + graceMs
        deadline = end
        countdown = scope.launch {
            delay(graceMs)
            expire(end)
        }
    }

    @Synchronized
    fun onUnlocked() {
        countdown?.cancel()
        countdown = null
        deadline = null
        _present.value = true
    }

    @Synchronized
    private fun expire(end: Long) {
        if (deadline == end) leave()
    }

    private fun leave() {
        deadline = null
        _present.value = false
    }

    private companion object {
        const val GRACE_MS = 30_000L
    }
}
