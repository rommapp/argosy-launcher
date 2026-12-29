package com.nendo.argosy.data.netplay

import com.nendo.argosy.data.social.ArgosSocialService.IncomingMessage
import com.nendo.argosy.data.social.NetplayCandidate
import com.nendo.argosy.data.social.NetplayHandshakeResultPayload
import com.nendo.argosy.data.social.NetplayPeerCandidatesPayload
import com.nendo.argosy.data.social.NetplayPunchStartPayload
import com.nendo.argosy.data.social.NetplayRole
import com.nendo.argosy.data.social.NetplayRoomConnection
import com.nendo.argosy.data.social.NetplayRoomState
import com.nendo.argosy.util.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.DatagramSocket
import java.util.Base64
import kotlin.time.Duration.Companion.seconds

class RoomConnected(val link: RoomLink, val measured: NetplayMeasuredLink)

/**
 * Brings up one direct connection of a room. Null when it couldn't.
 */
fun interface RoomConnector {
    suspend fun connect(call: RoomCall): RoomConnected?
}

class RoomCall(
    val attempt: NetplayRoomAttempt,
    val userId: String,
    val key: String,
    val isFirst: Boolean,
    val takesAnyQuality: Boolean
) {
    val peerCandidates = Channel<IncomingMessage.NetplayPeerCandidates>(Channel.BUFFERED)
    val punchStart = Channel<IncomingMessage.NetplayPunchStart>(Channel.BUFFERED)
}

class HandshakeRoomConnector(
    private val handshake: NetplayHandshake,
    private val messages: NetplayRoomLink,
    private val scope: CoroutineScope
) : RoomConnector {

    override suspend fun connect(call: RoomCall): RoomConnected? {
        val socket = runCatching { withContext(Dispatchers.IO) { DatagramSocket(0) } }.getOrNull() ?: return null
        var connected: RoomConnected? = null
        try {
            connected = connectedOf(call, handshake.performHandshake(argsOf(call, socket)))
        } finally {
            if (connected == null) runCatching { socket.close() }
        }
        return connected
    }

    private fun argsOf(call: RoomCall, socket: DatagramSocket) = NetplayHandshake.HandshakeArgs(
        sessionId = call.attempt.sessionId,
        sessionKey = Base64.getDecoder().decode(call.key),
        role = if (call.isFirst) NetplayHandshake.Role.Host else NetplayHandshake.Role.Guest,
        peerUserId = call.userId,
        localSocket = socket,
        peerCandidatesChannel = call.peerCandidates,
        punchStartChannel = call.punchStart,
        scope = scope,
        signals = object : NetplayHandshake.Signals {
            override fun sendCandidates(candidates: List<NetplayCandidate>) {
                messages.sendCandidates(call.attempt, candidates)
            }

            override fun report(result: NetplayHandshakeResultPayload) = Unit
        },
        policy = NetplayHandshake.Policy(PEER_TIMEOUT, PUNCHES, call.takesAnyQuality)
    )

    private fun connectedOf(call: RoomCall, result: NetplayHandshake.HandshakeResult): RoomConnected? = when (result) {
        is NetplayHandshake.HandshakeResult.Success -> RoomConnected(
            TransportRoomLink(call.userId, result.transport, result.peerAddress),
            NetplayMeasuredLink(result.measuredRttMs, result.measuredJitterMs, result.latchedCandidate.type)
        )
        is NetplayHandshake.HandshakeResult.QualityWarning -> RoomConnected(
            TransportRoomLink(call.userId, result.transport, result.peerAddress),
            NetplayMeasuredLink(result.measuredRttMs, result.measuredJitterMs, result.latchedCandidate.type)
        )
        is NetplayHandshake.HandshakeResult.Failure -> null
    }

    private companion object {
        val PEER_TIMEOUT = 60.seconds
        const val PUNCHES = 3
    }
}

/**
 * Keeps this device's direct connections the same as the list in the latest room state. Called
 * on one thread at a time. [canPlayersWait] is for games that wait for a slow connection, so a
 * poor one is good enough between players too.
 */
class NetplayRoomConnections(
    private val messages: NetplayRoomLink,
    private val connector: RoomConnector,
    private val selfId: String,
    private val scope: CoroutineScope,
    private val canPlayersWait: Boolean = false
) {
    class Ready(val connectionId: String, val userId: String, val connected: RoomConnected)

    private class Attempt(var call: RoomCall) {
        var job: Job? = null
        var connected: RoomConnected? = null
        var isTaken = false
        var hasReported = false
    }

    private val attempts = LinkedHashMap<String, Attempt>()
    private val early = ArrayDeque<Pair<NetplayRoomAttempt, Any>>()

    /**
     * Brings the connections in line with [room] and returns those that work on both ends.
     */
    fun follow(room: NetplayRoomState): List<Ready> {
        val listed = room.connections.associateBy { it.connectionId }
        (attempts.keys - listed.keys).forEach(::end)
        return listed.values.mapNotNull { entry ->
            val known = attempts[entry.connectionId]
            when {
                !entry.isConnected -> {
                    if (known == null || known.call.attempt.attempt < entry.attempt) begin(room, entry, known)
                    null
                }
                known?.connected != null -> Ready(entry.connectionId, entry.userId, known.connected!!)
                else -> {
                    if (known?.hasReported != true) {
                        messages.reportBroken(NetplayRoomAttempt(room.sessionId, entry.connectionId, entry.attempt))
                        known?.hasReported = true
                    }
                    null
                }
            }
        }
    }

    private fun begin(room: NetplayRoomState, entry: NetplayRoomConnection, known: Attempt?) {
        val id = NetplayRoomAttempt(room.sessionId, entry.connectionId, entry.attempt)
        val key = entry.key ?: return
        val takesAnyQuality = canPlayersWait || listOf(selfId, entry.userId).any { room.participant(it)?.role != NetplayRole.PLAYER }
        val call = RoomCall(id, entry.userId, key, isFirst = selfId < entry.userId, takesAnyQuality)
        if (known?.connected != null) {
            known.call = call
            messages.reportConnected(id, known.connected!!.measured)
            return
        }
        known?.job?.cancel()
        val attempt = Attempt(call)
        attempts[entry.connectionId] = attempt
        early.filter { it.first == id }.forEach { deliver(call, it.second) }
        early.removeAll { it.first == id }
        attempt.job = scope.launch {
            Logger.info(TAG, "connecting ${entry.connectionId} attempt ${entry.attempt}")
            val connected = connector.connect(call)
            if (attempts[entry.connectionId] !== attempt) {
                connected?.link?.close()
                return@launch
            }
            attempt.connected = connected
            if (connected != null) {
                messages.reportConnected(attempt.call.attempt, connected.measured)
            } else {
                messages.reportBroken(attempt.call.attempt)
                attempt.hasReported = true
            }
            Logger.info(TAG, "connection ${entry.connectionId} up=${connected != null}")
        }
    }

    fun onCandidates(event: NetplayRoomEvent.PeerCandidates) = receive(
        event.attempt,
        IncomingMessage.NetplayPeerCandidates(
            NetplayPeerCandidatesPayload(event.attempt.sessionId, peerUserId = "", candidates = event.candidates)
        )
    )

    fun onPunchStart(event: NetplayRoomEvent.PunchStart) = receive(
        event.attempt,
        IncomingMessage.NetplayPunchStart(
            NetplayPunchStartPayload(event.attempt.sessionId, event.startAtMs, event.serverNowMs)
        )
    )

    private fun receive(id: NetplayRoomAttempt, message: Any) {
        val call = attempts[id.connectionId]?.call
        if (call?.attempt == id) {
            deliver(call, message)
        } else {
            early += id to message
            if (early.size > MAX_EARLY) early.removeFirst()
        }
    }

    private fun deliver(call: RoomCall, message: Any) {
        when (message) {
            is IncomingMessage.NetplayPeerCandidates -> call.peerCandidates.trySend(message)
            is IncomingMessage.NetplayPunchStart -> call.punchStart.trySend(message)
        }
    }

    /**
     * Hands the connection's link over, so its new owner closes it.
     */
    fun take(ready: Ready): RoomLink {
        attempts[ready.connectionId]?.isTaken = true
        return ready.connected.link
    }

    fun reportBroken(userId: String) {
        val attempt = attempts.values.firstOrNull { it.call.userId == userId && it.isTaken } ?: return
        attempt.connected = null
        attempt.hasReported = true
        messages.reportBroken(attempt.call.attempt)
    }

    fun reportNotChosen(connectionId: String) {
        attempts[connectionId]?.let { messages.reportNotChosen(it.call.attempt) }
    }

    private fun end(connectionId: String) {
        val attempt = attempts.remove(connectionId) ?: return
        attempt.job?.cancel()
        if (!attempt.isTaken) attempt.connected?.link?.close()
    }

    fun endAll() {
        attempts.keys.toList().forEach(::end)
        early.clear()
    }

    private companion object {
        const val TAG = "NetplayRoomConnections"
        const val MAX_EARLY = 32
    }
}
