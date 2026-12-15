package com.nendo.argosy.hardware.overlay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FramePacingTest {

    private val refresh60 = 16_666_667L

    private fun presentTimes(intervals: List<Long>): List<Long> =
        intervals.runningFold(1_000_000_000L) { at, gap -> at + gap }

    @Test
    fun `a steady 60 fps game on a 60 hz screen is all on target`() {
        val window = FramePacing.analyze(presentTimes(List(120) { refresh60 }), refresh60)
        assertEquals(refresh60, window.targetNs)
        assertEquals(FramePacing.WINDOW_FRAMES, window.bars.size)
        assertTrue(window.bars.all { it.onTarget })
        assertEquals(60, window.fps)
    }

    @Test
    fun `a locked 30 fps game paces to two refreshes and reads on target`() {
        val window = FramePacing.analyze(presentTimes(List(60) { 2 * refresh60 }), refresh60)
        assertEquals(2 * refresh60, window.targetNs)
        assertTrue(window.bars.all { it.onTarget })
        assertEquals(30, window.fps)
    }

    @Test
    fun `a late frame reads off target and its neighbours stay on`() {
        val intervals = List(40) { refresh60 } + 3 * refresh60 + List(40) { refresh60 }
        val window = FramePacing.analyze(presentTimes(intervals), refresh60)
        assertEquals(refresh60, window.targetNs)
        assertEquals(1, window.bars.count { !it.onTarget })
        assertEquals(3 * refresh60, window.bars.single { !it.onTarget }.frameNs)
    }

    @Test
    fun `jitter under half a refresh still reads on target`() {
        val intervals = List(30) { if (it % 2 == 0) refresh60 + refresh60 / 3 else refresh60 - refresh60 / 3 }
        val window = FramePacing.analyze(presentTimes(intervals), refresh60)
        assertTrue(window.bars.all { it.onTarget })
    }

    @Test
    fun `an even split between two rates paces to the faster one`() {
        val intervals = List(20) { if (it % 2 == 0) refresh60 else 2 * refresh60 }
        val window = FramePacing.analyze(presentTimes(intervals), refresh60)
        assertEquals(refresh60, window.targetNs)
        assertEquals(10, window.bars.count { !it.onTarget })
    }

    @Test
    fun `the most common rate wins whichever comes first`() {
        val mostlySlow = List(5) { refresh60 } + List(15) { 2 * refresh60 }
        val mostlyFast = List(15) { refresh60 } + List(5) { 2 * refresh60 }
        assertEquals(2 * refresh60, FramePacing.analyze(presentTimes(mostlySlow), refresh60).targetNs)
        assertEquals(refresh60, FramePacing.analyze(presentTimes(mostlyFast), refresh60).targetNs)
        assertEquals(2 * refresh60, FramePacing.analyze(presentTimes(mostlySlow.reversed()), refresh60).targetNs)
    }

    @Test
    fun `a 120 hz screen paces a 60 fps game to two refreshes`() {
        val refresh120 = 8_333_333L
        val window = FramePacing.analyze(presentTimes(List(90) { 2 * refresh120 }), refresh120)
        assertEquals(2 * refresh120, window.targetNs)
        assertTrue(window.bars.all { it.onTarget })
    }

    @Test
    fun `an unknown refresh period falls back to 60 hz`() {
        val window = FramePacing.analyze(presentTimes(List(30) { refresh60 }), null)
        assertEquals(refresh60, window.targetNs)
    }

    @Test
    fun `too few frames give an empty window`() {
        assertEquals(FramePacingWindow(), FramePacing.analyze(emptyList(), refresh60))
        assertEquals(FramePacingWindow(), FramePacing.analyze(listOf(5L), refresh60))
    }
}
