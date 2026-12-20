package com.nendo.argosy.hardware.vpad

import com.nendo.argosy.hardware.vpad.OutEvent.Target.KEYS
import com.nendo.argosy.hardware.vpad.OutEvent.Target.PAD
import com.nendo.argosy.hardware.vpad.VirtualPadLayout.EV_ABS
import com.nendo.argosy.hardware.vpad.VirtualPadLayout.EV_KEY
import com.nendo.argosy.hardware.vpad.VirtualPadLayout.EV_SYN
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PadTranslatorTest {

    private val odinLayout = KeyLayout.parse(
        """
        key 0x66  HOME
        key 0x9e  BACK
        key 0x244 APP_SWITCH
        key 0x220 DPAD_UP
        key 0x222 DPAD_LEFT
        key 0x223 DPAD_RIGHT
        key 0x221 DPAD_DOWN
        key 0x130 BUTTON_A
        key 0x13a BUTTON_SELECT
        key 0x13b BUTTON_START
        axis 0x00 X
        axis 0x01 Y
        axis 0x02 Z
        axis 0x05 RZ
        axis 0x09 GAS
        axis 0x0a BRAKE
        axis 0x10 HAT_X
        axis 0x11 HAT_Y
        """.trimIndent()
    )

    private val odinRanges = mapOf(
        0x00 to AbsRange(-32767, 32767),
        0x01 to AbsRange(-32767, 32767),
        0x02 to AbsRange(-32767, 32767),
        0x05 to AbsRange(-32767, 32767),
        0x09 to AbsRange(0, 32767),
        0x0a to AbsRange(0, 32767),
        0x10 to AbsRange(-1, 1),
        0x11 to AbsRange(-1, 1)
    )

    private fun PadTranslator.frame(vararg events: Triple<Int, Int, Int>): List<OutEvent> {
        events.forEach { (type, code, value) -> assertTrue(onEvent(type, code, value).isEmpty()) }
        return onEvent(EV_SYN, 0, 0)
    }

    private fun key(code: Int, value: Int) = Triple(EV_KEY, code, value)
    private fun abs(code: Int, value: Int) = Triple(EV_ABS, code, value)

    @Test
    fun `a vendor home key reaches Argosy Keys as the Generic home code`() {
        val translator = PadTranslator(odinLayout, odinRanges)

        assertEquals(listOf(OutEvent(KEYS, EV_KEY, 172, 1)), translator.frame(key(0x66, 1)))
        assertEquals(listOf(OutEvent(KEYS, EV_KEY, 172, 0)), translator.frame(key(0x66, 0)))
    }

    @Test
    fun `buttons resolve through the source layout to Generic button codes`() {
        val remapped = KeyLayout.parse("key 0x131 BUTTON_A")
        val translator = PadTranslator(remapped, emptyMap())

        assertEquals(listOf(OutEvent(PAD, EV_KEY, 304, 1)), translator.frame(key(0x131, 1)))
    }

    @Test
    fun `keys the layout does not map are dropped`() {
        val translator = PadTranslator(odinLayout, odinRanges)

        assertTrue(translator.frame(key(0x131, 1)).isEmpty())
    }

    @Test
    fun `an up is emitted only for a down that was emitted, and repeats are ignored`() {
        val translator = PadTranslator(odinLayout, odinRanges)

        assertTrue(translator.frame(key(0x130, 0)).isEmpty())
        assertEquals(listOf(OutEvent(PAD, EV_KEY, 304, 1)), translator.frame(key(0x130, 1)))
        assertTrue(translator.frame(key(0x130, 2)).isEmpty())
        assertEquals(listOf(OutEvent(PAD, EV_KEY, 304, 0)), translator.frame(key(0x130, 0)))
    }

    @Test
    fun `dpad keys become hat values`() {
        val translator = PadTranslator(odinLayout, odinRanges)

        assertEquals(listOf(OutEvent(PAD, EV_ABS, VirtualPadLayout.ABS_HAT0X, -1)), translator.frame(key(0x222, 1)))
        assertEquals(listOf(OutEvent(PAD, EV_ABS, VirtualPadLayout.ABS_HAT0Y, -1)), translator.frame(key(0x220, 1)))
        assertEquals(listOf(OutEvent(PAD, EV_ABS, VirtualPadLayout.ABS_HAT0X, 0)), translator.frame(key(0x222, 0)))
    }

    @Test
    fun `the hat axis wins over dpad keys and both merge into one hat`() {
        val translator = PadTranslator(odinLayout, odinRanges)

        translator.frame(key(0x223, 1))
        assertEquals(listOf(OutEvent(PAD, EV_ABS, VirtualPadLayout.ABS_HAT0X, -1)), translator.frame(abs(0x10, -1)))
        assertEquals(listOf(OutEvent(PAD, EV_ABS, VirtualPadLayout.ABS_HAT0X, 1)), translator.frame(abs(0x10, 0)))
    }

    @Test
    fun `gas and brake reach the Pn gas and brake axes at full scale`() {
        val translator = PadTranslator(odinLayout, odinRanges)

        assertEquals(
            listOf(OutEvent(PAD, EV_ABS, VirtualPadLayout.ABS_GAS, 32767), OutEvent(PAD, EV_ABS, VirtualPadLayout.ABS_BRAKE, 0)),
            translator.frame(abs(0x09, 32767), abs(0x0a, 0))
        )
    }

    @Test
    fun `ltrigger and rtrigger labels map onto brake and gas`() {
        val layout = KeyLayout.parse("axis 0x05 LTRIGGER\naxis 0x04 RTRIGGER")
        val translator = PadTranslator(layout, mapOf(0x05 to AbsRange(0, 255), 0x04 to AbsRange(0, 255)))

        assertEquals(
            listOf(OutEvent(PAD, EV_ABS, VirtualPadLayout.ABS_BRAKE, 32767), OutEvent(PAD, EV_ABS, VirtualPadLayout.ABS_GAS, 0)),
            translator.frame(abs(0x05, 255), abs(0x04, 0))
        )
    }

    @Test
    fun `an unsigned stick range is centred and rescaled onto the Pn range`() {
        val layout = KeyLayout.parse("axis 0x00 X\naxis 0x01 invert Y")
        val ranges = mapOf(0x00 to AbsRange(0, 255), 0x01 to AbsRange(0, 255))
        val translator = PadTranslator(layout, ranges)

        assertEquals(
            listOf(OutEvent(PAD, EV_ABS, VirtualPadLayout.ABS_X, -32767), OutEvent(PAD, EV_ABS, VirtualPadLayout.ABS_Y, -32767)),
            translator.frame(abs(0x00, 0), abs(0x01, 255))
        )
    }

    @Test
    fun `rx and ry carry the right stick only when the layout maps no z or rz`() {
        val rxOnly = PadTranslator(KeyLayout.parse("axis 0x03 RX"), mapOf(0x03 to AbsRange(-100, 100)))
        val both = PadTranslator(KeyLayout.parse("axis 0x02 Z\naxis 0x03 RX"), mapOf(0x03 to AbsRange(-100, 100)))

        assertEquals(listOf(OutEvent(PAD, EV_ABS, VirtualPadLayout.ABS_Z, 32767)), rxOnly.frame(abs(0x03, 100)))
        assertTrue(both.frame(abs(0x03, 100)).isEmpty())
    }

    @Test
    fun `a split axis drives both triggers from one source axis`() {
        val layout = KeyLayout.parse("axis 0x02 split 0x80 LTRIGGER RTRIGGER")
        val translator = PadTranslator(layout, mapOf(0x02 to AbsRange(0, 0xff)))

        val low = translator.frame(abs(0x02, 0))
        assertEquals(
            listOf(OutEvent(PAD, EV_ABS, VirtualPadLayout.ABS_BRAKE, 32767), OutEvent(PAD, EV_ABS, VirtualPadLayout.ABS_GAS, 0)),
            low
        )
        val high = translator.frame(abs(0x02, 0xff))
        assertEquals(
            listOf(OutEvent(PAD, EV_ABS, VirtualPadLayout.ABS_BRAKE, 0), OutEvent(PAD, EV_ABS, VirtualPadLayout.ABS_GAS, 32767)),
            high
        )
    }

    @Test
    fun `neutral releases held keys on both devices and centres every axis`() {
        val translator = PadTranslator(odinLayout, odinRanges)
        translator.frame(key(0x130, 1), key(0x9e, 1), key(0x220, 1), abs(0x00, 32767))

        val neutral = translator.neutral()

        assertTrue(OutEvent(PAD, EV_KEY, 304, 0) in neutral)
        assertTrue(OutEvent(KEYS, EV_KEY, 158, 0) in neutral)
        assertTrue(OutEvent(PAD, EV_ABS, VirtualPadLayout.ABS_X, 0) in neutral)
        assertTrue(OutEvent(PAD, EV_ABS, VirtualPadLayout.ABS_HAT0Y, 0) in neutral)
        assertTrue(translator.held.isEmpty())
        assertTrue(translator.frame(key(0x130, 0)).isEmpty())
    }

    @Test
    fun `held reports Android labels after the layout`() {
        val translator = PadTranslator(odinLayout, odinRanges)
        translator.frame(key(0x13a, 1), key(0x13b, 1))

        assertEquals(setOf("BUTTON_SELECT", "BUTTON_START"), translator.held)
    }
}
