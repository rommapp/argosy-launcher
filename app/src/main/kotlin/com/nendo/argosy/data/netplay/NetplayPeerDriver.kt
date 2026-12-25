package com.nendo.argosy.data.netplay

import android.util.Log
import com.swordfish.libretrodroid.GLRetroView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.CRC32

class NetplayPeerDriver(
    private val retroView: GLRetroView,
    private val transport: NetplayTransport,
    initialPeerAddress: InetSocketAddress,
    val peerUserId: String,
    private val localPort: Int,
    private val remotePort: Int,
    private val scope: CoroutineScope,
    private val onSessionEnd: (reason: String) -> Unit,
    private val onReady: () -> Unit = {},
    private val inputDelay: Int = DEFAULT_INPUT_DELAY,
    private val rollbackWindow: Int = DEFAULT_ROLLBACK_WINDOW,
    private val desyncCheckInterval: Int = DEFAULT_DESYNC_CHECK_INTERVAL,
    private val libretroOps: LibretroNetplayOps = RealLibretroNetplayOps,
    private val framePeriodNanos: Long = FRAME_PERIOD_NANOS,
    private val awaitsSnapshot: Boolean = false,
    private val onSpectateOffer: () -> Unit = {}
) : NetplayDriver {

    @Volatile private var peerAddress: InetSocketAddress = initialPeerAddress
    @Volatile var currentFrame: Long = 0L
        private set
    @Volatile override var lastRttNanos: Long = 0L
        private set
    @Volatile override var lastIncomingNanos: Long = System.nanoTime()
        private set
    @Volatile private var lastHeartbeatNanos: Long = 0L
    @Volatile private var nextTickTargetNanos: Long = System.nanoTime()
    @Volatile private var stopped = false
    @Volatile private var ready = false

    private val localInputHistory = HashMap<Long, Int>(256)
    private val confirmedRemoteInputs = HashMap<Long, Int>(256)
    private var lastConfirmedRemoteInput: Int = 0
    private var lastConfirmedRemoteFrame: Long = -1L
    private var completeRemoteFrame: Long = inputDelay - 1L
    @Volatile var remotePeerFrame: Long = -1L
        private set

    private class StateEntry(val frame: Long, val state: ByteArray, val predictedRemoteInput: Int)
    private val stateRing = arrayOfNulls<StateEntry>(rollbackWindow)

    private val incomingRing = Channel<NetplayTransport.Incoming>(capacity = 256)

    private val nextSnapshotId = AtomicInteger(1)
    private val snapshotSender = SnapshotSender(::dispatchSend)
    private val snapshotReceiver = SnapshotReceiver(::dispatchSend, ::applySnapshot)
    private var snapshotWaitStartNanos = System.nanoTime()

    private var catchupObservationStartNanos: Long = 0L
    private var catchupObservationGap: Long = 0L
    private var catchupActive = false

    private val receiveJob: Job = scope.launch {
        transport.incomingPackets.collect { incoming ->
            peerAddress = incoming.source
            lastIncomingNanos = System.nanoTime()
            incomingRing.trySend(incoming)
        }
    }

    private val snapshotRetransmitJob: Job = scope.launch(Dispatchers.IO) {
        while (isActive && !stopped) {
            try {
                kotlinx.coroutines.delay(SNAPSHOT_RETRANSMIT_INTERVAL_MS)
                val now = System.nanoTime()
                snapshotSender.retransmit()
                snapshotReceiver.acknowledge(now)
                snapshotReceiver.dropStalled(now)
                requestMissingSnapshot(now)
            } catch (_: Throwable) {
            }
        }
    }

    private var tickCount = 0L
    private var lastTickLogNanos = 0L
    private var rollbackCount = 0L
    private var lastDesyncCheckFrame = -1L

    override fun tick() {
        if (stopped) return
        if (!ready) {
            drainIncoming()
            libretroOps.renderFrameOnly()
            return
        }

        val now = System.nanoTime()
        if (now < nextTickTargetNanos) {
            libretroOps.renderFrameOnly()
            return
        }
        nextTickTargetNanos += framePeriodNanos
        if (nextTickTargetNanos < now - framePeriodNanos) {
            nextTickTargetNanos = now
        }

        tickCount++
        if (now - lastTickLogNanos >= 1_000_000_000L) {
            Log.d(TAG, "ticks/sec=$tickCount frame=$currentFrame rollbacks=$rollbackCount rtt=${lastRttNanos / 1_000_000}ms")
            tickCount = 0
            rollbackCount = 0
            lastTickLogNanos = now
        }

        drainIncoming()

        evaluateCatchup(now)

        if (catchupActive) {
            var extraFrames = 0
            while (extraFrames < MAX_CATCHUP_FRAMES_PER_TICK) {
                drainIncoming()
                if (awaitsRemoteInput()) break
                val gap = remotePeerFrame - currentFrame
                if (gap < CATCHUP_EXIT_THRESHOLD) {
                    exitCatchup()
                    break
                }
                executeFrame()
                extraFrames++
            }
        }

        if (awaitsRemoteInput()) {
            libretroOps.renderFrameOnly()
            resendLatestInput()
            heartbeat()
            return
        }

        executeFrame()
        heartbeat()
    }

    private fun awaitsRemoteInput(): Boolean = currentFrame - completeRemoteFrame > rollbackWindow

    private fun resendLatestInput() {
        val latest = currentFrame - 1 + inputDelay
        sendFrameInput(latest, localInputHistory[latest] ?: return)
    }

    fun setStartFrame(frame: Long) {
        currentFrame = frame
    }

    private fun executeFrame() {
        checkRollback()

        val sampledInput = libretroOps.getInputPortBitmask(0)
        val delayedFrame = currentFrame + inputDelay
        localInputHistory[delayedFrame] = sampledInput
        sendFrameInput(delayedFrame, sampledInput)

        val localInput = localInputHistory[currentFrame] ?: 0
        val remoteInput = resolveRemoteInput(currentFrame)

        saveState(currentFrame, remoteInput)

        libretroOps.setInputPortState(localPort, localInput)
        libretroOps.setInputPortState(remotePort, remoteInput)
        libretroOps.stepForNetplay(retroView)

        currentFrame++

        if (desyncCheckInterval > 0 && currentFrame - lastDesyncCheckFrame >= desyncCheckInterval) {
            sendDesyncCheck()
        }

        trimHistory()
    }

    private fun evaluateCatchup(now: Long) {
        if (remotePeerFrame < 0) return
        val gap = remotePeerFrame - currentFrame
        if (gap < CATCHUP_THRESHOLD) {
            if (catchupActive) exitCatchup()
            catchupObservationStartNanos = 0L
            return
        }
        if (catchupActive) return
        if (catchupObservationStartNanos == 0L) {
            catchupObservationStartNanos = now
            catchupObservationGap = gap
            return
        }
        if (now - catchupObservationStartNanos < CATCHUP_OBSERVATION_NANOS) return
        if (gap >= catchupObservationGap) {
            catchupActive = true
            Log.d(TAG, "catch-up engaged: gap=$gap (was $catchupObservationGap)")
        }
        catchupObservationStartNanos = 0L
    }

    private fun exitCatchup() {
        catchupActive = false
        catchupObservationStartNanos = 0L
        nextTickTargetNanos = System.nanoTime()
        Log.d(TAG, "catch-up exited: frame=$currentFrame remotePeerFrame=$remotePeerFrame")
    }

    suspend fun sendInitialSnapshot(state: ByteArray, frameIndex: Long): Int {
        val snapshotId = 0
        snapshotSender.send(snapshotId, state, frameIndex)
        return snapshotId
    }

    fun resetFrameCounter() {
        currentFrame = 0
        localInputHistory.clear()
        confirmedRemoteInputs.clear()
        lastConfirmedRemoteInput = 0
        lastConfirmedRemoteFrame = -1L
        completeRemoteFrame = inputDelay - 1L
        remotePeerFrame = -1L
        for (i in stateRing.indices) stateRing[i] = null
        catchupActive = false
        catchupObservationStartNanos = 0L
    }

    fun detach() {
        stopped = true
        receiveJob.cancel()
        snapshotRetransmitJob.cancel()
        snapshotSender.clear()
        snapshotReceiver.clear()
    }

    override fun stop() {
        if (stopped) return
        detach()
        scope.launch {
            runCatching { transport.send(peerAddress, NetplayPacket.SessionControl.Goodbye) }
            runCatching { transport.close() }
        }
    }

    private fun sendFrameInput(frame: Long, bitmask: Int) {
        val redundantCount = REDUNDANT_INPUT_COUNT.coerceAtMost((frame - 0).toInt().coerceAtLeast(0))
        val redundant = ArrayList<Pair<Long, Int>>(redundantCount)
        for (i in 1..redundantCount) {
            val priorFrame = frame - i
            val priorBitmask = localInputHistory[priorFrame] ?: continue
            redundant.add(priorFrame to priorBitmask)
        }
        dispatchSend(
            NetplayPacket.FrameInput(
                frameIndex = frame,
                playerPort = localPort,
                bitmask = bitmask,
                senderFrame = currentFrame,
                redundant = redundant
            )
        )
    }

    private fun resolveRemoteInput(frame: Long): Int {
        if (frame < inputDelay) return 0
        val confirmed = confirmedRemoteInputs[frame]
        if (confirmed != null) return confirmed
        return lastConfirmedRemoteInput
    }

    private fun saveState(frame: Long, predictedRemoteInput: Int) {
        val state = try {
            retroView.serializeState()
        } catch (t: Throwable) {
            Log.w(TAG, "serializeState failed for frame $frame: ${t.message}")
            return
        }
        stateRing[frame.mod(rollbackWindow)] = StateEntry(frame, state, predictedRemoteInput)
    }

    private fun findStateEntry(frame: Long): StateEntry? =
        stateRing[frame.mod(rollbackWindow)]?.takeIf { it.frame == frame }

    private fun checkRollback() {
        var earliestMispredictedFrame = Long.MAX_VALUE

        for (entry in stateRing) {
            if (entry == null) continue
            if (entry.frame >= currentFrame) continue
            val confirmed = confirmedRemoteInputs[entry.frame] ?: continue
            if (confirmed != entry.predictedRemoteInput && entry.frame < earliestMispredictedFrame) {
                earliestMispredictedFrame = entry.frame
            }
        }

        if (earliestMispredictedFrame == Long.MAX_VALUE) return

        val entry = findStateEntry(earliestMispredictedFrame) ?: return

        rollbackCount++
        Log.d(TAG, "rollback from frame $earliestMispredictedFrame to ${currentFrame - 1}")

        try {
            retroView.unserializeState(entry.state)
        } catch (t: Throwable) {
            Log.w(TAG, "rollback unserializeState failed: ${t.message}")
            return
        }

        val savedCurrent = currentFrame
        var replayFrame = earliestMispredictedFrame

        while (replayFrame < savedCurrent) {
            val localInput = localInputHistory[replayFrame] ?: 0
            val remoteInput = resolveRemoteInput(replayFrame)

            saveState(replayFrame, remoteInput)

            libretroOps.setInputPortState(localPort, localInput)
            libretroOps.setInputPortState(remotePort, remoteInput)
            libretroOps.stepForNetplay(retroView)

            replayFrame++
        }

        currentFrame = savedCurrent
    }

    private fun sendDesyncCheck() {
        val state = try {
            retroView.serializeState()
        } catch (_: Throwable) {
            return
        }
        val crc = CRC32()
        crc.update(state)
        lastDesyncCheckFrame = currentFrame
        dispatchSend(NetplayPacket.DesyncCheck(frameIndex = currentFrame, stateHash = crc.value))
    }

    private fun trimHistory() {
        val oldestNeeded = (currentFrame - rollbackWindow - inputDelay - REDUNDANT_INPUT_COUNT).coerceAtLeast(0L)
        localInputHistory.keys.removeAll { it < oldestNeeded }
        confirmedRemoteInputs.keys.removeAll { it < oldestNeeded }
    }

    private fun heartbeat() {
        val nowNanos = System.nanoTime()
        if (nowNanos - lastHeartbeatNanos >= HEARTBEAT_INTERVAL_NANOS) {
            lastHeartbeatNanos = nowNanos
            dispatchSend(NetplayPacket.Ping(nowNanos))
        }
    }

    private fun drainIncoming() {
        while (true) {
            val incoming = incomingRing.tryReceive().getOrNull() ?: break
            when (val packet = incoming.packet) {
                is NetplayPacket.FrameInput -> handleFrameInput(packet)
                is NetplayPacket.DesyncCheck -> handleDesyncCheck(packet)
                is NetplayPacket.SnapshotRequest -> handleSnapshotRequest(packet)
                is NetplayPacket.SnapshotChunk -> handleSnapshotChunk(packet)
                is NetplayPacket.Ping -> dispatchSend(NetplayPacket.Pong(packet.timestampNanos))
                is NetplayPacket.Pong -> {
                    val rtt = System.nanoTime() - packet.timestampNanos
                    if (rtt > 0) lastRttNanos = rtt
                }
                is NetplayPacket.SessionControl.Goodbye -> {
                    onSessionEnd(REASON_PEER_GOODBYE)
                    return
                }
                is NetplayPacket.SessionControl.Kick -> {
                    onSessionEnd("peer_kick")
                    return
                }
                is NetplayPacket.SessionControl.SnapshotAck -> snapshotSender.onAck(packet)
                is NetplayPacket.SessionControl.SpectateOffer -> {
                    if (awaitsSnapshot && !ready) onSpectateOffer()
                }
                is RoomPacket,
                is NetplayPacket.SessionControl.Seat,
                is NetplayPacket.InputBundle,
                is NetplayPacket.GuestInput -> { }
            }
        }
    }

    private fun handleFrameInput(packet: NetplayPacket.FrameInput) {
        if (packet.senderFrame > remotePeerFrame) {
            remotePeerFrame = packet.senderFrame
        }
        if (!ready && remotePeerFrame >= 0) {
            ready = true
            nextTickTargetNanos = System.nanoTime()
            currentFrame = 0
            Log.d(TAG, "ready: peer is at frame ${remotePeerFrame}, starting from 0")
            onReady()
        }
        storeConfirmedRemoteInput(packet.frameIndex, packet.bitmask)
        for ((frame, bitmask) in packet.redundant) {
            storeConfirmedRemoteInput(frame, bitmask)
        }
        if (awaitsRemoteInput()) skipUnrecoverableInputs(packet)
    }

    private fun skipUnrecoverableInputs(packet: NetplayPacket.FrameInput) {
        val oldestOffered = packet.redundant.minOfOrNull { it.first } ?: packet.frameIndex
        if (oldestOffered <= completeRemoteFrame + 1) return
        Log.w(TAG, "peer no longer repeats frames ${completeRemoteFrame + 1}..${oldestOffered - 1}, keeping the guess")
        for (frame in completeRemoteFrame + 1 until oldestOffered) {
            storeConfirmedRemoteInput(frame, findStateEntry(frame)?.predictedRemoteInput ?: lastConfirmedRemoteInput)
        }
    }

    internal fun storeConfirmedRemoteInput(frame: Long, bitmask: Int) {
        val cur = currentFrame
        val minAcceptable = cur - rollbackWindow - REDUNDANT_INPUT_COUNT - NetplaySecurityBounds.MAX_FRAME_LOOKBACK_EXTRA
        val maxAcceptable = cur + NetplaySecurityBounds.MAX_FRAME_LOOKAHEAD
        if (frame < minAcceptable || frame > maxAcceptable) return
        if (confirmedRemoteInputs.size >= NetplaySecurityBounds.MAX_INPUT_MAP_ENTRIES) return
        if (confirmedRemoteInputs.containsKey(frame)) return
        confirmedRemoteInputs[frame] = bitmask
        while (confirmedRemoteInputs.containsKey(completeRemoteFrame + 1)) completeRemoteFrame++
        if (frame > lastConfirmedRemoteFrame) {
            lastConfirmedRemoteFrame = frame
            lastConfirmedRemoteInput = bitmask
        }
    }

    internal fun confirmedRemoteInputSizeForTest(): Int = confirmedRemoteInputs.size

    internal fun lastConfirmedRemoteFrameForTest(): Long = lastConfirmedRemoteFrame

    internal fun setCurrentFrameForTest(frame: Long) {
        currentFrame = frame
    }

    internal fun fillConfirmedRemoteInputsForTest(count: Int) {
        repeat(count) { i ->
            confirmedRemoteInputs[(-100_000L - i)] = 0
        }
    }

    internal fun setCatchupObservationStartNanosForTest(value: Long) {
        catchupObservationStartNanos = value
    }

    internal fun reassemblySizeForTest(): Int = snapshotReceiver.sizeForTest()

    internal fun reassemblyContainsForTest(snapshotId: Int): Boolean = snapshotReceiver.containsForTest(snapshotId)

    internal fun injectReassemblyBufferForTest(snapshotId: Int, total: Int, createdNanos: Long) =
        snapshotReceiver.injectForTest(snapshotId, total, createdNanos)

    private fun handleDesyncCheck(packet: NetplayPacket.DesyncCheck) {
        val entry = findStateEntry(packet.frameIndex) ?: return
        val crc = CRC32()
        crc.update(entry.state)
        if (crc.value != packet.stateHash) {
            Log.w(TAG, "DESYNC detected at frame ${packet.frameIndex}: local=${crc.value} remote=${packet.stateHash}")
        }
    }

    private fun handleSnapshotRequest(packet: NetplayPacket.SnapshotRequest) {
        Log.d(TAG, "received SnapshotRequest reason=${packet.reasonCode}")
        if (packet.reasonCode == REASON_INITIAL && (ready || snapshotSender.isBusy)) return
        val snapshotFrame = currentFrame
        scope.launch {
            try {
                val state = retroView.serializeState()
                val snapshotId = nextSnapshotId.getAndIncrement()
                snapshotSender.send(snapshotId, state, snapshotFrame)
            } catch (t: Throwable) {
                Log.w(TAG, "serializeState failed: ${t.message}")
            }
        }
    }

    private fun handleSnapshotChunk(chunk: NetplayPacket.SnapshotChunk) {
        handleSnapshotChunkAt(System.nanoTime(), chunk)
    }

    internal fun handleSnapshotChunkAt(nowNanos: Long, chunk: NetplayPacket.SnapshotChunk) {
        if (awaitsSnapshot && ready) return
        snapshotReceiver.onChunk(nowNanos, chunk)
    }

    private fun applySnapshot(snapshotId: Int, bytes: ByteArray, snapshotFrame: Long): Boolean {
        Log.d(TAG, "applySnapshot: id=$snapshotId frame=$snapshotFrame size=${bytes.size}")
        try {
            val ok = retroView.unserializeState(bytes)
            if (!ok) {
                Log.w(TAG, "unserializeState returned false for snapshot $snapshotId")
                return false
            }
        } catch (t: Throwable) {
            Log.w(TAG, "unserializeState threw: ${t.message}")
            return false
        }
        currentFrame = 0
        localInputHistory.clear()
        confirmedRemoteInputs.clear()
        lastConfirmedRemoteInput = 0
        lastConfirmedRemoteFrame = -1L
        completeRemoteFrame = inputDelay - 1L
        for (i in stateRing.indices) stateRing[i] = null
        nextTickTargetNanos = System.nanoTime()
        val wasReady = ready
        ready = true
        catchupActive = false
        catchupObservationStartNanos = 0L
        if (!wasReady) onReady()
        return true
    }

    internal fun requestMissingSnapshot(nowNanos: Long) {
        if (!awaitsSnapshot || ready) return
        if (snapshotReceiver.isReceiving) {
            snapshotWaitStartNanos = nowNanos
            return
        }
        if (nowNanos - snapshotWaitStartNanos < SNAPSHOT_REQUEST_INTERVAL_NANOS) return
        snapshotWaitStartNanos = nowNanos
        Log.d(TAG, "no snapshot from the host yet, asking for it")
        dispatchSend(NetplayPacket.SnapshotRequest(reasonCode = REASON_INITIAL))
    }

    private fun dispatchSend(packet: NetplayPacket) {
        scope.launch {
            runCatching { transport.send(peerAddress, packet) }
        }
    }

    companion object {
        private const val TAG = "NetplayPeerDriver"
        const val REASON_PEER_GOODBYE = "peer_goodbye"
        const val DEFAULT_INPUT_DELAY = 2
        const val DEFAULT_ROLLBACK_WINDOW = 12
        const val DEFAULT_DESYNC_CHECK_INTERVAL = 60
        internal const val REDUNDANT_INPUT_COUNT = 2 * (DEFAULT_ROLLBACK_WINDOW + DEFAULT_INPUT_DELAY)
        private const val HEARTBEAT_INTERVAL_NANOS = 250_000_000L
        private const val SNAPSHOT_RETRANSMIT_INTERVAL_MS = 100L
        internal const val REASON_INITIAL = 2
        internal const val SNAPSHOT_REQUEST_INTERVAL_NANOS = 1_000_000_000L
        private const val FRAME_PERIOD_NANOS = 16_666_667L
        private const val CATCHUP_THRESHOLD = 3L
        private const val CATCHUP_EXIT_THRESHOLD = 1L
        private const val CATCHUP_OBSERVATION_NANOS = 500_000_000L
        private const val MAX_CATCHUP_FRAMES_PER_TICK = 5
    }
}
