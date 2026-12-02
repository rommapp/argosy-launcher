package com.nendo.argosy.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import kotlin.math.abs
import kotlin.math.ceil

private val Defaults = ComponentDefaults.CoverGlow

/**
 * What a cover glow draws: an opaque [base] filling the area, and one colour per orb with the orb's
 * centre alpha already applied.
 */
data class CoverGlowPalette(val base: Color, val orbs: List<Color>)

/**
 * Expands a cover's sampled colours into [orbCount] orbs over a base tinted by the dominant seed.
 * The dominant seed, the first of [coverGlowSeedOrder], owns the largest orbs; the others take the
 * smaller ones. Each orb keeps most of its seed's lightness and saturation and shifts its hue by a
 * few degrees. Empty [seeds] means the cover gave nothing to sample; [fallback], a theme colour, then
 * stands in desaturated.
 */
fun coverGlowPalette(
    seeds: List<Color>,
    fallback: Color,
    isDarkTheme: Boolean,
    orbCount: Int = Defaults.orbCount
): CoverGlowPalette {
    val fromCover = seeds.isNotEmpty()
    val sources = coverGlowSeedOrder(seeds.ifEmpty { listOf(fallback) }).map { it.toHsl() }
    val saturationScale = if (fromCover) 1f else Defaults.fallbackSaturationRatio
    val floor = if (isDarkTheme) Defaults.orbLightnessMinDark else Defaults.orbLightnessMinLight
    val ceiling = if (isDarkTheme) Defaults.orbLightnessMaxDark else Defaults.orbLightnessMaxLight
    val alpha = if (isDarkTheme) Defaults.orbAlphaDark else Defaults.orbAlphaLight
    val count = orbCount.coerceAtLeast(1)
    val seedIndices = coverGlowOrbSeedIndices(count, sources.size)
    val orbs = List(count) { index ->
        val seed = sources[seedIndices[index]]
        val hue = (seed.hue + Defaults.hueShiftsDegrees.coverGlowCyclic(index)).mod(DEGREES_PER_TURN)
        val saturation = (seed.saturation * saturationScale).coerceIn(0f, Defaults.orbSaturationMaxRatio)
        val anchored = floor + (ceiling - floor) * seed.lightness
        val kept = (anchored + (seed.lightness - anchored) * Defaults.orbLightnessKeepRatio).coerceIn(floor, ceiling)
        val step = Defaults.lightnessSteps.coverGlowCyclic(index)
        val stepped = if (kept + step in floor..ceiling) kept + step else kept - step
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

internal fun coverGlowSeedOrder(seeds: List<Color>): List<Color> =
    seeds.withIndex()
        .sortedByDescending { (rank, seed) -> coverGlowSeedScore(seed, rank) }
        .map { it.value }

internal fun coverGlowSeedScore(seed: Color, rank: Int): Float {
    val weights = Defaults.seedRankWeights
    val weight = if (weights.isEmpty()) 1f else weights[rank.coerceIn(0, weights.size - 1)]
    val chroma = maxOf(seed.red, seed.green, seed.blue) - minOf(seed.red, seed.green, seed.blue)
    val hue = seed.toHsl().hue
    val warm = chroma > 0f &&
        (hue <= Defaults.warmHueMaxDegrees || hue >= Defaults.warmHueWrapDegrees)
    return weight * chroma * if (warm) 1f + Defaults.warmHueBonusRatio else 1f
}

internal fun coverGlowOrbSeedIndices(orbCount: Int, seedCount: Int): List<Int> {
    val bySize = (0 until orbCount).sortedByDescending { Defaults.orbRadiusRatios.coverGlowCyclic(it) }
    val dominantCount = ceil(orbCount * Defaults.dominantOrbShareRatio).toInt().coerceIn(1, orbCount)
    val seeds = IntArray(orbCount)
    bySize.forEachIndexed { rank, orb ->
        seeds[orb] = when {
            rank < dominantCount || seedCount <= 1 -> 0
            else -> 1 + (rank - dominantCount).mod(seedCount - 1)
        }
    }
    return seeds.toList()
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
