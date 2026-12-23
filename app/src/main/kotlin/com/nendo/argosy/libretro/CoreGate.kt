package com.nendo.argosy.libretro

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/**
 * Orders every call into a loaded core against its destruction. [withLiveCore] runs only while
 * the core is alive and returns null once [destroy] has run; [destroy] waits for running work
 * and for every open [Reservation] before it releases the core.
 */
class CoreGate {
    private val lock = ReentrantLock()
    private val reservationsSettled = lock.newCondition()
    private var openReservations = 0

    @Volatile
    var isDestroyed: Boolean = false
        private set

    fun <T> withLiveCore(block: () -> T): T? = lock.withLock {
        if (isDestroyed) null else block()
    }

    fun reserve(): Reservation {
        lock.withLock { openReservations++ }
        return Reservation()
    }

    suspend fun <T> reserveOffMain(work: suspend () -> T): T {
        val reservation = reserve()
        return withContext(Dispatchers.IO + NonCancellable) {
            try {
                work()
            } finally {
                reservation.release()
            }
        }
    }

    fun destroy(release: () -> Unit) {
        lock.withLock {
            while (openReservations > 0) reservationsSettled.awaitUninterruptibly()
            if (isDestroyed) return
            isDestroyed = true
            release()
        }
    }

    inner class Reservation internal constructor() {
        private var released = false

        fun release() {
            lock.withLock {
                if (released) return
                released = true
                openReservations--
                reservationsSettled.signalAll()
            }
        }
    }
}
