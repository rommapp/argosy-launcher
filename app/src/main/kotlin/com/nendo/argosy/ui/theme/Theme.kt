package com.nendo.argosy.ui.theme

import android.animation.ValueAnimator
import android.content.res.Configuration
import android.os.Build
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import com.nendo.argosy.ui.components.LocalOverlayStack
import com.nendo.argosy.ui.components.OverlayStack
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.nendo.argosy.BuildConfig
import com.nendo.argosy.data.preferences.BoxArtBorderStyle
import com.nendo.argosy.data.preferences.BoxArtGlowStrength
import com.nendo.argosy.data.preferences.BoxArtInnerEffect
import com.nendo.argosy.data.preferences.BoxArtOuterEffect
import com.nendo.argosy.data.preferences.GlowColorMode
import com.nendo.argosy.data.preferences.PlatformIndicatorContent
import com.nendo.argosy.data.preferences.PlatformIndicatorStyle
import com.nendo.argosy.data.preferences.SurfaceMaterial
import com.nendo.argosy.data.preferences.SystemIconPosition
import com.nendo.argosy.data.preferences.ThemeMode
import com.nendo.argosy.domain.model.RetroConfig
import com.nendo.argosy.ui.common.LocalCoverGlowSource
import com.nendo.argosy.ui.common.coverGlowSource
import com.nendo.argosy.ui.theme.backdrop.LocalBackdropStamps
import com.nendo.argosy.ui.theme.backdrop.LocalSurfaceBackdrop
import com.nendo.argosy.ui.theme.backdrop.backdropStampProvider
import com.nendo.argosy.ui.theme.generated.ColorTokens
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

private fun colorToHsv(color: Color): FloatArray {
    val hsv = FloatArray(3)
    AndroidColor.colorToHSV(
        AndroidColor.argb(
            (color.alpha * 255).toInt(),
            (color.red * 255).toInt(),
            (color.green * 255).toInt(),
            (color.blue * 255).toInt()
        ),
        hsv
    )
    return hsv
}

private fun hsvToColor(hsv: FloatArray): Color {
    return Color(AndroidColor.HSVToColor(hsv))
}


private fun toContainerDark(color: Color): Color {
    val hsv = colorToHsv(color)
    hsv[1] = (hsv[1] * 0.3f).coerceIn(0f, 1f)
    hsv[2] = 0.22f
    return hsvToColor(hsv)
}

private fun toContainerLight(color: Color): Color {
    val hsv = colorToHsv(color)
    hsv[1] = (hsv[1] * 0.2f).coerceIn(0f, 1f)
    hsv[2] = 0.95f
    return hsvToColor(hsv)
}

private fun darken(color: Color, factor: Float = 0.6f): Color {
    val hsv = colorToHsv(color)
    hsv[2] = (hsv[2] * factor).coerceIn(0f, 1f)
    return hsvToColor(hsv)
}

internal fun hueOf(color: Color): Float = colorToHsv(color)[0]

internal fun materialBridgeScheme(tokens: ArgosyThemeTokens): ColorScheme {
    val accent = tokens.accent
    val container = if (tokens.isDark) toContainerDark(accent) else toContainerLight(accent)
    val onContainer = if (tokens.isDark) accent else darken(accent)
    val base = if (tokens.isDark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = accent,
        onPrimary = tokens.onAccent,
        primaryContainer = container,
        onPrimaryContainer = onContainer,
        secondary = accent,
        onSecondary = tokens.onAccent,
        secondaryContainer = container,
        onSecondaryContainer = onContainer,
        tertiary = accent,
        onTertiary = tokens.onAccent,
        tertiaryContainer = container,
        onTertiaryContainer = onContainer,
        background = tokens.surfaceSunken,
        onBackground = tokens.textPrimary,
        surface = tokens.surfaceBase,
        onSurface = tokens.textPrimary,
        surfaceVariant = tokens.surfaceRaised,
        onSurfaceVariant = tokens.textSecondary,
        surfaceTint = accent,
        outline = tokens.hairlineHigh,
        outlineVariant = tokens.hairlineLow
    )
}

data class BoxArtStyleConfig(
    val aspectRatio: Float = 3f / 4f,
    val nativeAspectRatio: Boolean = false,
    val cornerRadiusDp: Dp = 8.dp,
    val borderThicknessDp: Dp = 2.dp,
    val borderStyle: BoxArtBorderStyle = BoxArtBorderStyle.SOLID,
    val glassBorderTintAlpha: Float = 0f,
    val glowAlpha: Float = BoxArtGlowStrength.MEDIUM.alpha,
    val isShadow: Boolean = BoxArtGlowStrength.MEDIUM.isShadow,
    val outerEffect: BoxArtOuterEffect = BoxArtOuterEffect.GLOW,
    val outerEffectThicknessPx: Float = 16f,
    val glowColorMode: GlowColorMode = GlowColorMode.AUTO,
    val accentColor: Color? = null,
    val innerEffect: BoxArtInnerEffect = BoxArtInnerEffect.SHADOW,
    val innerEffectThicknessPx: Float = 4f,
    val systemIconPosition: SystemIconPosition = SystemIconPosition.TOP_LEFT,
    val systemIconPaddingDp: Dp = 8.dp,
    val platformIndicatorStyle: PlatformIndicatorStyle = PlatformIndicatorStyle.TAB,
    val platformIndicatorContent: PlatformIndicatorContent = PlatformIndicatorContent.NAME
)

internal fun BoxArtStyleConfig.withoutEffects(): BoxArtStyleConfig = copy(
    cornerRadiusDp = 0.dp,
    borderStyle = BoxArtBorderStyle.SOLID,
    glowAlpha = BoxArtGlowStrength.OFF.alpha,
    isShadow = false,
    outerEffect = BoxArtOuterEffect.OFF,
    innerEffect = BoxArtInnerEffect.OFF
)

val LocalBoxArtStyle =staticCompositionLocalOf { BoxArtStyleConfig() }

/**
 * The theme mode and the one accent resolved from a [ThemeState], plus the host-broadcast accent
 * the secondary display passes in. [effectivePrimary] has already been through [readableAccent].
 * [pixels] is set in the 16-bit look, which is always dark and has surfaces of its own.
 */
data class ArgosyPalette(
    val isDarkTheme: Boolean,
    val effectivePrimary: Color,
    val surfaceTintBleed: Int = 0,
    val pixels: RetroConfig? = null
) {
    val surfaceTintHue: Float get() = if (surfaceTintBleed > 0) hueOf(effectivePrimary) else 0f
}

@Composable
internal fun rememberArgosyPalette(
    themeState: ThemeState,
    primaryOverride: Color? = null
): ArgosyPalette {
    val inPixels = PixelLook.isOn
    val isDarkTheme = inPixels || when (themeState.themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val gameAccent = if (inPixels) PixelLook.gameAccent else null
    val chosen = gameAccent ?: primaryOverride ?: themeState.primaryColor?.let { Color(it) }
    val palette = resolveArgosyPalette(isDarkTheme, chosen ?: defaultAccent(isDarkTheme), themeState.surfaceTintBleed)
    return palette.copy(pixels = if (inPixels) PixelLook.config else null)
}

private fun defaultAccent(isDarkTheme: Boolean): Color = when {
    BuildConfig.DEBUG && isDarkTheme -> ColorTokens.Scheme.DebugOverrides.Dark.primary
    BuildConfig.DEBUG -> ColorTokens.Scheme.DebugOverrides.Light.primary
    isDarkTheme -> ColorTokens.Scheme.Dark.primary
    else -> ColorTokens.Scheme.Light.primary
}

internal fun resolveArgosyPalette(isDarkTheme: Boolean, accent: Color, surfaceTintBleed: Int): ArgosyPalette {
    val raisedToken = if (isDarkTheme) ColorTokens.Scheme.Dark.raised else ColorTokens.Scheme.Light.raised
    val raised = if (surfaceTintBleed > 0) tintSurface(raisedToken, hueOf(accent), surfaceTintBleed) else raisedToken
    return ArgosyPalette(
        isDarkTheme = isDarkTheme,
        effectivePrimary = readableAccent(accent, isDarkTheme, raised),
        surfaceTintBleed = surfaceTintBleed
    )
}

internal fun argosyColorScheme(palette: ArgosyPalette): ColorScheme =
    materialBridgeScheme(argosyThemeTokens(palette))

@Composable
fun ALauncherTheme(
    viewModel: ThemeViewModel = hiltViewModel(),
    isSecondaryDisplay: Boolean = false,
    content: @Composable () -> Unit
) {
    val themeState by viewModel.themeState.collectAsState()
    val customFonts by viewModel.customFonts.collectAsState()
    val palette = rememberArgosyPalette(themeState)
    val type = rememberArgosyTypeSet(customFonts, themeState.displayFontScale, themeState.bodyFontScale)

    ProvideArgosyThemeLocals(
        themeState = themeState,
        palette = palette,
        isSecondaryDisplay = isSecondaryDisplay
    ) {
        ArgosyMaterialTheme(
            colorScheme = argosyColorScheme(palette),
            type = type,
            content = content
        )
    }
}

/**
 * Re-provides the launcher theme with the dark set whatever the user's theme mode. Accent,
 * surface tint, fonts and UI scale still follow the user's settings.
 */
@Composable
fun ArgosyDarkTheme(
    viewModel: ThemeViewModel = hiltViewModel(),
    isSecondaryDisplay: Boolean = false,
    content: @Composable () -> Unit
) {
    val themeState by viewModel.themeState.collectAsState()
    val customFonts by viewModel.customFonts.collectAsState()
    val darkState = remember(themeState) { themeState.copy(themeMode = ThemeMode.DARK) }
    val palette = rememberArgosyPalette(darkState)
    val type = rememberArgosyTypeSet(customFonts, themeState.displayFontScale, themeState.bodyFontScale)

    ProvideArgosyThemeLocals(
        themeState = darkState,
        palette = palette,
        isSecondaryDisplay = isSecondaryDisplay
    ) {
        ArgosyMaterialTheme(
            colorScheme = argosyColorScheme(palette),
            type = type,
            content = content
        )
    }
}

/**
 * Scales the content to the reference canvas and provides the launcher's CompositionLocals
 * (LocalMotionTier, LocalUiScale, LocalArgosyTheme, LocalBoxArtStyle) for
 * [ALauncherTheme] and the secondary-display theme.
 */
@Composable
fun ProvideArgosyThemeLocals(
    themeState: ThemeState,
    palette: ArgosyPalette,
    isSecondaryDisplay: Boolean = false,
    content: @Composable () -> Unit
) {
    ProvideCanvasScale(step = themeState.uiScaleStep) {
        ProvideScaledThemeLocals(
            themeState = themeState,
            palette = palette,
            isSecondaryDisplay = isSecondaryDisplay,
            content = content
        )
    }
}

@Composable
private fun ProvideScaledThemeLocals(
    themeState: ThemeState,
    palette: ArgosyPalette,
    isSecondaryDisplay: Boolean,
    content: @Composable () -> Unit
) {
    val chosenStyle = BoxArtStyleConfig(
        aspectRatio =themeState.boxArtShape.aspectRatio,
        nativeAspectRatio = themeState.boxArtShape.isNative,
        cornerRadiusDp = themeState.boxArtCornerRadius.dp.dp,
        borderThicknessDp = themeState.boxArtBorderThickness.dp.dp,
        borderStyle = themeState.boxArtBorderStyle,
        glassBorderTintAlpha = themeState.glassBorderTintAlpha,
        glowAlpha = themeState.boxArtGlowStrength.alpha,
        isShadow = themeState.boxArtGlowStrength.isShadow,
        outerEffect = themeState.boxArtOuterEffect,
        outerEffectThicknessPx = themeState.boxArtOuterEffectThickness.px,
        glowColorMode = themeState.glowColorMode,
        accentColor = palette.effectivePrimary,
        innerEffect = themeState.boxArtInnerEffect,
        innerEffectThicknessPx = themeState.boxArtInnerEffectThickness.px,
        systemIconPosition = themeState.systemIconPosition,
        systemIconPaddingDp = themeState.systemIconPadding.dp.dp,
        platformIndicatorStyle = themeState.platformIndicatorStyle,
        platformIndicatorContent = themeState.platformIndicatorContent
    )
    val boxArtStyle = if (PixelLook.isOn) chosenStyle.withoutEffects() else chosenStyle

    val configuration = LocalConfiguration.current
    val aspectRatioClass = aspectRatioClassOf(configuration.screenWidthDp, configuration.screenHeightDp)

    val uiScaleConfig = UiScaleConfig(
        aspectRatioClass = aspectRatioClass,
        bottomReservedFraction = resolveGripReserveFraction(
            enabled = isGripReserveActive(
                mode = themeState.gripReserveMode,
                autoControllerConnected = themeState.gripAutoControllerConnected
            ),
            percent = themeState.gripReservePercent,
            screenWidthDp = configuration.screenWidthDp,
            screenHeightDp = configuration.screenHeightDp,
            isSecondaryDisplay = isSecondaryDisplay
        )
    )

    val context = LocalContext.current
    val stampProvider = remember(context) {
        runCatching { backdropStampProvider(context) }.getOrNull()
    }
    val glowSource = remember(context) {
        runCatching { coverGlowSource(context) }.getOrNull()
    }

    val motionTier = resolveMotionTier(
        reduceAnimations = themeState.reduceAnimations,
        animatorsEnabled = ValueAnimator.areAnimatorsEnabled()
    )

    val surfaceMaterials = if (PixelLook.isOn) SurfaceMaterials(chosen = SurfaceMaterial.SOLID) else SurfaceMaterials(
        material = resolveSurfaceMaterial(
            stored = themeState.surfaceMaterial,
            backdrop = themeState.surfaceBackdrop,
            sdkInt = Build.VERSION.SDK_INT
        ),
        strength = surfaceMaterialStrength(themeState.surfaceMaterialStrength),
        isDark = palette.isDarkTheme,
        chosen = themeState.surfaceMaterial
    )

    val overlayStack = LocalOverlayStack.current ?: remember { OverlayStack() }

    CompositionLocalProvider(
        LocalOverlayStack provides overlayStack,
        LocalMotionTier provides motionTier,
        LocalUiScale provides uiScaleConfig,
        LocalArgosyTheme provides argosyThemeTokens(palette),
        LocalSurfaceBackdrop provides themeState.surfaceBackdrop,
        LocalSurfaceMaterials provides surfaceMaterials,
        LocalBackdropStamps provides stampProvider,
        LocalCoverGlowSource provides glowSource,
        LocalBoxArtStyle provides boxArtStyle,
        content = content
    )
}
