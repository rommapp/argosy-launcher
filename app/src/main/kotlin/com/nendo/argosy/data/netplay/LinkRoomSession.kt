package com.nendo.argosy.data.netplay

import com.nendo.argosy.data.social.MessageTypes
import com.nendo.argosy.data.social.NetplayAccess
import com.nendo.argosy.data.social.NetplayOpenPayload
import com.nendo.argosy.data.social.NetplayPerson
import com.nendo.argosy.data.social.NetplayRoomRequest
import com.nendo.argosy.data.social.NetplayRoomSize
import com.nendo.argosy.data.social.NetplayRoomState
import com.nendo.argosy.data.social.NetplayRoomStatus
import com.nendo.argosy.util.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds

sealed class LinkRoomState {
    data object Idle : LinkRoomState()
    data object Opening : LinkRoomState()
    data class Open(val sessionId: String, val requests: List<NetplayRoomRequest>) : LinkRoomState()
    data object AskingHost : LinkRoomState()
    data class Connecting(val partner: NetplayPerson) : LinkRoomState()
    data class Connected(val partner: NetplayPerson) : LinkRoomState()

    /**
     * [reason] is the server's word, or one of [LinkRoomSession]'s own.
     */
    data class Ended(val reason: String) : LinkRoomState()
}

/**
 * A room for two people's link match. [onLinkLost] asks for their direct connection to be built again.
 */
interface LinkRoom {
    val state: StateFlow<LinkRoomState>
    fun open(game: NetplayOpenPayload, access: NetplayAccess, isHidden: Boolean)
    fun join(sessionId: String, hasConfirmed: Boolean)
    fun answer(userId: String, isAccepted: Boolean)
    fun invite(userId: String)
    fun onLinkLost()
    fun leave()
}

/**
 * What friends and the server hear about the game of a room this device hosts, from before it opens
 * until it is over.
 */
interface HostedRoomPresence {
    fun begin(isHidden: Boolean)
    fun end()
}

/**
 * A version 2 room for two linked consoles, hosted or joined. It hands the direct connection to
 * [onLink], and again whenever a lost one was rebuilt.
 */
class LinkRoomSession(
    private val messages: NetplayRoomLink,
    private val connector: RoomConnector,
    private val selfId: suspend () -> String?,
    private val presence: HostedRoomPresence,
    private val onLink: (RoomConnected) -> Unit,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1))
) : LinkRoom {
    private val _state = MutableStateFlow<LinkRoomState>(LinkRoomState.Idle)
    override val state: StateFlow<LinkRoomState> = _state.asStateFlow()

    private val revisions = NetplayRoomRevisions()
    private var self = ""
    private var askedFor: String? = null
    private var room: NetplayRoomState? = null
    private var connections: NetplayRoomConnections? = null
    private var linked: NetplayRoomConnections.Ready? = null
    private var partner: NetplayPerson? = null
    private var unanswered: Job? = null

    init {
        scope.launch { messages.events.collect(::onEvent) }
    }

    override fun open(game: NetplayOpenPayload, access: NetplayAccess, isHidden: Boolean) = start {
        presence.begin(isHidden)
        messages.open(game, access, NetplayRoomSize(players = 2, spectators = 0), isHidden, isLink = true)
    }

    override fun join(sessionId: String, hasConfirmed: Boolean) = start {
        askedFor = sessionId
        messages.join(sessionId, prefersSpectating = false, hasConfirmed)
    }

    private fun start(send: () -> Boolean) {
        scope.launch {
            _state.value = LinkRoomState.Opening
            self = selfId() ?: return@launch end(REASON_UNREACHABLE)
            if (!send()) return@launch end(REASON_UNREACHABLE)
            unanswered = scope.launch {
                delay(ANSWER_TIMEOUT)
                end(REASON_UNREACHABLE)
            }
        }
    }

    private fun onEvent(event: NetplayRoomEvent) {
        if (_state.value is LinkRoomState.Ended) return
        when (event) {
            is NetplayRoomEvent.State -> onRoom(event.room)
            is NetplayRoomEvent.Status -> onStatus(event.status)
            is NetplayRoomEvent.Pending -> if (event.sessionId == askedFor && revisions.accepts(event.sessionId, event.revision)) {
                unanswered?.cancel()
                _state.value = LinkRoomState.AskingHost
            }
            is NetplayRoomEvent.Ended -> endRoom(event.end.sessionId, event.end.revision, event.end.reason)
            is NetplayRoomEvent.Declined -> endRoom(event.sessionId, event.revision, REASON_DECLINED)
            is NetplayRoomEvent.PeerCandidates -> connections?.onCandidates(event)
            is NetplayRoomEvent.PunchStart -> connections?.onPunchStart(event)
            is NetplayRoomEvent.Refused -> {
                val isAnswer = event.refusal.request in setOf(MessageTypes.NETPLAY_OPEN, MessageTypes.NETPLAY_JOIN_REQUEST)
                if (isAnswer && room == null) end(event.refusal.code)
            }
        }
    }

    private fun endRoom(sessionId: String, revision: Long, reason: String) {
        if (sessionId != room?.sessionId && sessionId != askedFor) return
        if (revisions.accepts(sessionId, revision, isEnd = true)) end(reason)
    }

    private fun onStatus(status: NetplayRoomStatus) {
        val current = room?.sessionId ?: askedFor ?: return
        val returned = status.room
        when {
            returned?.sessionId == current -> onRoom(returned)
            room == null && (status.pending?.sessionId == current || unanswered?.isActive == true) -> Unit
            else -> end(status.ended?.takeIf { it.sessionId == current }?.reason ?: REASON_LOST)
        }
    }

    private fun onRoom(next: NetplayRoomState) {
        val expected = room?.sessionId ?: askedFor
        if (expected != null && next.sessionId != expected || expected == null && next.hostUserId != self) return
        if (!revisions.accepts(next.sessionId, next.revision)) return
        unanswered?.cancel()
        room = next
        val following = connections
            ?: NetplayRoomConnections(messages, connector, self, scope, canPlayersWait = true).also { connections = it }
        val ready = following.follow(next)
        val other = next.participants.firstOrNull { it.person.userId != self }?.person
        if (other == null && linked != null) return end(next.departed?.reason ?: REASON_LEFT)
        partner = other
        ready.firstOrNull { it.userId == other?.userId && it.connectionId != linked?.connectionId }?.let {
            linked = it
            following.take(it)
            onLink(it.connected)
        }
        _state.value = when {
            other == null -> LinkRoomState.Open(next.sessionId, next.joinRequests)
            linked != null -> LinkRoomState.Connected(other)
            else -> LinkRoomState.Connecting(other)
        }
    }

    override fun onLinkLost() {
        scope.launch { partner?.let { connections?.reportBroken(it.userId) } }
    }

    override fun answer(userId: String, isAccepted: Boolean) {
        scope.launch { room?.let { messages.answer(it.sessionId, userId, isAccepted) } }
    }

    override fun invite(userId: String) {
        scope.launch { room?.let { messages.invite(it.sessionId, userId) } }
    }

    override fun leave() {
        scope.launch {
            if (_state.value !is LinkRoomState.Ended) {
                val current = room
                if (current != null && current.hostUserId == self) messages.close(current.sessionId)
                else (current?.sessionId ?: askedFor)?.let(messages::leave)
                end(REASON_LEFT)
            }
            scope.cancel()
        }
    }

    private fun end(reason: String) {
        if (_state.value is LinkRoomState.Ended) return
        Logger.info(TAG, "link room ended: $reason")
        unanswered?.cancel()
        if (askedFor == null) presence.end()
        connections?.endAll()
        connections = null
        _state.value = LinkRoomState.Ended(reason)
    }

    companion object {
        const val REASON_UNREACHABLE = "unreachable"
        const val REASON_LOST = "disconnected"
        const val REASON_LEFT = "guest_left"
        const val REASON_DECLINED = "host_declined"
        private const val TAG = "LinkRoomSession"
        private val ANSWER_TIMEOUT = 30.seconds
    }
}
