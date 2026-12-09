package com.nendo.argosy.hardware

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ClockLimitWriterTest {

    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `boost steps join each policy table`() {
        val tables = RootedQualcommPerformance.readTables(buildTree())!!

        assertEquals(listOf(16, 20, 21), tables.policies.map { it.frequenciesKhz.size })
        assertEquals(2_803_200, tables.policies[1].maxKhz)
        assertEquals(3_187_200, tables.policies[2].maxKhz)
    }

    @Test
    fun `an unreadable cpuinfo bound still leaves the listed steps`() {
        val root = buildTree(cooling = true)
        POLICIES.forEach { (id) -> File(root, "$CPUFREQ/policy$id/cpuinfo_min_freq").delete() }

        val writer = ClockLimitWriter.detect(root)!!

        assertEquals(listOf(16, 20, 21), writer.tables.policies.map { it.frequenciesKhz.size })
        assertTrue(writer.cpuRoute is CpuCeilingRoute.CoolingDevices)
    }

    @Test
    fun `cooling devices win when one matches every policy`() {
        val root = buildTree(cooling = true, msm = true)

        val writer = ClockLimitWriter.detect(root)!!

        val route = writer.cpuRoute as CpuCeilingRoute.CoolingDevices
        assertEquals(
            listOf(1, 2, 3).map { File(root, "$THERMAL/cooling_device$it/cur_state").path },
            route.statePaths
        )
    }

    @Test
    fun `a cooling device whose range differs from its table falls back to msm_performance`() {
        val root = buildTree(cooling = true, msm = true)
        File(root, "$THERMAL/cooling_device2/max_state").writeText("18\n")

        val route = ClockLimitWriter.detect(root)!!.cpuRoute

        assertTrue(route is CpuCeilingRoute.MsmPerformance)
    }

    @Test
    fun `no cooling devices and no msm_performance means no writer`() {
        assertNull(ClockLimitWriter.detect(buildTree()))
        assertNotNull(ClockLimitWriter.detect(buildTree(msm = true)))
    }

    @Test
    fun `cooling states count steps below the top and snap a ceiling down to a step`() {
        val root = buildTree(cooling = true)
        val writer = ClockLimitWriter.detect(root)!!

        assertTrue(writer.apply(ClockLimits(listOf(1_459_200, 2_000_000, 3_187_200), 680_000_000), ShellRunner()))

        assertEquals("5", state(root, 1))
        assertEquals("7", state(root, 2))
        assertEquals("0", state(root, 3))
    }

    @Test
    fun `a ceiling below the lowest step holds the lowest step`() {
        val root = buildTree(cooling = true)
        val writer = ClockLimitWriter.detect(root)!!

        writer.apply(ClockLimits(listOf(100_000, 100_000, 100_000), 1), ShellRunner())

        assertEquals("15", state(root, 1))
        assertEquals("19", state(root, 2))
        assertEquals("20", state(root, 3))
        assertEquals("124800000", gpu(root, "max_gpuclk"))
    }

    @Test
    fun `the gpu ceiling snaps down to a step and lands in both nodes`() {
        val root = buildTree(cooling = true)
        val writer = ClockLimitWriter.detect(root)!!

        writer.apply(writer.stock.copy(gpuMaxHz = 600_000_000), ShellRunner())

        assertEquals("550000000", gpu(root, "max_gpuclk"))
        assertEquals("550000000", gpu(root, "devfreq/max_freq"))
    }

    @Test
    fun `clearing returns every cooling state to zero and the gpu to its top`() {
        val root = buildTree(cooling = true)
        val writer = ClockLimitWriter.detect(root)!!
        writer.apply(ClockLimits(listOf(1_459_200, 2_054_400, 2_342_400), 401_000_000), ShellRunner())

        assertTrue(writer.clear(ShellRunner()))

        assertEquals(listOf("0", "0", "0"), listOf(1, 2, 3).map { state(root, it) })
        assertEquals("680000000", gpu(root, "max_gpuclk"))
    }

    @Test
    fun `msm_performance takes one entry per cpu and lifts a top-step ceiling`() {
        val root = buildTree(msm = true)
        val writer = ClockLimitWriter.detect(root)!!

        writer.apply(ClockLimits(listOf(1_459_200, 2_803_200, 2_100_000), 680_000_000), ShellRunner())

        assertEquals(
            "0:1459200 1:1459200 2:1459200 3:4294967295 4:4294967295 5:4294967295 6:4294967295 7:2092800",
            File(root, MSM).readText().trim()
        )
    }

    @Test
    fun `steps name the cores each group covers on every route`() {
        val cooling = ClockLimitWriter.detect(buildTree(cooling = true))!!

        assertEquals(listOf(listOf(0, 1, 2), listOf(3, 4, 5, 6), listOf(7)), cooling.steps.cpuGroups.map { it.cpus })
        assertEquals(21, cooling.steps.cpuGroups[2].stepsKhz.size)
        assertEquals(GPU_TABLE.sorted(), cooling.steps.gpuHz)
    }

    @Test
    fun `a failing root route reports the write as failed`() {
        val writer = ClockLimitWriter.detect(buildTree(cooling = true))!!

        val applied = writer.apply(writer.stock) { Result.failure<String>(IllegalStateException("refused")) }

        assertEquals(false, applied)
    }

    @Test
    fun `one refused write still lets the rest land and reports failure`() {
        val root = buildTree(cooling = true)
        val writer = ClockLimitWriter.detect(root)!!
        val shell = ShellRunner()

        val applied = writer.apply(ClockLimits(listOf(1_459_200, 2_054_400, 2_342_400), 401_000_000)) { command ->
            if ("cooling_device2" in command) Result.failure<String>(IllegalStateException("refused")) else shell(command)
        }

        assertEquals(false, applied)
        assertEquals("5", state(root, 1))
        assertEquals("6", state(root, 3))
        assertEquals("401000000", gpu(root, "max_gpuclk"))
    }

    private fun state(root: File, device: Int) = File(root, "$THERMAL/cooling_device$device/cur_state").readText().trim()

    private fun gpu(root: File, node: String) = File(root, "$GPU/$node").readText().trim()

    private fun buildTree(cooling: Boolean = false, msm: Boolean = false): File {
        val root = folder.newFolder()
        POLICIES.forEach { (id, listed, boost) ->
            val dir = File(root, "$CPUFREQ/policy$id").apply { mkdirs() }
            File(dir, "scaling_available_frequencies").writeText(listed.joinToString(" ") + " \n")
            if (boost.isNotEmpty()) File(dir, "scaling_boost_frequencies").writeText(boost.joinToString(" ") + " \n")
            File(dir, "cpuinfo_min_freq").writeText("${listed.first()}\n")
            File(dir, "cpuinfo_max_freq").writeText("${(listed + boost).last()}\n")
            File(dir, "related_cpus").writeText(RELATED.getValue(id).joinToString(" ") + "\n")
        }
        val devfreq = File(root, "$GPU/devfreq").apply { mkdirs() }
        File(devfreq, "available_frequencies").writeText(GPU_TABLE.joinToString(" ") + " \n")
        File(devfreq, "max_freq").writeText("${GPU_TABLE.max()}\n")
        File(root, "$GPU/max_gpuclk").writeText("${GPU_TABLE.max()}\n")
        if (cooling) {
            POLICIES.forEachIndexed { i, (id, listed, boost) ->
                val dir = File(root, "$THERMAL/cooling_device${i + 1}").apply { mkdirs() }
                File(dir, "type").writeText("cpufreq-cpu$id\n")
                File(dir, "max_state").writeText("${listed.size + boost.size - 1}\n")
                File(dir, "cur_state").writeText("0\n")
            }
            File(root, "$THERMAL/cooling_device9").apply { mkdirs() }.let { File(it, "type").writeText("gpu\n") }
        }
        if (msm) File(root, MSM).apply { parentFile!!.mkdirs() }.writeText("0:4294967295\n")
        return root
    }

    private class ShellRunner : (String) -> Result<String> {
        override fun invoke(command: String): Result<String> {
            command.split("; ").forEach { step ->
                val (value, target) = WRITE.matchEntire(step)?.destructured ?: return@forEach
                File(target).writeText("$value\n")
            }
            return Result.success("")
        }

        private companion object {
            val WRITE = Regex("echo (.+) > (\\S+)")
        }
    }

    private companion object {
        const val CPUFREQ = "sys/devices/system/cpu/cpufreq"
        const val GPU = "sys/class/kgsl/kgsl-3d0"
        const val THERMAL = "sys/class/thermal"
        const val MSM = "sys/module/msm_performance/parameters/cpu_max_freq"

        val GPU_TABLE = listOf(
            680_000_000, 615_000_000, 550_000_000, 475_000_000, 401_000_000, 348_000_000, 295_000_000,
            220_000_000, 124_800_000
        )

        val RELATED = mapOf(0 to listOf(0, 1, 2), 3 to listOf(3, 4, 5, 6), 7 to listOf(7))

        val POLICIES = listOf(
            Triple(
                0,
                listOf(
                    307_200, 441_600, 556_800, 672_000, 787_200, 902_400, 1_017_600, 1_113_600, 1_228_800,
                    1_344_000, 1_459_200, 1_555_200, 1_670_400, 1_785_600, 1_900_800, 2_016_000
                ),
                emptyList()
            ),
            Triple(
                3,
                listOf(
                    499_200, 614_400, 729_600, 844_800, 940_800, 1_056_000, 1_171_200, 1_286_400, 1_401_600,
                    1_536_000, 1_651_200, 1_785_600, 1_920_000, 2_054_400, 2_188_800, 2_323_200, 2_457_600,
                    2_592_000, 2_707_200
                ),
                listOf(2_803_200)
            ),
            Triple(
                7,
                listOf(
                    595_200, 729_600, 864_000, 998_400, 1_132_800, 1_248_000, 1_363_200, 1_478_400, 1_593_600,
                    1_708_800, 1_843_200, 1_977_600, 2_092_800, 2_227_200, 2_342_400, 2_476_800, 2_592_000,
                    2_726_400, 2_841_600, 2_956_800
                ),
                listOf(3_187_200)
            )
        )
    }
}
