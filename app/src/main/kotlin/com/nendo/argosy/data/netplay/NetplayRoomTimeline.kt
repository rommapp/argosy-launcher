package com.nendo.argosy.data.netplay

internal class RoomTimeline(private val ports: Int) {
    private val frames = HashMap<Long, RoomFrame>()
    private val allPorts = (1 shl ports) - 1
    private val newest = LongArray(ports) { -1L }
    private val lastValue = IntArray(ports)
    private var oldest = 0L

    var completeUntil = 0L
        private set

    var knownUntil = 0L
        private set

    fun isKnown(frame: Long, port: Int): Boolean = frames[frame]?.contains(port) == true

    fun value(frame: Long, port: Int): Int = frames[frame]?.get(port) ?: 0

    fun lastKnown(port: Int): Int = lastValue[port]

    fun put(frame: Long, port: Int, value: Int): Boolean {
        if (port >= ports || frame < completeUntil || frame > completeUntil + MAX_AHEAD_FRAMES) return false
        val slot = frames.getOrPut(frame) { RoomFrame() }
        if (port in slot) return false
        slot[port] = value
        if (frame > newest[port]) {
            newest[port] = frame
            lastValue[port] = value
        }
        knownUntil = maxOf(knownUntil, frame + 1)
        while (frames[completeUntil]?.mask == allPorts) completeUntil++
        return true
    }

    fun firstUnknown(port: Int): Long {
        var frame = completeUntil
        while (isKnown(frame, port)) frame++
        return frame
    }

    fun restart(frame: Long) {
        frames.keys.removeAll { it < frame }
        oldest = frame
        completeUntil = frame
        knownUntil = maxOf(knownUntil, frame)
        while (frames[completeUntil]?.mask == allPorts) completeUntil++
    }

    fun remembers(frame: Long): Boolean = frame in oldest..knownUntil

    fun batch(from: Long, maxBytes: Int): List<RoomFrame> {
        var bytes = RoomPacket.HEADER_BYTES
        return (from until minOf(knownUntil, from + RoomPacket.MAX_FRAMES))
            .map { frames[it] ?: EMPTY }
            .takeWhile { frame ->
                bytes += frame.bytes
                bytes <= maxBytes
            }
    }

    fun trim() {
        while (oldest < completeUntil - KEPT_FRAMES) frames.remove(oldest++)
    }

    companion object {
        const val KEPT_FRAMES = 3600L
        const val MAX_AHEAD_FRAMES = 1200L
        private val EMPTY = RoomFrame()
    }
}

internal class RoomSeats(ports: Int) {
    private class Holding(val from: Long, val userId: String?)

    private val holdings = List(ports) { mutableListOf(Holding(0L, null)) }

    val ports: IntRange get() = holdings.indices

    fun holderAt(port: Int, frame: Long): String? = holdings[port].lastOrNull { it.from <= frame }?.userId

    fun finalHolder(port: Int): String? = holdings[port].last().userId

    fun finalFrom(port: Int): Long = holdings[port].last().from

    fun portOf(userId: String): Int? = ports.firstOrNull { finalHolder(it) == userId }

    fun give(port: Int, userId: String?, from: Long) {
        holdings[port].removeAll { it.from >= from }
        holdings[port] += Holding(from, userId)
    }

    fun drop(userId: String, firstUnknown: (port: Int) -> Long) {
        for (port in ports) {
            val held = holdings[port]
            val index = held.indexOfLast { it.userId == userId }.takeIf { it >= 0 } ?: continue
            val from = maxOf(firstUnknown(port), held[index].from)
            val next = held.getOrNull(index + 1)
            if (next != null && next.from <= from) continue
            held.add(index + 1, Holding(from, null))
            if (held[index].from == from) held.removeAt(index)
        }
    }

    fun soleRange(userId: String): LongRange {
        var from = 0L
        var until = Long.MAX_VALUE
        for (port in ports) {
            val others = holdings[port].filter { it.userId != null && it.userId != userId }
            val lastOther = others.lastOrNull() ?: continue
            val index = holdings[port].indexOf(lastOther)
            val end = holdings[port].getOrNull(index + 1)?.from
            if (end == null) until = minOf(until, lastOther.from) else from = maxOf(from, end)
        }
        return if (until <= from) LongRange.EMPTY else from until until
    }

    fun trim(before: Long) {
        for (held in holdings) while (held.size > 1 && held[1].from <= before) held.removeAt(0)
    }
}
