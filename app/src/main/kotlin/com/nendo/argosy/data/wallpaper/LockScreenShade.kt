package com.nendo.argosy.data.wallpaper

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

internal const val READABLE_CONTRAST = 4.5f
internal const val LARGE_TEXT_CONTRAST = 3f
private const val CONTRAST_OFFSET = 0.05f
private const val BRIGHT_END = 0.85f
private const val SHADE_STEP = 0.02f
private const val FULL_UNTIL = 0.55f
private const val HUE_BINS = 24
private const val HUE_DEGREES = 360f
private const val MIN_HUE_SATURATION = 0.2f
private const val MIN_HUE_VALUE = 0.15f
private const val MIN_HUE_SHARE = 0.02f
private const val LINE_SATURATION = 0.88f
private const val LINE_LIGHTNESS = 0.78f
private const val OPAQUE_ALPHA = 128
private const val BYTE = 0xFF
private const val BYTE_MAX = 255f
private const val OPAQUE = BYTE shl 24
internal const val WHITE = -1

internal data class Shade(
    val centerX: Float,
    val centerY: Float,
    val radiusX: Float,
    val radiusY: Float,
    val alpha: Float
) {
    fun strengthAt(x: Float, y: Float): Float {
        val dx = (x - centerX) / radiusX
        val dy = (y - centerY) / radiusY
        return strengthAtRadius(sqrt(dx * dx + dy * dy))
    }

    companion object {
        val stops = floatArrayOf(0f, FULL_UNTIL, 1f)

        fun strengthAtRadius(radius: Float): Float = when {
            radius <= FULL_UNTIL -> 1f
            radius >= 1f -> 0f
            else -> (1f - radius) / (1f - FULL_UNTIL)
        }
    }
}

internal class Backdrop(val colors: IntArray, val strength: FloatArray)

internal data class ShadeNeed(val alpha: Float, val readable: Boolean)

internal object LockScreenShading {

    fun luminance(argb: Int): Float =
        0.2126f * linear(red(argb) / BYTE_MAX) +
            0.7152f * linear(green(argb) / BYTE_MAX) +
            0.0722f * linear(blue(argb) / BYTE_MAX)

    fun averageLuminance(colors: IntArray): Float? {
        val solid = colors.filter { (it ushr 24) >= OPAQUE_ALPHA }
        if (solid.isEmpty()) return null
        return (solid.sumOf { luminance(it).toDouble() } / solid.size).toFloat()
    }

    fun weakestReadable(
        inkLuminance: Float,
        behind: Backdrop,
        maxAlpha: Float,
        minContrast: Float = READABLE_CONTRAST
    ): ShadeNeed {
        var step = 0
        while (true) {
            val alpha = min(step * SHADE_STEP, maxAlpha)
            if (contrast(inkLuminance, brightEnd(behind, alpha)) >= minContrast) return ShadeNeed(alpha, readable = true)
            if (alpha >= maxAlpha) return ShadeNeed(maxAlpha, readable = false)
            step++
        }
    }

    fun tintOfStrongestHue(colors: IntArray): Int {
        if (colors.isEmpty()) return WHITE
        val weight = FloatArray(HUE_BINS)
        val hueSum = FloatArray(HUE_BINS)
        for (color in colors) {
            val (hue, saturation, value) = hsv(color)
            if (saturation < MIN_HUE_SATURATION || value < MIN_HUE_VALUE) continue
            val bin = (hue / HUE_DEGREES * HUE_BINS).toInt().coerceIn(0, HUE_BINS - 1)
            weight[bin] += saturation * value
            hueSum[bin] += hue * saturation * value
        }
        val top = weight.indices.maxByOrNull { weight[it] } ?: return WHITE
        if (weight[top] / colors.size < MIN_HUE_SHARE) return WHITE
        return hslToArgb(hueSum[top] / weight[top], LINE_SATURATION, LINE_LIGHTNESS)
    }

    private fun contrast(ink: Float, behind: Float): Float = (ink + CONTRAST_OFFSET) / (behind + CONTRAST_OFFSET)

    private fun brightEnd(behind: Backdrop, alpha: Float): Float {
        if (behind.colors.isEmpty()) return 0f
        val shaded = FloatArray(behind.colors.size) { index ->
            luminance(darken(behind.colors[index], alpha * behind.strength[index]))
        }
        shaded.sort()
        return shaded[((shaded.size - 1) * BRIGHT_END).roundToInt()]
    }

    private fun darken(argb: Int, alpha: Float): Int {
        val keep = 1f - alpha
        return pack(red(argb) * keep, green(argb) * keep, blue(argb) * keep)
    }

    private fun hsv(argb: Int): Triple<Float, Float, Float> {
        val r = red(argb) / BYTE_MAX
        val g = green(argb) / BYTE_MAX
        val b = blue(argb) / BYTE_MAX
        val high = max(r, max(g, b))
        val range = high - min(r, min(g, b))
        if (range == 0f) return Triple(0f, 0f, high)
        val sector = when (high) {
            r -> ((g - b) / range).mod(6f)
            g -> (b - r) / range + 2f
            else -> (r - g) / range + 4f
        }
        return Triple(sector * 60f, range / high, high)
    }

    private fun hslToArgb(hue: Float, saturation: Float, lightness: Float): Int {
        val chroma = (1f - abs(2f * lightness - 1f)) * saturation
        val sector = hue / 60f
        val second = chroma * (1f - abs(sector.mod(2f) - 1f))
        val base = lightness - chroma / 2f
        val (r, g, b) = when (sector.toInt()) {
            0 -> Triple(chroma, second, 0f)
            1 -> Triple(second, chroma, 0f)
            2 -> Triple(0f, chroma, second)
            3 -> Triple(0f, second, chroma)
            4 -> Triple(second, 0f, chroma)
            else -> Triple(chroma, 0f, second)
        }
        return pack((r + base) * BYTE_MAX, (g + base) * BYTE_MAX, (b + base) * BYTE_MAX)
    }

    private fun linear(channel: Float): Float =
        if (channel <= 0.04045f) channel / 12.92f else ((channel + 0.055f) / 1.055f).pow(2.4f)

    private fun red(argb: Int): Int = (argb shr 16) and BYTE

    private fun green(argb: Int): Int = (argb shr 8) and BYTE

    private fun blue(argb: Int): Int = argb and BYTE

    private fun pack(red: Float, green: Float, blue: Float): Int =
        OPAQUE or (channel(red) shl 16) or (channel(green) shl 8) or channel(blue)

    private fun channel(value: Float): Int = value.roundToInt().coerceIn(0, BYTE)
}
