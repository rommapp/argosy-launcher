package com.nendo.argosy.ui.retro

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import com.nendo.argosy.data.preferences.ScreenRoom
import com.nendo.argosy.data.preferences.UiScaleStep
import com.nendo.argosy.domain.model.HomeLayoutKind
import com.nendo.argosy.domain.model.HomeLayoutSettings
import com.nendo.argosy.domain.model.RetroConfig
import com.nendo.argosy.domain.model.RetroCoverColors
import com.nendo.argosy.ui.coil.colorStep
import com.nendo.argosy.ui.coil.fewerColors
import com.nendo.argosy.ui.theme.contrastRatio
import com.nendo.argosy.ui.theme.wearsPixelLook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.roundToInt

class PixelLookTest {

    private val usual = RetroConfig()
    private val families = PixelFamilies(FontFamily.Default, FontFamily.Monospace)
    private val retro = HomeLayoutSettings().choosing(HomeLayoutKind.RETRO)
    private val densities = listOf(1f, 1.5f, 1.8f, 2f, 3f)
    private val accents = listOf(0f, 48f, 120f, 210f, 300f).map { Color.hsl(it, 0.8f, 0.6f) } + Color.Gray

    @Test
    fun `only the 16-bit layout brings the look, and only where it fits`() {
        assertTrue(wearsPixelLook(retro, ScreenRoom()))
        assertFalse(wearsPixelLook(HomeLayoutSettings().choosing(HomeLayoutKind.COLUMNS), ScreenRoom()))
        assertFalse(wearsPixelLook(retro, ScreenRoom(isLandscape = false)))
        assertFalse(wearsPixelLook(retro, ScreenRoom(largestUiScale = UiScaleStep.entries.first())))
    }

    @Test
    fun `every font pixel is a whole number of device pixels`() {
        densities.forEach { density ->
            val type = pixelTypeSet(density, families).named
            listOf(type.hero, type.screenTitle, type.body, type.caption).forEach { assertWhole(it, em = 11, density) }
            assertWhole(type.groupHeader, em = 8, density)
        }
    }

    private fun assertWhole(style: TextStyle, em: Int, density: Float) {
        val step = style.fontSize.value * density / em
        assertTrue("$step at $density", abs(step - step.roundToInt()) < 0.01f && step >= 1f)
    }

    @Test
    fun `titles are never smaller than body text`() {
        densities.forEach { density ->
            val type = pixelTypeSet(density, families).named
            assertTrue(type.screenTitle.fontSize.value >= type.body.fontSize.value)
            assertTrue(type.hero.fontSize.value > type.screenTitle.fontSize.value)
        }
    }

    @Test
    fun `text reads on windows and on the focus bar with any accent`() {
        accents.forEach { accent ->
            val theme = pixelThemeTokens(accent, usual)
            windowBands(accent, usual).forEach { band ->
                assertTrue(contrastRatio(theme.textPrimary, band) > 10f)
                assertTrue(contrastRatio(theme.textSecondary, band) > 6f)
                assertTrue(contrastRatio(theme.accentInk, band) > 7f)
            }
            assertTrue(contrastRatio(theme.focusLabel, retroAccent(accent, usual).fill) > 4.5f)
            assertTrue(contrastRatio(theme.onAccent, theme.accent) > 6f)
        }
    }

    @Test
    fun `text still reads on the lightest windows and at any accent strength`() {
        accents.forEach { accent ->
            listOf(0, 10, 50, 100).forEach { strength ->
                val config = usual.copy(accentStrength = strength, windowShade = 0)
                val theme = pixelThemeTokens(accent, config)
                windowBands(accent, config).forEach { band ->
                    assertTrue(contrastRatio(theme.textPrimary, band) > 7f)
                    assertTrue(contrastRatio(theme.textSecondary, band) > 4.5f)
                    assertTrue(contrastRatio(theme.accentInk, band) > 4.5f)
                }
            }
        }
    }

    @Test
    fun `a higher window shade is darker`() {
        val shades = listOf(0, 40, 100).map { windowBands(accents.first(), usual.copy(windowShade = it)).first().luminance() }

        assertEquals(shades.sortedDescending(), shades)
        assertEquals(3, shades.distinct().size)
    }

    @Test
    fun `no accent strength leaves only greys`() {
        val none = usual.copy(accentStrength = 0)

        (retroAccent(accents.first(), none).ring + windowBands(accents.first(), none)).forEach { assertTrue(isGrey(it)) }
    }

    @Test
    fun `gold signals turn blue beside a gold accent`() {
        val gold = Color.hsl(48f, 0.8f, 0.6f)

        assertEquals(RetroColors.signal, signalFor(Color.hsl(210f, 0.8f, 0.6f), usual))
        assertEquals(RetroColors.signal, signalFor(Color.Gray, usual))
        assertNotEquals(RetroColors.signal, signalFor(gold, usual))
        assertEquals(RetroColors.signal, signalFor(gold, usual.copy(accentStrength = 0)))
    }

    @Test
    fun `an accent from a console has that console's hue`() {
        assertEquals(hueOf(retroSkinFor("gbc").patternHigh), hueOf(consoleAccent("gbc")), 2f)
        assertNotEquals(consoleAccent("gbc"), consoleAccent("arcade"))
    }

    @Test
    fun `pictures get fewer shades the fewer colors are asked for`() {
        fun shades(colors: RetroCoverColors) =
            (0..255).map { fewerColors(it, 0, 0, colorStep(colors)) and 0xFF }.distinct().size

        assertEquals(6, shades(RetroCoverColors.SIXTEEN))
        assertEquals(16, shades(RetroCoverColors.FORTY_EIGHT))
        assertEquals(256, shades(RetroCoverColors.ALL))
        RetroCoverColors.entries.forEach { colors ->
            for (x in 0..3) for (y in 0..3) assertEquals(0xFFFFFFFF.toInt(), fewerColors(-1, x, y, colorStep(colors)))
        }
    }

    @Test
    fun `icon pixels are there or not`() {
        assertEquals(0, hardened(0x20FFFFFF))
        assertEquals(0xFF123456.toInt(), hardened(0x80123456.toInt()))
    }
}
