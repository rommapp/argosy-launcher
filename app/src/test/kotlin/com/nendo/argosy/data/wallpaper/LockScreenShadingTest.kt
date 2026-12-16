package com.nendo.argosy.data.wallpaper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LockScreenShadingTest {

    private val black = 0xFF000000.toInt()
    private val lightGray = 0xFFC0C8D0.toInt()

    private fun behind(color: Int, strength: Float = 1f) =
        Backdrop(IntArray(100) { color }, FloatArray(100) { strength })

    @Test
    fun `a dark picture needs no shade`() {
        assertEquals(ShadeNeed(0f, readable = true), LockScreenShading.weakestReadable(1f, behind(black), 0.8f))
    }

    @Test
    fun `a bright picture gets a shade that makes white readable`() {
        val need = LockScreenShading.weakestReadable(1f, behind(lightGray), 0.8f)

        assertTrue(need.readable)
        assertTrue("alpha was ${need.alpha}", need.alpha in 0.2f..0.6f)
    }

    @Test
    fun `brighter ink never needs a stronger shade`() {
        val alphas = listOf(0.3f, 0.5f, 0.7f, 1f).map { LockScreenShading.weakestReadable(it, behind(lightGray), 0.8f).alpha }

        assertEquals(alphas.sortedDescending(), alphas)
    }

    @Test
    fun `a logo too dark for the strongest shade is not readable`() {
        assertEquals(ShadeNeed(0.8f, readable = false), LockScreenShading.weakestReadable(0.02f, behind(lightGray), 0.8f))
    }

    @Test
    fun `a shade that does not reach the pixels cannot help`() {
        assertFalse(LockScreenShading.weakestReadable(1f, behind(lightGray, strength = 0f), 0.8f).readable)
    }

    @Test
    fun `luminance of a logo ignores its clear pixels`() {
        assertEquals(1f, LockScreenShading.averageLuminance(intArrayOf(WHITE, 0x00000000))!!, 0.001f)
        assertNull(LockScreenShading.averageLuminance(intArrayOf(0x00FFFFFF)))
    }

    @Test
    fun `the line takes the strongest hue and lightens it`() {
        val color = LockScreenShading.tintOfStrongestHue(IntArray(10) { if (it < 7) 0xFF103060.toInt() else 0xFF602010.toInt() })

        assertTrue(color and 0xFF > (color shr 16) and 0xFF)
        assertTrue(LockScreenShading.luminance(color) > 0.4f)
    }

    @Test
    fun `gray art gives a white line`() {
        assertEquals(WHITE, LockScreenShading.tintOfStrongestHue(IntArray(10) { lightGray and 0xFF808080.toInt() }))
        assertEquals(WHITE, LockScreenShading.tintOfStrongestHue(IntArray(0)))
    }

    @Test
    fun `a shade is full in the middle and gone at its edge`() {
        val shade = Shade(centerX = 0f, centerY = 100f, radiusX = 200f, radiusY = 50f, alpha = 0.5f)

        assertEquals(1f, shade.strengthAt(0f, 100f), 0f)
        assertEquals(0f, shade.strengthAt(200f, 100f), 0f)
        assertEquals(0f, shade.strengthAt(0f, 50f), 0f)
        assertTrue(shade.strengthAt(150f, 100f) in 0.1f..0.9f)
    }
}
