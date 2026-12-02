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

    private fun chroma(color: Color): Float =
        maxOf(color.red, color.green, color.blue) - minOf(color.red, color.green, color.blue)

    private companion object {
        const val ALPHA_TOLERANCE = 0.01f
        const val CHANNEL_TOLERANCE = 0.01f
    }
}
