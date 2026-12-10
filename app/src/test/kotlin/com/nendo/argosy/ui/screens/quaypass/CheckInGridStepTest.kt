package com.nendo.argosy.ui.screens.quaypass

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CheckInGridStepTest {

    @Test
    fun `left and right stay inside the row`() {
        assertEquals(1, checkInGridStep(0, dx = 1, dy = 0, count = 7, columns = 3))
        assertEquals(0, checkInGridStep(1, dx = -1, dy = 0, count = 7, columns = 3))
        assertNull(checkInGridStep(2, dx = 1, dy = 0, count = 7, columns = 3))
        assertNull(checkInGridStep(3, dx = -1, dy = 0, count = 7, columns = 3))
        assertNull(checkInGridStep(6, dx = 1, dy = 0, count = 7, columns = 3))
    }

    @Test
    fun `up and down move one row`() {
        assertEquals(4, checkInGridStep(1, dx = 0, dy = 1, count = 7, columns = 3))
        assertEquals(1, checkInGridStep(4, dx = 0, dy = -1, count = 7, columns = 3))
    }

    @Test
    fun `up from the top row leaves the grid`() {
        assertNull(checkInGridStep(2, dx = 0, dy = -1, count = 7, columns = 3))
    }

    @Test
    fun `down toward a short last row lands on its last card`() {
        assertEquals(6, checkInGridStep(5, dx = 0, dy = 1, count = 7, columns = 3))
        assertEquals(6, checkInGridStep(3, dx = 0, dy = 1, count = 7, columns = 3))
    }

    @Test
    fun `down from the last row goes nowhere`() {
        assertNull(checkInGridStep(6, dx = 0, dy = 1, count = 7, columns = 3))
        assertNull(checkInGridStep(0, dx = 0, dy = 1, count = 0, columns = 3))
    }
}
