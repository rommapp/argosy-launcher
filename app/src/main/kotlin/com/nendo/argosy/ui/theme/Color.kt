package com.nendo.argosy.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.core.graphics.ColorUtils
import com.nendo.argosy.ui.theme.generated.ColorTokens
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import kotlin.math.abs
import kotlin.math.roundToInt

fun hueToColorInt(hue: Float, saturation: Float = 0.7f, lightness: Float = 0.5f): Int {
    return ColorUtils.HSLToColor(floatArrayOf(hue, saturation, lightness))
}

/**
 * The hue and saturation of [accent] at the theme's accent lightness, stepped away from [raised]
 * until it reads as text on it and on it under the focus fill. The lightness never passes the
 * theme's bound, which is returned when no step reads.
 */
fun readableAccent(
    accent: Color,
    isDarkTheme: Boolean,
    raised: Color = if (isDarkTheme) ColorTokens.Scheme.Dark.raised else ColorTokens.Scheme.Light.raised
): Color {
    val (hue, saturation) = accent.toHueAndSaturation()
    val start = accentStartLightness(isDarkTheme)
    val bound = accentBoundLightness(isDarkTheme)
    val step = ComponentDefaults.Launcher.accentLightnessStep
    val stepCount = (abs(bound - start) / step).roundToInt()
    val direction = if (bound > start) step else -step
    return (0..stepCount)
        .asSequence()
        .map { Color.hsl(hue, saturation, (start + direction * it).coerceIn(0f, 1f), accent.alpha) }
        .firstOrNull { readsAsAccent(it, raised) }
        ?: Color.hsl(hue, saturation, bound, accent.alpha)
}

/**
 * Whether [accent] reaches text contrast on [raised] and on [raised] under its own focus fill.
 */
fun readsAsAccent(accent: Color, raised: Color): Boolean {
    val target = ComponentDefaults.Launcher.accentInkContrastRatio
    return contrastRatio(accent, raised) >= target &&
        contrastRatio(accent, focusedGround(accent, raised)) >= target
}

/**
 * [surface] under the focus fill of [accent].
 */
fun focusedGround(accent: Color, surface: Color): Color =
    accent.copy(alpha = ComponentDefaults.Launcher.accentFocusFillAlpha).compositeOver(surface)

private fun accentStartLightness(isDarkTheme: Boolean): Float =
    if (isDarkTheme) ComponentDefaults.Launcher.accentLightnessDark else ComponentDefaults.Launcher.accentLightnessLight

private fun accentBoundLightness(isDarkTheme: Boolean): Float =
    if (isDarkTheme) ComponentDefaults.Launcher.accentLightnessMaxDark else ComponentDefaults.Launcher.accentLightnessMinLight

private fun Color.toHueAndSaturation(): Pair<Float, Float> {
    val max = maxOf(red, green, blue)
    val min = minOf(red, green, blue)
    val lightness = (max + min) / 2f
    val delta = max - min
    if (delta == 0f) return 0f to 0f
    val saturation = delta / (1f - abs(2f * lightness - 1f))
    val hue = when (max) {
        red -> ((green - blue) / delta).mod(6f)
        green -> (blue - red) / delta + 2f
        else -> (red - green) / delta + 4f
    } * 60f
    return hue.coerceIn(0f, 360f) to saturation.coerceIn(0f, 1f)
}

fun colorIntToHue(colorInt: Int): Float {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(colorInt, hsl)
    return hsl[0]
}
