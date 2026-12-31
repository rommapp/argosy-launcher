package com.nendo.argosy.ui.retro

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import com.nendo.argosy.ui.theme.ArgosyThemeTokens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.generated.ColorTokens

private typealias Look = ColorTokens.Domain.RetroLook

private const val WINDOW_BANDS = 8
private const val WINDOW_SATURATION = 0.74f
private const val WINDOW_TOP_LUMINANCE = 0.036f
private const val WINDOW_BAND_DROP = 0.0032f

private val goldHues = 30f..66f

/**
 * The bands a window darkens through from its top to its bottom, in the hue of [accent].
 */
fun windowBands(accent: Color): List<Color> {
    val hue = hueOf(accent)
    val saturation = if (isGrey(accent)) 0f else WINDOW_SATURATION
    return List(WINDOW_BANDS) { band -> shadeAt(hue, saturation, WINDOW_TOP_LUMINANCE - WINDOW_BAND_DROP * band) }
}

/**
 * The color of chosen values and titles: gold, or sky blue beside an accent that is itself gold.
 */
fun signalFor(accent: Color): Color =
    if (!isGrey(accent) && hueOf(accent) in goldHues) Look.signalAlt else RetroColors.signal

/**
 * The app's color roles in the 16-bit look, recolored to [accent].
 */
fun pixelThemeTokens(accent: Color): ArgosyThemeTokens {
    val shades = retroAccent(accent)
    val window = windowBands(accent)
    val hue = hueOf(accent)
    fun shade(base: Color) = recolored(base, hue, isGrey(accent))
    return ArgosyThemeTokens(
        isDark = true,
        accent = shades.ring[1],
        accentInk = signalFor(accent),
        onAccent = shades.deep,
        focusLabel = RetroColors.white,
        surfaceBase = window[WINDOW_BANDS / 2],
        surfaceRaised = shade(Look.raised),
        surfaceOverlay = shade(Look.overlay),
        surfaceSunken = Look.ground,
        hairlineLow = shade(Look.overlay),
        hairlineHigh = shade(Look.line),
        textPrimary = RetroColors.white,
        textSecondary = shade(Look.soft),
        textFaint = shade(Look.faint),
        textDisabled = shade(Look.off),
        statusGood = RetroColors.good,
        statusWarning = RetroColors.signal,
        statusCritical = RetroColors.low,
        statusInfo = Look.info
    )
}

/**
 * What a window is painted with: its [bands] from top to bottom inside the white line, and the
 * [frame] line between them.
 */
data class PixelWindowColors(val bands: List<Color>, val frame: Color)

@Composable
fun rememberPixelWindowColors(): PixelWindowColors {
    val accent = LocalArgosyTheme.current.accent
    return remember(accent) {
        PixelWindowColors(windowBands(accent), recolored(Look.frame, hueOf(accent), isGrey(accent)))
    }
}
