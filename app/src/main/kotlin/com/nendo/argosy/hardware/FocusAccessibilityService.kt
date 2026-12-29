package com.nendo.argosy.hardware

import android.annotation.SuppressLint
import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.app.KeyguardManager
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Path
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.Display
import android.view.InputDevice
import android.view.KeyEvent
import android.view.ViewConfiguration
import android.view.accessibility.AccessibilityEvent
import com.nendo.argosy.ArgosyActivity
import com.nendo.argosy.ArgosyHomeIntent
import com.nendo.argosy.DualScreenManagerHolder
import com.nendo.argosy.core.input.HomeKeys
import com.nendo.argosy.core.input.VirtualPads
import com.nendo.argosy.core.input.actionKey
import com.nendo.argosy.core.input.comboPlayerOf
import com.nendo.argosy.core.input.pads.PadInput
import com.nendo.argosy.core.input.pads.SeatScreens
import com.nendo.argosy.core.input.forDevice
import com.nendo.argosy.core.input.isRemappedPadKey
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.PlaySessionTracker
import com.nendo.argosy.data.emulator.background.BackgroundGames
import com.nendo.argosy.libretro.slot.GameSlots
import com.nendo.argosy.libretro.slot.ResumedGameRouter
import com.nendo.argosy.hardware.pad.ExternalFront
import com.nendo.argosy.hardware.pad.VpadSessionPublisher
import com.nendo.argosy.data.preferences.ControlsPreferencesRepository
import com.nendo.argosy.libretro.LibretroActivity
import com.nendo.argosy.ui.quickpanel.QuickPanelOverlay
import com.nendo.argosy.ui.screens.running.ResumeOverlay
import com.nendo.argosy.ui.screens.player.PlayerActivity
import com.nendo.argosy.util.Logger
import com.nendo.argosy.util.RetroidDuo
import com.nendo.argosy.util.RootShell
import com.nendo.argosy.util.SecondaryHomeComponent
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import javax.inject.Inject
import kotlin.coroutines.resume

@AndroidEntryPoint
class FocusAccessibilityService : AccessibilityService() {

    @Inject lateinit var playSessionTracker: PlaySessionTracker
    @Inject lateinit var controlsPreferencesRepository: ControlsPreferencesRepository
    @Inject lateinit var quickPanelOverlay: QuickPanelOverlay
    @Inject lateinit var resumeOverlay: ResumeOverlay
    @Inject lateinit var backgroundGames: BackgroundGames
    @Inject lateinit var padSessions: VpadSessionPublisher

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val handler = Handler(Looper.getMainLooper())
    @Volatile private var quickPanelEnabled = false
    @Volatile private var homeButtonInGames = true
    @Volatile private var systemHotkeysFor: (Int) -> SystemHotkeyConfig = { SystemHotkeyConfig.DISABLED }
    private var homeRoutedToGame = false
    private var homeClosedResume = false
    private var homeTakenFromGame = false
    private var homeHoldFired = false
    private val homeHold = Runnable {
        homeHoldFired = true
        openRunningScreen()
    }
    private val homeDoubleTap = HomeDoubleTapGate(windowMs = ViewConfiguration.getDoubleTapTimeout().toLong())
    private var homeTakenFromArgosy = false
    private var argosyHomeHoldFired = false
    private val argosyHomeHold = Runnable {
        argosyHomeHoldFired = true
        openRunningFromArgosy()
    }
    private val passedHomeHold = PassedHomeHold(
        holdMs = SystemHotkeyDetector.GUIDE_HOLD_MS,
        settleMs = ViewConfiguration.getDoubleTapTimeout() + PASSED_HOME_SETTLE_MARGIN_MS,
        schedule = { task, delayMs -> handler.postDelayed(task, delayMs) },
        cancel = handler::removeCallbacks
    )
    private val foreground by lazy {
        ForegroundAppTracker(
            ownPackage = packageName,
            inputSurfaces = ARGOSY_INPUT_SURFACES,
            imePackage = ::currentImePackage,
            isActivity = ::isDeclaredActivity
        )
    }
    private val keyFilter = SystemKeyFilter(
        backGate = BackHoldGate(
            filtering = ::filtersBack,
            scheduleHold = { handler.postDelayed(it, BACK_HOLD_MS) },
            cancelHold = handler::removeCallbacks,
            onTap = { performGlobalAction(GLOBAL_ACTION_BACK) },
            onHold = { quickPanelOverlay.show(gameDisplayId(), resultOwner = null) }
        ),
        newHotkeys = {
            SystemHotkeyDetector(
                config = { deviceId -> systemHotkeysFor(deviceId) },
                foreignAppInFront = ::foreignAppInFront,
                scheduleHold = { task, delayMs -> handler.postDelayed(task, delayMs) },
                cancelHold = handler::removeCallbacks,
                perform = ::performSystemHotkey,
                quickPanelAvailable = ::filtersBack,
                openQuickPanel = { quickPanelOverlay.show(gameDisplayId(), resultOwner = null) },
                openRunning = ::openRunningScreen
            )
        },
        playerOf = { deviceId -> comboPlayerOf(InputDevice.getDevice(deviceId)) }
    )

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val source = event.packageName?.toString() ?: return
        foreground.onWindowStateChanged(source, event.className?.toString())
        publishPadSessionFront()
        Logger.info(
            TAG,
            "window $source/${event.className} foreground=${foreground.foregroundPackage} " +
                "otherAppInFront=${foreground.otherAppInFront}"
        )
    }

    private fun currentImePackage(): String? =
        Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
            ?.substringBefore('/')

    private fun isDeclaredActivity(packageName: String, className: String?): Boolean =
        className != null && runCatching { packageManager.getActivityInfo(ComponentName(packageName, className), 0) }.isSuccess

    override fun onInterrupt() {}

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        scope.launch {
            controlsPreferencesRepository.preferences
                .map { it.quickPanelInEmulators }
                .distinctUntilChanged()
                .collect { quickPanelEnabled = it }
        }
        scope.launch {
            controlsPreferencesRepository.preferences
                .map { it.homeButtonInGames }
                .distinctUntilChanged()
                .collect { homeButtonInGames = it }
        }
        scope.launch {
            controlsPreferencesRepository.preferences
                .map { prefs ->
                    Triple(
                        prefs.systemHotkeysEnabled,
                        Triple(prefs.systemHomeCombo, prefs.systemBackCombo, prefs.systemScreenshotCombo),
                        prefs.controllerProfiles
                    )
                }
                .distinctUntilChanged()
                .collect { (enabled, combos, profiles) ->
                    systemHotkeysFor = { deviceId ->
                        val profile = profiles.forDevice(deviceId)
                        SystemHotkeyConfig.resolve(
                            enabled = enabled,
                            customHome = combos.first,
                            customBack = combos.second,
                            swapAB = profile.swapAB,
                            swapStartSelect = profile.swapStartSelect,
                            customScreenshot = combos.third
                        )
                    }
                }
        }
        padSessions.onAccessibilityBound(true)
        scope.launch {
            combine(quickPanelOverlay.isOpen, resumeOverlay.isOpen, playSessionTracker.activeSession) { _, _, _ -> }
                .collect { publishPadSessionFront() }
        }
        scope.launch {
            combine(SeatScreens.open, padSessions.seatScreenInGame) { here, inGame -> here || inGame }
                .collect(keyFilter::onSeatScreen)
        }
        Logger.info(TAG, "Accessibility service connected in $packageName")
    }

    private fun publishPadSessionFront() {
        val inFront = foreground.otherAppInFront && externalSessionInFront()
        val front = foreground.foregroundPackage?.takeIf { inFront }?.let { ExternalFront(it, gameDisplayId()) }
        padSessions.onExternalFront(front)
        padSessions.onForeignAppInFront(foreignAppInFront())
    }

    private fun foreignAppInFront(): Boolean =
        foreground.otherAppInFront && !quickPanelOverlay.isOpen.value && !resumeOverlay.isOpen.value

    override fun onDestroy() {
        if (::padSessions.isInitialized) padSessions.onAccessibilityBound(false)
        instance = null
        handler.removeCallbacks(homeHold)
        handler.removeCallbacks(argosyHomeHold)
        homeDoubleTap.reset()
        passedHomeHold.reset()
        keyFilter.reset()
        scope.cancel()
        Logger.info(TAG, "Accessibility service destroyed in $packageName")
        super.onDestroy()
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (VirtualPads.status.value.readsActionKeys) {
            event.actionKey()?.let { raw ->
                val taken = keyFilter.onKey(raw.keyCode, event.action, event.repeatCount, raw.padDeviceId ?: event.deviceId)
                return taken || foreground.otherAppInFront
            }
            if (event.isRemappedPadKey()) return false
        }
        val systemHome = HomeKeys.isSystemHome(event)
        if (systemHome && RetroidDuo.matches()) {
            return takesHomeOnDuo(event).also { taken ->
                Logger.info(TAG, "duo home ${KeyEvent.keyCodeToString(event.keyCode)} action=${event.action} repeat=${event.repeatCount} taken=$taken")
            }
        }
        if (event.keyCode == KeyEvent.KEYCODE_HOME || event.keyCode == KeyEvent.KEYCODE_MOVE_HOME) {
            Logger.info(TAG, "home key ${KeyEvent.keyCodeToString(event.keyCode)} systemHome=$systemHome device=${event.device?.name}")
        }
        return when {
            systemHome && closesResumeOverlay(event) -> true
            systemHome && routesHomeToGame(event) -> true
            systemHome && passesHomeDoubleTap(event) -> false
            systemHome && takesHomeFromExternalGame(event) -> true
            systemHome && takesHomeFromArgosy(event) -> true
            else -> keyFilter.onKey(PadInput.systemKeyCodeOf(event), event.action, event.repeatCount, event.deviceId)
        }
    }

    private fun takesHomeOnDuo(event: KeyEvent): Boolean {
        val firstDown = event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0
        if (firstDown && resumeOverlay.isOpen.value) {
            resumeOverlay.hide()
            passedHomeHold.onDown(action = null)
            return false
        }
        if (routesHomeToGame(event)) return true
        when {
            firstDown -> passedHomeHold.onDown(passedHomeHoldAction())
            event.action == KeyEvent.ACTION_UP -> passedHomeHold.onUp()
        }
        return false
    }

    private fun passedHomeHoldAction(): (() -> Unit)? = when {
        externalGameHoldsHome() -> ::openRunningScreen
        argosyHoldsHome() -> ::openRunningFromArgosy
        else -> null
    }

    private fun openRunningFromArgosy() {
        scope.launch {
            openRunningOrHome(
                refresh = { backgroundGames.refresh() },
                openRunning = { startArgosy(openRunning = true) },
                goHome = { performGlobalAction(GLOBAL_ACTION_HOME) }
            )
        }
    }

    private fun takesHomeFromExternalGame(event: KeyEvent): Boolean = when (event.action) {
        KeyEvent.ACTION_DOWN -> {
            if (event.repeatCount == 0) {
                homeTakenFromGame = externalGameHoldsHome()
                homeHoldFired = false
                handler.removeCallbacks(homeHold)
                if (homeTakenFromGame) {
                    handler.postDelayed(homeHold, SystemHotkeyDetector.GUIDE_HOLD_MS)
                    scope.launch { backgroundGames.withTransitionsOff {} }
                }
            }
            homeTakenFromGame
        }
        KeyEvent.ACTION_UP -> (homeTakenFromGame && homeHoldFired).also {
            if (homeTakenFromGame) homeDoubleTap.onTakenRelease(event.eventTime, held = homeHoldFired)
            homeTakenFromGame = false
            handler.removeCallbacks(homeHold)
            homeHoldFired = false
        }
        else -> false
    }

    private fun passesHomeDoubleTap(event: KeyEvent): Boolean = when (event.action) {
        KeyEvent.ACTION_DOWN -> homeDoubleTap.onDown(isRepeat = event.repeatCount > 0, atMs = event.eventTime)
        KeyEvent.ACTION_UP -> homeDoubleTap.onUp()
        else -> false
    }

    private fun takesHomeFromArgosy(event: KeyEvent): Boolean = when (event.action) {
        KeyEvent.ACTION_DOWN -> {
            if (event.repeatCount == 0) {
                homeTakenFromArgosy = argosyHoldsHome()
                argosyHomeHoldFired = false
                handler.removeCallbacks(argosyHomeHold)
                if (homeTakenFromArgosy) handler.postDelayed(argosyHomeHold, SystemHotkeyDetector.GUIDE_HOLD_MS)
            }
            homeTakenFromArgosy
        }
        KeyEvent.ACTION_UP -> homeTakenFromArgosy.also { taken ->
            handler.removeCallbacks(argosyHomeHold)
            if (taken && !argosyHomeHoldFired) performGlobalAction(GLOBAL_ACTION_HOME)
            homeTakenFromArgosy = false
            argosyHomeHoldFired = false
        }
        else -> false
    }

    private fun argosyHoldsHome(): Boolean {
        if (foreground.otherAppInFront) return false
        if (getSystemService(KeyguardManager::class.java)?.isKeyguardLocked != false) return false
        return SecondaryHomeComponent.isDefaultHome(this)
    }

    private fun externalGameHoldsHome(): Boolean {
        if (!homeButtonInGames || !RootShell.isAvailable) return false
        if (!foreground.otherAppInFront || !externalSessionInFront()) return false
        if (getSystemService(KeyguardManager::class.java)?.isKeyguardLocked != false) return false
        return SecondaryHomeComponent.isDefaultHome(this)
    }

    private fun showArgosyWithoutTransition() {
        scope.launch {
            val shown = backgroundGames.withTransitionsOff { startArgosy(openRunning = false) }
            if (!shown) performGlobalAction(GLOBAL_ACTION_HOME)
        }
    }

    private fun startArgosy(openRunning: Boolean): Boolean =
        runCatching { startActivity(ArgosyHomeIntent.create(this, openRunning)) }
            .onFailure { Log.w(TAG, "Argosy could not be shown: ${it.message}") }
            .isSuccess

    private fun closesResumeOverlay(event: KeyEvent): Boolean = when (event.action) {
        KeyEvent.ACTION_DOWN -> {
            if (event.repeatCount == 0 && resumeOverlay.isOpen.value) {
                homeClosedResume = true
                resumeOverlay.hide()
            }
            homeClosedResume || (resumeOverlay.isOpen.value && !homeRoutedToGame)
        }
        KeyEvent.ACTION_UP -> homeClosedResume.also { homeClosedResume = false }
        else -> false
    }

    private fun routesHomeToGame(event: KeyEvent): Boolean = when (event.action) {
        KeyEvent.ACTION_DOWN -> {
            if (event.repeatCount == 0) {
                homeRoutedToGame = ResumedGameRouter.deliverGuideKey(pressed = true)
            }
            homeRoutedToGame
        }
        KeyEvent.ACTION_UP -> homeRoutedToGame.also { routed ->
            homeRoutedToGame = false
            if (routed) ResumedGameRouter.deliverGuideKey(pressed = false)
        }
        else -> false
    }

    private fun performSystemHotkey(action: SystemHotkeyAction) {
        Logger.info(TAG, "system hotkey $action")
        when (action) {
            SystemHotkeyAction.HOME ->
                if (externalGameHoldsHome()) showArgosyWithoutTransition() else performGlobalAction(GLOBAL_ACTION_HOME)
            SystemHotkeyAction.BACK -> performGlobalAction(GLOBAL_ACTION_BACK)
            SystemHotkeyAction.SCREENSHOT ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT)
                }
        }
    }

    private fun openRunningScreen() {
        if (resumeOverlay.show(gameDisplayId())) return
        scope.launch { backgroundGames.withTransitionsOff { startArgosy(openRunning = true) } }
    }

    private fun filtersBack(): Boolean = quickPanelEnabled && externalSessionInFront()

    private fun externalSessionInFront(): Boolean {
        if (quickPanelOverlay.isOpen.value || resumeOverlay.isOpen.value) return false
        val session = playSessionTracker.activeSession.value ?: return false
        if (session.emulatorPackage == EmulatorRegistry.BUILTIN_PACKAGE) return false
        return foreground.foregroundPackage == session.emulatorPackage
    }

    private fun gameDisplayId(): Int =
        DualScreenManagerHolder.instance?.emulatorDisplayId ?: Display.DEFAULT_DISPLAY

    @SuppressLint("NewApi")
    fun tapOnDisplay(displayId: Int) {
        val path = Path().apply { moveTo(1f, 1f) }
        val stroke = GestureDescription.StrokeDescription(path, 0, 1)
        val gesture = GestureDescription.Builder()
            .addStroke(stroke)
            .setDisplayId(displayId)
            .build()
        val dispatched = dispatchGesture(gesture, object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                Log.d(TAG, "Focus tap completed on display $displayId")
            }
            override fun onCancelled(gestureDescription: GestureDescription?) {
                Log.w(TAG, "Focus tap cancelled on display $displayId")
            }
        }, null)
        Log.d(TAG, "Focus tap dispatched=$dispatched on display $displayId")
    }

    /**
     * A silent capture of [displayId], with no flash, sound or consent prompt, as a software
     * bitmap; null before Android 11 or when the system refuses, such as within its rate limit.
     */
    suspend fun captureDisplay(displayId: Int): Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        return suspendCancellableCoroutine { continuation ->
            takeScreenshot(displayId, Dispatchers.IO.asExecutor(), object : TakeScreenshotCallback {
                override fun onSuccess(screenshot: ScreenshotResult) {
                    val bitmap = runCatching {
                        screenshot.hardwareBuffer.use { buffer ->
                            Bitmap.wrapHardwareBuffer(buffer, screenshot.colorSpace)?.let { wrapped ->
                                wrapped.copy(Bitmap.Config.ARGB_8888, false).also { wrapped.recycle() }
                            }
                        }
                    }.onFailure { Log.w(TAG, "Screenshot of display $displayId unreadable", it) }.getOrNull()
                    continuation.resume(bitmap) { bitmap?.recycle() }
                }

                override fun onFailure(errorCode: Int) {
                    Log.w(TAG, "Screenshot of display $displayId refused: $errorCode")
                    continuation.resume(null)
                }
            })
        }
    }

    companion object {
        private const val TAG = "FocusA11y"
        private const val BACK_HOLD_MS = 500L
        private const val PASSED_HOME_SETTLE_MARGIN_MS = 150L

        private val ARGOSY_INPUT_SURFACES = setOf(
            ArgosyActivity::class.java.name,
            LibretroActivity::class.java.name,
            PlayerActivity::class.java.name,
            com.nendo.argosy.ui.screens.seating.ControllerSeatingActivity::class.java.name
        ) + GameSlots.activities.map { it.name }

        var instance: FocusAccessibilityService? = null
            private set

        /**
         * Whether Argosy's accessibility service is switched on in the system accessibility
         * settings, whether or not the system has bound it yet.
         */
        fun isEnabled(context: Context): Boolean {
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            val component = ComponentName(context, FocusAccessibilityService::class.java)
            return enabled.split(':').any { entry ->
                ComponentName.unflattenFromString(entry) == component
            }
        }
    }
}
