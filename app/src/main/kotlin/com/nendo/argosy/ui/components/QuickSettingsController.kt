package com.nendo.argosy.ui.components

import com.nendo.argosy.DualScreenManagerHolder
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.core.input.VirtualPadStatus
import com.nendo.argosy.core.input.VirtualPads
import com.nendo.argosy.data.preferences.ActiveControllerProfiles
import com.nendo.argosy.data.repository.GameOverlayLayoutRepository
import com.nendo.argosy.ui.common.OverlayPageUi
import com.nendo.argosy.ui.common.overlayPageUi
import com.nendo.argosy.ui.components.overlay.OverlayLiveInputs
import com.nendo.argosy.ui.components.overlay.OverlayLiveSource
import com.nendo.argosy.util.RootShell
import com.nendo.argosy.data.preferences.ControlsPreferences
import com.nendo.argosy.data.preferences.ControlsPreferencesRepository
import com.nendo.argosy.data.preferences.DisplayPreferencesRepository
import com.nendo.argosy.data.preferences.MenuWrapMode
import com.nendo.argosy.data.preferences.ScreenOrientationMode
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.preferences.ThemeMode
import com.nendo.argosy.data.preferences.UserPreferencesRepository
import com.nendo.argosy.domain.model.HomeLayoutKind
import com.nendo.argosy.domain.model.RetroAccentFrom
import com.nendo.argosy.data.social.SocialConnectionState
import com.nendo.argosy.data.social.SocialRepository
import com.nendo.argosy.hardware.AynFanSettings
import com.nendo.argosy.hardware.BrightnessController
import com.nendo.argosy.hardware.DevicePerformance
import com.nendo.argosy.hardware.DevicePerformanceResolver
import com.nendo.argosy.hardware.DisplayRefreshController
import com.nendo.argosy.hardware.FanController
import com.nendo.argosy.hardware.HardwareStatsReader
import com.nendo.argosy.hardware.LEDController
import com.nendo.argosy.hardware.LedBrightnessSteps
import com.nendo.argosy.hardware.PerformanceMode
import com.nendo.argosy.hardware.PerformanceModeStore
import com.nendo.argosy.hardware.PerformanceTuningControls
import com.nendo.argosy.ui.components.tuning.QuickTuningController
import com.nendo.argosy.ui.components.tuning.toQuickUi
import com.nendo.argosy.hardware.TuningPanel
import com.nendo.argosy.data.model.PerformanceProfile
import com.nendo.argosy.hardware.VolumeController
import com.nendo.argosy.ui.components.activity.QuickActivityController
import com.nendo.argosy.ui.components.activity.QuickActivityState
import com.nendo.argosy.ui.components.friends.QuickFriendsController
import com.nendo.argosy.ui.components.power.PowerCommand
import com.nendo.argosy.ui.components.power.QuickPowerController
import com.nendo.argosy.ui.components.power.QuickPowerState
import com.nendo.argosy.ui.navigation.Screen
import com.nendo.argosy.ui.input.HapticFeedbackManager
import androidx.compose.ui.graphics.toArgb
import com.nendo.argosy.ui.theme.AccentHue
import com.nendo.argosy.ui.theme.PixelLook
import com.nendo.argosy.ui.input.HapticPattern
import com.nendo.argosy.ui.input.InputDispatcher.Companion.computeWrappedIndex
import com.nendo.argosy.ui.primitives.ValueEditState
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.input.SoundFeedbackManager
import com.nendo.argosy.ui.input.stepOption
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.runningFold
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private const val DEFAULT_BRIGHTNESS = 0.5f
private const val DEFAULT_VOLUME = 1f
private const val HARDWARE_POLL_MS = 1000L
private val PANEL_LEVELS_OPEN = DeviceLevelTarget.PRIMARY + DeviceLevelTarget.SECONDARY_BRIGHTNESS

private data class DeviceSettings(
    val fanMode: FanMode = FanMode.SMART,
    val fanSpeed: Int = FanController.SPORT_DUTY,
    val fanSupported: Boolean = false,
    val performanceModes: List<PerformanceMode> = emptyList(),
    val performanceMode: PerformanceMode? = null,
    val refreshRates: List<Int?> = emptyList(),
    val refreshRateHz: Int? = null,
    val isSupported: Boolean = false,
    val hasWritePermission: Boolean = false,
    val needsRootGrant: Boolean = false
)

private data class DualScreenFlags(
    val active: Boolean = false,
    val rolesSwapped: Boolean = false,
    val canSwap: Boolean = true
)

private data class DeviceReadings(
    val settings: DeviceSettings,
    val levels: DeviceLevels,
    val screens: DualScreenFlags,
    val hardware: HardwareStatsUi?
)

private typealias FocusRows = Pair<QuickSettingsPage, List<String>>

private data class PageReadings(
    val power: QuickPowerState,
    val activity: QuickActivityState,
    val tuning: TuningPanel?
)

/**
 * State, actions and gamepad input of the quick settings panel. [state] is the single source the
 * panel renders and the input handler reads. The game overlay switch edits the layout of the game
 * [tuningControls] reports as running, or the universal layout outside a session; [overlayPage]
 * edits the layout its scope names. [overlayCanDrag] is false where the screen has no touch to
 * drag the overlay with. [overlayLive] feeds the session readings the overlay page's chips show.
 */
class QuickSettingsController(
    private val preferencesRepository: UserPreferencesRepository,
    private val displayPreferencesRepository: DisplayPreferencesRepository,
    private val controlsPreferencesRepository: ControlsPreferencesRepository,
    private val syncPreferencesRepository: SyncPreferencesRepository,
    private val activeControllerProfiles: ActiveControllerProfiles,
    brightnessController: BrightnessController,
    volumeController: VolumeController,
    private val performanceResolver: DevicePerformanceResolver,
    private val performanceStore: PerformanceModeStore,
    private val tuningControls: PerformanceTuningControls,
    private val overlayLayouts: GameOverlayLayoutRepository,
    private val overlayCanDrag: Boolean,
    private val refreshController: DisplayRefreshController,
    private val hardwareStatsReader: HardwareStatsReader,
    private val ledController: LEDController,
    socialRepository: SocialRepository,
    private val hapticManager: HapticFeedbackManager,
    private val soundManager: SoundFeedbackManager,
    private val quickFriends: QuickFriendsController,
    val power: QuickPowerController,
    val activity: QuickActivityController,
    private val wrapMode: () -> MenuWrapMode,
    private val scope: CoroutineScope,
    private val deviceDispatcher: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(1),
    private val overlayLive: OverlayLiveSource = OverlayLiveSource.None,
    padStatus: Flow<VirtualPadStatus> = VirtualPads.status
) {
    private val _reseatRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /**
     * Emits when a player asks to reseat from the Controllers page. The host opens the seat screen
     * on its own display and closes the panel.
     */
    val reseatRequests: SharedFlow<Unit> = _reseatRequests.asSharedFlow()

    private val _isOpen = MutableStateFlow(false)
    val isOpen: StateFlow<Boolean> = _isOpen.asStateFlow()

    private val _focusIndex = MutableStateFlow(0)
    val focusIndex: StateFlow<Int> = _focusIndex.asStateFlow()

    private val _page = MutableStateFlow(QuickSettingsPage.QUICK)
    val page: StateFlow<QuickSettingsPage> = _page.asStateFlow()

    private val _railFocused = MutableStateFlow(false)

    /**
     * True while focus sits on the page rail; the rail's focused item is always the active page.
     */
    val railFocused: StateFlow<Boolean> = _railFocused.asStateFlow()

    private val _enumPickerToken = MutableStateFlow(0)

    /**
     * Bumped on each Confirm that lands on a panel row, so a focused enum in list form opens.
     */
    val enumPickerToken: StateFlow<Int> = _enumPickerToken.asStateFlow()

    val valueEdit = ValueEditState(direct = true)

    private val device = MutableStateFlow(DeviceSettings())
    private var performance: DevicePerformance? = null
    private val dualScreen = MutableStateFlow(DualScreenFlags())
    private val deviceLevels = DeviceLevelSource(brightnessController, volumeController, scope, deviceDispatcher)
    private val hardware = MutableStateFlow<HardwareStatsUi?>(null)

    init {
        refreshDisplayLevels()
        pollHardwareWhileShown()
        whileShown(QuickSettingsPage.POWER) { power.watchOpenGames() }
        power.refreshRoute()
    }

    private fun whileShown(page: QuickSettingsPage, block: suspend () -> Unit) {
        scope.launch {
            combine(_isOpen, _page) { open, shown -> open && shown == page }
                .distinctUntilChanged()
                .collectLatest { shown -> if (shown) block() }
        }
    }

    private fun pollHardwareWhileShown() {
        whileShown(QuickSettingsPage.PERFORMANCE) {
            var previous: HardwareStatsUi? = null
            while (true) {
                val sample = withContext(deviceDispatcher) { hardwareStatsReader.read() }
                val next = HardwareStatsUi.from(sample, previous).takeUnless { it.isEmpty }
                previous = next
                hardware.update { next }
                delay(HARDWARE_POLL_MS)
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val activityWhileOpen = _isOpen.flatMapLatest { open ->
        if (open) activity.state else flowOf(QuickActivityState())
    }

    private val overlayRoot = RootShell.routes.map { it.root }.distinctUntilChanged()

    val overlayPage = QuickOverlayPageController(overlayLayouts, wrapMode, scope) { state.value.overlay }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val overlayResolved = tuningControls.saveTargets
        .map { it?.scope?.gameId }
        .distinctUntilChanged()
        .flatMapLatest { gameId -> overlayLayouts.resolved(gameId).map { gameId to it } }

    private val overlay = combine(
        overlayResolved,
        overlayLayouts.universal,
        overlayRoot,
        combine(overlayPage.open, overlayPage.chosenScope, ::Pair)
    ) { (gameId, resolved), universal, hasRoot, (pageOpen, chosen) ->
        QuickOverlayUi(
            gameId = gameId,
            resolved = resolved,
            page = overlayPageUi(chosen, gameId, resolved, universal, overlayCanDrag, hasRoot),
            pageOpen = pageOpen
        )
    }

    val overlayLiveInputs: StateFlow<OverlayLiveInputs> = overlayLive.inputs()
        .stateIn(scope, SharingStarted.WhileSubscribed(5000), OverlayLiveInputs())

    private val controllers = padStatus.map(::quickControllersOf).distinctUntilChanged()

    val state: StateFlow<QuickSettingsState> = combine(
        combine(preferencesRepository.userPreferences, activeControllerProfiles.active, controllers, ::Triple),
        overlay,
        socialRepository.connectionState,
        combine(device, deviceLevels.levels, dualScreen, hardware, ::DeviceReadings),
        combine(power.state, activityWhileOpen, tuningControls.panel, ::PageReadings)
    ) { (prefs, activeController, controllersUi), overlayUi, social, (deviceSettings, displayLevels, screens, hardwareStats), (powerState, activityState, tuningPanel) ->
        val controllerProfile = activeController.profile
        QuickSettingsState(
            themeMode = prefs.display.themeMode,
            screenOrientation = prefs.display.screenOrientation,
            primaryColor = prefs.display.primaryColor,
            accentFrom = prefs.display.homeLayout.takeIf { it.selected == HomeLayoutKind.RETRO }?.retro?.accentFrom
                ?: RetroAccentFrom.MINE,
            soundEnabled = prefs.controls.soundEnabled,
            hapticEnabled = prefs.controls.hapticEnabled,
            vibrationStrength = prefs.controls.hapticStrength,
            swapAB = controllerProfile.swapAB,
            swapXY = controllerProfile.swapXY,
            swapStartSelect = controllerProfile.swapStartSelect,
            fanMode = deviceSettings.fanMode,
            fanSpeed = deviceSettings.fanSpeed,
            fanSupported = deviceSettings.fanSupported,
            performanceModes = deviceSettings.performanceModes,
            performanceMode = deviceSettings.performanceMode,
            refreshRates = deviceSettings.refreshRates,
            refreshRateHz = deviceSettings.refreshRateHz,
            deviceSettingsSupported = deviceSettings.isSupported,
            deviceSettingsEnabled = deviceSettings.hasWritePermission,
            deviceAccessNeedsRoot = deviceSettings.needsRootGrant,
            systemVolume = displayLevels[DeviceLevelTarget.PRIMARY_VOLUME] ?: DEFAULT_VOLUME,
            screenBrightness = displayLevels[DeviceLevelTarget.PRIMARY_BRIGHTNESS] ?: DEFAULT_BRIGHTNESS,
            secondaryBrightness = displayLevels[DeviceLevelTarget.SECONDARY_BRIGHTNESS],
            deviceScreens = displayLevels.screens,
            ledAvailable = ledController.isAvailable,
            ledEnabled = prefs.display.ambientLedEnabled,
            ledBrightness = prefs.display.ambientLedBrightness / LedBrightnessSteps.MAX.toFloat(),
            isDualScreenActive = screens.active,
            isRolesSwapped = screens.rolesSwapped,
            canSwapScreens = screens.canSwap,
            overlay = overlayUi,
            isSocialLinked = prefs.isSocialLinked,
            isSocialConnected = social is SocialConnectionState.Connected,
            quayPassEnabled = prefs.sync.quayPassEnabled,
            hardwareStats = hardwareStats,
            powerRoute = powerState.route,
            powerSleepAvailable = powerState.sleepAvailable,
            openGames = powerState.openGames,
            activity = activityState,
            tuning = tuningPanel?.toQuickUi(),
            controllers = controllersUi
        )
    }.stateIn(
        scope = scope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = QuickSettingsState()
    )

    val overlaySheetOnStart: StateFlow<Boolean> = combine(
        overlayPage.open,
        overlayPage.focus,
        state.map { it.overlay.page }.distinctUntilChanged()
    ) { open, focus, page -> open && page.focusedGroupOnSheetSide(focus) }
        .distinctUntilChanged()
        .stateIn(scope, SharingStarted.WhileSubscribed(5000), false)

    init {
        keepFocusWhileRowsChange()
        keepOverlayFocusWhileRowsChange()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun keepOverlayFocusWhileRowsChange() {
        scope.launch {
            _isOpen
                .flatMapLatest { open -> if (open) state.map { it.overlay.page } else flowOf(null) }
                .distinctUntilChanged()
                .runningFold(null as OverlayPageUi? to null as OverlayPageUi?) { (_, previous), next -> previous to next }
                .collect { (previous, next) -> if (previous != null && next != null) overlayPage.retarget(previous, next) }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun keepFocusWhileRowsChange() {
        scope.launch {
            _isOpen
                .flatMapLatest { open ->
                    if (!open) {
                        flowOf(null)
                    } else {
                        combine(state, _page) { snapshot, page ->
                            val shown = quickSettingsEffectivePage(page, snapshot)
                            shown to quickSettingsFocusableItems(shown, snapshot).map { it.key }
                        }
                    }
                }
                .distinctUntilChanged()
                .runningFold(null as FocusRows? to null as FocusRows?) { (_, previous), next -> previous to next }
                .collect { (previous, next) -> if (previous != null && next != null) refocus(previous, next) }
        }
    }

    private fun refocus(previous: FocusRows, next: FocusRows) {
        if (previous.first != next.first || previous.second == next.second) return
        val keys = next.second
        _focusIndex.update { index ->
            val kept = previous.second.getOrNull(index)?.let { keys.indexOf(it) } ?: -1
            if (kept >= 0) kept else index.coerceIn(0, keys.lastIndex.coerceAtLeast(0))
        }
    }

    fun setOpen(open: Boolean) {
        _isOpen.update { open }
        overlayPage.close()
        if (open) {
            _focusIndex.update { 0 }
            _railFocused.update { false }
            quickFriends.resetFocus()
            loadDeviceSettings()
            refreshDisplayLevels()
            power.refreshRoute()
        } else {
            quickFriends.dismissModal()
            power.dismiss()
        }
    }

    fun setDualScreen(active: Boolean, rolesSwapped: Boolean, canSwap: Boolean = true) {
        dualScreen.update { DualScreenFlags(active = active, rolesSwapped = rolesSwapped, canSwap = canSwap) }
    }

    fun refreshDisplayLevels() {
        deviceLevels.refresh(if (_isOpen.value) PANEL_LEVELS_OPEN else DeviceLevelTarget.PRIMARY)
    }

    fun activePage(): QuickSettingsPage = quickSettingsEffectivePage(_page.value, state.value)

    fun focusItem(item: QuickSettingsItem) {
        val index = quickSettingsFocusIndexOf(item, state.value)
        if (index >= 0) _focusIndex.update { index }
        focusRows()
    }

    fun focusRows() {
        _railFocused.update { false }
    }

    fun selectPage(page: QuickSettingsPage) {
        if (page == activePage()) return
        overlayPage.close()
        _page.update { page }
        _focusIndex.update { 0 }
        quickFriends.resetFocus()
    }

    fun requestReseat() {
        if (state.value.controllers == null) return
        focusItem(QuickSettingsItem.ControllersReseat)
        _reseatRequests.tryEmit(Unit)
    }

    fun openOverlayPage() {
        focusItem(QuickSettingsItem.OverlayCustomize)
        overlayPage.openPage()
    }

    private fun closeOverlayPage(): InputResult {
        val result = overlayPage.onBack()
        focusItem(QuickSettingsItem.OverlayCustomize)
        return result
    }

    private val overlayPageShown: Boolean
        get() = overlayPage.open.value && activePage() == QuickSettingsPage.PERFORMANCE

    /**
     * Shows [page] and puts focus on its rows, as a tap on its rail item does.
     */
    fun openPage(page: QuickSettingsPage) {
        selectPage(page)
        focusRows()
    }

    fun cyclePage(delta: Int): InputResult {
        val pages = quickSettingsVisiblePages(state.value)
        if (pages.size < 2) return InputResult.handled(SoundType.BOUNDARY)
        val index = pages.indexOf(activePage()).coerceAtLeast(0)
        selectPage(pages[(index + delta).mod(pages.size)])
        return InputResult.HANDLED
    }

    private fun stepRail(delta: Int): InputResult {
        val pages = quickSettingsVisiblePages(state.value)
        val current = pages.indexOf(activePage()).coerceAtLeast(0)
        val next = computeWrappedIndex(current, delta, pages.lastIndex.coerceAtLeast(0), wrapMode())
        if (next == current) return InputResult.handled(SoundType.BOUNDARY)
        selectPage(pages[next])
        return InputResult.HANDLED
    }

    private fun leaveRail(): InputResult {
        focusRows()
        return InputResult.HANDLED
    }

    /**
     * True while the overlay page has moved the sheet, and its rail with it, to the start edge.
     */
    val railOnStart: Boolean
        get() = overlayPageShown && state.value.overlay.page.focusedGroupOnSheetSide(overlayPage.focus.value)

    private fun rowHorizontal(delta: Int): InputResult =
        adjust(delta).takeIf { it.handled } ?: InputResult.handled(SoundType.SILENT)

    fun setThemeMode(mode: ThemeMode) {
        scope.launch { displayPreferencesRepository.setThemeMode(mode) }
    }

    fun setScreenOrientation(mode: ScreenOrientationMode) {
        scope.launch { displayPreferencesRepository.setScreenOrientation(mode) }
    }

    fun setSoundEnabled(enabled: Boolean) {
        soundManager.setEnabled(enabled)
        scope.launch { controlsPreferencesRepository.setSoundEnabled(enabled) }
    }

    fun setHapticEnabled(enabled: Boolean) {
        hapticManager.setEnabled(enabled)
        if (enabled) hapticManager.vibrate(HapticPattern.TOGGLE_ON)
        scope.launch { controlsPreferencesRepository.setHapticEnabled(enabled) }
    }

    fun setVibrationStrength(strength: Float) {
        val coerced = strength.coerceIn(0f, 1f)
        hapticManager.setStrength(coerced)
        hapticManager.vibrate(HapticPattern.STRENGTH_PREVIEW)
        scope.launch { controlsPreferencesRepository.setHapticStrength(coerced) }
    }

    fun setLedEnabled(enabled: Boolean) {
        scope.launch { displayPreferencesRepository.setAmbientLedEnabled(enabled) }
    }

    fun setLedBrightness(fraction: Float) {
        val level = (fraction.coerceIn(0f, 1f) * LedBrightnessSteps.MAX).roundToInt()
        scope.launch { displayPreferencesRepository.setAmbientLedBrightness(level) }
    }

    private fun stepLed(state: QuickSettingsState, delta: Int): InputResult {
        if (!state.ledEnabled) return InputResult.handled(SoundType.BOUNDARY)
        val current = (state.ledBrightness * LedBrightnessSteps.MAX).roundToInt()
        val next = LedBrightnessSteps.step(current, delta)
        if (next == current) return InputResult.handled(SoundType.BOUNDARY)
        scope.launch { displayPreferencesRepository.setAmbientLedBrightness(next) }
        return InputResult.HANDLED
    }

    fun setSwapAB(enabled: Boolean) {
        scope.launch { activeControllerProfiles.setSwapAB(enabled) }
    }

    fun setSwapXY(enabled: Boolean) {
        scope.launch { activeControllerProfiles.setSwapXY(enabled) }
    }

    fun setSwapStartSelect(enabled: Boolean) {
        scope.launch { activeControllerProfiles.setSwapStartSelect(enabled) }
    }

    fun setOverlayEnabled(enabled: Boolean) {
        val gameId = state.value.overlay.gameId
        scope.launch { overlayLayouts.edit(gameId) { it.copy(enabled = enabled) } }
    }

    fun swapDisplays() {
        DualScreenManagerHolder.instance?.swapRoles()
    }

    fun toggleQuayPass() {
        scope.launch {
            val prefs = syncPreferencesRepository.preferences.first()
            syncPreferencesRepository.setQuayPassEnabled(!prefs.quayPassEnabled)
        }
    }

    fun setSystemVolume(volume: Float) {
        deviceLevels.set(DeviceLevelTarget.PRIMARY_VOLUME, volume)
    }

    fun setScreenBrightness(brightness: Float) {
        deviceLevels.set(DeviceLevelTarget.PRIMARY_BRIGHTNESS, brightness)
    }

    fun setSecondaryBrightness(brightness: Float) {
        deviceLevels.set(DeviceLevelTarget.SECONDARY_BRIGHTNESS, brightness)
    }

    private fun stepDeviceLevel(target: DeviceLevelTarget, delta: Int): InputResult =
        if (deviceLevels.step(target, delta)) InputResult.HANDLED else InputResult.handled(SoundType.BOUNDARY)

    fun setPerformanceMode(mode: PerformanceMode) {
        if (!state.value.deviceSettingsEnabled) return
        device.update { it.copy(performanceMode = mode) }
        scope.launch(deviceDispatcher) {
            val backend = performance ?: return@launch
            val applied = backend.applyMode(mode)
            if (applied) performanceStore.remember(backend, mode)
            if (applied && backend.controlsFan) {
                delay(AynFanSettings.MODE_SETTLE_MS)
                fanModeFor(mode)?.let { AynFanSettings.setMode(it.value) }
                delay(AynFanSettings.MODE_SETTLE_MS)
            }
            readDeviceSettings()
        }
    }

    fun requestRootAccess() {
        scope.launch(deviceDispatcher) {
            val backend = performance ?: return@launch
            performanceStore.requestAccess(backend)
            readDeviceSettings()
        }
    }

    fun setFanMode(mode: FanMode) {
        if (!state.value.deviceSettingsEnabled) return
        device.update { it.copy(fanMode = mode) }
        scope.launch(deviceDispatcher) {
            if (AynFanSettings.setMode(mode.value)) saveForTuningScope() else readDeviceSettings()
        }
    }

    fun setFanSpeed(duty: Int) {
        if (!state.value.deviceSettingsEnabled) return
        val clamped = clampFanDuty(duty)
        device.update { it.copy(fanSpeed = clamped) }
        scope.launch(deviceDispatcher) {
            if (AynFanSettings.setDuty(clamped)) saveForTuningScope() else readDeviceSettings()
        }
    }

    private suspend fun saveForTuningScope() {
        if (state.value.tuning != null) tuningControls.saveDeviceSettings()
    }

    fun setTuningThisGame(enabled: Boolean) {
        if (!state.value.deviceSettingsEnabled) return
        scope.launch {
            if (tuningControls.setThisGame(enabled)) withContext(deviceDispatcher) { readDeviceSettings() }
        }
    }

    fun setRefreshRate(hz: Int?) {
        if (!state.value.deviceSettingsEnabled) return
        device.update { it.copy(refreshRateHz = hz) }
        scope.launch(deviceDispatcher) {
            if (refreshController.setRateHz(hz)) saveForTuningScope() else readDeviceSettings()
        }
    }

    private fun fanModeFor(mode: PerformanceMode): FanMode? = when (mode) {
        PerformanceMode.STANDARD -> FanMode.SMART
        PerformanceMode.HIGH -> FanMode.SPORT
        PerformanceMode.MAX -> FanMode.CUSTOM
        else -> null
    }

    private fun loadDeviceSettings() {
        scope.launch(deviceDispatcher) {
            if (performance == null) performance = performanceResolver.resolve()
            val backend = performance
            if (backend == null) {
                device.update { DeviceSettings(isSupported = false) }
                return@launch
            }
            performanceStore.resumeAccess(backend)
            readDeviceSettings()
        }
    }

    private fun readDeviceSettings() {
        val backend = performance ?: return
        val fan = if (backend.controlsFan) {
            FanMode.fromValue(AynFanSettings.mode()) to clampFanDuty(AynFanSettings.duty())
        } else {
            null
        }
        val rates = if (backend.controlsRefreshRate) refreshController.supportedRatesHz() else emptyList()
        val settings = DeviceSettings(
            fanMode = fan?.first ?: FanMode.SMART,
            fanSpeed = fan?.second ?: FanController.SPORT_DUTY,
            fanSupported = fan != null,
            performanceModes = backend.modes,
            performanceMode = backend.currentMode(),
            refreshRates = if (rates.size > 1) listOf<Int?>(null) + rates else emptyList(),
            refreshRateHz = if (rates.size > 1) refreshController.currentRateHz() else null,
            isSupported = true,
            hasWritePermission = backend.canWrite,
            needsRootGrant = backend.needsRootGrant
        )
        device.update { settings }
    }

    private fun clampFanDuty(duty: Int): Int =
        duty.coerceIn(FanController.CUSTOM_DUTY_MIN, FanController.CUSTOM_DUTY_MAX)

    private fun focusedItem(state: QuickSettingsState): QuickSettingsItem? =
        quickSettingsItemAtFocusIndex(activePage(), _focusIndex.value, state)

    private fun moveFocus(delta: Int): InputResult {
        val snapshot = state.value
        val maxIndex = quickSettingsMaxFocusIndex(activePage(), snapshot)
        val current = _focusIndex.value.coerceIn(0, maxIndex)
        val next = computeWrappedIndex(current, delta, maxIndex, wrapMode())
        _focusIndex.update { next }
        return if (next != current) InputResult.HANDLED else InputResult.handled(SoundType.BOUNDARY)
    }

    private var lastCustomAccent: Int? = null

    fun setAccentEnabled(enabled: Boolean) {
        val current = state.value.primaryColor
        if (current != null) lastCustomAccent = current
        val next = if (enabled) lastCustomAccent ?: AccentHue.colorAt(AccentHue.hueOf(null)) else null
        scope.launch { displayPreferencesRepository.setPrimaryColor(next) }
    }

    fun setAccentHue(fraction: Float) {
        if (!state.value.hasAccent) return
        scope.launch { displayPreferencesRepository.setPrimaryColor(AccentHue.colorAt(fraction.coerceIn(0f, 1f) * 360f)) }
    }

    private fun stepAccent(state: QuickSettingsState, delta: Int): InputResult {
        if (!state.hasAccent) return InputResult.handled(SoundType.BOUNDARY)
        val color = state.accentInUse(PixelLook.gameAccent?.toArgb())
        scope.launch { displayPreferencesRepository.setPrimaryColor(AccentHue.shifted(color, AccentHue.STEP * delta)) }
        return InputResult.HANDLED
    }

    private fun stepHaptic(state: QuickSettingsState, delta: Int): InputResult {
        if (!state.hapticEnabled) return InputResult.handled(SoundType.BOUNDARY)
        val atEdge = (delta < 0 && state.vibrationStrength <= 0f) || (delta > 0 && state.vibrationStrength >= 1f)
        if (atEdge) return InputResult.handled(SoundType.BOUNDARY)
        scope.launch {
            val strength = controlsPreferencesRepository.adjustHapticStrength(ControlsPreferences.HAPTIC_STRENGTH_STEP * delta)
            hapticManager.setStrength(strength)
            hapticManager.vibrate(HapticPattern.STRENGTH_PREVIEW)
        }
        return InputResult.HANDLED
    }

    private fun stepFanSpeed(state: QuickSettingsState, delta: Int): InputResult {
        val next = clampFanDuty(state.fanSpeed + FanController.CUSTOM_DUTY_STEP * delta)
        if (next == state.fanSpeed) return InputResult.handled(SoundType.BOUNDARY)
        setFanSpeed(next)
        return InputResult.HANDLED
    }

    val tuningSheets = QuickTuningController(tuningControls, ::pickProfile, scope)

    fun openProfileChooser() {
        if (state.value.deviceSettingsEnabled && state.value.tuning != null) tuningSheets.openChooser()
    }

    fun openProfileSave() {
        val snapshot = state.value
        val tuning = snapshot.tuning?.takeIf { it.isCustom } ?: return
        if (snapshot.deviceSettingsEnabled) tuningSheets.openSave(tuning)
    }

    private fun saveFromPage(): InputResult {
        if (overlayPageShown || _page.value != QuickSettingsPage.PERFORMANCE || state.value.tuning?.isCustom != true) {
            return InputResult.UNHANDLED
        }
        openProfileSave()
        return InputResult.handled(SoundType.OPEN_MODAL)
    }

    fun pickProfile(profileId: String) {
        if (!state.value.deviceSettingsEnabled) return
        scope.launch {
            if (tuningControls.pick(profileId)) withContext(deviceDispatcher) { readDeviceSettings() }
        }
    }

    /**
     * Moves [item]'s limit to the step nearest [fraction] of its track and writes it live.
     */
    fun setLimitFraction(item: QuickSettingsItem, fraction: Float) {
        val snapshot = state.value
        if (!snapshot.deviceSettingsEnabled) return
        val tuning = snapshot.tuning ?: return
        tuningSheets.setLimitFraction(tuning, tuning.limitRowOf(item) ?: return, fraction)
    }

    fun setAuto(enabled: Boolean) {
        if (state.value.deviceSettingsEnabled) tuningSheets.setAuto(enabled)
    }

    fun setAutoTarget(fps: Int) {
        if (state.value.deviceSettingsEnabled) tuningSheets.setAutoTarget(fps)
    }

    private fun stepAutoTarget(snapshot: QuickSettingsState, delta: Int): InputResult {
        val tuning = snapshot.tuning ?: return InputResult.UNHANDLED
        val moved = snapshot.deviceSettingsEnabled && tuningSheets.stepAutoTarget(tuning, delta)
        return if (moved) InputResult.HANDLED else InputResult.handled(SoundType.BOUNDARY)
    }

    private fun stepLimit(snapshot: QuickSettingsState, item: QuickSettingsItem?, delta: Int): InputResult {
        val tuning = snapshot.tuning ?: return InputResult.UNHANDLED
        val row = item?.let(tuning::limitRowOf) ?: return InputResult.UNHANDLED
        val moved = snapshot.deviceSettingsEnabled && tuningSheets.stepLimit(tuning, row, delta)
        return if (moved) InputResult.HANDLED else InputResult.handled(SoundType.BOUNDARY)
    }

    private fun adjust(delta: Int): InputResult {
        val snapshot = state.value
        return when (val item = focusedItem(snapshot)) {
            QuickSettingsItem.Theme ->
                stepOption(QUICK_THEME_ORDER, snapshot.themeMode, delta, ::setThemeMode)
            QuickSettingsItem.Accent -> stepAccent(snapshot, delta)
            QuickSettingsItem.ScreenBrightness ->
                stepDeviceLevel(DeviceLevelTarget.PRIMARY_BRIGHTNESS, delta)
            QuickSettingsItem.SecondScreenBrightness ->
                stepDeviceLevel(DeviceLevelTarget.SECONDARY_BRIGHTNESS, delta)
            QuickSettingsItem.ScreenOrientation -> stepOption(
                ScreenOrientationMode.entries,
                snapshot.screenOrientation,
                delta,
                ::setScreenOrientation
            )
            QuickSettingsItem.Led -> stepLed(snapshot, delta)
            QuickSettingsItem.SystemVolume ->
                stepDeviceLevel(DeviceLevelTarget.PRIMARY_VOLUME, delta)
            QuickSettingsItem.Haptic -> stepHaptic(snapshot, delta)
            QuickSettingsItem.Performance -> stepOption(
                snapshot.performanceModes,
                snapshot.performanceMode ?: PerformanceMode.BALANCED,
                delta,
                ::setPerformanceMode
            )
            QuickSettingsItem.Refresh ->
                stepOption(snapshot.refreshRates, snapshot.refreshRateHz, delta, ::setRefreshRate)
            QuickSettingsItem.Fan ->
                stepOption(FanMode.entries, snapshot.fanMode, delta, ::setFanMode)
            QuickSettingsItem.FanSpeed -> stepFanSpeed(snapshot, delta)
            QuickSettingsItem.TuningAppliesTo -> snapshot.tuning?.scope?.let { scope ->
                stepOption(listOf(false, true), scope.thisGame, delta, ::setTuningThisGame)
            } ?: InputResult.UNHANDLED
            QuickSettingsItem.Profile -> snapshot.tuning?.let { tuning ->
                val current = tuning.profileId?.takeIf { it in tuning.pickOrder } ?: PerformanceProfile.STOCK_ID
                stepOption(tuning.pickOrder, current, delta, ::pickProfile)
            } ?: InputResult.UNHANDLED
            is QuickSettingsItem.CpuLimit, QuickSettingsItem.GpuLimit -> stepLimit(snapshot, item, delta)
            QuickSettingsItem.AutoTarget -> stepAutoTarget(snapshot, delta)
            else -> InputResult.UNHANDLED
        }
    }

    private fun confirm(
        onDismiss: () -> Unit,
        onOpenDeviceAccess: (() -> Unit)?,
        onOpenRoute: ((String) -> Unit)?
    ): InputResult {
        val snapshot = state.value
        _enumPickerToken.update { it + 1 }
        if (overlayPageShown) return overlayPage.onConfirm()
        return when (val item = focusedItem(snapshot)) {
            QuickSettingsItem.OverlayEnabled -> {
                val enabled = !snapshot.overlay.layout.enabled
                setOverlayEnabled(enabled)
                InputResult.toggled(enabled)
            }
            QuickSettingsItem.OverlayCustomize -> {
                openOverlayPage()
                InputResult.HANDLED
            }
            QuickSettingsItem.ControllersReseat -> {
                requestReseat()
                InputResult.handled(SoundType.OPEN_MODAL)
            }
            QuickSettingsItem.PowerSleep -> {
                power.sleep(onDismiss)
                InputResult.HANDLED
            }
            QuickSettingsItem.PowerRestart -> {
                power.request(PowerCommand.RESTART)
                InputResult.handled(SoundType.OPEN_MODAL)
            }
            QuickSettingsItem.PowerOff -> {
                power.request(PowerCommand.POWER_OFF)
                InputResult.handled(SoundType.OPEN_MODAL)
            }
            QuickSettingsItem.PowerMenu -> {
                power.openSystemPowerMenu(onDismiss)
                InputResult.HANDLED
            }
            QuickSettingsItem.PowerAccess -> {
                power.openAccessibilitySettings(onDismiss)
                InputResult.HANDLED
            }
            QuickSettingsItem.ActivityDownloads -> openRoute(onOpenRoute, Screen.Downloads.route)
            QuickSettingsItem.ActivitySync -> openRoute(onOpenRoute, Screen.SyncMonitor.route)
            QuickSettingsItem.UISounds -> {
                val enabled = !snapshot.soundEnabled
                setSoundEnabled(enabled)
                InputResult.toggled(enabled, if (enabled) SoundType.TOGGLE else SoundType.SILENT)
            }
            QuickSettingsItem.Accent -> {
                val enabled = !snapshot.hasAccent
                setAccentEnabled(enabled)
                InputResult.toggled(enabled, if (enabled) SoundType.TOGGLE else SoundType.SILENT)
            }
            QuickSettingsItem.Led -> {
                val enabled = !snapshot.ledEnabled
                setLedEnabled(enabled)
                InputResult.toggled(enabled, if (enabled) SoundType.TOGGLE else SoundType.SILENT)
            }
            QuickSettingsItem.Haptic -> {
                val enabled = !snapshot.hapticEnabled
                setHapticEnabled(enabled)
                InputResult.toggled(enabled, if (enabled) SoundType.TOGGLE else SoundType.SILENT)
            }
            QuickSettingsItem.SwapAB -> {
                val enabled = !snapshot.swapAB
                setSwapAB(enabled)
                InputResult.toggled(enabled)
            }
            QuickSettingsItem.SwapXY -> {
                val enabled = !snapshot.swapXY
                setSwapXY(enabled)
                InputResult.toggled(enabled)
            }
            QuickSettingsItem.SwapStartSelect -> {
                val enabled = !snapshot.swapStartSelect
                setSwapStartSelect(enabled)
                InputResult.toggled(enabled)
            }
            QuickSettingsItem.SwapDisplays -> {
                swapDisplays()
                InputResult.handled(SoundType.TOGGLE)
            }
            QuickSettingsItem.DeviceAccess -> {
                if (onOpenDeviceAccess == null) return InputResult.handled(SoundType.BOUNDARY)
                onOpenDeviceAccess()
                InputResult.HANDLED
            }
            QuickSettingsItem.RootAccess -> {
                requestRootAccess()
                InputResult.HANDLED
            }
            QuickSettingsItem.Profile -> {
                openProfileChooser()
                InputResult.handled(SoundType.OPEN_MODAL)
            }
            QuickSettingsItem.AutoTuning -> {
                val enabled = snapshot.tuning?.autoOn != true
                setAuto(enabled)
                InputResult.toggled(enabled)
            }
            else -> InputResult.handled(SoundType.SILENT)
        }
    }

    private fun openRoute(onOpenRoute: ((String) -> Unit)?, route: String): InputResult {
        if (onOpenRoute == null) return InputResult.handled(SoundType.BOUNDARY)
        onOpenRoute(route)
        return InputResult.HANDLED
    }

    /**
     * [onOpenRoute] opens an Argosy screen by route; null where the panel cannot open one, which
     * leaves those rows disabled. On the rail, Up and Down step pages and Left or Confirm return
     * to the rows.
     */
    fun createInputHandler(
        onDismiss: () -> Unit,
        onOpenDeviceAccess: (() -> Unit)?,
        onOpenRoute: ((String) -> Unit)?
    ): InputHandler = object : InputHandler {
        override fun onUp(): InputResult = when {
            _railFocused.value -> stepRail(-1)
            overlayPageShown -> overlayPage.onUp()
            else -> moveFocus(-1)
        }

        override fun onDown(): InputResult = when {
            _railFocused.value -> stepRail(1)
            overlayPageShown -> overlayPage.onDown()
            else -> moveFocus(1)
        }

        override fun onLeft(): InputResult = when {
            _railFocused.value && railOnStart -> InputResult.handled(SoundType.BOUNDARY)
            _railFocused.value -> leaveRail()
            overlayPageShown -> overlayPage.onLeft()
            else -> rowHorizontal(-1)
        }

        override fun onRight(): InputResult = when {
            _railFocused.value && railOnStart -> leaveRail()
            _railFocused.value -> InputResult.handled(SoundType.BOUNDARY)
            overlayPageShown -> overlayPage.onRight()
            else -> rowHorizontal(1)
        }

        override fun onPrevSection(): InputResult = cyclePage(-1)

        override fun onNextSection(): InputResult = cyclePage(1)

        override fun onConfirm(): InputResult =
            if (_railFocused.value) leaveRail() else confirm(onDismiss, onOpenDeviceAccess, onOpenRoute)

        override fun onSecondaryAction(): InputResult = saveFromPage()

        override fun onBack(): InputResult {
            if (overlayPageShown) return closeOverlayPage()
            onDismiss()
            return InputResult.handled(SoundType.CLOSE_MODAL)
        }

        override fun onRightStickClick(): InputResult {
            onDismiss()
            return InputResult.handled(SoundType.CLOSE_MODAL)
        }
    }
}
