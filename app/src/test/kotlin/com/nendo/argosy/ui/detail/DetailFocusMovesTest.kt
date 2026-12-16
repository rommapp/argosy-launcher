package com.nendo.argosy.ui.detail

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DetailFocusMovesTest {

    @Test
    fun `left at a grid's leading column returns to the rail`() {
        assertEquals(StopMove.ToRail, gridStopMove(index = 0, dx = -1, dy = 0, count = 6, columns = 3))
        assertEquals(StopMove.ToRail, gridStopMove(index = 3, dx = -1, dy = 0, count = 6, columns = 3))
    }

    @Test
    fun `right stops at a grid's trailing column and at its last stop`() {
        assertEquals(StopMove.To(2), gridStopMove(index = 1, dx = 1, dy = 0, count = 6, columns = 3))
        assertEquals(StopMove.Blocked, gridStopMove(index = 2, dx = 1, dy = 0, count = 6, columns = 3))
        assertEquals(StopMove.Blocked, gridStopMove(index = 4, dx = 1, dy = 0, count = 5, columns = 3))
    }

    @Test
    fun `down onto a short last row lands on its last stop`() {
        assertEquals(StopMove.To(4), gridStopMove(index = 1, dx = 0, dy = 1, count = 5, columns = 3))
        assertEquals(StopMove.To(4), gridStopMove(index = 2, dx = 0, dy = 1, count = 5, columns = 3))
        assertEquals(StopMove.Blocked, gridStopMove(index = 4, dx = 0, dy = 1, count = 5, columns = 3))
        assertEquals(StopMove.Blocked, gridStopMove(index = 1, dx = 0, dy = -1, count = 5, columns = 3))
    }

    @Test
    fun `a list moves vertically and leaves by the left`() {
        assertEquals(StopMove.ToRail, listStopMove(index = 0, dx = -1, dy = 0, count = 3))
        assertEquals(StopMove.Blocked, listStopMove(index = 0, dx = 1, dy = 0, count = 3))
        assertEquals(StopMove.To(2), listStopMove(index = 1, dx = 0, dy = 1, count = 3))
        assertEquals(StopMove.Blocked, listStopMove(index = 2, dx = 0, dy = 1, count = 3))
        assertEquals(StopMove.Blocked, listStopMove(index = 0, dx = 0, dy = -1, count = 3))
    }

    @Test
    fun `a row moves sideways and leaves from its first stop`() {
        assertEquals(StopMove.ToRail, rowStopMove(index = 0, dx = -1, count = 3))
        assertEquals(StopMove.To(2), rowStopMove(index = 1, dx = 1, count = 3))
        assertEquals(StopMove.Blocked, rowStopMove(index = 2, dx = 1, count = 3))
    }

    @Test
    fun `the d-pad clamps on the rail and the shoulders wrap`() {
        assertNull(railRowAfter(at = 0, dy = -1, size = 4))
        assertEquals(1, railRowAfter(at = 0, dy = 1, size = 4))
        assertNull(railRowAfter(at = 3, dy = 1, size = 4))
        assertEquals(3, railRowStepped(at = 0, delta = -1, size = 4))
        assertEquals(0, railRowStepped(at = 3, delta = 1, size = 4))
        assertNull(railRowStepped(at = 0, delta = 1, size = 1))
    }
}
