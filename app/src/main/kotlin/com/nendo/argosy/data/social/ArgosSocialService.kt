package com.nendo.argosy.data.social

import android.app.Application
import android.net.ConnectivityManager
import android.net.Network
import android.os.Build
import android.provider.Settings
import android.util.Log
import com.nendo.argosy.BuildConfig
import com.nendo.argosy.data.netplay.external.ExternalNetplay
import com.nendo.argosy.data.quaypass.ClientFingerprint
import com.nendo.argosy.data.remote.ssl.PinnedHostTrust.withPinnedHostTrust
import com.squareup.moshi.Moshi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.logging.HttpLoggingInterceptor
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ArgosSocialService @Inject constructor(
    private val application: Application,
    private val fingerprint: ClientFingerprint
) {
    private val deviceId: String by lazy {
        Settings.Secure.getString(application.contentResolver, Settings.Secure.ANDROID_ID) ?: ""
    }
    private val deviceManufacturer: String = Build.MANUFACTURER ?: ""
    private val deviceModel: String = Build.MODEL ?: ""
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val moshi = Moshi.Builder().build()

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _incomingMessages = MutableSharedFlow<IncomingMessage>(replay = 1)
    val incomingMessages: SharedFlow<IncomingMessage> = _incomingMessages.asSharedFlow()

    private val _syncAchievementResult = MutableSharedFlow<List<Long>>(extraBufferCapacity = 8)
    val syncAchievementResult: SharedFlow<List<Long>> = _syncAchievementResult.asSharedFlow()

    data class SessionSyncResult(
        val startTime: String,
        val status: String,
        val reason: String?
    )

    private val _playSessionSyncResult = MutableSharedFlow<List<SessionSyncResult>>(extraBufferCapacity = 1)
    val playSessionSyncResult: SharedFlow<List<SessionSyncResult>> = _playSessionSyncResult.asSharedFlow()

    private val activeGamesReplies = MutableSharedFlow<List<ActiveGameRow>>(extraBufferCapacity = 1)
    private val activeGamesLock = Mutex()

    /**
     * What [userId] played inside the server's 30-day window, filtered by that user's privacy.
     * The reply does not name the user it answers, so requests go one at a time. Null when the
     * request cannot be sent or no reply arrives in time.
     */
    suspend fun requestActiveGames(userId: String): List<ActiveGameRow>? = activeGamesLock.withLock {
        withTimeoutOrNull(ACTIVE_GAMES_TIMEOUT_MS) {
            coroutineScope {
                val reply = async(start = CoroutineStart.UNDISPATCHED) { activeGamesReplies.first() }
                if (send(MessageTypes.GET_ACTIVE_GAMES, mapOf("user_id" to userId, "period" to "weekly"))) {
                    reply.await()
                } else {
                    reply.cancel()
                    null
                }
            }
        }
    }

    private var webSocket: WebSocket? = null
    private var sessionToken: String? = null
    private val reconnectPause = ReconnectPause(now = System::currentTimeMillis)
    private var consecutiveAuthRefusals = 0
    private var shouldReconnect = false
    private val isWatchingNetwork = AtomicBoolean(false)
    @Volatile private var paused = false
    private var reconnectJob: kotlinx.coroutines.Job? = null
    private var heartbeatJob: kotlinx.coroutines.Job? = null
    private var lastPongReceivedAt: Long = 0L
    private var missedPongs: Int = 0

    var onSessionRevoked: (() -> Unit)? = null

    private val okHttpClient: OkHttpClient by lazy {
        val loggingInterceptor = HttpLoggingInterceptor().apply {
            level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BASIC
                    else HttpLoggingInterceptor.Level.NONE
        }

        OkHttpClient.Builder()
            .withPinnedHostTrust()
            .addInterceptor(loggingInterceptor)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .pingInterval(30, TimeUnit.SECONDS)
            .build()
    }

    sealed class ConnectionState {
        data object Disconnected : ConnectionState()
        data object Connecting : ConnectionState()
        data object Connected : ConnectionState()
        data class Failed(val failure: SocialFailure, val reason: String) : ConnectionState()
        data object Reconnecting : ConnectionState()
    }

    sealed class IncomingMessage {
        data class PresenceUpdate(val update: com.nendo.argosy.data.social.PresenceUpdate) : IncomingMessage()
        data class FriendRequest(val fromUserId: String, val fromUsername: String) : IncomingMessage()
        data class FriendAccepted(val userId: String) : IncomingMessage()
        data class FriendAdded(
            val userId: String,
            val username: String,
            val displayName: String,
            val avatarColor: String
        ) : IncomingMessage()
        data class FriendRemoved(val userId: String) : IncomingMessage()
        data class FriendCodeData(val code: String, val url: String) : IncomingMessage()
        data class QuayPassBalance(val balance: Int) : IncomingMessage()
        data class QuayPassCheckins(val checkins: List<QuayPassCheckin>) : IncomingMessage()
        data class QuayPassAvatarUpdated(
            val userId: String,
            val ownerDoodle: String?,
            val raster: String?,
            val rasterUrl: String? = null,
            val wasRemovedOnServer: Boolean = false
        ) : IncomingMessage() {
            val isRemoval: Boolean get() = raster == null
        }
        data class QuayPassMessageUpdated(val message: String) : IncomingMessage()
        data class FriendsData(val friends: List<Friend>) : IncomingMessage()
        data class SharedCollections(val collections: List<CollectionSummary>) : IncomingMessage()
        data class SavedCollections(val collections: List<CollectionSummary>) : IncomingMessage()
        data class FeedData(val events: List<FeedEventDto>, val hasMore: Boolean) : IncomingMessage()
        data class FeedEvent(val event: FeedEventDto) : IncomingMessage()
        data class FeedEventUpdated(val eventId: String, val likeCount: Int, val commentCount: Int) : IncomingMessage()
        data class FeedCommentReceived(val eventId: String, val comment: FeedComment) : IncomingMessage()
        data class EventCommentsData(val eventId: String, val comments: List<FeedComment>) : IncomingMessage()
        data class GameReviewsData(val page: GameReviewsPage) : IncomingMessage()
        data class FriendsPlayTimeData(val igdbId: Int, val friends: List<FriendPlayTime>) : IncomingMessage()
        data class ReviewSummaryData(val summary: ReviewSummary) : IncomingMessage()
        data class ReviewSaved(val review: GameReview) : IncomingMessage()
        data class ReviewDeleted(val igdbId: Int) : IncomingMessage()
        data class Error(val code: String, val message: String) : IncomingMessage()
        data class Raw(val type: String, val payload: String) : IncomingMessage()
        data class SessionRevoked(val reason: String) : IncomingMessage()
        data class RequestGameData(
            val igdbId: Long,
            val gameTitle: String,
            val platform: String?,
            val fields: List<String>,
            val steamAppId: Long? = null
        ) : IncomingMessage()
        data class DiscordTokens(
            val accessToken: String,
            val tokenType: String,
            val expiresIn: Long
        ) : IncomingMessage()
        data object DiscordNotLinked : IncomingMessage()
        data class SyncAchievementUnlocksResult(val acceptedRaIds: List<Long>) : IncomingMessage()
        data class FavoriteFriendUpdated(val friendId: String, val isFavorite: Boolean) : IncomingMessage()
        data class UnreadCount(val count: Int) : IncomingMessage()
        data class NotificationReceived(
            val notification: SocialNotification,
            val users: Map<String, SocialUser>
        ) : IncomingMessage()
        data class NotificationsData(
            val notifications: List<SocialNotification>,
            val users: Map<String, SocialUser>,
            val hasMore: Boolean
        ) : IncomingMessage()
        data class CommunityFeedData(val events: List<FeedEventDto>, val hasMore: Boolean) : IncomingMessage()
        data class CommunityFollowsData(val follows: List<CommunityFollow>) : IncomingMessage()
        data class CommunityFollowUpdated(val follow: CommunityFollow) : IncomingMessage()
        data class UserSettingsData(val settings: UserSettings) : IncomingMessage()
        data class PrivateGameRefused(val change: PrivateGameChange) : IncomingMessage()
        data class UserProfileReceived(val profile: UserProfileData) : IncomingMessage()
        data class SteamGameResolved(
            val steamAppId: Long,
            val igdbId: Long,
            val coverImageId: String?
        ) : IncomingMessage()

        data class NetplayReady(val payload: NetplayReadyPayload) : IncomingMessage()
        data class NetplayJoinRequested(val payload: NetplayJoinRequestedPayload) : IncomingMessage()
        data class NetplayJoinDeclined(val payload: NetplayJoinDeclinedPayload) : IncomingMessage()
        data class NetplayPeerCandidates(val payload: NetplayPeerCandidatesPayload) : IncomingMessage()
        data class NetplayPunchStart(val payload: NetplayPunchStartPayload) : IncomingMessage()
        data class NetplayHandshakeFailed(val payload: NetplayHandshakeFailedPayload) : IncomingMessage()
        data class NetplayKicked(val payload: NetplayKickedPayload) : IncomingMessage()
        data class NetplaySessionEnded(val payload: NetplaySessionEndedPayload) : IncomingMessage()
        data class NetplayGuestLeft(val payload: NetplayGuestLeftPayload) : IncomingMessage()
        data class NetplayInvite(val payload: NetplayInvitePayload) : IncomingMessage()
    }

    fun connect(token: String) {
        if (_connectionState.value == ConnectionState.Connected ||
            _connectionState.value == ConnectionState.Connecting) {
            return
        }

        sessionToken = token
        shouldReconnect = true
        reconnectPause.reset()
        consecutiveAuthRefusals = 0
        watchNetwork()
        connectInternal()
    }

    private fun watchNetwork() {
        if (!isWatchingNetwork.compareAndSet(false, true)) return
        val connectivity = application.getSystemService(ConnectivityManager::class.java)
        connectivity.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                scope.launch { reconnectIfNeeded() }
            }
        })
    }

    private fun connectInternal() {
        val token = sessionToken ?: return
        if (paused) return

        stopHeartbeat()
        val oldSocket = webSocket
        webSocket = null
        oldSocket?.cancel()

        _connectionState.value = if (reconnectPause.isRetrying) {
            ConnectionState.Reconnecting
        } else {
            ConnectionState.Connecting
        }

        val wsUrl = WS_URL.replace("https://", "wss://")
            .replace("http://", "ws://") + "ws"

        Log.d(TAG, "Connecting to social WebSocket: $wsUrl")

        val request = Request.Builder()
            .url(wsUrl)
            .build()

        val socket = okHttpClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                Log.d(TAG, "Social WebSocket connected, sending auth")
                webSocket.send(authMessage(token).toString())
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (BuildConfig.DEBUG) Log.d(TAG, "Social message received: ${text.take(200)}")
                handleMessage(text)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (webSocket !== this@ArgosSocialService.webSocket) return
                stopHeartbeat()
                this@ArgosSocialService.webSocket = null
                val responseInfo = response?.let { "HTTP ${it.code} ${it.message}" } ?: "no response"
                Log.e(TAG, "Social WebSocket failure: ${t.javaClass.simpleName}: ${t.message} | $responseInfo", t)
                scheduleReconnect()
                _connectionState.value = ConnectionState.Failed(SocialFailure.UNREACHABLE, t.message ?: "Connection failed")
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                if (webSocket !== this@ArgosSocialService.webSocket) return
                Log.d(TAG, "Social WebSocket closing by server: $code $reason")
                handleServerClose(code)
                webSocket.close(1000, null)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (webSocket !== this@ArgosSocialService.webSocket) return
                Log.d(TAG, "Social WebSocket closed: $code $reason")
                handleServerClose(code)
            }
        })
        webSocket = socket
        scope.launch {
            delay(CONNECT_TIMEOUT_MS)
            giveUpOn(socket)
        }
    }

    private fun giveUpOn(socket: WebSocket) {
        if (socket !== webSocket || isConnected()) return
        Log.w(TAG, "No sign-in within ${CONNECT_TIMEOUT_MS}ms, trying again")
        webSocket = null
        socket.cancel()
        scheduleReconnect()
        _connectionState.value = ConnectionState.Failed(SocialFailure.TIMED_OUT, "Connect timeout")
    }

    private fun handleServerClose(code: Int) {
        stopHeartbeat()
        webSocket = null
        if (code != 1000) scheduleReconnect()
        _connectionState.update { ConnectionState.Disconnected }
    }

    internal fun handleMessageForTest(text: String) = handleMessage(text)

    private val _sessionMessages = MutableSharedFlow<SessionMessage>(extraBufferCapacity = SESSION_MESSAGE_BUFFER)

    /**
     * The server's netplay answers and errors as they arrived, for the process of a game that has
     * no connection of its own.
     */
    val sessionMessages: SharedFlow<SessionMessage> = _sessionMessages.asSharedFlow()

    data class SessionMessage(val type: String, val payload: JSONObject?, val text: String)

    private val _netplayStatus = MutableStateFlow<NetplayRoomStatus?>(null)

    /**
     * What the server said about netplay rooms after the last sign-in, null until it has on this
     * connection. A server without rooms never says it.
     */
    val netplayStatus: StateFlow<NetplayRoomStatus?> = _netplayStatus.asStateFlow()

    @Volatile var netplayStatusText: String? = null
        private set

    /**
     * One answer of the server about the Private games. Two answers are never equal, even when they
     * list the same games.
     */
    class HiddenGames(val marks: PrivateGameMarks)

    private val _hiddenGames = MutableStateFlow<HiddenGames?>(null)

    /**
     * The server's latest answer about the Private games, null until it has given one on this
     * connection.
     */
    val hiddenGames: StateFlow<HiddenGames?> = _hiddenGames.asStateFlow()

    @Volatile var signInCount = 0
        private set

    /**
     * Whether a game on this device hosts a netplay session that friends may see.
     */
    val hostsVisibleRoom = MutableStateFlow(false)

    private var carrier: ((String) -> Unit)? = null

    /**
     * Sends every message through [send], another process's connection. Its holder reports the
     * connection with [onCarrierConnected] and passes answers to [onCarried].
     */
    fun carryThrough(send: (String) -> Unit) {
        carrier = send
    }

    fun onCarrierConnected(connected: Boolean) {
        if (!connected) _netplayStatus.value = null
        _connectionState.value = if (connected) ConnectionState.Connected else ConnectionState.Disconnected
    }

    fun onCarried(text: String) = handleMessage(text)

    fun sendText(text: String): Boolean {
        val carry = carrier ?: return webSocket?.send(text) ?: false
        if (!isConnected()) return false
        carry(text)
        return true
    }

    @Volatile private var unclosedSession: String? = null

    private fun handleMessage(text: String) {
        try {
            val json = JSONObject(text)
            val type = json.getString("type")
            val payload = json.optJSONObject("payload")
            if (type == MessageTypes.NETPLAY_STATUS && payload != null) {
                netplayStatusText = text
                closeUnclosedSession(payload)
                _netplayStatus.value = NetplayRoomJson.status(payload)
            }
            val refusedChange = payload?.takeIf { type == MessageTypes.ERROR }?.let(PrivateGameChange::fromRefusal)
            if (refusedChange != null) {
                Log.w(TAG, "The server refused to change a Private game: ${payload?.optString("code")}")
                scope.launch { _incomingMessages.emit(IncomingMessage.PrivateGameRefused(refusedChange)) }
                return
            }
            if (type in SESSION_MESSAGE_TYPES) {
                _sessionMessages.tryEmit(SessionMessage(type, payload, text))
                if (payload != null && ROOM_ONLY_FIELDS.any(payload::has)) return
            }

            val message = when (type) {
                MessageTypes.AUTH_SUCCESS -> {
                    Log.d(TAG, "Auth successful")
                    reconnectPause.onConnected()
                    consecutiveAuthRefusals = 0
                    _netplayStatus.value = null
                    netplayStatusText = null
                    _hiddenGames.value = null
                    signInCount++
                    _connectionState.value = ConnectionState.Connected
                    startHeartbeat()
                    sendDeviceRegistration()
                    null
                }

                MessageTypes.PRESENCE_UPDATE -> {
                    if (payload != null) {
                        val netplayJson = payload.optJSONObject("netplay_session")
                        Log.d(TAG, "PRESENCE_UPDATE: user=${payload.optString("user_id")} hasNetplay=${netplayJson != null} keys=${payload.names()}")
                        val netplay = parseNetplaySession(netplayJson) ?: parseNetplayRoom(payload.optJSONObject("netplay_room"))
                        val externalNetplay = parseExternalNetplay(payload.optJSONObject("external_netplay"))
                        val igdbId = parseGameIgdbId(payload)
                        val gameFromPayload = payload.optJSONObject("game")?.let { gameJson ->
                            PresenceGameInfo(
                                title = gameJson.getString("title"),
                                coverThumb = gameJson.optString("cover_thumb", null),
                                netplaySession = netplay,
                                igdbId = igdbId,
                                externalNetplay = externalNetplay
                            )
                        }
                        val gameTitle = payload.optString("game_title", "").takeIf { it.isNotEmpty() }
                        val gameInfo = gameFromPayload ?: when {
                            netplay != null -> PresenceGameInfo(
                                title = netplay.gameTitle,
                                coverThumb = null,
                                netplaySession = netplay,
                                igdbId = igdbId,
                                externalNetplay = externalNetplay
                            )
                            gameTitle != null -> PresenceGameInfo(
                                title = gameTitle,
                                igdbId = igdbId,
                                externalNetplay = externalNetplay
                            )
                            else -> null
                        }
                        val update = PresenceUpdate(
                            userId = payload.getString("user_id"),
                            status = payload.getString("status"),
                            game = gameInfo,
                            deviceName = payload.optString("device_name", null),
                            timestamp = payload.getString("timestamp")
                        )
                        IncomingMessage.PresenceUpdate(update)
                    } else null
                }

                MessageTypes.FRIEND_REQUEST -> {
                    if (payload != null) {
                        val fromUser = payload.getJSONObject("from_user")
                        IncomingMessage.FriendRequest(
                            fromUserId = fromUser.getString("id"),
                            fromUsername = fromUser.getString("username")
                        )
                    } else null
                }

                MessageTypes.QUAYPASS_BALANCE -> {
                    if (payload != null) IncomingMessage.QuayPassBalance(payload.optInt("balance", 0)) else null
                }

                MessageTypes.QUAYPASS_CHECKINS -> {
                    val array = payload?.optJSONArray("check_ins")
                    val checkins = if (array != null) {
                        (0 until array.length()).mapNotNull { i ->
                            parseCheckin(array.optJSONObject(i))
                        }
                    } else emptyList()
                    IncomingMessage.QuayPassCheckins(checkins)
                }

                MessageTypes.QUAYPASS_AVATAR_UPDATED ->
                    if (payload != null && payload.has("raster")) {
                        IncomingMessage.QuayPassAvatarUpdated(
                            userId = payload.getString("user_id"),
                            ownerDoodle = payload.optString("avatar", "").takeIf { it.isNotEmpty() },
                            raster = payload.optString("raster", "").takeIf { it.isNotEmpty() },
                            rasterUrl = payload.optString("raster_url", "").takeIf { it.isNotEmpty() },
                            wasRemovedOnServer = payload.has("removed_at") && !payload.isNull("removed_at")
                        )
                    } else null

                MessageTypes.QUAYPASS_MESSAGE_UPDATED ->
                    if (payload != null && payload.has("message")) {
                        IncomingMessage.QuayPassMessageUpdated(payload.optString("message", ""))
                    } else null

                MessageTypes.FRIEND_ACCEPTED -> {
                    if (payload != null) {
                        IncomingMessage.FriendAccepted(userId = payload.getString("user_id"))
                    } else null
                }

                MessageTypes.FRIEND_ADDED -> {
                    if (payload != null) {
                        IncomingMessage.FriendAdded(
                            userId = payload.getString("user_id"),
                            username = payload.getString("username"),
                            displayName = payload.getString("display_name"),
                            avatarColor = payload.getString("avatar_color")
                        )
                    } else null
                }

                MessageTypes.FRIEND_REMOVED -> {
                    if (payload != null) {
                        IncomingMessage.FriendRemoved(userId = payload.getString("user_id"))
                    } else null
                }

                MessageTypes.FRIEND_CODE_DATA -> {
                    if (payload != null) {
                        val code = payload.getString("code")
                        val url = payload.getString("url")
                        Log.d(TAG, "Received friend code: $code, url: $url")
                        IncomingMessage.FriendCodeData(code, url)
                    } else {
                        Log.w(TAG, "FRIEND_CODE_DATA received but payload is null")
                        null
                    }
                }

                MessageTypes.FRIENDS_DATA -> {
                    val friendsArray = payload?.optJSONArray("friends")
                    val friends = parseFriendsList(friendsArray)
                    Log.d(TAG, "Received initial friends: ${friends.size}")
                    IncomingMessage.FriendsData(friends)
                }

                MessageTypes.SHARED_COLLECTIONS -> {
                    val collectionsArray = payload?.optJSONArray("collections")
                    val collections = parseCollectionsList(collectionsArray)
                    Log.d(TAG, "Received shared collections: ${collections.size}")
                    IncomingMessage.SharedCollections(collections)
                }

                MessageTypes.SAVED_COLLECTIONS -> {
                    val collectionsArray = payload?.optJSONArray("collections")
                    val collections = parseCollectionsList(collectionsArray)
                    Log.d(TAG, "Received saved collections: ${collections.size}")
                    IncomingMessage.SavedCollections(collections)
                }

                MessageTypes.GAME_REVIEWS_DATA -> {
                    if (payload != null) {
                        val page = parseGameReviewsPage(payload)
                        Log.d(
                            TAG,
                            "GAME_REVIEWS_DATA: igdb=${page.igdbId}, friends=${page.friends.size}, " +
                                "public=${page.public.size}, hasMore=${page.hasMore}"
                        )
                        IncomingMessage.GameReviewsData(page)
                    } else null
                }

                MessageTypes.FRIENDS_PLAY_TIME -> payload?.let {
                    IncomingMessage.FriendsPlayTimeData(
                        igdbId = it.optInt("igdb_id"),
                        friends = FriendsPlayTime.parse(it, parseUserRefs(it.optJSONObject("users")))
                    )
                }

                MessageTypes.REVIEW_SUMMARY_DATA -> {
                    if (payload != null) {
                        val summary = ReviewSummary(
                            igdbId = payload.optInt("igdb_id"),
                            sentiment = parseGameSentiment(payload.optJSONObject("sentiment")),
                            myReview = payload.optJSONObject("my_review")?.let { parseGameReview(it) },
                            users = parseUserRefs(payload.optJSONObject("users"))
                        )
                        Log.d(TAG, "REVIEW_SUMMARY_DATA: igdb=${summary.igdbId}")
                        IncomingMessage.ReviewSummaryData(summary)
                    } else null
                }

                MessageTypes.REVIEW_SAVED -> {
                    if (payload == null) {
                        null
                    } else if (payload.optBoolean("deleted", false)) {
                        val igdbId = payload.optInt("igdb_id")
                        Log.d(TAG, "REVIEW_SAVED: deleted igdb=$igdbId")
                        IncomingMessage.ReviewDeleted(igdbId)
                    } else {
                        val review = parseGameReview(payload)
                        Log.d(TAG, "REVIEW_SAVED: igdb=${review.igdbId}, recommended=${review.recommended}")
                        IncomingMessage.ReviewSaved(review)
                    }
                }

                MessageTypes.FEED_DATA -> {
                    val eventsArray = payload?.optJSONArray("events")
                    val hasMore = payload?.optBoolean("has_more", false) ?: false
                    Log.v(TAG, "FEED_DATA raw payload: events=${eventsArray?.length() ?: 0}, has_more=$hasMore")
                    val events = parseFeedEvents(eventsArray)
                    Log.d(TAG, "FEED_DATA parsed: ${events.size} events, hasMore=$hasMore")
                    events.forEachIndexed { i, e ->
                        Log.v(TAG, "  [$i] id=${e.id}, type=${e.type}, user=${e.user?.displayName}, title=${e.fallbackTitle}")
                    }
                    IncomingMessage.FeedData(events, hasMore)
                }

                MessageTypes.FEED_EVENT -> {
                    Log.v(TAG, "FEED_EVENT raw payload: $payload")
                    val event = payload?.let { parseFeedEvent(it) }
                    if (event != null) {
                        Log.d(TAG, "FEED_EVENT parsed: id=${event.id}, type=${event.type}, user=${event.user?.displayName}")
                        IncomingMessage.FeedEvent(event)
                    } else {
                        Log.w(TAG, "FEED_EVENT failed to parse")
                        null
                    }
                }

                MessageTypes.FEED_EVENT_UPDATED -> {
                    if (payload != null) {
                        val eventId = payload.getString("event_id")
                        val likeCount = payload.getInt("like_count")
                        val commentCount = payload.getInt("comment_count")
                        Log.d(TAG, "FEED_EVENT_UPDATED: eventId=$eventId, likes=$likeCount, comments=$commentCount")
                        IncomingMessage.FeedEventUpdated(eventId, likeCount, commentCount)
                    } else null
                }

                MessageTypes.FEED_COMMENT -> {
                    if (payload != null) {
                        val eventId = payload.getString("event_id")
                        val commentJson = payload.getJSONObject("comment")
                        Log.v(TAG, "FEED_COMMENT raw: eventId=$eventId, comment=$commentJson")
                        val comment = parseFeedComment(commentJson)
                        if (comment != null) {
                            Log.d(TAG, "FEED_COMMENT parsed: eventId=$eventId, commentId=${comment.id}, user=${comment.user?.displayName}")
                            IncomingMessage.FeedCommentReceived(eventId, comment)
                        } else {
                            Log.w(TAG, "FEED_COMMENT failed to parse comment")
                            null
                        }
                    } else null
                }

                MessageTypes.DEVICE_REVOKED -> {
                    val reason = payload?.optString("reason", "session_revoked") ?: "session_revoked"
                    Log.w(TAG, "Device session revoked: $reason")
                    shouldReconnect = false
                    onSessionRevoked?.invoke()
                    IncomingMessage.SessionRevoked(reason)
                }

                MessageTypes.ERROR -> {
                    val errorMsg = json.optString("error", null)
                        ?: payload?.optString("message", "Unknown error")
                        ?: "Unknown error"
                    val errorCode = payload?.optString("code", "error") ?: "error"
                    Log.e(TAG, "Server error: code=$errorCode, message=$errorMsg")

                    val refused = errorMsg == AUTH_REFUSED || errorCode == AUTH_REFUSED
                    if (refused) consecutiveAuthRefusals++
                    if (refused && consecutiveAuthRefusals >= AUTH_REFUSALS_BEFORE_LOGOUT) {
                        Log.w(TAG, "Authentication refused $consecutiveAuthRefusals times in a row, triggering logout")
                        shouldReconnect = false
                        onSessionRevoked?.invoke()
                        IncomingMessage.SessionRevoked(AUTH_REFUSED)
                    } else {
                        if (refused) Log.w(TAG, "Authentication refused, retrying before giving up the session")
                        IncomingMessage.Error(code = errorCode, message = errorMsg)
                    }
                }

                MessageTypes.REQUEST_GAME_DATA -> {
                    if (payload != null) {
                        val igdbId = payload.getLong("igdb_id")
                        val gameTitle = payload.getString("game_title")
                        val platform = payload.optString("platform", null)
                        val steamAppId = payload.optLong("steam_app_id", 0).takeIf { it != 0L }
                        val fieldsArray = payload.optJSONArray("fields")
                        val fields = if (fieldsArray != null) {
                            (0 until fieldsArray.length()).map { fieldsArray.getString(it) }
                        } else emptyList()
                        Log.d(TAG, "Server requesting game data: igdbId=$igdbId, steamAppId=$steamAppId, title=$gameTitle, fields=$fields")
                        IncomingMessage.RequestGameData(igdbId, gameTitle, platform, fields, steamAppId)
                    } else null
                }

                MessageTypes.DISCORD_TOKENS -> {
                    if (payload != null) {
                        IncomingMessage.DiscordTokens(
                            accessToken = payload.getString("access_token"),
                            tokenType = payload.optString("token_type", "Bearer"),
                            expiresIn = payload.optLong("expires_in", 3600)
                        )
                    } else null
                }

                MessageTypes.DISCORD_NOT_LINKED -> {
                    IncomingMessage.DiscordNotLinked
                }

                MessageTypes.EVENT_COMMENTS -> {
                    if (payload != null) {
                        val eventId = payload.getString("event_id")
                        val commentsArray = payload.optJSONArray("comments")
                        val comments = if (commentsArray != null) {
                            (0 until commentsArray.length()).mapNotNull { i ->
                                parseFeedComment(commentsArray.getJSONObject(i))
                            }
                        } else emptyList()
                        Log.d(TAG, "EVENT_COMMENTS: eventId=$eventId, count=${comments.size}")
                        IncomingMessage.EventCommentsData(eventId, comments)
                    } else null
                }

                MessageTypes.FAVORITE_FRIEND_UPDATED -> {
                    if (payload != null) {
                        IncomingMessage.FavoriteFriendUpdated(
                            friendId = payload.getString("friend_id"),
                            isFavorite = payload.getBoolean("is_favorite")
                        )
                    } else null
                }

                MessageTypes.SYNC_ACHIEVEMENT_UNLOCKS_RESULT -> {
                    if (payload != null) {
                        val idsArray = payload.optJSONArray("accepted_ra_ids")
                        val ids = if (idsArray != null) {
                            (0 until idsArray.length()).map { idsArray.getLong(it) }
                        } else emptyList()
                        Log.d(TAG, "Sync achievement unlocks result: ${ids.size} accepted")
                        _syncAchievementResult.tryEmit(ids)
                    }
                    null
                }

                MessageTypes.ACTIVE_GAMES_DATA -> {
                    val games = payload?.optJSONArray("games")
                    val rows = if (games == null) {
                        emptyList()
                    } else {
                        (0 until games.length()).mapNotNull { i ->
                            val row = games.optJSONObject(i) ?: return@mapNotNull null
                            val igdbId = row.optInt("igdb_id", 0).takeIf { it > 0 } ?: return@mapNotNull null
                            ActiveGameRow(
                                igdbId = igdbId,
                                lastPlayed = row.optString("last_played", "").takeIf { it.isNotEmpty() }
                            )
                        }
                    }
                    activeGamesReplies.tryEmit(rows)
                    null
                }

                MessageTypes.PLAY_SESSIONS_SYNCED -> {
                    if (payload != null) {
                        val resultsArray = payload.optJSONArray("results")
                        val results = if (resultsArray != null) {
                            (0 until resultsArray.length()).map { i ->
                                val obj = resultsArray.getJSONObject(i)
                                SessionSyncResult(
                                    startTime = obj.getString("start_time"),
                                    status = obj.getString("status"),
                                    reason = obj.optString("reason", null)
                                )
                            }
                        } else emptyList()
                        Log.d(TAG, "Play sessions synced: ${results.size} results")
                        scope.launch { _playSessionSyncResult.emit(results) }
                    }
                    null
                }

                MessageTypes.UNREAD_COUNT -> {
                    val count = payload?.optInt("count", 0) ?: 0
                    Log.d(TAG, "Unread count: $count")
                    IncomingMessage.UnreadCount(count)
                }

                MessageTypes.NOTIFICATION -> {
                    if (payload != null) {
                        val notifJson = payload.optJSONObject("notification")
                        val usersJson = payload.optJSONObject("users")
                        val notif = notifJson?.let { parseNotification(it) }
                        val users = parseUsersMap(usersJson)
                        if (notif != null) {
                            Log.d(TAG, "Notification received: id=${notif.id}, type=${notif.type}")
                            IncomingMessage.NotificationReceived(notif, users)
                        } else null
                    } else null
                }

                MessageTypes.NOTIFICATIONS -> {
                    if (payload != null) {
                        val notifArray = payload.optJSONArray("notifications")
                        val usersJson = payload.optJSONObject("users")
                        val hasMore = payload.optBoolean("has_more", false)
                        val notifications = parseNotificationsList(notifArray)
                        val users = parseUsersMap(usersJson)
                        Log.d(TAG, "Notifications data: ${notifications.size}, hasMore=$hasMore")
                        IncomingMessage.NotificationsData(notifications, users, hasMore)
                    } else null
                }

                MessageTypes.COMMUNITY_FEED_DATA -> {
                    if (payload != null) {
                        val eventsArray = payload.optJSONArray("events")
                        val hasMore = payload.optBoolean("has_more", false)
                        val events = parseFeedEvents(eventsArray)
                        Log.d(TAG, "COMMUNITY_FEED_DATA: ${events.size} events, hasMore=$hasMore")
                        IncomingMessage.CommunityFeedData(events, hasMore)
                    } else null
                }

                MessageTypes.COMMUNITY_FOLLOWS -> {
                    if (payload != null) {
                        val followsArray = payload.optJSONArray("follows")
                        val follows = parseCommunityFollows(followsArray)
                        Log.d(TAG, "COMMUNITY_FOLLOWS: ${follows.size} follows")
                        IncomingMessage.CommunityFollowsData(follows)
                    } else null
                }

                MessageTypes.COMMUNITY_FOLLOW_UPDATED -> {
                    if (payload != null) {
                        val followObj = payload.optJSONObject("follow") ?: payload
                        val follow = parseCommunityFollow(followObj)
                        if (follow != null) {
                            Log.d(TAG, "COMMUNITY_FOLLOW_UPDATED: igdbGameId=${follow.igdbGameId}")
                            IncomingMessage.CommunityFollowUpdated(follow)
                        } else null
                    } else null
                }

                MessageTypes.USER_SETTINGS_DATA -> {
                    if (payload != null) {
                        val settings = UserSettings(
                            communityAutoShare = payload.optBoolean("community_auto_share", true)
                        )
                        Log.d(TAG, "USER_SETTINGS: autoShare=${settings.communityAutoShare}")
                        IncomingMessage.UserSettingsData(settings)
                    } else null
                }

                MessageTypes.HIDDEN_GAMES -> {
                    _hiddenGames.value = HiddenGames(PrivateGameMarks.fromWire(payload))
                    null
                }

                MessageTypes.USER_PROFILE -> {
                    if (payload != null) {
                        try {
                            val userObj = payload.getJSONObject("user")
                            val user = parseUser(userObj)

                            val presenceObj = payload.optJSONObject("presence")
                            val presence = if (presenceObj != null) {
                                ProfilePresence(
                                    status = presenceObj.optString("status", "offline"),
                                    gameTitle = presenceObj.optString("game_title", null),
                                    gameIgdbId = if (presenceObj.has("game_igdb_id")) presenceObj.optInt("game_igdb_id") else null,
                                    deviceName = presenceObj.optString("device_name", null)
                                )
                            } else null

                            val dailyArray = payload.optJSONArray("daily_playtime")
                            val dailyPlaytime = if (dailyArray != null) {
                                (0 until dailyArray.length()).map { i ->
                                    val obj = dailyArray.getJSONObject(i)
                                    DailyPlaytime(
                                        date = obj.getString("date"),
                                        hours = obj.optDouble("hours", 0.0)
                                    )
                                }
                            } else emptyList()

                            val mostPlayedArray = payload.optJSONArray("most_played")
                            val mostPlayed = if (mostPlayedArray != null) {
                                (0 until mostPlayedArray.length()).map { i ->
                                    val obj = mostPlayedArray.getJSONObject(i)
                                    MostPlayedGame(
                                        igdbId = obj.getInt("igdb_id"),
                                        title = obj.getString("title"),
                                        coverThumb = obj.optString("cover_thumb", null),
                                        genre = obj.optString("genre", null),
                                        totalHours = obj.optDouble("total_hours", 0.0),
                                        sessionCount = obj.optInt("session_count", 0)
                                    )
                                }
                            } else emptyList()

                            val profile = UserProfileData(
                                user = user,
                                relationship = payload.optString("relationship", "self"),
                                memberSince = payload.optString("member_since", ""),
                                presence = presence,
                                totalPlayHours = payload.optDouble("total_play_hours", 0.0),
                                gameCount = payload.optInt("game_count", 0),
                                friendCount = payload.optInt("friend_count", 0),
                                topGenre = payload.optString("top_genre", null),
                                topPlatform = payload.optString("top_platform", null),
                                favoriteDecade = payload.optString("favorite_decade", null),
                                dailyPlaytime = dailyPlaytime,
                                mostPlayed = mostPlayed,
                                isFavorite = payload.optBoolean("is_favorite", false)
                            )
                            Log.d(TAG, "USER_PROFILE: ${user.username}, relationship=${profile.relationship}, hours=${profile.totalPlayHours}")
                            IncomingMessage.UserProfileReceived(profile)
                        } catch (e: Exception) {
                            Log.w(TAG, "Failed to parse user profile", e)
                            null
                        }
                    } else null
                }

                MessageTypes.STEAM_GAME_RESOLVED -> {
                    if (payload != null) {
                        val steamAppId = payload.getLong("steam_app_id")
                        val igdbId = payload.getLong("igdb_id")
                        val coverImageId = payload.optString("cover_image_id", null)
                        Log.d(TAG, "Steam game resolved: steamAppId=$steamAppId -> igdbId=$igdbId")
                        IncomingMessage.SteamGameResolved(steamAppId, igdbId, coverImageId)
                    } else null
                }

                MessageTypes.PONG -> {
                    lastPongReceivedAt = System.currentTimeMillis()
                    missedPongs = 0
                    if (BuildConfig.DEBUG) Log.v(TAG, "Pong received")
                    null
                }

                MessageTypes.NETPLAY_READY -> {
                    if (payload != null) {
                        IncomingMessage.NetplayReady(
                            NetplayReadyPayload(
                                sessionId = payload.getString("session_id"),
                                sessionKey = payload.getString("session_key"),
                                protocolVersion = payload.getInt("protocol_version")
                            )
                        )
                    } else null
                }

                MessageTypes.NETPLAY_JOIN_REQUESTED -> {
                    if (payload != null) {
                        val fromUser = payload.getJSONObject("from_user")
                        IncomingMessage.NetplayJoinRequested(
                            NetplayJoinRequestedPayload(
                                sessionId = payload.getString("session_id"),
                                fromUserId = fromUser.getString("id"),
                                fromUsername = fromUser.getString("username")
                            )
                        )
                    } else null
                }

                MessageTypes.NETPLAY_JOIN_DECLINED -> {
                    if (payload != null) {
                        IncomingMessage.NetplayJoinDeclined(
                            NetplayJoinDeclinedPayload(
                                sessionId = payload.getString("session_id"),
                                reason = payload.optString("reason", "declined")
                            )
                        )
                    } else null
                }

                MessageTypes.NETPLAY_PEER_CANDIDATES -> {
                    if (payload != null) {
                        val candidates = parseNetplayCandidates(payload.optJSONArray("candidates"))
                        IncomingMessage.NetplayPeerCandidates(
                            NetplayPeerCandidatesPayload(
                                sessionId = payload.getString("session_id"),
                                peerUserId = payload.getString("peer_user_id"),
                                candidates = candidates
                            )
                        )
                    } else null
                }

                MessageTypes.NETPLAY_PUNCH_START -> {
                    if (payload != null) {
                        IncomingMessage.NetplayPunchStart(
                            NetplayPunchStartPayload(
                                sessionId = payload.getString("session_id"),
                                startAtUnixMs = payload.getLong("start_at_unix_ms"),
                                serverNowUnixMs = payload.getLong("server_now_unix_ms")
                            )
                        )
                    } else null
                }

                MessageTypes.NETPLAY_HANDSHAKE_FAILED -> {
                    if (payload != null) {
                        IncomingMessage.NetplayHandshakeFailed(
                            NetplayHandshakeFailedPayload(
                                sessionId = payload.getString("session_id"),
                                reason = payload.optString("reason", "unknown")
                            )
                        )
                    } else null
                }

                MessageTypes.NETPLAY_KICKED -> {
                    if (payload != null) {
                        IncomingMessage.NetplayKicked(
                            NetplayKickedPayload(
                                sessionId = payload.getString("session_id"),
                                reason = payload.optString("reason", null)
                            )
                        )
                    } else null
                }

                MessageTypes.NETPLAY_SESSION_ENDED -> {
                    if (payload != null) {
                        IncomingMessage.NetplaySessionEnded(
                            NetplaySessionEndedPayload(
                                sessionId = payload.getString("session_id"),
                                reason = payload.optString("reason", null)
                            )
                        )
                    } else null
                }

                MessageTypes.NETPLAY_GUEST_LEFT -> {
                    if (payload != null) {
                        IncomingMessage.NetplayGuestLeft(
                            NetplayGuestLeftPayload(
                                sessionId = payload.getString("session_id"),
                                guestId = payload.getString("guest_id"),
                                reason = payload.optString("reason", null)
                            )
                        )
                    } else null
                }

                MessageTypes.NETPLAY_ROOM_INVITE ->
                    payload?.let { IncomingMessage.NetplayInvite(NetplayRoomJson.invite(it).toPayload()) }

                MessageTypes.NETPLAY_INVITE -> {
                    if (payload != null) {
                        val igdb = if (payload.has("game_igdb_id") && !payload.isNull("game_igdb_id")) {
                            payload.getInt("game_igdb_id")
                        } else null
                        IncomingMessage.NetplayInvite(
                            NetplayInvitePayload(
                                sessionId = payload.getString("session_id"),
                                hostUserId = payload.getString("host_user_id"),
                                hostUsername = payload.getString("host_username"),
                                gameTitle = payload.getString("game_title"),
                                gameIgdbId = igdb,
                                coreId = payload.getString("core_id"),
                                romHashPrefix = payload.getString("rom_hash_prefix"),
                                coreHash = payload.getString("core_hash"),
                                protocolVersion = payload.getInt("protocol_version")
                            )
                        )
                    } else null
                }

                else -> IncomingMessage.Raw(type, payload?.toString() ?: "{}")
            }

            message?.let {
                scope.launch {
                    _incomingMessages.emit(it)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse message", e)
        }
    }

    fun send(type: String, payload: Map<String, Any?>): Boolean {
        val json = JSONObject().apply {
            put("type", type)
            put("payload", JSONObject(payload))
        }
        val sent = sendText(json.toString())
        if (!sent) {
            Log.w(TAG, "Failed to send message: $type (webSocket=${webSocket != null})")
        }
        return sent
    }

    internal fun authMessage(token: String): JSONObject = JSONObject().apply {
        put("type", "auth")
        put("token", token)
        put("app_version", BuildConfig.VERSION_NAME)
        fingerprint.apkSigningCertHash.takeIf { it.isNotEmpty() }?.let { put("apk_signing_cert_hash", it) }
    }

    private fun sendDeviceRegistration() {
        Log.d(TAG, "Sending device registration: model=$deviceModel, manufacturer=$deviceManufacturer")
        send(MessageTypes.REGISTER_DEVICE, mapOf(
            "device_id" to deviceId,
            "device_manufacturer" to deviceManufacturer,
            "device_model" to deviceModel
        ))
    }

    fun sendQuayPassAvatar(sparseBase64: String, rasterPngBase64: String): Boolean {
        return send(
            MessageTypes.SET_QUAYPASS_AVATAR,
            mapOf("avatar" to sparseBase64, "raster" to rasterPngBase64)
        )
    }

    fun requestQuayPassAvatar() {
        send(MessageTypes.GET_QUAYPASS_AVATAR, emptyMap())
    }

    fun requestQuayPassMessage() {
        send(MessageTypes.GET_QUAYPASS_MESSAGE, emptyMap())
    }

    fun sendQuayPassMessage(message: String): Boolean {
        return send(MessageTypes.SET_QUAYPASS_MESSAGE, mapOf("message" to message))
    }

    fun reportQuayPassEncounter(
        peerAccountId: String,
        credentialBase64: String,
        attestationBase64: String,
        nonceBase64: String,
        tsSecs: Long,
        cardMessage: String?,
        cardIgdbId: Long?,
        cardAvatarPngBase64: String?
    ): Boolean {
        val peerCard = buildMap<String, Any> {
            cardMessage?.let { put("message", it) }
            cardIgdbId?.let { put("igdb_id", it) }
            cardAvatarPngBase64?.let { put("avatar", it) }
        }
        val payload = mapOf(
            "peer_account_id" to peerAccountId,
            "credential" to credentialBase64,
            "attestation" to attestationBase64,
            "nonce" to nonceBase64,
            "ts" to tsSecs,
            "peer_card" to peerCard
        )
        return send(MessageTypes.REPORT_QUAYPASS_ENCOUNTER, payload)
    }

    fun requestQuayPassBalance(): Boolean = send(MessageTypes.GET_QUAYPASS_BALANCE, emptyMap())

    fun requestQuayPassCheckins(limit: Int? = null, beforeId: String? = null): Boolean {
        val payload = buildMap<String, Any> {
            limit?.let { put("limit", it) }
            beforeId?.let { put("before_id", it) }
        }
        return send(MessageTypes.GET_QUAYPASS_CHECKINS, payload)
    }

    private fun parseCheckin(obj: JSONObject?): QuayPassCheckin? {
        if (obj == null) return null
        val userId = obj.optString("user_id", "").takeIf { it.isNotEmpty() } ?: return null
        val lastMet = parseIsoEpoch(obj.optString("last_met_at", null)) ?: return null
        val firstMet = parseIsoEpoch(obj.optString("first_met_at", null)) ?: lastMet
        val lastPlayed = obj.optJSONObject("last_played")
        return QuayPassCheckin(
            userId = userId,
            username = obj.optString("username", ""),
            displayName = obj.optString("display_name", null)?.takeIf { it.isNotEmpty() },
            avatarColor = obj.optString("avatar_color", null)?.takeIf { it.isNotEmpty() },
            avatarPng = obj.optString("avatar", null)?.takeIf { it.isNotEmpty() },
            message = obj.optString("message", null)?.takeIf { it.isNotEmpty() },
            lastGameIgdbId = lastPlayed?.optLong("igdb_id")?.takeIf { it > 0 },
            lastGameTitle = lastPlayed?.optString("title", null)?.takeIf { !it.isNullOrEmpty() },
            coverThumbUrl = lastPlayed?.optString("cover_thumb_url", null)?.takeIf { !it.isNullOrEmpty() },
            firstMetAtEpochSec = firstMet,
            lastMetAtEpochSec = lastMet,
            passCount = obj.optInt("pass_count", 1).coerceAtLeast(1),
            isFriend = obj.optBoolean("is_friend", false),
            isBlocked = obj.optBoolean("is_blocked", false),
            requestSent = obj.optBoolean("request_sent", false),
            requestReceived = obj.optBoolean("request_received", false)
        )
    }

    private fun parseIsoEpoch(value: String?): Long? =
        value?.takeIf { it.isNotEmpty() }?.let { runCatching { Instant.parse(it).epochSecond }.getOrNull() }

    /**
     * [gameTitle] carries the watched title too, so a receiver that knows nothing about [media]
     * still renders the label it always did. [media] is what a cover can be looked up from.
     */
    fun sendPresence(
        status: PresenceStatus,
        gameIgdbId: Int? = null,
        gameTitle: String? = null,
        deviceName: String? = null,
        media: MediaPresence? = null,
        externalNetplay: ExternalNetplay? = null,
        gameFields: Map<String, Any> = emptyMap()
    ): Boolean {
        return send(MessageTypes.SET_PRESENCE, mapOf(
            "status" to status.value,
            "game_igdb_id" to gameIgdbId,
            "game_title" to gameTitle,
            "device_name" to deviceName,
            "external_netplay" to externalNetplay?.toWire(),
            "media_kind" to media?.kind?.value,
            "media_title" to media?.title,
            "media_year" to media?.year,
            "media_tmdb_id" to media?.tmdbId,
            "media_imdb_id" to media?.imdbId,
            "media_tvdb_id" to media?.tvdbId
        ) + gameFields)
    }

    fun syncPlaySessions(sessions: List<PlaySessionPayload>) {
        send(MessageTypes.SYNC_PLAY_SESSIONS, mapOf(
            "sessions" to sessions.map { it.toMap() }
        ))
    }

    fun syncAchievementUnlocks(igdbId: Long?, raGameId: Long?, gameTitle: String, unlocks: List<Map<String, Any?>>): Boolean {
        return send(MessageTypes.SYNC_ACHIEVEMENT_UNLOCKS, mapOf(
            "igdb_id" to igdbId,
            "ra_game_id" to raGameId,
            "game_title" to gameTitle,
            "unlocks" to unlocks
        ))
    }

    fun requestDiscordTokens() {
        val json = JSONObject().apply {
            put("type", MessageTypes.REQUEST_DISCORD_TOKENS)
        }
        webSocket?.send(json.toString())
    }

    fun sendResolveSteamGame(steamAppId: Long, title: String? = null, releaseYear: Int? = null): Boolean {
        return send(MessageTypes.RESOLVE_STEAM_GAME, buildMap {
            put("steam_app_id", steamAppId)
            if (title != null) put("title", title)
            if (releaseYear != null) put("release_year", releaseYear)
        })
    }

    fun sendPrivateGameChange(change: PrivateGameChange, gameTitle: String?): Boolean {
        val type = if (change.isHide) MessageTypes.HIDE_GAME else MessageTypes.UNHIDE_GAME
        val title = gameTitle?.let { mapOf("game_title" to it) }.orEmpty()
        return send(type, change.game.toWire() + title)
    }

    fun sendGetHiddenGames(): Boolean {
        return send(MessageTypes.GET_HIDDEN_GAMES, emptyMap())
    }

    fun getFriendCode() {
        val json = JSONObject().apply {
            put("type", MessageTypes.GET_FRIEND_CODE)
        }
        val sent = webSocket?.send(json.toString()) ?: false
        Log.d(TAG, "getFriendCode: sent=$sent, webSocket=${webSocket != null}")
    }

    fun regenerateFriendCode(): Boolean =
        send(MessageTypes.REGENERATE_FRIEND_CODE, emptyMap())

    fun addFriendByCode(code: String): Boolean =
        send(MessageTypes.LOOKUP_FRIEND_CODE, mapOf("code" to code))

    fun sendFriendRequest(userId: String): Boolean {
        return send(MessageTypes.SEND_FRIEND_REQ, mapOf("user_id" to userId))
    }

    fun acceptFriend(userId: String): Boolean {
        return send(MessageTypes.ACCEPT_FRIEND, mapOf("user_id" to userId))
    }

    fun removeFriend(userId: String): Boolean {
        return send(MessageTypes.REMOVE_FRIEND, mapOf("user_id" to userId))
    }

    fun getFeed(limit: Int? = null, beforeId: String? = null, userId: String? = null): Boolean {
        Log.d(TAG, "getFeed: limit=$limit, beforeId=$beforeId, userId=$userId")
        val payload = mutableMapOf<String, Any?>()
        if (limit != null) payload["limit"] = limit
        if (beforeId != null) payload["before_id"] = beforeId
        if (userId != null) payload["user_id"] = userId

        val json = JSONObject().apply {
            put("type", MessageTypes.GET_FEED)
            if (payload.isNotEmpty()) put("payload", JSONObject(payload))
        }
        Log.v(TAG, "getFeed sending: $json")
        return webSocket?.send(json.toString()) ?: false
    }

    fun getReviewSummary(igdbId: Int): Boolean =
        send(MessageTypes.GET_REVIEW_SUMMARY, mapOf("igdb_id" to igdbId))

    fun getFriendsPlayTime(igdbId: Int): Boolean =
        send(MessageTypes.GET_FRIENDS_PLAY_TIME, mapOf("igdb_id" to igdbId))

    /**
     * Omits `audience` deliberately, which asks for both lists: the friends block on the first
     * page and the public list under the cursor.
     */
    fun getGameReviews(igdbId: Int, cursor: String? = null, limit: Int? = null): Boolean {
        val payload = mutableMapOf<String, Any?>("igdb_id" to igdbId)
        if (cursor != null) payload["cursor"] = cursor
        if (limit != null) payload["limit"] = limit
        return send(MessageTypes.GET_GAME_REVIEWS, payload)
    }

    /**
     * Play time is attached by the server; an absent body means the verdict stands alone.
     */
    fun upsertReview(igdbId: Int, recommended: Boolean, body: String?, visibility: String): Boolean =
        send(MessageTypes.UPSERT_REVIEW, buildMap {
            put("igdb_id", igdbId)
            put("recommended", recommended)
            if (body != null) put("body", body)
            put("visibility", visibility)
        })

    fun deleteReview(igdbId: Int): Boolean =
        send(MessageTypes.DELETE_REVIEW, mapOf("igdb_id" to igdbId))

    fun likeEvent(eventId: String): Boolean {
        Log.d(TAG, "likeEvent: eventId=$eventId")
        return send(MessageTypes.LIKE_EVENT, mapOf("event_id" to eventId))
    }

    fun commentEvent(eventId: String, content: String): Boolean {
        Log.d(TAG, "commentEvent: eventId=$eventId, content=${content.take(50)}")
        return send(MessageTypes.COMMENT_EVENT, mapOf(
            "event_id" to eventId,
            "content" to content
        ))
    }

    fun getEventComments(eventId: String) {
        Log.d(TAG, "getEventComments: eventId=$eventId")
        send(MessageTypes.GET_EVENT_COMMENTS, mapOf("event_id" to eventId))
    }

    fun getNotifications(limit: Int? = null, before: String? = null): Boolean {
        val payload = mutableMapOf<String, Any?>()
        if (limit != null) payload["limit"] = limit
        if (before != null) payload["before"] = before
        val json = JSONObject().apply {
            put("type", MessageTypes.GET_NOTIFICATIONS)
            if (payload.isNotEmpty()) put("payload", JSONObject(payload))
        }
        return webSocket?.send(json.toString()) ?: false
    }

    fun requestUserProfile(userId: String? = null): Boolean {
        Log.d(TAG, "requestUserProfile: userId=$userId")
        val payload = mutableMapOf<String, Any?>()
        if (userId != null) payload["user_id"] = userId
        val json = JSONObject().apply {
            put("type", MessageTypes.GET_USER_PROFILE)
            if (payload.isNotEmpty()) put("payload", JSONObject(payload))
        }
        return webSocket?.send(json.toString()) ?: false
    }

    fun markNotificationRead(notificationId: String? = null, eventId: String? = null, type: String? = null): Boolean {
        val payload = mutableMapOf<String, Any?>()
        if (notificationId != null) payload["notification_id"] = notificationId
        if (eventId != null) payload["event_id"] = eventId
        if (type != null) payload["type"] = type
        return send(MessageTypes.MARK_NOTIFICATION_READ, payload)
    }

    fun markAllNotificationsRead(): Boolean =
        send(MessageTypes.MARK_ALL_READ, emptyMap())

    fun getEvent(eventId: String) {
        send(MessageTypes.GET_EVENT, mapOf("event_id" to eventId))
    }

    fun deleteComment(commentId: String) {
        Log.d(TAG, "deleteComment: commentId=$commentId")
        send(MessageTypes.DELETE_COMMENT, mapOf("comment_id" to commentId))
    }

    fun hideEvent(eventId: String): Boolean {
        Log.d(TAG, "hideEvent: eventId=$eventId")
        return send(MessageTypes.HIDE_EVENT, mapOf("event_id" to eventId))
    }

    fun toggleFavoriteFriend(friendId: String): Boolean {
        return send(MessageTypes.TOGGLE_FAVORITE_FRIEND, mapOf("friend_id" to friendId))
    }

    fun reportEvent(eventId: String, reason: String? = null): Boolean {
        Log.d(TAG, "reportEvent: eventId=$eventId, reason=$reason")
        return send(MessageTypes.REPORT_EVENT, buildMap {
            put("event_id", eventId)
            if (reason != null) put("reason", reason)
        })
    }

    fun sendGameData(
        igdbId: Long,
        gameTitle: String,
        developer: String?,
        releaseYear: Int?,
        genre: String?,
        description: String?,
        coverThumbBase64: String?,
        gradientColors: String?
    ) {
        Log.d(TAG, "sendGameData: igdbId=$igdbId, title=$gameTitle, hasCover=${coverThumbBase64 != null}")
        send(MessageTypes.GAME_DATA, mapOf(
            "igdb_id" to igdbId,
            "game_title" to gameTitle,
            "developer" to developer,
            "release_year" to releaseYear,
            "genre" to genre,
            "description" to description,
            "cover_thumb" to coverThumbBase64,
            "gradient_colors" to gradientColors
        ))
    }

    fun createFeedEvent(
        eventType: String,
        igdbId: Long?,
        gameTitle: String,
        data: Map<String, Any?>,
        gameIds: GameIds,
        occurredAt: String? = null,
        androidFacts: AndroidEntryFacts = AndroidEntryFacts.NONE
    ): Boolean {
        return send(MessageTypes.CREATE_FEED_EVENT, buildMap {
            put("event_type", eventType)
            put("igdb_id", igdbId)
            putAll(gameIds.toWire())
            putAll(androidFacts.toWire())
            put("game_title", gameTitle)
            put("data", JSONObject(data))
            if (occurredAt != null) put("occurred_at", occurredAt)
        })
    }

    fun createDoodle(
        canvasSize: Int,
        data: String,
        caption: String?,
        igdbId: Int?,
        gameTitle: String?
    ): Boolean {
        Log.d(TAG, "createDoodle: size=$canvasSize, dataLen=${data.length}, caption=${caption?.take(20)}")
        return send(MessageTypes.CREATE_DOODLE, mapOf(
            "canvas_size" to canvasSize,
            "data" to data,
            "caption" to caption,
            "igdb_id" to igdbId,
            "game_title" to gameTitle
        ))
    }

    fun createPost(
        body: String,
        canvasSize: Int? = null,
        doodleData: String? = null,
        igdbId: Int? = null,
        gameTitle: String? = null,
        public: Boolean = false
    ): Boolean {
        Log.d(TAG, "createPost: bodyLen=${body.length}, hasDoodle=${doodleData != null}, igdbId=$igdbId, public=$public")
        return send(MessageTypes.CREATE_POST, buildMap {
            put("body", body)
            if (canvasSize != null) put("canvas_size", canvasSize)
            if (doodleData != null) put("doodle_data", doodleData)
            if (igdbId != null) put("igdb_id", igdbId)
            if (gameTitle != null) put("game_title", gameTitle)
            put("public", public)
        })
    }

    fun followCommunity(igdbGameId: Int, isPrivate: Boolean = false, anonymous: Boolean = false): Boolean =
        send(MessageTypes.FOLLOW_COMMUNITY, mapOf(
            "igdb_game_id" to igdbGameId,
            "private" to isPrivate,
            "anonymous" to anonymous
        ))

    fun unfollowCommunity(igdbGameId: Int): Boolean =
        send(MessageTypes.UNFOLLOW_COMMUNITY, mapOf("igdb_game_id" to igdbGameId))

    fun updateCommunityFollow(igdbGameId: Int, isPrivate: Boolean, anonymous: Boolean): Boolean =
        send(MessageTypes.UPDATE_COMMUNITY_FOLLOW, mapOf(
            "igdb_game_id" to igdbGameId,
            "private" to isPrivate,
            "anonymous" to anonymous
        ))

    fun getCommunityFeed(igdbGameId: Int? = null, limit: Int? = null, beforeId: String? = null): Boolean {
        val payload = mutableMapOf<String, Any?>()
        if (igdbGameId != null) payload["igdb_game_id"] = igdbGameId
        if (limit != null) payload["limit"] = limit
        if (beforeId != null) payload["before_id"] = beforeId
        val json = JSONObject().apply {
            put("type", MessageTypes.GET_COMMUNITY_FEED)
            if (payload.isNotEmpty()) put("payload", JSONObject(payload))
        }
        return webSocket?.send(json.toString()) ?: false
    }

    fun getCommunityFollows() {
        send(MessageTypes.GET_COMMUNITY_FOLLOWS, emptyMap())
    }

    fun getUserSettings() {
        send(MessageTypes.GET_USER_SETTINGS, emptyMap())
    }

    fun updateUserSettings(communityAutoShare: Boolean? = null): Boolean {
        val payload = mutableMapOf<String, Any?>()
        if (communityAutoShare != null) payload["community_auto_share"] = communityAutoShare
        return send(MessageTypes.UPDATE_USER_SETTINGS, payload)
    }

    fun allowFriendsOfFriends(): Boolean =
        send(MessageTypes.UPDATE_USER_SETTINGS, mapOf("netplay_friends_of_friends" to true))

    fun updateEventVisibility(eventId: String, public: Boolean): Boolean =
        send(MessageTypes.UPDATE_EVENT_VISIBILITY, mapOf(
            "event_id" to eventId,
            "public" to public
        ))

    data class PlaySessionPayload(
        val userId: String,
        val deviceId: String,
        val deviceManufacturer: String,
        val deviceModel: String,
        val igdbId: Long?,
        val gameTitle: String,
        val platformSlug: String,
        val startTime: String,
        val endTime: String,
        val continued: Boolean,
        val standbyMs: Long = 0,
        val activePlayMs: Long = 0,
        val playTimeMeasured: Boolean = false,
        val gameIds: GameIds = GameIds.NONE,
        val androidFacts: AndroidEntryFacts = AndroidEntryFacts.NONE,
        val utcOffsetMinutes: Int? = null
    ) {
        fun toMap(): Map<String, Any?> = gameIds.toWire() + androidFacts.toWire() + listOfNotNull(utcOffsetMinutes?.let { UTC_OFFSET to it }) + mapOf(
            "user_id" to userId,
            "device_id" to deviceId,
            "device_manufacturer" to deviceManufacturer,
            "device_model" to deviceModel,
            "igdb_id" to igdbId,
            "game_title" to gameTitle,
            "platform_slug" to platformSlug,
            "start_time" to startTime,
            "end_time" to endTime,
            "continued" to continued,
            "standby_ms" to standbyMs,
            "active_play_ms" to activePlayMs,
            "play_time_measured" to playTimeMeasured
        )

        companion object {
            const val UTC_OFFSET = "utc_offset_minutes"

            fun utcOffsetAt(time: Instant, zone: ZoneId = ZoneId.systemDefault()): Int =
                zone.rules.getOffset(time).totalSeconds / 60
        }
    }

    private fun startHeartbeat() {
        heartbeatJob?.cancel()
        lastPongReceivedAt = System.currentTimeMillis()
        missedPongs = 0
        heartbeatJob = scope.launch {
            Log.d(TAG, "Heartbeat started (interval=${HEARTBEAT_INTERVAL_MS}ms, timeout=${PONG_TIMEOUT_MS}ms)")
            while (true) {
                delay(HEARTBEAT_INTERVAL_MS)

                val elapsed = System.currentTimeMillis() - lastPongReceivedAt
                if (elapsed > HEARTBEAT_INTERVAL_MS + PONG_TIMEOUT_MS) {
                    missedPongs++
                    Log.w(TAG, "Heartbeat: pong overdue by ${elapsed}ms (missed=$missedPongs). Forcing reconnect.")
                    webSocket?.cancel()
                    webSocket = null
                    scheduleReconnect()
                    _connectionState.value = ConnectionState.Failed(SocialFailure.TIMED_OUT, "Heartbeat timeout")
                    return@launch
                }

                val sent = sendPing()
                Log.d(TAG, "Heartbeat: ping sent=$sent, lastPong=${elapsed}ms ago, missed=$missedPongs")

                if (!sent) {
                    Log.w(TAG, "Heartbeat: ping send failed, connection likely dead. Forcing reconnect.")
                    webSocket?.cancel()
                    webSocket = null
                    scheduleReconnect()
                    _connectionState.value = ConnectionState.Failed(SocialFailure.UNREACHABLE, "Heartbeat send failed")
                    return@launch
                }
            }
        }
    }

    private fun stopHeartbeat() {
        heartbeatJob?.cancel()
        heartbeatJob = null
        Log.d(TAG, "Heartbeat stopped")
    }

    private fun sendPing(): Boolean {
        val json = JSONObject().apply {
            put("type", MessageTypes.PING)
        }
        return webSocket?.send(json.toString()) ?: false
    }

    private fun scheduleReconnect() {
        if (!shouldReconnect || paused) return

        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            val delayMs = reconnectPause.next()
            Log.d(TAG, "Scheduling reconnect in ${delayMs}ms")
            delay(delayMs)
            if (isUpOrConnecting()) return@launch
            connectInternal()
        }
    }

    /**
     * Closes the connection and keeps it closed until [resume]. The sign-in is kept.
     */
    fun pause() {
        if (paused) return
        paused = true
        Log.d(TAG, "Connection paused")
        reconnectJob?.cancel()
        stopHeartbeat()
        val socket = webSocket
        webSocket = null
        if (isConnected()) socket?.close(1000, "Paused") else socket?.cancel()
        _connectionState.update { ConnectionState.Disconnected }
    }

    fun resume() {
        if (!paused) return
        paused = false
        Log.d(TAG, "Connection resumed")
        reconnectIfNeeded()
    }

    fun reconnectIfNeeded() {
        if (sessionToken == null || paused) return
        if (isUpOrConnecting()) return
        Log.d(TAG, "Proactive reconnect triggered (state=${_connectionState.value})")
        reconnectJob?.cancel()
        reconnectPause.reset()
        connectInternal()
    }

    /**
     * Connects again, or leaves it to the pause that is already running.
     */
    fun reconnectUnlessWaiting() {
        if (reconnectJob?.isActive != true) reconnectIfNeeded()
    }

    fun disconnect() {
        shouldReconnect = false
        stopHeartbeat()
        webSocket?.close(1000, "User disconnect")
        webSocket = null
        sessionToken = null
        _hiddenGames.value = null
        _connectionState.value = ConnectionState.Disconnected
    }

    fun isConnected(): Boolean = _connectionState.value == ConnectionState.Connected

    private fun isUpOrConnecting(): Boolean = when (_connectionState.value) {
        ConnectionState.Connected, ConnectionState.Connecting, ConnectionState.Reconnecting -> true
        else -> false
    }

    private fun parseGameIgdbId(presence: JSONObject): Int? =
        presence.optInt("game_igdb_id", 0).takeIf { it > 0 }

    private fun parseFriendsList(array: org.json.JSONArray?): List<Friend> {
        if (array == null) return emptyList()
        return (0 until array.length()).mapNotNull { i ->
            try {
                val obj = array.getJSONObject(i)
                val userObj = obj.getJSONObject("user")
                val presenceObj = obj.optJSONObject("presence")
                val gameTitle = presenceObj?.optString("game_title", null)
                    ?.takeIf { it.isNotEmpty() }
                val netplay = presenceObj?.optJSONObject("netplay_session")?.let {
                    parseNetplaySession(it)
                } ?: parseNetplayRoom(presenceObj?.optJSONObject("netplay_room"))
                val gameInfo = if (gameTitle != null || netplay != null) {
                    PresenceGameInfo(
                        title = gameTitle ?: netplay?.gameTitle ?: "",
                        coverThumb = null,
                        netplaySession = netplay,
                        igdbId = presenceObj?.let(::parseGameIgdbId),
                        externalNetplay = parseExternalNetplay(presenceObj?.optJSONObject("external_netplay"))
                    )
                } else null

                Friend(
                    id = userObj.getString("id"),
                    username = userObj.getString("username"),
                    displayName = userObj.getString("display_name"),
                    avatarColor = userObj.getString("avatar_color"),
                    status = obj.getString("status"),
                    requestSent = obj.optBoolean("request_sent", false),
                    requestReceived = obj.optBoolean("request_received", false),
                    presence = presenceObj?.let {
                        PresenceStatus.fromValue(it.optString("status", "offline"))
                    },
                    currentGame = gameInfo,
                    deviceName = presenceObj?.optString("device_name", null),
                    isFavorite = obj.optBoolean("is_favorite", false),
                    quayPassAvatar = userObj.optString("quaypass_avatar_raster", null)?.takeIf { it.isNotEmpty() }
                        ?: obj.optString("quaypass_avatar_raster", null)?.takeIf { it.isNotEmpty() },
                    avatarUrl = userObj.optString("avatar_url").takeIf { it.isNotBlank() }
                )
            } catch (e: Exception) {
                Log.w(TAG, "Failed to parse friend", e)
                null
            }
        }
    }

    private fun parseCollectionsList(array: org.json.JSONArray?): List<CollectionSummary> {
        if (array == null) return emptyList()
        return (0 until array.length()).mapNotNull { i ->
            try {
                val obj = array.getJSONObject(i)
                CollectionSummary(
                    id = obj.getString("id"),
                    ownerId = obj.getString("owner_id"),
                    ownerName = obj.getString("owner_name"),
                    name = obj.getString("name"),
                    description = obj.optString("description", null),
                    gameCount = obj.optInt("game_count", 0)
                )
            } catch (e: Exception) {
                Log.w(TAG, "Failed to parse collection", e)
                null
            }
        }
    }

    private fun parseGameReviewsPage(payload: JSONObject): GameReviewsPage = GameReviewsPage(
        igdbId = payload.optInt("igdb_id"),
        friends = parseGameReviews(payload.optJSONArray("friends")),
        public = parseGameReviews(payload.optJSONArray("public")),
        nextCursor = payload.optString("next_cursor").takeIf { it.isNotEmpty() },
        hasMore = payload.optBoolean("has_more", false),
        users = parseUserRefs(payload.optJSONObject("users")),
        sentiment = parseGameSentiment(payload.optJSONObject("sentiment")),
        myReview = payload.optJSONObject("my_review")?.let { parseGameReview(it) }
    )

    private fun parseGameReviews(array: org.json.JSONArray?): List<GameReview> {
        if (array == null) return emptyList()
        return (0 until array.length()).mapNotNull { i ->
            try {
                parseGameReview(array.getJSONObject(i))
            } catch (e: Exception) {
                Log.w(TAG, "Failed to parse review", e)
                null
            }
        }
    }

    private fun parseGameReview(obj: JSONObject): GameReview = GameReview(
        userId = obj.getString("user_id"),
        igdbId = obj.optInt("igdb_id"),
        recommended = obj.optBoolean("recommended", false),
        body = obj.optString("body").takeIf { it.isNotEmpty() },
        visibility = obj.optString("visibility", GameReview.VISIBILITY_PUBLIC),
        playMinutes = obj.optInt("play_minutes"),
        createdAt = obj.optString("created_at"),
        updatedAt = obj.optString("updated_at"),
        isFriend = obj.optBoolean("is_friend", false),
        helpfulCount = obj.optInt("helpful_count"),
        unhelpfulCount = obj.optInt("unhelpful_count"),
        myStance = obj.optString("my_stance").takeIf { it.isNotEmpty() }
    )

    private fun parseGameSentiment(obj: JSONObject?): GameSentiment {
        if (obj == null) return GameSentiment.EMPTY
        return GameSentiment(
            allTime = parseReviewSentiment(obj.optJSONObject("all_time")),
            recent = parseReviewSentiment(obj.optJSONObject("recent"))
        )
    }

    private fun parseReviewSentiment(obj: JSONObject?): ReviewSentiment {
        if (obj == null) return ReviewSentiment.EMPTY
        return ReviewSentiment(
            total = obj.optInt("total"),
            positive = obj.optInt("positive"),
            percent = if (obj.has("percent") && !obj.isNull("percent")) obj.optInt("percent") else null
        )
    }

    private fun parseUserRefs(obj: JSONObject?): Map<String, SocialUser> {
        if (obj == null) return emptyMap()
        return obj.keys().asSequence().mapNotNull { key ->
            val entry = obj.optJSONObject(key) ?: return@mapNotNull null
            key to parseUserRef(entry, key)
        }.toMap()
    }

    private fun parseFeedEvents(array: org.json.JSONArray?): List<FeedEventDto> {
        if (array == null) return emptyList()
        return (0 until array.length()).mapNotNull { i ->
            try {
                parseFeedEvent(array.getJSONObject(i))
            } catch (e: Exception) {
                Log.w(TAG, "Failed to parse feed event", e)
                null
            }
        }
    }

    private fun parseFeedEvent(obj: JSONObject): FeedEventDto? {
        return try {
            val user = obj.optJSONObject("user")?.let { parseUser(it) }
            val payloadObj = obj.optJSONObject("payload")
            val payload = payloadObj?.let { jsonObjectToMap(it) }
            val game = obj.optJSONObject("game")?.let { parseGameInfo(it) }
            val commentsArray = obj.optJSONArray("comments")
            val comments = if (commentsArray != null) {
                (0 until commentsArray.length()).mapNotNull { i ->
                    parseFeedComment(commentsArray.getJSONObject(i))
                }
            } else emptyList()

            FeedEventDto(
                id = obj.getString("id"),
                userId = obj.getString("user_id"),
                user = user,
                type = obj.getString("type"),
                payload = payload,
                igdbId = obj.optInt("igdb_id", -1).takeIf { it != -1 },
                raGameId = obj.optInt("ra_game_id", -1).takeIf { it != -1 },
                fallbackTitle = obj.optString("fallback_title", ""),
                game = game,
                createdAt = obj.getString("created_at"),
                hidden = obj.optBoolean("hidden", false),
                likeCount = obj.optInt("like_count", 0),
                commentCount = obj.optInt("comment_count", 0),
                isLikedByMe = obj.optBoolean("is_liked_by_me", false),
                comments = comments
            )
        } catch (e: Exception) {
            Log.w(TAG, "Failed to parse feed event", e)
            null
        }
    }

    private fun parseGameInfo(obj: JSONObject): FeedGameInfo {
        return FeedGameInfo(
            id = obj.optString("id", null),
            igdbId = obj.optInt("igdb_id", -1).takeIf { it != -1 },
            title = obj.optString("title", null),
            platform = obj.optString("platform", null),
            coverThumb = obj.optString("cover_thumb", null),
            gradientColors = obj.optString("gradient_colors", null)
        )
    }

    private fun parseFeedComment(obj: JSONObject): FeedComment? {
        return try {
            val user = obj.optJSONObject("user")?.let { parseUser(it) }
            FeedComment(
                id = obj.getString("id"),
                eventId = obj.getString("event_id"),
                userId = obj.getString("user_id"),
                user = user,
                content = obj.getString("content"),
                createdAt = obj.getString("created_at")
            )
        } catch (e: Exception) {
            Log.w(TAG, "Failed to parse feed comment", e)
            null
        }
    }

    private fun parseUser(obj: JSONObject): SocialUser = parseUserRef(obj, obj.getString("id"))

    private fun parseUserRef(obj: JSONObject, id: String): SocialUser {
        val username = obj.optString("username").orEmpty()
        val displayName = obj.optString("display_name").ifBlank { username }
        return SocialUser(
            id = obj.optString("id").ifBlank { id },
            username = username,
            displayName = displayName,
            avatarColor = obj.optString("avatar_color"),
            avatarUrl = obj.optString("avatar_url").takeIf { it.isNotBlank() }
        )
    }

    private fun parseNotification(obj: JSONObject): SocialNotification? {
        return try {
            val actorsArray = obj.optJSONArray("actors")
            val actors = if (actorsArray != null) {
                (0 until actorsArray.length()).map { actorsArray.getString(it) }
            } else emptyList()

            val metadataObj = obj.optJSONObject("metadata")
            val metadata = metadataObj?.let { jsonObjectToMap(it) }

            SocialNotification(
                id = obj.getString("id"),
                type = obj.getString("type"),
                eventId = obj.optString("event_id", null),
                actors = actors,
                newCount = obj.optInt("new_count", 0),
                metadata = metadata,
                viewedAt = obj.optString("viewed_at", null),
                updatedAt = obj.getString("updated_at"),
                createdAt = obj.getString("created_at"),
                eventType = obj.optString("event_type", null),
                eventPreview = obj.optString("event_preview", null)
            )
        } catch (e: Exception) {
            Log.w(TAG, "Failed to parse notification", e)
            null
        }
    }

    private fun parseNotificationsList(array: org.json.JSONArray?): List<SocialNotification> {
        if (array == null) return emptyList()
        return (0 until array.length()).mapNotNull { i ->
            parseNotification(array.getJSONObject(i))
        }
    }

    private fun parseUsersMap(obj: JSONObject?): Map<String, SocialUser> {
        if (obj == null) return emptyMap()
        val map = mutableMapOf<String, SocialUser>()
        obj.keys().forEach { key ->
            try {
                val userObj = obj.getJSONObject(key)
                map[key] = parseUser(userObj)
            } catch (e: Exception) {
                Log.w(TAG, "Failed to parse user in users map: $key", e)
            }
        }
        return map
    }

    private fun parseCommunityFollows(array: org.json.JSONArray?): List<CommunityFollow> {
        if (array == null) return emptyList()
        return (0 until array.length()).mapNotNull { i ->
            parseCommunityFollow(array.getJSONObject(i))
        }
    }

    private fun parseCommunityFollow(obj: JSONObject): CommunityFollow? {
        return try {
            CommunityFollow(
                userId = obj.getString("user_id"),
                igdbGameId = obj.getInt("igdb_game_id"),
                isPrivate = obj.optBoolean("private", false),
                anonymous = obj.optBoolean("anonymous", false),
                createdAt = obj.optString("created_at", ""),
                gameTitle = obj.optString("game_title", ""),
                coverThumb = obj.optString("cover_thumb", null)
            )
        } catch (e: Exception) {
            Log.w(TAG, "Failed to parse community follow", e)
            null
        }
    }

    private fun parseExternalNetplay(obj: JSONObject?): ExternalNetplay? = obj?.let {
        ExternalNetplay.fromWire(
            emulator = it.optString("emulator", null),
            role = it.optString("role", null),
            source = it.optString("source", null)
        )
    }

    private fun parseNetplayRoom(room: JSONObject?): NetplaySession? = room?.let {
        runCatching { NetplayRoomJson.summary(it).toSession() }
            .onFailure { Log.w(TAG, "Failed to parse netplay_room", it) }
            .getOrNull()
    }

    private fun parseNetplaySession(obj: JSONObject?): NetplaySession? {
        if (obj == null) return null
        return try {
            NetplaySession(
                sessionId = obj.getString("session_id"),
                gameIgdbId = if (obj.has("game_igdb_id")) obj.optInt("game_igdb_id") else null,
                gameTitle = obj.getString("game_title"),
                coreId = obj.getString("core_id"),
                romHashPrefix = obj.getString("rom_hash_prefix"),
                coreHash = obj.getString("core_hash"),
                joinable = obj.optBoolean("joinable", false),
                protocolVersion = obj.getInt("protocol_version")
            )
        } catch (e: Exception) {
            Log.w(TAG, "Failed to parse netplay_session", e)
            null
        }
    }

    private fun parseNetplayCandidates(array: org.json.JSONArray?): List<NetplayCandidate> {
        if (array == null) return emptyList()
        return (0 until array.length()).mapNotNull { i ->
            try {
                val obj = array.getJSONObject(i)
                NetplayCandidate(
                    type = obj.getString("type"),
                    address = obj.getString("address"),
                    port = obj.getInt("port"),
                    priority = obj.optInt("priority", 0)
                )
            } catch (e: Exception) {
                Log.w(TAG, "Failed to parse netplay candidate", e)
                null
            }
        }
    }

    fun sendNetplayOpen(payload: NetplayOpenPayload): Boolean {
        return send(MessageTypes.NETPLAY_OPEN, buildMap {
            if (payload.gameIgdbId != null) put("game_igdb_id", payload.gameIgdbId)
            put("game_title", payload.gameTitle)
            put("core_id", payload.coreId)
            put("rom_hash_prefix", payload.romHashPrefix)
            put("core_hash", payload.coreHash)
        })
    }

    /**
     * Closes a session. When that can't be sent, it is sent as soon as the server lists the session
     * again.
     */
    fun sendNetplayClose(sessionId: String): Boolean {
        val sent = send(MessageTypes.NETPLAY_CLOSE, mapOf("session_id" to sessionId))
        if (!sent) unclosedSession = sessionId
        return sent
    }

    private fun closeUnclosedSession(status: JSONObject) {
        val unclosed = unclosedSession ?: return
        unclosedSession = null
        if (status.optJSONObject("room")?.optString("session_id") == unclosed) sendNetplayClose(unclosed)
    }

    fun sendNetplayJoinRequest(payload: NetplayJoinRequestPayload): Boolean {
        return send(MessageTypes.NETPLAY_JOIN_REQUEST, mapOf(
            "session_id" to payload.sessionId
        ))
    }

    fun sendNetplayJoinResponse(payload: NetplayJoinResponsePayload): Boolean {
        return send(MessageTypes.NETPLAY_JOIN_RESPONSE, buildMap {
            put("session_id", payload.sessionId)
            put("guest_id", payload.guestId)
            put("accept", payload.accept)
            if (payload.reason != null) put("reason", payload.reason)
        })
    }

    fun sendNetplayCandidates(payload: NetplayCandidatesPayload): Boolean {
        val candidatesJson = org.json.JSONArray().apply {
            payload.candidates.forEach { candidate ->
                put(JSONObject().apply {
                    put("type", candidate.type)
                    put("address", candidate.address)
                    put("port", candidate.port)
                    put("priority", candidate.priority)
                })
            }
        }
        val json = JSONObject().apply {
            put("type", MessageTypes.NETPLAY_CANDIDATES)
            put("payload", JSONObject().apply {
                put("session_id", payload.sessionId)
                put("candidates", candidatesJson)
            })
        }
        return sendText(json.toString())
    }

    fun sendNetplayHandshakeResult(payload: NetplayHandshakeResultPayload): Boolean {
        return send(MessageTypes.NETPLAY_HANDSHAKE_RESULT, buildMap {
            put("session_id", payload.sessionId)
            put("success", payload.success)
            if (payload.measuredRttMs != null) put("measured_rtt_ms", payload.measuredRttMs)
            if (payload.measuredJitterMs != null) put("measured_jitter_ms", payload.measuredJitterMs)
            if (payload.latchedCandidate != null) put("latched_candidate", payload.latchedCandidate)
            if (payload.reason != null) put("reason", payload.reason)
        })
    }

    fun sendNetplayHandshakeTelemetry(payload: NetplayHandshakeTelemetryPayload): Boolean {
        return send(MessageTypes.NETPLAY_HANDSHAKE_TELEMETRY, buildMap {
            put("outcome", payload.outcome)
            if (payload.latchedCandidate != null) put("latched_candidate", payload.latchedCandidate)
            if (payload.measuredRttMs != null) put("measured_rtt_ms", payload.measuredRttMs)
            if (payload.measuredJitterMs != null) put("measured_jitter_ms", payload.measuredJitterMs)
            if (payload.natHint != null) put("nat_hint", payload.natHint)
            if (payload.regionPairHint != null) put("region_pair_hint", payload.regionPairHint)
        })
    }

    fun sendNetplayLeave(sessionId: String): Boolean {
        return send(MessageTypes.NETPLAY_LEAVE, mapOf("session_id" to sessionId))
    }

    fun sendNetplayKick(sessionId: String, guestId: String, reason: String? = null): Boolean {
        return send(MessageTypes.NETPLAY_KICK, buildMap {
            put("session_id", sessionId)
            put("guest_id", guestId)
            if (reason != null) put("reason", reason)
        })
    }

    fun sendNetplayReserve(payload: NetplayReserveRequestPayload): Boolean {
        return send(MessageTypes.NETPLAY_RESERVE, buildMap {
            put("session_id", payload.sessionId)
            payload.reservedForUserId?.let { put("reserved_for_user_id", it) }
        })
    }

    private fun jsonObjectToMap(obj: JSONObject): Map<String, Any?> {
        val map = mutableMapOf<String, Any?>()
        obj.keys().forEach { key ->
            map[key] = when (val value = obj.get(key)) {
                JSONObject.NULL -> null
                is JSONObject -> jsonObjectToMap(value)
                is org.json.JSONArray -> (0 until value.length()).map { value.get(it) }
                else -> value
            }
        }
        return map
    }

    companion object {
        private const val TAG = "ArgosSocialService"
        private const val WS_URL = BuildConfig.SOCIAL_API_URL
        private const val HEARTBEAT_INTERVAL_MS = 30_000L
        private const val PONG_TIMEOUT_MS = 10_000L
        private const val CONNECT_TIMEOUT_MS = 8_000L
        private const val ACTIVE_GAMES_TIMEOUT_MS = 8_000L
        private const val SESSION_MESSAGE_BUFFER = 64
        private val SESSION_MESSAGE_TYPES = setOf(
            MessageTypes.ERROR,
            MessageTypes.NETPLAY_READY,
            MessageTypes.NETPLAY_JOIN_REQUESTED,
            MessageTypes.NETPLAY_JOIN_DECLINED,
            MessageTypes.NETPLAY_PEER_CANDIDATES,
            MessageTypes.NETPLAY_PUNCH_START,
            MessageTypes.NETPLAY_HANDSHAKE_FAILED,
            MessageTypes.NETPLAY_KICKED,
            MessageTypes.NETPLAY_SESSION_ENDED,
            MessageTypes.NETPLAY_GUEST_LEFT,
            MessageTypes.NETPLAY_STATUS,
            MessageTypes.NETPLAY_ROOM_STATE,
            MessageTypes.NETPLAY_JOIN_REQUEST_DATA
        )
        private val ROOM_ONLY_FIELDS = listOf("revision", "connection_id")
        private const val AUTH_REFUSED = "authentication_failed"
        internal const val AUTH_REFUSALS_BEFORE_LOGOUT = 3
    }
}
