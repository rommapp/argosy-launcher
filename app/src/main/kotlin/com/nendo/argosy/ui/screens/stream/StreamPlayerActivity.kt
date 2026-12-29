package com.nendo.argosy.ui.screens.stream

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.nendo.argosy.ArgosyHomeIntent
import com.nendo.argosy.DualScreenManager
import com.nendo.argosy.DualScreenManagerHolder
import com.nendo.argosy.core.input.pads.PadInput
import com.nendo.argosy.core.input.seatedControllerIdOf
import com.nendo.argosy.R
import com.nendo.argosy.data.preferences.ControlsPreferences
import com.nendo.argosy.data.repository.InputConfigRepository
import com.nendo.argosy.hardware.systemHotkeysFor
import com.nendo.argosy.ui.screens.running.ResumeOverlay
import com.nendo.argosy.data.preferences.UserPreferencesRepository
import com.nendo.argosy.data.streaming.StreamEndReason
import com.nendo.argosy.data.streaming.StreamPhase
import com.nendo.argosy.data.streaming.StreamSession
import com.nendo.argosy.data.streaming.StreamSessionManager
import com.nendo.argosy.core.input.ConnectedControllerTracker
import com.nendo.argosy.core.input.ControllerProfiles
import com.nendo.argosy.core.input.HomeKeys
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.core.input.forDevice
import com.nendo.argosy.ui.input.ButtonGlyphs
import com.nendo.argosy.ui.input.GamepadEvent
import com.nendo.argosy.ui.input.JoyConStickKeys
import com.nendo.argosy.ui.input.SoundFeedbackManager
import com.nendo.argosy.ui.input.LocalButtonGlyphs
import com.nendo.argosy.ui.input.buttonGlyphs
import com.nendo.argosy.ui.input.gamepadEventFor
import com.nendo.argosy.ui.theme.ALauncherTheme
import com.nendo.argosy.util.hideSystemBars
import com.nendo.argosy.util.installImmersiveMode
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import kotlin.coroutines.resume

@AndroidEntryPoint
class StreamPlayerActivity : ComponentActivity() {

    private var languageTag: String = com.nendo.argosy.core.locale.LocaleHelper.SYSTEM_LANGUAGE_TAG

    override fun attachBaseContext(newBase: Context) {
        languageTag = com.nendo.argosy.data.preferences.SessionStateStore(newBase).getAppLanguage()
        super.attachBaseContext(com.nendo.argosy.core.locale.LocaleHelper.wrap(newBase, languageTag))
    }

    override fun applyOverrideConfiguration(overrideConfiguration: android.content.res.Configuration?) {
        super.applyOverrideConfiguration(
            com.nendo.argosy.core.locale.LocaleHelper.overrideConfiguration(overrideConfiguration, languageTag)
        )
    }

    @Inject
    lateinit var sessions: StreamSessionManager

    @Inject
    lateinit var userPreferencesRepository: UserPreferencesRepository

    @Inject
    lateinit var soundFeedbackManager: SoundFeedbackManager

    @Inject
    lateinit var quickPanelOverlay: com.nendo.argosy.ui.quickpanel.QuickPanelOverlay

    @Inject
    lateinit var resumeOverlay: ResumeOverlay

    @Inject
    lateinit var inputConfigRepository: InputConfigRepository

    @Inject
    lateinit var connectedControllerTracker: ConnectedControllerTracker

    private lateinit var webView: WebView
    private lateinit var overlay: ComposeView
    private val uiState = MutableStateFlow(StreamPlayerUiState())
    private var loadedRoom: String? = null
    private val pad = StreamGamepadBridge()
    private var padInstalled = false
    private var framePacing = false
    private val frameTick = object : android.view.Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!framePacing) return
            if (::webView.isInitialized) webView.invalidate()
            android.view.Choreographer.getInstance().postFrameCallback(this)
        }
    }
    private var roomOrigin: String? = null
    @Volatile
    private var controllerProfiles = ControllerProfiles()
    private var glyphs by mutableStateOf(ButtonGlyphs())
    @Volatile
    private var controls = ControlsPreferences()
    private val menuKeys by lazy {
        StreamMenuKeys(
            scope = lifecycleScope,
            inputConfig = inputConfigRepository,
            systemCombosFor = { deviceId -> controls.systemHotkeysFor(controllerProfiles.forDevice(deviceId)) },
            onMenu = ::openControls,
            onQuickPanel = ::openQuickPanel,
            onGameSwitcher = ::openGameSwitcher
        )
    }
    private var noticeJob: Job? = null
    private var revealJob: Job? = null
    private var ownsCompanion = false
    private var pendingPermission: PermissionRequest? = null

    private val forwardedKeyDispatcher: (KeyEvent) -> Boolean = { event -> handleKey(event) }
    private val joyConStickKeys = JoyConStickKeys(lifecycleScope) { event -> uiState.value.capturesInput && dispatchKeyEvent(event) }
    private val forwardedMotionDispatcher: (MotionEvent) -> Boolean = { event -> dispatchGenericMotionEvent(event) }

    private val microphoneRequest =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            val request = pendingPermission ?: return@registerForActivityResult
            pendingPermission = null
            answer(request, microphoneGranted = granted)
        }

    private val quickActions = object : DualScreenManager.SessionQuickActions {
        override fun quickSave() {
            runControl(StreamControlRow.SAVE_STATE)
        }

        override fun loadState(slotNumber: Int, savedAtMillis: Long) {
            runControl(StreamControlRow.LOAD_STATE)
        }

        override fun screenshot() = Unit

        override fun openCheats() = Unit

        override fun openGameSettings() {
            openControls()
        }

        override fun quit() {
            runControl(StreamControlRow.SAVE_AND_EXIT)
        }
    }

    private val dashboardActions = object : DualScreenManager.StreamDashboardActions {
        override fun nextDisc() {
            runControl(StreamControlRow.NEXT_DISC)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (sessions.session.value == null) {
            finish()
            return
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        installImmersiveMode()
        webView = buildWebView()
        overlay = ComposeView(this).apply {
            descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
            setContent {
                ALauncherTheme {
                    CompositionLocalProvider(LocalButtonGlyphs provides glyphs) {
                        val state by uiState.collectAsState()
                        StreamPlayerOverlay(
                            state = state,
                            onRow = ::runControl,
                            onCloseControls = ::closeControls,
                            onLeave = ::leaveFromOverlay
                        )
                    }
                }
            }
        }
        setContentView(
            FrameLayout(this).apply {
                addView(webView, FrameLayout.LayoutParams(MATCH, MATCH))
                addView(this@StreamPlayerActivity.overlay, FrameLayout.LayoutParams(MATCH, MATCH))
            }
        )
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (uiState.value.controlsOpen) dismissControls() else openControls()
            }
        })
        sessions.attachTask(taskId)
        observeSession()
        observeOverlay()
        readButtonSwaps()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun buildWebView(): WebView = WebView(this).apply {
        WebView.setWebContentsDebuggingEnabled(com.nendo.argosy.BuildConfig.DEBUG)
        setBackgroundColor(android.graphics.Color.BLACK)
        isFocusable = true
        isFocusableInTouchMode = true
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.mediaPlaybackRequiresUserGesture = false
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean = false

            override fun onPageFinished(view: WebView, url: String?) {
                super.onPageFinished(view, url)
                if (url == null || originOf(Uri.parse(url)) != roomOrigin) return
                view.evaluateJavascript(StreamGamepadBridge.INSTALL_SCRIPT, null)
                view.evaluateJavascript(StreamPageScripts.HIDE_CHROME, null)
                padInstalled = true
                pushPad()
            }
        }
        webChromeClient = object : WebChromeClient() {
            override fun onPermissionRequest(request: PermissionRequest) {
                onPagePermission(request)
            }

            override fun onPermissionRequestCanceled(request: PermissionRequest) {
                if (pendingPermission === request) pendingPermission = null
            }
        }
    }

    private fun onPagePermission(request: PermissionRequest) {
        if (request.origin?.let(::originOf) != roomOrigin) {
            request.deny()
            return
        }
        val wantsMicrophone = PermissionRequest.RESOURCE_AUDIO_CAPTURE in request.resources
        val held = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (wantsMicrophone && !held) {
            pendingPermission?.deny()
            pendingPermission = request
            microphoneRequest.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        answer(request, microphoneGranted = held)
    }

    private fun answer(request: PermissionRequest, microphoneGranted: Boolean) {
        val grantable = request.resources.filter { resource ->
            resource == PermissionRequest.RESOURCE_AUDIO_CAPTURE && microphoneGranted
        }
        if (grantable.isEmpty()) request.deny() else request.grant(grantable.toTypedArray())
    }

    private fun observeSession() {
        lifecycleScope.launch {
            sessions.session.collect { session ->
                if (session == null) {
                    finish()
                    return@collect
                }
                applySession(session)
            }
        }
    }

    private fun applySession(session: StreamSession) {
        val room = session.roomUrl
        val newRoom = session.phase == StreamPhase.PLAYING && room != null && room != loadedRoom
        uiState.update {
            val revealed = it.pageRevealed && !newRoom
            val stage = StreamPlayerUiState.stageOf(session.phase, revealed)
            it.copy(
                title = session.target.title,
                containerLabel = session.target.containerLabel,
                stage = stage,
                preparing = session.extractionPhase != null,
                launchFailed = session.endReason == StreamEndReason.LAUNCH_FAILED,
                pageRevealed = revealed,
                rows = StreamPlayerUiState.rowsFor(session),
                controlsOpen = it.controlsOpen && stage == StreamPlayerStage.PLAYING
            )
        }
        if (newRoom && room != null) {
            loadedRoom = room
            roomOrigin = originOf(Uri.parse(room))
            padInstalled = false
            webView.loadUrl(room)
            awaitFirstFrame()
        }
        if (session.phase == StreamPhase.ENDED && session.endReason in CLOSING_REASONS) {
            sessions.clearEnded()
            return
        }
        if (ownsCompanion) publishControls(session)
    }

    private fun awaitFirstFrame() {
        revealJob?.cancel()
        val loadStartedAt = SystemClock.elapsedRealtime()
        revealJob = lifecycleScope.launch {
            var videoSince: Long? = null
            while (true) {
                delay(StreamPageReveal.POLL_MS)
                val drawing = withTimeoutOrNull(StreamPageReveal.POLL_MS) { webView.evaluate(StreamPageScripts.PROBE) }
                val now = SystemClock.elapsedRealtime()
                if (videoSince == null && drawing == PROBE_DRAWING) videoSince = now
                if (StreamPageReveal.shouldReveal(loadStartedAt, videoSince, now)) break
            }
            webView.evaluateJavascript(StreamPageScripts.HIDE_CHROME, null)
            revealPage()
        }
    }

    private fun revealPage() {
        val phase = sessions.session.value?.phase ?: return
        uiState.update {
            it.copy(pageRevealed = true, stage = StreamPlayerUiState.stageOf(phase, pageRevealed = true))
        }
    }

    private suspend fun WebView.evaluate(script: String): String? = suspendCancellableCoroutine { continuation ->
        evaluateJavascript(script) { result -> continuation.resume(result) }
    }

    private fun observeOverlay() {
        lifecycleScope.launch {
            uiState.map { it.capturesInput }.distinctUntilChanged().collect { captures ->
                overlay.visibility = if (captures) View.VISIBLE else View.GONE
                if (!captures) webView.requestFocus()
            }
        }
    }

    private fun readButtonSwaps() {
        lifecycleScope.launch { menuKeys.load(sessions.session.value?.target?.platform) }
        lifecycleScope.launch {
            userPreferencesRepository.preferences
                .combine(connectedControllerTracker.activePad) { prefs, activePad -> prefs to activePad }
                .collectLatest { (prefs, activePad) ->
                    controls = prefs.controls
                    controllerProfiles = prefs.controls.controllerProfiles
                    glyphs = prefs.buttonGlyphs(activePad)
                }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }

    override fun onStart() {
        super.onStart()
        sessions.onPlayerShown()
        claimCompanion()
        if (!framePacing) {
            framePacing = true
            android.view.Choreographer.getInstance().postFrameCallback(frameTick)
        }
    }

    override fun onResume() {
        super.onResume()
        window.hideSystemBars()
        if (::webView.isInitialized) webView.onResume()
    }

    override fun onPause() {
        if (::webView.isInitialized) webView.onPause()
        super.onPause()
    }

    override fun onStop() {
        framePacing = false
        android.view.Choreographer.getInstance().removeFrameCallback(frameTick)
        menuKeys.clear()
        if (!isChangingConfigurations && !isFinishing) sessions.onPlayerHidden()
        releaseCompanion()
        super.onStop()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) window.hideSystemBars() else joyConStickKeys.clear()
    }

    override fun onDestroy() {
        quickPanelOverlay.hideNow()
        val dsm = DualScreenManagerHolder.instance
        if (dsm != null) {
            if (dsm.emulatorKeyDispatcher === forwardedKeyDispatcher) dsm.emulatorKeyDispatcher = null
            if (dsm.emulatorMotionDispatcher === forwardedMotionDispatcher) dsm.emulatorMotionDispatcher = null
        }
        pendingPermission?.deny()
        pendingPermission = null
        revealJob?.cancel()
        revealJob = null
        if (::webView.isInitialized) {
            webView.stopLoading()
            webView.destroy()
        }
        super.onDestroy()
    }

    private fun claimCompanion() {
        val dsm = DualScreenManagerHolder.instance ?: return
        dsm.emulatorKeyDispatcher = forwardedKeyDispatcher
        dsm.emulatorMotionDispatcher = forwardedMotionDispatcher
        val session = sessions.session.value?.takeIf { it.phase != StreamPhase.ENDED } ?: return
        if (ownsCompanion) return
        window.decorView.display?.displayId?.let(dsm::setEmulatorDisplay)
        if (session.isHost) {
            dsm.sessionQuickActions = quickActions
            dsm.streamDashboardActions = dashboardActions
        }
        dsm.onSessionChanged(session.target.gameId)
        ownsCompanion = true
        publishControls(session)
    }

    private fun releaseCompanion() {
        if (!ownsCompanion) return
        ownsCompanion = false
        val dsm = DualScreenManagerHolder.instance ?: return
        if (dsm.sessionQuickActions === quickActions) dsm.sessionQuickActions = null
        if (dsm.streamDashboardActions === dashboardActions) dsm.streamDashboardActions = null
        dsm.onSessionChanged(-1L)
    }

    private fun publishControls(session: StreamSession) {
        val dsm = DualScreenManagerHolder.instance ?: return
        if (dsm.sessionQuickActions !== quickActions) return
        dsm.updateSessionControls(StreamPlayerUiState.sessionControlsFor(session))
    }

    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(received: KeyEvent): Boolean {
        val event = PadInput.translate(received) ?: return true
        if (DualScreenManagerHolder.instance?.claimInput(event) == false) return true
        connectedControllerTracker.noteInput(event)
        return handleKey(event)
    }

    @SuppressLint("RestrictedApi")
    private fun handleKey(event: KeyEvent): Boolean {
        if (HomeKeys.isHome(event) || event.keyCode in SYSTEM_KEYS) return super.dispatchKeyEvent(event)
        if (quickPanelOverlay.isOpen.value || resumeOverlay.isOpen.value) return true
        if (uiState.value.capturesInput) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                controllerProfiles.forDevice(event.deviceId).gamepadEventFor(event.keyCode)?.let(::routeOverlay)
            }
            return true
        }
        val controllerId = event.device?.let(::seatedControllerIdOf)
        val key = StreamKey(event.keyCode, event.action, event.repeatCount, event.deviceId, controllerId)
        if (menuKeys.onKey(key)) return true
        val pressed = event.action == KeyEvent.ACTION_DOWN
        if ((pressed || event.action == KeyEvent.ACTION_UP) && pad.onKey(event.keyCode, pressed)) {
            pushPad()
            return true
        }
        webView.dispatchKeyEvent(event)
        return true
    }

    override fun dispatchGenericMotionEvent(received: MotionEvent): Boolean {
        val event = PadInput.translate(received)
        if (quickPanelOverlay.isOpen.value || resumeOverlay.isOpen.value) return true
        if (uiState.value.capturesInput) return joyConStickKeys.onMotion(event)
        val fromPad = event.isFromSource(InputDevice.SOURCE_JOYSTICK) || event.isFromSource(InputDevice.SOURCE_GAMEPAD)
        if (fromPad && event.action == MotionEvent.ACTION_MOVE) {
            pad.onMotion { axis -> event.getAxisValue(axis) }
            pushPad()
            return true
        }
        webView.dispatchGenericMotionEvent(event)
        return true
    }

    private fun pushPad() {
        if (padInstalled && ::webView.isInitialized) webView.evaluateJavascript(pad.script(), null)
    }

    private fun openQuickPanel() {
        if (uiState.value.capturesInput) return
        releaseKeys()
        if (!quickPanelOverlay.show(streamDisplayId(), resultOwner = this)) openControls()
    }

    private fun openGameSwitcher() {
        if (uiState.value.capturesInput) return
        releaseKeys()
        if (!resumeOverlay.show(streamDisplayId())) startActivity(ArgosyHomeIntent.create(this, openRunning = true))
    }

    private fun streamDisplayId(): Int =
        (if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) display else null)
            ?.displayId ?: android.view.Display.DEFAULT_DISPLAY

    private fun releaseKeys() {
        menuKeys.clear()
        pad.release()
        pushPad()
    }

    private fun routeOverlay(event: GamepadEvent) {
        val state = uiState.value
        if (state.stage != StreamPlayerStage.PLAYING) {
            if (event == GamepadEvent.Confirm || event == GamepadEvent.Back) leaveFromOverlay()
            return
        }
        when (event) {
            GamepadEvent.Up -> moveControlsFocus(-1)
            GamepadEvent.Down -> moveControlsFocus(1)
            GamepadEvent.Confirm -> state.focusedRow?.let { row ->
                soundFeedbackManager.play(SoundType.SELECT)
                runControl(row)
            }
            GamepadEvent.Back -> dismissControls()
            else -> Unit
        }
    }

    private fun moveControlsFocus(delta: Int) {
        if (uiState.value.rows.isEmpty()) return
        uiState.update { state ->
            state.copy(controlsFocusIndex = (state.controlsFocusIndex + delta).mod(state.rows.size))
        }
        soundFeedbackManager.play(SoundType.NAVIGATE)
    }

    private fun openControls() {
        if (uiState.value.stage != StreamPlayerStage.PLAYING) return
        releaseKeys()
        uiState.update { it.copy(controlsOpen = true, controlsFocusIndex = 0, notice = null) }
        soundFeedbackManager.play(SoundType.OPEN_MODAL)
    }

    private fun closeControls() {
        uiState.update { it.copy(controlsOpen = false, notice = null) }
    }

    private fun dismissControls() {
        closeControls()
        soundFeedbackManager.play(SoundType.CLOSE_MODAL)
    }

    private fun runControl(row: StreamControlRow) {
        when (row) {
            StreamControlRow.RESUME -> closeControls()
            StreamControlRow.SAVE_AND_EXIT -> {
                closeControls()
                sessions.saveAndExit()
            }
            StreamControlRow.LEAVE -> {
                closeControls()
                sessions.leave()
            }
            StreamControlRow.SAVE_STATE -> control(R.string.stream_controls_notice_state_saved) { sessions.saveState() }
            StreamControlRow.LOAD_STATE -> control(R.string.stream_controls_notice_state_loaded) { sessions.loadState() }
            StreamControlRow.NEXT_DISC -> control(R.string.stream_controls_notice_disc_swapped) { sessions.nextDisc() }
        }
    }

    private fun control(@StringRes doneNotice: Int, block: suspend () -> Boolean) {
        noticeJob?.cancel()
        noticeJob = lifecycleScope.launch {
            val done = block()
            val notice = if (done) doneNotice else R.string.stream_controls_notice_failed
            uiState.update { it.copy(notice = notice) }
            delay(NOTICE_MS)
            uiState.update { it.copy(notice = null) }
        }
    }

    private fun leaveFromOverlay() {
        val session = sessions.session.value
        if (session == null || session.phase == StreamPhase.ENDED) {
            sessions.clearEnded()
            finish()
            return
        }
        sessions.leave()
    }

    private fun originOf(uri: Uri): String? {
        val scheme = uri.scheme ?: return null
        val authority = uri.authority ?: return null
        return "$scheme://$authority"
    }

    companion object {
        private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        private const val NOTICE_MS = 2_500L
        private const val PROBE_DRAWING = "true"
        private val SYSTEM_KEYS = setOf(
            KeyEvent.KEYCODE_VOLUME_UP,
            KeyEvent.KEYCODE_VOLUME_DOWN,
            KeyEvent.KEYCODE_VOLUME_MUTE,
            KeyEvent.KEYCODE_POWER,
            KeyEvent.KEYCODE_APP_SWITCH
        )
        private val CLOSING_REASONS = setOf(
            StreamEndReason.SAVED_AND_EXITED,
            StreamEndReason.GRACE_EXPIRED,
            StreamEndReason.LEFT
        )

        /**
         * Opens the stream window, or raises the one already open. [options] is the placement
         * the built-in emulator's launch resolves.
         */
        fun start(context: Context, options: Bundle?) {
            context.startActivity(
                Intent(context, StreamPlayerActivity::class.java).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                ),
                options
            )
        }
    }
}
