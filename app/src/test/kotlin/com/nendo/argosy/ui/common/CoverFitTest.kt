package com.nendo.argosy.ui.common

import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class CoverFitTest {

    private val slot = IntSize(300, 400)

    @Test
    fun `a wide cover takes the slot's width and keeps its proportions`() {
        assertEquals(IntSize(300, 214), coverPixelsWithin(slot, 1.4f))
    }

    @Test
    fun `a square cover takes the slot's width`() {
        assertEquals(IntSize(300, 300), coverPixelsWithin(slot, 1f))
    }

    @Test
    fun `a tall cover takes the slot's height`() {
        assertEquals(IntSize(200, 400), coverPixelsWithin(slot, 0.5f))
    }

    @Test
    fun `a cover of the slot's own shape fills it`() {
        assertEquals(slot, coverPixelsWithin(slot, 0.75f))
    }

    @Test
    fun `no cover is larger than its slot or cropped by more than a pixel`() {
        val slots = listOf(slot, IntSize(117, 156), IntSize(44, 59), IntSize(501, 333))
        val ratios = listOf(0.05f, 0.5f, 0.667f, 0.7499f, 0.7501f, 1f, 1.37f, 2.14f, 30f)
        slots.forEach { space ->
            ratios.forEach { ratio ->
                val cover = coverPixelsWithin(space, ratio)
                assertTrue("$space at $ratio gave $cover", cover.width <= space.width && cover.height <= space.height)
                assertTrue("$space at $ratio gave $cover", abs(cover.width - cover.height * ratio) <= maxOf(1f, ratio))
            }
        }
    }

    @Test
    fun `a cover of unknown proportions fills the slot`() {
        assertEquals(slot, coverPixelsWithin(slot, 0f))
    }
}
