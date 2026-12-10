package com.nendo.argosy.ui.theme

import androidx.compose.ui.graphics.Color
import com.nendo.argosy.ui.theme.generated.ColorTokens
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val LIGHTNESS_TOLERANCE = 0.01f

class ReadableAccentTest {

    private val target = ComponentDefaults.Launcher.accentInkContrastRatio
    private val hues = (0 until 360 step 15).map { it.toFloat() }
    private val saturations = listOf(0.4f, 0.7f, 1f)

    private fun raised(isDark: Boolean): Color =
        if (isDark) ColorTokens.Scheme.Dark.raised else ColorTokens.Scheme.Light.raised

    private fun lightnessOf(color: Color): Float =
        (maxOf(color.red, color.green, color.blue) + minOf(color.red, color.green, color.blue)) / 2f

    private fun everyAccent(isDark: Boolean): List<Triple<Float, Float, Color>> =
        hues.flatMap { hue ->
            saturations.map { saturation ->
                Triple(hue, saturation, readableAccent(Color.hsl(hue, saturation, 0.5f), isDark))
            }
        }

    private fun assertEveryHueReads(isDark: Boolean) {
        val row = raised(isDark)
        everyAccent(isDark).forEach { (hue, saturation, accent) ->
            val onRow = contrastRatio(accent, row)
            val onFocusedRow = contrastRatio(accent, focusedGround(accent, row))
            assertTrue("hue $hue saturation $saturation on the row is $onRow:1", onRow >= target)
            assertTrue("hue $hue saturation $saturation on the focused row is $onFocusedRow:1", onFocusedRow >= target)
        }
    }

    @Test
    fun `every hue reads on the row and the focused row in the dark theme`() {
        assertEveryHueReads(isDark = true)
    }

    @Test
    fun `every hue reads on the row and the focused row in the light theme`() {
        assertEveryHueReads(isDark = false)
    }

    @Test
    fun `a hue that reads at the dark starting lightness keeps it`() {
        val yellow = readableAccent(Color.hsl(55f, 0.7f, 0.5f), isDarkTheme = true)

        assertEquals(ComponentDefaults.Launcher.accentLightnessDark, lightnessOf(yellow), LIGHTNESS_TOLERANCE)
    }

    @Test
    fun `a hue that reads at the light starting lightness keeps it`() {
        val blue = readableAccent(Color.hsl(230f, 0.7f, 0.5f), isDarkTheme = false)

        assertEquals(ComponentDefaults.Launcher.accentLightnessLight, lightnessOf(blue), LIGHTNESS_TOLERANCE)
    }

    @Test
    fun `a blue that vanishes on dark is raised past the starting lightness`() {
        val blue = readableAccent(Color.hsl(240f, 0.7f, 0.5f), isDarkTheme = true)

        assertTrue(lightnessOf(blue) > ComponentDefaults.Launcher.accentLightnessDark + LIGHTNESS_TOLERANCE)
    }

    @Test
    fun `a yellow that vanishes on light is lowered past the starting lightness`() {
        val yellow = readableAccent(Color.hsl(60f, 0.7f, 0.5f), isDarkTheme = false)

        assertTrue(lightnessOf(yellow) < ComponentDefaults.Launcher.accentLightnessLight - LIGHTNESS_TOLERANCE)
    }

    @Test
    fun `the dark theme moves lightness up only, and never past its bound`() {
        everyAccent(isDark = true).forEach { (hue, saturation, accent) ->
            val lightness = lightnessOf(accent)
            assertTrue(
                "hue $hue saturation $saturation is $lightness",
                lightness >= ComponentDefaults.Launcher.accentLightnessDark - LIGHTNESS_TOLERANCE &&
                    lightness <= ComponentDefaults.Launcher.accentLightnessMaxDark + LIGHTNESS_TOLERANCE
            )
        }
    }

    @Test
    fun `the light theme moves lightness down only, and never past its bound`() {
        everyAccent(isDark = false).forEach { (hue, saturation, accent) ->
            val lightness = lightnessOf(accent)
            assertTrue(
                "hue $hue saturation $saturation is $lightness",
                lightness <= ComponentDefaults.Launcher.accentLightnessLight + LIGHTNESS_TOLERANCE &&
                    lightness >= ComponentDefaults.Launcher.accentLightnessMinLight - LIGHTNESS_TOLERANCE
            )
        }
    }

    @Test
    fun `text on the accent reads in both themes`() {
        listOf(true, false).forEach { isDark ->
            everyAccent(isDark).forEach { (hue, saturation, accent) ->
                val tokens = argosyThemeTokens(isDark = isDark, accent = accent)
                val ratio = contrastRatio(tokens.onAccent, accent)
                assertTrue("dark $isDark hue $hue saturation $saturation is $ratio:1", ratio >= target)
            }
        }
    }

    @Test
    fun `text on the accent is dark in the dark theme and white in the light theme`() {
        assertEquals(ColorTokens.Scheme.Dark.onAccent, argosyThemeTokens(isDark = true).onAccent)
        assertEquals(Color.White, argosyThemeTokens(isDark = false).onAccent)
    }

    @Test
    fun `the token accent goes through the same rule as a chosen one`() {
        listOf(true, false).forEach { isDark ->
            val accent = argosyThemeTokens(isDark = isDark).accent

            assertTrue(readsAsAccent(accent, raised(isDark)))
        }
    }
}
