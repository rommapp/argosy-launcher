package com.nendo.argosy.hardware.vpad

import android.view.KeyEvent
import com.nendo.argosy.data.repository.InputSource
import com.nendo.argosy.data.repository.RetroButton
import com.nendo.argosy.hardware.vpad.OutEvent.Target.ACTION
import com.nendo.argosy.hardware.vpad.OutEvent.Target.PAD
import com.nendo.argosy.hardware.vpad.VirtualPadLayout.EV_ABS
import com.nendo.argosy.hardware.vpad.VirtualPadLayout.EV_KEY
import com.nendo.argosy.hardware.vpad.VirtualPadLayout.EV_SYN
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PadTranslatorLiveCombosTest {

    private val layout = KeyLayout.parse(
        """
        key 0x130 BUTTON_A
        key 0x131 BUTTON_B
        key 0x138 BUTTON_L2
        key 0x13a BUTTON_SELECT
        key 0x13c BUTTON_MODE
        axis 0x0a BRAKE
        """.trimIndent()
    )

    private val ranges = mapOf(0x0a to AbsRange(0, 1023))

    private val select = KeyEvent.KEYCODE_BUTTON_SELECT
    private val b = KeyEvent.KEYCODE_BUTTON_B
    private val l2 = KeyEvent.KEYCODE_BUTTON_L2
    private val back = EatenCombo(ComboKind.LAST_COMPLETES, listOf(select, b))
    private val guide = EatenCombo(ComboKind.SINGLE, listOf(KeyEvent.KEYCODE_BUTTON_MODE))
    private val selectL2 = EatenCombo(ComboKind.ANY_ORDER, listOf(select, l2))

    private fun translator(vararg combos: EatenCombo) = PadTranslator(layout, ranges).apply {
        actionKeys = setOf(select, b, l2, KeyEvent.KEYCODE_BUTTON_MODE)
        liveCombos = combos.toList()
    }

    private fun PadTranslator.frame(vararg events: Triple<Int, Int, Int>): List<OutEvent> {
        events.forEach { (type, code, value) -> assertTrue(onEvent(type, code, value).isEmpty()) }
        return onEvent(EV_SYN, 0, 0)
    }

    private fun PadTranslator.padFrame(vararg events: Triple<Int, Int, Int>): List<OutEvent> =
        frame(*events).filter { it.target == PAD }

    private fun key(code: Int, value: Int) = Triple(EV_KEY, code, value)
    private fun abs(code: Int, value: Int) = Triple(EV_ABS, code, value)

    @Test
    fun `the completing key never reaches the Pn, repeats and release included`() {
        val pad = translator(back)

        assertEquals(listOf(OutEvent(PAD, EV_KEY, 314, 1)), pad.padFrame(key(0x13a, 1)))
        assertTrue(pad.padFrame(key(0x131, 1)).isEmpty())
        assertTrue(pad.padFrame(key(0x131, 2)).isEmpty())
        assertTrue(pad.padFrame(key(0x131, 0)).isEmpty())
        assertEquals(listOf(OutEvent(PAD, EV_KEY, 314, 0)), pad.padFrame(key(0x13a, 0)))
    }

    @Test
    fun `the completing key still goes out raw for the hotkey readers`() {
        val pad = translator(back)
        pad.frame(key(0x13a, 1))

        assertEquals(listOf(OutEvent(ACTION, EV_KEY, b, 1)), pad.frame(key(0x131, 1)))
        assertEquals(listOf(OutEvent(ACTION, EV_KEY, b, 0)), pad.frame(key(0x131, 0)))
    }

    @Test
    fun `keys pressed in a non-completing order both reach the Pn`() {
        val pad = translator(back)

        assertEquals(listOf(OutEvent(PAD, EV_KEY, 305, 1)), pad.padFrame(key(0x131, 1)))
        assertEquals(listOf(OutEvent(PAD, EV_KEY, 314, 1)), pad.padFrame(key(0x13a, 1)))
    }

    @Test
    fun `a key held on another pad does not complete the combo`() {
        val first = translator(back)
        val second = translator(back)
        first.frame(key(0x13a, 1))

        assertEquals(listOf(OutEvent(PAD, EV_KEY, 305, 1)), second.padFrame(key(0x131, 1)))
    }

    @Test
    fun `a single combo eats its key on every press`() {
        val pad = translator(guide)

        assertTrue(pad.padFrame(key(0x13c, 1)).isEmpty())
        assertTrue(pad.padFrame(key(0x13c, 0)).isEmpty())
        assertTrue(pad.padFrame(key(0x13c, 1)).isEmpty())
    }

    @Test
    fun `an any-order combo eats whichever key completes it`() {
        val pad = translator(selectL2)

        assertEquals(listOf(OutEvent(PAD, EV_KEY, 312, 1)), pad.padFrame(key(0x138, 1)))
        assertTrue(pad.padFrame(key(0x13a, 1)).isEmpty())
    }

    @Test
    fun `an eaten press is decided before the remap`() {
        val pad = translator(back)
        pad.applyRemap(PadRemap(mapOf(InputSource.Button(b) to RetroButton.A), null))
        pad.frame(key(0x13a, 1))

        assertTrue(pad.padFrame(key(0x131, 1)).isEmpty())
    }

    @Test
    fun `an analog trigger that completes a combo holds its axis at zero until released`() {
        val pad = translator(selectL2)
        pad.frame(key(0x13a, 1))

        assertEquals(listOf(OutEvent(PAD, EV_ABS, VirtualPadLayout.ABS_BRAKE, 3203)), pad.padFrame(abs(0x0a, 100)))
        assertEquals(listOf(OutEvent(PAD, EV_ABS, VirtualPadLayout.ABS_BRAKE, 0)), pad.padFrame(abs(0x0a, 1023)))
        assertTrue(pad.padFrame(abs(0x0a, 900)).isEmpty())
        val released = pad.padFrame(abs(0x0a, 0))
        assertTrue(released.all { it.value == 0 })
        assertEquals(
            listOf(OutEvent(PAD, EV_ABS, VirtualPadLayout.ABS_BRAKE, 3203)),
            pad.padFrame(abs(0x0a, 100))
        )
    }

    @Test
    fun `an analog trigger that completes a combo still goes out raw`() {
        val pad = translator(selectL2)
        pad.frame(key(0x13a, 1))

        assertTrue(OutEvent(ACTION, EV_KEY, l2, 1) in pad.frame(abs(0x0a, 1023)))
    }

    @Test
    fun `an L2 key that completes a combo drives neither the trigger button nor the axis`() {
        val pad = translator(selectL2)
        pad.frame(key(0x13a, 1))

        assertTrue(pad.padFrame(key(0x138, 1)).isEmpty())
        assertTrue(pad.padFrame(abs(0x0a, 1023)).isEmpty())
        assertTrue(pad.padFrame(key(0x138, 0)).isEmpty())
    }

    @Test
    fun `a press emitted before the combos change gets its up`() {
        val pad = translator()
        pad.frame(key(0x13a, 1))
        assertEquals(listOf(OutEvent(PAD, EV_KEY, 305, 1)), pad.padFrame(key(0x131, 1)))

        pad.liveCombos = listOf(back)

        assertEquals(listOf(OutEvent(PAD, EV_KEY, 305, 0)), pad.padFrame(key(0x131, 0)))
    }

    @Test
    fun `an eaten press stays eaten after the combos clear and the next press reaches the Pn`() {
        val pad = translator(back)
        pad.frame(key(0x13a, 1))
        pad.frame(key(0x131, 1))

        pad.liveCombos = emptyList()

        assertTrue(pad.padFrame(key(0x131, 0)).isEmpty())
        assertEquals(listOf(OutEvent(PAD, EV_KEY, 305, 1)), pad.padFrame(key(0x131, 1)))
    }

    @Test
    fun `neutral releases nothing for an eaten press`() {
        val pad = translator(back)
        pad.frame(key(0x13a, 1))
        pad.frame(key(0x131, 1))

        val neutral = pad.neutral()

        assertTrue(OutEvent(PAD, EV_KEY, 314, 0) in neutral)
        assertFalse(OutEvent(PAD, EV_KEY, 305, 0) in neutral)
        assertEquals(listOf(OutEvent(PAD, EV_KEY, 305, 1)), pad.padFrame(key(0x131, 1)))
    }
}
