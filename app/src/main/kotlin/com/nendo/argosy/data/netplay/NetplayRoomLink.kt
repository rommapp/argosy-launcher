package com.nendo.argosy.data.netplay

import com.nendo.argosy.data.social.ArgosSocialService
import com.nendo.argosy.data.social.MessageTypes
import com.nendo.argosy.data.social.NETPLAY_PEER_VERSION
import com.nendo.argosy.data.social.NETPLAY_ROOM_VERSION
import com.nendo.argosy.data.social.NetplayAccess
import com.nendo.argosy.data.social.NetplayCandidate
import com.nendo.argosy.data.social.NetplayOpenPayload
import com.nendo.argosy.data.social.NetplayRoleChange
import com.nendo.argosy.data.social.NetplayRoomEnd
import com.nendo.argosy.data.social.NetplayRoomJson
import com.nendo.argosy.data.social.NetplayRoomRefusal
import com.nendo.argosy.data.social.NetplayRoomSize
import com.nendo.argosy.data.social.NetplayRoomState
import com.nendo.argosy.data.social.NetplayRoomStatus
import com.nendo.argosy.util.Logger
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.mapNotNull
import org.json.JSONArray
import org.json.JSONObject

/**
 * One try at bringing up a room's direct connection. A higher [attempt] replaces a lower one.
 */
data class NetplayRoomAttempt(val sessionId: String, val connectionId: String, val attempt: Int)

data class NetplayMeasuredLink(val rttMs: Int, val jitterMs: Int, val candidateType: String)

sealed class NetplayRoomEvent {
    data class Status(val status: NetplayRoomStatus) : NetplayRoomEvent()
    data class State(val room: NetplayRoomState) : NetplayRoomEvent()
    data class Pending(val sessionId: String, val revision: Long) : NetplayRoomEvent()
    data class Ended(val end: NetplayRoomEnd) : NetplayRoomEvent()
    data class Declined(val sessionId: String, val revision: Long, val hostText: String?) : NetplayRoomEvent()
    data class PeerCandidates(val attempt: NetplayRoomAttempt, val candidates: List<NetplayCandidate>) : NetplayRoomEvent()
    data class PunchStart(val attempt: NetplayRoomAttempt, val startAtMs: Long, val serverNowMs: Long) : NetplayRoomEvent()
    data class Refused(val refusal: NetplayRoomRefusal) : NetplayRoomEvent()
}

/**
 * The version 2 room messages of the netplay server contract, in both directions. Messages about
 * version 1 rooms never show up in [events].
 */
class NetplayRoomLink(private val social: ArgosSocialService) {

    val events: Flow<NetplayRoomEvent> = social.sessionMessages.mapNotNull { message ->
        runCatching { eventOf(message.type, message.payload ?: return@mapNotNull null) }
            .onFailure { Logger.warn(TAG, "unreadable ${message.type}: ${it.message}") }
            .getOrNull()
    }

    val supportsRooms: Boolean get() = (social.netplayStatus.value?.version ?: 0) >= NETPLAY_ROOM_VERSION

    fun open(
        game: NetplayOpenPayload,
        access: NetplayAccess,
        size: NetplayRoomSize,
        isHidden: Boolean = false
    ): Boolean = send(MessageTypes.NETPLAY_OPEN) {
        put("protocol_version", NETPLAY_ROOM_VERSION)
        if (isHidden) put("hidden", true)
        put("access", access.wire)
        put("max_players", size.players)
        put("max_spectators", size.spectators)
        put("game_title", game.gameTitle)
        game.gameIgdbId?.let { put("game_igdb_id", it) }
        put("core_id", game.coreId)
        put("rom_hash_prefix", game.romHashPrefix)
        put("core_hash", game.coreHash)
        put("peer_version", NETPLAY_PEER_VERSION)
    }

    fun join(sessionId: String, prefersSpectating: Boolean, hasConfirmed: Boolean): Boolean =
        send(MessageTypes.NETPLAY_JOIN_REQUEST, sessionId) {
            put("protocol_version", NETPLAY_ROOM_VERSION)
            put("prefer_spectator", prefersSpectating)
            put("confirmed", hasConfirmed)
        }

    fun answer(sessionId: String, guestId: String, isAccepted: Boolean): Boolean =
        send(MessageTypes.NETPLAY_JOIN_RESPONSE, sessionId) {
            put("guest_id", guestId)
            put("accept", isAccepted)
        }

    fun sendCandidates(attempt: NetplayRoomAttempt, candidates: List<NetplayCandidate>): Boolean =
        send(MessageTypes.NETPLAY_CANDIDATES, attempt) {
            put("candidates", JSONArray(candidates.take(MAX_CANDIDATES).map(::candidateJson)))
        }

    fun reportConnected(attempt: NetplayRoomAttempt, link: NetplayMeasuredLink): Boolean =
        send(MessageTypes.NETPLAY_HANDSHAKE_RESULT, attempt) {
            put("success", true)
            put("measured_rtt_ms", link.rttMs)
            put("measured_jitter_ms", link.jitterMs)
            put("latched_candidate", link.candidateType)
        }

    fun reportBroken(attempt: NetplayRoomAttempt): Boolean =
        send(MessageTypes.NETPLAY_HANDSHAKE_RESULT, attempt) { put("success", false) }

    fun reportNotChosen(attempt: NetplayRoomAttempt): Boolean =
        send(MessageTypes.NETPLAY_HANDSHAKE_RESULT, attempt) {
            put("success", false)
            put("reason", "not_chosen")
        }

    fun setRoles(sessionId: String, changes: List<NetplayRoleChange>): Boolean =
        send(MessageTypes.NETPLAY_SET_ROLE, sessionId) {
            put("changes", JSONArray(changes.map { JSONObject().put("user_id", it.userId).put("role", it.role.wire) }))
        }

    fun setAccess(sessionId: String, access: NetplayAccess): Boolean =
        send(MessageTypes.NETPLAY_SET_ACCESS, sessionId) { put("access", access.wire) }

    fun invite(sessionId: String, userId: String): Boolean =
        send(MessageTypes.NETPLAY_INVITE_SEND, sessionId) { put("user_id", userId) }

    fun kick(sessionId: String, userId: String): Boolean =
        send(MessageTypes.NETPLAY_KICK, sessionId) { put("guest_id", userId) }

    fun leave(sessionId: String): Boolean = send(MessageTypes.NETPLAY_LEAVE, sessionId)

    fun close(sessionId: String): Boolean = send(MessageTypes.NETPLAY_CLOSE, sessionId)

    fun refresh(sessionId: String): Boolean = send(MessageTypes.GET_NETPLAY_ROOM, sessionId)

    private fun eventOf(type: String, payload: JSONObject): NetplayRoomEvent? = when (type) {
        MessageTypes.NETPLAY_STATUS -> NetplayRoomEvent.Status(NetplayRoomJson.status(payload))
        MessageTypes.NETPLAY_ROOM_STATE -> NetplayRoomEvent.State(NetplayRoomJson.state(payload))
        MessageTypes.NETPLAY_JOIN_REQUEST_DATA ->
            NetplayRoomJson.pending(payload).let { NetplayRoomEvent.Pending(it.sessionId, it.revision) }
        MessageTypes.NETPLAY_SESSION_ENDED ->
            if (payload.has("revision")) NetplayRoomEvent.Ended(NetplayRoomJson.end(payload)) else null
        MessageTypes.NETPLAY_JOIN_DECLINED -> if (payload.has("revision")) declined(payload) else null
        MessageTypes.NETPLAY_PEER_CANDIDATES ->
            attemptOf(payload)?.let { NetplayRoomEvent.PeerCandidates(it, candidatesOf(payload)) }
        MessageTypes.NETPLAY_PUNCH_START -> attemptOf(payload)?.let {
            NetplayRoomEvent.PunchStart(it, payload.getLong("start_at_unix_ms"), payload.getLong("server_now_unix_ms"))
        }
        MessageTypes.ERROR -> NetplayRoomJson.refusal(payload)?.let(NetplayRoomEvent::Refused)
        else -> null
    }

    private fun declined(payload: JSONObject) = NetplayRoomEvent.Declined(
        sessionId = payload.getString("session_id"),
        revision = payload.getLong("revision"),
        hostText = payload.optString("reason").takeIf { it.isNotBlank() }
    )

    private fun attemptOf(payload: JSONObject): NetplayRoomAttempt? {
        if (!payload.has("connection_id")) return null
        return NetplayRoomAttempt(
            payload.getString("session_id"), payload.getString("connection_id"), payload.getInt("attempt")
        )
    }

    private fun candidatesOf(payload: JSONObject): List<NetplayCandidate> {
        val array = payload.getJSONArray("candidates")
        return (0 until array.length()).map(array::getJSONObject).map {
            NetplayCandidate(it.getString("type"), it.getString("address"), it.getInt("port"), it.optInt("priority"))
        }
    }

    private fun candidateJson(candidate: NetplayCandidate): JSONObject = JSONObject()
        .put("type", candidate.type)
        .put("address", candidate.address)
        .put("port", candidate.port)
        .put("priority", candidate.priority)

    private fun send(type: String, sessionId: String, fields: JSONObject.() -> Unit = {}): Boolean = send(type) {
        put("session_id", sessionId)
        fields()
    }

    private fun send(type: String, attempt: NetplayRoomAttempt, fields: JSONObject.() -> Unit): Boolean =
        send(type, attempt.sessionId) {
            put("connection_id", attempt.connectionId)
            put("attempt", attempt.attempt)
            fields()
        }

    private fun send(type: String, fields: JSONObject.() -> Unit): Boolean =
        social.sendText(JSONObject().put("type", type).put("payload", JSONObject().apply(fields)).toString())

    private companion object {
        const val TAG = "NetplayRoomLink"
        const val MAX_CANDIDATES = 32
    }
}
