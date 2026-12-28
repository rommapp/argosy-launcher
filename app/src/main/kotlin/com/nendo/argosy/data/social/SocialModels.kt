package com.nendo.argosy.data.social

import com.nendo.argosy.data.netplay.external.ExternalNetplay
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class DeviceKeyRequest(
    @Json(name = "device_id") val deviceId: String
)

@JsonClass(generateAdapter = true)
data class DeviceKeyResponse(
    val key: String,
    @Json(name = "qr_url") val qrUrl: String,
    @Json(name = "pending_ws") val pendingWs: String,
    @Json(name = "expires_at") val expiresAt: String
)

data class QuayPassCheckin(
    val userId: String,
    val username: String,
    val displayName: String?,
    val avatarColor: String?,
    val avatarPng: String?,
    val message: String?,
    val lastGameIgdbId: Long?,
    val lastGameTitle: String?,
    val coverThumbUrl: String?,
    val firstMetAtEpochSec: Long,
    val lastMetAtEpochSec: Long,
    val passCount: Int,
    val isFriend: Boolean,
    val isBlocked: Boolean,
    val requestSent: Boolean,
    val requestReceived: Boolean
)

@JsonClass(generateAdapter = true)
data class SocialUser(
    val id: String,
    val username: String,
    @Json(name = "display_name") val displayName: String,
    @Json(name = "avatar_color") val avatarColor: String,
    @Json(name = "avatar_url") val avatarUrl: String? = null
)

@JsonClass(generateAdapter = true)
data class WSMessage(
    val type: String,
    val payload: Any?
)

@JsonClass(generateAdapter = true)
data class AuthSuccessPayload(
    val token: String,
    val user: SocialUser
)

@JsonClass(generateAdapter = true)
data class ErrorPayload(
    val code: String,
    val message: String
)

sealed class SocialConnectionState {
    data object Disconnected : SocialConnectionState()
    data object Connecting : SocialConnectionState()
    data class AwaitingAuth(
        val qrUrl: String,
        val loginCode: String
    ) : SocialConnectionState()
    data class Connected(val user: SocialUser) : SocialConnectionState()
    data class Failed(val reason: String, val failure: SocialFailure? = null) : SocialConnectionState()
}

/**
 * Why the connection to Argosy's server is down.
 */
enum class SocialFailure { TIMED_OUT, UNREACHABLE }

enum class PresenceStatus(val value: String) {
    ONLINE("online"),
    AWAY("away"),
    IN_GAME("in_game"),
    WATCHING("watching"),
    OFFLINE("offline");

    companion object {
        fun fromValue(value: String): PresenceStatus =
            entries.find { it.value == value } ?: OFFLINE
    }
}

@JsonClass(generateAdapter = true)
data class SetPresenceRequest(
    val status: String,
    @Json(name = "game_igdb_id") val gameIgdbId: Int? = null,
    @Json(name = "device_name") val deviceName: String? = null
)

@JsonClass(generateAdapter = true)
data class PresenceUpdate(
    @Json(name = "user_id") val userId: String,
    val status: String,
    val game: PresenceGameInfo? = null,
    @Json(name = "device_name") val deviceName: String? = null,
    val timestamp: String
)

@JsonClass(generateAdapter = true)
data class GameInfo(
    val id: String,
    @Json(name = "igdb_id") val igdbId: Int,
    val title: String,
    val platform: String?
)

@JsonClass(generateAdapter = true)
data class PresenceGameInfo(
    val title: String,
    @Json(name = "cover_thumb") val coverThumb: String? = null,
    @Json(name = "netplay_session") val netplaySession: NetplaySession? = null,
    @Json(name = "game_igdb_id") val igdbId: Int? = null,
    @Transient val externalNetplay: ExternalNetplay? = null
)

/**
 * One game a user played inside the server's ranking window. [lastPlayed] is an RFC 3339 instant.
 */
data class ActiveGameRow(
    val igdbId: Int,
    val lastPlayed: String? = null
)

/**
 * A friend's tie to one game: playing it right now, or [lastPlayedAtMillis] when they last did.
 */
data class FriendActivity(
    val friendId: String,
    val displayName: String,
    val avatarColor: String,
    val quayPassAvatar: String?,
    val playingNow: Boolean,
    val lastPlayedAtMillis: Long? = null
)

/**
 * Which level of a media hierarchy a cover is wanted for.
 *
 * An episode is absent on purpose: an episode's own artwork is a still frame, so the title a
 * watching presence names is the series it belongs to.
 */
enum class MediaPresenceKind(val value: String) {
    MOVIE("movie"),
    SERIES("series")
}

/**
 * What a watched title is called outside the user's own media server.
 *
 * [title] and [year] are always populated and are the only fields guaranteed to identify anything:
 * a title the metadata agent never matched has no external id and never will, and a title whose row
 * predates the ids being stored has none until the next library sync. Every id here is therefore a
 * shortcut past a search, not a replacement for one, and [kind] is null when the level could not be
 * established at all.
 */
data class MediaPresence(
    val kind: MediaPresenceKind?,
    val title: String,
    val year: Int?,
    val tmdbId: String?,
    val imdbId: String?,
    val tvdbId: String?
)

enum class FriendshipStatus(val value: String) {
    PENDING("pending"),
    ACCEPTED("accepted"),
    BLOCKED("blocked");

    companion object {
        fun fromValue(value: String): FriendshipStatus =
            entries.find { it.value == value } ?: PENDING
    }
}

@JsonClass(generateAdapter = true)
data class Friend(
    val id: String,
    val username: String,
    @Json(name = "display_name") val displayName: String,
    @Json(name = "avatar_color") val avatarColor: String,
    val status: String,
    @Json(name = "request_sent") val requestSent: Boolean = false,
    @Json(name = "request_received") val requestReceived: Boolean = false,
    val presence: PresenceStatus? = null,
    @Json(name = "current_game") val currentGame: PresenceGameInfo? = null,
    @Json(name = "device_name") val deviceName: String? = null,
    @Json(name = "is_favorite") val isFavorite: Boolean = false,
    @Json(name = "quaypass_avatar_raster") val quayPassAvatar: String? = null,
    @Json(name = "avatar_url") val avatarUrl: String? = null
) {
    val friendshipStatus: FriendshipStatus
        get() = FriendshipStatus.fromValue(status)

    val isAccepted: Boolean get() = friendshipStatus == FriendshipStatus.ACCEPTED
    val isOnlineNow: Boolean
        get() = presence == PresenceStatus.ONLINE ||
            presence == PresenceStatus.IN_GAME ||
            presence == PresenceStatus.WATCHING
    val joinableSession: NetplaySession? get() = currentGame?.netplaySession?.takeIf { it.joinable }

    /**
     * This friend as somebody to watch: joining takes a place as a spectator first.
     */
    fun toSpectate(): Friend {
        val session = currentGame?.netplaySession ?: return this
        return copy(currentGame = currentGame.copy(netplaySession = session.copy(entry = session.entry?.copy(prefersSpectating = true))))
    }
    val isIncomingRequest: Boolean get() = requestReceived
    val isOutgoingRequest: Boolean get() = requestSent
}

@JsonClass(generateAdapter = true)
data class FriendAcceptedPayload(
    @Json(name = "user_id") val userId: String,
    val username: String,
    @Json(name = "display_name") val displayName: String,
    @Json(name = "avatar_color") val avatarColor: String
)

@JsonClass(generateAdapter = true)
data class FriendCodePayload(
    val code: String
)

object MessageTypes {
    const val REGISTER_DEVICE = "register_device"
    const val AUTH_SUCCESS = "auth_success"
    const val ERROR = "error"
    const val SET_PRESENCE = "set_presence"
    const val PRESENCE_UPDATE = "presence_update"
    const val SYNC_LIBRARY = "sync_library"
    const val LIBRARY_SYNCED = "library_synced"
    const val SYNC_PLAY_SESSIONS = "sync_play_sessions"
    const val PLAY_SESSIONS_SYNCED = "play_sessions_synced"
    const val GET_ACTIVE_GAMES = "get_active_games"
    const val ACTIVE_GAMES_DATA = "active_games_data"
    const val SET_QUAYPASS_AVATAR = "set_quaypass_avatar"
    const val GET_QUAYPASS_AVATAR = "get_quaypass_avatar"
    const val SET_QUAYPASS_MESSAGE = "set_quaypass_message"
    const val GET_QUAYPASS_MESSAGE = "get_quaypass_message"
    const val REPORT_QUAYPASS_ENCOUNTER = "report_quaypass_encounter"
    const val GET_QUAYPASS_BALANCE = "get_quaypass_balance"
    const val QUAYPASS_BALANCE = "quaypass_balance"
    const val GET_QUAYPASS_CHECKINS = "get_quaypass_checkins"
    const val QUAYPASS_CHECKINS = "quaypass_checkins"
    const val QUAYPASS_AVATAR_UPDATED = "quaypass_avatar_updated"
    const val QUAYPASS_MESSAGE_UPDATED = "quaypass_message_updated"
    const val GET_FRIEND = "get_friend"
    const val FRIEND_DATA = "friend_data"
    const val SEND_FRIEND_REQ = "send_friend_req"
    const val FRIEND_REQUEST = "friend_request"
    const val ACCEPT_FRIEND = "accept_friend"
    const val FRIEND_ACCEPTED = "friend_accepted"
    const val LOOKUP_FRIEND_CODE = "lookup_friend_code"
    const val GET_FRIEND_CODE = "get_friend_code"
    const val REGENERATE_FRIEND_CODE = "regenerate_friend_code"
    const val FRIEND_CODE_DATA = "friend_code"
    const val FRIEND_ADDED = "friend_added"
    const val FRIEND_REMOVED = "friend_removed"
    const val REMOVE_FRIEND = "remove_friend"
    const val GET_FEED = "get_feed"
    const val FEED_DATA = "feed_data"
    const val FEED_EVENT = "feed_event"
    const val FEED_EVENT_UPDATED = "feed_event_updated"
    const val FEED_COMMENT = "feed_comment"
    const val LIKE_EVENT = "like_event"
    const val COMMENT_EVENT = "comment_event"
    const val DELETE_COMMENT = "delete_comment"
    const val HIDE_EVENT = "hide_event"
    const val REPORT_EVENT = "report_event"
    const val UPDATE_FEED_PRIVACY = "update_feed_privacy"
    const val DEVICE_REVOKED = "device_revoked"
    const val REQUEST_GAME_DATA = "request_game_data"
    const val GAME_DATA = "game_data"
    const val CREATE_DOODLE = "create_doodle"
    const val CREATE_FEED_EVENT = "create_feed_event"
    const val GET_EVENT_COMMENTS = "get_event_comments"
    const val EVENT_COMMENTS = "event_comments"

    // Friend favorites
    const val TOGGLE_FAVORITE_FRIEND = "toggle_favorite_friend"
    const val FAVORITE_FRIEND_UPDATED = "favorite_friend_updated"

    // Discord token relay
    const val REQUEST_DISCORD_TOKENS = "request_discord_tokens"
    const val DISCORD_TOKENS = "discord_tokens"
    const val DISCORD_NOT_LINKED = "discord_not_linked"

    // Achievement sync
    const val SYNC_ACHIEVEMENT_UNLOCKS = "sync_achievement_unlocks"
    const val SYNC_ACHIEVEMENT_UNLOCKS_RESULT = "sync_achievement_unlocks_result"

    // Heartbeat
    const val PING = "ping"
    const val PONG = "pong"

    // Initial state provisioning (received after auth_success)
    const val FRIENDS_DATA = "friends"
    const val SHARED_COLLECTIONS = "shared_collections"
    const val SAVED_COLLECTIONS = "saved_collections"

    // Notifications
    const val UNREAD_COUNT = "unread_count"
    const val NOTIFICATION = "notification"
    const val GET_NOTIFICATIONS = "get_notifications"
    const val NOTIFICATIONS = "notifications"
    const val MARK_NOTIFICATION_READ = "mark_notification_read"
    const val MARK_ALL_READ = "mark_all_read"
    const val GET_EVENT = "get_event"

    // Communities
    const val CREATE_POST = "create_post"
    const val FOLLOW_COMMUNITY = "follow_community"
    const val UNFOLLOW_COMMUNITY = "unfollow_community"
    const val UPDATE_COMMUNITY_FOLLOW = "update_community_follow"
    const val GET_COMMUNITY_FEED = "get_community_feed"
    const val GET_COMMUNITY_FOLLOWS = "get_community_follows"
    const val COMMUNITY_FEED_DATA = "community_feed_data"
    const val COMMUNITY_FOLLOWS = "community_follows"
    const val COMMUNITY_FOLLOW_UPDATED = "community_follow_updated"

    const val GET_GAME_REVIEWS = "get_game_reviews"
    const val GAME_REVIEWS_DATA = "game_reviews_data"
    const val GET_FRIENDS_PLAY_TIME = "get_friends_play_time"
    const val FRIENDS_PLAY_TIME = "friends_play_time"
    const val GET_REVIEW_SUMMARY = "get_review_summary"
    const val REVIEW_SUMMARY_DATA = "review_summary_data"
    const val UPSERT_REVIEW = "upsert_review"
    const val DELETE_REVIEW = "delete_review"
    const val REVIEW_SAVED = "review_saved"

    // User settings
    const val GET_USER_SETTINGS = "get_user_settings"
    const val UPDATE_USER_SETTINGS = "update_user_settings"
    const val USER_SETTINGS_DATA = "user_settings"

    // Event visibility
    const val UPDATE_EVENT_VISIBILITY = "update_event_visibility"

    // Game privacy
    const val HIDE_GAME = "hide_game"
    const val UNHIDE_GAME = "unhide_game"
    const val GET_HIDDEN_GAMES = "get_hidden_games"
    const val HIDDEN_GAMES = "hidden_games"

    // User profile
    const val GET_USER_PROFILE = "get_user_profile"
    const val USER_PROFILE = "user_profile"

    // Steam IGDB resolution
    const val RESOLVE_STEAM_GAME = "resolve_steam_game"
    const val STEAM_GAME_RESOLVED = "steam_game_resolved"

    // Netplay (client -> server)
    const val NETPLAY_OPEN = "netplay_open"
    const val NETPLAY_CLOSE = "netplay_close"
    const val NETPLAY_JOIN_REQUEST = "netplay_join_request"
    const val NETPLAY_JOIN_RESPONSE = "netplay_join_response"
    const val NETPLAY_CANDIDATES = "netplay_candidates"
    const val NETPLAY_HANDSHAKE_RESULT = "netplay_handshake_result"
    const val NETPLAY_HANDSHAKE_TELEMETRY = "netplay_handshake_telemetry"
    const val NETPLAY_LEAVE = "netplay_leave"
    const val NETPLAY_KICK = "netplay_kick"
    const val NETPLAY_RESERVE = "netplay_reserve"
    const val NETPLAY_SET_ROLE = "netplay_set_role"
    const val NETPLAY_SET_ACCESS = "netplay_set_access"
    const val NETPLAY_INVITE_SEND = "netplay_invite_send"
    const val NETPLAY_LINK_SAVES = "netplay_link_saves"
    const val GET_NETPLAY_LINK_SAVES = "get_netplay_link_saves"

    // Netplay (server -> client)
    const val NETPLAY_LINK_SAVES_DATA = "netplay_link_saves_data"
    const val NETPLAY_READY = "netplay_ready"
    const val NETPLAY_JOIN_REQUESTED = "netplay_join_requested"
    const val NETPLAY_JOIN_DECLINED = "netplay_join_declined"
    const val NETPLAY_PEER_CANDIDATES = "netplay_peer_candidates"
    const val NETPLAY_PUNCH_START = "netplay_punch_start"
    const val NETPLAY_HANDSHAKE_FAILED = "netplay_handshake_failed"
    const val NETPLAY_KICKED = "netplay_kicked"
    const val NETPLAY_SESSION_ENDED = "netplay_session_ended"
    const val NETPLAY_GUEST_LEFT = "netplay_guest_left"
    const val NETPLAY_INVITE = "netplay_invite"
    const val NETPLAY_STATUS = "netplay_status"
    const val NETPLAY_ROOM_STATE = "netplay_room_state"
    const val NETPLAY_JOIN_REQUEST_DATA = "netplay_join_request_data"
    const val NETPLAY_ROOM_INVITE = "netplay_room_invite"
    const val NETPLAY_LINK_ROOM_INVITE = "netplay_link_room_invite"
}

@JsonClass(generateAdapter = true)
data class CollectionSummary(
    val id: String,
    @Json(name = "owner_id") val ownerId: String,
    @Json(name = "owner_name") val ownerName: String,
    val name: String,
    val description: String? = null,
    @Json(name = "game_count") val gameCount: Int = 0
)

enum class FeedEventType(val value: String) {
    STARTED_PLAYING("started_playing"),
    PLAY_MILESTONE("play_milestone"),
    MARATHON_SESSION("marathon_session"),
    COMPLETED("completed"),
    ACHIEVEMENT_UNLOCKED("achievement_unlocked"),
    ACHIEVEMENT_MILESTONE("achievement_milestone"),
    PERFECT_GAME("perfect_game"),
    GAME_ADDED("game_added"),
    GAME_FAVORITED("game_favorited"),
    GAME_RATED("game_rated"),
    GAME_REVIEWED("game_reviewed"),
    FRIEND_ADDED("friend_added"),
    COLLECTION_SHARED("collection_shared"),
    COLLECTION_SAVED("collection_saved"),
    COLLECTION_CREATED("collection_created"),
    COLLECTION_UPDATED("collection_updated"),
    DOODLE("doodle"),
    DISCUSSION("discussion");

    companion object {
        fun fromValue(value: String): FeedEventType? =
            entries.find { it.value == value }
    }
}

@JsonClass(generateAdapter = true)
data class FeedGameInfo(
    val id: String? = null,
    @Json(name = "igdb_id") val igdbId: Int? = null,
    val title: String? = null,
    val platform: String? = null,
    @Json(name = "cover_thumb") val coverThumb: String? = null,
    @Json(name = "gradient_colors") val gradientColors: String? = null
)

@JsonClass(generateAdapter = true)
data class FeedEventDto(
    val id: String,
    @Json(name = "user_id") val userId: String,
    val user: SocialUser? = null,
    val type: String,
    val payload: Map<String, Any?>? = null,
    @Json(name = "igdb_id") val igdbId: Int? = null,
    @Json(name = "ra_game_id") val raGameId: Int? = null,
    @Json(name = "fallback_title") val fallbackTitle: String = "",
    val game: FeedGameInfo? = null,
    @Json(name = "created_at") val createdAt: String,
    val hidden: Boolean = false,
    @Json(name = "like_count") val likeCount: Int = 0,
    @Json(name = "comment_count") val commentCount: Int = 0,
    @Json(name = "is_liked_by_me") val isLikedByMe: Boolean = false,
    val comments: List<FeedComment> = emptyList()
) {
    val eventType: FeedEventType?
        get() = FeedEventType.fromValue(type)
}

@JsonClass(generateAdapter = true)
data class FeedComment(
    val id: String,
    @Json(name = "event_id") val eventId: String,
    @Json(name = "user_id") val userId: String,
    val user: SocialUser? = null,
    val content: String,
    @Json(name = "created_at") val createdAt: String
)

@JsonClass(generateAdapter = true)
data class FeedResponse(
    val events: List<FeedEventDto>,
    @Json(name = "has_more") val hasMore: Boolean = false
)

@JsonClass(generateAdapter = true)
data class FeedRequest(
    val limit: Int? = null,
    @Json(name = "before_id") val beforeId: String? = null,
    @Json(name = "user_id") val userId: String? = null
)

@JsonClass(generateAdapter = true)
data class LikeEventRequest(
    @Json(name = "event_id") val eventId: String
)

@JsonClass(generateAdapter = true)
data class CommentEventRequest(
    @Json(name = "event_id") val eventId: String,
    val content: String
)

@JsonClass(generateAdapter = true)
data class DeleteCommentRequest(
    @Json(name = "comment_id") val commentId: String
)

@JsonClass(generateAdapter = true)
data class HideEventRequest(
    @Json(name = "event_id") val eventId: String
)

@JsonClass(generateAdapter = true)
data class FeedEventUpdatedPayload(
    @Json(name = "event_id") val eventId: String,
    @Json(name = "like_count") val likeCount: Int,
    @Json(name = "comment_count") val commentCount: Int
)

@JsonClass(generateAdapter = true)
data class FeedCommentPayload(
    @Json(name = "event_id") val eventId: String,
    val comment: FeedComment
)

data class SocialNotification(
    val id: String,
    val type: String,
    @Json(name = "event_id") val eventId: String?,
    val actors: List<String>,
    @Json(name = "new_count") val newCount: Int,
    val metadata: Map<String, Any?>?,
    @Json(name = "viewed_at") val viewedAt: String?,
    @Json(name = "updated_at") val updatedAt: String,
    @Json(name = "created_at") val createdAt: String,
    @Json(name = "event_type") val eventType: String?,
    @Json(name = "event_preview") val eventPreview: String?,
    val resolvedActors: List<SocialUser> = emptyList()
) {
    val isUnread: Boolean
        get() = viewedAt == null || updatedAt > (viewedAt ?: "")
}

data class CommunityFollow(
    @Json(name = "user_id") val userId: String,
    @Json(name = "igdb_game_id") val igdbGameId: Int,
    @Json(name = "private") val isPrivate: Boolean = false,
    val anonymous: Boolean = false,
    @Json(name = "created_at") val createdAt: String = "",
    @Json(name = "game_title") val gameTitle: String = "",
    @Json(name = "cover_thumb") val coverThumb: String? = null
)

data class UserSettings(
    @Json(name = "community_auto_share") val communityAutoShare: Boolean = true
)

@JsonClass(generateAdapter = true)
data class DailyPlaytime(
    val date: String,
    val hours: Double
)

@JsonClass(generateAdapter = true)
data class MostPlayedGame(
    @Json(name = "igdb_id") val igdbId: Int,
    val title: String,
    @Json(name = "cover_thumb") val coverThumb: String? = null,
    val genre: String? = null,
    @Json(name = "total_hours") val totalHours: Double,
    @Json(name = "session_count") val sessionCount: Int
)

@JsonClass(generateAdapter = true)
data class ProfilePresence(
    val status: String,
    @Json(name = "game_title") val gameTitle: String? = null,
    @Json(name = "game_igdb_id") val gameIgdbId: Int? = null,
    @Json(name = "device_name") val deviceName: String? = null
) {
    val presenceStatus: PresenceStatus
        get() = PresenceStatus.fromValue(status)
}

@JsonClass(generateAdapter = true)
data class UserProfileData(
    val user: SocialUser,
    val relationship: String,
    @Json(name = "member_since") val memberSince: String,
    val presence: ProfilePresence? = null,
    @Json(name = "total_play_hours") val totalPlayHours: Double = 0.0,
    @Json(name = "game_count") val gameCount: Int = 0,
    @Json(name = "friend_count") val friendCount: Int = 0,
    @Json(name = "top_genre") val topGenre: String? = null,
    @Json(name = "top_platform") val topPlatform: String? = null,
    @Json(name = "favorite_decade") val favoriteDecade: String? = null,
    @Json(name = "daily_playtime") val dailyPlaytime: List<DailyPlaytime> = emptyList(),
    @Json(name = "most_played") val mostPlayed: List<MostPlayedGame> = emptyList(),
    @Json(name = "is_favorite") val isFavorite: Boolean = false
) {
    companion object {
        const val RELATIONSHIP_FRIEND = "friend"
        const val RELATIONSHIP_NONE = "none"
    }
}
