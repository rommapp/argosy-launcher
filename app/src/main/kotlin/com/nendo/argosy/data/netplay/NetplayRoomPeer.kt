package com.nendo.argosy.data.netplay

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

internal class RoomPeer(private val link: RoomLink, private val scope: CoroutineScope) {
    val userId: String = link.userId
    @Volatile var lastIncomingNanos: Long = System.nanoTime()
        private set
    @Volatile var lastRttNanos: Long = 0L

    val incoming = Channel<NetplayPacket>(capacity = INCOMING_CAPACITY)
    val snapshots = SnapshotSender(::send)

    var hasStarted = false
    var hasLoaded = false
    var needs = 0L
    var frame = 0L
    var wantsState = false
    var seat = RoomPacket.Seat(turn = 0, port = null, from = 0L, sole = LongRange.EMPTY)
    var hasSeenSeat = true
    private var nextSnapshotId = 0

    private val receiveJob: Job = scope.launch {
        link.incoming.collect {
            lastIncomingNanos = System.nanoTime()
            incoming.trySend(it)
        }
    }

    fun send(packet: NetplayPacket) {
        scope.launch { runCatching { link.send(packet) } }
    }

    fun sendState(state: ByteArray, frame: Long) {
        wantsState = false
        hasStarted = true
        hasLoaded = false
        needs = frame
        snapshots.send(nextSnapshotId++, state, frame)
    }

    fun onAck(next: Long) {
        if (!hasStarted) return
        needs = if (hasLoaded) maxOf(needs, next) else next
        hasLoaded = true
    }

    fun offerSeat(port: Int?, from: Long, sole: LongRange) {
        if (seat.port == port && seat.from == from && seat.sole == sole) return
        if (seat.port == null && port == null) return
        seat = RoomPacket.Seat(seat.turn + 1, port, from, sole)
        hasSeenSeat = false
        send(seat)
    }

    fun close(saysGoodbye: Boolean) {
        receiveJob.cancel()
        snapshots.clear()
        scope.launch {
            if (saysGoodbye) runCatching { link.send(NetplayPacket.SessionControl.Goodbye) }
            runCatching { link.close() }
        }
    }

    /**
     * Closes the link without a goodbye, also once the scope is cancelled.
     */
    fun closeNow() {
        receiveJob.cancel()
        snapshots.clear()
        runCatching { link.close() }
    }

    private companion object {
        const val INCOMING_CAPACITY = 1024
    }
}
