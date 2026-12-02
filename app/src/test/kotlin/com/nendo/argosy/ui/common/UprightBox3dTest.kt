package com.nendo.argosy.ui.common

import com.nendo.argosy.data.cache.UprightBox3d
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UprightBox3dTest {

    private val fromBelow = listOf(70f to 7f, 523f to 7f, 589f to 249f, 559f to 316f, 34f to 316f, 4f to 249f)
    private val fromSide = listOf(14f to 41f, 75f to 2f, 481f to 78f, 481f to 556f, 75f to 616f, 14f to 593f)

    @Test
    fun `a box drawn from below is found`() {
        val (left, right) = silhouette(fromBelow, 325)
        val faces = requireNotNull(UprightBox3d.detect(left, right))
        assertEquals(7f, faces.front[1], 0.5f)
        assertEquals(249f, faces.front[5], 2f)
        assertEquals(316f, faces.spine[5], 0.5f)
        assertEquals(585f, faces.foldWidth, 3f)
        assertEquals(0.77f, (faces.front[2] - faces.front[0]) / faces.foldWidth, 0.02f)
    }

    @Test
    fun `a smaller copy of the same box is found`() {
        val (left, right) = silhouette(fromBelow.map { (x, y) -> x / 3f to y / 3f }, 110)
        assertNotNull(UprightBox3d.detect(left, right))
    }

    @Test
    fun `a box drawn from the side is left alone`() {
        val (left, right) = silhouette(fromSide, 640)
        assertNull(UprightBox3d.detect(left, right))
    }

    @Test
    fun `a box with its spine on top is left alone`() {
        val (left, right) = silhouette(fromBelow.map { (x, y) -> x to 325f - y }, 325)
        assertNull(UprightBox3d.detect(left, right))
    }

    @Test
    fun `an opaque image is left alone`() {
        assertNull(UprightBox3d.detect(IntArray(325) { 0 }, IntArray(325) { 599 }))
    }

    @Test
    fun `the redrawn box stands upright with its spine on the left`() {
        val layout = UprightBox3d.layout
        val front = layout.front
        val side = layout.side
        assertEquals(front[0], side[0], 1e-4f)
        assertEquals(front[6], side[2], 1e-4f)
        assertTrue(side[4] < front[0] && side[6] < front[0])
        assertEquals(0.78f, (front[5] - front[3]) / (front[7] - front[1]), 0.005f)
        assertTrue(layout.aspect in 1f..1.5f)
    }

    private fun silhouette(polygon: List<Pair<Float, Float>>, height: Int): Pair<IntArray, IntArray> {
        val left = IntArray(height) { -1 }
        val right = IntArray(height) { -1 }
        for (y in 0 until height) {
            val scan = y + 0.5f
            val xs = polygon.indices.mapNotNull { i ->
                val (x1, y1) = polygon[i]
                val (x2, y2) = polygon[(i + 1) % polygon.size]
                if ((scan < y1) == (scan < y2)) null else x1 + (scan - y1) / (y2 - y1) * (x2 - x1)
            }
            if (xs.size < 2) continue
            left[y] = Math.round(xs.min())
            right[y] = Math.round(xs.max()) - 1
        }
        return left to right
    }
}
