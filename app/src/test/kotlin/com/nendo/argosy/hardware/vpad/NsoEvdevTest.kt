package com.nendo.argosy.hardware.vpad

import com.nendo.argosy.hardware.pad.Hat
import com.nendo.argosy.hardware.pad.VirtualButton
import com.nendo.argosy.hardware.pad.VirtualPadState
import com.nendo.argosy.hardware.vpad.OutEvent.Target.PAD
import com.nendo.argosy.hardware.vpad.VirtualPadLayout.EV_ABS
import com.nendo.argosy.hardware.vpad.VirtualPadLayout.EV_KEY
import com.nendo.argosy.hardware.vpad.VirtualPadLayout.EV_SYN
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NsoEvdevTest {

    private val genericLayout = KeyLayout.parse(
        """
        key 304   BUTTON_A
        key 305   BUTTON_B
        key 307   BUTTON_X
        key 308   BUTTON_Y
        key 310   BUTTON_L1
        key 311   BUTTON_R1
        key 312   BUTTON_L2
        key 313   BUTTON_R2
        key 314   BUTTON_SELECT
        key 315   BUTTON_START
        key 316   BUTTON_MODE
        axis 0x00 X
        axis 0x01 Y
        axis 0x02 Z
        axis 0x05 RZ
        axis 0x10 HAT_X
        axis 0x11 HAT_Y
        """.trimIndent()
    )

    private fun triples(raw: IntArray): List<Triple<Int, Int, Int>> =
        raw.toList().chunked(3).map { Triple(it[0], it[1], it[2]) }

    private fun translate(translator: PadTranslator, previous: VirtualPadState?, next: VirtualPadState): List<OutEvent> =
        triples(NsoEvdev.encode(previous, next)).flatMap { (type, code, value) -> translator.onEvent(type, code, value) }

    private fun mask(vararg buttons: VirtualButton) = buttons.fold(0) { acc, button -> acc or button.bit }

    @Test
    fun `buttons take the kernel's gamepad codes for their hid usage`() {
        assertEquals(
            listOf(0x130, 0x131, 0x133, 0x134, 0x136, 0x137, 0x138, 0x139, 0x13a, 0x13b, 0x13c),
            VirtualButton.entries.map(NsoEvdev::buttonCode)
        )
    }

    @Test
    fun `a first state is encoded against neutral and closed by a sync`() {
        val raw = triples(NsoEvdev.encode(null, VirtualPadState(buttons = mask(VirtualButton.A), hat = Hat.UP)))

        assertEquals(
            listOf(
                Triple(EV_KEY, 0x130, 1),
                Triple(EV_ABS, VirtualPadLayout.ABS_HAT0Y, -1),
                Triple(EV_SYN, VirtualPadLayout.SYN_REPORT, 0)
            ),
            raw
        )
    }

    @Test
    fun `an unchanged state encodes only the sync`() {
        val state = VirtualPadState(buttons = mask(VirtualButton.B), hat = Hat.LEFT, leftX = 10)

        assertEquals(listOf(Triple(EV_SYN, VirtualPadLayout.SYN_REPORT, 0)), triples(NsoEvdev.encode(state, state)))
    }

    @Test
    fun `the generic layout turns an nso press and release into the pn button`() {
        val translator = PadTranslator(genericLayout, NsoEvdev.RANGES)
        val pressed = VirtualPadState(buttons = mask(VirtualButton.A, VirtualButton.START), hat = Hat.CENTER)

        val down = translate(translator, null, pressed)
        val heldWhileDown = translator.held.toSet()
        val up = translate(translator, pressed, VirtualPadState(buttons = 0, hat = Hat.CENTER))

        assertTrue(OutEvent(PAD, EV_KEY, 304, 1) in down)
        assertTrue(OutEvent(PAD, EV_KEY, 315, 1) in down)
        assertEquals(setOf("BUTTON_A", "BUTTON_START"), heldWhileDown)
        assertTrue(translator.held.isEmpty())
        assertTrue(OutEvent(PAD, EV_KEY, 304, 0) in up)
        assertTrue(OutEvent(PAD, EV_KEY, 315, 0) in up)
    }

    @Test
    fun `sticks reach full scale and the hat reaches the pn hat`() {
        val translator = PadTranslator(genericLayout, NsoEvdev.RANGES)
        val state = VirtualPadState(buttons = 0, hat = Hat.DOWN_LEFT, leftX = 0, rightX = 255)

        val out = translate(translator, null, state)

        assertTrue(OutEvent(PAD, EV_ABS, VirtualPadLayout.ABS_X, -VirtualPadLayout.STICK_MAX) in out)
        assertTrue(OutEvent(PAD, EV_ABS, VirtualPadLayout.ABS_Z, VirtualPadLayout.STICK_MAX) in out)
        assertTrue(OutEvent(PAD, EV_ABS, VirtualPadLayout.ABS_HAT0X, -1) in out)
        assertTrue(OutEvent(PAD, EV_ABS, VirtualPadLayout.ABS_HAT0Y, 1) in out)
    }

    @Test
    fun `hat bits from a nintendo report map to one position`() {
        assertEquals(Hat.UP, Hat.from(0x02))
        assertEquals(Hat.DOWN_RIGHT, Hat.from(0x05))
        assertEquals(Hat.CENTER, Hat.from(0x03))
        assertEquals(Hat.UP_LEFT, Hat.from(0x0A))
    }
}
