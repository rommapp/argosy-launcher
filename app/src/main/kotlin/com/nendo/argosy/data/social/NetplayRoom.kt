package com.nendo.argosy.data.social

import org.json.JSONArray
import org.json.JSONObject

/**
 * The room version of the netplay server contract. A room of version 1 is a [NetplaySession].
 */
const val NETPLAY_ROOM_VERSION = 2

/**
 * The version of what two apps in a room say over their direct connections.
 */
const val NETPLAY_PEER_VERSION = 1

/**
 * The peer version of rooms for linked consoles, which speak a different language.
 */
const val LINK_PEER_VERSION = 2001

enum class NetplayAccess(val wire: String) {
    OPEN("open"),
    PRIVATE("private"),
    INVITE_ONLY("invite_only");

    companion object {
        fun of(wire: String?): NetplayAccess = entries.firstOrNull { it.wire == wire } ?: INVITE_ONLY
    }
}

enum class NetplayRole(val wire: String) {
    PLAYER("player"),
    SPECTATOR("spectator");

    companion object {
        fun of(wire: String?): NetplayRole? = entries.firstOrNull { it.wire == wire }
    }
}

enum class NetplayPlaceState(val wire: String) {
    CONNECTING("connecting"),
    CONNECTED("connected"),
    RECONNECTING("reconnecting");

    companion object {
        fun of(wire: String?): NetplayPlaceState = entries.firstOrNull { it.wire == wire } ?: CONNECTING
    }
}

data class NetplayPerson(
    val userId: String,
    val name: String,
    val avatarColor: String?,
    val avatarUrl: String? = null
) {
    fun toFriend(): Friend = Friend(
        id = userId,
        username = name,
        displayName = name,
        avatarColor = avatarColor.orEmpty(),
        status = "",
        avatarUrl = avatarUrl
    )
}

data class NetplayParticipant(
    val person: NetplayPerson,
    val isHost: Boolean,
    val role: NetplayRole,
    val state: NetplayPlaceState
)

/**
 * One of this device's direct connections in a room. [key] is there only until it is connected.
 */
data class NetplayRoomConnection(
    val connectionId: String,
    val userId: String,
    val isConnected: Boolean,
    val attempt: Int,
    val key: String?
)

data class NetplayRoomRequest(val person: NetplayPerson, val joinAs: NetplayRole?)

data class NetplayDeparture(val userId: String, val reason: String)

data class NetplayRoomGame(
    val title: String,
    val igdbId: Int?,
    val coreId: String,
    val romHashPrefix: String,
    val coreHash: String,
    val peerVersion: Int?,
    val isLink: Boolean = false
)

data class NetplayRoomSize(val players: Int, val spectators: Int)

data class NetplayRoomState(
    val sessionId: String,
    val revision: Long,
    val hostUserId: String,
    val game: NetplayRoomGame,
    val access: NetplayAccess,
    val size: NetplayRoomSize,
    val canInvite: Boolean,
    val isHidden: Boolean,
    val participants: List<NetplayParticipant>,
    val connections: List<NetplayRoomConnection>,
    val joinRequests: List<NetplayRoomRequest>,
    val invited: Set<String>,
    val departed: NetplayDeparture?
) {
    fun participant(userId: String): NetplayParticipant? = participants.firstOrNull { it.person.userId == userId }
}

/**
 * A room as a friend or an invited person sees it. [joinAs] is the role they would get by joining
 * now, null when they can't.
 */
data class NetplayRoomSummary(
    val sessionId: String,
    val game: NetplayRoomGame,
    val access: NetplayAccess,
    val taken: NetplayRoomSize,
    val size: NetplayRoomSize,
    val joinAs: NetplayRole?,
    val confirmBeforeJoin: Boolean
) {
    fun toSession(): NetplaySession = NetplaySession(
        sessionId = sessionId,
        gameIgdbId = game.igdbId,
        gameTitle = game.title,
        coreId = game.coreId,
        romHashPrefix = game.romHashPrefix,
        coreHash = game.coreHash,
        joinable = joinAs != null && game.romHashPrefix.isNotEmpty() && (isLink || !game.isLink && game.peerVersion == NETPLAY_PEER_VERSION),
        protocolVersion = NETPLAY_ROOM_VERSION,
        entry = NetplayRoomEntry(joinAs, confirmBeforeJoin, canSpectate = taken.spectators < size.spectators, isLink = isLink)
    )

    private val isLink: Boolean get() = game.isLink && game.peerVersion == LINK_PEER_VERSION
}

data class NetplayRoomInvite(val room: NetplayRoomSummary, val host: NetplayPerson, val from: NetplayPerson) {
    fun toInvitedSession(): NetplaySession = room.toSession().copy(joinable = true)

    fun toPayload(): NetplayInvitePayload = NetplayInvitePayload(
        sessionId = room.sessionId,
        hostUserId = host.userId,
        hostUsername = from.name,
        gameTitle = room.game.title,
        gameIgdbId = room.game.igdbId,
        coreId = room.game.coreId,
        romHashPrefix = room.game.romHashPrefix,
        coreHash = room.game.coreHash,
        protocolVersion = NETPLAY_ROOM_VERSION,
        room = this
    )
}

/**
 * The game of a link room this device hosts. Until the room is over, no other activity is reported.
 */
data class HostedLinkGame(val gameId: Long, val isHidden: Boolean)

data class NetplayRoomEnd(val sessionId: String, val revision: Long, val reason: String)

data class NetplayRoomPending(val sessionId: String, val revision: Long)

data class NetplayRoomStatus(
    val version: Int,
    val room: NetplayRoomState?,
    val pending: NetplayRoomPending?,
    val ended: NetplayRoomEnd?,
    val canHideRooms: Boolean = false,
    val canLinkConsoles: Boolean = false
)

data class NetplayRoleChange(val userId: String, val role: NetplayRole)

data class NetplayRoomRefusal(val code: String, val request: String, val sessionId: String?, val userId: String?)

/**
 * Reads the server's version 2 room messages. A payload that lacks a required field throws.
 */
object NetplayRoomJson {

    fun state(json: JSONObject): NetplayRoomState = NetplayRoomState(
        sessionId = json.getString("session_id"),
        revision = json.getLong("revision"),
        hostUserId = json.getString("host_user_id"),
        game = game(json),
        access = NetplayAccess.of(json.text("access")),
        size = NetplayRoomSize(json.getInt("max_players"), json.getInt("max_spectators")),
        canInvite = json.optBoolean("can_invite"),
        isHidden = json.optBoolean("hidden"),
        participants = json.objects("participants").map(::participant),
        connections = json.objects("connections").map(::connection),
        joinRequests = json.objects("join_requests").map(::request),
        invited = json.optJSONArray("invited")?.let { ids -> (0 until ids.length()).map(ids::getString).toSet() }.orEmpty(),
        departed = json.optJSONObject("departed")?.let { NetplayDeparture(it.getString("user_id"), it.getString("reason")) }
    )

    fun summary(json: JSONObject): NetplayRoomSummary = NetplayRoomSummary(
        sessionId = json.optString("session_id"),
        game = game(json),
        access = NetplayAccess.of(json.text("access")),
        taken = NetplayRoomSize(json.getInt("players"), json.getInt("spectators")),
        size = NetplayRoomSize(json.getInt("max_players"), json.getInt("max_spectators")),
        joinAs = NetplayRole.of(json.text("join_as")),
        confirmBeforeJoin = json.optBoolean("confirm_before_join")
    )

    fun invite(json: JSONObject): NetplayRoomInvite = NetplayRoomInvite(
        room = summary(json.getJSONObject("room")),
        host = person(json.getJSONObject("host")),
        from = person(json.getJSONObject("from"))
    )

    fun status(json: JSONObject): NetplayRoomStatus = NetplayRoomStatus(
        version = json.getInt("protocol_version"),
        room = json.optJSONObject("room")?.let(::state),
        pending = json.optJSONObject("join_request")?.let(::pending),
        ended = json.optJSONObject("ended")?.let(::end),
        canHideRooms = json.optBoolean("hidden_rooms"),
        canLinkConsoles = json.optBoolean("link_rooms")
    )

    fun pending(json: JSONObject) = NetplayRoomPending(json.getString("session_id"), json.getLong("revision"))

    fun end(json: JSONObject) =
        NetplayRoomEnd(json.getString("session_id"), json.getLong("revision"), json.text("reason").orEmpty())

    /**
     * Null for an error that answers no netplay request.
     */
    fun refusal(json: JSONObject): NetplayRoomRefusal? {
        val request = json.text("request")?.takeIf { it.startsWith("netplay_") || it.startsWith("get_netplay_") } ?: return null
        return NetplayRoomRefusal(json.optString("code"), request, json.text("session_id"), json.text("user_id"))
    }

    private fun game(json: JSONObject) = NetplayRoomGame(
        title = json.optString("game_title"),
        igdbId = json.number("game_igdb_id"),
        coreId = json.optString("core_id"),
        romHashPrefix = json.optString("rom_hash_prefix"),
        coreHash = json.optString("core_hash"),
        peerVersion = json.number("peer_version"),
        isLink = json.optBoolean("link")
    )

    private fun person(json: JSONObject) = NetplayPerson(
        userId = json.getString("id"),
        name = json.text("display_name")?.takeIf { it.isNotBlank() } ?: json.optString("username"),
        avatarColor = json.text("avatar_color"),
        avatarUrl = json.text("avatar_url")?.takeIf { it.isNotBlank() }
    )

    private fun participant(json: JSONObject) = NetplayParticipant(
        person = person(json.getJSONObject("user")),
        isHost = json.optBoolean("is_host"),
        role = NetplayRole.of(json.text("role")) ?: NetplayRole.SPECTATOR,
        state = NetplayPlaceState.of(json.text("state"))
    )

    private fun connection(json: JSONObject) = NetplayRoomConnection(
        connectionId = json.getString("connection_id"),
        userId = json.getString("user_id"),
        isConnected = json.text("state") == NetplayPlaceState.CONNECTED.wire,
        attempt = json.getInt("attempt"),
        key = json.text("key")
    )

    private fun request(json: JSONObject) = NetplayRoomRequest(
        person = person(json.getJSONObject("user")),
        joinAs = NetplayRole.of(json.text("join_as"))
    )

    private fun JSONObject.text(key: String): String? = if (isNull(key)) null else optString(key)

    private fun JSONObject.number(key: String): Int? = if (isNull(key)) null else optInt(key)

    private fun JSONObject.objects(key: String): List<JSONObject> =
        optJSONArray(key)?.let { array: JSONArray -> (0 until array.length()).map(array::getJSONObject) }.orEmpty()
}
