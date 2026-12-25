package com.nendo.argosy.data.netplay

import com.nendo.argosy.data.netplay.NetplaySessionManager.GuestLeftEvent
import com.nendo.argosy.data.netplay.NetplaySessionManager.ProgressHint
import com.nendo.argosy.data.social.JoinRequest
import com.nendo.argosy.data.social.MessageTypes
import com.nendo.argosy.data.social.NetplayAccess
import com.nendo.argosy.data.social.NetplayOpenPayload
import com.nendo.argosy.data.social.NetplayRole
import com.nendo.argosy.data.social.NetplayRoleChange
import com.nendo.argosy.data.social.NetplayRoomRefusal
import com.nendo.argosy.data.social.NetplayRoomSize
import com.nendo.argosy.data.social.NetplayRoomState
import com.nendo.argosy.data.social.NetplayRoomStatus
import com.nendo.argosy.data.social.NetplaySessionMode
import com.nendo.argosy.data.social.NetplaySessionState
import com.nendo.argosy.util.Logger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.seconds

/**
 * Puts a room's game on the screen and takes it off again.
 */
interface RoomStage {
    val game: RoomGame
    suspend fun begin(driver: NetplayDriver, isHost: Boolean)
    fun end()
}

/**
 * A version 2 netplay room this device hosts or is in. It follows the server's picture of the
 * room, keeps the direct connections up and tells the game who plays and who spectates.
 */
class NetplayRoomSession(
    private val messages: NetplayRoomLink,
    private val connector: RoomConnector,
    private val stage: RoomStage,
    private val selfId: suspend () -> String?,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1)),
    private val gameScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
) : NetplaySessions {

    private val _sessionState = MutableStateFlow<NetplaySessionState>(NetplaySessionState.Idle)
    override val sessionState: StateFlow<NetplaySessionState> = _sessionState.asStateFlow()

    private val _room = MutableStateFlow<NetplayRoomState?>(null)
    val room: StateFlow<NetplayRoomState?> = _room.asStateFlow()

    private val _joinRequestQueue = MutableStateFlow<List<JoinRequest>>(emptyList())
    override val joinRequestQueue: StateFlow<List<JoinRequest>> = _joinRequestQueue.asStateFlow()

    private val _guestLeftEvents = MutableSharedFlow<GuestLeftEvent>(extraBufferCapacity = 8)
    override val guestLeftEvents: SharedFlow<GuestLeftEvent> = _guestLeftEvents.asSharedFlow()

    private val _progressHint = MutableStateFlow<ProgressHint?>(null)
    override val progressHint: StateFlow<ProgressHint?> = _progressHint.asStateFlow()

    private val _seat = MutableStateFlow<NetplaySeat?>(null)
    override val seat: StateFlow<NetplaySeat?> = _seat.asStateFlow()

    override val qualityWarningPending = MutableStateFlow<NetplaySessionManager.PendingQualityWarning?>(null)
    override var sessionMode: NetplaySessionMode = NetplaySessionMode.OPEN
    @Volatile override var initialRttMs: Int? = null
        private set

    var size = NetplayRoomSize(DEFAULT_PLAYERS, DEFAULT_SPECTATORS)
    var isHidden = false
    var prefersSpectating = false
    var hasConfirmed = false

    private val revisions = NetplayRoomRevisions()
    private var self = ""
    private var ports = MAX_NETPLAY_SEATS
    private var asked: Asked? = null
    private var connections: NetplayRoomConnections? = null
    private var seating = NetplayRoomSeating(MAX_NETPLAY_SEATS)
    @Volatile private var driver: NetplayRoomDriver? = null
    private var hasLoaded = false
    private var isWaiting = false
    private var source: NetplayRoomConnections.Ready? = null
    private val fed = HashMap<String, NetplayRoomConnections.Ready>()
    private val giving = HashSet<String>()
    private val seen = HashSet<String>()
    private val declined = HashSet<String>()
    private var choosing: Job? = null

    private var isOpeningAbandoned = false
    private var lastDepartureRevision = -1L

    private class Asked(val sessionId: String?) {
        val refusal = CompletableDeferred<String?>()
        var isPending = false
    }

    init {
        scope.launch { messages.events.collect(::onEvent) }
    }

    private val isHost: Boolean get() = _room.value?.hostUserId == self

    override fun currentDriver(): NetplayDriver? = driver

    override suspend fun openServer(payload: NetplayOpenPayload, seats: Int): Result<String> = withContext(scope.coroutineContext) {
        ports = seats
        val asks = NetplayRoomSize(size.players.coerceAtMost(seats), size.spectators)
        val error = ask(Asked(sessionId = null), payload.gameTitle) { messages.open(payload, access(), asks, isHidden) }
        _room.value?.takeIf { error == null }?.let { Result.success(it.sessionId) }
            ?: Result.failure(IllegalStateException(error ?: "ready_timeout"))
    }

    override suspend fun joinSession(sessionId: String, hostUserId: String) {
        withContext(scope.coroutineContext) {
            ask(Asked(sessionId), gameTitle = "") { messages.join(sessionId, prefersSpectating, hasConfirmed) }
        }
    }

    private suspend fun ask(request: Asked, gameTitle: String, send: () -> Boolean): String? {
        if (_sessionState.value !is NetplaySessionState.Idle && _sessionState.value !is NetplaySessionState.Error) return "session_busy"
        self = selfId() ?: return fail("send_failed")
        asked = request
        isOpeningAbandoned = false
        _sessionState.value = NetplaySessionState.Opening(gameTitle)
        if (!send()) return fail("send_failed")
        withTimeoutOrNull(ANSWER_TIMEOUT) { request.refusal.join() } ?: return fail("ready_timeout")
        return request.refusal.await()
    }

    private fun fail(reason: String): String {
        asked?.refusal?.complete(reason)
        finish()
        _sessionState.value = NetplaySessionState.Error(reason)
        return reason
    }

    private fun access(): NetplayAccess = when (sessionMode) {
        NetplaySessionMode.OPEN -> NetplayAccess.OPEN
        NetplaySessionMode.PRIVATE -> NetplayAccess.PRIVATE
        NetplaySessionMode.INVITE_ONLY -> NetplayAccess.INVITE_ONLY
    }

    private fun onEvent(event: NetplayRoomEvent) {
        when (event) {
            is NetplayRoomEvent.State -> onRoom(event.room)
            is NetplayRoomEvent.Status -> onStatus(event.status)
            is NetplayRoomEvent.Pending -> if (revisions.accepts(event.sessionId, event.revision)) onPending(event.sessionId)
            is NetplayRoomEvent.Ended ->
                if (revisions.accepts(event.end.sessionId, event.end.revision, isEnd = true)) onEnded(event.end.sessionId, event.end.reason)
            is NetplayRoomEvent.Declined ->
                if (revisions.accepts(event.sessionId, event.revision, isEnd = true)) onEnded(event.sessionId, REASON_DECLINED)
            is NetplayRoomEvent.PeerCandidates -> connections?.onCandidates(event)
            is NetplayRoomEvent.PunchStart -> connections?.onPunchStart(event)
            is NetplayRoomEvent.Refused -> onRefused(event.refusal)
        }
    }

    private fun onStatus(status: NetplayRoomStatus) {
        val current = _room.value?.sessionId ?: asked?.takeIf { it.isPending }?.sessionId ?: return
        val returned = status.room
        if (returned?.sessionId == current) return onRoom(returned)
        if (_room.value == null && status.pending?.sessionId == current) return
        onEnded(current, status.ended?.takeIf { it.sessionId == current }?.reason ?: "disconnected")
    }

    private fun onPending(sessionId: String) {
        val request = asked?.takeIf { it.sessionId == sessionId } ?: return
        request.isPending = true
        request.refusal.complete(null)
        _progressHint.value = ProgressHint.WaitingForHost
    }

    private fun onRefused(refusal: NetplayRoomRefusal) {
        Logger.warn(TAG, "${refusal.request} refused: ${refusal.code}")
        val isAnswer = refusal.request == MessageTypes.NETPLAY_OPEN || refusal.request == MessageTypes.NETPLAY_JOIN_REQUEST
        if (isAnswer && asked != null && _room.value == null) fail(refusal.code)
    }

    private fun onEnded(sessionId: String, reason: String) {
        if (_room.value?.sessionId != sessionId && asked?.sessionId != sessionId) return
        Logger.info(TAG, "room $sessionId ended: $reason")
        finish()
        _sessionState.value = if (reason in ORDINARY_ENDS) NetplaySessionState.Idle else NetplaySessionState.Error(reason)
    }

    private fun onRoom(room: NetplayRoomState) {
        val isExpected = _room.value?.sessionId == room.sessionId || asked?.let { it.sessionId == null || it.sessionId == room.sessionId } == true
        if (!isExpected && isOpeningAbandoned && room.hostUserId == self) {
            isOpeningAbandoned = false
            messages.close(room.sessionId)
        }
        if (!isExpected || !revisions.accepts(room.sessionId, room.revision)) return
        if (_room.value == null) {
            connections = NetplayRoomConnections(messages, connector, self, scope)
            seating = NetplayRoomSeating(ports)
            if (room.hostUserId == self) seating.seatsFor(room, setOf(self))
        }
        _room.value = room
        asked?.refusal?.complete(null)
        asked = null
        val departed = room.departed
        if (departed != null && room.revision != lastDepartureRevision) {
            lastDepartureRevision = room.revision
            _guestLeftEvents.tryEmit(GuestLeftEvent(room.sessionId, departed.userId, departed.reason))
        }
        val ready = connections?.follow(room).orEmpty()
        if (isHost) giveToAll(ready) else getAndGive(room, ready)
        publish(room)
    }

    private fun giveToAll(ready: List<NetplayRoomConnections.Ready>) {
        feed(ready)
        if (fed.isEmpty()) return endGame()
        arrangeSeats()
    }

    private fun arrangeSeats() {
        val room = _room.value ?: return
        driver?.setSeats(seating.seatsFor(room, fed.keys + self))
    }

    private fun feed(ready: List<NetplayRoomConnections.Ready>) {
        val current = ready.associateBy { it.userId }
        for ((userId, old) in fed.toMap()) {
            if (current[userId]?.connectionId == old.connectionId) continue
            fed.remove(userId)
            driver?.unlink(userId)
        }
        for (each in ready) {
            if (each.userId in fed) continue
            fed[each.userId] = each
            initialRttMs = each.connected.measured.rttMs
            game().feed(takeLink(each))
        }
    }

    private fun getAndGive(room: NetplayRoomState, ready: List<NetplayRoomConnections.Ready>) {
        val isPlayer = room.participant(self)?.role == NetplayRole.PLAYER
        for (each in room.connections) {
            if (seen.add(each.connectionId) && isPlayer && each.userId != room.hostUserId) giving += each.connectionId
        }
        val offers = ready.filter { it.connectionId !in giving }
        if (source != null && offers.none { it.connectionId == source?.connectionId }) {
            source?.let { driver?.unlink(it.userId) }
            source = null
        }
        val fromHost = offers.firstOrNull { it.userId == room.hostUserId }
        if (fromHost != null) {
            choose(fromHost)
        } else if (source == null && offers.isNotEmpty() && choosing?.isActive != true) {
            choosing = scope.launch {
                delay(HOST_HEAD_START)
                chooseClosest()
            }
        }
        feed(ready.filter { it.connectionId in giving })
        declineOthers(room)
    }

    private fun chooseClosest() {
        val room = _room.value ?: return
        if (source != null) return
        val offers = connections?.follow(room).orEmpty().filter { it.connectionId !in giving }
        choose(offers.minByOrNull { it.connected.measured.rttMs } ?: return)
        declineOthers(room)
    }

    private fun choose(offer: NetplayRoomConnections.Ready) {
        if (source?.connectionId == offer.connectionId) return
        source = offer
        initialRttMs = offer.connected.measured.rttMs
        game().follow(takeLink(offer))
    }

    private fun declineOthers(room: NetplayRoomState) {
        val chosen = source ?: return
        room.connections
            .filter { it.connectionId != chosen.connectionId && it.connectionId !in giving && it.userId != room.hostUserId }
            .filter { declined.add(it.connectionId) }
            .forEach { connections?.reportNotChosen(it.connectionId) }
    }

    private fun takeLink(ready: NetplayRoomConnections.Ready): RoomLink = connections?.take(ready) ?: ready.connected.link

    private fun game(): NetplayRoomDriver = driver ?: NetplayRoomDriver(
        game = stage.game,
        scope = gameScope,
        self = NetplayRoomDriver.Self(self, isHost, MAX_ROOM_SEATS),
        listener = listener
    ).also { started ->
        driver = started
        hasLoaded = isHost
        scope.launch { if (driver === started) stage.begin(started, isHost) }
    }

    private val listener = object : NetplayRoomDriver.Listener {
        override fun onSeatChanged(port: Int?) = later { _room.value?.let(::publish) }

        override fun onLoaded() = later {
            hasLoaded = true
            _room.value?.let(::publish)
        }

        override fun onWaiting(isWaiting: Boolean) = later {
            this@NetplayRoomSession.isWaiting = isWaiting
            _room.value?.let(::publish)
        }

        override fun onLinkLost(userId: String) = later {
            connections?.reportBroken(userId)
            fed.remove(userId)
            if (source?.userId == userId) source = null
            if (isHost && fed.isEmpty()) endGame()
            _room.value?.let(::publish)
        }

        override fun onPassRequested(fromUserId: String, toUserId: String) = later { trade(fromUserId, toUserId) }
    }

    private fun later(action: () -> Unit) {
        scope.launch { action() }
    }

    private fun publish(room: NetplayRoomState) {
        _joinRequestQueue.value = room.joinRequests.map { JoinRequest(room.sessionId, it.person.userId, it.person.name) }
        val others = if (isHost) fed.keys.toList() else listOfNotNull(source?.userId)
        val people = room.participants.map { it.person.userId }.filter { it != self }
        val peer = people.firstOrNull { it in others }
        _seat.value = when {
            peer == null || !hasLoaded -> null
            driver?.heldPort == null -> NetplaySeat.SPECTATING.takeIf { room.participant(self)?.role == NetplayRole.SPECTATOR }
            room.participants.any { it.role == NetplayRole.SPECTATOR } -> NetplaySeat.PLAYING
            else -> null
        }
        _progressHint.value = if (!isHost && peer != null && !hasLoaded) ProgressHint.LoadingState else null
        _sessionState.value = when {
            peer != null && hasLoaded && isWaiting -> NetplaySessionState.Reconnecting(room.sessionId, peer)
            peer != null && hasLoaded -> NetplaySessionState.Connected(room.sessionId, peer)
            isHost -> NetplaySessionState.Waiting(room.sessionId, room.game.title)
            hasLoaded -> NetplaySessionState.Reconnecting(room.sessionId, room.hostUserId)
            else -> NetplaySessionState.Handshaking(room.sessionId, room.hostUserId)
        }
    }

    override suspend fun acceptJoin(guestUserId: String) = inRoom { messages.answer(it.sessionId, guestUserId, isAccepted = true) }

    override fun declineJoin(guestUserId: String, reason: String?) = later {
        _room.value?.let { messages.answer(it.sessionId, guestUserId, isAccepted = false) }
    }

    override suspend fun reserveSession(reservedForUserId: String?): Boolean = withContext(scope.coroutineContext) {
        val room = _room.value ?: return@withContext false
        if (reservedForUserId != null) messages.invite(room.sessionId, reservedForUserId) else messages.setAccess(room.sessionId, NetplayAccess.OPEN)
    }

    override fun passController() = later {
        val room = _room.value ?: return@later
        val taker = room.participants.firstOrNull { it.role == NetplayRole.SPECTATOR && it.person.userId != self } ?: return@later
        passTo(taker.person.userId)
    }

    /**
     * Gives this device's controller to somebody who spectates.
     */
    fun passTo(userId: String) = later { if (isHost) trade(self, userId) else driver?.passTo(userId) }

    /**
     * Takes somebody out of the room. They can't come back until the host invites them.
     */
    fun remove(userId: String) = later { _room.value?.takeIf { isHost }?.let { messages.kick(it.sessionId, userId) } }

    override fun takeController() = later {
        val holder = _room.value?.participants?.firstOrNull { it.role == NetplayRole.PLAYER } ?: return@later
        trade(holder.person.userId, self)
    }

    private fun trade(giver: String, taker: String) {
        val room = _room.value ?: return
        val isPossible = isHost && room.participant(giver)?.role == NetplayRole.PLAYER && room.participant(taker)?.role == NetplayRole.SPECTATOR
        if (!isPossible) return
        seating.onTradeAsked(giver, taker)
        messages.setRoles(
            room.sessionId,
            listOf(NetplayRoleChange(giver, NetplayRole.SPECTATOR), NetplayRoleChange(taker, NetplayRole.PLAYER))
        )
    }

    override suspend fun closeServer() = end { messages.close(it) }

    override suspend fun leaveSession() = end { messages.leave(it) }

    private suspend fun end(send: (String) -> Boolean) = withContext(scope.coroutineContext) {
        isOpeningAbandoned = asked?.let { it.sessionId == null } == true
        (_room.value?.sessionId ?: asked?.sessionId)?.let(send)
        asked?.refusal?.complete("cancelled")
        finish()
        _sessionState.value = NetplaySessionState.Idle
    }

    private suspend fun inRoom(action: (NetplayRoomState) -> Unit) = withContext(scope.coroutineContext) {
        _room.value?.let(action) ?: Unit
    }

    private fun finish() {
        asked = null
        _room.value = null
        choosing?.cancel()
        endGame()
        connections?.endAll()
        connections = null
        source = null
        fed.clear()
        giving.clear()
        seen.clear()
        declined.clear()
        _seat.value = null
        _progressHint.value = null
        _joinRequestQueue.value = emptyList()
        initialRttMs = null
    }

    private fun endGame() {
        val running = driver ?: return
        driver = null
        hasLoaded = false
        isWaiting = false
        stage.end()
        running.stop()
    }

    override suspend fun onHostKeepSession() = Unit

    override suspend fun onHostCloseAfterDisconnect() = closeServer()

    override fun acceptQualityWarning() = Unit

    override fun declineQualityWarning() = Unit

    override fun shutdown() {
        scope.launch {
            finish()
            scope.cancel()
        }
    }

    companion object {
        const val DEFAULT_PLAYERS = 2
        const val DEFAULT_SPECTATORS = 4
        const val REASON_DECLINED = "host_declined"
        private const val TAG = "NetplayRoomSession"
        private val ANSWER_TIMEOUT = 30.seconds
        private val HOST_HEAD_START = 3.seconds
        private val ORDINARY_ENDS =
            setOf("host_closed", "host_reopened", "guest_left", "joined_another_room", "moved_to_another_device")
    }
}
