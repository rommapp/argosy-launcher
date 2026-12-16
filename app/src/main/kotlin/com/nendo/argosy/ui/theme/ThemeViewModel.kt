package com.nendo.argosy.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.BuildConfig
import com.nendo.argosy.data.cache.GradientPreset
import com.nendo.argosy.data.preferences.BoxArtBorderStyle
import com.nendo.argosy.data.preferences.BoxArtBorderThickness
import com.nendo.argosy.data.preferences.BoxArtCornerRadius
import com.nendo.argosy.data.preferences.BoxArtShape
import com.nendo.argosy.data.preferences.BoxArtGlowStrength
import com.nendo.argosy.data.preferences.BoxArtInnerEffect
import com.nendo.argosy.data.preferences.BoxArtInnerEffectThickness
import com.nendo.argosy.data.preferences.BoxArtOuterEffect
import com.nendo.argosy.data.preferences.BoxArtOuterEffectThickness
import com.nendo.argosy.data.preferences.GlowColorMode
import com.nendo.argosy.data.preferences.GripReserveMode
import com.nendo.argosy.data.preferences.PlatformIndicatorContent
import com.nendo.argosy.data.preferences.PlatformIndicatorStyle
import com.nendo.argosy.data.preferences.SystemIconPadding
import com.nendo.argosy.data.preferences.SystemIconPosition
import androidx.compose.ui.text.font.FontFamily
import com.nendo.argosy.data.preferences.DisplayPreferencesRepository
import com.nendo.argosy.data.preferences.FontSlot
import com.nendo.argosy.data.preferences.SurfaceMaterial
import com.nendo.argosy.data.preferences.ThemeMode
import com.nendo.argosy.data.preferences.UiScaleStep
import com.nendo.argosy.data.preferences.UserPreferences
import com.nendo.argosy.data.preferences.UserPreferencesRepository
import com.nendo.argosy.hardware.AmbientLedContext
import com.nendo.argosy.hardware.AmbientLedManager
import com.nendo.argosy.ui.theme.backdrop.BackdropConfig
import com.nendo.argosy.ui.theme.generated.ColorTokens
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import com.nendo.argosy.core.input.ConnectedControllerTracker
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.core.graphics.ColorUtils
import javax.inject.Inject

private const val LED_HUE_SATURATION = 0.7f
private const val LED_HUE_LIGHTNESS = 0.5f

data class ThemeState(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val primaryColor: Int? = null,
    val surfaceTintBleed: Int = 0,
    val surfaceMaterial: SurfaceMaterial = SurfaceMaterial.AUTO,
    val surfaceMaterialStrength: Int = ComponentDefaults.SurfaceMaterial.strengthDefault,
    val surfaceBackdrop: BackdropConfig = BackdropConfig(),
    val boxArtShape: BoxArtShape = BoxArtShape.STANDARD,
    val boxArtCornerRadius: BoxArtCornerRadius = BoxArtCornerRadius.MEDIUM,
    val boxArtBorderThickness: BoxArtBorderThickness = BoxArtBorderThickness.MEDIUM,
    val boxArtBorderStyle: BoxArtBorderStyle = BoxArtBorderStyle.SOLID,
    val glassBorderTintAlpha: Float = 0f,
    val boxArtGlowStrength: BoxArtGlowStrength = BoxArtGlowStrength.MEDIUM,
    val boxArtOuterEffect: BoxArtOuterEffect = BoxArtOuterEffect.GLOW,
    val boxArtOuterEffectThickness: BoxArtOuterEffectThickness = BoxArtOuterEffectThickness.MEDIUM,
    val glowColorMode: GlowColorMode = GlowColorMode.AUTO,
    val boxArtInnerEffect: BoxArtInnerEffect = BoxArtInnerEffect.SHADOW,
    val boxArtInnerEffectThickness: BoxArtInnerEffectThickness = BoxArtInnerEffectThickness.MEDIUM,
    val gradientPreset: GradientPreset = GradientPreset.BALANCED,
    val systemIconPosition: SystemIconPosition = SystemIconPosition.TOP_LEFT,
    val systemIconPadding: SystemIconPadding = SystemIconPadding.MEDIUM,
    val platformIndicatorStyle: PlatformIndicatorStyle = PlatformIndicatorStyle.TAB,
    val platformIndicatorContent: PlatformIndicatorContent = PlatformIndicatorContent.NAME,
    val uiScaleStep: UiScaleStep = UiScaleStep.DEFAULT,
    val reduceAnimations: Boolean = false,
    val gripReserveMode: GripReserveMode = GripReserveMode.OFF,
    val gripReservePercent: Int = GRIP_RESERVE_DEFAULT_PERCENT,
    val gripAutoControllerConnected: Boolean = false,
    val displayFontScale: Int = 100,
    val bodyFontScale: Int = 100
)

@HiltViewModel
class ThemeViewModel @Inject constructor(
    private val preferencesRepository: UserPreferencesRepository,
    private val displayPreferences: DisplayPreferencesRepository,
    private val ambientLedManager: AmbientLedManager,
    private val connectedControllerTracker: ConnectedControllerTracker
) : ViewModel() {

    init {
        observeThemeForLed()
    }

    private fun observeThemeForLed() {
        preferencesRepository.userPreferences
            .onEach { prefs ->
                if (prefs.display.ambientLedCustomColor) {
                    val custom = Color(
                        ColorUtils.HSLToColor(
                            floatArrayOf(
                                prefs.display.ambientLedCustomColorHue.toFloat(),
                                LED_HUE_SATURATION,
                                LED_HUE_LIGHTNESS
                            )
                        )
                    )
                    ambientLedManager.setUiColor(custom)
                } else {
                    val defaultAccent = if (BuildConfig.DEBUG) {
                        ColorTokens.Scheme.DebugOverrides.Dark.primary
                    } else {
                        ColorTokens.Domain.legacyAccent
                    }
                    ambientLedManager.setUiColor(prefs.display.primaryColor?.let { Color(it) } ?: defaultAccent)
                }
            }
            .launchIn(viewModelScope)
    }

    private val seedPreferences: UserPreferences? = preferencesRepository.latest

    val themeState: StateFlow<ThemeState> = combine(
        preferencesRepository.userPreferences,
        connectedControllerTracker.connectedControllerIds
    ) { prefs, connectedIds -> themeStateFor(prefs, connectedIds) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = seedPreferences
                ?.let { themeStateFor(it, connectedControllerTracker.connectedControllerIds.value) }
                ?: ThemeState()
        )

    private fun themeStateFor(prefs: UserPreferences, connectedIds: Set<String>): ThemeState =
        prefs.toThemeState().copy(
            gripAutoControllerConnected = isGripAutoControllerConnected(
                autoEnabled = prefs.display.gripReserveMode == GripReserveMode.AUTO,
                autoControllerIds = prefs.display.gripAutoControllers.controllerIds,
                connectedControllerIds = connectedIds
            )
        )

    val customFonts: StateFlow<CustomFontFamilies> = preferencesRepository.userPreferences
        .map { it.display.displayFontPath to it.display.bodyFontPath }
        .distinctUntilChanged()
        .map { (displayPath, bodyPath) ->
            withContext(Dispatchers.IO) {
                CustomFontFamilies(
                    display = resolveFontFamily(FontSlot.DISPLAY, displayPath),
                    body = resolveFontFamily(FontSlot.BODY, bodyPath)
                )
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = seedPreferences
                ?.let { CustomFontLoader.loadedFamilies(it.display.displayFontPath, it.display.bodyFontPath) }
                ?: CustomFontFamilies()
        )

    private suspend fun resolveFontFamily(slot: FontSlot, path: String?): FontFamily? {
        if (path == null) return null
        val family = CustomFontLoader.loadFamilyCached(path)
        if (family == null) displayPreferences.setCustomFont(slot, null, null)
        return family
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            displayPreferences.setThemeMode(mode)
        }
    }

}

/**
 * Pure mapping from persisted [UserPreferences] to [ThemeState]. Lives here so
 * the secondary-display Activity (not a Hilt entry point, can't use
 * hiltViewModel()) can build its own ThemeState flow from
 * preferencesRepository.userPreferences without instantiating ThemeViewModel
 * a second time -- doing that would spin up a duplicate ambient-LED observer.
 */
fun UserPreferences.toThemeState(): ThemeState = ThemeState(
    themeMode = display.themeMode,
    primaryColor = display.primaryColor,
    surfaceTintBleed = display.surfaceTintBleed,
    surfaceMaterial = display.surfaceMaterial,
    surfaceMaterialStrength = display.surfaceMaterialStrength,
    surfaceBackdrop = BackdropConfig(
        enabled = display.backdropEnabled,
        preset = display.backdropPreset,
        cellSize = display.backdropCellSize,
        scatter = display.backdropScatter,
        scaleJitter = display.backdropScaleJitter,
        strength = display.backdropStrength,
        edgeStyle = display.backdropEdgeStyle,
        vertexIcons = display.backdropVertexIcons,
        seed = display.backdropSeed,
        motion = display.backdropMotion,
        motionSpeed = display.backdropMotionSpeed,
        driftAngle = display.backdropDriftAngle
    ),
    boxArtShape = display.boxArtShape,
    boxArtCornerRadius = display.boxArtCornerRadius,
    boxArtBorderThickness = display.boxArtBorderThickness,
    boxArtBorderStyle = display.boxArtBorderStyle,
    glassBorderTintAlpha = display.glassBorderTint.alpha,
    boxArtGlowStrength = display.boxArtGlowStrength,
    boxArtOuterEffect = display.boxArtOuterEffect,
    boxArtOuterEffectThickness = display.boxArtOuterEffectThickness,
    glowColorMode = display.glowColorMode,
    boxArtInnerEffect = display.boxArtInnerEffect,
    boxArtInnerEffectThickness = display.boxArtInnerEffectThickness,
    gradientPreset = display.gradientPreset,
    systemIconPosition = display.systemIconPosition,
    systemIconPadding = display.systemIconPadding,
    platformIndicatorStyle = display.platformIndicatorStyle,
    platformIndicatorContent = display.platformIndicatorContent,
    uiScaleStep = display.uiScaleStep,
    reduceAnimations = display.reduceAnimations,
    gripReserveMode = display.gripReserveMode,
    gripReservePercent = display.gripReservePercent,
    displayFontScale = display.displayFontScale,
    bodyFontScale = display.bodyFontScale
)
