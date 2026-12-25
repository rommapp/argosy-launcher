package com.nendo.argosy.libretro.slot

import com.nendo.argosy.data.social.ArgosSocialService
import com.nendo.argosy.data.social.Friend
import com.nendo.argosy.data.social.MessageTypes
import com.nendo.argosy.data.social.SocialRepository
import com.nendo.argosy.util.Logger
import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject
import javax.inject.Inject

/**
 * Lets the games running in their own processes use the main process's one social connection. The
 * server keeps a single connection per device, so a game can't open its own. Called on the main
 * thread only.
 */
class SlotSocialRelay @Inject constructor(
    private val social: ArgosSocialService,
    private val repository: SocialRepository
) {
    interface Slots {
        fun live(): Set<Int>
        fun onConnection(slotIndex: Int, connected: Boolean)
        fun onMessage(slotIndex: Int, text: String)
        fun onFriends(slotIndex: Int, friends: String)
    }

    private enum class Opening { NONE, ASKED, ABANDONED }

    private lateinit var slots: Slots
    private lateinit var scope: CoroutineScope
    private val friendsWanted = MutableStateFlow<Set<Int>>(emptySet())
    private var netplaySlot: Int? = null
    private var opening = Opening.NONE
    private var sessionId: String? = null
        set(value) {
            field = value
            social.hostsVisibleRoom.value = value != null && !isHidden
        }
    private var isRoom = false
    private var isHidden = false
    private var orphan: String? = null

    fun start(scope: CoroutineScope, slots: Slots) {
        this.scope = scope
        this.slots = slots
        scope.launch {
            social.connectionState.map { isConnected(it) }.distinctUntilChanged().collect { connected ->
                if (!connected) forgetSession()
                slots.live().forEach { slots.onConnection(it, connected) }
            }
        }
        scope.launch { social.sessionMessages.collect(::onSessionMessage) }
        scope.launch {
            combine(friendsWanted, repository.friends.map { FriendsWire.toJson(it) }.distinctUntilChanged()) { wanted, friends -> wanted to friends }
                .collect { (wanted, friends) -> wanted.forEach { slots.onFriends(it, friends) } }
        }
    }

    fun onRegistered(slotIndex: Int) {
        val connected = isConnected(social.connectionState.value)
        slots.onConnection(slotIndex, connected)
        social.netplayStatusText?.takeIf { connected }?.let { slots.onMessage(slotIndex, it) }
    }

    fun onFriendsWanted(slotIndex: Int) = friendsWanted.update { it + slotIndex }

    fun onSend(slotIndex: Int, text: String) {
        when (val type = runCatching { JSONObject(text).getString("type") }.getOrNull()) {
            MessageTypes.CREATE_FEED_EVENT -> Unit
            MessageTypes.NETPLAY_OPEN -> {
                closeSession()
                netplaySlot = slotIndex
                opening = Opening.ASKED
            }
            MessageTypes.NETPLAY_JOIN_REQUEST -> netplaySlot = slotIndex
            MessageTypes.NETPLAY_CLOSE, MessageTypes.NETPLAY_LEAVE -> if (netplaySlot == slotIndex) sessionId = null
            !in NETPLAY_TYPES -> {
                Logger.warn(TAG, "slot $slotIndex asked to send $type, which games may not")
                return
            }
        }
        if (!social.sendText(text)) {
            Logger.warn(TAG, "slot $slotIndex message not sent, no social connection")
            slots.onConnection(slotIndex, connected = false)
        }
    }

    /**
     * Closes the session a game left open when it went away without closing it.
     */
    fun onSlotGone(slotIndex: Int) {
        friendsWanted.update { it - slotIndex }
        if (netplaySlot != slotIndex) return
        netplaySlot = null
        closeSession()
        if (opening == Opening.ASKED) opening = Opening.ABANDONED
    }

    private fun onSessionMessage(message: ArgosSocialService.SessionMessage) {
        when (message.type) {
            MessageTypes.NETPLAY_STATUS -> {
                val current = message.payload?.optJSONObject("room")?.optString("session_id")
                orphan?.takeIf { it == current }?.let { social.sendNetplayClose(it) }
                orphan = null
                if (isRoom && current == null) sessionId = null
                if (current != null && netplaySlot == null) closeUnlessItsGameReturns(current)
                slots.live().forEach { slots.onMessage(it, message.text) }
                return
            }
            MessageTypes.NETPLAY_READY, MessageTypes.NETPLAY_ROOM_STATE -> if (opening != Opening.NONE) {
                val opened = message.payload?.optString("session_id")?.takeIf { it.isNotEmpty() }
                isRoom = message.type == MessageTypes.NETPLAY_ROOM_STATE
                isHidden = message.payload?.optBoolean("hidden") == true
                if (opening == Opening.ASKED) sessionId = opened else opened?.let { social.sendNetplayClose(it) }
                opening = Opening.NONE
            }
            MessageTypes.ERROR -> if (opening != Opening.NONE) opening = Opening.NONE
            MessageTypes.NETPLAY_SESSION_ENDED -> sessionId = null
        }
        netplaySlot?.let { slots.onMessage(it, message.text) }
    }

    private fun closeUnlessItsGameReturns(roomId: String) {
        scope.launch {
            delay(GAME_RETURN_MS)
            if (slots.live().isEmpty()) social.sendNetplayClose(roomId)
        }
    }

    private fun closeSession() {
        sessionId?.let { if (!social.sendNetplayClose(it)) orphan = it }
        sessionId = null
    }

    private fun forgetSession() {
        if (!isRoom) sessionId = null
        opening = Opening.NONE
    }

    private fun isConnected(state: ArgosSocialService.ConnectionState) = state is ArgosSocialService.ConnectionState.Connected

    private companion object {
        const val TAG = "SlotSocialRelay"
        const val GAME_RETURN_MS = 10_000L
        val NETPLAY_TYPES = setOf(
            MessageTypes.NETPLAY_OPEN,
            MessageTypes.NETPLAY_CLOSE,
            MessageTypes.NETPLAY_JOIN_REQUEST,
            MessageTypes.NETPLAY_JOIN_RESPONSE,
            MessageTypes.NETPLAY_CANDIDATES,
            MessageTypes.NETPLAY_HANDSHAKE_RESULT,
            MessageTypes.NETPLAY_HANDSHAKE_TELEMETRY,
            MessageTypes.NETPLAY_LEAVE,
            MessageTypes.NETPLAY_KICK,
            MessageTypes.NETPLAY_RESERVE,
            MessageTypes.NETPLAY_SET_ROLE,
            MessageTypes.NETPLAY_SET_ACCESS,
            MessageTypes.NETPLAY_INVITE_SEND,
            MessageTypes.GET_NETPLAY_ROOM
        )
    }
}

/**
 * The game's end of [SlotSocialRelay]: its social service sends through [link] and shows what the
 * main process passes on.
 */
class SlotSocialClient(
    private val social: ArgosSocialService,
    private val repository: SocialRepository,
    send: (String) -> Unit
) {
    init {
        social.carryThrough(send)
    }

    fun onConnection(connected: Boolean) = social.onCarrierConnected(connected)

    fun onMessage(text: String) = social.onCarried(text)

    fun onFriends(json: String) = repository.onCarriedFriends(FriendsWire.fromJson(json))
}

internal object FriendsWire {
    private val adapter: JsonAdapter<List<Friend>> =
        Moshi.Builder().build().adapter(Types.newParameterizedType(List::class.java, Friend::class.java))

    fun toJson(friends: List<Friend>): String = adapter.toJson(friends.map { it.copy(quayPassAvatar = null) })

    fun fromJson(json: String): List<Friend> = adapter.fromJson(json).orEmpty()
}
