package com.nendo.argosy.data.wallpaper

import com.nendo.argosy.data.preferences.LockScreenStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryPictureTest {

    private val screens = listOf(1920 to 1080, 1280 to 960, 1240 to 1080, 1080 to 1920)

    @Test
    fun `only the still mosaic stays still`() {
        val grid = LockScreenArtRenderer.grid(1920, 1080)

        assertFalse(MosaicPicture(grid, emptyList(), moves = false).moves)
        assertTrue(MosaicPicture(grid, emptyList(), moves = true).moves)
    }

    @Test
    fun `the hall walls fill the screen from top to bottom at every moment of the drift`() {
        for ((width, height) in screens) {
            val hall = HallLayout(width, height)
            for (step in 0..200) {
                val scroll = hall.scrollAt(step * 1.7f)
                for (pixel in hall.farEnd.toInt() + 1 until width / 2 step 7) {
                    val depth = hall.reach / pixel
                    val rowHeight = hall.rowRise * pixel
                    val shown = hall.rows.filter { row ->
                        hall.columnsOf(row, scroll).any { depth >= it - scroll && depth < it + 1 - scroll }
                    }
                    for (wall in 0..1) {
                        val above = shown.count { it.wall == wall && it.isAbove }
                        val below = shown.count { it.wall == wall && !it.isAbove }
                        assertTrue("$width x $height at $pixel", above * rowHeight >= hall.centerY - 1f)
                        assertTrue("$width x $height at $pixel", below * rowHeight >= height - hall.centerY - 1f)
                    }
                }
            }
        }
    }

    @Test
    fun `every cover in the hall stays in front of the viewer`() {
        for ((width, height) in screens) {
            val hall = HallLayout(width, height)
            for (step in 0..200) {
                val scroll = hall.scrollAt(step * 1.7f)
                assertTrue(hall.rows.all { hall.columnsOf(it, scroll).first - scroll > 0f })
            }
        }
    }

    @Test
    fun `no cover shows twice in the hall at once`() {
        for ((width, height) in screens) {
            val hall = HallLayout(width, height)
            for (step in 0..200) {
                val scroll = hall.scrollAt(step * 1.7f)
                val shown = hall.rows.flatMap { row -> hall.columnsOf(row, scroll).map(row::coverIndex) }
                assertEquals("$width x $height", shown.size, shown.distinct().size)
                assertTrue(shown.all { it in hall.coverHeights.indices })
            }
        }
    }

    @Test
    fun `an unknown stored style falls back to the mosaic`() {
        assertEquals(LockScreenStyle.GAME_HALL, LockScreenStyle.fromString("GAME_HALL"))
        assertEquals(LockScreenStyle.MOSAIC, LockScreenStyle.fromString(null))
        assertEquals(LockScreenStyle.MOSAIC, LockScreenStyle.fromString("LAST_FOUR"))
    }
}
