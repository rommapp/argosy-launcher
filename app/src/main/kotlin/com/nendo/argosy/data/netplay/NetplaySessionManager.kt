package com.nendo.argosy.data.netplay

import android.util.Log
import com.nendo.argosy.data.social.ArgosSocialService
import com.nendo.argosy.data.social.ArgosSocialService.IncomingMessage
import com.nendo.argosy.data.social.JoinRequest
import com.nendo.argosy.data.social.NetplayGuestLeftPayload
import com.nendo.argosy.data.social.NetplayHandshakeTelemetryPayload
import com.nendo.argosy.data.social.NetplayJoinRequestPayload
import com.nendo.argosy.data.social.NetplayJoinResponsePayload
import com.nendo.argosy.data.social.NetplayOpenPayload
import com.nendo.argosy.data.social.NetplayReserveRequestPayload
import com.nendo.argosy.data.social.NetplaySessionMode
import com.nendo.argosy.data.social.NetplaySessionState
import com.swordfish.libretrodroid.GLRetroView
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.net.DatagramSocket
import java.util.Base64
import kotlin.time.Duration.Companion.seconds

class NetplaySessionManager(
    private val socialService: ArgosSocialService,
    private val handshake: NetplayHandshake,
    private val retroView: GLRetroView,
    private val sessionRules: NetplaySessionRules? = null,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
) : NetplaySessions {

    private val _sessionState = MutableStateFlow<NetplaySessionState>(NetplaySessionState.Idle)
    override val sessionState: StateFlow<NetplaySessionState> = _sessionState.asStateFlow()

    private val _joinRequestQueue = MutableStateFlow<List<JoinRequest>>(emptyList())
    override val joinRequestQueue: StateFlow<List<JoinRequest>> = _joinRequestQueue.asStateFlow()

    override var sessionMode: NetplaySessionMode = NetplaySessionMode.OPEN

    @Volatile private var reservedForUserId: String? = null

    private val _guestLeftEvents = MutableSharedFlow<GuestLeftEvent>(extraBufferCapacity = 8)
    override val guestLeftEvents: SharedFlow<GuestLeftEvent> = _guestLeftEvents.asSharedFlow()

    enum class ProgressHint { WaitingForHost, Measuring, LoadingState }

    private val _progressHint = MutableStateFlow<ProgressHint?>(null)
    override val progressHint: StateFlow<ProgressHint?> = _progressHint.asStateFlow()

    @Volatile override var initialRttMs: Int? = null
        private set

    data class GuestLeftEvent(val sessionId: String, val guestUserId: String, val reason: String?)

    data class PendingQualityWarning(
        val sessionId: String,
        val peerUserId: String,
        val measuredRttMs: Int,
        val measuredJitterMs: Int,
        val ratingLabel: String,
        val handshakeResult: NetplayHandshake.HandshakeResult.QualityWarning
    )

    private val _qualityWarningPending = MutableStateFlow<PendingQualityWarning?>(null)
    override val qualityWarningPending: StateFlow<PendingQualityWarning?> = _qualityWarningPending.asStateFlow()

    private val _seat = MutableStateFlow<NetplaySeat?>(null)
    override val seat: StateFlow<NetplaySeat?> = _seat.asStateFlow()

    @Volatile private var openSeats: Int = MAX_NETPLAY_SEATS
    @Volatile private var activeDriver: NetplayDriver? = null
    @Volatile private var role: NetplayHandshake.Role? = null
    @Volatile private var activeSessionId: String? = null
    @Volatile private var askedSessionId: String? = null
    @Volatile private var activePeerUserId: String? = null
    @Volatile private var pendingReadyPayload: PendingReady? = null
    @Volatile private var lastOpenPayload: NetplayOpenPayload? = null
    private var silenceMonitorJob: Job? = null

    private val peerCandidatesChannel = Channel<IncomingMessage.NetplayPeerCandidates>(capacity = Channel.BUFFERED)
    private val punchStartChannel = Channel<IncomingMessage.NetplayPunchStart>(capacity = Channel.BUFFERED)
    private val readyChannel = Channel<IncomingMessage.NetplayReady>(capacity = Channel.BUFFERED)
    private val joinRequestedChannel = Channel<IncomingMessage.NetplayJoinRequested>(capacity = Channel.BUFFERED)
    private val errorChannel = Channel<IncomingMessage.Error>(capacity = Channel.BUFFERED)

    private val inboundJob: Job = scope.launch {
        socialService.incomingMessages.collect { message ->
            dispatchIncoming(message)
        }
    }

    private var sessionIdBeforeDisconnect: String? = null

    private val connectionWatchJob: Job = scope.launch {
        socialService.connectionState.collect { state ->
            when (state) {
                is ArgosSocialService.ConnectionState.Disconnected,
                is ArgosSocialService.ConnectionState.Reconnecting -> {
                    val current = _sessionState.value
                    if (current !is NetplaySessionState.Idle) {
                        sessionIdBeforeDisconnect = activeSessionId.takeIf { role == NetplayHandshake.Role.Host }
                        Log.w(TAG, "WS disconnected during active session ($current), resetting to Idle")
                        handleSessionEnd("ws_disconnected")
                    }
                }
                is ArgosSocialService.ConnectionState.Connected -> {
                    val staleId = sessionIdBeforeDisconnect
                    if (staleId != null) {
                        sessionIdBeforeDisconnect = null
                        Log.d(TAG, "WS reconnected, closing stale session $staleId on server")
                        socialService.sendNetplayClose(staleId)
                    }
                }
                else -> {}
            }
        }
    }

    override fun currentDriver(): NetplayDriver? = activeDriver

    override suspend fun openServer(payload: NetplayOpenPayload, seats: Int): Result<String> {
        if (_sessionState.value !is NetplaySessionState.Idle) {
            return Result.failure(IllegalStateException("session not idle"))
        }
        lastOpenPayload = payload
        openSeats = seats
        drainPendingChannels()
        _sessionState.value = NetplaySessionState.Opening(payload.gameTitle)
        if (!socialService.sendNetplayOpen(payload)) {
            _sessionState.value = NetplaySessionState.Error("send_failed")
            return Result.failure(IllegalStateException("send_failed"))
        }
        val ready = when (val outcome = awaitReadyOrError()) {
            is ReadyOutcome.Ready -> outcome.message
            is ReadyOutcome.ServerError -> {
                _sessionState.value = NetplaySessionState.Error(outcome.code)
                return Result.failure(IllegalStateException(outcome.code))
            }
            ReadyOutcome.Timeout -> {
                _sessionState.value = NetplaySessionState.Error("ready_timeout")
                sendTelemetry("handshake_timeout")
                return Result.failure(IllegalStateException("ready_timeout"))
            }
        }
        if (ready.payload.protocolVersion != NETPLAY_PROTOCOL_VERSION) {
            Log.w(TAG, "openServer: protocol_version mismatch client=$NETPLAY_PROTOCOL_VERSION server=${ready.payload.protocolVersion}")
            _sessionState.value = NetplaySessionState.Error("protocol_version_mismatch")
            sendTelemetry("protocol_version_mismatch")
            return Result.failure(IllegalStateException("protocol_version_mismatch"))
        }
        activeSessionId = ready.payload.sessionId
        pendingReadyPayload = PendingReady(
            sessionId = ready.payload.sessionId,
            sessionKey = decodeBase64(ready.payload.sessionKey)
        )
        role = NetplayHandshake.Role.Host
        _sessionState.value = NetplaySessionState.Waiting(
            sessionId = ready.payload.sessionId,
            gameTitle = payload.gameTitle
        )
        return Result.success(ready.payload.sessionId)
    }

    override suspend fun acceptJoin(guestUserId: String) {
        val state = _sessionState.value
        if (state !is NetplaySessionState.Waiting) {
            Log.w(TAG, "acceptJoin ignored in state $state")
            return
        }
        val sessionId = activeSessionId ?: run {
            _sessionState.value = NetplaySessionState.Error("no_session")
            return
        }
        val ready = pendingReadyPayload ?: run {
            _sessionState.value = NetplaySessionState.Error("no_ready")
            return
        }
        socialService.sendNetplayJoinResponse(
            NetplayJoinResponsePayload(sessionId = sessionId, guestId = guestUserId, accept = true)
        )
        val remaining = _joinRequestQueue.value.filter { it.fromUserId != guestUserId }
        for (declined in remaining) {
            socialService.sendNetplayJoinResponse(
                NetplayJoinResponsePayload(sessionId = sessionId, guestId = declined.fromUserId, accept = false, reason = "session_busy")
            )
        }
        _joinRequestQueue.value = emptyList()
        _sessionState.value = NetplaySessionState.Handshaking(sessionId = sessionId, peerUserId = guestUserId)
        runHandshakeAsHost(sessionId = sessionId, sessionKey = ready.sessionKey, guestUserId = guestUserId)
    }

    override fun declineJoin(guestUserId: String, reason: String?) {
        val sessionId = activeSessionId ?: return
        socialService.sendNetplayJoinResponse(
            NetplayJoinResponsePayload(sessionId = sessionId, guestId = guestUserId, accept = false, reason = reason)
        )
        _joinRequestQueue.update { queue -> queue.filter { it.fromUserId != guestUserId } }
    }

    fun clearJoinQueue() {
        val sessionId = activeSessionId
        val queue = _joinRequestQueue.value
        if (sessionId != null) {
            for (request in queue) {
                socialService.sendNetplayJoinResponse(
                    NetplayJoinResponsePayload(sessionId = sessionId, guestId = request.fromUserId, accept = false, reason = "session_closed")
                )
            }
        }
        _joinRequestQueue.value = emptyList()
    }

    override suspend fun joinSession(sessionId: String, hostUserId: String) {
        if (_sessionState.value !is NetplaySessionState.Idle) {
            Log.w(TAG, "joinSession ignored in state ${_sessionState.value}")
            return
        }
        drainPendingChannels()
        askedSessionId = sessionId
        _sessionState.value = NetplaySessionState.Opening("")
        if (!socialService.sendNetplayJoinRequest(NetplayJoinRequestPayload(sessionId = sessionId))) {
            _sessionState.value = NetplaySessionState.Error("send_failed")
            return
        }
        _progressHint.value = ProgressHint.WaitingForHost
        val ready = when (val outcome = awaitReadyOrError()) {
            is ReadyOutcome.Ready -> outcome.message
            is ReadyOutcome.ServerError -> {
                _sessionState.value = NetplaySessionState.Error(outcome.code)
                return
            }
            ReadyOutcome.Timeout -> {
                _sessionState.value = NetplaySessionState.Error("ready_timeout")
                sendTelemetry("handshake_timeout")
                return
            }
        }
        if (ready.payload.protocolVersion != NETPLAY_PROTOCOL_VERSION) {
            Log.w(TAG, "joinSession: protocol_version mismatch client=$NETPLAY_PROTOCOL_VERSION server=${ready.payload.protocolVersion}")
            _sessionState.value = NetplaySessionState.Error("protocol_version_mismatch")
            sendTelemetry("protocol_version_mismatch")
            return
        }
        activeSessionId = ready.payload.sessionId
        val sessionKey = decodeBase64(ready.payload.sessionKey)
        role = NetplayHandshake.Role.Guest
        _progressHint.value = null
        _sessionState.value = NetplaySessionState.Handshaking(sessionId = ready.payload.sessionId, peerUserId = hostUserId)
        runHandshakeAsGuest(sessionId = ready.payload.sessionId, sessionKey = sessionKey, hostUserId = hostUserId)
    }

    override suspend fun closeServer() {
        clearJoinQueue()
        val sessionId = activeSessionId
        tearDownDriver("host_close")
        if (sessionId != null) {
            socialService.sendNetplayClose(sessionId)
        }
        _sessionState.value = NetplaySessionState.Idle
        activeSessionId = null
        pendingReadyPayload = null
        role = null
    }

    override suspend fun leaveSession() {
        val sessionId = activeSessionId
        tearDownDriver("guest_leave")
        if (sessionId != null) {
            socialService.sendNetplayLeave(sessionId)
        }
        _sessionState.value = NetplaySessionState.Idle
        activeSessionId = null
        pendingReadyPayload = null
        role = null
    }

    private fun isJoinAuthorized(guestUserId: String): Boolean {
        val reserved = reservedForUserId ?: return false
        return reserved == guestUserId
    }

    override suspend fun reserveSession(reservedForUserId: String?): Boolean {
        val sessionId = activeSessionId ?: return false
        val state = _sessionState.value
        if (state is NetplaySessionState.Idle || state is NetplaySessionState.Ending) {
            return false
        }
        val previousReservation = this.reservedForUserId
        this.reservedForUserId = reservedForUserId
        val sent = socialService.sendNetplayReserve(
            NetplayReserveRequestPayload(
                sessionId = sessionId,
                reservedForUserId = reservedForUserId
            )
        )
        if (!sent) {
            this.reservedForUserId = previousReservation
        }
        return sent
    }

    override suspend fun onHostKeepSession() {
        val state = _sessionState.value
        if (state is NetplaySessionState.PeerDisconnected) {
            socialService.sendNetplayKick(state.sessionId, state.peerUserId, "connection_lost")
            returnToWaiting(state.sessionId, "p2p_disconnect_keep_open")
        }
    }

    override suspend fun onHostCloseAfterDisconnect() {
        closeServer()
    }

    override fun acceptQualityWarning() {
        val pending = _qualityWarningPending.value ?: return
        _qualityWarningPending.value = null
        val result = pending.handshakeResult
        installDriver(
            sessionId = pending.sessionId,
            peerUserId = pending.peerUserId,
            result = NetplayHandshake.HandshakeResult.Success(
                latchedCandidate = result.latchedCandidate,
                transport = result.transport,
                peerAddress = result.peerAddress,
                measuredRttMs = result.measuredRttMs,
                measuredJitterMs = result.measuredJitterMs
            ),
            isHost = true
        )
    }

    override fun declineQualityWarning() {
        val pending = _qualityWarningPending.value ?: return
        _qualityWarningPending.value = null
        pending.handshakeResult.transport.close()
        sendTelemetry("quality_rejected")
        _sessionState.value = NetplaySessionState.Waiting(
            sessionId = pending.sessionId,
            gameTitle = ""
        )
    }

    override fun shutdown() {
        inboundJob.cancel()
        connectionWatchJob.cancel()
        scope.launch { tearDownDriver("shutdown") }
    }

    private suspend fun runHandshakeAsHost(sessionId: String, sessionKey: ByteArray, guestUserId: String) {
        val localSocket = try {
            withContext(Dispatchers.IO) { DatagramSocket(0) }
        } catch (t: Throwable) {
            _sessionState.value = NetplaySessionState.Error("socket_bind_failed")
            return
        }
        val args = NetplayHandshake.HandshakeArgs(
            sessionId = sessionId,
            sessionKey = sessionKey,
            role = NetplayHandshake.Role.Host,
            peerUserId = guestUserId,
            localSocket = localSocket,
            peerCandidatesChannel = peerCandidatesChannel,
            punchStartChannel = punchStartChannel,
            scope = scope
        )
        val result = handshake.performHandshake(args) { _progressHint.value = ProgressHint.Measuring }
        _progressHint.value = null
        when (result) {
            is NetplayHandshake.HandshakeResult.Failure -> {
                runCatching { localSocket.close() }
                Log.d(TAG, "host handshake failed (${result.reason}), closing session and reopening")
                runCatching { socialService.sendNetplayClose(sessionId) }
                activeSessionId = null
                pendingReadyPayload = null
                _sessionState.value = NetplaySessionState.Idle
                val payload = lastOpenPayload
                if (payload != null) {
                    val reopenResult = openServer(payload, openSeats)
                    if (reopenResult.isFailure) {
                        Log.w(TAG, "reopen after handshake failure failed: ${reopenResult.exceptionOrNull()?.message}")
                    }
                }
            }
            is NetplayHandshake.HandshakeResult.QualityWarning -> {
                _qualityWarningPending.value = PendingQualityWarning(
                    sessionId = sessionId,
                    peerUserId = guestUserId,
                    measuredRttMs = result.measuredRttMs,
                    measuredJitterMs = result.measuredJitterMs,
                    ratingLabel = result.ratingLabel,
                    handshakeResult = result
                )
            }
            is NetplayHandshake.HandshakeResult.Success -> {
                installDriver(sessionId, guestUserId, result, isHost = true)
            }
        }
    }

    private suspend fun runHandshakeAsGuest(sessionId: String, sessionKey: ByteArray, hostUserId: String) {
        val localSocket = try {
            withContext(Dispatchers.IO) { DatagramSocket(0) }
        } catch (t: Throwable) {
            _sessionState.value = NetplaySessionState.Error("socket_bind_failed")
            return
        }
        val args = NetplayHandshake.HandshakeArgs(
            sessionId = sessionId,
            sessionKey = sessionKey,
            role = NetplayHandshake.Role.Guest,
            peerUserId = hostUserId,
            localSocket = localSocket,
            peerCandidatesChannel = peerCandidatesChannel,
            punchStartChannel = punchStartChannel,
            scope = scope
        )
        val result = handshake.performHandshake(args) { _progressHint.value = ProgressHint.Measuring }
        _progressHint.value = null
        when (result) {
            is NetplayHandshake.HandshakeResult.Failure -> {
                runCatching { localSocket.close() }
                _sessionState.value = NetplaySessionState.Error(result.reason)
            }
            is NetplayHandshake.HandshakeResult.QualityWarning -> {
                installDriver(
                    sessionId = sessionId,
                    peerUserId = hostUserId,
                    result = NetplayHandshake.HandshakeResult.Success(
                        latchedCandidate = result.latchedCandidate,
                        transport = result.transport,
                        peerAddress = result.peerAddress,
                        measuredRttMs = result.measuredRttMs,
                        measuredJitterMs = result.measuredJitterMs
                    ),
                    isHost = false
                )
            }
            is NetplayHandshake.HandshakeResult.Success -> {
                installDriver(sessionId, hostUserId, result, isHost = false)
            }
        }
    }

    internal fun handlePeerLost(sessionId: String, peerUserId: String, role: NetplaySessionState.PeerRole) {
        runCatching { retroView.pauseEmulation() }
        _sessionState.value = NetplaySessionState.PeerDisconnected(
            sessionId = sessionId,
            peerUserId = peerUserId,
            role = role
        )
    }

    internal suspend fun handleSpectatorLost() {
        val sessionId = activeSessionId ?: return
        val spectator = activePeerUserId ?: return
        socialService.sendNetplayKick(sessionId, spectator, "connection_lost")
        returnToWaiting(sessionId, "spectator_lost")
        _guestLeftEvents.tryEmit(GuestLeftEvent(sessionId, spectator, "connection_lost"))
    }

    private fun startSilenceMonitor(role: NetplaySessionState.PeerRole) {
        silenceMonitorJob?.cancel()
        silenceMonitorJob = scope.launch {
            while (true) {
                delay(SILENCE_TICK_MS)
                val driver = activeDriver ?: return@launch
                val state = _sessionState.value
                if (state !is NetplaySessionState.Connected && state !is NetplaySessionState.Reconnecting) {
                    continue
                }
                val peerDriver = driver as? NetplayPeerDriver
                if (peerDriver != null && peerDriver.remotePeerFrame < 0) continue
                val silenceNanos = System.nanoTime() - driver.lastIncomingNanos
                val silenceMs = silenceNanos / 1_000_000L
                if (driver is NetplaySeatDriver && driver.holdsSeat && role == NetplaySessionState.PeerRole.Host) {
                    if (silenceMs < TIER3_TIMEOUT_MS) continue
                    scope.launch { handleSpectatorLost() }
                    return@launch
                }
                when {
                    silenceMs >= TIER3_TIMEOUT_MS -> {
                        val sessionId = activeSessionId ?: return@launch
                        val peer = activePeerUserId ?: return@launch
                        handlePeerLost(sessionId, peer, role)
                        return@launch
                    }
                    silenceMs >= TIER2_TIMEOUT_MS -> {
                        if (state is NetplaySessionState.Connected) {
                            _sessionState.value = NetplaySessionState.Reconnecting(
                                sessionId = state.sessionId,
                                peerUserId = state.peerUserId
                            )
                        }
                    }
                    else -> {
                        if (state is NetplaySessionState.Reconnecting) {
                            _sessionState.value = NetplaySessionState.Connected(
                                sessionId = state.sessionId,
                                peerUserId = state.peerUserId
                            )
                        }
                    }
                }
            }
        }
    }

    override fun passController() {
        (activeDriver as? NetplaySeatDriver)?.passSeat()
    }

    override fun takeController() {
        (activeDriver as? NetplaySeatDriver)?.takeSeat()
    }

    private fun installDriver(
        sessionId: String,
        peerUserId: String,
        result: NetplayHandshake.HandshakeResult.Success,
        isHost: Boolean
    ) {
        initialRttMs = result.measuredRttMs
        if (isHost && openSeats == 1) {
            installSeatDriver(sessionId, peerUserId, result, isHost = true)
        } else {
            installPeerDriver(sessionId, peerUserId, result, isHost)
        }
    }

    private fun activate(driver: NetplayDriver, peerUserId: String) {
        activeDriver = driver
        runCatching { com.swordfish.libretrodroid.LibretroDroid.setNetplayActive(true) }
        retroView.netplayTick = { driver.tick() }
        activePeerUserId = peerUserId
    }

    private fun installSeatDriver(
        sessionId: String,
        peerUserId: String,
        result: NetplayHandshake.HandshakeResult.Success,
        isHost: Boolean
    ) {
        val spectatorAnswered = CompletableDeferred<Unit>()
        lateinit var driver: NetplaySeatDriver
        driver = NetplaySeatDriver(
            retroView = retroView,
            transport = result.transport,
            initialPeerAddress = result.peerAddress,
            scope = scope,
            isHost = isHost,
            onSessionEnd = { reason -> scope.launch { if (activeDriver === driver) handlePeerEnded(reason) } },
            onSeatChanged = { if (activeDriver === driver) _seat.value = seatOf(driver) },
            onSpectatorReady = { spectatorAnswered.complete(Unit) }
        )
        activate(driver, peerUserId)
        scope.launch {
            val rulesRole = if (isHost) NetplaySessionRules.Role.Host else NetplaySessionRules.Role.Guest
            runCatching { sessionRules?.apply(NetplaySessionRules.ApplyContext(rulesRole)) }.onFailure {
                Log.w(TAG, "seat install failed (isHost=$isHost): ${it.message}")
                sessionRules?.release()
                _sessionState.value = NetplaySessionState.Error(if (isHost) "host_install_failed" else "guest_install_failed")
                return@launch
            }
            if (isHost && withTimeoutOrNull(SPECTATE_ANSWER_TIMEOUT) { spectatorAnswered.await() } == null) {
                if (activeDriver !== driver) return@launch
                Log.d(TAG, "no answer to the offer to spectate, playing as two players")
                driver.detach()
                installPeerDriver(sessionId, peerUserId, result, isHost = true)
                return@launch
            }
            if (activeDriver !== driver) return@launch
            _sessionState.value = NetplaySessionState.Connected(sessionId = sessionId, peerUserId = peerUserId)
            _seat.value = seatOf(driver)
            startSilenceMonitor(if (isHost) NetplaySessionState.PeerRole.Host else NetplaySessionState.PeerRole.Guest)
        }
    }

    private fun seatOf(driver: NetplaySeatDriver): NetplaySeat =
        if (driver.holdsSeat) NetplaySeat.PLAYING else NetplaySeat.SPECTATING

    private fun installPeerDriver(
        sessionId: String,
        peerUserId: String,
        result: NetplayHandshake.HandshakeResult.Success,
        isHost: Boolean
    ) {
        val lp = if (isHost) LOCAL_HOST_PORT else GUEST_PORT
        val rp = if (isHost) GUEST_PORT else LOCAL_HOST_PORT
        lateinit var driver: NetplayPeerDriver
        driver = NetplayPeerDriver(
            retroView = retroView,
            transport = result.transport,
            initialPeerAddress = result.peerAddress,
            peerUserId = peerUserId,
            localPort = lp,
            remotePort = rp,
            scope = scope,
            onSessionEnd = { reason -> scope.launch { if (activeDriver === driver) handlePeerEnded(reason) } },
            onReady = { Log.d(TAG, "peer driver reports ready (isHost=$isHost)") },
            awaitsSnapshot = !isHost,
            onSpectateOffer = {
                scope.launch {
                    if (activeDriver !== driver) return@launch
                    driver.detach()
                    installSeatDriver(sessionId, peerUserId, result, isHost = false)
                }
            }
        )
        activate(driver, peerUserId)
        val peerRole = if (isHost) NetplaySessionState.PeerRole.Host else NetplaySessionState.PeerRole.Guest
        val rulesRole = if (isHost) NetplaySessionRules.Role.Host else NetplaySessionRules.Role.Guest
        scope.launch {
            runCatching {
                sessionRules?.apply(NetplaySessionRules.ApplyContext(rulesRole))
                _progressHint.value = ProgressHint.LoadingState
                if (isHost) {
                    delay(SUBSCRIBE_SETTLE_MS)
                    val state = retroView.serializeState()
                    driver.sendInitialSnapshot(state, 0L)
                    driver.resetFrameCounter()
                    Log.d(TAG, "install: host sent initial snapshot (${state.size} bytes), awaiting guest FrameInput")
                }
                _progressHint.value = null
                if (activeDriver !== driver) return@launch
                _sessionState.value = NetplaySessionState.Connected(sessionId = sessionId, peerUserId = peerUserId)
                Log.d(TAG, "install: state=Connected isHost=$isHost")
                startSilenceMonitor(peerRole)
            }.onFailure {
                Log.w(TAG, "peer install failed (isHost=$isHost): ${it.message}")
                sessionRules?.release()
                _sessionState.value = NetplaySessionState.Error(if (isHost) "host_install_failed" else "guest_install_failed")
            }
        }
    }

    private suspend fun tearDownDriver(reason: String) {
        silenceMonitorJob?.cancel()
        silenceMonitorJob = null
        val driver = activeDriver
        activeDriver = null
        _seat.value = null
        retroView.netplayTick = null
        runCatching { com.swordfish.libretrodroid.LibretroDroid.setNetplayActive(false) }
        driver?.stop()
        activePeerUserId = null
        sessionRules?.release()
        delay(0)
    }

    private suspend fun handleSessionEnd(reason: String) {
        Log.d(TAG, "handleSessionEnd($reason): state=${_sessionState.value}")
        clearJoinQueue()
        tearDownDriver(reason)
        if (_sessionState.value is NetplaySessionState.PeerDisconnected) runCatching { retroView.resumeEmulation() }
        _sessionState.value = NetplaySessionState.Idle
        activeSessionId = null
        askedSessionId = null
        pendingReadyPayload = null
        initialRttMs = null
        role = null
        reservedForUserId = null
    }

    internal suspend fun handlePeerEnded(reason: String) {
        val sessionId = activeSessionId
        val guestLeftHost = role == NetplayHandshake.Role.Host && reason == NetplayPeerDriver.REASON_PEER_GOODBYE
        if (guestLeftHost && sessionId != null) {
            Log.d(TAG, "guest said goodbye, session $sessionId stays open")
            returnToWaiting(sessionId, reason)
        } else {
            handleSessionEnd(reason)
        }
    }

    private suspend fun returnToWaiting(sessionId: String, reason: String) {
        tearDownDriver(reason)
        initialRttMs = null
        runCatching { retroView.resumeEmulation() }
        _sessionState.value = NetplaySessionState.Waiting(sessionId = sessionId, gameTitle = "")
    }

    private suspend fun handleGuestLeft(payload: NetplayGuestLeftPayload) {
        Log.d(TAG, "handleGuestLeft: sessionId=${payload.sessionId} active=$activeSessionId state=${_sessionState.value}")
        if (payload.sessionId != activeSessionId) return
        returnToWaiting(payload.sessionId, "guest_left")
        _guestLeftEvents.tryEmit(
            GuestLeftEvent(
                sessionId = payload.sessionId,
                guestUserId = payload.guestId,
                reason = payload.reason
            )
        )
    }

    private sealed class ReadyOutcome {
        data class Ready(val message: IncomingMessage.NetplayReady) : ReadyOutcome()
        data class ServerError(val code: String) : ReadyOutcome()
        data object Timeout : ReadyOutcome()
    }

    private suspend fun awaitReadyOrError(): ReadyOutcome {
        return withTimeoutOrNull(READY_TIMEOUT) {
            select<ReadyOutcome> {
                readyChannel.onReceive { ReadyOutcome.Ready(it) }
                errorChannel.onReceive { err ->
                    Log.w(TAG, "awaitReadyOrError: server error code=${err.code} message=${err.message}")
                    ReadyOutcome.ServerError(err.code)
                }
            }
        } ?: ReadyOutcome.Timeout
    }

    private fun drainPendingChannels() {
        while (readyChannel.tryReceive().isSuccess) { }
        while (errorChannel.tryReceive().isSuccess) { }
    }

    private fun sendTelemetry(outcome: String) {
        runCatching {
            socialService.sendNetplayHandshakeTelemetry(
                NetplayHandshakeTelemetryPayload(outcome = outcome)
            )
        }
    }

    private fun dispatchIncoming(message: IncomingMessage) {
        when (message) {
            is IncomingMessage.Error -> {
                errorChannel.trySend(message)
            }
            is IncomingMessage.NetplayReady -> {
                pendingReadyPayload = PendingReady(
                    sessionId = message.payload.sessionId,
                    sessionKey = decodeBase64(message.payload.sessionKey)
                )
                activeSessionId = message.payload.sessionId
                readyChannel.trySend(message)
            }
            is IncomingMessage.NetplayJoinRequested -> {
                val state = _sessionState.value
                if (state !is NetplaySessionState.Waiting) {
                    val sid = activeSessionId
                    if (sid != null) {
                        socialService.sendNetplayJoinResponse(
                            NetplayJoinResponsePayload(
                                sessionId = sid,
                                guestId = message.payload.fromUserId,
                                accept = false,
                                reason = "session_busy"
                            )
                        )
                    }
                } else {
                    val request = JoinRequest(
                        sessionId = message.payload.sessionId,
                        fromUserId = message.payload.fromUserId,
                        fromUsername = message.payload.fromUsername
                    )
                    _joinRequestQueue.update { it + request }
                    when (sessionMode) {
                        NetplaySessionMode.OPEN -> scope.launch { acceptJoin(request.fromUserId) }
                        NetplaySessionMode.INVITE_ONLY -> {
                            if (isJoinAuthorized(request.fromUserId)) {
                                scope.launch { acceptJoin(request.fromUserId) }
                            } else {
                                declineJoin(request.fromUserId, reason = "not_invited")
                            }
                        }
                        NetplaySessionMode.PRIVATE -> { }
                    }
                }
            }
            is IncomingMessage.NetplayJoinDeclined -> {
                _sessionState.value = NetplaySessionState.Error(message.payload.reason)
            }
            is IncomingMessage.NetplayPeerCandidates -> {
                peerCandidatesChannel.trySend(message)
            }
            is IncomingMessage.NetplayPunchStart -> {
                punchStartChannel.trySend(message)
            }
            is IncomingMessage.NetplayHandshakeFailed -> {
                val sid = activeSessionId
                if (role == NetplayHandshake.Role.Host && sid != null) {
                    Log.d(TAG, "handshake_failed on host, reverting to Waiting")
                    _sessionState.value = NetplaySessionState.Waiting(sessionId = sid, gameTitle = "")
                } else {
                    _sessionState.value = NetplaySessionState.Error(message.payload.reason)
                }
            }
            is IncomingMessage.NetplayKicked -> {
                if (message.payload.sessionId == activeSessionId) scope.launch { handleSessionEnd("kicked") }
            }
            is IncomingMessage.NetplaySessionEnded -> {
                val ended = message.payload.sessionId
                if (ended == activeSessionId || ended == askedSessionId) scope.launch { handleSessionEnd("session_ended") }
            }
            is IncomingMessage.NetplayGuestLeft -> {
                scope.launch { handleGuestLeft(message.payload) }
            }
            else -> {
            }
        }
    }

    private fun decodeBase64(encoded: String): ByteArray = try {
        Base64.getDecoder().decode(encoded)
    } catch (_: Throwable) {
        encoded.toByteArray(Charsets.UTF_8)
    }

    private data class PendingReady(val sessionId: String, val sessionKey: ByteArray)

    companion object {
        private const val TAG = "NetplaySessionManager"
        private const val SUBSCRIBE_SETTLE_MS = 500L
        private val READY_TIMEOUT = 30.seconds
        private val SPECTATE_ANSWER_TIMEOUT = 4.seconds
        private const val LOCAL_HOST_PORT = 0
        private const val GUEST_PORT = 1
        private const val SILENCE_TICK_MS = 100L
        private const val TIER2_TIMEOUT_MS = 500L
        private const val TIER3_TIMEOUT_MS = 10_000L
        const val NETPLAY_PROTOCOL_VERSION = 1
    }
}
