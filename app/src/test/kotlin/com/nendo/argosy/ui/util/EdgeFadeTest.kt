package com.nendo.argosy.ui.util

import org.junit.Assert.assertEquals
import org.junit.Test

class EdgeFadeTest {

    @Test
    fun anEdgeFadesOnlyWhileContentLiesPastIt() {
        assertEquals(EdgeFadeAmounts(0f, 0f), edgeFadeTargets(false, false, start = true, end = true))
        assertEquals(EdgeFadeAmounts(1f, 0f), edgeFadeTargets(true, false, start = true, end = true))
        assertEquals(EdgeFadeAmounts(0f, 1f), edgeFadeTargets(false, true, start = true, end = true))
        assertEquals(EdgeFadeAmounts(1f, 1f), edgeFadeTargets(true, true, start = true, end = true))
    }

    @Test
    fun aSwitchedOffEdgeStaysSharpWhateverTheScrollPosition() {
        assertEquals(EdgeFadeAmounts(0f, 1f), edgeFadeTargets(true, true, start = false, end = true))
        assertEquals(EdgeFadeAmounts(1f, 0f), edgeFadeTargets(true, true, start = true, end = false))
        assertEquals(EdgeFadeAmounts(0f, 0f), edgeFadeTargets(true, true, start = false, end = false))
    }

    @Test
    fun theFadeNeverCoversMoreThanHalfTheViewport() {
        assertEquals(48f, edgeFadeLengthPx(48f, 400f), 0f)
        assertEquals(30f, edgeFadeLengthPx(48f, 60f), 0f)
        assertEquals(0f, edgeFadeLengthPx(48f, 0f), 0f)
    }
}
