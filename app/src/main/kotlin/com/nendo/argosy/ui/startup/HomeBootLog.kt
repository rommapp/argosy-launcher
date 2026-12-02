package com.nendo.argosy.ui.startup

import android.os.SystemClock
import android.util.Log
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * Debug timings for the first Home after process start, logged under [TAG] as milliseconds since
 * the first mark of the process.
 */
object HomeBootLog {
    const val TAG = "HomeBoot"

    private val origin = AtomicLong(0L)
    private val claimed: MutableSet<String> = ConcurrentHashMap.newKeySet()

    fun mark(stage: String) {
        val now = SystemClock.elapsedRealtime()
        Log.d(TAG, "$stage at +${now - originAt(now)}ms")
    }

    fun took(stage: String, startedAt: Long) {
        val now = SystemClock.elapsedRealtime()
        Log.d(TAG, "$stage took ${now - startedAt}ms, done at +${now - originAt(startedAt)}ms")
    }

    /**
     * True the first time [key] is claimed in this process, false on every later call.
     */
    fun claim(key: String): Boolean = claimed.add(key)

    inline fun <T> timed(stage: String, enabled: Boolean = true, block: () -> T): T {
        if (!enabled) return block()
        val startedAt = SystemClock.elapsedRealtime()
        val result = block()
        took(stage, startedAt)
        return result
    }

    private fun originAt(candidate: Long): Long {
        origin.compareAndSet(0L, candidate)
        return origin.get()
    }
}
