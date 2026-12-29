package com.nendo.argosy.data.netplay

import android.util.Log
import com.nendo.argosy.data.social.ArgosSocialService
import com.nendo.argosy.data.social.ArgosSocialService.IncomingMessage
import com.nendo.argosy.data.social.NetplayCandidate
import com.nendo.argosy.data.social.NetplayCandidatesPayload
import com.nendo.argosy.data.social.NetplayHandshakeResultPayload
import com.nendo.argosy.data.social.NetplayHandshakeTelemetryPayload
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.sqrt
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class NetplayHandshake(
    private val candidateGatherer: CandidateGatherer,
    private val socialService: ArgosSocialService
) {

    enum class Role { Host, Guest }

    data class HandshakeArgs(
        val sessionId: String,
        val sessionKey: ByteArray,
        val role: Role,
        val peerUserId: String,
        val localSocket: DatagramSocket,
        val peerCandidatesChannel: Channel<IncomingMessage.NetplayPeerCandidates>,
        val punchStartChannel: Channel<IncomingMessage.NetplayPunchStart>,
        val scope: CoroutineScope,
        val signals: Signals? = null,
        val policy: Policy = Policy()
    )

    /**
     * Where the handshake sends its candidates and its result.
     */
    interface Signals {
        fun sendCandidates(candidates: List<NetplayCandidate>)
        fun report(result: NetplayHandshakeResultPayload)
    }

    data class Policy(
        val peerTimeout: Duration = PEER_CANDIDATES_TIMEOUT,
        val punches: Int = 1,
        val takesAnyQuality: Boolean = false
    )

    private inner class SessionSignals(private val sessionId: String) : Signals {
        override fun sendCandidates(candidates: List<NetplayCandidate>) {
            socialService.sendNetplayCandidates(NetplayCandidatesPayload(sessionId = sessionId, candidates = candidates))
        }

        override fun report(result: NetplayHandshakeResultPayload) {
            socialService.sendNetplayHandshakeResult(result)
        }
    }

    sealed class HandshakeResult {
        data class Success(
            val latchedCandidate: NetplayCandidate,
            val transport: NetplayTransport,
            val peerAddress: InetSocketAddress,
            val measuredRttMs: Int,
            val measuredJitterMs: Int
        ) : HandshakeResult()

        data class QualityWarning(
            val latchedCandidate: NetplayCandidate,
            val transport: NetplayTransport,
            val peerAddress: InetSocketAddress,
            val measuredRttMs: Int,
            val measuredJitterMs: Int,
            val ratingLabel: String
        ) : HandshakeResult()

        data class Failure(val reason: String) : HandshakeResult()
    }

    suspend fun performHandshake(
        args: HandshakeArgs,
        onRttBurstStarted: (() -> Unit)? = null
    ): HandshakeResult {
        Log.d(TAG, "handshake: starting as ${args.role} for session ${args.sessionId}")
        val signals = args.signals ?: SessionSignals(args.sessionId)
        fun reportFailure(sessionId: String, reason: String) =
            signals.report(NetplayHandshakeResultPayload(sessionId = sessionId, success = false, reason = reason))
        val localCandidates = try {
            candidateGatherer.gatherCandidates(args.localSocket)
        } catch (_: Throwable) {
            emptyList()
        }
        Log.d(TAG, "handshake: gathered ${localCandidates.size} local candidates")
        if (localCandidates.isEmpty()) {
            reportFailure(args.sessionId, "no_candidates")
            sendTelemetry(TelemetryOutcome.HANDSHAKE_TIMEOUT)
            return HandshakeResult.Failure("no_candidates")
        }

        signals.sendCandidates(localCandidates)

        val peerMessage = withTimeoutOrNull(args.policy.peerTimeout) {
            args.peerCandidatesChannel.receive()
        } ?: run {
            reportFailure(args.sessionId, "peer_candidates_timeout")
            sendTelemetry(TelemetryOutcome.HANDSHAKE_TIMEOUT)
            return HandshakeResult.Failure("peer_candidates_timeout")
        }
        val peerCandidates = peerMessage.payload.candidates
        Log.d(TAG, "handshake: received ${peerCandidates.size} peer candidates")
        if (peerCandidates.isEmpty()) {
            reportFailure(args.sessionId, "peer_candidates_timeout")
            sendTelemetry(TelemetryOutcome.HANDSHAKE_TIMEOUT)
            return HandshakeResult.Failure("peer_candidates_timeout")
        }

        val punchStart = withTimeoutOrNull(PUNCH_START_TIMEOUT) {
            args.punchStartChannel.receive()
        } ?: run {
            reportFailure(args.sessionId, "punch_start_timeout")
            sendTelemetry(TelemetryOutcome.HANDSHAKE_TIMEOUT)
            return HandshakeResult.Failure("punch_start_timeout")
        }

        Log.d(TAG, "handshake: received punch_start, startAt=${punchStart.payload.startAtUnixMs}")
        val clockSkewMs = punchStart.payload.serverNowUnixMs - System.currentTimeMillis()
        val localStartMs = punchStart.payload.startAtUnixMs - clockSkewMs
        val sleepMs = (localStartMs - System.currentTimeMillis()).coerceAtLeast(0L)
        if (sleepMs > 0) delay(sleepMs.milliseconds)

        args.localSocket.soTimeout = 0
        val crypto = PacketCrypto.fromMasterKey(args.sessionKey)
        val localDirection = when (args.role) {
            Role.Host -> PacketCrypto.Direction.HostToGuest
            Role.Guest -> PacketCrypto.Direction.GuestToHost
        }
        val transport = NetplayTransport(
            crypto = crypto,
            socket = args.localSocket,
            localDirection = localDirection,
            scope = args.scope
        )

        val latched = (1..args.policy.punches).firstNotNullOfOrNull { simultaneousPunch(transport, peerCandidates) }
        if (latched == null) {
            transport.close()
            reportFailure(args.sessionId, "candidate_pair_failed")
            sendTelemetry(TelemetryOutcome.CANDIDATE_PAIR_FAILED)
            return HandshakeResult.Failure("candidate_pair_failed")
        }

        val (latchedCandidate, peerAddress) = latched
        Log.d(TAG, "handshake: punch succeeded via ${latchedCandidate.type}, starting RTT burst to $peerAddress")
        onRttBurstStarted?.invoke()
        val burst = runRttBurst(transport, peerAddress)
        if (burst == null) {
            Log.w(TAG, "handshake: RTT burst failed (insufficient samples)")
            transport.close()
            reportFailure(args.sessionId, "candidate_pair_failed")
            sendTelemetry(TelemetryOutcome.CANDIDATE_PAIR_FAILED, latchedCandidate = latchedCandidate.type)
            return HandshakeResult.Failure("candidate_pair_failed")
        }

        val (medianRttMs, jitterMs) = burst
        Log.d(TAG, "handshake: RTT burst complete, median=${medianRttMs}ms jitter=${jitterMs}ms")
        val isTooSlow = medianRttMs > QUALITY_MAX_RTT_MS || jitterMs > QUALITY_MAX_JITTER_MS
        if (isTooSlow && !args.policy.takesAnyQuality) {
            transport.close()
            signals.report(
                NetplayHandshakeResultPayload(
                    sessionId = args.sessionId,
                    success = false,
                    measuredRttMs = medianRttMs,
                    measuredJitterMs = jitterMs,
                    latchedCandidate = latchedCandidate.type,
                    reason = "quality_rejected"
                )
            )
            sendTelemetry(
                outcome = TelemetryOutcome.QUALITY_REJECTED,
                latchedCandidate = latchedCandidate.type,
                rttMs = medianRttMs,
                jitterMs = jitterMs
            )
            return HandshakeResult.Failure("quality_rejected")
        }

        if (medianRttMs > QUALITY_WARN_RTT_MS) {
            val warnPingResponder = args.scope.launch {
                transport.incomingPackets
                    .filter { it.source.address == peerAddress.address && it.source.port == peerAddress.port }
                    .collect { incoming ->
                        if (incoming.packet is NetplayPacket.Ping) {
                            runCatching { transport.send(peerAddress, NetplayPacket.Pong(incoming.packet.timestampNanos)) }
                        }
                    }
            }
            args.scope.launch { delay(RTT_BURST_TIMEOUT); warnPingResponder.cancel() }

            signals.report(
                NetplayHandshakeResultPayload(
                    sessionId = args.sessionId,
                    success = true,
                    measuredRttMs = medianRttMs,
                    measuredJitterMs = jitterMs,
                    latchedCandidate = latchedCandidate.type
                )
            )
            sendTelemetry(
                outcome = TelemetryOutcome.QUALITY_WARN,
                latchedCandidate = latchedCandidate.type,
                rttMs = medianRttMs,
                jitterMs = jitterMs
            )
            return HandshakeResult.QualityWarning(
                latchedCandidate = latchedCandidate,
                transport = transport,
                peerAddress = peerAddress,
                measuredRttMs = medianRttMs,
                measuredJitterMs = jitterMs,
                ratingLabel = "Bad"
            )
        }

        val pingResponderJob = args.scope.launch {
            transport.incomingPackets
                .filter { it.source.address == peerAddress.address && it.source.port == peerAddress.port }
                .collect { incoming ->
                    if (incoming.packet is NetplayPacket.Ping) {
                        runCatching { transport.send(peerAddress, NetplayPacket.Pong(incoming.packet.timestampNanos)) }
                    }
                }
        }
        args.scope.launch {
            delay(RTT_BURST_TIMEOUT)
            pingResponderJob.cancel()
        }

        signals.report(
            NetplayHandshakeResultPayload(
                sessionId = args.sessionId,
                success = true,
                measuredRttMs = medianRttMs,
                measuredJitterMs = jitterMs,
                latchedCandidate = latchedCandidate.type
            )
        )
        sendTelemetry(
            outcome = TelemetryOutcome.SUCCESS,
            latchedCandidate = latchedCandidate.type,
            rttMs = medianRttMs,
            jitterMs = jitterMs
        )

        return HandshakeResult.Success(
            latchedCandidate = latchedCandidate,
            transport = transport,
            peerAddress = peerAddress,
            measuredRttMs = medianRttMs,
            measuredJitterMs = jitterMs
        )
    }

    internal enum class TelemetryOutcome(val wire: String) {
        SUCCESS("success"),
        QUALITY_WARN("quality_warn"),
        QUALITY_REJECTED("quality_rejected"),
        CANDIDATE_PAIR_FAILED("candidate_pair_failed"),
        HANDSHAKE_TIMEOUT("handshake_timeout")
    }

    private fun sendTelemetry(
        outcome: TelemetryOutcome,
        latchedCandidate: String? = null,
        rttMs: Int? = null,
        jitterMs: Int? = null
    ) {
        runCatching {
            socialService.sendNetplayHandshakeTelemetry(
                NetplayHandshakeTelemetryPayload(
                    outcome = outcome.wire,
                    latchedCandidate = latchedCandidate,
                    measuredRttMs = rttMs,
                    measuredJitterMs = jitterMs
                )
            )
        }
    }

    private suspend fun simultaneousPunch(
        transport: NetplayTransport,
        peerCandidates: List<NetplayCandidate>
    ): Pair<NetplayCandidate, InetSocketAddress>? = coroutineScope {
        Log.d(TAG, "simultaneousPunch: ${peerCandidates.size} peer candidates")
        val resolved = peerCandidates.mapNotNull { cand ->
            try {
                val addr = withContext(Dispatchers.IO) { InetAddress.getByName(cand.address) }
                Log.d(TAG, "resolved candidate: ${cand.type} ${cand.address}:${cand.port} -> ${addr.hostAddress}:${cand.port}")
                cand to InetSocketAddress(addr, cand.port)
            } catch (t: Throwable) {
                Log.w(TAG, "failed to resolve candidate ${cand.address}: ${t.message}")
                null
            }
        }
        if (resolved.isEmpty()) { Log.w(TAG, "no resolved candidates"); return@coroutineScope null }

        val reached = Channel<Pair<NetplayCandidate, InetSocketAddress>>(capacity = Channel.BUFFERED)
        val unannounced = UnannouncedAddresses()
        val collectorJob = launch {
            transport.incomingPackets.collect { (source, packet) ->
                val announced = resolved.firstOrNull { (_, addr) -> addr == source }
                when {
                    announced != null -> reached.trySend(announced)
                    unannounced.isProvenBy(source, packet) -> reached.trySend(seenFrom(source) to source)
                    else -> unannounced.replyTo(source, packet)?.let { runCatching { transport.send(source, it) } }
                }
            }
        }

        delay(10)

        val senderJob = launch(Dispatchers.IO) {
            repeat(PUNCH_ROUNDS) { round ->
                for ((cand, addr) in resolved) {
                    runCatching {
                        transport.send(addr, NetplayPacket.Ping(System.nanoTime()))
                        if (round == 0) Log.d(TAG, "punch send #$round to ${cand.type} ${addr.address.hostAddress}:${addr.port}")
                    }.onFailure { Log.w(TAG, "punch send failed to ${addr}: ${it.message}") }
                }
                delay(PUNCH_INTERVAL)
            }
            Log.d(TAG, "punch sender done after $PUNCH_ROUNDS rounds")
        }

        val latched = withTimeoutOrNull(PUNCH_RESPONSE_TIMEOUT) {
            reached.receive()
        }
        senderJob.cancel()
        collectorJob.cancel()

        Log.d(TAG, "punch result: ${if (latched != null) "latched from ${latched.second}" else "TIMEOUT - no response"}")
        latched
    }

    private fun seenFrom(source: InetSocketAddress) =
        NetplayCandidate(type = CANDIDATE_SEEN_FROM_OUTSIDE, address = source.address.hostAddress.orEmpty(), port = source.port)

    private suspend fun runRttBurst(
        transport: NetplayTransport,
        peer: InetSocketAddress
    ): Pair<Int, Int>? = coroutineScope {
        val pongChannel = Channel<Pair<Long, Long>>(capacity = Channel.BUFFERED)
        val unanswered = ConcurrentHashMap.newKeySet<Long>()
        val collectorJob = launch {
            transport.incomingPackets
                .filter { it.source.address == peer.address && it.source.port == peer.port }
                .collect { incoming ->
                    when (incoming.packet) {
                        is NetplayPacket.Pong -> {
                            val pong = incoming.packet
                            if (unanswered.remove(pong.timestampNanos)) pongChannel.trySend(pong.timestampNanos to System.nanoTime())
                        }
                        is NetplayPacket.Ping -> {
                            runCatching { transport.send(peer, NetplayPacket.Pong(incoming.packet.timestampNanos)) }
                        }
                        else -> {}
                    }
                }
        }

        delay(10)

        val senderJob = launch(Dispatchers.IO) {
            repeat(RTT_BURST_COUNT) {
                val sentAt = System.nanoTime().also(unanswered::add)
                runCatching { transport.send(peer, NetplayPacket.Ping(sentAt)) }
                delay(RTT_BURST_INTERVAL)
            }
        }

        val samples = mutableListOf<Long>()
        withTimeoutOrNull(RTT_SAMPLES_TIMEOUT) {
            while (samples.size < RTT_BURST_COUNT) {
                val (sentAt, receivedAt) = pongChannel.receive()
                val rttNanos = receivedAt - sentAt
                if (rttNanos > 0) samples.add(rttNanos / 1_000_000L)
            }
        }

        senderJob.cancel()
        collectorJob.cancel()

        Log.d(TAG, "rttBurst: collected ${samples.size}/$RTT_BURST_COUNT samples (need $RTT_MIN_SAMPLES)")
        if (samples.size < RTT_MIN_SAMPLES) return@coroutineScope null

        val sorted = samples.sorted()
        val median = sorted[sorted.size / 2]
        val mean = sorted.average()
        val variance = sorted.sumOf { (it - mean) * (it - mean) } / sorted.size
        val stdev = sqrt(variance)
        median.toInt() to stdev.toInt()
    }

    companion object {
        private const val TAG = "NetplayHandshake"
        private const val CANDIDATE_SEEN_FROM_OUTSIDE = "stun"
        private val PEER_CANDIDATES_TIMEOUT = 10.seconds
        private val PUNCH_START_TIMEOUT = 10.seconds
        private val PUNCH_RESPONSE_TIMEOUT = 3.seconds
        private val PUNCH_INTERVAL = 100.milliseconds
        private const val PUNCH_ROUNDS = 20

        private val RTT_BURST_INTERVAL = 50.milliseconds
        private val RTT_BURST_TIMEOUT = 3.seconds
        private val RTT_SAMPLES_TIMEOUT = 1500.milliseconds
        private const val RTT_BURST_COUNT = 20
        private const val RTT_MIN_SAMPLES = 5

        private const val QUALITY_WARN_RTT_MS = 200
        private const val QUALITY_MAX_RTT_MS = 300
        private const val QUALITY_MAX_JITTER_MS = 50
    }
}
