package com.nendo.argosy.ui.components

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class HintClusterLiftTest {

    private val narrowDock = DpSize(250.dp, 70.dp)
    private val fullDock = DpSize(560.dp, 70.dp)

    @Test
    fun `hints stay on the edge while they fit beside the dock`() {
        assertEquals(0.dp, hintClusterLift(rowWidth = 700.dp, widestCluster = 150.dp, dock = narrowDock))
    }

    @Test
    fun `hints rise above a dock that leaves them no room`() {
        assertEquals(70.dp, hintClusterLift(rowWidth = 700.dp, widestCluster = 150.dp, dock = fullDock))
    }

    @Test
    fun `hints stay on the edge with no dock or no hints`() {
        assertEquals(0.dp, hintClusterLift(rowWidth = 700.dp, widestCluster = 150.dp, dock = null))
        assertEquals(0.dp, hintClusterLift(rowWidth = 700.dp, widestCluster = 0.dp, dock = fullDock))
    }
}
