package com.nendo.argosy.ui.primitives

import org.junit.Assert.assertEquals
import org.junit.Test

class OverlayLiftTest {

    @Test
    fun `a modal is lifted all round and a takeover not at all`() {
        listOf(1f, -1f).forEach { direction ->
            assertEquals(OverlayLift.Modal, overlayLift(OverlayPlacement.Modal, direction))
            assertEquals(OverlayLift.None, overlayLift(OverlayPlacement.Takeover, direction))
        }
    }

    @Test
    fun `a drawer is shadowed on the side facing the screen`() {
        val onRight = drawerEnterDirection(OverlayEdge.End, rtl = false)
        val onLeft = drawerEnterDirection(OverlayEdge.Start, rtl = false)
        val endInRtl = drawerEnterDirection(OverlayEdge.End, rtl = true)

        assertEquals(OverlayLift.InnerEdgeLeft, overlayLift(OverlayPlacement.Drawer, onRight))
        assertEquals(OverlayLift.InnerEdgeRight, overlayLift(OverlayPlacement.Drawer, onLeft))
        assertEquals(OverlayLift.InnerEdgeRight, overlayLift(OverlayPlacement.Drawer, endInRtl))
    }
}
