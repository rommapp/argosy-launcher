package com.nendo.argosy.ui.components

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverGlowPaletteTest {

    private val red = Color(0xFFD03020)
    private val blue = Color(0xFF2040D0)
    private val teal = Color(0xFF20A0A0)
    private val grey = Color(0xFF808080)
    private val white = Color(0xFFFFFFFF)
    private val black = Color(0xFF000000)
    private val themePrimary = Color(0xFF5060E0)

    @Test
    fun producesOneColourPerOrb() {
        assertEquals(5, coverGlowPalette(listOf(red, teal), themePrimary, true, orbCount = 5).orbs.size)
        assertEquals(3, coverGlowPalette(listOf(red, teal), themePrimary, true, orbCount = 3).orbs.size)
        assertEquals(
            ComponentDefaults.CoverGlow.orbCount,
            coverGlowPalette(listOf(red, teal), themePrimary, false).orbs.size
        )
    }

    @Test
    fun monochromeCoversStillGiveDistinctOrbs() {
        listOf(grey, white, black, red).forEach { seed ->
            listOf(true, false).forEach { dark ->
                val orbs = coverGlowPalette(listOf(seed, seed), themePrimary, dark).orbs
                assertTrue("$seed dark=$dark gave ${orbs.distinct().size} distinct", orbs.distinct().size > 1)
            }
        }
    }

    @Test
    fun darkBaseIsDarkerThanEveryOrbAndTintedByTheCover() {
        val palette = coverGlowPalette(listOf(red, teal), themePrimary, isDarkTheme = true)
        val darkestOrb = palette.orbs.minOf { it.copy(alpha = 1f).luminance() }
        assertTrue(palette.base.luminance() < darkestOrb)
        assertTrue(palette.base.red > palette.base.blue)
        assertEquals(1f, palette.base.alpha)
    }

    @Test
    fun lightBaseIsLighterThanEveryOrb() {
        val palette = coverGlowPalette(listOf(blue, teal), themePrimary, isDarkTheme = false)
        val lightestOrb = palette.orbs.maxOf { it.copy(alpha = 1f).luminance() }
        assertTrue(palette.base.luminance() > lightestOrb)
    }

    @Test
    fun emptyExtractionFallsBackToAMutedThemeColour() {
        val fromTheme = coverGlowPalette(emptyList(), themePrimary, isDarkTheme = true)
        val fromCover = coverGlowPalette(listOf(themePrimary), themePrimary, isDarkTheme = true)
        assertEquals(fromCover.orbs.size, fromTheme.orbs.size)
        assertTrue(fromTheme.orbs.distinct().size > 1)
        fromTheme.orbs.zip(fromCover.orbs).forEach { (muted, vivid) ->
            assertTrue(chroma(muted) < chroma(vivid))
        }
    }

    @Test
    fun orbsCarryTheThemeAlpha() {
        coverGlowPalette(listOf(red), themePrimary, isDarkTheme = true).orbs.forEach {
            assertEquals(ComponentDefaults.CoverGlow.orbAlphaDark, it.alpha, ALPHA_TOLERANCE)
        }
        coverGlowPalette(listOf(red), themePrimary, isDarkTheme = false).orbs.forEach {
            assertEquals(ComponentDefaults.CoverGlow.orbAlphaLight, it.alpha, ALPHA_TOLERANCE)
        }
    }

    @Test
    fun lerpEndsAtEachPalette() {
        val a = coverGlowPalette(listOf(red), themePrimary, true)
        val b = coverGlowPalette(listOf(blue), themePrimary, true)
        assertPaletteClose(a, a.lerpTo(b, 0f))
        assertPaletteClose(b, a.lerpTo(b, 1f))
        assertNotEquals(a.orbs, a.lerpTo(b, 0.5f).orbs)
    }

    private fun assertPaletteClose(expected: CoverGlowPalette, actual: CoverGlowPalette) {
        assertColorClose(expected.base, actual.base)
        assertEquals(expected.orbs.size, actual.orbs.size)
        expected.orbs.zip(actual.orbs).forEach { (e, a) -> assertColorClose(e, a) }
    }

    private fun assertColorClose(expected: Color, actual: Color) {
        assertEquals(expected.red, actual.red, CHANNEL_TOLERANCE)
        assertEquals(expected.green, actual.green, CHANNEL_TOLERANCE)
        assertEquals(expected.blue, actual.blue, CHANNEL_TOLERANCE)
        assertEquals(expected.alpha, actual.alpha, CHANNEL_TOLERANCE)
    }

    @Test
    fun lerpFadesInOrbsTheStartLacks() {
        val few = coverGlowPalette(listOf(red), themePrimary, true, orbCount = 2)
        val many = coverGlowPalette(listOf(blue), themePrimary, true, orbCount = 4)
        val start = few.lerpTo(many, 0f)
        assertEquals(4, start.orbs.size)
        assertEquals(0f, start.orbs[3].alpha, ALPHA_TOLERANCE)
    }

    @Test
    fun orbPathsCloseOverTheirPeriodAndMoveBetween() {
        val size = Size(1920f, 1080f)
        val count = ComponentDefaults.CoverGlow.orbCount
        repeat(count) { index ->
            val periodMs = (ComponentDefaults.CoverGlow.orbPeriodsSeconds[index] * 1000f).toLong()
            val start = coverGlowOrbCenter(index, count, 0L, size)
            assertEquals(start, coverGlowOrbCenter(index, count, periodMs, size))
            assertNotEquals(start, coverGlowOrbCenter(index, count, periodMs / 3, size))
        }
    }

    @Test
    fun orbsStartApart() {
        val size = Size(1920f, 1080f)
        val count = ComponentDefaults.CoverGlow.orbCount
        val starts = List(count) { coverGlowOrbCenter(it, count, 0L, size) }
        assertEquals(count, starts.distinct().size)
    }

    @Test
    fun orbRadiusIsTheShortSideAtSixteenByNine() {
        assertEquals(1080f, coverGlowOrbRadiusBase(Size(1920f, 1080f)), 1f)
    }

    @Test
    fun orbsCoverTheSameShareOfAFourByThreeScreen() {
        fun share(size: Size): Float {
            val radius = coverGlowOrbRadiusBase(size)
            return radius * radius / (size.width * size.height)
        }
        assertEquals(share(Size(1920f, 1080f)), share(Size(1280f, 960f)), 0.001f)
        assertTrue(coverGlowOrbRadiusBase(Size(1280f, 960f)) < 960f)
    }

    private val skyBlue = Color(0xFF5C94FC)
    private val marioYellow = Color(0xFFFCC010)
    private val marioRed = Color(0xFFE03020)

    @Test
    fun aWarmSaturatedSecondaryOutranksACoolerPrimary() {
        assertEquals(marioYellow, coverGlowSeedOrder(listOf(skyBlue, marioYellow)).first())
        assertEquals(marioRed, coverGlowSeedOrder(listOf(skyBlue, marioRed)).first())
    }

    @Test
    fun theWarmSeedLeadsInEitherExtractionOrder() {
        assertEquals(marioYellow, coverGlowSeedOrder(listOf(marioYellow, skyBlue)).first())
        assertEquals(marioYellow, coverGlowSeedOrder(listOf(skyBlue, marioYellow)).first())
    }

    @Test
    fun equalSeedsKeepExtractionOrder() {
        val first = Color(0xFF3060C0)
        val second = Color(0xFF3060C0)
        assertEquals(listOf(first, second), coverGlowSeedOrder(listOf(first, second)))
        assertEquals(listOf(red, teal), coverGlowSeedOrder(listOf(red, teal)))
    }

    @Test
    fun raisingASeedsChromaNeverDemotesIt() {
        var promoted = false
        (0..10).forEach { step ->
            val grey = 0.5f
            val spread = step / 20f
            val secondary = Color(grey + spread, grey, grey - spread)
            val leads = coverGlowSeedOrder(listOf(skyBlue, secondary)).first() == secondary
            if (promoted) assertTrue("demoted at step $step", leads)
            promoted = promoted || leads
        }
        assertTrue(promoted)
    }

    @Test
    fun marioCoverGlowsYellowAndRedOnTheLargestOrbs() {
        val palette = coverGlowPalette(listOf(skyBlue, marioYellow, marioRed), themePrimary, isDarkTheme = true)
        val bySize = palette.orbs.indices.sortedByDescending {
            ComponentDefaults.CoverGlow.orbRadiusRatios.coverGlowCyclic(it)
        }
        val dominantCount = kotlin.math.ceil(palette.orbs.size * ComponentDefaults.CoverGlow.dominantOrbShareRatio).toInt()
        bySize.take(dominantCount).forEach { orb ->
            val hue = hueOf(palette.orbs[orb])
            assertTrue("orb $orb hue $hue is not yellow", hue in 35f..55f)
        }
        val secondLargestFamily = hueOf(palette.orbs[bySize[dominantCount]])
        assertTrue("next orb hue $secondLargestFamily is not red", secondLargestFamily < 20f || secondLargestFamily > 340f)
        assertTrue(palette.base.red > palette.base.blue)
    }

    @Test
    fun dominantOrbsVaryTheHueByOnlyAFewDegrees() {
        val palette = coverGlowPalette(listOf(marioYellow, skyBlue), themePrimary, isDarkTheme = true)
        val seedIndices = coverGlowOrbSeedIndices(palette.orbs.size, 2)
        val dominantHues = palette.orbs.indices.filter { seedIndices[it] == 0 }.map { hueOf(palette.orbs[it]) }
        val spread = dominantHues.max() - dominantHues.min()
        assertTrue("hue spread $spread", spread <= MAX_DOMINANT_HUE_SPREAD)
    }

    @Test
    fun aBrightSeedKeepsMostOfItsChroma() {
        val palette = coverGlowPalette(listOf(marioYellow), themePrimary, isDarkTheme = true)
        palette.orbs.forEach { orb ->
            assertTrue(
                "orb chroma ${chroma(orb)} vs seed ${chroma(marioYellow)}",
                chroma(orb.copy(alpha = 1f)) >= chroma(marioYellow) * MIN_KEPT_CHROMA_RATIO
            )
        }
    }

    @Test
    fun theLargestOrbsTakeTheDominantSeed() {
        val indices = coverGlowOrbSeedIndices(5, 3)
        val bySize = (0 until 5).sortedByDescending { ComponentDefaults.CoverGlow.orbRadiusRatios.coverGlowCyclic(it) }
        assertEquals(listOf(0, 0, 0, 1, 2), bySize.map { indices[it] })
        assertEquals(List(5) { 0 }, coverGlowOrbSeedIndices(5, 1))
        assertEquals(listOf(0), coverGlowOrbSeedIndices(1, 2))
    }

    private fun hueOf(color: Color): Float {
        val max = maxOf(color.red, color.green, color.blue)
        val min = minOf(color.red, color.green, color.blue)
        val c = max - min
        if (c <= 0f) return 0f
        val sector = when (max) {
            color.red -> ((color.green - color.blue) / c).mod(6f)
            color.green -> (color.blue - color.red) / c + 2f
            else -> (color.red - color.green) / c + 4f
        }
        return (sector * 60f).mod(360f)
    }

    private fun chroma(color: Color): Float =
        maxOf(color.red, color.green, color.blue) - minOf(color.red, color.green, color.blue)

    private companion object {
        const val ALPHA_TOLERANCE = 0.01f
        const val CHANNEL_TOLERANCE = 0.01f
        const val MAX_DOMINANT_HUE_SPREAD = 12f
        const val MIN_KEPT_CHROMA_RATIO = 0.7f
    }
}
