package com.nendo.argosy.ui.screens.home.carousel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CarouselSectionsTest {

    @Test
    fun `the short way round the loop is taken in both directions`() {
        assertEquals(1, loopDelta(from = 0, to = 1, count = 5))
        assertEquals(-1, loopDelta(from = 0, to = 4, count = 5))
        assertEquals(1, loopDelta(from = 4, to = 0, count = 5))
        assertEquals(2, loopDelta(from = 1, to = 3, count = 5))
        assertEquals(-2, loopDelta(from = 1, to = 4, count = 5))
        assertEquals(0, loopDelta(from = 2, to = 2, count = 5))
    }

    @Test
    fun `a tie between the two ways round goes forward and an empty loop goes nowhere`() {
        assertEquals(1, loopDelta(from = 0, to = 1, count = 2))
        assertEquals(1, loopDelta(from = 1, to = 0, count = 2))
        assertEquals(2, loopDelta(from = 0, to = 2, count = 4))
        assertEquals(0, loopDelta(from = 0, to = 3, count = 0))
    }

    @Test
    fun `the current section is always the middle slot`() {
        (1..12).forEach { count ->
            (0 until count).forEach { current ->
                val window = sectionWindow(count, current, maxReach = 4)
                val middle = window[window.size / 2]

                assertEquals(0, middle.offset)
                assertEquals(current, middle.index)
            }
        }
    }

    @Test
    fun `the last section sits to the left of the first`() {
        val window = sectionWindow(count = 6, current = 0, maxReach = 4)

        assertEquals(listOf(4, 5, 0, 1, 2), window.map { it.index })
        assertEquals(listOf(-2, -1, 0, 1, 2), window.map { it.offset })
    }

    @Test
    fun `the first section sits to the right of the last`() {
        val window = sectionWindow(count = 6, current = 5, maxReach = 4)

        assertEquals(listOf(3, 4, 5, 0, 1), window.map { it.index })
    }

    @Test
    fun `every list of two or more has a neighbour on both sides`() {
        (2..12).forEach { count ->
            val window = sectionWindow(count, current = 0, maxReach = 4)

            assertTrue("count $count", window.first().offset < 0)
            assertTrue("count $count", window.last().offset > 0)
            assertEquals("count $count", -window.first().offset, window.last().offset)
        }
    }

    @Test
    fun `a list long enough to fill both sides repeats no section`() {
        (3..12).forEach { count ->
            val indices = sectionWindow(count, current = 1, maxReach = 4).map { it.index }

            assertEquals("count $count", indices.size, indices.toSet().size)
        }
    }

    @Test
    fun `two sections repeat the other one and a single section stands alone`() {
        assertEquals(listOf(1, 0, 1), sectionWindow(count = 2, current = 0, maxReach = 4).map { it.index })
        assertEquals(listOf(SectionSlot(0, 0)), sectionWindow(count = 1, current = 0, maxReach = 4))
        assertEquals(emptyList<SectionSlot>(), sectionWindow(count = 0, current = 0, maxReach = 4))
    }

    @Test
    fun `the reach never passes the limit however many sections there are`() {
        val window = sectionWindow(count = 40, current = 7, maxReach = 4)

        assertEquals(9, window.size)
        assertEquals(listOf(3, 4, 5, 6, 7, 8, 9, 10, 11), window.map { it.index })
    }

    @Test
    fun `the centre label is centred whatever the widths around it`() {
        val widths = listOf(60f, 140f, 80f, 30f, 200f)
        val lefts = sectionLefts(widths, centre = 2, containerWidth = 600f, gap = 5f)

        assertEquals(300f, lefts[2] + widths[2] / 2f, 0.01f)
    }

    @Test
    fun `neighbours sit one gap apart on each side of the centre`() {
        val widths = listOf(60f, 140f, 80f, 30f, 200f)
        val lefts = sectionLefts(widths, centre = 2, containerWidth = 600f, gap = 5f)

        (1..widths.lastIndex).forEach { i ->
            assertEquals(lefts[i - 1] + widths[i - 1] + 5f, lefts[i], 0.01f)
        }
    }

    @Test
    fun `no labels or a centre outside them place nothing`() {
        assertEquals(emptyList<Float>(), sectionLefts(emptyList(), centre = 0, containerWidth = 600f, gap = 5f))
        assertEquals(emptyList<Float>(), sectionLefts(listOf(50f), centre = 3, containerWidth = 600f, gap = 5f))
    }

    @Test
    fun `a move along the covers travels sideways`() {
        val from = CarouselPosition(rowIndex = 2, rowCount = 5, itemIndex = 3)

        assertEquals(CarouselTravel(x = 1), carouselTravel(from, from.copy(itemIndex = 4)))
        assertEquals(CarouselTravel(x = -1), carouselTravel(from, from.copy(itemIndex = 0)))
    }

    @Test
    fun `a section change travels vertically the short way round even when the cover index changes too`() {
        val from = CarouselPosition(rowIndex = 0, rowCount = 5, itemIndex = 3)

        assertEquals(CarouselTravel(y = 1), carouselTravel(from, CarouselPosition(1, 5, 0)))
        assertEquals(CarouselTravel(y = -1), carouselTravel(from, CarouselPosition(4, 5, 7)))
    }

    @Test
    fun `the first position and an unchanged one travel nowhere`() {
        val position = CarouselPosition(rowIndex = 1, rowCount = 5, itemIndex = 2)

        assertEquals(CarouselTravel(), carouselTravel(null, position))
        assertEquals(CarouselTravel(), carouselTravel(position, position))
    }
}
