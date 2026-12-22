package com.nendo.argosy.hardware.vpad

import android.view.KeyEvent
import android.view.MotionEvent
import com.nendo.argosy.data.repository.InputSource
import com.nendo.argosy.data.repository.RetroButton
import com.nendo.argosy.hardware.vpad.OutEvent.Target.ACTION
import com.nendo.argosy.hardware.vpad.OutEvent.Target.PAD
import com.nendo.argosy.hardware.vpad.VirtualPadLayout.EV_ABS
import com.nendo.argosy.hardware.vpad.VirtualPadLayout.EV_KEY
import com.nendo.argosy.hardware.vpad.VirtualPadLayout.EV_SYN
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PadRemapTest {

    private val layout = KeyLayout.parse(
        """
        key 0x130 BUTTON_A
        key 0x131 BUTTON_B
        key 0x138 BUTTON_L2
        key 0x220 DPAD_UP
        axis 0x00 X
        axis 0x01 Y
        axis 0x09 GAS
        axis 0x0a BRAKE
        axis 0x10 HAT_X
        axis 0x11 HAT_Y
        """.trimIndent()
    )

    private val ranges = mapOf(
        0x00 to AbsRange(0, 255),
        0x01 to AbsRange(0, 255),
        0x09 to AbsRange(0, 1023),
        0x0a to AbsRange(0, 1023),
        0x10 to AbsRange(-1, 1),
        0x11 to AbsRange(-1, 1)
    )

    private fun translator(mapping: Map<InputSource, Int>?, actionKeys: Set<Int> = emptySet()) =
        PadTranslator(layout, ranges).apply {
            this.actionKeys = actionKeys
            mapping?.let { applyRemap(PadRemap(it, null)) }
        }

    private fun PadTranslator.frame(vararg events: Triple<Int, Int, Int>): List<OutEvent> {
        events.forEach { (type, code, value) -> assertTrue(onEvent(type, code, value).isEmpty()) }
        return onEvent(EV_SYN, 0, 0)
    }

    private fun key(code: Int, value: Int) = Triple(EV_KEY, code, value)
    private fun abs(code: Int, value: Int) = Triple(EV_ABS, code, value)
    private fun button(keyCode: Int) = InputSource.Button(keyCode)

    @Test
    fun `a button remapped to a d-pad direction drives the hat instead of its own code`() {
        val pad = translator(mapOf(button(KeyEvent.KEYCODE_BUTTON_A) to RetroButton.UP))

        assertEquals(listOf(OutEvent(PAD, EV_ABS, VirtualPadLayout.ABS_HAT0Y, -1)), pad.frame(key(0x130, 1)))
        assertEquals(listOf(OutEvent(PAD, EV_ABS, VirtualPadLayout.ABS_HAT0Y, 0)), pad.frame(key(0x130, 0)))
    }

    @Test
    fun `a remapped d-pad direction ors with the source hat`() {
        val pad = translator(mapOf(button(KeyEvent.KEYCODE_BUTTON_A) to RetroButton.RIGHT))

        assertEquals(listOf(OutEvent(PAD, EV_ABS, VirtualPadLayout.ABS_HAT0X, -1)), pad.frame(abs(0x10, -1)))
        assertEquals(listOf(OutEvent(PAD, EV_ABS, VirtualPadLayout.ABS_HAT0X, 0)), pad.frame(key(0x130, 1)))
        assertEquals(listOf(OutEvent(PAD, EV_ABS, VirtualPadLayout.ABS_HAT0X, 1)), pad.frame(abs(0x10, 0)))
    }

    @Test
    fun `a button remapped to L2 presses the trigger button and the full trigger axis`() {
        val pad = translator(mapOf(button(KeyEvent.KEYCODE_BUTTON_A) to RetroButton.L2))

        assertEquals(
            listOf(OutEvent(PAD, EV_KEY, 312, 1), OutEvent(PAD, EV_ABS, VirtualPadLayout.ABS_BRAKE, VirtualPadLayout.TRIGGER_MAX)),
            pad.frame(key(0x130, 1))
        )
        assertEquals(
            listOf(OutEvent(PAD, EV_KEY, 312, 0), OutEvent(PAD, EV_ABS, VirtualPadLayout.ABS_BRAKE, 0)),
            pad.frame(key(0x130, 0))
        )
    }

    @Test
    fun `an L2 key bound to itself drives only the trigger button`() {
        val pad = translator(mapOf(button(KeyEvent.KEYCODE_BUTTON_L2) to RetroButton.L2))

        assertEquals(listOf(OutEvent(PAD, EV_KEY, 312, 1)), pad.frame(key(0x138, 1)))
    }

    @Test
    fun `an analog trigger passes through rescaled while its mapping leaves L2 alone`() {
        val pad = translator(mapOf(button(KeyEvent.KEYCODE_BUTTON_L2) to RetroButton.L2))

        assertEquals(
            listOf(OutEvent(PAD, EV_ABS, VirtualPadLayout.ABS_BRAKE, VirtualPadLayout.TRIGGER_MAX)),
            pad.frame(abs(0x0a, 1023))
        )
    }

    @Test
    fun `an analog trigger remapped to a button presses it and holds the trigger axis at zero`() {
        val pad = translator(mapOf(button(KeyEvent.KEYCODE_BUTTON_L2) to RetroButton.A))

        assertEquals(listOf(OutEvent(PAD, EV_KEY, 304, 1)), pad.frame(abs(0x0a, 1023)))
        assertEquals(listOf(OutEvent(PAD, EV_KEY, 304, 0)), pad.frame(abs(0x0a, 0)))
    }

    @Test
    fun `an analog direction bound to a button presses past the analog threshold and the stick passes through`() {
        val pad = translator(mapOf(InputSource.AnalogDirection(MotionEvent.AXIS_X, positive = true) to RetroButton.A))

        assertEquals(
            listOf(OutEvent(PAD, EV_ABS, VirtualPadLayout.ABS_X, 32767), OutEvent(PAD, EV_KEY, 304, 1)),
            pad.frame(abs(0x00, 255))
        )
        assertEquals(
            listOf(OutEvent(PAD, EV_ABS, VirtualPadLayout.ABS_X, 8352), OutEvent(PAD, EV_KEY, 304, 0)),
            pad.frame(abs(0x00, 160))
        )
    }

    @Test
    fun `an unsigned stick is rescaled onto the Pn range while a remap is active`() {
        val pad = translator(mapOf(button(KeyEvent.KEYCODE_BUTTON_A) to RetroButton.B))

        assertEquals(listOf(OutEvent(PAD, EV_ABS, VirtualPadLayout.ABS_Y, -32767)), pad.frame(abs(0x01, 0)))
    }

    @Test
    fun `a bindable key the remap leaves unbound reaches nothing`() {
        val pad = translator(mapOf(button(KeyEvent.KEYCODE_BUTTON_A) to RetroButton.A))

        assertTrue(pad.frame(key(0x131, 1)).isEmpty())
    }

    @Test
    fun `a press keeps the output it started with when the remap changes`() {
        val pad = translator(mapOf(button(KeyEvent.KEYCODE_BUTTON_A) to RetroButton.B))

        assertEquals(listOf(OutEvent(PAD, EV_KEY, 305, 1)), pad.frame(key(0x130, 1)))
        assertTrue(pad.applyRemap(null).isEmpty())
        assertEquals(listOf(OutEvent(PAD, EV_KEY, 305, 0)), pad.frame(key(0x130, 0)))
        assertEquals(listOf(OutEvent(PAD, EV_KEY, 304, 1)), pad.frame(key(0x130, 1)))
    }

    @Test
    fun `switching to a remap that suppresses a held analog trigger centres its axis`() {
        val pad = translator(null)
        pad.frame(abs(0x0a, 1023))

        val switched = pad.applyRemap(PadRemap(mapOf(button(KeyEvent.KEYCODE_BUTTON_L2) to RetroButton.A), null))

        assertEquals(
            listOf(OutEvent(PAD, EV_KEY, 304, 1), OutEvent(PAD, EV_ABS, VirtualPadLayout.ABS_BRAKE, 0)),
            switched
        )
    }

    @Test
    fun `combo keys are forwarded raw before the remap`() {
        val pad = translator(
            mapOf(button(KeyEvent.KEYCODE_BUTTON_A) to RetroButton.B),
            actionKeys = setOf(KeyEvent.KEYCODE_BUTTON_A)
        )

        assertEquals(
            listOf(OutEvent(ACTION, EV_KEY, KeyEvent.KEYCODE_BUTTON_A, 1), OutEvent(PAD, EV_KEY, 305, 1)),
            pad.frame(key(0x130, 1))
        )
        assertEquals(
            listOf(OutEvent(ACTION, EV_KEY, KeyEvent.KEYCODE_BUTTON_A, 0), OutEvent(PAD, EV_KEY, 305, 0)),
            pad.frame(key(0x130, 0))
        )
    }

    @Test
    fun `an analog trigger forwards L2 as a raw hotkey key`() {
        val pad = translator(null, actionKeys = setOf(KeyEvent.KEYCODE_BUTTON_L2))

        assertEquals(
            listOf(
                OutEvent(PAD, EV_ABS, VirtualPadLayout.ABS_BRAKE, VirtualPadLayout.TRIGGER_MAX),
                OutEvent(ACTION, EV_KEY, KeyEvent.KEYCODE_BUTTON_L2, 1)
            ),
            pad.frame(abs(0x0a, 1023))
        )
    }

    @Test
    fun `keys outside the combo set are not forwarded raw`() {
        val pad = translator(null, actionKeys = setOf(KeyEvent.KEYCODE_BUTTON_START))

        assertEquals(listOf(OutEvent(PAD, EV_KEY, 304, 1)), pad.frame(key(0x130, 1)))
    }

    @Test
    fun `neutral releases raw hotkey keys too`() {
        val pad = translator(null, actionKeys = setOf(KeyEvent.KEYCODE_BUTTON_A))
        pad.frame(key(0x130, 1))

        assertTrue(OutEvent(ACTION, EV_KEY, KeyEvent.KEYCODE_BUTTON_A, 0) in pad.neutral())
    }
}
