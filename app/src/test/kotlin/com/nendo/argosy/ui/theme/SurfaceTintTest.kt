package com.nendo.argosy.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min

class SurfaceTintTest {

    private val darkBase = Color(0xFF121318)
    private val lightBase = Color(0xFFF2F2F5)
    private val blueHue = 230f

    private fun lightness(color: Color): Float =
        (max(color.red, max(color.green, color.blue)) + min(color.red, min(color.green, color.blue))) / 2f

    private fun chroma(color: Color): Float =
        max(color.red, max(color.green, color.blue)) - min(color.red, min(color.green, color.blue))

    @Test
    fun `no bleed leaves the surface untouched`() {
        assertEquals(darkBase, tintSurface(darkBase, blueHue, 0))
    }

    @Test
    fun `the tint keeps the surface's lightness at every bleed in both themes`() {
        listOf(darkBase, lightBase).forEach { base ->
            listOf(10, 50, 100).forEach { bleed ->
                val tinted = tintSurface(base, blueHue, bleed)
                assertEquals("$base $bleed", lightness(base), lightness(tinted), TOLERANCE)
                assertEquals(base.alpha, tinted.alpha, TOLERANCE)
            }
        }
    }

    @Test
    fun `more bleed is more of the accent's colour`() {
        val chromas = listOf(10, 40, 70, 100).map { chroma(tintSurface(darkBase, blueHue, it)) }
        assertEquals(chromas.sorted(), chromas)
        assertTrue(chromas.first() > chroma(darkBase))
        val full = tintSurface(darkBase, blueHue, 100)
        assertTrue(full.blue > full.red && full.blue > full.green)
    }

    @Test
    fun `a small bleed barely moves a coloured surface off its own hue`() {
        val tealSurface = Color(0xFF14302C)
        val redHue = 0f
        val slight = tintSurface(tealSurface, redHue, 10)
        assertTrue(slight.green > slight.red)
        val full = tintSurface(tealSurface, redHue, 100)
        assertTrue(full.red > full.green && full.red > full.blue)
    }

    private companion object {
        const val TOLERANCE = 0.005f
    }
}
