package com.nendo.argosy.ui.input

import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TriggerAxisKeyEmitterTest {

    private val pad = 7
    private val mapper = -1
    private val l2 = KeyEvent.KEYCODE_BUTTON_L2
    private val emitter = TriggerAxisKeyEmitter()

    private fun motion(ltrigger: Float, brake: Float = 0f): MotionEvent {
        val device = mockk<InputDevice> { every { id } returns pad }
        return mockk {
            every { getDevice() } returns device
            every { getAxisValue(any<Int>()) } returns 0f
            every { getAxisValue(MotionEvent.AXIS_LTRIGGER) } returns ltrigger
            every { getAxisValue(MotionEvent.AXIS_BRAKE) } returns brake
        }
    }

    private fun key(action: Int, deviceId: Int = pad, repeat: Int = 0): KeyEvent = mockk {
        every { keyCode } returns l2
        every { getAction() } returns action
        every { repeatCount } returns repeat
        every { getDeviceId() } returns deviceId
    }

    private fun admittedEdges(ltrigger: Float, brake: Float = 0f): List<Boolean> =
        emitter.axisEdges(motion(ltrigger, brake)).filter(emitter::admitAxisEdge).map { it.pressed }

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

    @Test
    fun `both axes of one trigger make one press`() {
        assertEquals(listOf(true), admittedEdges(ltrigger = 0.9f, brake = 0.9f))
        assertEquals(listOf(false), admittedEdges(ltrigger = 0f, brake = 0f))
    }

    @Test
    fun `axes rising at different times make one press`() {
        assertEquals(listOf(true), admittedEdges(ltrigger = 0.9f, brake = 0f))
        assertEquals(emptyList<Boolean>(), admittedEdges(ltrigger = 0.9f, brake = 0.9f))
        assertEquals(emptyList<Boolean>(), admittedEdges(ltrigger = 0f, brake = 0.9f))
        assertEquals(listOf(false), admittedEdges(ltrigger = 0f, brake = 0f))
    }

    @Test
    fun `a digital key ahead of the axis owns the press`() {
        assertTrue(emitter.admitKey(key(KeyEvent.ACTION_DOWN)))
        assertEquals(emptyList<Boolean>(), admittedEdges(0.9f))
        assertEquals(emptyList<Boolean>(), admittedEdges(0f))
        assertTrue(emitter.admitKey(key(KeyEvent.ACTION_UP)))
    }

    @Test
    fun `a remapped key behind the axis is swallowed but its repeats pass`() {
        assertEquals(listOf(true), admittedEdges(0.9f))
        assertFalse(emitter.admitKey(key(KeyEvent.ACTION_DOWN, deviceId = mapper)))
        assertTrue(emitter.admitKey(key(KeyEvent.ACTION_DOWN, deviceId = mapper, repeat = 1)))
        assertFalse(emitter.admitKey(key(KeyEvent.ACTION_UP, deviceId = mapper)))
        assertEquals(listOf(false), admittedEdges(0f))
    }

    @Test
    fun `a key whose release was lost presses again`() {
        assertTrue(emitter.admitKey(key(KeyEvent.ACTION_DOWN)))
        assertTrue(emitter.admitKey(key(KeyEvent.ACTION_DOWN)))
    }

    @Test
    fun `keys other than the triggers pass untouched`() {
        val a = mockk<KeyEvent> { every { keyCode } returns KeyEvent.KEYCODE_BUTTON_A }
        assertTrue(emitter.admitKey(a))
    }
}
