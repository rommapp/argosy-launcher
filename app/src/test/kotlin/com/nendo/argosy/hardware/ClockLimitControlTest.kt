package com.nendo.argosy.hardware

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClockLimitControlTest {

    private val tables = QualcommClockTables(
        policies = listOf(CpuPolicyTable(0, listOf(300_000, 1_000_000, 2_000_000))),
        gpuHz = listOf(200_000_000, 680_000_000)
    )
    private val writer = ClockLimitWriter(
        java.io.File("/"),
        tables,
        listOf(listOf(0, 1, 2, 3)),
        CpuCeilingRoute.CoolingDevices(listOf("/sys/class/thermal/cooling_device1/cur_state"))
    )

    @Test
    fun `a tested board gets its writer`() {
        val commands = mutableListOf<String>()
        val control = ClockLimitControl("kalama", false, { writer }) { commands += it; Result.success("") }

        assertTrue(control.isAvailable)
        assertTrue(control.apply(ClockLimits(listOf(1_000_000), 200_000_000)))
        assertEquals(
            listOf(
                "echo 1 > /sys/class/thermal/cooling_device1/cur_state",
                "echo 200000000 > /sys/class/kgsl/kgsl-3d0/devfreq/max_freq",
                "echo 200000000 > /sys/class/kgsl/kgsl-3d0/max_gpuclk"
            ),
            commands
        )
    }

    @Test
    fun `an untested board never probes sysfs`() {
        var probed = false
        val control = ClockLimitControl("lahaina", false, { probed = true; writer }) { Result.success("") }

        assertFalse(control.isAvailable)
        assertNull(control.stock)
        assertFalse(control.clear())
        assertFalse(probed)
    }

    @Test
    fun `debug builds reach untested boards`() {
        val control = ClockLimitControl("lahaina", true, { writer }) { Result.success("") }

        assertTrue(control.isAvailable)
        assertEquals(ClockLimits(listOf(2_000_000), 680_000_000), control.stock)
    }

    @Test
    fun `a tested board without a route is unavailable`() {
        val control = ClockLimitControl("kona", false, { null }) { Result.success("") }

        assertFalse(control.isAvailable)
        assertFalse(control.apply(ClockLimits(listOf(1_000_000), 200_000_000)))
    }
}
