package com.nendo.argosy.libretro.linkplay

import android.annotation.SuppressLint
import android.content.res.Configuration
import android.os.Bundle
import android.hardware.input.InputManager
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.lifecycleScope
import com.nendo.argosy.R
import com.nendo.argosy.core.input.ControllerDetector
import com.nendo.argosy.core.input.pads.JoyCons
import com.nendo.argosy.core.input.pads.PadInput
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.PlaySessionTracker
import com.nendo.argosy.data.model.GameOverlayLayout
import com.nendo.argosy.data.netplay.CandidateGatherer
import com.nendo.argosy.data.netplay.HandshakeRoomConnector
import com.nendo.argosy.data.netplay.HostedRoomPresence
import com.nendo.argosy.data.netplay.LinkRoom
import com.nendo.argosy.data.netplay.LinkRoomSession
import com.nendo.argosy.data.netplay.LockstepDriver
import com.nendo.argosy.data.netplay.NetplayHandshake
import com.nendo.argosy.data.netplay.NetplayRoomLink
import com.nendo.argosy.data.netplay.RealLibretroNetplayOps
import com.nendo.argosy.data.netplay.RoomConnected
import com.nendo.argosy.data.preferences.BuiltinEmulatorPreferencesRepository
import com.nendo.argosy.data.preferences.BuiltinEmulatorSettings
import com.nendo.argosy.data.preferences.NoticeCorner
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.preferences.UserPreferencesRepository
import com.nendo.argosy.data.repository.GameOverlayLayoutRepository
import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.data.repository.InputConfigRepository
import com.nendo.argosy.data.repository.TouchLayoutRepository
import com.nendo.argosy.data.social.ArgosSocialService
import com.nendo.argosy.data.social.FriendshipStatus
import com.nendo.argosy.data.social.HostedLinkGame
import com.nendo.argosy.data.social.NetplayAccess
import com.nendo.argosy.data.social.NetplayPerson
import com.nendo.argosy.data.social.PresenceStatus
import com.nendo.argosy.data.social.SocialRepository
import com.nendo.argosy.libretro.LibretroActivity
import com.nendo.argosy.libretro.slot.endBuiltInSessionIfOwned
import com.nendo.argosy.libretro.touch.OnScreenControlsHost
import com.nendo.argosy.libretro.touch.TouchControlsRotation
import com.nendo.argosy.libretro.touch.TouchControlsSession
import com.nendo.argosy.libretro.ui.LibretroGamepadInputHandler
import com.nendo.argosy.libretro.ui.LibretroMenuInputHandler
import com.nendo.argosy.libretro.ui.NetplayBorderHud
import com.nendo.argosy.libretro.ui.NetplayFriendPickerDialog
import com.nendo.argosy.libretro.ui.NetplayFriendPickerEntry
import com.nendo.argosy.libretro.ui.NetplayJoinRequestDialog
import com.nendo.argosy.libretro.ui.NetplayPlayers
import com.nendo.argosy.libretro.ui.NetplayVisibility
import com.nendo.argosy.libretro.ui.netplayVisibility
import com.nendo.argosy.libretro.ui.playerListPlace
import com.nendo.argosy.ui.common.OverlayKind
import com.nendo.argosy.ui.common.OverlayRequest
import com.nendo.argosy.ui.common.overlayAlignment
import com.nendo.argosy.ui.common.placeOverlays
import com.nendo.argosy.ui.components.friends.LocalPersonAvatars
import com.nendo.argosy.ui.input.GamepadEvent
import com.nendo.argosy.ui.input.GamepadInput
import com.nendo.argosy.ui.input.HapticFeedbackManager
import com.nendo.argosy.ui.input.InputDispatcher
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.JoyConStickKeys
import com.nendo.argosy.ui.input.LocalGamepadInputHandler
import com.nendo.argosy.ui.input.SoundFeedbackManager
import com.nendo.argosy.ui.input.applyFeedbackPreferences
import com.nendo.argosy.ui.notification.InGameNoticeHost
import com.nendo.argosy.ui.notification.InGameNoticeOverlay
import com.nendo.argosy.ui.notification.bandEdgeInsets
import com.nendo.argosy.ui.theme.ALauncherTheme
import com.nendo.argosy.util.AppPaths
import com.nendo.argosy.util.hideSystemBars
import com.nendo.argosy.util.installImmersiveMode
import com.swordfish.libretrodroid.GLRetroView
import com.swordfish.libretrodroid.GLRetroViewData
import com.swordfish.libretrodroid.LibretroDroid
import com.swordfish.libretrodroid.LinkedGames
import com.swordfish.libretrodroid.Variable
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Plays a link match: two linked consoles on this device, in step with the partner's device.
 */
@AndroidEntryPoint
open class LinkPlayActivity : ComponentActivity(), LinkPlayStage {

    @Inject lateinit var games: LinkGames
    @Inject lateinit var library: GameRepository
    @Inject lateinit var saves: LinkPlayerSaves
    @Inject lateinit var matches: LinkMatches
    @Inject lateinit var screens: LinkPlayScreens
    @Inject lateinit var social: ArgosSocialService
    @Inject lateinit var friends: SocialRepository
    @Inject lateinit var syncPreferences: SyncPreferencesRepository
    @Inject lateinit var preferences: UserPreferencesRepository
    @Inject lateinit var playerPreferences: BuiltinEmulatorPreferencesRepository
    @Inject lateinit var touchLayouts: TouchLayoutRepository
    @Inject lateinit var overlayLayouts: GameOverlayLayoutRepository
    @Inject lateinit var inputConfig: InputConfigRepository
    @Inject lateinit var playSessions: PlaySessionTracker
    @Inject lateinit var haptics: HapticFeedbackManager
    @Inject lateinit var sounds: SoundFeedbackManager

    private lateinit var game: LinkPlayGame
    private lateinit var controller: LinkPlayController
    private lateinit var container: FrameLayout
    private lateinit var input: LinkPlayInput
    private var dialogs: LibretroGamepadInputHandler? = null
    private var retroView: GLRetroView? by mutableStateOf(null)
    private var settings by mutableStateOf<BuiltinEmulatorSettings?>(null)
    private var visibility by mutableStateOf(NetplayVisibility.HIDDEN)
    private var hasPad by mutableStateOf(false)
    private var isMenuOpen by mutableStateOf(false)
    private var isWaitingHidden by mutableStateOf(false)
    private var isInviting by mutableStateOf(false)
    private var focus by mutableIntStateOf(0)
    private var self by mutableStateOf<NetplayPerson?>(null)
    private var openedAs by mutableStateOf<NetplayAccess?>(null)
    private var noticeCorner by mutableStateOf(NoticeCorner.DEFAULT)
    private val notices = InGameNoticeHost()
    private var dialogInput: InputHandler? = null
    private val joyConStickKeys = JoyConStickKeys(lifecycleScope) { event -> dialogInput != null && dispatchKeyEvent(event) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val requested = LinkPlayIntents.gameOf(this, intent)?.takeIf { LinkCore.forPlatform(it.platformSlug) != null }
        if (requested == null || savedInstanceState != null) return finish()
        game = requested
        installImmersiveMode()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hasPad = ControllerDetector.isAnyGamepadConnected()
        input = LinkPlayInput(inputConfig, game, requireNotNull(LinkCore.forPlatform(game.platformSlug)).coreId, lifecycleScope, ::openMenu)
        container = FrameLayout(this)
        container.addView(ComposeView(this).apply { setContent { Overlay() } })
        setContentView(container)
        onBackPressedDispatcher.addCallback(this) {
            if (dialogInput != null) dialogs?.dispatch(GamepadInput(GamepadEvent.Back)) else openMenu()
        }
        lifecycleScope.launch {
            val prefs = preferences.preferences.first()
            applyFeedbackPreferences(prefs, haptics, sounds)
            noticeCorner = prefs.app.noticeCorner
            dialogs = LibretroGamepadInputHandler(LibretroMenuInputHandler(prefs.controls.controllerProfiles), InputDispatcher(haptics, sounds), { dialogInput })
        }
        lifecycleScope.launch { playerPreferences.getBuiltinEmulatorSettings().collect { settings = it } }
        lifecycleScope.launch {
            val account = syncPreferences.preferences.first()
            self = NetplayPerson(
                userId = account.socialUserId.orEmpty(),
                name = account.socialDisplayName ?: account.socialUsername.orEmpty(),
                avatarColor = account.socialAvatarColor
            )
            visibility = netplayVisibility(
                prefs = account,
                game = library.getById(game.gameId),
                privateGames = syncPreferences.privateGameMarks().first(),
                canHideRooms = social.netplayStatus.value?.canHideRooms == true
            )
        }
        controller = LinkPlayController(
            game = game,
            join = LinkPlayIntents.roomOf(intent),
            parts = parts(),
            stage = this,
            session = session(),
            openRoom = ::room
        )
        screens.opened(this, ::finishAndRemoveTask)
        controller.start()
    }

    protected open fun parts() = LinkPlayController.Parts(games, saves, matches, showNotice = { notices.show(it) })

    protected open fun room(onLink: (RoomConnected) -> Unit): LinkRoom {
        val messages = NetplayRoomLink(social)
        val handshake = NetplayHandshake(CandidateGatherer(), social)
        return LinkRoomSession(
            messages = messages,
            connector = HandshakeRoomConnector(handshake, messages, CoroutineScope(SupervisorJob() + Dispatchers.Default)),
            selfId = { syncPreferences.preferences.first().socialUserId },
            presence = presence(),
            onLink = onLink
        )
    }

    private fun presence() = object : HostedRoomPresence {
        override fun begin(isHidden: Boolean) {
            social.hostedLinkGame.value = HostedLinkGame(game.gameId, isHidden)
        }

        override fun end() {
            social.hostedLinkGame.value = null
        }
    }

    protected open fun session(): LinkPlaySession = object : LinkPlaySession {
        override fun start() = playSessions.startSession(
            gameId = game.gameId,
            emulatorPackage = EmulatorRegistry.BUILTIN_PACKAGE,
            coreName = game.coreName,
            variantFileId = game.variantFileId,
            isLinkMatch = true
        )

        override suspend fun end() = endBuiltInSessionIfOwned(playSessions, game.gameId, game.variantFileId, skipSaveSync = false)
    }

    private val player = SingleLoad(LockstepDriver.LOAD_LIMIT, ::startLoading)

    override suspend fun load(games: LinkedGames, core: LinkCore): GLRetroView? = player.load(games to core)

    private suspend fun startLoading(shown: Pair<LinkedGames, LinkCore>): SingleLoad.Loading<GLRetroView> {
        val (games, core) = shown
        val chosen = playerPreferences.getBuiltinEmulatorSettings().first()
        val data = GLRetroViewData(this).apply {
            coreFilePath = games.corePath
            linkedGames = games
            systemDirectory = intent.getStringExtra(LibretroActivity.EXTRA_SYSTEM_DIR) ?: AppPaths.libretroSystemDir(filesDir).path
            savesDirectory = cacheDir.path
            variables = core.variables.map { (key, value) -> Variable(key, value) }.toTypedArray()
            preferLowLatencyAudio = chosen.lowLatencyAudio
            rumbleEventsEnabled = false
        }
        val view = GLRetroView(this, data)
        val isLoaded = CompletableDeferred<Boolean>()
        view.netplayTick = RealLibretroNetplayOps::renderFrameOnly
        lifecycleScope.launch { view.getGLRetroEvents().collect { if (it is GLRetroView.GLRetroEvents.SurfaceCreated) isLoaded.complete(true) } }
        lifecycleScope.launch { view.getGLRetroErrors().collect { isLoaded.complete(false) } }
        input.attach(view)
        container.addView(view, 0)
        lifecycle.addObserver(view)
        retroView = view
        return SingleLoad.Loading(view, isLoaded)
    }

    override fun play(driver: LockstepDriver) {
        LibretroDroid.setNetplayActive(true)
        retroView?.netplayTick = driver::tick
    }

    override fun stop() {
        LibretroDroid.setNetplayActive(false)
        retroView?.netplayTick = RealLibretroNetplayOps::renderFrameOnly
    }

    private fun openMenu() {
        val state = controller.state.value
        if (state is LinkPlayState.Playing && !isMenuOpen) {
            input.releaseHeldButtons()
            isMenuOpen = true
        }
    }

    @Composable
    private fun Overlay() {
        ALauncherTheme {
            CompositionLocalProvider(
                LocalGamepadInputHandler provides dialogs,
                LocalPersonAvatars provides friends.avatars.collectAsState().value
            ) {
                val state by controller.state.collectAsState()
                val shown = settings
                if (retroView != null && shown != null && state is LinkPlayState.Playing) {
                    OnScreenControlsHost(
                        session = TouchControlsSession(
                            platformSlug = game.platformSlug,
                            coreId = LinkCore.forPlatform(game.platformSlug)?.coreId,
                            hwCoreSaveStatesEnabled = false,
                            isGamepadConnected = hasPad,
                            isLinkMatch = true
                        ),
                        rotation = TouchControlsRotation(
                            orientation = resources.configuration.orientation.takeIf { it != Configuration.ORIENTATION_UNDEFINED }
                                ?: Configuration.ORIENTATION_LANDSCAPE,
                            rotation = 0,
                            baseline = 0
                        ),
                        settings = shown,
                        repository = touchLayouts,
                        actions = input.touch,
                        editing = null
                    )
                }
                dialogInput = Dialog(state)
                Box(modifier = Modifier.fillMaxSize()) {
                    val list by remember { overlayLayouts.universal.map { it.players } }.collectAsState(GameOverlayLayout().players)
                    val placements = placeOverlays(
                        listOfNotNull(
                            OverlayRequest(OverlayKind.PLAYER_LIST, list.corner).takeIf { state is LinkPlayState.Playing },
                            OverlayRequest(OverlayKind.NOTICES, noticeCorner)
                        )
                    )
                    placements[OverlayKind.PLAYER_LIST]?.takeUnless { isMenuOpen }?.let { RoomHud(playerListPlace(it, list.floating)) }
                    val placement = placements.getValue(OverlayKind.NOTICES)
                    InGameNoticeOverlay(
                        host = notices,
                        corner = placement.corner,
                        modifier = Modifier.align(placement.corner.overlayAlignment).padding(placement.bandEdgeInsets())
                    )
                }
            }
        }
    }

    @Composable
    private fun RoomHud(modifier: Modifier) {
        val partner by controller.partner.collectAsState()
        NetplayBorderHud(
            gameTitle = game.title,
            sessionMode = openedAs?.shownMode(),
            averagePingMs = partner?.averagePingMs,
            players = players().inGame,
            spectators = emptyList(),
            modifier = modifier
        )
    }

    @Composable
    private fun Dialog(state: LinkPlayState): InputHandler? = when (state) {
        LinkPlayState.Choosing -> if (isInviting) FriendPicker { open(NetplayAccess.INVITE_ONLY, it) } else ModePicker()
        is LinkPlayState.Working -> LinkPlayWorking(
            step = state.step,
            core = LinkCore.forPlatform(game.platformSlug),
            players = if (controller.partner.collectAsState().value == null) NetplayPlayers() else players(),
            onLeave = controller::leave
        )
        is LinkPlayState.Open -> {
            val asking = state.asking
            when {
                isInviting -> FriendPicker(controller::invite)
                asking != null -> NetplayJoinRequestDialog(
                    username = asking.name,
                    focusedIndex = focus.coerceAtMost(1),
                    onFocusChange = { focus = it },
                    onAccept = { controller.answer(asking, isAccepted = true) },
                    onDecline = { controller.answer(asking, isAccepted = false) }
                )
                else -> LinkPlayRoom(LinkRoomMoment.OPEN, game.title, players(), onStay = ::startInviting, onEnd = controller::leave)
            }
        }
        is LinkPlayState.Playing -> {
            if (!state.isWaiting) isWaitingHidden = false
            when {
                state.isWaiting && !isWaitingHidden && !isMenuOpen ->
                    LinkPlayRoom(LinkRoomMoment.WAITING, state.partner, players(), onStay = { isWaitingHidden = true }, onEnd = controller::leave)
                isMenuOpen ->
                    LinkPlayRoom(LinkRoomMoment.MENU, state.partner, players(), onStay = { isMenuOpen = false }, onEnd = controller::leave)
                else -> null
            }
        }
        is LinkPlayState.Ended -> LinkPlayEnded(state, LinkCore.forPlatform(game.platformSlug), onClose = ::finish)
        LinkPlayState.Closed -> {
            finish()
            null
        }
    }

    @Composable
    private fun players(): NetplayPlayers {
        val partner by controller.partner.collectAsState()
        val own = self ?: return NetplayPlayers()
        return linkPlayers(own, game.title, isHost = LinkPlayIntents.roomOf(intent) == null, partner)
    }

    @Composable
    private fun ModePicker(): InputHandler = LinkPlayModePicker(
        visibility = visibility,
        onSelect = { if (it == NetplayAccess.INVITE_ONLY) startInviting() else open(it) },
        onDismiss = controller::leave
    )

    private fun open(access: NetplayAccess, friendId: String? = null) {
        openedAs = access
        controller.open(access, isHidden = visibility == NetplayVisibility.HIDDEN, friendId)
    }

    private fun startInviting() {
        focus = 0
        isInviting = true
    }

    @Composable
    private fun FriendPicker(onPick: (String) -> Unit): InputHandler {
        val all by friends.friends.collectAsState()
        val online = all.filter { it.friendshipStatus == FriendshipStatus.ACCEPTED && it.presence != null && it.presence != PresenceStatus.OFFLINE }
        return NetplayFriendPickerDialog(
            title = stringResource(R.string.ingame_netplay_friend_picker_title),
            friends = online.map { NetplayFriendPickerEntry(it.id, it.displayName, it.avatarColor, it.avatarUrl, isOnline = true) },
            focusedIndex = focus,
            onFocusChange = { focus = it },
            onSelect = {
                isInviting = false
                focus = 0
                onPick(it.userId)
            },
            onDismiss = {
                isInviting = false
                focus = 0
            }
        )
    }

    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(received: KeyEvent): Boolean {
        val event = PadInput.translate(received) ?: return true
        val open = dialogInput
        if (open != null) return dialogs?.handleKeyEvent(event) == true || super.dispatchKeyEvent(event)
        if (event.keyCode == KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(event)
        return input.onKey(event) || super.dispatchKeyEvent(event)
    }

    override fun onGenericMotionEvent(received: MotionEvent): Boolean {
        val event = PadInput.translate(received)
        hasPad = hasPad || ControllerDetector.isAnyGamepadConnected()
        if (dialogInput != null) {
            return dialogs?.handleMotionEvent(event) == true || joyConStickKeys.onMotion(event) || super.onGenericMotionEvent(event)
        }
        joyConStickKeys.clear()
        return input.onMotion(event) || super.onGenericMotionEvent(event)
    }

    private val padListener = object : InputManager.InputDeviceListener {
        override fun onInputDeviceAdded(deviceId: Int) = Unit
        override fun onInputDeviceChanged(deviceId: Int) = Unit
        override fun onInputDeviceRemoved(deviceId: Int) = input.releaseHeldButtons()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) joyConStickKeys.clear()
    }

    override fun onResume() {
        super.onResume()
        window.hideSystemBars()
        getSystemService(InputManager::class.java)?.registerInputDeviceListener(padListener, null)
        JoyCons.setInGame(true)
        playSessions.onBuiltInGameResumed()
    }

    override fun onPause() {
        getSystemService(InputManager::class.java)?.unregisterInputDeviceListener(padListener)
        JoyCons.setInGame(false)
        playSessions.onBuiltInGamePaused()
        super.onPause()
    }

    override fun onDestroy() {
        if (::controller.isInitialized) controller.close().invokeOnCompletion { screens.settled(this) }
        retroView?.destroyNative()
        super.onDestroy()
    }
}
