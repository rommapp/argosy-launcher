package com.nendo.argosy.data.netplay

import android.util.Log
import com.nendo.argosy.data.netplay.NetplayPacket.SessionControl
import com.swordfish.libretrodroid.GLRetroView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import java.net.InetSocketAddress
import java.util.zip.CRC32

/**
 * Runs a match in a game with one controller. The device holding the seat plays without waiting
 * for anyone and sends its buttons. The other one spectates by replaying them. The host starts
 * with the seat, and either side can end up holding it.
 */
class NetplaySeatDriver(
    private val retroView: GLRetroView,
    private val transport: NetplayTransport,
    initialPeerAddress: InetSocketAddress,
    private val scope: CoroutineScope,
    private val isHost: Boolean,
    private val onSessionEnd: (reason: String) -> Unit,
    private val onSeatChanged: (holdsSeat: Boolean) -> Unit = {},
    private val onSpectatorReady: () -> Unit = {},
    private val libretroOps: LibretroNetplayOps = RealLibretroNetplayOps,
    private val framePeriodNanos: Long = FRAME_PERIOD_NANOS
) : NetplayDriver {

    @Volatile private var peerAddress: InetSocketAddress = initialPeerAddress
    @Volatile override var lastRttNanos: Long = 0L
        private set
    @Volatile override var lastIncomingNanos: Long = System.nanoTime()
        private set
    @Volatile var currentFrame: Long = 0L
        private set
    @Volatile var holdsSeat: Boolean = isHost
        private set
    @Volatile private var stopped = false
    @Volatile private var passRequested = false
    @Volatile private var takeRequested = false

    private var nextTickTargetNanos = System.nanoTime()
    private var ticks = 0L
    private var requestedAtTick = 0L

    private var turn = 0
    private val inputs = HashMap<Long, Int>()

    private var peerReady = false
    private var peerLoaded = false
    private var peerNeeds = 0L
    private var producedUntil = 0L
    private var unconfirmedHandover: SessionControl.SeatChange? = null

    private var loaded = isHost
    private var takeoverFrame: Long? = null
    private var completeUntil = 0L
    private var playerFrame = 0L
    private var buffering = true
    private var catchingUp = false
    private var needsState = false
    private val expectedHashes = HashMap<Long, Long>()

    private var nextSnapshotId = 0
    private var stateSentAtTick = 0L
    private val snapshotSender = SnapshotSender(::send)
    private val snapshotReceiver = SnapshotReceiver(::send, ::loadSnapshot)

    private val incoming = Channel<NetplayPacket>(capacity = INCOMING_CAPACITY)
    private val receiveJob: Job = scope.launch {
        transport.incomingPackets.collect {
            peerAddress = it.source
            lastIncomingNanos = System.nanoTime()
            incoming.trySend(it.packet)
        }
    }

    fun passSeat() {
        if (holdsSeat) passRequested = true
    }

    fun takeSeat() {
        if (isHost && !holdsSeat) takeRequested = true
    }

    override fun tick() {
        if (stopped) return
        val now = System.nanoTime()
        if (now < nextTickTargetNanos) {
            libretroOps.renderFrameOnly()
            return
        }
        nextTickTargetNanos = maxOf(nextTickTargetNanos + framePeriodNanos, now - framePeriodNanos)

        handleIncoming()
        if (stopped) return
        ticks++
        if (ticks % UPKEEP_TICKS == 0L) upkeep(now)
        if (passRequested) handOver()
        if (holdsSeat) play() else spectate()
        if (ticks % LOG_TICKS == 0L) {
            Log.d(TAG, "frame=$currentFrame holdsSeat=$holdsSeat behind=${completeUntil - currentFrame} rtt=${lastRttNanos / 1_000_000}ms")
        }
    }

    private fun play() {
        if (peerReady && currentFrame % CHECK_FRAMES == 0L) {
            stateHash()?.let { send(NetplayPacket.DesyncCheck(currentFrame, it)) }
        }
        inputs[currentFrame] = libretroOps.getInputPortBitmask(0)
        runFrame()
        producedUntil = currentFrame
        if (peerReady) sendInputs(maxOf(peerNeeds, currentFrame - REPEATED_FRAMES), currentFrame)
    }

    private fun spectate() {
        val takeover = takeoverFrame
        if (takeover != null && currentFrame == takeover) {
            takeoverFrame = null
            takeRequested = false
            peerNeeds = currentFrame
            setSeat(true)
            play()
            return
        }
        val available = completeUntil - currentFrame
        if (!loaded) {
            libretroOps.renderFrameOnly()
            return
        }
        if (takeover == null) {
            if (available == 0L) buffering = true
            if (buffering && available < BUFFERED_FRAMES) {
                libretroOps.renderFrameOnly()
                return
            }
            buffering = false
        }
        if (available > 2 * BUFFERED_FRAMES) catchingUp = true
        if (available <= BUFFERED_FRAMES) catchingUp = false
        val steps = when {
            takeover != null || available > FAR_BEHIND_FRAMES -> FAST_STEPS
            catchingUp -> 2
            else -> 1
        }.coerceAtMost(available.toInt())
        if (steps == 0) libretroOps.renderFrameOnly()
        repeat(steps) {
            compareWithPlayer()
            runFrame()
        }
    }

    private fun runFrame() {
        libretroOps.setInputPortState(0, inputs[currentFrame] ?: 0)
        libretroOps.setInputPortState(1, 0)
        libretroOps.stepForNetplay(retroView)
        inputs.remove(currentFrame - KEPT_FRAMES)
        currentFrame++
    }

    private fun compareWithPlayer() {
        val expected = expectedHashes.remove(currentFrame) ?: return
        if (needsState || takeoverFrame != null || expected == stateHash()) return
        Log.w(TAG, "state differs from the player's at frame $currentFrame, asking for theirs")
        needsState = true
        requestState()
    }

    private fun handOver() {
        val expired = requestedAtTick != 0L && ticks - requestedAtTick > REQUEST_TICKS
        if (!holdsSeat || expired) {
            passRequested = false
            requestedAtTick = 0L
            return
        }
        if (requestedAtTick == 0L) requestedAtTick = ticks
        val spectatorMatches = peerLoaded && !snapshotSender.isBusy
        if (!spectatorMatches || currentFrame - peerNeeds > HANDOVER_LAG_FRAMES) return
        passRequested = false
        requestedAtTick = 0L
        turn++
        producedUntil = currentFrame
        completeUntil = currentFrame
        expectedHashes.clear()
        val change = SessionControl.SeatChange(turn, currentFrame)
        unconfirmedHandover = change
        send(change)
        setSeat(false)
    }

    private fun setSeat(holds: Boolean) {
        holdsSeat = holds
        buffering = true
        Log.d(TAG, "seat turn=$turn holdsSeat=$holds from frame $currentFrame")
        onSeatChanged(holds)
    }

    private fun upkeep(now: Long) {
        when {
            isHost && !peerReady -> send(SessionControl.SpectateOffer)
            !isHost && !loaded && !snapshotReceiver.isReceiving -> send(SessionControl.SpectateReady)
        }
        unconfirmedHandover?.let(::send)
        if (takeRequested && !holdsSeat && takeoverFrame == null) send(SessionControl.SeatRequest(turn))
        if (peerReady && peerNeeds < producedUntil - (if (holdsSeat) REPEATED_FRAMES else 0)) resendInputs()
        if (!holdsSeat && loaded) send(SessionControl.InputAck(completeUntil))
        if (needsState && ticks % (10 * UPKEEP_TICKS) == 0L) requestState()
        if (ticks % PING_TICKS == 0L) send(NetplayPacket.Ping(now))
        snapshotSender.retransmit()
        snapshotReceiver.acknowledge(now)
        snapshotReceiver.dropStalled(now)
    }

    private fun resendInputs() {
        if (peerNeeds in inputs) {
            sendInputs(peerNeeds, minOf(producedUntil, peerNeeds + BATCH_FRAMES))
        } else if (holdsSeat && !snapshotSender.isBusy) {
            sendState()
        }
    }

    private fun sendInputs(from: Long, until: Long) {
        val last = until - 1
        send(
            NetplayPacket.FrameInput(
                frameIndex = last,
                playerPort = 0,
                bitmask = inputs[last] ?: return,
                senderFrame = producedUntil,
                redundant = (from until last).mapNotNull { frame -> inputs[frame]?.let { frame to it } }
            )
        )
    }

    private fun sendState() {
        val state = runCatching { retroView.serializeState() }.getOrNull() ?: return
        peerNeeds = currentFrame
        stateSentAtTick = ticks
        snapshotSender.send(nextSnapshotId++, state, currentFrame)
    }

    private fun requestState() = send(NetplayPacket.SnapshotRequest(REASON_DIFFERENT))

    private fun loadSnapshot(snapshotId: Int, state: ByteArray, frame: Long): Boolean {
        if (holdsSeat || frame < currentFrame && !needsState) return true
        if (!runCatching { retroView.unserializeState(state) }.getOrDefault(false)) return false
        Log.d(TAG, "loaded state $snapshotId at frame $frame")
        currentFrame = frame
        completeUntil = frame
        inputs.keys.removeAll { it < frame }
        expectedHashes.clear()
        advanceComplete()
        loaded = true
        needsState = false
        buffering = true
        send(SessionControl.InputAck(completeUntil))
        return true
    }

    private fun handleIncoming() {
        while (!stopped) {
            when (val packet = incoming.tryReceive().getOrNull() ?: return) {
                is NetplayPacket.FrameInput -> storeInputs(packet)
                is NetplayPacket.DesyncCheck -> if (!holdsSeat && packet.frameIndex in acceptedFrames()) {
                    expectedHashes[packet.frameIndex] = packet.stateHash
                }
                is NetplayPacket.SnapshotChunk -> if (expectsState()) snapshotReceiver.onChunk(System.nanoTime(), packet)
                is NetplayPacket.SnapshotRequest -> if (holdsSeat && peerReady && !snapshotSender.isBusy) sendState()
                is NetplayPacket.Ping -> send(NetplayPacket.Pong(packet.timestampNanos))
                is NetplayPacket.Pong -> lastRttNanos = (System.nanoTime() - packet.timestampNanos).coerceAtLeast(0L)
                is SessionControl.SnapshotAck -> snapshotSender.onAck(packet)
                is SessionControl.Seat -> handleSeat(packet)
                is SessionControl.Goodbye -> onSessionEnd(NetplayPeerDriver.REASON_PEER_GOODBYE)
                is SessionControl.Kick -> onSessionEnd("peer_kick")
                is RoomPacket,
                is SessionControl.SpectateOffer,
                is NetplayPacket.InputBundle,
                is NetplayPacket.GuestInput -> Unit
            }
        }
    }

    private fun handleSeat(packet: SessionControl.Seat) {
        when (packet) {
            is SessionControl.SpectateReady -> if (isHost && holdsSeat && !peerLoaded && !snapshotSender.isBusy) {
                if (!peerReady) onSpectatorReady()
                peerReady = true
                sendState()
            }
            is SessionControl.InputAck -> {
                peerLoaded = true
                val stateWasLost = !snapshotSender.isBusy && ticks - stateSentAtTick > STATE_SETTLE_TICKS
                val next = packet.nextFrame.coerceAtMost(producedUntil)
                peerNeeds = if (stateWasLost) next else maxOf(peerNeeds, next)
            }
            is SessionControl.SeatRequest -> if (!isHost && holdsSeat && packet.turn == turn) passRequested = true
            is SessionControl.SeatChange -> {
                if (!holdsSeat && packet.turn == turn + 1 && packet.fromFrame >= currentFrame) {
                    turn = packet.turn
                    takeoverFrame = packet.fromFrame
                    unconfirmedHandover = null
                    needsState = false
                    expectedHashes.clear()
                    peerReady = true
                    peerLoaded = true
                }
                if (packet.turn == turn) send(SessionControl.SeatChangeAck(turn))
            }
            is SessionControl.SeatChangeAck -> if (packet.turn == unconfirmedHandover?.turn) unconfirmedHandover = null
        }
    }

    private fun expectsState(): Boolean {
        val missedButtonsAreGone = playerFrame - completeUntil >= KEPT_FRAMES
        return !holdsSeat && (!loaded || needsState || missedButtonsAreGone)
    }

    private fun acceptedFrames(): LongRange =
        currentFrame until (takeoverFrame ?: (currentFrame + MAX_AHEAD_FRAMES))

    private fun storeInputs(packet: NetplayPacket.FrameInput) {
        if (holdsSeat) return
        if (packet.frameIndex >= producedUntil) peerNeeds = producedUntil
        playerFrame = maxOf(playerFrame, packet.senderFrame)
        val accepted = acceptedFrames()
        for ((frame, bitmask) in packet.redundant + (packet.frameIndex to packet.bitmask)) {
            if (frame in accepted) inputs.putIfAbsent(frame, bitmask)
        }
        advanceComplete()
    }

    private fun advanceComplete() {
        while (completeUntil in inputs) completeUntil++
    }

    private fun stateHash(): Long? =
        runCatching { CRC32().apply { update(retroView.serializeState()) }.value }.getOrNull()

    private fun send(packet: NetplayPacket) {
        scope.launch { runCatching { transport.send(peerAddress, packet) } }
    }

    fun detach() {
        stopped = true
        receiveJob.cancel()
        snapshotSender.clear()
        snapshotReceiver.clear()
    }

    override fun stop() {
        if (stopped) return
        detach()
        scope.launch {
            runCatching { transport.send(peerAddress, SessionControl.Goodbye) }
            runCatching { transport.close() }
        }
    }

    internal companion object {
        private const val TAG = "NetplaySeatDriver"
        private const val FRAME_PERIOD_NANOS = 16_666_667L
        private const val INCOMING_CAPACITY = 1024
        private const val REASON_DIFFERENT = 1
        private const val UPKEEP_TICKS = 6L
        private const val PING_TICKS = 18L
        private const val LOG_TICKS = 60L
        private const val REQUEST_TICKS = 300L
        private const val STATE_SETTLE_TICKS = 60L
        private const val CHECK_FRAMES = 60L
        private const val REPEATED_FRAMES = 28L
        private const val BATCH_FRAMES = 80L
        private const val BUFFERED_FRAMES = 15L
        private const val FAR_BEHIND_FRAMES = 120L
        private const val FAST_STEPS = 4
        private const val HANDOVER_LAG_FRAMES = 90L
        const val KEPT_FRAMES = 900L
        private const val MAX_AHEAD_FRAMES = 2 * KEPT_FRAMES
    }
}
