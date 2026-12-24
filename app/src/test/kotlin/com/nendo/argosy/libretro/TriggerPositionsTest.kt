package com.nendo.argosy.libretro

import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import com.nendo.argosy.data.repository.InputSource
import com.nendo.argosy.data.repository.RetroButton
import com.nendo.argosy.libretro.TriggerPositions.Hold
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TriggerPositionsTest {

    private val pad = mockk<InputDevice> {
        every { id } returns 7
        every { vendorId } returns 1234
        every { productId } returns 5678
        every { descriptor } returns "pad"
        every { name } returns "Pad"
    }
    private val mapper = ControllerInputMapper()
    private var hold = Hold.NONE
    private val sent = mutableListOf<Triple<Int, Float, Int>>()
    private val positions = TriggerPositions(mapper, { 1 }, { _, _ -> hold }) { key, position, port ->
        sent += Triple(key, position, port)
    }

    private fun map(vararg bindings: Pair<InputSource, Int>) =
        mapper.setExtendedMappings(mapOf("1234:5678:pad" to mapOf(*bindings)))

    private fun press(vararg axes: Pair<Int, Float>, source: Int = InputDevice.SOURCE_JOYSTICK) {
        val values = axes.toMap()
        positions.onMotion(mockk {
            every { this@mockk.source } returns source
            every { device } returns pad
            every { getAxisValue(any()) } answers { values[firstArg<Int>()] ?: 0f }
        })
    }

    @Test
    fun `a half press reaches the button as a half press, on the player's port`() {
        press(MotionEvent.AXIS_GAS to 0.5f)

        val (key, position, port) = sent.single()
        assertEquals(KeyEvent.KEYCODE_BUTTON_R2, key)
        assertEquals(0.5f, position, 0.001f)
        assertEquals(1, port)
    }

    @Test
    fun `a trigger that rests slightly above zero reads as released and one near its end as full`() {
        press(MotionEvent.AXIS_BRAKE to 0.005f)
        assertTrue(sent.isEmpty())

        press(MotionEvent.AXIS_BRAKE to 0.97f)
        assertEquals(1f, sent.single().second, 0f)
    }

    @Test
    fun `a remapped trigger sends its position to the button it was given`() {
        map(InputSource.Button(KeyEvent.KEYCODE_BUTTON_R2) to RetroButton.L2)
        press(MotionEvent.AXIS_GAS to 0.5f)

        assertEquals(KeyEvent.KEYCODE_BUTTON_L2, sent.single().first)
    }

    @Test
    fun `a trigger mapped by its axis follows that mapping`() {
        map(InputSource.AnalogDirection(MotionEvent.AXIS_GAS, positive = true) to RetroButton.X)
        press(MotionEvent.AXIS_GAS to 0.5f, MotionEvent.AXIS_RTRIGGER to 0.5f)

        assertEquals(KeyEvent.KEYCODE_BUTTON_X, sent.single().first)
    }

    @Test
    fun `an unbound trigger sends nothing`() {
        map(InputSource.Button(KeyEvent.KEYCODE_BUTTON_A) to RetroButton.A)
        press(MotionEvent.AXIS_GAS to 0.5f)

        assertTrue(sent.isEmpty())
    }

    @Test
    fun `a trigger reported on two axes counts once, at its deepest`() {
        press(MotionEvent.AXIS_RTRIGGER to 0.5f, MotionEvent.AXIS_GAS to 0.95f)

        assertEquals(1f, sent.single().second, 0f)
    }

    @Test
    fun `letting go sends zero once`() {
        press(MotionEvent.AXIS_GAS to 0.5f)
        press()
        press()

        assertEquals(listOf(KeyEvent.KEYCODE_BUTTON_R2 to 0f), sent.drop(1).map { it.first to it.second })
    }

    @Test
    fun `a trigger that fired a hotkey stays muted until it is let go`() {
        hold = Hold.UNTIL_RELEASED
        press(MotionEvent.AXIS_GAS to 0.8f)
        hold = Hold.NONE
        press(MotionEvent.AXIS_GAS to 0.3f)
        assertTrue(sent.isEmpty())

        press()
        press(MotionEvent.AXIS_GAS to 0.5f)
        assertEquals(1, sent.size)
    }

    @Test
    fun `a trigger held back for a possible combo gets its position back without moving`() {
        hold = Hold.WHILE_WAITING
        press(MotionEvent.AXIS_GAS to 0.5f)
        assertTrue(sent.isEmpty())

        hold = Hold.NONE
        positions.refresh()
        assertEquals(0.5f, sent.single().second, 0.001f)
    }

    @Test
    fun `opening a menu releases every trigger`() {
        press(MotionEvent.AXIS_GAS to 0.5f, MotionEvent.AXIS_BRAKE to 0.5f)
        sent.clear()
        positions.releaseAll()

        assertEquals(setOf(KeyEvent.KEYCODE_BUTTON_R2, KeyEvent.KEYCODE_BUTTON_L2), sent.map { it.first }.toSet())
        assertTrue(sent.all { it.second == 0f })
    }

    @Test
    fun `touches and mice send nothing`() {
        press(MotionEvent.AXIS_GAS to 0.5f, source = InputDevice.SOURCE_MOUSE)

        assertTrue(sent.isEmpty())
    }
}
