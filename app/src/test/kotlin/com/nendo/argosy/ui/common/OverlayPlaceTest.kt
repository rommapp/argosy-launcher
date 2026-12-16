package com.nendo.argosy.ui.common

import com.nendo.argosy.data.model.OverlayGroupPlacement
import com.nendo.argosy.data.preferences.MenuWrapMode
import com.nendo.argosy.data.preferences.NoticeCorner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayPlaceTest {

    @Test
    fun `Right steps through all eight places in loop order`() {
        val visited = generateSequence(OverlayPlace.LEFT_WALL_TOP) { it.step(1, MenuWrapMode.AUTO) }
            .take(OverlayPlace.entries.size)
            .toList()

        assertEquals(OverlayPlace.entries, visited)
    }

    @Test
    fun `stepping past either end wraps when wrapping is on`() {
        assertEquals(OverlayPlace.LEFT_WALL_TOP, OverlayPlace.LEFT_WALL_BOTTOM.step(1, MenuWrapMode.AUTO))
        assertEquals(OverlayPlace.LEFT_WALL_BOTTOM, OverlayPlace.LEFT_WALL_TOP.step(-1, MenuWrapMode.AUTO))
    }

    @Test
    fun `stepping past either end stays put when wrapping is off`() {
        assertEquals(OverlayPlace.LEFT_WALL_BOTTOM, OverlayPlace.LEFT_WALL_BOTTOM.step(1, MenuWrapMode.OFF))
        assertEquals(OverlayPlace.LEFT_WALL_TOP, OverlayPlace.LEFT_WALL_TOP.step(-1, MenuWrapMode.OFF))
    }

    @Test
    fun `stepping inside the loop moves one place either way regardless of wrapping`() {
        MenuWrapMode.entries.forEach { mode ->
            assertEquals(OverlayPlace.TOP_RIGHT, OverlayPlace.TOP_LEFT.step(1, mode))
            assertEquals(OverlayPlace.TOP_LEFT, OverlayPlace.TOP_RIGHT.step(-1, mode))
        }
    }

    @Test
    fun `every place maps to a distinct placement and back`() {
        val placements = OverlayPlace.entries.map { OverlayGroupPlacement(NoticeCorner.TOP_START).atPlace(it) }

        assertEquals(OverlayPlace.entries.size, placements.toSet().size)
        OverlayPlace.entries.zip(placements).forEach { (place, placement) ->
            assertEquals(place.corner, placement.corner)
            assertEquals(place.floating, placement.floating)
            assertEquals(place, OverlayPlace.of(placement))
        }
    }

    @Test
    fun `picking a place resets the drag offset`() {
        val dragged = OverlayGroupPlacement(NoticeCorner.BOTTOM_END, floating = true, offsetX = 40f, offsetY = -12f)

        val placed = dragged.atPlace(OverlayPlace.TOP_LEFT)

        assertEquals(0f, placed.offsetX, 0f)
        assertEquals(0f, placed.offsetY, 0f)
    }

    @Test
    fun `wall places are not floating and corner places are`() {
        val walls = listOf(
            OverlayPlace.LEFT_WALL_TOP,
            OverlayPlace.RIGHT_WALL_TOP,
            OverlayPlace.RIGHT_WALL_BOTTOM,
            OverlayPlace.LEFT_WALL_BOTTOM
        )
        OverlayPlace.entries.forEach { place ->
            if (place in walls) assertFalse(place.floating) else assertTrue(place.floating)
        }
    }

    @Test
    fun `a tap in a side band picks that wall and a tap inside picks the quarter's floating place`() {
        val band = 0.15f

        assertEquals(OverlayPlace.LEFT_WALL_TOP, OverlayPlace.at(0.05f, 0.2f, band, rtl = false))
        assertEquals(OverlayPlace.TOP_LEFT, OverlayPlace.at(0.3f, 0.2f, band, rtl = false))
        assertEquals(OverlayPlace.TOP_RIGHT, OverlayPlace.at(0.7f, 0.2f, band, rtl = false))
        assertEquals(OverlayPlace.RIGHT_WALL_TOP, OverlayPlace.at(0.95f, 0.2f, band, rtl = false))
        assertEquals(OverlayPlace.RIGHT_WALL_BOTTOM, OverlayPlace.at(0.95f, 0.8f, band, rtl = false))
        assertEquals(OverlayPlace.BOTTOM_RIGHT, OverlayPlace.at(0.7f, 0.8f, band, rtl = false))
        assertEquals(OverlayPlace.BOTTOM_LEFT, OverlayPlace.at(0.3f, 0.8f, band, rtl = false))
        assertEquals(OverlayPlace.LEFT_WALL_BOTTOM, OverlayPlace.at(0.05f, 0.8f, band, rtl = false))
    }

    @Test
    fun `a tap on the right picks a start corner in a right-to-left layout`() {
        val place = OverlayPlace.at(0.95f, 0.2f, 0.15f, rtl = true)

        assertEquals(NoticeCorner.TOP_START, place.corner)
        assertFalse(place.floating)
    }

    @Test
    fun `only places on the right side stand on the sheet side`() {
        val endSide = OverlayPlace.entries.filter { it.onEndSide }

        assertEquals(
            listOf(
                OverlayPlace.TOP_RIGHT,
                OverlayPlace.RIGHT_WALL_TOP,
                OverlayPlace.RIGHT_WALL_BOTTOM,
                OverlayPlace.BOTTOM_RIGHT
            ),
            endSide
        )
    }
}
