package com.nendo.argosy.data.netplay

import android.util.Log
import java.util.TreeMap
import java.util.concurrent.ConcurrentHashMap

private const val TAG = "NetplaySnapshots"

internal class SnapshotSender(private val dispatch: (NetplayPacket) -> Unit) {

    private class Outbound(
        val chunks: List<NetplayPacket.SnapshotChunk>,
        val outstanding: MutableSet<Int>,
        val attempts: IntArray
    )

    private val pending = ConcurrentHashMap<Int, Outbound>()

    val isBusy: Boolean get() = pending.isNotEmpty()

    fun send(snapshotId: Int, payload: ByteArray, snapshotFrame: Long) {
        val total = ((payload.size + CHUNK_BYTES - 1) / CHUNK_BYTES).coerceAtLeast(1)
        val chunks = List(total) { index ->
            val start = index * CHUNK_BYTES
            NetplayPacket.SnapshotChunk(
                snapshotId = snapshotId,
                chunkIndex = index,
                chunkTotal = total,
                payload = payload.copyOfRange(start, (start + CHUNK_BYTES).coerceAtMost(payload.size)),
                frameIndex = if (index == 0) snapshotFrame else 0L
            )
        }
        pending[snapshotId] = Outbound(chunks, (0 until total).toMutableSet(), IntArray(total))
        chunks.forEach(dispatch)
    }

    fun onAck(ack: NetplayPacket.SessionControl.SnapshotAck) {
        val snapshot = pending[ack.snapshotId] ?: return
        synchronized(snapshot) {
            snapshot.outstanding.removeAll(ack.acknowledgedChunks.toSet())
            if (snapshot.outstanding.isEmpty()) pending.remove(ack.snapshotId)
        }
    }

    fun retransmit() {
        for ((id, snapshot) in pending) {
            val chunks = synchronized(snapshot) {
                snapshot.outstanding.forEach { snapshot.attempts[it]++ }
                if (snapshot.outstanding.any { snapshot.attempts[it] > MAX_ATTEMPTS }) {
                    emptyList()
                } else {
                    snapshot.outstanding.map(snapshot.chunks::get)
                }
            }
            if (chunks.isEmpty()) pending.remove(id) else chunks.forEach(dispatch)
        }
    }

    fun clear() = pending.clear()

    private companion object {
        const val CHUNK_BYTES = 1280
        const val MAX_ATTEMPTS = 10
    }
}

internal class SnapshotReceiver(
    private val dispatch: (NetplayPacket) -> Unit,
    private val load: (snapshotId: Int, state: ByteArray, frame: Long) -> Boolean
) {

    private class Buffer(val total: Int, val createdNanos: Long) {
        val received = TreeMap<Int, ByteArray>()
        var lastProgressNanos: Long = System.nanoTime()
        var frame: Long = 0L

        @Synchronized
        fun add(chunk: NetplayPacket.SnapshotChunk) {
            if (chunk.chunkIndex in received) return
            received[chunk.chunkIndex] = chunk.payload
            if (chunk.chunkIndex == 0) frame = chunk.frameIndex
            lastProgressNanos = System.nanoTime()
        }

        @Synchronized
        fun indices(): List<Int> = received.keys.toList()

        @Synchronized
        fun assemble(): ByteArray? {
            if (received.size < total) return null
            val out = ByteArray(received.values.sumOf { it.size })
            var offset = 0
            for (piece in received.values) {
                piece.copyInto(out, offset)
                offset += piece.size
            }
            return out
        }

        @Synchronized
        fun isStalled(nowNanos: Long): Boolean = nowNanos - lastProgressNanos > STALL_NANOS
    }

    private val buffers = ConcurrentHashMap<Int, Buffer>()
    @Volatile private var activeId: Int? = null
    @Volatile private var lastAppliedId: Int = -1
    private var lastAckNanos = 0L

    val isReceiving: Boolean get() = buffers.isNotEmpty()

    fun onChunk(nowNanos: Long, chunk: NetplayPacket.SnapshotChunk) {
        if (chunk.chunkTotal !in 1..NetplaySecurityBounds.MAX_CHUNKS_PER_SNAPSHOT) return
        if (chunk.chunkIndex !in 0 until chunk.chunkTotal) return
        if (chunk.frameIndex !in 0L..NetplaySecurityBounds.MAX_SNAPSHOT_FRAME) return
        buffers.entries.removeAll { (_, buffer) ->
            nowNanos - buffer.createdNanos > NetplaySecurityBounds.REASSEMBLY_TTL_NANOS
        }
        if (!buffers.containsKey(chunk.snapshotId) && buffers.size >= NetplaySecurityBounds.MAX_CONCURRENT_SNAPSHOTS) return
        if (chunk.snapshotId <= lastAppliedId) return
        val current = activeId
        if (current != null && chunk.snapshotId > current) buffers.remove(current)
        if (current == null || chunk.snapshotId > current) activeId = chunk.snapshotId
        val buffer = buffers.getOrPut(chunk.snapshotId) { Buffer(chunk.chunkTotal, System.nanoTime()) }
        if (chunk.chunkTotal != buffer.total) return
        buffer.add(chunk)
        val state = buffer.assemble() ?: return
        dispatch(NetplayPacket.SessionControl.SnapshotAck(chunk.snapshotId, buffer.indices()))
        forget(chunk.snapshotId)
        if (load(chunk.snapshotId, state, buffer.frame)) lastAppliedId = chunk.snapshotId
    }

    fun acknowledge(nowNanos: Long) {
        if (nowNanos - lastAckNanos < ACK_INTERVAL_NANOS) return
        val id = activeId ?: return
        val received = buffers[id]?.indices()?.takeIf { it.isNotEmpty() } ?: return
        lastAckNanos = nowNanos
        dispatch(NetplayPacket.SessionControl.SnapshotAck(id, received))
    }

    fun dropStalled(nowNanos: Long) {
        buffers.filterValues { it.isStalled(nowNanos) }.keys.forEach { id ->
            Log.d(TAG, "snapshot $id stalled, dropping it")
            forget(id)
        }
    }

    fun clear() = buffers.clear()

    private fun forget(id: Int) {
        buffers.remove(id)
        if (activeId == id) activeId = null
    }

    internal fun sizeForTest(): Int = buffers.size

    internal fun containsForTest(snapshotId: Int): Boolean = buffers.containsKey(snapshotId)

    internal fun injectForTest(snapshotId: Int, total: Int, createdNanos: Long) {
        buffers[snapshotId] = Buffer(total, createdNanos)
    }

    private companion object {
        const val ACK_INTERVAL_NANOS = 50_000_000L
        const val STALL_NANOS = 1_000_000_000L
    }
}
