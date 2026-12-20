package com.nendo.argosy.ui.screens.settings.delegates

import com.nendo.argosy.data.cache.GradientPreset
import com.nendo.argosy.data.preferences.GripReserveMode
import com.nendo.argosy.data.preferences.RecentNewGamesLimit
import com.nendo.argosy.domain.model.GripAutoControllers
import com.nendo.argosy.data.preferences.BackdropEdgeStyle
import com.nendo.argosy.data.preferences.BackdropMotion
import com.nendo.argosy.data.preferences.BackdropPreset
import com.nendo.argosy.data.preferences.BackdropVertexIcon
import com.nendo.argosy.data.preferences.SurfaceMaterial
import com.nendo.argosy.data.preferences.clampSurfaceMaterialStrength
import com.nendo.argosy.ui.theme.AccentHue
import com.nendo.argosy.ui.theme.GRIP_RESERVE_MAX_PERCENT
import com.nendo.argosy.ui.theme.GRIP_RESERVE_MIN_PERCENT
import com.nendo.argosy.ui.theme.backdrop.BackdropConfig
import com.nendo.argosy.ui.theme.backdrop.withPreset
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import java.security.SecureRandom
import com.nendo.argosy.data.preferences.BoxArtBorderStyle
import com.nendo.argosy.data.preferences.BoxArtBorderThickness
import com.nendo.argosy.data.preferences.BoxArtCornerRadius
import com.nendo.argosy.data.preferences.BoxArtGlowStrength
import com.nendo.argosy.data.preferences.BoxArtShape
import com.nendo.argosy.data.preferences.NewBadgePlacement
import com.nendo.argosy.data.preferences.VideoWallpaperDim
import com.nendo.argosy.data.preferences.VideoWallpaperStyle
import com.nendo.argosy.data.preferences.BoxArtInnerEffect
import com.nendo.argosy.data.preferences.GlassBorderTint
import com.nendo.argosy.data.preferences.BoxArtInnerEffectThickness
import com.nendo.argosy.data.preferences.BoxArtOuterEffect
import com.nendo.argosy.data.preferences.BoxArtOuterEffectThickness
import com.nendo.argosy.data.preferences.FontSlot
import com.nendo.argosy.data.preferences.GridDensity
import com.nendo.argosy.data.preferences.HomeBackgroundMode
import com.nendo.argosy.data.preferences.GlowColorMode
import com.nendo.argosy.data.preferences.PlatformIndicatorContent
import com.nendo.argosy.data.preferences.PlatformIndicatorStyle
import com.nendo.argosy.data.preferences.SystemIconPadding
import com.nendo.argosy.data.preferences.SystemIconPosition
import com.nendo.argosy.data.preferences.NoticeCorner
import com.nendo.argosy.data.preferences.FilePickerMode
import com.nendo.argosy.data.preferences.LockScreenStyle
import com.nendo.argosy.data.preferences.ScreenOrientationMode
import com.nendo.argosy.data.preferences.ThemeMode
import com.nendo.argosy.data.preferences.UiScaleStep
import com.nendo.argosy.data.preferences.AmbientLedColorMode
import com.nendo.argosy.data.preferences.AppPreferencesRepository
import com.nendo.argosy.data.preferences.BuiltinEmulatorPreferencesRepository
import com.nendo.argosy.data.preferences.ControlsPreferencesRepository
import com.nendo.argosy.data.preferences.DisplayPreferencesRepository
import com.nendo.argosy.hardware.LEDController
import com.nendo.argosy.hardware.LedBrightnessSteps
import com.nendo.argosy.hardware.ScreenCaptureManager
import com.nendo.argosy.data.local.entity.GameListItem
import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.data.repository.HomeLayoutWriter
import com.nendo.argosy.data.preferences.EmulatorDisplayTarget
import com.nendo.argosy.ui.screens.settings.DisplayState
import com.nendo.argosy.ui.screens.settings.LaunchTargetScreens
import com.nendo.argosy.ui.screens.settings.SettingsPreviewGame
import com.nendo.argosy.ui.screens.settings.toSettingsPreviewGame
import com.nendo.argosy.util.HomeAppAvailability
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

class DisplaySettingsDelegate @Inject constructor(
    private val displayPreferences: DisplayPreferencesRepository,
    private val controlsPreferences: ControlsPreferencesRepository,
    private val appPreferences: AppPreferencesRepository,
    private val builtinEmulatorPreferences: BuiltinEmulatorPreferencesRepository,
    private val gameRepository: GameRepository,
    private val ledController: LEDController,
    private val screenCaptureManager: ScreenCaptureManager,
    private val homeLayoutWriter: HomeLayoutWriter,
    private val homeAppAvailability: HomeAppAvailability
) {
    private val _state = MutableStateFlow(DisplayState())
    val state: StateFlow<DisplayState> = _state.asStateFlow()

    private val _openBackgroundPickerEvent = MutableSharedFlow<Unit>()
    val openBackgroundPickerEvent: SharedFlow<Unit> = _openBackgroundPickerEvent.asSharedFlow()

    private val _previewGame = MutableStateFlow<SettingsPreviewGame?>(null)
    val previewGame: StateFlow<SettingsPreviewGame?> = _previewGame.asStateFlow()

    private val colorCount = AccentHue.SWATCHES.size
    private var _colorFocusIndex = 0
    val colorFocusIndex: Int get() = _colorFocusIndex

    fun loadPreviewGame(scope: CoroutineScope) {
        scope.launch {
            val first = gameRepository.getFirstGameWithCover()
            _previewGame.value = first?.let { listOf(it).toPreviewGames().firstOrNull() }
        }
    }

    suspend fun loadPreviewGames(platformSlugs: Set<String>? = null): List<SettingsPreviewGame> {
        if (platformSlugs != null && platformSlugs.isNotEmpty()) {
            val filtered = gameRepository.getRecentlyPlayedOnPlatforms(platformSlugs.toList(), 10)
            if (filtered.isNotEmpty()) return filtered.toPreviewGames()
        }
        return gameRepository.getRecentlyPlayedWithCovers(10).toPreviewGames()
    }

    private suspend fun List<GameListItem>.toPreviewGames(): List<SettingsPreviewGame> {
        val art = gameRepository.getArt(map { it.id })
        return map { it.toSettingsPreviewGame(art[it.id]?.coverPath) }
    }

    suspend fun getFirstCachedScreenshot(gameId: Long): String? {
        val validPaths = gameRepository.getScreenshots(gameId)
            .mapNotNull { row -> row.cachedPath?.takeIf { it.startsWith("/") && java.io.File(it).exists() } }
        return validPaths.getOrNull(1) ?: validPaths.firstOrNull()
    }

    suspend fun getScreenshotUrls(gameId: Long): List<String> =
        gameRepository.getScreenshots(gameId).map { it.sourceUrl }

    fun updateState(newState: DisplayState) {
        _state.value = newState
    }

    fun setGamesLaunchTarget(scope: CoroutineScope, target: EmulatorDisplayTarget) {
        _state.update { it.copy(gamesLaunchTarget = target) }
        scope.launch { displayPreferences.setGamesDisplayTarget(target) }
    }

    fun setAppsLaunchTarget(scope: CoroutineScope, target: EmulatorDisplayTarget) {
        _state.update { it.copy(appsLaunchTarget = target) }
        scope.launch { displayPreferences.setAppsDisplayTarget(target) }
    }

    fun setLaunchTargetSummary(screens: LaunchTargetScreens, setCount: Int) {
        _state.update { it.copy(launchTargetScreens = screens, launchTargetSetCount = setCount) }
    }

    fun setNavigationMenu(choices: com.nendo.argosy.ui.screens.settings.NavigationMenuChoices) {
        _state.update { it.copy(navigationMenu = choices) }
    }

    fun setDockPin(pin: com.nendo.argosy.domain.model.DockPin) {
        _state.update { it.copy(dockPin = pin) }
    }

    fun setThemeMode(scope: CoroutineScope, mode: ThemeMode) {
        scope.launch {
            displayPreferences.setThemeMode(mode)
            _state.update { it.copy(themeMode = mode) }
        }
    }

    fun setPrimaryColor(scope: CoroutineScope, color: Int?) {
        scope.launch {
            displayPreferences.setPrimaryColor(color)
            _state.update { it.copy(primaryColor = color) }
        }
    }

    fun moveColorFocus(delta: Int): Int {
        _colorFocusIndex = (_colorFocusIndex + delta).coerceIn(0, colorCount - 1)
        return _colorFocusIndex
    }

    fun selectFocusedColor(scope: CoroutineScope) {
        val color = AccentHue.SWATCHES.getOrNull(_colorFocusIndex)
        setPrimaryColor(scope, color)
    }

    fun adjustHue(scope: CoroutineScope, delta: Float) {
        setPrimaryColor(scope, AccentHue.shifted(_state.value.primaryColor, delta))
    }

    fun resetToDefaultColor(scope: CoroutineScope) {
        setPrimaryColor(scope, null)
    }

    fun setSurfaceTintBleed(scope: CoroutineScope, bleed: Int) {
        val clamped = bleed.coerceIn(0, 100)
        scope.launch {
            displayPreferences.setSurfaceTintBleed(clamped)
            _state.update { it.copy(surfaceTintBleed = clamped) }
        }
    }

    fun adjustSurfaceTintBleed(scope: CoroutineScope, delta: Int) {
        val current = _state.value.surfaceTintBleed
        val newValue = (current + delta).coerceIn(0, 100)
        if (newValue != current) {
            setSurfaceTintBleed(scope, newValue)
        }
    }

    fun cycleSurfaceTintBleed(scope: CoroutineScope) {
        val next = (_state.value.surfaceTintBleed + 10) % 110
        setSurfaceTintBleed(scope, next)
    }

    fun setSurfaceMaterial(scope: CoroutineScope, material: SurfaceMaterial) {
        scope.launch {
            displayPreferences.setSurfaceMaterial(material)
            _state.update { it.copy(surfaceMaterial = material) }
        }
    }

    fun setSurfaceMaterialStrength(scope: CoroutineScope, strength: Int) {
        val clamped = clampSurfaceMaterialStrength(strength)
        scope.launch {
            displayPreferences.setSurfaceMaterialStrength(clamped)
            _state.update { it.copy(surfaceMaterialStrength = clamped) }
        }
    }

    fun adjustSurfaceMaterialStrength(scope: CoroutineScope, delta: Int) {
        val current = _state.value.surfaceMaterialStrength
        val newValue = clampSurfaceMaterialStrength(current + delta)
        if (newValue != current) setSurfaceMaterialStrength(scope, newValue)
    }

    private fun updateBackdrop(scope: CoroutineScope, write: suspend () -> Unit, transform: (BackdropConfig) -> BackdropConfig) {
        scope.launch {
            write()
            _state.update { it.copy(surfaceBackdrop = transform(it.surfaceBackdrop)) }
        }
    }

    fun setBackdropEnabled(scope: CoroutineScope, enabled: Boolean) =
        updateBackdrop(scope, { displayPreferences.setBackdropEnabled(enabled) }) { it.copy(enabled = enabled) }

    fun setBackdropPreset(scope: CoroutineScope, preset: BackdropPreset) {
        val next = _state.value.surfaceBackdrop.withPreset(preset)
        updateBackdrop(scope, { displayPreferences.setBackdropPreset(preset, next.edgeStyle, next.vertexIcons) }) {
            it.withPreset(preset)
        }
    }

    fun cycleBackdropPreset(scope: CoroutineScope, direction: Int = 1) =
        setBackdropPreset(scope, cycleEnum(_state.value.surfaceBackdrop.preset, direction))

    fun setBackdropCellSize(scope: CoroutineScope, sizeDp: Int) {
        val clamped = sizeDp.coerceIn(CELL_SIZE_MIN, CELL_SIZE_MAX)
        updateBackdrop(scope, { displayPreferences.setBackdropCellSize(clamped) }) { it.copy(cellSize = clamped) }
    }

    fun adjustBackdropCellSize(scope: CoroutineScope, delta: Int) {
        val current = _state.value.surfaceBackdrop.cellSize
        val newValue = (current + delta).coerceIn(CELL_SIZE_MIN, CELL_SIZE_MAX)
        if (newValue != current) setBackdropCellSize(scope, newValue)
    }

    fun cycleBackdropCellSize(scope: CoroutineScope) {
        val current = _state.value.surfaceBackdrop.cellSize
        setBackdropCellSize(scope, if (current >= CELL_SIZE_MAX) CELL_SIZE_MIN else current + CELL_SIZE_STEP)
    }

    fun setBackdropScatter(scope: CoroutineScope, scatter: Int) {
        val clamped = scatter.coerceIn(0, 200)
        updateBackdrop(scope, { displayPreferences.setBackdropScatter(clamped) }) { it.copy(scatter = clamped) }
    }

    fun adjustBackdropScatter(scope: CoroutineScope, delta: Int) {
        val current = _state.value.surfaceBackdrop.scatter
        val newValue = (current + delta).coerceIn(0, 200)
        if (newValue != current) setBackdropScatter(scope, newValue)
    }

    fun cycleBackdropScatter(scope: CoroutineScope) {
        val current = _state.value.surfaceBackdrop.scatter
        setBackdropScatter(scope, if (current >= 200) 0 else current + 10)
    }

    fun setBackdropScaleJitter(scope: CoroutineScope, jitter: Int) {
        val clamped = jitter.coerceIn(0, 200)
        updateBackdrop(scope, { displayPreferences.setBackdropScaleJitter(clamped) }) { it.copy(scaleJitter = clamped) }
    }

    fun adjustBackdropScaleJitter(scope: CoroutineScope, delta: Int) {
        val current = _state.value.surfaceBackdrop.scaleJitter
        val newValue = (current + delta).coerceIn(0, 200)
        if (newValue != current) setBackdropScaleJitter(scope, newValue)
    }

    fun cycleBackdropScaleJitter(scope: CoroutineScope) {
        val current = _state.value.surfaceBackdrop.scaleJitter
        setBackdropScaleJitter(scope, if (current >= 200) 0 else current + 10)
    }

    fun setBackdropStrength(scope: CoroutineScope, strength: Int) {
        val clamped = strength.coerceIn(10, 100)
        updateBackdrop(scope, { displayPreferences.setBackdropStrength(clamped) }) { it.copy(strength = clamped) }
    }

    fun adjustBackdropStrength(scope: CoroutineScope, delta: Int) {
        val current = _state.value.surfaceBackdrop.strength
        val newValue = (current + delta).coerceIn(10, 100)
        if (newValue != current) setBackdropStrength(scope, newValue)
    }

    fun cycleBackdropStrength(scope: CoroutineScope) {
        val current = _state.value.surfaceBackdrop.strength
        setBackdropStrength(scope, if (current >= 100) 10 else current + 10)
    }

    fun setBackdropEdgeStyle(scope: CoroutineScope, style: BackdropEdgeStyle) =
        updateBackdrop(scope, { displayPreferences.setBackdropEdgeStyle(style) }) { it.copy(edgeStyle = style) }

    fun cycleBackdropEdgeStyle(scope: CoroutineScope, direction: Int = 1) =
        setBackdropEdgeStyle(scope, cycleEnum(_state.value.surfaceBackdrop.edgeStyle, direction))

    fun setBackdropVertexIcons(scope: CoroutineScope, icons: BackdropVertexIcon) =
        updateBackdrop(scope, { displayPreferences.setBackdropVertexIcons(icons) }) { it.copy(vertexIcons = icons) }

    fun setBackdropMotion(scope: CoroutineScope, motion: BackdropMotion) =
        updateBackdrop(scope, { displayPreferences.setBackdropMotion(motion) }) { it.copy(motion = motion) }

    fun setBackdropMotionSpeed(scope: CoroutineScope, speed: Int) {
        val clamped = speed.coerceIn(MOTION_SPEED_MIN, MOTION_SPEED_MAX)
        updateBackdrop(scope, { displayPreferences.setBackdropMotionSpeed(clamped) }) { it.copy(motionSpeed = clamped) }
    }

    fun adjustBackdropMotionSpeed(scope: CoroutineScope, delta: Int) {
        val current = _state.value.surfaceBackdrop.motionSpeed
        val newValue = (current + delta).coerceIn(MOTION_SPEED_MIN, MOTION_SPEED_MAX)
        if (newValue != current) setBackdropMotionSpeed(scope, newValue)
    }

    fun cycleBackdropMotionSpeed(scope: CoroutineScope) {
        val current = _state.value.surfaceBackdrop.motionSpeed
        setBackdropMotionSpeed(
            scope,
            if (current >= MOTION_SPEED_MAX) MOTION_SPEED_MIN else current + MOTION_SPEED_STEP
        )
    }

    fun setBackdropDriftAngle(scope: CoroutineScope, angle: Float) {
        val wrapped = angle.mod(360f)
        updateBackdrop(scope, { displayPreferences.setBackdropDriftAngle(wrapped) }) { it.copy(driftAngle = wrapped) }
    }

    fun adjustBackdropDriftAngle(scope: CoroutineScope, deltaDegrees: Float) =
        setBackdropDriftAngle(scope, _state.value.surfaceBackdrop.driftAngle + deltaDegrees)

    fun reshuffleBackdropSeed(scope: CoroutineScope) {
        val seed = SecureRandom().nextLong()
        updateBackdrop(scope, { displayPreferences.setBackdropSeed(seed) }) { it.copy(seed = seed) }
    }

    private fun fontScaleOf(slot: FontSlot): Int = when (slot) {
        FontSlot.DISPLAY -> _state.value.displayFontScale
        FontSlot.BODY -> _state.value.bodyFontScale
    }

    fun setFontScale(scope: CoroutineScope, slot: FontSlot, scale: Int) {
        val clamped = scale.coerceIn(50, 150)
        scope.launch {
            displayPreferences.setFontScale(slot, clamped)
            _state.update {
                when (slot) {
                    FontSlot.DISPLAY -> it.copy(displayFontScale = clamped)
                    FontSlot.BODY -> it.copy(bodyFontScale = clamped)
                }
            }
        }
    }

    fun adjustFontScale(scope: CoroutineScope, slot: FontSlot, delta: Int) {
        val current = fontScaleOf(slot)
        val newValue = (current + delta).coerceIn(50, 150)
        if (newValue != current) {
            setFontScale(scope, slot, newValue)
        }
    }

    fun cycleFontScale(scope: CoroutineScope, slot: FontSlot) {
        val next = (fontScaleOf(slot) - 50 + 5).mod(105) + 50
        setFontScale(scope, slot, next)
    }

    fun setGridDensity(scope: CoroutineScope, density: GridDensity) {
        scope.launch {
            displayPreferences.setGridDensity(density)
            _state.update { it.copy(gridDensity = density) }
        }
    }

    fun setLibraryLayout(scope: CoroutineScope, layout: com.nendo.argosy.data.preferences.LibraryLayout) {
        scope.launch {
            displayPreferences.setLibraryLayout(layout)
            _state.update { it.copy(libraryLayout = layout) }
        }
    }

    fun setLibraryBoxArt3d(scope: CoroutineScope, enabled: Boolean) {
        scope.launch {
            displayPreferences.setLibraryBoxArt3d(enabled)
            _state.update { it.copy(libraryBoxArt3d = enabled) }
        }
    }

    fun setUiScaleStep(scope: CoroutineScope, step: UiScaleStep) {
        _state.update { it.copy(uiScaleStep = step) }
        scope.launch { displayPreferences.setUiScaleStep(step) }
    }

    fun cycleUiScaleStep(scope: CoroutineScope, direction: Int) {
        val steps = UiScaleStep.entries
        val next = steps[(steps.indexOf(_state.value.uiScaleStep) + direction).mod(steps.size)]
        setUiScaleStep(scope, next)
    }

    fun setReduceAnimations(scope: CoroutineScope, enabled: Boolean) {
        scope.launch {
            displayPreferences.setReduceAnimations(enabled)
            _state.update { it.copy(reduceAnimations = enabled) }
        }
    }

    fun setGripReserveMode(scope: CoroutineScope, mode: GripReserveMode) {
        scope.launch {
            displayPreferences.setGripReserveMode(mode)
            _state.update { it.copy(gripReserveMode = mode) }
        }
    }

    fun setGripReservePercent(scope: CoroutineScope, percent: Int) {
        val newValue = percent.coerceIn(GRIP_RESERVE_MIN_PERCENT, GRIP_RESERVE_MAX_PERCENT)
        scope.launch {
            displayPreferences.setGripReservePercent(newValue)
            _state.update { it.copy(gripReservePercent = newValue) }
        }
    }

    fun adjustGripReservePercent(scope: CoroutineScope, delta: Int) {
        val current = _state.value.gripReservePercent
        val newValue = (current + delta).coerceIn(GRIP_RESERVE_MIN_PERCENT, GRIP_RESERVE_MAX_PERCENT)
        if (newValue != current) {
            setGripReservePercent(scope, newValue)
        }
    }

    fun adjustHomeArtBlur(scope: CoroutineScope, delta: Int) {
        val current = _state.value.homeArtBlur
        val newValue = (current + delta).coerceIn(0, 100)
        if (newValue != current) {
            scope.launch {
                displayPreferences.setHomeArtBlur(newValue)
                _state.update { it.copy(homeArtBlur = newValue) }
            }
        }
    }

    fun adjustBackgroundSaturation(scope: CoroutineScope, delta: Int) {
        val current = _state.value.backgroundSaturation
        val newValue = (current + delta).coerceIn(0, 100)
        if (newValue != current) {
            scope.launch {
                displayPreferences.setBackgroundSaturation(newValue)
                _state.update { it.copy(backgroundSaturation = newValue) }
            }
        }
    }

    fun adjustBackgroundOpacity(scope: CoroutineScope, delta: Int) {
        val current = _state.value.backgroundOpacity
        val newValue = (current + delta).coerceIn(0, 100)
        if (newValue != current) {
            scope.launch {
                displayPreferences.setBackgroundOpacity(newValue)
                _state.update { it.copy(backgroundOpacity = newValue) }
            }
        }
    }

    fun setUseGameBackground(scope: CoroutineScope, use: Boolean) {
        scope.launch {
            displayPreferences.setUseGameBackground(use)
            _state.update { it.copy(useGameBackground = use) }
        }
    }

    fun setHomeBackgroundMode(scope: CoroutineScope, mode: HomeBackgroundMode) {
        scope.launch {
            displayPreferences.setHomeBackgroundMode(mode)
            _state.update { it.copy(homeBackgroundMode = mode) }
        }
    }

    fun setHomeLayout(scope: CoroutineScope, settings: com.nendo.argosy.domain.model.HomeLayoutSettings) {
        val previous = _state.value.homeLayout.customGrid
        val settled = homeLayoutWriter.settle(previous, settings)
        _state.update { it.copy(homeLayout = settled) }
        scope.launch { homeLayoutWriter.write(previous, settled) }
    }

    fun setPresentationStyle(scope: CoroutineScope, style: com.nendo.argosy.domain.model.PresentationStyle) {
        _state.update { it.copy(presentationStyle = style) }
        scope.launch { displayPreferences.setPresentationStyle(style) }
    }

    fun adjustPresentationBackgroundBlur(scope: CoroutineScope, delta: Int) {
        val current = _state.value.presentationBackgroundBlur
        val newValue = (current + delta).coerceIn(0, 100)
        if (newValue != current) {
            scope.launch {
                displayPreferences.setPresentationBackgroundBlur(newValue)
                _state.update { it.copy(presentationBackgroundBlur = newValue) }
            }
        }
    }

    fun setHideSystemNavigationBar(scope: CoroutineScope, hide: Boolean) {
        scope.launch {
            displayPreferences.setHideSystemNavigationBar(hide)
            _state.update { it.copy(hideSystemNavigationBar = hide) }
        }
    }

    fun setHideSystemStatusBar(scope: CoroutineScope, hide: Boolean) {
        scope.launch {
            displayPreferences.setHideSystemStatusBar(hide)
            _state.update { it.copy(hideSystemStatusBar = hide) }
        }
    }

    fun setScreenOrientation(scope: CoroutineScope, mode: ScreenOrientationMode) {
        _state.update { it.copy(screenOrientation = mode) }
        scope.launch { displayPreferences.setScreenOrientation(mode) }
    }

    fun cycleScreenOrientation(scope: CoroutineScope, direction: Int) {
        val modes = ScreenOrientationMode.entries
        val next = modes[(modes.indexOf(_state.value.screenOrientation) + direction).mod(modes.size)]
        setScreenOrientation(scope, next)
    }

    fun setFilePicker(scope: CoroutineScope, mode: FilePickerMode) {
        _state.update { it.copy(filePicker = mode) }
        scope.launch { displayPreferences.setFilePicker(mode) }
    }

    fun cycleFilePicker(scope: CoroutineScope, direction: Int) {
        val modes = FilePickerMode.entries
        val next = modes[(modes.indexOf(_state.value.filePicker) + direction).mod(modes.size)]
        setFilePicker(scope, next)
    }

    fun setQuickPanelInEmulators(scope: CoroutineScope, enabled: Boolean, serviceEnabled: Boolean) {
        scope.launch {
            controlsPreferences.setQuickPanelInEmulators(enabled)
            _state.update {
                it.copy(
                    quickPanelInEmulators = enabled,
                    showAccessibilityPrompt = enabled && !serviceEnabled
                )
            }
        }
    }

    fun dismissAccessibilityPrompt() {
        _state.update { it.copy(showAccessibilityPrompt = false) }
    }

    fun setLockScreenArt(scope: CoroutineScope, enabled: Boolean) {
        scope.launch {
            displayPreferences.setLockScreenArt(enabled)
            _state.update { it.copy(lockScreen = it.lockScreen.copy(showsArt = enabled)) }
        }
    }

    fun setLockScreenStyle(scope: CoroutineScope, style: LockScreenStyle) {
        _state.update { it.copy(lockScreen = it.lockScreen.copy(style = style)) }
        scope.launch { displayPreferences.setLockScreenStyle(style) }
    }

    fun cycleLockScreenStyle(scope: CoroutineScope, direction: Int) {
        val styles = LockScreenStyle.entries
        val next = styles[(styles.indexOf(_state.value.lockScreen.style) + direction).mod(styles.size)]
        setLockScreenStyle(scope, next)
    }

    fun setLidSleepEnabled(scope: CoroutineScope, enabled: Boolean) {
        scope.launch {
            displayPreferences.setLidSleepEnabled(enabled)
            _state.update { it.copy(lidSleepEnabled = enabled) }
        }
    }

    fun setPreLaunchRecaps(scope: CoroutineScope, enabled: Boolean) {
        scope.launch {
            appPreferences.setPreLaunchRecapsEnabled(enabled)
            _state.update { it.copy(preLaunchRecaps = enabled) }
        }
    }

    fun setMonthlyRecap(scope: CoroutineScope, enabled: Boolean) {
        scope.launch {
            appPreferences.setMonthlyRecapEnabled(enabled)
            _state.update { it.copy(monthlyRecap = enabled) }
        }
    }

    fun setNotificationsEnabled(scope: CoroutineScope, enabled: Boolean) {
        scope.launch {
            appPreferences.setNotificationsEnabled(enabled)
            _state.update { it.copy(notificationsEnabled = enabled) }
        }
    }

    fun setNotifyDownloadsFinished(scope: CoroutineScope, enabled: Boolean) {
        scope.launch {
            appPreferences.setNotifyDownloadsFinished(enabled)
            _state.update { it.copy(notifyDownloadsFinished = enabled) }
        }
    }

    fun setNotifyBattery(scope: CoroutineScope, enabled: Boolean) {
        scope.launch {
            appPreferences.setNotifyBattery(enabled)
            _state.update { it.copy(notifyBattery = enabled) }
        }
    }

    fun setNotifyCharging(scope: CoroutineScope, enabled: Boolean) {
        scope.launch {
            appPreferences.setNotifyCharging(enabled)
            _state.update { it.copy(notifyCharging = enabled) }
        }
    }

    fun setNotifyControllers(scope: CoroutineScope, enabled: Boolean) {
        scope.launch {
            appPreferences.setNotifyControllers(enabled)
            _state.update { it.copy(notifyControllers = enabled) }
        }
    }

    fun setNoticeCorner(scope: CoroutineScope, corner: NoticeCorner) {
        _state.update { it.copy(noticeCorner = corner) }
        scope.launch { appPreferences.setNoticeCorner(corner) }
    }

    fun cycleNoticeCorner(scope: CoroutineScope, direction: Int) {
        val corners = NoticeCorner.entries
        val next = corners[(corners.indexOf(_state.value.noticeCorner) + direction).mod(corners.size)]
        setNoticeCorner(scope, next)
    }

    fun setHomeAppAvailable(scope: CoroutineScope, available: Boolean) {
        scope.launch {
            val applied = homeAppAvailability.setAvailable(available)
            _state.update { it.copy(homeAppAvailable = applied) }
        }
    }

    suspend fun isDefaultHome(): Boolean = homeAppAvailability.isDefaultHome()

    fun refreshDefaultHome(scope: CoroutineScope) {
        scope.launch {
            val isDefaultHome = homeAppAvailability.isDefaultHome()
            _state.update { it.copy(isDefaultHome = isDefaultHome) }
        }
    }

    fun setIconPack(scope: CoroutineScope, packageName: String?) {
        scope.launch {
            displayPreferences.setIconPack(packageName)
            _state.update { it.copy(iconPack = packageName) }
        }
    }

    fun cycleIconPack(scope: CoroutineScope, direction: Int) {
        val state = _state.value
        val options = state.iconPackOptions
        setIconPack(scope, options[(state.selectedIconPackIndex + direction).mod(options.size)])
    }

    fun showGripControllerModal() {
        _state.update { it.copy(showGripControllerModal = true) }
    }

    fun hideGripControllerModal() {
        _state.update { it.copy(showGripControllerModal = false) }
    }

    fun addGripAutoController(scope: CoroutineScope, controllerId: String, controllerName: String) {
        updateGripAutoControllers(scope) { it.with(controllerId, controllerName) }
    }

    fun removeGripAutoController(scope: CoroutineScope, controllerId: String) {
        updateGripAutoControllers(scope) { it.without(controllerId) }
    }

    private fun updateGripAutoControllers(
        scope: CoroutineScope,
        transform: (GripAutoControllers) -> GripAutoControllers
    ) {
        scope.launch {
            val updated = transform(_state.value.gripAutoControllers)
            displayPreferences.setGripAutoControllers(updated)
            _state.update { it.copy(gripAutoControllers = updated) }
        }
    }

    fun setCustomBackgroundPath(scope: CoroutineScope, path: String?) {
        scope.launch {
            displayPreferences.setCustomBackgroundPath(path)
            _state.update { it.copy(customBackgroundPath = path) }
        }
    }

    fun openBackgroundPicker(scope: CoroutineScope) {
        scope.launch {
            _openBackgroundPickerEvent.emit(Unit)
        }
    }

    fun setBoxArtShape(scope: CoroutineScope, next: BoxArtShape) {
        scope.launch {
            displayPreferences.setBoxArtShape(next)
            _state.update { it.copy(boxArtShape = next) }
        }
    }

    fun cycleBoxArtCornerRadius(scope: CoroutineScope, direction: Int = 1) {
        val next = cycleEnum(_state.value.boxArtCornerRadius, direction)
        scope.launch {
            displayPreferences.setBoxArtCornerRadius(next)
            _state.update { it.copy(boxArtCornerRadius = next) }
        }
    }

    fun setBoxArtBorderThickness(scope: CoroutineScope, next: BoxArtBorderThickness) {
        scope.launch {
            displayPreferences.setBoxArtBorderThickness(next)
            _state.update { it.copy(boxArtBorderThickness = next) }
        }
    }

    fun setBoxArtBorderStyle(scope: CoroutineScope, next: BoxArtBorderStyle) {
        scope.launch {
            displayPreferences.setBoxArtBorderStyle(next)
            _state.update { it.copy(boxArtBorderStyle = next) }
        }
    }

    fun cycleGlassBorderTint(scope: CoroutineScope, direction: Int = 1) {
        val next = cycleEnum(_state.value.glassBorderTint, direction)
        scope.launch {
            displayPreferences.setGlassBorderTint(next)
            _state.update { it.copy(glassBorderTint = next) }
        }
    }

    fun cycleBoxArtGlowStrength(scope: CoroutineScope, direction: Int = 1) {
        val next = cycleEnum(_state.value.boxArtGlowStrength, direction)
        scope.launch {
            displayPreferences.setBoxArtGlowStrength(next)
            _state.update { it.copy(boxArtGlowStrength = next) }
        }
    }

    fun setBoxArtOuterEffect(scope: CoroutineScope, next: BoxArtOuterEffect) {
        scope.launch {
            displayPreferences.setBoxArtOuterEffect(next)
            _state.update { it.copy(boxArtOuterEffect = next) }
        }
    }

    fun setBoxArtOuterEffectThickness(scope: CoroutineScope, next: BoxArtOuterEffectThickness) {
        scope.launch {
            displayPreferences.setBoxArtOuterEffectThickness(next)
            _state.update { it.copy(boxArtOuterEffectThickness = next) }
        }
    }

    fun setGlowColorMode(scope: CoroutineScope, next: GlowColorMode) {
        scope.launch {
            displayPreferences.setGlowColorMode(next)
            _state.update { it.copy(glowColorMode = next) }
        }
    }

    fun cycleSystemIconPosition(scope: CoroutineScope, direction: Int = 1) {
        val corners = SystemIconPosition.CORNERS
        val current = _state.value.systemIconPosition
        val idx = corners.indexOf(current).coerceAtLeast(0)
        val next = corners[(idx + direction).mod(corners.size)]
        scope.launch {
            displayPreferences.setSystemIconPosition(next)
            _state.update { it.copy(systemIconPosition = next) }
        }
    }

    fun setSystemIconPadding(scope: CoroutineScope, next: SystemIconPadding) {
        scope.launch {
            displayPreferences.setSystemIconPadding(next)
            _state.update { it.copy(systemIconPadding = next) }
        }
    }

    fun setPlatformIndicatorStyle(scope: CoroutineScope, next: PlatformIndicatorStyle) {
        scope.launch {
            displayPreferences.setPlatformIndicatorStyle(next)
            _state.update { it.copy(platformIndicatorStyle = next) }
        }
    }

    fun setPlatformIndicatorContent(scope: CoroutineScope, next: PlatformIndicatorContent) {
        scope.launch {
            displayPreferences.setPlatformIndicatorContent(next)
            _state.update { it.copy(platformIndicatorContent = next) }
        }
    }

    fun cycleBoxArtInnerEffect(scope: CoroutineScope, direction: Int = 1) {
        val next = cycleEnum(_state.value.boxArtInnerEffect, direction)
        scope.launch {
            displayPreferences.setBoxArtInnerEffect(next)
            _state.update { it.copy(boxArtInnerEffect = next) }
        }
    }

    fun setBoxArtInnerEffectThickness(scope: CoroutineScope, next: BoxArtInnerEffectThickness) {
        scope.launch {
            displayPreferences.setBoxArtInnerEffectThickness(next)
            _state.update { it.copy(boxArtInnerEffectThickness = next) }
        }
    }

    fun setLibraryDefaultSortIndex(scope: CoroutineScope, index: Int) {
        val option = com.nendo.argosy.data.model.SortOption.entries
            .getOrElse(index / 2) { com.nendo.argosy.data.model.SortOption.TITLE }
        val descending = index % 2 == 1
        scope.launch {
            displayPreferences.setLibraryDefaultSort(option.name, descending)
            _state.update { it.copy(libraryDefaultSort = option.name, libraryDefaultSortDescending = descending) }
        }
    }

    fun cycleLibraryDefaultSort(scope: CoroutineScope, direction: Int) {
        val entries = com.nendo.argosy.data.model.SortOption.entries
        val current = entries.firstOrNull { it.name == _state.value.libraryDefaultSort }
            ?: com.nendo.argosy.data.model.SortOption.TITLE
        val descending = _state.value.libraryDefaultSortDescending ?: current.defaultDescending
        val total = entries.size * 2
        val next = ((entries.indexOf(current) * 2 + (if (descending) 1 else 0)) + direction).mod(total)
        setLibraryDefaultSortIndex(scope, next)
    }

    fun setSortInstalledFirst(scope: CoroutineScope, enabled: Boolean) {
        scope.launch {
            displayPreferences.setSortInstalledFirst(enabled)
            _state.update { it.copy(sortInstalledFirst = enabled) }
        }
    }

    fun setSortFavoritesFirst(scope: CoroutineScope, enabled: Boolean) {
        scope.launch {
            displayPreferences.setSortFavoritesFirst(enabled)
            _state.update { it.copy(sortFavoritesFirst = enabled) }
        }
    }

    fun setLibraryDefaultSource(scope: CoroutineScope, source: String) {
        scope.launch {
            displayPreferences.setLibraryDefaultSource(source)
            _state.update { it.copy(libraryDefaultSource = source) }
        }
    }

    fun setLibraryDefaultPlatform(scope: CoroutineScope, platformId: Long?) {
        scope.launch {
            displayPreferences.setLibraryDefaultPlatformId(platformId)
            _state.update { it.copy(libraryDefaultPlatformId = platformId) }
        }
    }

    fun cycleLibraryDefaultPlatform(scope: CoroutineScope, direction: Int, tokens: List<Long?>) {
        if (tokens.isEmpty()) return
        val current = tokens.indexOf(_state.value.libraryDefaultPlatformId).coerceAtLeast(0)
        setLibraryDefaultPlatform(scope, tokens[(current + direction).mod(tokens.size)])
    }

    fun toggleLibraryDefaultRegion(scope: CoroutineScope, region: String) {
        val current = _state.value.libraryDefaultRegions
        val updated = if (region in current) current - region else current + region
        _state.update { it.copy(libraryDefaultRegions = updated) }
        scope.launch { displayPreferences.setLibraryDefaultRegions(updated) }
    }

    fun setLibraryDefaultPlayers(
        scope: CoroutineScope,
        bucket: com.nendo.argosy.domain.model.PlayerCountBucket?
    ) {
        scope.launch {
            displayPreferences.setLibraryDefaultPlayers(bucket)
            _state.update { it.copy(libraryDefaultPlayers = bucket) }
        }
    }

    fun cycleLibraryDefaultPlayers(scope: CoroutineScope, direction: Int) {
        val tokens = listOf(null) + com.nendo.argosy.domain.model.PlayerCountBucket.entries
        val current = tokens.indexOf(_state.value.libraryDefaultPlayers).coerceAtLeast(0)
        setLibraryDefaultPlayers(scope, tokens[(current + direction).mod(tokens.size)])
    }

    fun setGradientPreset(scope: CoroutineScope, preset: GradientPreset) {
        _state.update { it.copy(gradientPreset = preset) }
        scope.launch {
            displayPreferences.setGradientPreset(preset)
        }
    }

    fun toggleGradientAdvancedMode(scope: CoroutineScope) {
        val newAdvanced = !_state.value.gradientAdvancedMode
        scope.launch {
            displayPreferences.setGradientAdvancedMode(newAdvanced)
            _state.update { it.copy(gradientAdvancedMode = newAdvanced) }
        }
    }

    fun setVideoWallpaperEnabled(scope: CoroutineScope, enabled: Boolean) {
        scope.launch {
            displayPreferences.setVideoWallpaperEnabled(enabled)
            _state.update { it.copy(videoWallpaperEnabled = enabled) }
        }
    }

    fun cycleVideoWallpaperDelay(scope: CoroutineScope, direction: Int = 1) {
        val next = cycleInList(_state.value.videoWallpaperDelaySeconds, VIDEO_DELAY_SECONDS, direction)
        scope.launch {
            displayPreferences.setVideoWallpaperDelaySeconds(next)
            _state.update { it.copy(videoWallpaperDelaySeconds = next) }
        }
    }

    companion object {
        val VIDEO_DELAY_SECONDS = listOf(0, 1, 3, 5, 10)
        const val MOTION_SPEED_MIN = 25
        const val MOTION_SPEED_MAX = 200
        const val MOTION_SPEED_STEP = 25
        const val CELL_SIZE_MIN = ComponentDefaults.SurfaceBackdrop.cellSizeMinDp
        const val CELL_SIZE_MAX = ComponentDefaults.SurfaceBackdrop.cellSizeMaxDp
        const val CELL_SIZE_STEP = ComponentDefaults.SurfaceBackdrop.cellSizeStepDp
    }

    fun setVideoWallpaperMuted(scope: CoroutineScope, muted: Boolean) {
        scope.launch {
            displayPreferences.setVideoWallpaperMuted(muted)
            _state.update { it.copy(videoWallpaperMuted = muted) }
        }
    }

    fun setVideoWallpaperStyle(scope: CoroutineScope, style: VideoWallpaperStyle) {
        scope.launch {
            displayPreferences.setVideoWallpaperStyle(style)
            _state.update { it.copy(videoWallpaperStyle = style) }
        }
    }

    fun setVideoWallpaperDim(scope: CoroutineScope, dim: VideoWallpaperDim) {
        scope.launch {
            displayPreferences.setVideoWallpaperDim(dim)
            _state.update { it.copy(videoWallpaperDim = dim) }
        }
    }

    fun isAmbientLedAvailable(): Boolean = ledController.isAvailable

    fun setDualScreenMatchSize(scope: CoroutineScope, enabled: Boolean) {
        _state.update { it.copy(dualScreenMatchSize = enabled) }
        scope.launch { builtinEmulatorPreferences.setBuiltinDualScreenMatchSize(enabled) }
    }

    fun setAmbientLedEnabled(scope: CoroutineScope, enabled: Boolean) {
        scope.launch {
            displayPreferences.setAmbientLedEnabled(enabled)
            _state.update { it.copy(ambientLedEnabled = enabled) }
        }
    }

    fun setAmbientLedBrightness(scope: CoroutineScope, brightness: Int) {
        scope.launch {
            val clamped = brightness.coerceIn(0, LedBrightnessSteps.MAX)
            displayPreferences.setAmbientLedBrightness(clamped)
            _state.update { it.copy(ambientLedBrightness = clamped) }
        }
    }

    fun stepAmbientLedBrightness(scope: CoroutineScope, direction: Int) {
        setAmbientLedBrightness(scope, LedBrightnessSteps.step(_state.value.ambientLedBrightness, direction))
    }

    fun setAmbientLedAudioBrightness(scope: CoroutineScope, enabled: Boolean) {
        scope.launch {
            displayPreferences.setAmbientLedAudioBrightness(enabled)
            _state.update { it.copy(ambientLedAudioBrightness = enabled) }
        }
    }

    fun setAmbientLedAudioColors(scope: CoroutineScope, enabled: Boolean) {
        scope.launch {
            displayPreferences.setAmbientLedAudioColors(enabled)
            _state.update { it.copy(ambientLedAudioColors = enabled) }
        }
    }

    fun cycleAmbientLedColorMode(scope: CoroutineScope, direction: Int = 1) {
        val next = cycleEnum(_state.value.ambientLedColorMode, direction)
        scope.launch {
            displayPreferences.setAmbientLedColorMode(next)
            _state.update { it.copy(ambientLedColorMode = next) }
        }
    }

    fun setAmbientLedCoverArtEnabled(scope: CoroutineScope, enabled: Boolean) {
        scope.launch {
            displayPreferences.setAmbientLedCoverArtEnabled(enabled)
            _state.update { it.copy(ambientLedCoverArtEnabled = enabled) }
        }
    }

    fun setAmbientLedCustomColor(scope: CoroutineScope, enabled: Boolean) {
        scope.launch {
            displayPreferences.setAmbientLedCustomColor(enabled)
            _state.update { it.copy(ambientLedCustomColor = enabled) }
        }
    }

    fun setAmbientLedCustomColorHue(scope: CoroutineScope, hue: Int) {
        scope.launch {
            val clamped = hue.coerceIn(0, 360)
            displayPreferences.setAmbientLedCustomColorHue(clamped)
            _state.update { it.copy(ambientLedCustomColorHue = clamped) }
        }
    }

    fun adjustAmbientLedCustomColorHue(scope: CoroutineScope, delta: Int) {
        setAmbientLedCustomColorHue(scope, _state.value.ambientLedCustomColorHue + delta)
    }

    private val transitionSteps = listOf(0, 100, 250, 500, 1000)

    fun setAmbientLedTransitionMs(scope: CoroutineScope, ms: Int) {
        scope.launch {
            displayPreferences.setAmbientLedTransitionMs(ms)
            _state.update { it.copy(ambientLedTransitionMs = ms) }
        }
    }

    fun cycleAmbientLedTransitionMs(scope: CoroutineScope, direction: Int) {
        val current = _state.value.ambientLedTransitionMs
        val currentIndex = transitionSteps.indexOf(current).coerceAtLeast(0)
        val nextIndex = (currentIndex + direction).coerceIn(0, transitionSteps.lastIndex)
        setAmbientLedTransitionMs(scope, transitionSteps[nextIndex])
    }

    fun cycleAmbientLedTransitionMsWrap(scope: CoroutineScope) {
        val current = _state.value.ambientLedTransitionMs
        val currentIndex = transitionSteps.indexOf(current).coerceAtLeast(0)
        val nextIndex = (currentIndex + 1) % transitionSteps.size
        setAmbientLedTransitionMs(scope, transitionSteps[nextIndex])
    }

    fun setAmbientLedScreenEnabled(scope: CoroutineScope, enabled: Boolean) {
        scope.launch {
            displayPreferences.setAmbientLedScreenEnabled(enabled)
            _state.update { it.copy(ambientLedScreenEnabled = enabled) }
        }
    }

    fun setAmbientLedAchievementFlash(scope: CoroutineScope, enabled: Boolean) {
        scope.launch {
            displayPreferences.setAmbientLedAchievementFlash(enabled)
            _state.update { it.copy(ambientLedAchievementFlash = enabled) }
        }
    }

    fun setInstalledOnlyHome(scope: CoroutineScope, enabled: Boolean) {
        scope.launch {
            displayPreferences.setInstalledOnlyHome(enabled)
            _state.update { it.copy(installedOnlyHome = enabled) }
        }
    }

    fun cycleRecentNewGamesLimit(scope: CoroutineScope, direction: Int = 1) {
        val next = cycleInList(_state.value.recentNewGamesLimit, RecentNewGamesLimit.STEPS, direction)
        scope.launch {
            displayPreferences.setRecentNewGamesLimit(next)
            _state.update { it.copy(recentNewGamesLimit = next) }
        }
    }

    fun setNewBadgePlacement(scope: CoroutineScope, placement: NewBadgePlacement) {
        scope.launch {
            displayPreferences.setNewBadgePlacement(placement)
            _state.update { it.copy(newBadgePlacement = placement) }
        }
    }

    fun setShowStatusClock(scope: CoroutineScope, show: Boolean) {
        scope.launch {
            displayPreferences.setShowStatusClock(show)
            _state.update { it.copy(showStatusClock = show) }
        }
    }

    fun setShowStatusBattery(scope: CoroutineScope, show: Boolean) {
        scope.launch {
            displayPreferences.setShowStatusBattery(show)
            _state.update { it.copy(showStatusBattery = show) }
        }
    }

    fun setShowStatusNetwork(scope: CoroutineScope, show: Boolean) {
        scope.launch {
            displayPreferences.setShowStatusNetwork(show)
            _state.update { it.copy(showStatusNetwork = show) }
        }
    }

    fun setCompactStatusBar(scope: CoroutineScope, compact: Boolean) {
        scope.launch {
            displayPreferences.setCompactStatusBar(compact)
            _state.update { it.copy(compactStatusBar = compact) }
        }
    }

    fun hasScreenCapturePermission(): Boolean = screenCaptureManager.hasPermission.value

    fun observeScreenCapturePermission(scope: CoroutineScope) {
        scope.launch {
            screenCaptureManager.hasPermission.collect { hasPermission ->
                _state.update { it.copy(hasScreenCapturePermission = hasPermission) }
            }
        }
    }

    fun observeDisplayRole(scope: CoroutineScope) {
        scope.launch {
            displayPreferences.preferences.map { it.displayRoleOverride }.distinctUntilChanged().collect { role ->
                _state.update { it.copy(displayRoleOverride = role) }
            }
        }
    }
}
