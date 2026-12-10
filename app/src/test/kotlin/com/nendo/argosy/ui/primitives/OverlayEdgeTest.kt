package com.nendo.argosy.ui.primitives

import org.junit.Assert.assertEquals
import org.junit.Test

class OverlayEdgeTest {

    @Test
    fun anEndDrawerEntersFromTheRightLeftToRight() {
        assertEquals(1f, drawerEnterDirection(OverlayEdge.End, rtl = false), 0f)
    }

    @Test
    fun aStartDrawerEntersFromTheLeftLeftToRight() {
        assertEquals(-1f, drawerEnterDirection(OverlayEdge.Start, rtl = false), 0f)
    }

    @Test
    fun theEnterSideMirrorsRightToLeft() {
        assertEquals(-1f, drawerEnterDirection(OverlayEdge.End, rtl = true), 0f)
        assertEquals(1f, drawerEnterDirection(OverlayEdge.Start, rtl = true), 0f)
    }
}
