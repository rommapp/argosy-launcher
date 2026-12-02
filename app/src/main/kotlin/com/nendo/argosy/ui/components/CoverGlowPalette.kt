package com.nendo.argosy.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import kotlin.math.abs

private val Defaults = ComponentDefaults.CoverGlow

/**
 * What a cover glow draws: an opaque [base] filling the area, and one colour per orb with the orb's
 * centre alpha already applied.
 */
data class CoverGlowPalette(val base: Color, val orbs: List<Color>)

/**
 * Expands a cover's sampled colours into [orbCount] orbs, each a hue and lightness variation of one
 * seed, over a base tinted by the first seed. Empty [seeds] means the cover gave nothing to sample;
 * [fallback], a theme colour, then stands in desaturated.
 */
fun coverGlowPalette(
    seeds: List<Color>,
    fallback: Color,
    isDarkTheme: Boolean,
    orbCount: Int = Defaults.orbCount
): CoverGlowPalette {
    val fromCover = seeds.isNotEmpty()
    val sources = seeds.ifEmpty { listOf(fallback) }.map { it.toHsl() }
    val saturationScale = if (fromCover) 1f else Defaults.fallbackSaturationRatio
    val floor = if (isDarkTheme) Defaults.orbLightnessMinDark else Defaults.orbLightnessMinLight
    val ceiling = if (isDarkTheme) Defaults.orbLightnessMaxDark else Defaults.orbLightnessMaxLight
    val alpha = if (isDarkTheme) Defaults.orbAlphaDark else Defaults.orbAlphaLight
    val orbs = List(orbCount.coerceAtLeast(1)) { index ->
        val seed = sources[index.mod(sources.size)]
        val hue = (seed.hue + Defaults.hueShiftsDegrees.coverGlowCyclic(index)).mod(DEGREES_PER_TURN)
        val saturation = (seed.saturation * saturationScale).coerceIn(0f, Defaults.orbSaturationMaxRatio)
        val anchored = floor + (ceiling - floor) * seed.lightness
        val step = Defaults.lightnessSteps.coverGlowCyclic(index)
        val stepped = if (anchored + step in floor..ceiling) anchored + step else anchored - step
        Color.hsl(hue, saturation, stepped.coerceIn(floor, ceiling), alpha)
    }
    val tint = sources.first()
    val base = Color.hsl(
        hue = tint.hue,
        saturation = (tint.saturation * saturationScale * Defaults.baseSaturationRatio).coerceIn(0f, 1f),
        lightness = if (isDarkTheme) Defaults.baseLightnessDark else Defaults.baseLightnessLight
    )
    return CoverGlowPalette(base, orbs)
}

/**
 * The palette [fraction] of the way from this one to [other], orb by orb. Orbs [other] has and this
 * one lacks fade in from transparent.
 */
fun CoverGlowPalette.lerpTo(other: CoverGlowPalette, fraction: Float): CoverGlowPalette {
    val t = fraction.coerceIn(0f, 1f)
    return CoverGlowPalette(
        base = lerp(base, other.base, t),
        orbs = other.orbs.mapIndexed { index, target ->
            lerp(orbs.getOrElse(index) { target.copy(alpha = 0f) }, target, t)
        }
    )
}

private const val DEGREES_PER_TURN = 360f

internal fun List<Float>.coverGlowCyclic(index: Int): Float = if (isEmpty()) 0f else this[index.mod(size)]

private class Hsl(val hue: Float, val saturation: Float, val lightness: Float)

private fun Color.toHsl(): Hsl {
    val max = maxOf(red, green, blue)
    val min = minOf(red, green, blue)
    val lightness = (max + min) / 2f
    val chroma = max - min
    if (chroma <= 0f) return Hsl(0f, 0f, lightness)
    val saturation = chroma / (1f - abs(2f * lightness - 1f))
    val sector = when (max) {
        red -> ((green - blue) / chroma).mod(6f)
        green -> (blue - red) / chroma + 2f
        else -> (red - green) / chroma + 4f
    }
    return Hsl((sector * 60f).mod(DEGREES_PER_TURN), saturation.coerceIn(0f, 1f), lightness.coerceIn(0f, 1f))
}
