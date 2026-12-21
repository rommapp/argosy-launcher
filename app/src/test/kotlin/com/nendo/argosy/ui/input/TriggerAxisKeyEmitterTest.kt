package com.nendo.argosy.ui.input

import android.view.InputDevice
import android.view.MotionEvent
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Test

class TriggerAxisKeyEmitterTest {

    private val pad = 7
    private val emitter = TriggerAxisKeyEmitter()

    private fun motion(ltrigger: Float): MotionEvent {
        val device = mockk<InputDevice> { every { id } returns pad }
        return mockk {
            every { getDevice() } returns device
            every { getAxisValue(any<Int>()) } returns 0f
            every { getAxisValue(MotionEvent.AXIS_LTRIGGER) } returns ltrigger
        }
    }

    @Test
    fun `a trigger resting near half travel presses once`() {
        val edges = listOf(0.62f, 0.5f, 0.62f, 0.45f, 0.65f, 0.55f)
            .flatMap { emitter.axisEdges(motion(it)) }
        assertEquals(listOf(true), edges.map { it.pressed })
    }

    @Test
    fun `a trigger pressed again after a full release presses twice`() {
        val edges = listOf(0.7f, 0.2f, 0.7f).flatMap { emitter.axisEdges(motion(it)) }
        assertEquals(listOf(true, false, true), edges.map { it.pressed })
    }
}
