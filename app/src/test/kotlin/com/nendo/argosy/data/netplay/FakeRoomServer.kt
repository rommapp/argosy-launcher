package com.nendo.argosy.data.netplay

import com.nendo.argosy.data.social.ArgosSocialService.SessionMessage
import kotlinx.coroutines.flow.MutableSharedFlow
import org.json.JSONArray
import org.json.JSONObject

class FakeRoomServer {
    class Place(var role: String, var state: String)
    class Connection(val id: String, val giver: String, val taker: String) {
        var attempt = 1
        var isUp = false
        val reports = HashSet<String>()
        fun has(user: String) = user == giver || user == taker
        fun other(user: String) = if (user == giver) taker else giver
    }

    val devices = HashMap<String, MutableSharedFlow<SessionMessage>>()
    val sent = mutableListOf<Pair<String, JSONObject>>()
    val places = LinkedHashMap<String, Place>()
    val connections = mutableListOf<Connection>()
    val away = HashSet<String>()
    var host: String? = null
    var access = "open"
    var revision = 0L
    private var pending: Pair<String, Boolean>? = null
    private var maxPlayers = 0
    private var maxSpectators = 0
    private var rooms = 0
    private var nextConnection = 0

    fun device(user: String) = devices.getOrPut(user) { MutableSharedFlow(extraBufferCapacity = 256) }

    fun receive(user: String, text: String): Boolean {
        if (user in away) return false
        val message = JSONObject(text)
        val payload = message.getJSONObject("payload")
        sent += user to message
        when (message.getString("type")) {
            "netplay_open" -> open(user, payload)
            "netplay_join_request" -> join(user, payload.getBoolean("prefer_spectator"))
            "netplay_join_response" -> answer(user, payload)
            "netplay_handshake_result" -> report(user, payload)
            "netplay_set_role" -> trade(user, payload.getJSONArray("changes"))
            "netplay_kick" -> if (user == host) removePlace(payload.getString("guest_id"), "kicked_by_host")
            "netplay_leave" -> if (user in places) removePlace(user, "guest_left")
            "netplay_close" -> if (user == host) end("host_closed")
        }
        return true
    }

    private fun open(user: String, payload: JSONObject) {
        host = user
        rooms++
        access = payload.getString("access")
        maxPlayers = payload.getInt("max_players")
        maxSpectators = payload.getInt("max_spectators")
        places[user] = Place("player", "connected")
        push()
    }

    private fun join(user: String, prefersSpectating: Boolean) {
        if (host == null) return refuse(user, "netplay_join_request", "not_found")
        if (access == "private" && pending?.first != user) {
            pending = user to prefersSpectating
            revision++
            emit(user, "netplay_join_request_data", base().put("status", "pending"))
            return push()
        }
        admit(user, prefersSpectating)
    }

    private fun admit(user: String, prefersSpectating: Boolean) {
        val hasSeat = places.values.count { it.role == "player" } < maxPlayers
        val hasPlace = places.values.count { it.role == "spectator" } < maxSpectators
        val role = when {
            prefersSpectating && hasPlace -> "spectator"
            hasSeat -> "player"
            hasPlace -> "spectator"
            else -> return refuse(user, "netplay_join_request", "session_full")
        }
        places[user] = Place(role, "connecting")
        connect(user)
        push()
    }

    private fun answer(user: String, payload: JSONObject) {
        val (guest, prefersSpectating) = pending?.takeIf { user == host } ?: return
        pending = null
        if (payload.getBoolean("accept")) return admit(guest, prefersSpectating)
        revision++
        emit(guest, "netplay_join_declined", base())
        push()
    }

    private fun connect(user: String) {
        val place = places.getValue(user)
        val givers = if (place.role == "player") {
            listOf(host!!)
        } else {
            places.filter { (id, each) -> id == host || each.role == "player" && each.state == "connected" }.keys
        }
        for (giver in givers - user) {
            if (connections.none { it.has(user) && it.has(giver) }) connections += Connection("c${nextConnection++}", giver, user)
        }
    }

    private fun report(user: String, payload: JSONObject) {
        val connection = connections.firstOrNull { it.id == payload.getString("connection_id") } ?: return
        if (connection.attempt != payload.getInt("attempt")) return
        if (payload.getBoolean("success")) {
            connection.reports += user
            if (connection.reports.size < 2 || connection.isUp) return
            connection.isUp = true
        } else {
            connections.remove(connection)
        }
        settle(connection)
        push()
    }

    private fun settle(ended: Connection?) {
        for ((user, place) in places.toMap()) {
            if (user == host) continue
            val feeds = connections.filter { it.taker == user && (place.role == "spectator" || it.giver == host) }
            when {
                feeds.any { it.isUp } -> place.state = "connected"
                place.state == "connected" -> {
                    place.state = "connecting"
                    connect(user)
                }
                feeds.isEmpty() && ended?.taker == user -> return removePlace(user, "connection_failed")
            }
        }
    }

    private fun trade(user: String, changes: JSONArray) {
        if (user != host) return
        for (index in 0 until changes.length()) {
            val change = changes.getJSONObject(index)
            val id = change.getString("user_id")
            val place = places.getValue(id)
            place.role = change.getString("role")
            if (id != host && place.role == "player" && connections.none { it.taker == id && it.giver == host }) {
                place.state = "connecting"
                connect(id)
            }
        }
        push()
    }

    fun removePlace(user: String, reason: String) {
        places.remove(user)
        connections.removeAll { it.has(user) }
        revision++
        emit(user, "netplay_session_ended", base().put("reason", reason))
        if (places.values.none { it.role == "player" }) places.getValue(host!!).role = "player"
        settle(ended = null)
        push(JSONObject().put("user_id", user).put("reason", reason))
    }

    fun end(reason: String) {
        revision++
        places.keys.forEach { emit(it, "netplay_session_ended", base().put("reason", reason)) }
        places.clear()
        connections.clear()
        host = null
    }

    fun signIn(user: String) {
        away -= user
        val room = if (user in places) stateFor(user, departed = null) else null
        emit(user, "netplay_status", JSONObject().put("protocol_version", 2).put("room", room ?: JSONObject.NULL))
    }

    private fun refuse(user: String, request: String, code: String) =
        emit(user, "error", JSONObject().put("code", code).put("request", request))

    private fun base() = JSONObject().put("session_id", "room-$rooms").put("revision", revision)

    fun push(departed: JSONObject? = null) {
        revision++
        places.keys.toList().forEach { emit(it, "netplay_room_state", stateFor(it, departed)) }
    }

    private fun person(id: String) = JSONObject().put("id", id).put("username", id).put("display_name", id.uppercase())

    private fun stateFor(user: String, departed: JSONObject?): JSONObject = base()
        .put("host_user_id", host).put("game_title", "Game").put("core_id", "snes9x").put("peer_version", 1)
        .put("access", access).put("max_players", maxPlayers).put("max_spectators", maxSpectators)
        .put("participants", JSONArray(places.map { (id, place) ->
            JSONObject().put("user", person(id)).put("is_host", id == host).put("role", place.role).put("state", place.state)
        }))
        .put("connections", JSONArray(connections.filter { it.has(user) }.map {
            JSONObject().put("connection_id", it.id).put("user_id", it.other(user)).put("attempt", it.attempt)
                .put("state", if (it.isUp) "connected" else "connecting").put("key", if (it.isUp) JSONObject.NULL else "key")
        }))
        .put("join_requests", JSONArray(listOfNotNull(pending?.takeIf { user == host }).map {
            JSONObject().put("user", person(it.first)).put("join_as", "player")
        }))
        .put("departed", departed ?: JSONObject.NULL)

    private fun emit(user: String, type: String, payload: JSONObject) {
        if (user !in away) device(user).tryEmit(SessionMessage(type, JSONObject(payload.toString()), ""))
    }
}
