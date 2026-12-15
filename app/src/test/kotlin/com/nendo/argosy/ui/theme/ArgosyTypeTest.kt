package com.nendo.argosy.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.nendo.argosy.ui.theme.generated.TypographyTokens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArgosyTypeTest {

    private val customDisplay = FontFamily.Serif
    private val customBody = FontFamily.Cursive
    private val allowedWeights = setOf(FontWeight.Normal, FontWeight.SemiBold, FontWeight.Bold)

    private fun ArgosyType.displaySteps() = listOf(hero, screenTitle, sectionTitle)

    private fun ArgosyType.bodySteps() = listOf(row, body, fact, caption, groupHeader)

    private fun ArgosyType.all() = displaySteps() + bodySteps()

    private fun Typography.displaySlots() = listOf(
        displayLarge, displayMedium, displaySmall,
        headlineLarge, headlineMedium, headlineSmall,
        titleLarge, titleMedium, titleSmall
    )

    private fun Typography.bodySlots() = listOf(
        bodyLarge, bodyMedium, bodySmall,
        labelLarge, labelMedium, labelSmall
    )

    private fun Typography.all() = displaySlots() + bodySlots()

    private fun assertSameMetrics(expected: TextStyle, actual: TextStyle) {
        assertEquals(expected.fontSize, actual.fontSize)
        assertEquals(expected.lineHeight, actual.lineHeight)
    }

    @Test
    fun `the seven steps carry the scale's sizes`() {
        val type = argosyTypeSet(CustomFontFamilies()).named

        assertEquals(40.sp, type.hero.fontSize)
        assertEquals(26.sp, type.screenTitle.fontSize)
        assertEquals(22.sp, type.sectionTitle.fontSize)
        assertEquals(17.sp, type.row.fontSize)
        assertEquals(15.sp, type.body.fontSize)
        assertEquals(13.sp, type.fact.fontSize)
        assertEquals(12.sp, type.caption.fontSize)
    }

    @Test
    fun `no step and no Material slot is below the floor at the default scale`() {
        val set = argosyTypeSet(CustomFontFamilies())
        val floor = TypographyTokens.caption.fontSize

        (set.named.all() + set.material.all()).forEach { style ->
            assertTrue(
                "${style.fontSize} is below $floor",
                style.fontSize.value >= floor.value
            )
        }
    }

    @Test
    fun `only normal, semibold and bold are used`() {
        val set = argosyTypeSet(CustomFontFamilies())

        (set.named.all() + set.material.all()).forEach { style ->
            assertTrue("${style.fontWeight} is outside the three weights", style.fontWeight in allowedWeights)
        }
    }

    @Test
    fun `the bundled sans carries everything but the fact line, which is the mono`() {
        val set = argosyTypeSet(CustomFontFamilies())

        assertEquals(ArgosyFonts.Mono, set.named.fact.fontFamily)
        (set.named.all() - set.named.fact).forEach { assertEquals(ArgosyFonts.Sans, it.fontFamily) }
        set.material.all().forEach { assertEquals(ArgosyFonts.Sans, it.fontFamily) }
    }

    @Test
    fun `fact lines add no letter spacing and the group header adds some`() {
        val type = argosyTypeSet(CustomFontFamilies()).named

        assertEquals(0.sp, type.fact.letterSpacing)
        assertTrue(type.groupHeader.letterSpacing.value > 0f)
    }

    @Test
    fun `each Material slot sits on its step`() {
        val set = argosyTypeSet(CustomFontFamilies())
        val named = set.named
        val material = set.material

        listOf(material.displayLarge, material.displayMedium, material.displaySmall)
            .forEach { assertSameMetrics(named.hero, it) }
        listOf(material.headlineLarge, material.headlineMedium)
            .forEach { assertSameMetrics(named.screenTitle, it) }
        listOf(material.headlineSmall, material.titleLarge)
            .forEach { assertSameMetrics(named.sectionTitle, it) }
        listOf(material.titleMedium, material.bodyLarge)
            .forEach { assertSameMetrics(named.row, it) }
        listOf(material.titleSmall, material.bodyMedium, material.labelLarge)
            .forEach { assertSameMetrics(named.body, it) }
        listOf(material.bodySmall, material.labelMedium)
            .forEach { assertSameMetrics(named.fact, it) }
        assertSameMetrics(named.caption, material.labelSmall)
    }

    @Test
    fun `a custom display font reaches the display steps and slots and nothing else`() {
        val set = argosyTypeSet(CustomFontFamilies(display = customDisplay))

        set.named.displaySteps().forEach { assertEquals(customDisplay, it.fontFamily) }
        set.material.displaySlots().forEach { assertEquals(customDisplay, it.fontFamily) }
        assertEquals(ArgosyFonts.Mono, set.named.fact.fontFamily)
        (set.named.bodySteps() - set.named.fact).forEach { assertEquals(ArgosyFonts.Sans, it.fontFamily) }
        set.material.bodySlots().forEach { assertEquals(ArgosyFonts.Sans, it.fontFamily) }
    }

    @Test
    fun `a custom body font reaches the body steps and slots and replaces the mono on fact lines`() {
        val set = argosyTypeSet(CustomFontFamilies(body = customBody))

        set.named.bodySteps().forEach { assertEquals(customBody, it.fontFamily) }
        set.material.bodySlots().forEach { assertEquals(customBody, it.fontFamily) }
        set.named.displaySteps().forEach { assertEquals(ArgosyFonts.Sans, it.fontFamily) }
        set.material.displaySlots().forEach { assertEquals(ArgosyFonts.Sans, it.fontFamily) }
    }

    @Test
    fun `the display scale multiplies size and line height on the display side only`() {
        val base = argosyTypeSet(CustomFontFamilies())
        val scaled = argosyTypeSet(CustomFontFamilies(), displayScale = 150)

        assertEquals(60.sp, scaled.named.hero.fontSize)
        assertEquals(base.named.hero.lineHeight * 1.5f, scaled.named.hero.lineHeight)
        assertEquals(60.sp, scaled.material.displayLarge.fontSize)
        assertEquals(base.material.titleSmall.fontSize * 1.5f, scaled.material.titleSmall.fontSize)
        assertEquals(base.named.bodySteps(), scaled.named.bodySteps())
        assertEquals(base.material.bodySlots(), scaled.material.bodySlots())
    }

    @Test
    fun `the body scale multiplies size and line height on the body side only`() {
        val base = argosyTypeSet(CustomFontFamilies())
        val scaled = argosyTypeSet(CustomFontFamilies(), bodyScale = 50)

        assertEquals(6.5.sp, scaled.named.fact.fontSize)
        assertEquals(base.named.fact.lineHeight * 0.5f, scaled.named.fact.lineHeight)
        assertEquals(6.sp, scaled.named.groupHeader.fontSize)
        assertEquals(6.5.sp, scaled.material.bodySmall.fontSize)
        assertEquals(base.material.labelSmall.fontSize * 0.5f, scaled.material.labelSmall.fontSize)
        assertEquals(base.named.displaySteps(), scaled.named.displaySteps())
        assertEquals(base.material.displaySlots(), scaled.material.displaySlots())
    }

    @Test
    fun `default inputs pass the tokens through untouched`() {
        val set = argosyTypeSet(CustomFontFamilies())

        assertEquals(TypographyTokens.Material3, set.material)
        assertEquals(TypographyTokens.hero, set.named.hero)
        assertEquals(TypographyTokens.fact, set.named.fact)
        assertEquals(TypographyTokens.groupHeader, set.named.groupHeader)
    }
}
