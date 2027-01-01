package com.nendo.argosy.ui.retro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PixelFillTest {

    private val frame = 1 / 60f

    private fun PixelFill.run(seconds: Float, target: Float) = repeat((seconds / frame).toInt()) { advance(frame, target) }

    @Test
    fun `an instant download still fills for two seconds`() {
        val fill = PixelFill(0f)

        fill.run(1.9f, target = 1f)
        assertFalse(fill.isDone)
        fill.run(0.2f, target = 1f)
        assertTrue(fill.isDone)
    }

    @Test
    fun `a slow download is only ever as full as it is far`() {
        val fill = PixelFill(0f)

        fill.run(10f, target = 0.4f)

        assertEquals(0.4f, fill.dropped, 0.001f)
        assertEquals(0.4f, fill.landed, 0.001f)
    }

    @Test
    fun `in a slow download every pixel slides down a little further each frame`() {
        val fill = PixelFill(0f)
        val ways = HashMap<Int, MutableList<Float>>()
        repeat(1_200) { step ->
            fill.advance(frame, target = step / 60 / 1_000f)
            fill.eachFalling(4_000) { index, fallen -> ways.getOrPut(index) { mutableListOf() } += fallen }
        }

        assertTrue(ways.size > 50)
        ways.values.forEach { way ->
            way.zipWithNext { before, after -> assertTrue("$before to $after", after - before in 0f..0.05f) }
            assertTrue("starts at ${way.first()}", way.first() < 0.05f)
        }
    }

    @Test
    fun `pixels already falling land after a download stops`() {
        val fill = PixelFill(0f)
        fill.run(0.5f, target = 1f)
        val dropped = fill.dropped
        assertTrue(fill.landed < dropped)

        fill.run(0.5f, target = dropped)

        assertEquals(dropped, fill.dropped, 0.001f)
        assertEquals(dropped, fill.landed, 0.001f)
    }

    @Test
    fun `progress that goes back takes no pixels away`() {
        val fill = PixelFill(0.6f)

        fill.run(1f, target = 0.1f)

        assertEquals(0.6f, fill.landed, 0.001f)
    }

    @Test
    fun `without falling the fill is where the download is`() {
        val fill = PixelFill(0f, falls = false)

        fill.advance(frame, target = 0.7f)

        assertEquals(0.7f, fill.landed, 0.001f)
        fill.advance(frame, target = 1f)
        assertTrue(fill.isDone)
    }
}
