package com.nendo.argosy.ui.quickpanel

import android.content.Context
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.os.Build
import android.provider.Settings
import android.util.Log
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.compose.LocalActivityResultRegistryOwner
import android.app.Activity
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.core.app.ActivityOptionsCompat
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.nendo.argosy.hardware.ComposeWindowOwner
import com.nendo.argosy.DualScreenManagerHolder
import com.nendo.argosy.core.input.ConnectedControllerTracker
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.core.input.pads.PadInput
import com.nendo.argosy.data.music.analysis.TrackAnalysisStore
import com.nendo.argosy.data.preferences.ControlsPreferences
import com.nendo.argosy.data.preferences.ControlsPreferencesRepository
import com.nendo.argosy.data.preferences.DisplayPreferencesRepository
import com.nendo.argosy.data.preferences.NowPlayingPreferencesRepository
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.ui.audio.AmbientMusicSwitch
import com.nendo.argosy.data.preferences.UserPreferencesRepository
import com.nendo.argosy.data.social.SocialRepository
import com.nendo.argosy.hardware.AmbientLedManager
import com.nendo.argosy.hardware.LEDController
import com.nendo.argosy.hardware.BrightnessController
import com.nendo.argosy.hardware.DevicePerformanceResolver
import com.nendo.argosy.hardware.PerformanceModeStore
import com.nendo.argosy.hardware.DisplayRefreshController
import com.nendo.argosy.hardware.HardwareStatsReader
import com.nendo.argosy.hardware.RadioController
import com.nendo.argosy.hardware.VolumeController
import com.nendo.argosy.ui.audio.AmbientAudioManager
import com.nendo.argosy.ui.audio.book.BookControls
import com.nendo.argosy.core.notification.ActivityHistory
import com.nendo.argosy.data.download.DownloadManager
import com.nendo.argosy.data.sync.SyncQueueManager
import com.nendo.argosy.hardware.PowerActions
import com.nendo.argosy.ui.components.FooterHost
import com.nendo.argosy.ui.components.FooterHostController
import com.nendo.argosy.ui.components.LocalFooterHost
import com.nendo.argosy.ui.components.activity.QuickActivityController
import com.nendo.argosy.ui.components.power.QuickPowerController
import com.nendo.argosy.ui.components.power.QuickPowerModals
import com.nendo.argosy.ui.components.QuickSettingsController
import com.nendo.argosy.ui.components.QuickSettingsInputRouter
import com.nendo.argosy.ui.components.QuickSettingsPage
import com.nendo.argosy.ui.components.QuickSettingsPanel
import com.nendo.argosy.ui.components.connections.QuickConnectionsController
import com.nendo.argosy.ui.components.connections.QuickConnectionsEffects
import com.nendo.argosy.ui.components.connections.QuickConnectionsInputHandler
import com.nendo.argosy.ui.components.connections.QuickConnectionsModals
import com.nendo.argosy.ui.components.connections.QuickSettingsConnectionsPage
import com.nendo.argosy.ui.components.friends.QuickFriendsController
import com.nendo.argosy.ui.components.friends.QuickFriendsInputHandler
import com.nendo.argosy.ui.components.friends.QuickFriendsModals
import com.nendo.argosy.ui.components.friends.LocalPersonAvatars
import com.nendo.argosy.ui.components.friends.QuickSettingsFriendsPage
import com.nendo.argosy.ui.components.musicplayer.MusicPlayerInputHandler
import com.nendo.argosy.ui.components.musicplayer.MusicPlayerViewModel
import com.nendo.argosy.ui.components.musicplayer.QuickSettingsMusicPage
import com.nendo.argosy.ui.input.GamepadInput
import com.nendo.argosy.ui.input.HapticFeedbackManager
import com.nendo.argosy.ui.input.InputDispatcher
import com.nendo.argosy.ui.input.JoyConStickKeys
import com.nendo.argosy.ui.input.LocalButtonGlyphs
import com.nendo.argosy.ui.input.LocalInputDispatcher
import com.nendo.argosy.ui.input.LocalModalPresence
import com.nendo.argosy.ui.input.SoundFeedbackManager
import com.nendo.argosy.ui.input.buttonGlyphs
import com.nendo.argosy.ui.input.gamepadEventFor
import com.nendo.argosy.ui.input.GamepadEvent
import com.nendo.argosy.core.input.forDevice
import com.nendo.argosy.data.preferences.ActiveControllerProfiles
import com.nendo.argosy.ui.common.OverlayPanelState
import com.nendo.argosy.ui.theme.ALauncherTheme
import com.nendo.argosy.ui.theme.ThemeViewModel
import com.nendo.argosy.data.repository.GameOverlayLayoutRepository
import com.nendo.argosy.ui.components.overlay.OverlayLiveSource
import com.nendo.argosy.util.hideWindowSystemBars
import com.nendo.argosy.util.isTelevision
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.alpha
import kotlinx.coroutines.launch
import androidx.compose.runtime.withFrameNanos
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "QuickPanelOverlay"
private val EXIT_MS = ComponentDefaults.Overlay.slideMs.toLong()
private const val THEME_WAIT_MS = 750L
private const val WARM_FRAMES = 2

/**
 * The quick settings panel drawn in a window of its own above whatever is on a display, so it can
 * open over a running game without bringing Argosy forward. Actions that would open an Argosy
 * screen are shown disabled here.
 */
@Singleton
class QuickPanelOverlay @Inject constructor(
    @ApplicationContext private val context: Context,
    private val preferencesRepository: UserPreferencesRepository,
    private val brightnessController: BrightnessController,
    private val volumeController: VolumeController,
    private val performanceResolver: DevicePerformanceResolver,
    private val performanceStore: PerformanceModeStore,
    private val tuningSession: com.nendo.argosy.hardware.PerformanceProfileSession,
    private val refreshController: DisplayRefreshController,
    private val hardwareStatsReader: HardwareStatsReader,
    private val ledController: LEDController,
    private val socialRepository: SocialRepository,
    private val radioController: RadioController,
    private val hapticManager: HapticFeedbackManager,
    private val soundManager: SoundFeedbackManager,
    private val ambientLedManager: AmbientLedManager,
    private val controllerTracker: ConnectedControllerTracker,
    private val ambientAudioManager: AmbientAudioManager,
    private val controlsPreferences: ControlsPreferencesRepository,
    private val displayPreferences: DisplayPreferencesRepository,
    private val syncPreferences: SyncPreferencesRepository,
    private val nowPlayingPreferences: NowPlayingPreferencesRepository,
    private val ambientMusicSwitch: AmbientMusicSwitch,
    private val musicLibrary: com.nendo.argosy.data.music.library.MusicLibrary,
    private val musicPlayback: com.nendo.argosy.ui.screens.music.MusicPlayback,
    private val analysisStore: TrackAnalysisStore,
    private val audiobookPlayer: com.nendo.argosy.ui.audio.book.AudiobookPlayer,
    private val audiobooks: com.nendo.argosy.data.audiobook.AudiobookRepository,
    private val powerActions: PowerActions,
    private val downloadManager: DownloadManager,
    private val syncQueueManager: SyncQueueManager,
    private val activityHistory: ActivityHistory,
    private val activeControllerProfiles: ActiveControllerProfiles,
    private val gameOverlayLayouts: GameOverlayLayoutRepository,
    private val playSessionTracker: dagger.Lazy<com.nendo.argosy.data.emulator.PlaySessionTracker>
) {
    private val _isOpen = MutableStateFlow(false)
    val isOpen: StateFlow<Boolean> = _isOpen.asStateFlow()

    private var session: Session? = null
    private val exitScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    fun canShow(): Boolean = Settings.canDrawOverlays(context)

    /**
     * Opens the panel on [displayId]; false when overlay permission is missing or the window cannot
     * be added. [resultOwner] runs its permission requests, which answer declined without one.
     * [tuningControls], [overlayLive] and [bookControls] stand in for the main process's tuning
     * session, overlay readings and audiobook player over a game running in its own process.
     */
    fun show(
        displayId: Int,
        resultOwner: ActivityResultRegistryOwner?,
        tuningControls: com.nendo.argosy.hardware.PerformanceTuningControls? = null,
        overlayLive: OverlayLiveSource? = null,
        bookControls: BookControls? = null
    ): Boolean {
        if (session != null) return true
        if (!canShow()) return false
        val windowContext = windowContextFor(displayId) ?: return false
        val next = Session(
            windowContext,
            displayId,
            resultOwner ?: DeclinedResultRegistryOwner(),
            tuningControls ?: tuningSession,
            overlayLive ?: OverlayLiveSource.of(playSessionTracker.get()),
            bookControls ?: audiobookPlayer
        )
        if (!next.attach()) {
            next.detach()
            return false
        }
        session = next
        _isOpen.value = true
        OverlayPanelState.open(next, displayId)
        soundManager.play(SoundType.OPEN_MODAL)
        return true
    }

    fun hide() {
        val current = session ?: return
        if (!current.beginExit()) return
        exitScope.launch {
            delay(EXIT_MS)
            finish(current)
        }
    }

    fun hideNow() {
        session?.let(::finish)
    }

    private fun finish(target: Session) {
        if (session !== target) return
        session = null
        target.detach()
        _isOpen.value = false
        OverlayPanelState.close(target)
    }

    private fun windowContextFor(displayId: Int): Context? {
        val displayManager = context.getSystemService(DisplayManager::class.java) ?: return null
        val display = displayManager.getDisplay(displayId) ?: return null
        val displayContext = context.createDisplayContext(display)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            displayContext.createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null)
        } else {
            displayContext
        }
    }

    private inner class Session(
        private val windowContext: Context,
        private val displayId: Int,
        private val resultOwner: ActivityResultRegistryOwner,
        private val tuningControls: com.nendo.argosy.hardware.PerformanceTuningControls,
        private val overlayLive: OverlayLiveSource,
        private val bookControls: BookControls
    ) {
        private val owner = ComposeWindowOwner()
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        private val prefs: StateFlow<ControlsPreferences> =
            controlsPreferences.preferences.stateIn(scope, SharingStarted.Eagerly, ControlsPreferences())
        private val dispatcher = InputDispatcher(hapticManager, soundManager)
        private val footerHost = FooterHostController()
        private val friends = QuickFriendsController(socialRepository, syncPreferences, scope)
        private val connections = QuickConnectionsController(radioController, scope)
        private val settings = QuickSettingsController(
            preferencesRepository = preferencesRepository,
            displayPreferencesRepository = displayPreferences,
            controlsPreferencesRepository = controlsPreferences,
            syncPreferencesRepository = syncPreferences,
            activeControllerProfiles = activeControllerProfiles,
            brightnessController = brightnessController,
            volumeController = volumeController,
            performanceResolver = performanceResolver,
            performanceStore = performanceStore,
            tuningControls = tuningControls,
            overlayLayouts = gameOverlayLayouts,
            overlayCanDrag = !context.isTelevision(),
            refreshController = refreshController,
            hardwareStatsReader = hardwareStatsReader,
            ledController = ledController,
            socialRepository = socialRepository,
            hapticManager = hapticManager,
            soundManager = soundManager,
            quickFriends = friends,
            power = QuickPowerController(powerActions, scope),
            activity = QuickActivityController(downloadManager, syncQueueManager, activityHistory, scope),
            wrapMode = { prefs.value.menuWrapMode },
            scope = scope,
            overlayLive = overlayLive
        )
        private val viewModels = ViewModelProvider(owner.viewModelStore, OverlayViewModelFactory(bookControls))
        private val music = viewModels[MusicPlayerViewModel::class.java]
        private val theme = viewModels[ThemeViewModel::class.java]
        private val friendsHandler = QuickFriendsInputHandler(
            controller = friends,
            showQuayPass = { settings.state.value.isSocialLinked },
            quayPassEnabled = { settings.state.value.quayPassEnabled },
            wrapMode = { prefs.value.menuWrapMode },
            onToggleQuayPass = { settings.toggleQuayPass() },
            onOpenProfile = null,
            onEditAvatar = null,
            onJoinSession = null
        )
        private val connectionsHandler = QuickConnectionsInputHandler(
            controller = connections,
            wrapMode = { prefs.value.menuWrapMode }
        )
        private val router = QuickSettingsInputRouter(
            panelHandler = settings.createInputHandler(onDismiss = ::hide, onOpenDeviceAccess = null, onOpenRoute = null),
            pageHandlers = mapOf(
                QuickSettingsPage.FRIENDS to friendsHandler,
                QuickSettingsPage.CONNECTIONS to connectionsHandler,
                QuickSettingsPage.MUSIC to MusicPlayerInputHandler(music, onOpenMusic = null)
            ),
            controller = settings
        )
        private val shown = MutableStateFlow(false)
        private var exiting = false
        private val root = KeyRoot(windowContext)

        fun beginExit(): Boolean {
            if (exiting) return false
            exiting = true
            shown.value = false
            return true
        }
        private val windowManager = windowContext.getSystemService(WindowManager::class.java)

        fun attach(): Boolean {
            owner.start()
            DualScreenManagerHolder.instance?.let { dsm ->
                settings.setDualScreen(
                    active = dsm.isDualScreenDevice.value && dsm.isCompanionActive.value,
                    rolesSwapped = dsm.isRolesSwapped.value
                )
            }
            settings.setOpen(true)
            dispatcher.subscribeDrawer(router)
            scope.launch {
                settings.reseatRequests.collect {
                    hide()
                    com.nendo.argosy.ui.screens.seating.ControllerSeatingActivity.launchOnDisplay(context, displayId)
                }
            }
            val view = ComposeView(windowContext).apply {
                setViewTreeLifecycleOwner(owner)
                setViewTreeSavedStateRegistryOwner(owner)
                setViewTreeViewModelStoreOwner(owner)
                setContent { PanelContent() }
            }
            root.setViewTreeLifecycleOwner(owner)
            root.setViewTreeSavedStateRegistryOwner(owner)
            root.setViewTreeViewModelStoreOwner(owner)
            root.addView(view)
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            )
            return runCatching {
                windowManager?.addView(root, params) ?: return false
                root.requestFocus()
                root.hideWindowSystemBars()
                true
            }.onFailure { Log.w(TAG, "addView failed", it) }.getOrDefault(false)
        }

        fun detach() {
            settings.setOpen(false)
            dispatcher.unsubscribeDrawer()
            music.onPageHidden()
            runCatching { if (root.isAttachedToWindow) windowManager?.removeView(root) }
                .onFailure { Log.w(TAG, "removeView failed", it) }
            owner.stop()
            scope.cancel()
        }

        @Composable
        private fun PanelContent() {
            val preferences by prefs.collectAsState()
            val activePad by controllerTracker.activePad.collectAsState()
            val glyphs = remember(preferences, activePad) {
                preferences.buttonGlyphs(activePad)
            }
            val state by settings.state.collectAsState()
            val page by settings.page.collectAsState()
            val focusIndex by settings.focusIndex.collectAsState()
            val friendsState by friends.state.collectAsState()
            val personAvatars by socialRepository.avatars.collectAsState()
            val connectionsState by connections.state.collectAsState()
            val isShown by shown.collectAsState()
            val musicVisible = page == QuickSettingsPage.MUSIC
            LaunchedEffect(musicVisible) { if (!musicVisible) music.onPageHidden() }
            var warmed by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                withTimeoutOrNull(THEME_WAIT_MS) { theme.themeState.drop(1).first() }
                repeat(WARM_FRAMES) { withFrameNanos { } }
                warmed = true
                withFrameNanos { }
                if (!exiting) shown.value = true
            }

            val fullWindowLayer = com.nendo.argosy.ui.components.rememberFullWindowLayer()
            ALauncherTheme(viewModel = theme) {
                CompositionLocalProvider(
                    LocalInputDispatcher provides dispatcher,
                    com.nendo.argosy.ui.input.LocalHintTapDispatch provides
                        remember(dispatcher) { com.nendo.argosy.ui.input.hintTapDispatch(dispatcher) },
                    LocalModalPresence provides dispatcher,
                    com.nendo.argosy.ui.components.LocalFullWindowLayer provides fullWindowLayer,
                    LocalButtonGlyphs provides glyphs,
                    LocalFooterHost provides footerHost,
                    LocalPersonAvatars provides personAvatars,
                    LocalActivityResultRegistryOwner provides resultOwner
                ) {
                    com.nendo.argosy.ui.components.ProvideArtworkScraping(
                        DualScreenManagerHolder.instance?.imageCacheManager?.progress
                    ) {
                    QuickConnectionsEffects(
                        controller = connections,
                        pageVisible = page == QuickSettingsPage.CONNECTIONS,
                        onLeave = ::hide
                    )
                    Box(modifier = Modifier.fillMaxSize()) {
                        key(warmed) {
                            QuickSettingsPanel(
                                modifier = if (warmed) Modifier else Modifier.alpha(0f),
                                isVisible = if (warmed) isShown else true,
                                state = state,
                                page = page,
                                focusedIndex = focusIndex,
                                controller = settings,
                                onOpenDeviceAccess = null,
                                onOpenRoute = null,
                                onDismiss = ::hide,
                                friendsPage = {
                                    QuickSettingsFriendsPage(
                                        state = friendsState,
                                        showQuayPass = state.isSocialLinked,
                                        quayPassEnabled = state.quayPassEnabled,
                                        canJoin = false,
                                        onRowClick = { friendsHandler.tapRow(it) },
                                        onRowLongClick = { friendsHandler.longPressRow(it) },
                                        onActionClick = { index, action -> friendsHandler.tapAction(index, action) }
                                    )
                                },
                                connectionsPage = {
                                    QuickSettingsConnectionsPage(
                                        state = connectionsState,
                                        forgetHold = connections.forgetHold,
                                        onRowClick = connectionsHandler::tapRow,
                                        onShowList = connectionsHandler::tapList,
                                        onFocusRow = connectionsHandler::focusRow,
                                        onForget = connectionsHandler::forget
                                    )
                                },
                                musicPage = { QuickSettingsMusicPage(viewModel = music, onOpenMusic = null) }
                            )
                        }
                        QuickFriendsModals(
                            state = friendsState,
                            controller = friends,
                            onOpenProfile = null,
                            onEditAvatar = null,
                            onJoinSession = null
                        )
                        QuickConnectionsModals(state = connectionsState, controller = connections)
                        QuickPowerModals(controller = settings.power)
                        com.nendo.argosy.ui.components.QuickOverlayModals(controller = settings.overlayPage)
                        com.nendo.argosy.ui.components.tuning.QuickTuningModals(
                            controller = settings.tuningSheets,
                            tuning = state.tuning
                        )
                        if (isShown) {
                            FooterHost(controller = footerHost, modifier = Modifier.align(Alignment.BottomCenter))
                        }
                        com.nendo.argosy.ui.components.keyboard.ControllerKeyboardHost()
                        com.nendo.argosy.ui.components.FullWindowLayer(fullWindowLayer)
                    }
                    }
                }
            }
        }

        private inner class KeyRoot(context: Context) : FrameLayout(context) {
            init {
                isFocusable = true
                isFocusableInTouchMode = true
            }

            override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
                super.onWindowFocusChanged(hasWindowFocus)
                if (hasWindowFocus) hideWindowSystemBars() else joyConStickKeys.clear()
            }

            override fun onDetachedFromWindow() {
                joyConStickKeys.clear()
                super.onDetachedFromWindow()
            }

            private val joyConStickKeys = JoyConStickKeys(scope, ::dispatchKeyEvent)

            override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean =
                joyConStickKeys.onMotion(PadInput.translate(event)) || super.dispatchGenericMotionEvent(event)

            override fun dispatchKeyEvent(received: KeyEvent): Boolean {
                val event = PadInput.translate(received) ?: return true
                if (com.nendo.argosy.ui.components.keyboard.ControllerKeyboard.typePhysicalKey(event)) return true
                if (event.action != KeyEvent.ACTION_DOWN || exiting || !shown.value) return true
                val gamepadEvent = prefs.value.controllerProfiles.forDevice(event.deviceId)
                    .gamepadEventFor(event.keyCode)
                    ?: return super.dispatchKeyEvent(event)
                if (gamepadEvent == GamepadEvent.Back && event.repeatCount > 0) return true
                dispatcher.dispatch(GamepadInput(gamepadEvent, isRepeat = event.repeatCount > 0))
                return true
            }
        }
    }

    private inner class OverlayViewModelFactory(private val bookControls: BookControls) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = when (modelClass) {
            MusicPlayerViewModel::class.java -> MusicPlayerViewModel(
                ambientAudioManager = ambientAudioManager,
                controlsPreferences = controlsPreferences,
                nowPlayingPreferences = nowPlayingPreferences,
                ambientMusicSwitch = ambientMusicSwitch,
                library = musicLibrary,
                musicPlayback = musicPlayback,
                analysisStore = analysisStore,
                bookControls = bookControls,
                audiobooks = audiobooks
            )
            ThemeViewModel::class.java -> ThemeViewModel(
                preferencesRepository = preferencesRepository,
                displayPreferences = displayPreferences,
                ambientLedManager = ambientLedManager,
                connectedControllerTracker = controllerTracker
            )
            else -> throw IllegalArgumentException("No overlay factory for ${modelClass.name}")
        } as T
    }
}

private class DeclinedResultRegistryOwner : ActivityResultRegistryOwner {
    override val activityResultRegistry: ActivityResultRegistry = object : ActivityResultRegistry() {
        override fun <I, O> onLaunch(
            requestCode: Int,
            contract: ActivityResultContract<I, O>,
            input: I,
            options: ActivityOptionsCompat?
        ) {
            dispatchResult(requestCode, Activity.RESULT_CANCELED, null)
        }
    }
}
