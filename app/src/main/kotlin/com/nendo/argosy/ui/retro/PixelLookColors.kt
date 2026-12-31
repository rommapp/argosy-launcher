package com.nendo.argosy.ui.retro

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import com.nendo.argosy.domain.model.RetroConfig
import com.nendo.argosy.ui.theme.ArgosyThemeTokens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.PixelLook
import com.nendo.argosy.ui.theme.generated.ColorTokens
import kotlin.math.pow

private typealias Look = ColorTokens.Domain.RetroLook

private const val WINDOW_BANDS = 8
private const val WINDOW_SATURATION = 0.74f
private const val WINDOW_TOP_LUMINANCE = 0.036f
private const val WINDOW_BAND_DROP = 0.0032f

private const val LIGHTEST = 1.5f
private const val SHADE_RANGE = 80f
private const val SHADE_CURVE = 1.6f
private const val GOLD_STANDS_OUT_BELOW = 0.25f

private val goldHues = 30f..66f

private fun windowLight(percent: Int): Float = (LIGHTEST - percent / SHADE_RANGE).pow(SHADE_CURVE)

/**
 * The bands a window darkens through from its top to its bottom, in the hue of [accent].
 */
fun windowBands(accent: Color, config: RetroConfig): List<Color> {
    val hue = hueOf(accent)
    val saturation = WINDOW_SATURATION * colorShare(accent, config)
    val light = windowLight(config.windowShade)
    return List(WINDOW_BANDS) { band ->
        shadeAt(hue, saturation, (WINDOW_TOP_LUMINANCE - WINDOW_BAND_DROP * band) * light)
    }
}

/**
 * The color of chosen values and titles: gold, or sky blue beside an accent that is itself gold.
 */
fun signalFor(accent: Color, config: RetroConfig): Color {
    val looksGold = colorShare(accent, config) > GOLD_STANDS_OUT_BELOW && hueOf(accent) in goldHues
    return if (looksGold) Look.signalAlt else RetroColors.signal
}

/**
 * The app's color roles in the 16-bit look, recolored to [accent].
 */
fun pixelThemeTokens(accent: Color, config: RetroConfig): ArgosyThemeTokens {
    val shades = retroAccent(accent, config)
    val window = windowBands(accent, config)
    val hue = hueOf(accent)
    val share = colorShare(accent, config)
    fun shade(base: Color) = recolored(base, hue, share)
    return ArgosyThemeTokens(
        isDark = true,
        accent = shades.ring[1],
        accentInk = signalFor(accent, config),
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
    val config = PixelLook.config
    return remember(accent, config) {
        PixelWindowColors(windowBands(accent, config), recolored(Look.frame, hueOf(accent), colorShare(accent, config)))
    }
}
