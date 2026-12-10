package com.nendo.argosy.ui.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EdgeSwipeTest {

    @Test
    fun aDragCommitsOnceItHasTravelledTheCommitDistance() {
        assertFalse(edgeSwipeCommits(along = 23f, across = 0f, commitPx = 24f))
        assertTrue(edgeSwipeCommits(along = 24f, across = 0f, commitPx = 24f))
        assertTrue(edgeSwipeCommits(along = 80f, across = 0f, commitPx = 24f))
    }

    @Test
    fun aDragAwayFromTheFarEdgeNeverCommits() {
        assertFalse(edgeSwipeCommits(along = -80f, across = 0f, commitPx = 24f))
    }

    @Test
    fun aDragThatIsMoreVerticalThanHorizontalNeverCommits() {
        assertTrue(edgeSwipeCommits(along = 40f, across = 39f, commitPx = 24f))
        assertTrue(edgeSwipeCommits(along = 40f, across = -39f, commitPx = 24f))
        assertFalse(edgeSwipeCommits(along = 40f, across = 40f, commitPx = 24f))
        assertFalse(edgeSwipeCommits(along = 40f, across = -60f, commitPx = 24f))
    }

    @Test
    fun theStartEdgeIsTheLeftStripLeftToRight() {
        assertTrue(startsAtStartEdge(x = 0f, width = 1280f, edgePx = 24f, rtl = false))
        assertTrue(startsAtStartEdge(x = 24f, width = 1280f, edgePx = 24f, rtl = false))
        assertFalse(startsAtStartEdge(x = 25f, width = 1280f, edgePx = 24f, rtl = false))
        assertFalse(startsAtStartEdge(x = 1270f, width = 1280f, edgePx = 24f, rtl = false))
    }

    @Test
    fun theStartEdgeIsTheRightStripRightToLeft() {
        assertTrue(startsAtStartEdge(x = 1270f, width = 1280f, edgePx = 24f, rtl = true))
        assertTrue(startsAtStartEdge(x = 1256f, width = 1280f, edgePx = 24f, rtl = true))
        assertFalse(startsAtStartEdge(x = 1255f, width = 1280f, edgePx = 24f, rtl = true))
        assertFalse(startsAtStartEdge(x = 10f, width = 1280f, edgePx = 24f, rtl = true))
    }
}
