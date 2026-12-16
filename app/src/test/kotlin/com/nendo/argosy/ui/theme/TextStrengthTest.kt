package com.nendo.argosy.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import com.nendo.argosy.ui.theme.generated.ColorTokens
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val ALPHA_TOLERANCE = 0.005f

class TextStrengthTest {

    private val readable = ComponentDefaults.Launcher.accentInkContrastRatio
    private val themes = listOf(argosyThemeTokens(isDark = true), argosyThemeTokens(isDark = false))

    private fun onRow(text: Color, theme: ArgosyThemeTokens): Float =
        contrastRatio(text.compositeOver(theme.surfaceRaised), theme.surfaceRaised)

    @Test
    fun `the four strengths sit at the token opacities`() {
        themes.forEach { theme ->
            assertEquals(ColorTokens.Text.primaryAlpha, theme.textPrimary.alpha, ALPHA_TOLERANCE)
            assertEquals(ColorTokens.Text.secondaryAlpha, theme.textSecondary.alpha, ALPHA_TOLERANCE)
            assertEquals(ColorTokens.Text.faintAlpha, theme.textFaint.alpha, ALPHA_TOLERANCE)
            assertEquals(ColorTokens.Text.disabledAlpha, theme.textDisabled.alpha, ALPHA_TOLERANCE)
        }
    }

    @Test
    fun `the token opacities are one hundred, eighty-five, seventy and forty percent`() {
        assertEquals(1f, ColorTokens.Text.primaryAlpha, 0f)
        assertEquals(0.85f, ColorTokens.Text.secondaryAlpha, 0f)
        assertEquals(0.7f, ColorTokens.Text.faintAlpha, 0f)
        assertEquals(0.4f, ColorTokens.Text.disabledAlpha, 0f)
    }

    @Test
    fun `every strength is the one text colour`() {
        themes.forEach { theme ->
            val opaque = theme.textPrimary.copy(alpha = 1f)
            listOf(theme.textSecondary, theme.textFaint, theme.textDisabled).forEach { strength ->
                assertEquals(opaque, strength.copy(alpha = 1f))
            }
        }
    }

    @Test
    fun `primary, secondary and faint text read on a row in both themes`() {
        themes.forEach { theme ->
            listOf(theme.textPrimary, theme.textSecondary, theme.textFaint).forEach { strength ->
                val ratio = onRow(strength, theme)
                assertTrue("dark ${theme.isDark} alpha ${strength.alpha} is $ratio:1", ratio >= readable)
            }
        }
    }

    @Test
    fun `disabled is the one strength that does not read on a row`() {
        themes.forEach { theme ->
            assertTrue(onRow(theme.textDisabled, theme) < readable)
        }
    }

    @Test
    fun `each strength is fainter than the one above it`() {
        themes.forEach { theme ->
            val ratios = listOf(theme.textPrimary, theme.textSecondary, theme.textFaint, theme.textDisabled)
                .map { onRow(it, theme) }

            assertEquals(ratios.sortedDescending(), ratios)
        }
    }
}
