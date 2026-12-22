package com.nendo.argosy.ui.theme

import androidx.compose.ui.graphics.Color
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

internal fun tintSurface(color: Color, hue: Float, bleed: Int): Color {
    if (bleed <= 0) return color
    val fraction = (bleed / 100f).coerceIn(0f, 1f)
    val high = max(color.red, max(color.green, color.blue))
    val low = min(color.red, min(color.green, color.blue))
    val lightness = (high + low) / 2f
    val spread = 1f - abs(2f * lightness - 1f)
    val ownSaturation = if (spread > 0f) ((high - low) / spread).coerceIn(0f, 1f) else 0f
    val saturation = ownSaturation + (1f - ownSaturation) * fraction
    val blendedHue = if (high - low > 0f) lerpHue(hueOf(color, high, low), hue.mod(360f), fraction) else hue.mod(360f)
    return hslColor(blendedHue, saturation, lightness, color.alpha)
}

private fun hueOf(color: Color, high: Float, low: Float): Float {
    val delta = high - low
    val sector = when (high) {
        color.red -> ((color.green - color.blue) / delta).mod(6f)
        color.green -> (color.blue - color.red) / delta + 2f
        else -> (color.red - color.green) / delta + 4f
    }
    return (sector * 60f).mod(360f)
}

private fun lerpHue(from: Float, to: Float, fraction: Float): Float {
    val turn = ((to - from + 540f).mod(360f)) - 180f
    return (from + turn * fraction).mod(360f)
}

private fun hslColor(hue: Float, saturation: Float, lightness: Float, alpha: Float): Color {
    val chroma = (1f - abs(2f * lightness - 1f)) * saturation
    val sector = hue / 60f
    val second = chroma * (1f - abs(sector.mod(2f) - 1f))
    val (red, green, blue) = when (sector.toInt()) {
        0 -> Triple(chroma, second, 0f)
        1 -> Triple(second, chroma, 0f)
        2 -> Triple(0f, chroma, second)
        3 -> Triple(0f, second, chroma)
        4 -> Triple(second, 0f, chroma)
        else -> Triple(chroma, 0f, second)
    }
    val floor = lightness - chroma / 2f
    return Color(
        (red + floor).coerceIn(0f, 1f),
        (green + floor).coerceIn(0f, 1f),
        (blue + floor).coerceIn(0f, 1f),
        alpha
    )
}
