package com.nendo.argosy.ui.retro

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.nendo.argosy.domain.model.RetroConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PixelDrawingTest {

    @Test
    fun `a grid pixel is a whole number of device pixels on every landscape screen`() {
        assertEquals(3, pixelStep(1920, 1080))
        assertEquals(6, pixelStep(3840, 2160))
        assertEquals(2, pixelStep(1280, 720))
        assertEquals(2, pixelStep(1280, 960))
        assertEquals(3, pixelStep(1240, 1080))
        assertEquals(1, pixelStep(480, 320))
    }

    @Test
    fun `a system bar costs rows and not the step`() {
        assertEquals(3, pixelStep(1920, 1032))
    }

    @Test
    fun `a page opens from closed to clear in whole rows`() {
        assertEquals(180, wipeRows(360, 1f))
        assertEquals(0, wipeRows(360, 0f))
        val rows = (10 downTo 0).map { wipeRows(287, it / 10f) }
        assertEquals(rows.sortedDescending(), rows)
        assertTrue(rows.first() * 2 >= 287)
    }

    @Test
    fun `text sizes round up to whole grid pixels, past a stray device pixel`() {
        assertEquals(30, wholePixels(30, 3))
        assertEquals(30, wholePixels(31, 3))
        assertEquals(33, wholePixels(32, 3))
        assertEquals(17, wholePixels(17, 1))
    }

    @Test
    fun `every pixel of a cover lands once, less than five above the lowest column`() {
        val pile = PixelPile(columns = 70, rows = 64)
        val heights = IntArray(70)

        pile.order.forEach { column ->
            assertTrue(heights[column] < heights.min() + PixelPile.SPREAD)
            heights[column]++
        }

        assertTrue(heights.all { it == 64 })
    }

    @Test
    fun `every sprite has straight edges`() {
        PixelSprite.entries.forEach { sprite ->
            assertEquals(sprite.name, 1, sprite.rows.map { it.length }.distinct().size)
        }
        PixelMark.entries.forEach { mark -> assertEquals(mark.name, 1, mark.rows.map { it.length }.distinct().size) }
    }

    @Test
    fun `a pixel font draws its own letters and leaves the rest to the system font`() {
        assertTrue(PixelFont.BODY.canDraw("Pokémon: Édition Émeraude"))
        assertFalse(PixelFont.BODY.canDraw("ゼルダの伝説"))
        assertFalse(PixelFont.BODY.canDraw("Скачать"))
        assertTrue(PixelFont.TITLE.canDraw("Скачать"))
        assertFalse(PixelFont.LABEL.canDraw("Straße"))
    }

    @Test
    fun `an accent color changes the hue of a shade and not its brightness`() {
        listOf(Color.Red, Color.Yellow, Color.Green, Color.Magenta, Color.Gray).forEach { accent ->
            val shades = retroAccent(accent, RetroConfig())
            val normal = retroAccent(Color(0f, 0.5f, 1f), RetroConfig())
            assertEquals(normal.button.luminance(), shades.button.luminance(), 0.01f)
            assertEquals(normal.fill.luminance(), shades.fill.luminance(), 0.01f)
            assertEquals(normal.quiet.luminance(), shades.quiet.luminance(), 0.01f)
        }
    }

    @Test
    fun `a grey accent takes the color out`() {
        val shade = retroAccent(Color.Gray, RetroConfig()).button

        assertEquals(shade.red, shade.green, 0.01f)
        assertEquals(shade.green, shade.blue, 0.01f)
    }

    @Test
    fun `the top bar shows every page on a wide screen and the ones around the focus on a narrow one`() {
        val wide = RetroBarLayout(width = 640, count = 13, focused = null, current = 0)
        val narrow = RetroBarLayout(width = 413, count = 13, focused = 12, current = 0)

        assertEquals(0..12, wide.shown)
        assertTrue(wide.showsJump)
        assertFalse(narrow.showsJump)
        assertTrue(12 in narrow.shown)
        assertTrue(narrow.left + narrow.barWidth < narrow.clockLeft)
    }

    @Test
    fun `a tap on the top bar finds the part under it`() {
        val layout = RetroBarLayout(width = 640, count = 13, focused = null, current = 0)

        assertEquals(RetroBarTap.Previous, layout.tapAt(12))
        assertEquals(RetroBarTap.Next, layout.tapAt(140))
        assertEquals(RetroBarTap.Page(4), layout.tapAt(layout.iconLeft(4) + 10))
        assertEquals(RetroBarTap.Clock, layout.tapAt(600))
        assertNull(RetroBarLayout(width = 700, count = 5, focused = null, current = 0).tapAt(200))
    }
}
