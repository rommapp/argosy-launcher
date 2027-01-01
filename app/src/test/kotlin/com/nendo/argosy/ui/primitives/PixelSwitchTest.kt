package com.nendo.argosy.ui.primitives

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PixelSwitchTest {

    private val track = 22

    @Test
    fun `the knob rests the same distance from either end`() {
        val off = switchKnobLeft(0f, track)
        val on = switchKnobLeft(1f, track)

        assertEquals(off, track - on - SWITCH_KNOB)
    }

    @Test
    fun `the knob crosses the track one way`() {
        val path = (0..10).map { switchKnobLeft(it / 10f, track) }

        assertEquals(path.sorted(), path)
        assertTrue(path.distinct().size > 4)
    }
}
