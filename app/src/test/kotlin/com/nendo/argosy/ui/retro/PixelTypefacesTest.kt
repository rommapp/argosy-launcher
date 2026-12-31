package com.nendo.argosy.ui.retro

import com.nendo.argosy.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class PixelTypefacesTest {

    @Test
    fun `Chinese letters take the form of the app's language`() {
        assertEquals(ChineseForms.SIMPLIFIED, chineseFormsOf(Locale.forLanguageTag("zh-Hans-CN")))
        assertEquals(ChineseForms.SIMPLIFIED, chineseFormsOf(Locale.forLanguageTag("zh")))
        assertEquals(ChineseForms.TRADITIONAL, chineseFormsOf(Locale.forLanguageTag("zh-Hant")))
        assertEquals(ChineseForms.TRADITIONAL, chineseFormsOf(Locale.forLanguageTag("zh-TW")))
        assertEquals(ChineseForms.SIMPLIFIED, chineseFormsOf(Locale.forLanguageTag("zh-Hans-HK")))
        assertEquals(ChineseForms.NONE, chineseFormsOf(Locale.JAPAN))
    }

    @Test
    fun `the forms of the app's language come before the letters every language shares`() {
        listOf(R.font.pixel_ui to R.font.pixel_world_large, R.font.pixel_label to R.font.pixel_world_small).forEach { (font, world) ->
            val none = pixelFontsBehind(font, ChineseForms.NONE)
            listOf(ChineseForms.SIMPLIFIED, ChineseForms.TRADITIONAL).forEach { forms ->
                val fonts = pixelFontsBehind(font, forms)
                assertEquals(none.size + 1, fonts.size)
                assertEquals(fonts.indexOf(world) - 1, fonts.indexOf((fonts - none.toSet()).single()))
            }
        }
    }

    @Test
    fun `no font stands behind itself`() {
        PixelFont.entries.forEach { assertFalse(it.res in pixelFontsBehind(it.res, ChineseForms.NONE)) }
    }

    @Test
    fun `text in the app's languages is drawn in pixels where fonts can stand behind each other`() {
        listOf("Скачать", "ゼルダの伝説", "设置", "下載", "सेटिंग्स", "Straße").forEach { text ->
            PixelFont.entries.forEach { font -> assertTrue("$text in $font", font.canDraw(text, everyScript = true)) }
        }
        assertFalse(PixelFont.BODY.canDraw("العربية", everyScript = true))
        assertFalse(PixelFont.BODY.canDraw("设置", everyScript = false))
    }

    @Test
    fun `Hindi is drawn in one piece`() {
        assertTrue(joinsLetters("सेटिंग्स"))
        assertFalse(joinsLetters("设置 Скачать"))
    }
}
