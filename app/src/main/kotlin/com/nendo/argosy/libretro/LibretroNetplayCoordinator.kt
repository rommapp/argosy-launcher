package com.nendo.argosy.libretro

import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import android.util.Log
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nendo.argosy.R
import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.netplay.CandidateGatherer
import com.nendo.argosy.data.netplay.CoreHashCache
import com.nendo.argosy.data.netplay.HandshakeRoomConnector
import com.nendo.argosy.data.netplay.MAX_NETPLAY_SEATS
import com.nendo.argosy.data.netplay.MAX_ROOM_SEATS
import com.nendo.argosy.data.netplay.NetplayHandshake
import com.nendo.argosy.data.netplay.NetplayRoomLink
import com.nendo.argosy.data.netplay.NetplayRoomSession
import com.nendo.argosy.data.netplay.NetplaySeat
import com.nendo.argosy.data.netplay.NetplaySessionManager
import com.nendo.argosy.data.netplay.NetplaySessionRules
import com.nendo.argosy.data.netplay.NetplaySessions
import com.nendo.argosy.data.netplay.RomHashComputer
import com.nendo.argosy.data.netplay.netplaySeats
import com.nendo.argosy.data.preferences.SyncPreferences
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.preferences.UserPreferencesRepository
import com.nendo.argosy.data.social.ArgosSocialService
import com.nendo.argosy.data.social.FriendshipStatus
import com.nendo.argosy.data.social.NETPLAY_ROOM_VERSION
import com.nendo.argosy.data.social.NetplayOpenPayload
import com.nendo.argosy.data.social.NetplayParticipant
import com.nendo.argosy.data.social.NetplayPlaceState
import com.nendo.argosy.data.social.NetplayRole
import com.nendo.argosy.data.social.NetplayRoomEntry
import com.nendo.argosy.data.social.NetplayRoomSize
import com.nendo.argosy.data.social.NetplayRoomState
import com.nendo.argosy.data.social.NetplaySessionMode
import com.nendo.argosy.data.social.NetplaySessionState
import com.nendo.argosy.data.social.PresenceStatus
import com.nendo.argosy.data.social.SocialRepository
import com.nendo.argosy.libretro.ui.NetplayFriendPickerEntry
import com.nendo.argosy.libretro.ui.NetplayMenuRole
import com.nendo.argosy.libretro.ui.NetplayProgressStage
import com.nendo.argosy.libretro.ui.NetplayProgressState
import com.nendo.argosy.libretro.ui.NetplayQualityInfo
import com.nendo.argosy.libretro.ui.NetplayQualityLabel
import com.nendo.argosy.libretro.ui.NetplaySizeChoice
import com.nendo.argosy.libretro.ui.NetplayVisibility
import com.nendo.argosy.ui.notification.InGameNotice
import com.nendo.argosy.ui.notification.NotificationSeverity
import com.swordfish.libretrodroid.GLRetroView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

/**
 * Owns the netplay session lifecycle for a libretro session: room
 * create/join, peer state, signaling, and host vs. guest distinction.
 *
 * State exposed via Compose-observable properties is read directly by
 * [LibretroActivity]'s in-game overlay; mutating actions are exposed as
 * methods routed from menu callbacks.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LibretroNetplayCoordinator(
    private val activity: Activity,
    private val gameDao: GameDao,
    private val coreHashCache: CoreHashCache,
    private val socialRepository: SocialRepository,
    private val argosSocialService: ArgosSocialService,
    private val preferencesRepository: UserPreferencesRepository,
    private val syncPreferencesRepository: SyncPreferencesRepository,
    private val scope: CoroutineScope,
    private val showNotice: (InGameNotice) -> Unit,
    private val onFastForwardRelease: () -> Unit,
    private val getRetroView: () -> GLRetroView,
    private val getResolvedCoreId: () -> String?,
    private val getCorePath: () -> String,
    private val getRomPath: () -> String,
    private val getGameId: () -> Long,
    private val getGameName: () -> String,
    private val getRaSessionManager: () -> RetroAchievementsSessionManager?
) {
    private data class PendingNetplayJoin(val sessionId: String, val hostUserId: String, val room: NetplayRoomEntry?)

    private var pairs: NetplaySessionManager? = null
    private var rooms: NetplayRoomSession? = null
    private val active = MutableStateFlow<NetplaySessions?>(null)
    private val sessionManager: NetplaySessions? get() = active.value
    private var sessionRules: NetplaySessionRules? = null
    private var pendingJoin: PendingNetplayJoin? = null
    private var savedOrientation: Int = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    private var guestSessionEverStarted: Boolean = false
    private var lastJoinedToastPeerId: String? = null
    private var lastAnnouncedTier: NetplayQualityLabel? = null
    private var tierChangeTimestamp: Long = 0L
    private val rttRingBuffer = IntArray(RTT_RING_BUFFER_SIZE)
    private var rttRingIndex = 0
    private var rttRingCount = 0
    private var scratchDir: File? = null
    private val names = HashMap<String, String>()

    var isGuestJoinedSession: Boolean = false
        private set

    var inSession by mutableStateOf(false)
        private set
    var role: NetplayMenuRole? by mutableStateOf(null)
        private set
    var sessionIsReserved by mutableStateOf(false)
        private set
    var progressState by mutableStateOf<NetplayProgressState?>(null)
    var reconnecting by mutableStateOf(false)
        private set
    var disconnectPromptVisible by mutableStateOf(false)
    var disconnectPromptPeer by mutableStateOf("Friend")
        private set
    var disconnectPromptFocus by mutableStateOf(0)
    var modePickerVisible by mutableStateOf(false)
    var modePickerFocus by mutableStateOf(0)
    var sizeChoice by mutableStateOf<NetplaySizeChoice?>(null)
    var friendPickerVisible by mutableStateOf(false)
    var friendPickerFocus by mutableStateOf(0)
    var friendPickerTitle by mutableStateOf(R.string.ingame_netplay_friend_picker_title)
        private set
    var friendPickerEntries by mutableStateOf<List<NetplayFriendPickerEntry>>(emptyList())
        private set
    var joinRequestVisible by mutableStateOf(false)
        private set
    var joinRequestFocus by mutableStateOf(0)
    var joinRequestName by mutableStateOf("")
        private set
    private var joinRequestUserId by mutableStateOf("")
    var peerDisplayName by mutableStateOf("Friend")
        private set
    var lastRttMs by mutableStateOf<Int?>(null)
        private set
    var qualityWarningVisible by mutableStateOf(false)
    var qualityWarningRttMs by mutableStateOf(0)
        private set
    var qualityWarningJitterMs by mutableStateOf(0)
        private set
    var qualityWarningLabel by mutableStateOf("")
        private set
    var qualityWarningFocus by mutableStateOf(0)
    var hudSessionMode by mutableStateOf(NetplaySessionMode.OPEN)
        private set
    var hudAveragePingMs by mutableStateOf<Int?>(null)
        private set
    var hudHostUsername by mutableStateOf("")
        private set
    var hudHostAvatarColor by mutableStateOf<String?>(null)
        private set
    var hudHostUserId by mutableStateOf<String?>(null)
        private set
    var hudGuestAvatarColor by mutableStateOf<String?>(null)
        private set
    var hudGuestUserId by mutableStateOf<String?>(null)
        private set
    var peerConnected by mutableStateOf(false)
        private set
    var seat by mutableStateOf<NetplaySeat?>(null)
        private set

    val isSpectating: Boolean
        get() = seat == NetplaySeat.SPECTATING

    var room by mutableStateOf<NetplayRoomState?>(null)
        private set

    val isAnyDialogVisible: Boolean
        get() = progressState != null || disconnectPromptVisible || friendPickerVisible ||
            qualityWarningVisible || modePickerVisible || joinRequestVisible

    fun parseJoinIntent(intent: Intent): Boolean {
        val joinSessionId = intent.getStringExtra(LibretroActivity.EXTRA_NETPLAY_JOIN_SESSION_ID)
        val joinHostUserId = intent.getStringExtra(LibretroActivity.EXTRA_NETPLAY_JOIN_HOST_USER_ID)
        if (joinSessionId.isNullOrEmpty() || joinHostUserId.isNullOrEmpty()) return false
        Log.d(TAG, "parseJoinIntent: guest join detected | sessionId=$joinSessionId, hostUserId=$joinHostUserId")
        val entry = NetplayRoomEntry(
            joinAs = null,
            needsConfirmation = false,
            prefersSpectating = intent.getBooleanExtra(LibretroActivity.EXTRA_NETPLAY_JOIN_SPECTATE, false),
            hasConfirmed = intent.getBooleanExtra(LibretroActivity.EXTRA_NETPLAY_JOIN_CONFIRMED, false)
        )
        pendingJoin = PendingNetplayJoin(
            joinSessionId,
            joinHostUserId,
            entry.takeIf { intent.getBooleanExtra(LibretroActivity.EXTRA_NETPLAY_JOIN_ROOM, false) }
        )
        isGuestJoinedSession = true
        return true
    }

    fun createScratchDir(cacheDir: File): Triple<File, File, File> {
        val scratch = File(cacheDir, "netplay_guest/${System.currentTimeMillis()}")
        scratchDir = scratch
        val saves = File(scratch, "saves").apply { mkdirs() }
        val states = File(scratch, "states").apply { mkdirs() }
        return Triple(scratch, saves, states)
    }

    fun attachCheatSessionManager(cheatManager: CheatSessionManager) {
        sessionRules?.cheatSessionManager = cheatManager
    }

    fun start() {
        if (pairs != null) return
        val handshake = NetplayHandshake(
            candidateGatherer = CandidateGatherer(),
            socialService = argosSocialService
        )
        val rv = getRetroView()
        val rules = NetplaySessionRules(
            retroView = rv,
            raSessionManager = { getRaSessionManager() },
            onFastForwardRelease = onFastForwardRelease
        )
        sessionRules = rules
        val manager = NetplaySessionManager(
            socialService = argosSocialService,
            handshake = handshake,
            retroView = rv,
            sessionRules = rules
        )
        pairs = manager
        rooms = newRoomSession(handshake, LibretroRoomStage(rv, rules))
        active.value = manager
        preferencesRepository.latest?.sync?.let(::applyHudHost)
        scope.launch { applyHudHost(syncPreferencesRepository.preferences.first()) }
        observeSessionState()
        observeRttQuality()
        observeGuestLeftEvents()
        observeJoinRequestQueue()
        observeQualityWarnings()
        observeProgressHints()
        observeSeat()
    }

    private fun newRoomSession(handshake: NetplayHandshake, stage: LibretroRoomStage): NetplayRoomSession {
        val messages = NetplayRoomLink(argosSocialService)
        val session = NetplayRoomSession(
            messages = messages,
            connector = HandshakeRoomConnector(handshake, messages, CoroutineScope(SupervisorJob() + Dispatchers.Default)),
            stage = stage,
            selfId = { syncPreferencesRepository.preferences.first().socialUserId }
        )
        scope.launch {
            session.room.collect { current ->
                current?.participants?.forEach { names[it.person.userId] = it.person.name }
                room = current
            }
        }
        return session
    }

    private fun use(isRoom: Boolean): NetplaySessions? {
        active.value = if (isRoom) rooms else pairs
        return active.value
    }

    private fun serverOpensRooms(): Boolean =
        (argosSocialService.netplayStatus.value?.version ?: 0) >= NETPLAY_ROOM_VERSION

    private fun <T> observe(flow: (NetplaySessions) -> Flow<T>): Flow<T> = active.filterNotNull().flatMapLatest(flow)

    private fun observeSeat() {
        scope.launch {
            observe { it.seat }.collect { current ->
                netplaySeatNotice(previous = seat, current = current) {
                    peerNameText((sessionManager?.sessionState?.value as? NetplaySessionState.Connected)?.peerUserId.orEmpty())
                }?.let(showNotice)
                seat = current
            }
        }
    }

    fun handlePassController() {
        val spectators = room?.participants.orEmpty().filter { it.role == NetplayRole.SPECTATOR && it.state != NetplayPlaceState.CONNECTING }
        if (spectators.size < 2) {
            sessionManager?.passController()
            return
        }
        showPeople(R.string.ingame_netplay_pass_picker_title, spectators.map(::entryOf))
    }

    fun handleRemoveGuest() =
        showPeople(R.string.ingame_netplay_remove_picker_title, room?.participants.orEmpty().filter { !it.isHost }.map(::entryOf))

    private fun entryOf(participant: NetplayParticipant) = NetplayFriendPickerEntry(
        userId = participant.person.userId,
        displayName = participant.person.name,
        avatarColorHex = participant.person.avatarColor.orEmpty(),
        avatarUrl = participant.person.avatarUrl,
        isOnline = true
    )

    private fun showPeople(@StringRes title: Int, people: List<NetplayFriendPickerEntry>) {
        friendPickerTitle = title
        friendPickerEntries = people
        friendPickerFocus = 0
        friendPickerVisible = true
    }

    fun handleTakeController() {
        sessionManager?.takeController()
    }

    private fun applyHudHost(prefs: SyncPreferences) {
        hudHostUsername = prefs.socialDisplayName ?: prefs.socialUsername ?: ""
        hudHostAvatarColor = prefs.socialAvatarColor
        hudHostUserId = prefs.socialUserId
    }

    private fun observeSessionState() {
        scope.launch {
            observe { it.sessionState }.collect { state ->
                when (state) {
                    is NetplaySessionState.Connected -> {
                        if (isGuestJoinedSession) guestSessionEverStarted = true
                        val wasReconnecting = reconnecting
                        if (!inSession) {
                            savedOrientation = activity.requestedOrientation
                            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LOCKED
                        }
                        inSession = true
                        reconnecting = false
                        disconnectPromptVisible = false
                        val peerName = resolveFriendDisplayName(state.peerUserId)
                        peerDisplayName = peerName
                        peerConnected = true
                        hudGuestAvatarColor = resolveFriendAvatarColor(state.peerUserId)
                        hudGuestUserId = state.peerUserId
                        val initRtt = sessionManager?.initialRttMs
                        if (role == NetplayMenuRole.Host &&
                            !wasReconnecting &&
                            lastJoinedToastPeerId != state.peerUserId
                        ) {
                            lastJoinedToastPeerId = state.peerUserId
                            showNotice(
                                InGameNotice(
                                    severity = NotificationSeverity.SUCCESS,
                                    title = if (initRtt != null) {
                                        NotificationText.Res(R.string.ingame_netplay_notice_joined_ping_title, listOf(initRtt))
                                    } else {
                                        NotificationText.Res(R.string.ingame_netplay_notice_joined_title)
                                    },
                                    body = peerNameText(state.peerUserId)
                                )
                            )
                        }
                        if (progressState?.stage != NetplayProgressStage.Failed) {
                            val label = NetplayQualityInfo.labelForRttMs(initRtt)
                            val readyMsg = initRtt?.let {
                                activity.getString(R.string.ingame_netplay_progress_ready_ping, it, activity.getString(label.labelRes))
                            }
                            progressState = NetplayProgressState(NetplayProgressStage.Ready, readyMsg)
                            lastAnnouncedTier = if (initRtt != null) label else null
                            tierChangeTimestamp = System.currentTimeMillis()
                            delay(800)
                            if (progressState?.stage == NetplayProgressStage.Ready) {
                                progressState = null
                            }
                        }
                    }
                    is NetplaySessionState.Idle -> {
                        if (inSession) {
                            activity.requestedOrientation = savedOrientation
                            role = null
                        }
                        inSession = false
                        peerConnected = false
                        sessionIsReserved = false
                        lastJoinedToastPeerId = null
                        lastAnnouncedTier = null
                        reconnecting = false
                        disconnectPromptVisible = false
                        if (isGuestJoinedSession && guestSessionEverStarted) {
                            Log.d(TAG, "guest session ended; closing emulator activity")
                            activity.finish()
                        }
                    }
                    is NetplaySessionState.Opening -> {
                        if (isGuestJoinedSession) guestSessionEverStarted = true
                        if (!inSession) {
                            savedOrientation = activity.requestedOrientation
                            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LOCKED
                        }
                        inSession = true
                        getRetroView().suppressAutoResume = false
                        getRetroView().resumeEmulation()
                        if (role == NetplayMenuRole.Guest) {
                            progressState = NetplayProgressState(NetplayProgressStage.RequestingJoin)
                        }
                    }
                    is NetplaySessionState.Waiting -> {
                        if (!inSession) {
                            savedOrientation = activity.requestedOrientation
                            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LOCKED
                        }
                        inSession = true
                        reconnecting = false
                        disconnectPromptVisible = false
                        progressState = null
                        peerConnected = false
                        lastJoinedToastPeerId = null
                    }
                    is NetplaySessionState.Handshaking -> {
                        if (isGuestJoinedSession) guestSessionEverStarted = true
                        if (!inSession) {
                            savedOrientation = activity.requestedOrientation
                            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LOCKED
                        }
                        inSession = true
                        getRetroView().suppressAutoResume = false
                        getRetroView().resumeEmulation()
                        progressState = NetplayProgressState(NetplayProgressStage.Connecting)
                    }
                    is NetplaySessionState.Reconnecting -> {
                        if (isGuestJoinedSession) guestSessionEverStarted = true
                        inSession = true
                        reconnecting = true
                    }
                    is NetplaySessionState.PeerDisconnected -> {
                        if (isGuestJoinedSession) guestSessionEverStarted = true
                        inSession = true
                        reconnecting = false
                        disconnectPromptPeer = resolveFriendDisplayName(state.peerUserId)
                        disconnectPromptFocus = 0
                        if (isGuestJoinedSession) {
                            disconnectPromptVisible = false
                            progressState = NetplayProgressState(
                                NetplayProgressStage.Failed,
                                activity.getString(R.string.ingame_netplay_error_lost)
                            )
                            launch {
                                delay(1500)
                                activity.finish()
                            }
                        } else {
                            disconnectPromptVisible = true
                        }
                    }
                    is NetplaySessionState.Ending -> {
                        if (inSession) {
                            activity.requestedOrientation = savedOrientation
                        }
                        inSession = false
                    }
                    is NetplaySessionState.Error -> {
                        if (isGuestJoinedSession) guestSessionEverStarted = true
                        if (inSession) {
                            activity.requestedOrientation = savedOrientation
                        }
                        inSession = false
                        progressState = NetplayProgressState(
                            NetplayProgressStage.Failed,
                            activity.getString(netplayErrorText(state.reason))
                        )
                        if (isGuestJoinedSession) {
                            launch {
                                delay(2500)
                                activity.finish()
                            }
                        }
                    }
                }
            }
        }
    }

    private fun observeRttQuality() {
        scope.launch {
            var candidateTier: NetplayQualityLabel? = null
            var candidateStartMs = 0L
            while (true) {
                delay(500)
                val driver = sessionManager?.currentDriver()
                val rtt = driver?.lastRttNanos ?: 0L
                val rttMs = if (rtt > 0L) (rtt / 1_000_000L).toInt() else null
                lastRttMs = rttMs
                if (!inSession || rttMs == null) {
                    candidateTier = null
                    rttRingCount = 0
                    rttRingIndex = 0
                    hudAveragePingMs = null
                    continue
                }
                rttRingBuffer[rttRingIndex] = rttMs
                rttRingIndex = (rttRingIndex + 1).mod(RTT_RING_BUFFER_SIZE)
                if (rttRingCount < RTT_RING_BUFFER_SIZE) rttRingCount++
                hudAveragePingMs = rttRingBuffer.take(rttRingCount).average().toInt()
                val currentTier = NetplayQualityInfo.labelForRttMs(rttMs)
                if (currentTier != lastAnnouncedTier) {
                    if (currentTier != candidateTier) {
                        candidateTier = currentTier
                        candidateStartMs = System.currentTimeMillis()
                    } else if (System.currentTimeMillis() - candidateStartMs >= TIER_CHANGE_DEBOUNCE_MS) {
                        lastAnnouncedTier = currentTier
                        tierChangeTimestamp = System.currentTimeMillis()
                        showNotice(
                            InGameNotice(
                                severity = currentTier.noticeSeverity(),
                                title = NotificationText.Res(R.string.ingame_netplay_notice_quality_title, listOf(rttMs)),
                                body = NotificationText.Res(currentTier.labelRes),
                                key = QUALITY_NOTICE_KEY
                            )
                        )
                    }
                } else {
                    candidateTier = null
                }
            }
        }
    }

    private fun observeGuestLeftEvents() {
        scope.launch {
            observe { it.guestLeftEvents }.collect { event ->
                showNotice(
                    InGameNotice(
                        severity = NotificationSeverity.INFO,
                        title = NotificationText.Res(R.string.ingame_netplay_notice_left_title),
                        body = peerNameText(event.guestUserId)
                    )
                )
                if (room != null) return@collect
                peerDisplayName = "Friend"
                peerConnected = false
                hudGuestAvatarColor = null
                hudGuestUserId = null
                lastRttMs = null
            }
        }
    }

    private fun observeJoinRequestQueue() {
        scope.launch {
            observe { it.joinRequestQueue }.collect { sessionManager?.let(::updateJoinRequestModal) }
        }
    }

    private fun observeQualityWarnings() {
        scope.launch {
            observe { it.qualityWarningPending }.collect { warning ->
                if (warning != null) {
                    qualityWarningRttMs = warning.measuredRttMs
                    qualityWarningJitterMs = warning.measuredJitterMs
                    qualityWarningLabel = warning.ratingLabel
                    qualityWarningFocus = 0
                    qualityWarningVisible = true
                } else {
                    qualityWarningVisible = false
                }
            }
        }
    }

    private fun observeProgressHints() {
        scope.launch {
            observe { it.progressHint }.collect { hint ->
                val stage = when (hint) {
                    NetplaySessionManager.ProgressHint.WaitingForHost -> NetplayProgressStage.WaitingForHost
                    NetplaySessionManager.ProgressHint.Measuring -> NetplayProgressStage.Measuring
                    NetplaySessionManager.ProgressHint.LoadingState -> NetplayProgressStage.LoadingState
                    null -> null
                }
                if (stage != null && progressState?.stage != NetplayProgressStage.Failed) {
                    progressState = NetplayProgressState(stage)
                }
            }
        }
    }

    fun triggerPendingNetplayJoin() {
        val pending = pendingJoin ?: return
        val manager = use(isRoom = pending.room != null) ?: return
        pendingJoin = null
        pending.room?.let {
            rooms?.prefersSpectating = it.prefersSpectating
            rooms?.hasConfirmed = it.hasConfirmed
        }
        role = NetplayMenuRole.Guest
        peerDisplayName = resolveFriendDisplayName(pending.hostUserId)
        hudGuestAvatarColor = resolveFriendAvatarColor(pending.hostUserId)
        hudGuestUserId = pending.hostUserId
        Log.d(TAG, "auto-join: triggered after first frame, hostUserId=${pending.hostUserId}")
        scope.launch {
            argosSocialService.connectionState
                .first { it is ArgosSocialService.ConnectionState.Connected }
            val currentSessionId = socialRepository.friends.value
                .firstOrNull { it.id == pending.hostUserId }
                ?.currentGame?.netplaySession?.sessionId?.takeIf { it.isNotEmpty() }
                ?: pending.sessionId
            if (pending.room != null) {
                withTimeoutOrNull(NETPLAY_STATUS_TIMEOUT_MS) { argosSocialService.netplayStatus.first { it != null } }
            }
            Log.d(TAG, "auto-join: calling joinSession (intent=${pending.sessionId}, current=$currentSessionId)")
            runCatching {
                manager.joinSession(currentSessionId, pending.hostUserId)
            }.onFailure { err ->
                Log.w(TAG, "auto-join from intent failed: ${err.message}")
            }
            Log.d(TAG, "auto-join: joinSession returned")
        }
    }

    private fun knownName(userId: String): String? {
        val inRoom = room?.participant(userId)?.person?.name
        return (inRoom ?: socialRepository.friends.value.firstOrNull { it.id == userId }?.displayName)?.also { names[userId] = it }
            ?: names[userId]
    }

    private fun resolveFriendDisplayName(userId: String): String = knownName(userId) ?: "Friend"

    private fun peerNameText(userId: String): NotificationText =
        knownName(userId)
            ?.let { NotificationText.Raw(it) }
            ?: NotificationText.Res(R.string.ingame_netplay_notice_peer_fallback)

    private fun NetplayQualityLabel.noticeSeverity(): NotificationSeverity = when (this) {
        NetplayQualityLabel.Excellent, NetplayQualityLabel.Good -> NotificationSeverity.SUCCESS
        NetplayQualityLabel.Fair, NetplayQualityLabel.Poor -> NotificationSeverity.WARNING
        NetplayQualityLabel.Bad -> NotificationSeverity.ERROR
    }

    private fun notify(severity: NotificationSeverity, @StringRes title: Int, body: NotificationText? = null) {
        showNotice(
            InGameNotice(
                severity = severity,
                title = NotificationText.Res(title),
                body = body
            )
        )
    }

    private fun resolveFriendAvatarColor(userId: String): String? {
        return room?.participant(userId)?.person?.avatarColor
            ?: socialRepository.friends.value.firstOrNull { it.id == userId }?.avatarColor
    }

    fun isCoreSupported(): Boolean {
        val coreId = getResolvedCoreId() ?: return false
        val core = LibretroCoreRegistry.getCoreById(coreId) ?: return false
        return core.netplaySupport == NetplaySupportLevel.SUPPORTED
    }

    private suspend fun gameSeats(): Int =
        if (active.value === rooms) roomSeats() else netplaySeats(gameDao.getById(getGameId())?.players)

    private suspend fun roomSeats(): Int {
        val controllers = getResolvedCoreId()?.let(LibretroCoreRegistry::getCoreById)?.controllers ?: MAX_NETPLAY_SEATS
        return netplaySeats(gameDao.getById(getGameId())?.players, most = minOf(controllers, MAX_ROOM_SEATS))
    }

    fun showModePicker() {
        scope.launch {
            val most = if (serverOpensRooms()) roomSeats() else null
            val visibility = roomVisibility()
            sizeChoice = most?.let { seats ->
                val last = sizeChoice?.takeIf { it.mostPlayers == seats }
                    ?: NetplaySizeChoice(minOf(NetplayRoomSession.DEFAULT_PLAYERS, seats), NetplayRoomSession.DEFAULT_SPECTATORS, seats)
                last.copy(visibility = visibility)
            }
            modePickerFocus = 0
            modePickerVisible = true
        }
    }

    private suspend fun roomVisibility(): NetplayVisibility {
        val prefs = syncPreferencesRepository.preferences.first()
        val igdbId = gameDao.getById(getGameId())?.igdbId?.toInt()
        val isPrivate = igdbId != null && igdbId in syncPreferencesRepository.hiddenGameIds().first()
        return when {
            prefs.socialShowNowPlaying && prefs.socialOnlineStatusEnabled && !isPrivate -> NetplayVisibility.SHOWN
            argosSocialService.netplayStatus.value?.canHideRooms == true -> NetplayVisibility.HIDDEN
            else -> NetplayVisibility.REVEALED
        }
    }

    private fun useChosenSize() {
        val choice = sizeChoice ?: return
        rooms?.size = NetplayRoomSize(choice.players, choice.spectators)
        rooms?.isHidden = choice.visibility == NetplayVisibility.HIDDEN
    }

    private fun buildOpenPayload(): NetplayOpenPayload? {
        val coreId = getResolvedCoreId() ?: return null
        val romFile = File(getRomPath())
        val romHash = RomHashComputer.computeRomHashPrefix(romFile) ?: return null
        val coreHash = coreHashCache.getHashForCore(getCorePath()) ?: return null
        val gameId = getGameId()
        val igdbId = if (gameId != -1L) {
            runBlocking { gameDao.getById(gameId) }?.igdbId?.toInt()
        } else null
        return NetplayOpenPayload(
            gameIgdbId = igdbId,
            gameTitle = getGameName(),
            coreId = coreId,
            romHashPrefix = romHash,
            coreHash = coreHash
        )
    }

    fun handleOpenWithMode(mode: NetplaySessionMode) {
        val manager = use(isRoom = serverOpensRooms()) ?: run {
            notify(
                NotificationSeverity.ERROR,
                R.string.ingame_netplay_notice_open_unavailable_title,
                NotificationText.Res(R.string.ingame_netplay_notice_open_unavailable_body)
            )
            return
        }
        val payload = buildOpenPayload() ?: run {
            notify(
                NotificationSeverity.ERROR,
                R.string.ingame_netplay_notice_open_hash_title,
                NotificationText.Res(R.string.ingame_netplay_notice_open_hash_body)
            )
            return
        }
        useChosenSize()
        manager.sessionMode = mode
        hudSessionMode = mode
        role = NetplayMenuRole.Host
        getRetroView().suppressAutoResume = false
        getRetroView().resumeEmulation()
        scope.launch {
            manager.openServer(payload, gameSeats()).fold(
                onSuccess = { _ ->
                    val modeLabel = when (mode) {
                        NetplaySessionMode.OPEN -> R.string.ingame_netplay_notice_opened_open_body
                        NetplaySessionMode.PRIVATE -> R.string.ingame_netplay_notice_opened_private_body
                        NetplaySessionMode.INVITE_ONLY -> R.string.ingame_netplay_notice_opened_invite_body
                    }
                    notify(
                        NotificationSeverity.SUCCESS,
                        R.string.ingame_netplay_notice_opened_title,
                        NotificationText.Res(modeLabel)
                    )
                },
                onFailure = { e ->
                    role = null
                    Log.w(TAG, "openServer failed", e)
                    notify(
                        NotificationSeverity.ERROR,
                        R.string.ingame_netplay_notice_open_failed_title,
                        NotificationText.Res(R.string.ingame_netplay_notice_open_failed_body)
                    )
                }
            )
        }
    }

    fun handleInviteFriend() {
        if (sessionManager == null) {
            notify(
                NotificationSeverity.ERROR,
                R.string.ingame_netplay_notice_invite_unavailable_title,
                NotificationText.Res(R.string.ingame_netplay_notice_invite_unavailable_body)
            )
            return
        }
        val onlineFriends = socialRepository.friends.value
            .asSequence()
            .filter { it.friendshipStatus == FriendshipStatus.ACCEPTED }
            .filter { it.presence != null && it.presence != PresenceStatus.OFFLINE }
            .map { friend ->
                NetplayFriendPickerEntry(
                    userId = friend.id,
                    displayName = friend.displayName,
                    avatarColorHex = friend.avatarColor,
                    avatarUrl = friend.avatarUrl,
                    isOnline = true
                )
            }
            .toList()
        val present = room?.participants.orEmpty().map { it.person.userId }
        showPeople(R.string.ingame_netplay_friend_picker_title, onlineFriends.filter { it.userId !in present })
    }

    fun onFriendPicked(friend: NetplayFriendPickerEntry) {
        friendPickerVisible = false
        when (friendPickerTitle) {
            R.string.ingame_netplay_pass_picker_title -> {
                rooms?.passTo(friend.userId)
                return
            }
            R.string.ingame_netplay_remove_picker_title -> {
                rooms?.remove(friend.userId)
                return
            }
        }
        val current = sessionManager ?: return
        val state = current.sessionState.value
        val isOpen = state is NetplaySessionState.Waiting || state is NetplaySessionState.Connected
        val manager = if (isOpen) current else use(isRoom = serverOpensRooms()) ?: return
        scope.launch {
            if (isOpen) {
                val isRoom = manager === rooms
                if (!isRoom) manager.sessionMode = NetplaySessionMode.INVITE_ONLY
                val ok = manager.reserveSession(friend.userId)
                if (ok && !isRoom) sessionIsReserved = true
                if (ok) {
                    notify(
                        NotificationSeverity.SUCCESS,
                        R.string.ingame_netplay_notice_invite_sent_title,
                        NotificationText.Raw(friend.displayName)
                    )
                } else {
                    notify(
                        NotificationSeverity.ERROR,
                        R.string.ingame_netplay_notice_invite_failed_title,
                        NotificationText.Raw(friend.displayName)
                    )
                }
            } else {
                val payload = buildOpenPayload() ?: run {
                    notify(
                        NotificationSeverity.ERROR,
                        R.string.ingame_netplay_notice_invite_hash_title,
                        NotificationText.Res(R.string.ingame_netplay_notice_invite_hash_body)
                    )
                    return@launch
                }
                useChosenSize()
                manager.sessionMode = NetplaySessionMode.INVITE_ONLY
                hudSessionMode = NetplaySessionMode.INVITE_ONLY
                role = NetplayMenuRole.Host
                val result = manager.openServer(payload, gameSeats())
                result.fold(
                    onSuccess = {
                        val reserved = manager.reserveSession(friend.userId)
                        val staysInviteOnly = manager === rooms && sizeChoice?.visibility != NetplayVisibility.SHOWN
                        if (reserved && !staysInviteOnly) sessionIsReserved = true
                        if (reserved) {
                            notify(
                                NotificationSeverity.SUCCESS,
                                R.string.ingame_netplay_notice_open_invite_sent_title,
                                NotificationText.Raw(friend.displayName)
                            )
                        } else {
                            notify(
                                NotificationSeverity.WARNING,
                                R.string.ingame_netplay_notice_open_invite_failed_title,
                                NotificationText.Res(R.string.ingame_netplay_notice_open_invite_failed_body)
                            )
                        }
                    },
                    onFailure = { e ->
                        role = null
                        Log.w(TAG, "openServer for invite failed", e)
                        notify(
                            NotificationSeverity.ERROR,
                            R.string.ingame_netplay_notice_invite_open_failed_title,
                            NotificationText.Res(R.string.ingame_netplay_notice_invite_open_failed_body)
                        )
                    }
                )
            }
        }
    }

    fun handleClearReservation() {
        val manager = sessionManager ?: return
        scope.launch {
            val ok = manager.reserveSession(null)
            if (ok) {
                sessionIsReserved = false
                manager.sessionMode = NetplaySessionMode.OPEN
                hudSessionMode = NetplaySessionMode.OPEN
                val head = manager.joinRequestQueue.value.firstOrNull()
                if (head != null) {
                    manager.acceptJoin(head.fromUserId)
                }
                notify(NotificationSeverity.SUCCESS, R.string.ingame_netplay_notice_reservation_cleared_title)
            } else {
                notify(
                    NotificationSeverity.ERROR,
                    R.string.ingame_netplay_notice_reservation_failed_title,
                    NotificationText.Res(R.string.ingame_netplay_notice_reservation_failed_body)
                )
            }
        }
    }

    fun handleJoinRequestAccept() {
        val manager = sessionManager ?: return
        val userId = joinRequestUserId
        joinRequestVisible = false
        scope.launch { manager.acceptJoin(userId) }
    }

    fun handleJoinRequestDecline() {
        val manager = sessionManager ?: return
        val userId = joinRequestUserId
        manager.declineJoin(userId, "host_declined")
        updateJoinRequestModal(manager)
    }

    private fun updateJoinRequestModal(manager: NetplaySessions) {
        val queue = manager.joinRequestQueue.value
        val head = queue.firstOrNull()
        val canAnswer = manager === rooms ||
            manager.sessionMode == NetplaySessionMode.PRIVATE && manager.sessionState.value is NetplaySessionState.Waiting
        if (head != null && canAnswer) {
            joinRequestUserId = head.fromUserId
            joinRequestName = socialRepository.friends.value
                .firstOrNull { it.id == head.fromUserId }?.displayName ?: head.fromUsername
            joinRequestFocus = 0
            joinRequestVisible = true
        } else {
            joinRequestVisible = false
        }
    }

    fun handleQualityAccept() {
        qualityWarningVisible = false
        sessionManager?.acceptQualityWarning()
    }

    fun handleQualityDecline() {
        qualityWarningVisible = false
        sessionManager?.declineQualityWarning()
    }

    fun handleKeepSession() {
        disconnectPromptVisible = false
        val manager = sessionManager ?: return
        scope.launch { manager.onHostKeepSession() }
    }

    fun handleCloseAfterDisconnect() {
        disconnectPromptVisible = false
        val manager = sessionManager ?: return
        scope.launch {
            manager.onHostCloseAfterDisconnect()
            activity.finish()
        }
    }

    fun handleCloseSession() {
        val manager = sessionManager ?: return
        val currentRole = role
        scope.launch {
            val state = manager.sessionState.value
            if (manager === rooms ||
                state is NetplaySessionState.Waiting ||
                state is NetplaySessionState.Connected ||
                state is NetplaySessionState.Handshaking
            ) {
                if (currentRole == NetplayMenuRole.Guest) manager.leaveSession() else manager.closeServer()
            }
        }
    }

    fun gracefullyEndIfActive() {
        val manager = sessionManager ?: return
        val state = manager.sessionState.value
        if (state is NetplaySessionState.Idle) return
        runBlocking {
            withTimeoutOrNull(NETPLAY_CLOSE_TIMEOUT_MS) {
                if (role == NetplayMenuRole.Guest) manager.leaveSession() else manager.closeServer()
            }
        }
    }

    fun shutdown() {
        pairs?.shutdown()
        rooms?.shutdown()
        pairs = null
        rooms = null
        active.value = null
        scratchDir?.takeIf { it.exists() }?.deleteRecursively()
        scratchDir = null
    }

    companion object {
        private const val TAG = "NetplayCoordinator"
        private const val NETPLAY_CLOSE_TIMEOUT_MS = 500L
        private const val NETPLAY_STATUS_TIMEOUT_MS = 10_000L
        private const val TIER_CHANGE_DEBOUNCE_MS = 2000L
        private const val RTT_RING_BUFFER_SIZE = 6
        private const val QUALITY_NOTICE_KEY = "netplay-quality"
    }
}
