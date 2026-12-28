package com.nendo.argosy.debugtools

import com.nendo.argosy.data.netplay.LockstepDriver
import com.nendo.argosy.data.netplay.NetplayPacket
import com.nendo.argosy.data.netplay.RoomLink
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.random.Random

/**
 * A worse connection than the one there is: each device adds half of [roundTripMs] and up to
 * [swingMs] to what it sends, and loses [lossPercent] of it.
 */
internal class Weakness(val roundTripMs: Int, val swingMs: Int, private val lossPercent: Int, private val scope: CoroutineScope) {

    val inputDelay: Int get() = LockstepDriver.delayFor(roundTripMs, swingMs, FRAMES_PER_SECOND)

    fun around(link: RoomLink): RoomLink = object : RoomLink by link {
        private val random = Random(SEED)

        override suspend fun send(packet: NetplayPacket) {
            if (random.nextInt(100) < lossPercent) return
            scope.launch {
                delay(roundTripMs / 2L + random.nextInt(swingMs + 1))
                runCatching { link.send(packet) }
            }
        }
    }

    private companion object {
        const val FRAMES_PER_SECOND = 59.73
        const val SEED = 7
    }
}

/**
 * How evenly a match's frames follow each other.
 */
internal class FrameGaps {
    private val gaps = ArrayList<Long>()
    private val ticks = ArrayList<Long>()
    private val parts = LinkedHashMap<String, ArrayList<Long>>()
    private var frame = 0L
    private var at = 0L
    private var tickAt = 0L

    fun onTick(now: Long, reached: Long) {
        if (tickAt != 0L) ticks += now - tickAt
        tickAt = now
        if (reached == frame) return
        if (frame > 0) gaps += now - at
        frame = reached
        at = now
    }

    fun <T> measure(part: String, work: () -> T): T {
        val startedAt = System.nanoTime()
        return work().also { parts.getOrPut(part) { ArrayList() } += System.nanoTime() - startedAt }
    }

    /**
     * How long each measured part and the time from one screen refresh to the next took.
     */
    fun details(): String = (parts + ("refresh" to ticks)).entries.joinToString("; ") { (name, times) ->
        val sorted = times.sorted()
        fun ms(at: Int) = "%.1f".format(sorted[at] / 1e6)
        "$name n=${sorted.size} p50=${ms(sorted.size / 2)} p99=${ms(sorted.size * 99 / 100)} max=${ms(sorted.size - 1)} over20=${sorted.count { it > 20_000_000L }}"
    }

    override fun toString(): String {
        if (gaps.isEmpty()) return "no frames"
        val sorted = gaps.sorted()
        val seconds = gaps.sum() / 1e9
        fun ms(nanos: Long) = "%.1f".format(nanos / 1e6)
        fun longer(ms: Int) = gaps.count { it > ms * 1_000_000L }
        return "fps=%.2f".format(gaps.size / seconds) + " p50=${ms(sorted[sorted.size / 2])} p99=${ms(sorted[sorted.size * 99 / 100])}" +
            " max=${ms(sorted.last())} over40=${longer(40)} over100=${longer(100)} over250=${longer(250)} seconds=${seconds.toInt()}"
    }
}
