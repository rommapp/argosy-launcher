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
import com.nendo.argosy.data.preferences.FontSlot
import com.nendo.argosy.data.preferences.SurfaceMaterial
import com.nendo.argosy.data.preferences.ThemeMode
import com.nendo.argosy.data.preferences.UserPreferences
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.data.preferences.UserPreferencesRepository
import com.nendo.argosy.hardware.AmbientLedContext
import com.nendo.argosy.hardware.AmbientLedManager
import com.nendo.argosy.ui.theme.backdrop.BackdropConfig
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
    val secondaryColor: Int? = null,
    val tertiaryColor: Int? = null,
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
    val box3dUpright: Boolean = ComponentDefaults.BoxArt.box3dUpright,
    val useAccentColorFooter: Boolean = false,
    val compactFooter: Boolean = false,
    val uiScale: Int = 100,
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
    private val ambientLedManager: AmbientLedManager,
    private val connectedControllerTracker: ConnectedControllerTracker
) : ViewModel() {

    init {
        observeThemeForLed()
    }

    private fun observeThemeForLed() {
        preferencesRepository.userPreferences
            .onEach { prefs ->
                if (prefs.ambientLedCustomColor) {
                    val custom = Color(
                        ColorUtils.HSLToColor(
                            floatArrayOf(
                                prefs.ambientLedCustomColorHue.toFloat(),
                                LED_HUE_SATURATION,
                                LED_HUE_LIGHTNESS
                            )
                        )
                    )
                    ambientLedManager.setUiColors(custom, null)
                } else {
                    val defaultPrimary = if (BuildConfig.DEBUG) ALauncherColors.Orange else ALauncherColors.Indigo
                    val primary = prefs.primaryColor?.let { Color(it) } ?: defaultPrimary
                    val secondary = prefs.secondaryColor?.let { Color(it) }
                    ambientLedManager.setUiColors(primary, secondary)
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
                autoEnabled = prefs.gripReserveMode == GripReserveMode.AUTO,
                autoControllerIds = prefs.gripAutoControllers.controllerIds,
                connectedControllerIds = connectedIds
            )
        )

    val customFonts: StateFlow<CustomFontFamilies> = preferencesRepository.userPreferences
        .map { it.displayFontPath to it.bodyFontPath }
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
                ?.let { CustomFontLoader.loadedFamilies(it.displayFontPath, it.bodyFontPath) }
                ?: CustomFontFamilies()
        )

    private suspend fun resolveFontFamily(slot: FontSlot, path: String?): FontFamily? {
        if (path == null) return null
        val family = CustomFontLoader.loadFamilyCached(path)
        if (family == null) preferencesRepository.setCustomFont(slot, null, null)
        return family
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            preferencesRepository.setThemeMode(mode)
        }
    }

    fun setCustomColors(primary: Int?, secondary: Int?, tertiary: Int?) {
        viewModelScope.launch {
            preferencesRepository.setCustomColors(primary, secondary, tertiary)
        }
    }

    fun setUiScale(scale: Int) {
        viewModelScope.launch {
            preferencesRepository.setUiScale(scale)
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
    themeMode = themeMode,
    primaryColor = primaryColor,
    secondaryColor = secondaryColor,
    tertiaryColor = tertiaryColor,
    surfaceTintBleed = surfaceTintBleed,
    surfaceMaterial = surfaceMaterial,
    surfaceMaterialStrength = surfaceMaterialStrength,
    surfaceBackdrop = BackdropConfig(
        enabled = backdropEnabled,
        preset = backdropPreset,
        cellSize = backdropCellSize,
        scatter = backdropScatter,
        scaleJitter = backdropScaleJitter,
        strength = backdropStrength,
        edgeStyle = backdropEdgeStyle,
        vertexIcons = backdropVertexIcons,
        seed = backdropSeed,
        motion = backdropMotion,
        motionSpeed = backdropMotionSpeed,
        driftAngle = backdropDriftAngle
    ),
    boxArtShape = boxArtShape,
    boxArtCornerRadius = boxArtCornerRadius,
    boxArtBorderThickness = boxArtBorderThickness,
    boxArtBorderStyle = boxArtBorderStyle,
    glassBorderTintAlpha = glassBorderTint.alpha,
    boxArtGlowStrength = boxArtGlowStrength,
    boxArtOuterEffect = boxArtOuterEffect,
    boxArtOuterEffectThickness = boxArtOuterEffectThickness,
    glowColorMode = glowColorMode,
    boxArtInnerEffect = boxArtInnerEffect,
    boxArtInnerEffectThickness = boxArtInnerEffectThickness,
    gradientPreset = gradientPreset,
    systemIconPosition = systemIconPosition,
    systemIconPadding = systemIconPadding,
    platformIndicatorStyle = platformIndicatorStyle,
    platformIndicatorContent = platformIndicatorContent,
    box3dUpright = box3dUpright,
    useAccentColorFooter = useAccentColorFooter,
    compactFooter = compactFooter,
    uiScale = uiScale,
    reduceAnimations = reduceAnimations,
    gripReserveMode = gripReserveMode,
    gripReservePercent = gripReservePercent,
    displayFontScale = displayFontScale,
    bodyFontScale = bodyFontScale
)
