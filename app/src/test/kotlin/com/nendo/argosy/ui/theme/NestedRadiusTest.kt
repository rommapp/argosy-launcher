package com.nendo.argosy.ui.theme

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class NestedRadiusTest {

    @Test
    fun `a row four units inside a twelve pane takes eight`() {
        assertEquals(8.dp, nestedRadius(outer = 12.dp, gap = 4.dp, own = 10.dp))
    }

    @Test
    fun `a shape flush with its container keeps the container radius`() {
        assertEquals(12.dp, nestedRadius(outer = 12.dp, gap = 0.dp, own = 10.dp))
    }

    @Test
    fun `a gap just under the outer radius leaves the matched remainder`() {
        assertEquals(1.dp, nestedRadius(outer = 12.dp, gap = 11.dp, own = 10.dp))
    }

    @Test
    fun `a gap equal to the outer radius gives the inner shape its own radius`() {
        assertEquals(10.dp, nestedRadius(outer = 12.dp, gap = 12.dp, own = 10.dp))
    }

    @Test
    fun `a gap wider than the outer radius gives the inner shape its own radius`() {
        assertEquals(6.dp, nestedRadius(outer = 12.dp, gap = 16.dp, own = 6.dp))
    }

    @Test
    fun `a square container gives the inner shape its own radius`() {
        assertEquals(10.dp, nestedRadius(outer = 0.dp, gap = 4.dp, own = 10.dp))
    }

    @Test
    fun `the result is never below zero`() {
        assertEquals(0.dp, nestedRadius(outer = 12.dp, gap = 16.dp, own = (-2).dp))
    }
}
