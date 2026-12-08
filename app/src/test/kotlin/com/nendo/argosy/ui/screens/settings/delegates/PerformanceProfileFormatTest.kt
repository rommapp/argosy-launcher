package com.nendo.argosy.ui.screens.settings.delegates

import com.nendo.argosy.hardware.ClockSteps
import com.nendo.argosy.hardware.CpuGroupSteps
import com.nendo.argosy.hardware.stepIndexAtOrBelow
import com.nendo.argosy.ui.components.tuning.clockLimitRows
import com.nendo.argosy.ui.components.tuning.formatGhz
import com.nendo.argosy.ui.components.tuning.gpuMhz
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class PerformanceProfileFormatTest {

    @Test
    fun `cpu clocks read in gigahertz with two decimals`() {
        assertEquals("1.46", formatGhz(1_459_200, Locale.US))
        assertEquals("2.05", formatGhz(2_054_400, Locale.US))
    }

    @Test
    fun `cpu clocks follow the locale decimal separator`() {
        assertEquals("1,46", formatGhz(1_459_200, Locale.GERMANY))
    }

    @Test
    fun `gpu clocks read in whole megahertz`() {
        assertEquals(401, gpuMhz(401_000_000))
    }

    @Test
    fun `a new profile name skips numbers already taken`() {
        val taken = setOf("Profile 2", "Profile 3")
        assertEquals("Profile 4", firstFreeProfileName(taken, 2) { "Profile $it" })
    }

    @Test
    fun `a new profile name takes the start number when it is free`() {
        assertEquals("Fast 2", firstFreeProfileName(setOf("Fast"), 2) { "Fast $it" })
    }

    @Test
    fun `a limit between steps snaps to the step below`() {
        assertEquals(1, stepIndexAtOrBelow(listOf(300, 600, 900), 750))
    }

    @Test
    fun `a limit below every step snaps to the lowest step`() {
        assertEquals(0, stepIndexAtOrBelow(listOf(300, 600, 900), 100))
    }

    @Test
    fun `limit rows hold one row per cpu group then the gpu`() {
        val steps = ClockSteps(
            cpuGroups = listOf(
                CpuGroupSteps(listOf(0, 1, 2), listOf(300_000, 1_459_200, 2_016_000)),
                CpuGroupSteps(listOf(7), listOf(500_000, 3_187_200))
            ),
            gpuHz = listOf(220_000_000, 401_000_000, 680_000_000)
        )

        val rows = clockLimitRows(listOf(1_459_200, 3_187_200), 401_000_000, steps)

        assertEquals(listOf(false, false, true), rows.map { it.isGpu })
        assertEquals(listOf(1, 1, 1), rows.map { it.index })
        assertEquals(listOf(false, true, false), rows.map { it.isStock })
    }

    @Test
    fun `a cpu group missing from the profile starts at stock`() {
        val steps = ClockSteps(
            cpuGroups = listOf(
                CpuGroupSteps(listOf(0), listOf(300_000, 1_000_000)),
                CpuGroupSteps(listOf(1), listOf(400_000, 2_000_000))
            ),
            gpuHz = listOf(100_000_000)
        )

        val rows = clockLimitRows(listOf(300_000), 100_000_000, steps)

        assertEquals(listOf(0, 1, 0), rows.map { it.index })
    }
}
