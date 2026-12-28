package com.nendo.argosy.ui.theme

import androidx.compose.ui.graphics.Color
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

private const val MIN_CONTRAST = 3.0
private const val LIGHTNESS_STEP = 0.01
private const val DEGREES_PER_SIXTH = 60.0

private class Channels(val red: Int, val green: Int, val blue: Int) {
    val luminance: Double = 0.2126 * linear(red) + 0.7152 * linear(green) + 0.0722 * linear(blue)

    private fun linear(channel: Int): Double {
        val share = channel / 255.0
        return if (share <= 0.04045) share / 12.92 else ((share + 0.055) / 1.055).pow(2.4)
    }

    fun contrastWith(other: Channels): Double {
        val low = minOf(luminance, other.luminance)
        val high = maxOf(luminance, other.luminance)
        return (high + 0.05) / (low + 0.05)
    }
}

private fun channelsOf(color: Color) = Channels(
    red = (color.red * 255).roundToInt(),
    green = (color.green * 255).roundToInt(),
    blue = (color.blue * 255).roundToInt()
)

/**
 * [accent] made visible on every one of [grounds]: its hue and saturation stay, and its lightness
 * moves 1% at a time towards [ink] until the contrast with each ground is 3:1 or more. An accent
 * that already has it stays as it is.
 */
fun accentSafe(accent: Color, ink: Color, grounds: List<Color>): Color {
    val (r, g, b) = channelsOf(accent).let { Triple(it.red / 255.0, it.green / 255.0, it.blue / 255.0) }
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val span = max - min
    var light = (max + min) / 2
    val strength = if (span > 0) span / (1 - abs(2 * light - 1)) else 0.0
    val hue = when {
        span <= 0 -> 0.0
        max == r -> DEGREES_PER_SIXTH * (((g - b) / span + 6) % 6)
        max == g -> DEGREES_PER_SIXTH * ((b - r) / span + 2)
        else -> DEGREES_PER_SIXTH * ((r - g) / span + 4)
    }
    val black = Channels(0, 0, 0)
    val solidGrounds = grounds.map(::channelsOf)
    val isLighter = channelsOf(ink).contrastWith(black) > solidGrounds.first().contrastWith(black)
    while (true) {
        val mix = fromHsl(hue, strength, light.coerceIn(0.0, 1.0))
        if (light <= 0 || light >= 1 || solidGrounds.all { mix.contrastWith(it) >= MIN_CONTRAST }) {
            return Color(mix.red, mix.green, mix.blue)
        }
        light += if (isLighter) LIGHTNESS_STEP else -LIGHTNESS_STEP
    }
}

private fun fromHsl(hue: Double, saturation: Double, light: Double): Channels {
    val chroma = saturation * (1 - abs(2 * light - 1))
    fun channel(offset: Int): Int {
        val k = (offset + hue / 30) % 12
        return (255 * (light - chroma / 2 * minOf(k - 3, 9 - k, 1.0).coerceAtLeast(-1.0))).roundToInt()
    }
    return Channels(channel(0), channel(8), channel(4))
}
