package com.nendo.argosy.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.nendo.argosy.ui.theme.generated.ColorTokens
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private val PALE_TEAL = Color(0xFF40C6D6)
private val DEEP_NAVY = Color(0xFF102040)
private val NEAR_WHITE = Color(0xFFF3F4F8)
private val LIGHT_GREY = Color(0xFFE0E2E8)

class AccentInkTest {

    private val target = ComponentDefaults.Launcher.accentInkContrastRatio

    @Test
    fun `a pale accent darkens until it reads on every light ground`() {
        val ink = accentInkOn(PALE_TEAL, listOf(NEAR_WHITE, LIGHT_GREY))

        assertTrue(contrastRatio(ink, NEAR_WHITE) >= target)
        assertTrue(contrastRatio(ink, LIGHT_GREY) >= target)
        assertTrue(ink.luminance() < PALE_TEAL.luminance())
    }

    @Test
    fun `an accent that already reads is left as it is`() {
        assertEquals(DEEP_NAVY, accentInkOn(DEEP_NAVY, listOf(NEAR_WHITE, LIGHT_GREY)))
    }

    @Test
    fun `the darkest ground decides how far the accent darkens`() {
        val onWhite = accentInkOn(PALE_TEAL, listOf(NEAR_WHITE))
        val onBoth = accentInkOn(PALE_TEAL, listOf(NEAR_WHITE, LIGHT_GREY))

        assertTrue(onBoth.luminance() <= onWhite.luminance())
    }

    @Test
    fun `a ground nothing can read on ends at black`() {
        assertEquals(0f, accentInkOn(PALE_TEAL, listOf(Color(0xFF555555))).luminance(), 0.001f)
    }

    @Test
    fun `a dark theme lightens a caller tint by the focus label ratio`() {
        val dark = argosyThemeTokens(isDark = true)
        val destructiveRed = ColorTokens.Domain.difficulty

        assertEquals(
            lerp(destructiveRed, Color.White, ComponentDefaults.Launcher.focusLabelLightenRatio),
            dark.focusLabelFor(destructiveRed, DEEP_NAVY)
        )
        assertEquals(dark.focusLabel, dark.focusLabelFor(dark.focusAccent, DEEP_NAVY))
    }

    @Test
    fun `a light theme darkens the destructive red until it reads on its focused ground`() {
        val light = argosyThemeTokens(isDark = false)
        val destructiveRed = ColorTokens.Domain.difficulty
        val ground = destructiveRed.copy(alpha = 0.2f).compositeOver(light.surfaceElevated)

        assertTrue(contrastRatio(light.focusLabelFor(destructiveRed, ground), ground) >= target)
    }

    @Test
    fun `a light theme darkens a pale teal until it reads on a light ground`() {
        val light = argosyThemeTokens(isDark = false)
        val label = light.focusLabelFor(PALE_TEAL, LIGHT_GREY)

        assertTrue(contrastRatio(label, LIGHT_GREY) >= target)
        assertTrue(label.luminance() < PALE_TEAL.luminance())
    }

    @Test
    fun `contrast is symmetric and spans one to twenty-one`() {
        assertEquals(contrastRatio(PALE_TEAL, NEAR_WHITE), contrastRatio(NEAR_WHITE, PALE_TEAL), 0.0001f)
        assertEquals(1f, contrastRatio(NEAR_WHITE, NEAR_WHITE), 0.0001f)
        assertEquals(21f, contrastRatio(Color.Black, Color.White), 0.01f)
    }
}
