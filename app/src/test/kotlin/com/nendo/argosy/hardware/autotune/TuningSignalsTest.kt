package com.nendo.argosy.hardware.autotune

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TuningSignalsTest {

    @Test
    fun `proc stat parses each core and skips the aggregate line`() {
        val parsed = ProcStat.parse(THOR_STAT)

        assertEquals((0..7).toSet(), parsed.keys)
        assertEquals(CpuJiffies(busy = 15_422_229, total = 182_415_471), parsed[0])
    }

    @Test
    fun `proc stat drops malformed and empty input`() {
        assertTrue(ProcStat.parse(emptyList()).isEmpty())
        val parsed = ProcStat.parse(
            listOf("", "garbage", "cpu3 1 2 x 4 5", "cpu4 1 2", "cpu5 10 0 10 80 0 0 0 0 0 0")
        )

        assertEquals(setOf(5), parsed.keys)
        assertEquals(CpuJiffies(busy = 20, total = 100), parsed[5])
    }

    @Test
    fun `a group reads as its busiest core`() {
        val previous = ProcStat.parse(THOR_STAT)
        val current = advance(
            previous,
            mapOf(0 to (80L to 100L), 1 to (20L to 100L), 2 to (50L to 100L), 3 to (10L to 100L))
        )

        assertEquals(listOf(80, 10, null), ProcStat.groupBusyPercent(previous, current, THOR_GROUPS))
    }

    @Test
    fun `a group with no data or no elapsed jiffies is null`() {
        val previous = ProcStat.parse(THOR_STAT)

        assertEquals(listOf(null, null, null), ProcStat.groupBusyPercent(previous, previous, THOR_GROUPS))
        assertEquals(listOf<Int?>(null), ProcStat.groupBusyPercent(previous, previous, listOf(listOf(9))))
        assertEquals(listOf(null, null, null), ProcStat.groupBusyPercent(emptyMap(), previous, THOR_GROUPS))
    }

    @Test
    fun `latency keeps the refresh period and drops empty slots`() {
        val parsed = SurfaceFlingerLatency.parse(listOf("8333333", "0\t0\t0", "0\t0\t0"))

        assertEquals(8_333_333L, parsed.refreshPeriodNs)
        assertTrue(parsed.presentTimesNs.isEmpty())
        assertNull(SurfaceFlingerLatency.fps(parsed.presentTimesNs))
    }

    @Test
    fun `latency drops pending frames and zero rows`() {
        val parsed = SurfaceFlingerLatency.parse(
            listOf(
                "8333333",
                "0\t0\t0",
                "${BASE_NS}\t${BASE_NS + 1_000}\t${BASE_NS - 2_000_000}",
                "${BASE_NS + FRAME_NS}\t9223372036854775807\t${BASE_NS + FRAME_NS - 2_000_000}",
                "${BASE_NS + FRAME_NS}\t${BASE_NS + FRAME_NS + 1_000}\t${BASE_NS + FRAME_NS - 2_000_000}"
            )
        )

        assertEquals(listOf(BASE_NS + 1_000, BASE_NS + FRAME_NS + 1_000), parsed.presentTimesNs)
    }

    @Test
    fun `latency tolerates empty and malformed input`() {
        assertEquals(FrameLatency(null, emptyList()), SurfaceFlingerLatency.parse(emptyList()))
        assertEquals(
            FrameLatency(null, emptyList()),
            SurfaceFlingerLatency.parse(listOf("not a number", "1\tx\t3", "1\t2"))
        )
    }

    @Test
    fun `sixty frames across one second read as sixty fps`() {
        val parsed = SurfaceFlingerLatency.parse(latencyLines((0 until 60).map { BASE_NS + it * FRAME_NS }))

        assertEquals(60.0, SurfaceFlingerLatency.fps(parsed.presentTimesNs)!!, 0.01)
    }

    @Test
    fun `a stutter lowers the frame rate`() {
        val times = listOf(BASE_NS, BASE_NS + FRAME_NS, BASE_NS + 2 * FRAME_NS, BASE_NS + 2 * FRAME_NS + 500_000_000)
        val parsed = SurfaceFlingerLatency.parse(latencyLines(times))

        assertEquals(5.625, SurfaceFlingerLatency.fps(parsed.presentTimesNs)!!, 0.01)
    }

    @Test
    fun `fps needs two frames`() {
        assertNull(SurfaceFlingerLatency.fps(emptyList()))
        assertNull(SurfaceFlingerLatency.fps(listOf(BASE_NS)))
    }

    @Test
    fun `layer pick prefers blast and ignores background layers`() {
        val picked = GameLayer.resolve(SF_LIST) { it.contains("libretro.slot.LibretroSlot") }

        assertEquals("SurfaceView[$SLOT_WINDOW](BLAST)#18975", picked)
    }

    @Test
    fun `layer pick falls back to the plain layer and returns null without a match`() {
        val plainOnly = listOf("SurfaceView[$SLOT_WINDOW]#18970", "Background for SurfaceView[$SLOT_WINDOW]#18972")

        assertEquals("SurfaceView[$SLOT_WINDOW]#18970", GameLayer.resolve(plainOnly) { it.contains("LibretroSlot") })
        assertNull(GameLayer.resolve(SF_LIST) { it.startsWith("org.ppsspp.ppsspp") })
        assertNull(GameLayer.resolve(emptyList()) { true })
    }

    @Test
    fun `layer pick reads the layer name out of requested layer state lines`() {
        val androidFifteen = listOf(
            "RequestedLayerState{3062277 ActivityRecordInputSink $SLOT_WINDOW#11184 parentId=11174 z=-2147483648}",
            "RequestedLayerState{Background for SurfaceView[$SLOT_WINDOW]#11182 parentId=11180 relativeParentId=11176 z=-2147483648}",
            "RequestedLayerState{SurfaceView[$SLOT_WINDOW](BLAST)#11181 parentId=11180}",
            "RequestedLayerState{ActivityRecord{7271ee4 u0 $SLOT_WINDOW#11174 parentId=11173}",
            "RequestedLayerState{SurfaceView[$SLOT_WINDOW]#11180 parentId=11179 relativeParentId=11176 z=-2}"
        )

        assertEquals(
            "SurfaceView[$SLOT_WINDOW](BLAST)#11181",
            GameLayer.resolve(androidFifteen) { it.contains("libretro.slot.LibretroSlot") }
        )
    }

    @Test
    fun `layer pick matches an external emulator by package prefix`() {
        val lines = SF_LIST + "SurfaceView[org.ppsspp.ppsspp/org.ppsspp.ppsspp.PpssppActivity](BLAST)#20011"

        assertEquals(
            "SurfaceView[org.ppsspp.ppsspp/org.ppsspp.ppsspp.PpssppActivity](BLAST)#20011",
            GameLayer.resolve(lines) { it.startsWith("org.ppsspp.ppsspp/") }
        )
    }

    @Test
    fun `layer pick falls back to the window layer when the game does not draw into its SurfaceView`() {
        val gameNative = listOf(
            "RequestedLayerState{2e1b733 app.gamenative/app.gamenative.MainActivity#21241 parentId=21236}",
            "RequestedLayerState{SurfaceView[app.gamenative/app.gamenative.MainActivity]#21263 parentId=21262 relativeParentId=21247 z=-2}",
            "RequestedLayerState{Bounds for - app.gamenative/app.gamenative.MainActivity#21262 parentId=21247}",
            "RequestedLayerState{ActivityRecord{68affd u0 app.gamenative/.MainActivity#21236 parentId=21235}",
            "RequestedLayerState{app.gamenative/app.gamenative.MainActivity#21247 parentId=21241}",
            "RequestedLayerState{SurfaceView[app.gamenative/app.gamenative.MainActivity](BLAST)#21264 parentId=21263}"
        )
        val matches: (String) -> Boolean = { it.startsWith("app.gamenative/") }
        val windowLayer = "app.gamenative/app.gamenative.MainActivity#21247"

        assertEquals(windowLayer, GameLayer.resolve(gameNative, drawsFrames = { it == windowLayer }, windowMatches = matches))
        assertEquals(
            "SurfaceView[app.gamenative/app.gamenative.MainActivity](BLAST)#21264",
            GameLayer.resolve(gameNative, drawsFrames = { true }, windowMatches = matches)
        )
        assertEquals(
            "SurfaceView[app.gamenative/app.gamenative.MainActivity](BLAST)#21264",
            GameLayer.resolve(gameNative, drawsFrames = { false }, windowMatches = matches)
        )
    }

    @Test
    fun `GameNative's scanout layer is its game layer with or without a parent`() {
        val scanout = "gndrm-scanout#21266"
        val portal = listOf(
            "RequestedLayerState{SurfaceView[app.gamenative/app.gamenative.MainActivity](BLAST)#21264 parentId=21263}",
            "RequestedLayerState{app.gamenative/app.gamenative.MainActivity#21247 parentId=21241}",
            "RequestedLayerState{gndrm-cursor#21267}",
            "RequestedLayerState{$scanout}",
            "RequestedLayerState{$scanout" + "BackgroundColorLayer#2147485081 parentId=21266 !handle z=-2147483648}"
        )
        val odin = portal.map { it.replace("{$scanout}", "{$scanout parentId=21264}") }
        val matches = com.nendo.argosy.hardware.overlay.gameWindowMatcher("app.gamenative")
        val presenting = setOf(scanout, "app.gamenative/app.gamenative.MainActivity#21247")

        assertEquals(scanout, GameLayer.resolve(portal, drawsFrames = { it in presenting }, windowMatches = matches))
        assertEquals(scanout, GameLayer.resolve(odin, drawsFrames = { it in presenting }, windowMatches = matches))
        assertNull(GameLayer.resolve(portal) { it.startsWith("org.ppsspp.ppsspp/") })
    }

    @Test
    fun `script reads every section and clears latency after reading it`() {
        val layer = "SurfaceView[$SLOT_WINDOW](BLAST)#18975"
        val script = TuningProbeScript.build(THOR_GROUPS, layer)
        val quoted = "'$layer'"

        assertTrue(script.contains("grep '^cpu[0-9]' /proc/stat"))
        assertTrue(script.contains("/sys/class/kgsl/kgsl-3d0/gpu_busy_percentage"))
        listOf(0, 3, 7).forEach { policy ->
            assertTrue(script.contains("/sys/devices/system/cpu/cpufreq/policy$policy/scaling_cur_freq"))
        }
        assertTrue(script.contains("/sys/class/kgsl/kgsl-3d0/gpuclk"))
        val read = script.indexOf("dumpsys SurfaceFlinger --latency $quoted")
        val clear = script.indexOf("dumpsys SurfaceFlinger --latency-clear $quoted")
        assertTrue(read >= 0)
        assertTrue(clear > read)
    }

    @Test
    fun `script quotes a layer name holding a single quote`() {
        val script = TuningProbeScript.build(THOR_GROUPS, "SurfaceView[it's](BLAST)#1")

        assertTrue(script.contains("--latency 'SurfaceView[it'\\''s](BLAST)#1'"))
    }

    @Test
    fun `script without a layer skips the latency section`() {
        val script = TuningProbeScript.build(THOR_GROUPS, null)

        assertFalse(script.contains("dumpsys"))
    }

    @Test
    fun `parser reads a full probe output`() {
        val frames = (0 until 60).map { BASE_NS + it * FRAME_NS }
        val output = listOf("@@probe:stat") + THOR_STAT.drop(1) +
            listOf("@@probe:gpu_busy", "37 %") +
            listOf("@@probe:cpu_freq:0", "1785600", "@@probe:cpu_freq:3", "2419200", "@@probe:cpu_freq:7", "2841600") +
            listOf("@@probe:gpu_clk", "680000000") +
            listOf("@@probe:latency") + latencyLines(frames)

        val snapshot = TuningProbeScript.parse(output, THOR_GROUPS)

        assertEquals((0..7).toSet(), snapshot.cpuJiffies.keys)
        assertEquals(37, snapshot.gpuBusyPercent)
        assertEquals(listOf(1_785_600, 2_419_200, 2_841_600), snapshot.cpuCurKhz)
        assertEquals(680_000_000L, snapshot.gpuHz)
        assertEquals(8_333_333L, snapshot.refreshPeriodNs)
        assertEquals(frames, snapshot.presentTimesNs)
        assertEquals(60.0, snapshot.fps!!, 0.01)
    }

    @Test
    fun `parser tolerates missing and empty sections`() {
        val output = listOf("@@probe:gpu_busy", "@@probe:cpu_freq:3", "2419200", "stray line")

        val snapshot = TuningProbeScript.parse(output, THOR_GROUPS)

        assertTrue(snapshot.cpuJiffies.isEmpty())
        assertNull(snapshot.gpuBusyPercent)
        assertEquals(listOf(null, 2_419_200, null), snapshot.cpuCurKhz)
        assertNull(snapshot.gpuHz)
        assertTrue(snapshot.presentTimesNs.isEmpty())
        assertNull(snapshot.refreshPeriodNs)
        assertNull(snapshot.fps)
        assertEquals(
            TuningSnapshot(emptyMap(), null, listOf(null, null, null), null, emptyList(), null),
            TuningProbeScript.parse(emptyList(), THOR_GROUPS)
        )
    }

    private fun advance(sample: Map<Int, CpuJiffies>, deltas: Map<Int, Pair<Long, Long>>): Map<Int, CpuJiffies> =
        sample.mapValues { (cpu, jiffies) ->
            val (busy, total) = deltas[cpu] ?: (0L to 0L)
            CpuJiffies(jiffies.busy + busy, jiffies.total + total)
        }

    private fun latencyLines(presents: List<Long>): List<String> =
        listOf("8333333", "0\t0\t0") + presents.map { "${it - 1_000}\t$it\t${it - 4_000_000}" } + "0\t0\t0"

    private companion object {
        const val BASE_NS = 412_337_118_604_552L
        const val FRAME_NS = 16_666_667L
        const val SLOT_WINDOW = "com.nendo.argosy.debug/com.nendo.argosy.libretro.slot.LibretroSlot1Activity"
        val THOR_GROUPS = listOf(listOf(0, 1, 2), listOf(3, 4, 5, 6), listOf(7))
        val THOR_STAT = listOf(
            "cpu  32953998 1831752 17575290 1410409655 133594 5864087 928253 65283 0 0",
            "cpu0 7913735 312480 4825685 166965851 27391 2018589 331502 20238 0 0",
            "cpu1 7816174 308506 4510620 167928816 29656 1650606 231474 19695 0 0",
            "cpu2 7970011 309626 4532763 167589712 28132 1753054 343490 23881 0 0",
            "cpu3 2587837 286230 1104749 180279359 13891 129753 8774 733 0 0",
            "cpu4 2609267 164063 1099201 180399192 13530 126588 5686 204 0 0",
            "cpu5 1674627 194236 635132 181875565 9406 76909 3209 210 0 0",
            "cpu6 1660149 162547 626489 181931879 8792 76409 3209 200 0 0",
            "cpu7 722195 94061 240647 183439278 2793 32177 903 120 0 0"
        )
        val SF_LIST = listOf(
            "Display 4619827259835644672 HWC layer",
            "com.nendo.argosy.debug/com.nendo.argosy.libretro.slot.LibretroSlot1Activity#18960",
            "SurfaceView[$SLOT_WINDOW]#18970",
            "Background for SurfaceView[$SLOT_WINDOW]#18972",
            "SurfaceView[$SLOT_WINDOW](BLAST)#18975",
            "Background for SurfaceView[$SLOT_WINDOW](BLAST)#18977"
        )
    }
}
