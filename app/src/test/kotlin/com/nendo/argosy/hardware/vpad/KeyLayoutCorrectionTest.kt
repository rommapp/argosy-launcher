package com.nendo.argosy.hardware.vpad

import com.nendo.argosy.core.input.pads.GENERIC_KL_KEYCODES
import com.nendo.argosy.hardware.vpad.VirtualPadLayout.EV_KEY
import com.nendo.argosy.hardware.vpad.VirtualPadLayout.EV_SYN
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class KeyLayoutCorrectionTest {

    private val generic = KeyLayout(
        GENERIC_KL_KEYCODES.mapValues { (_, keyCode) -> AndroidCodes.labelOf(keyCode)!! },
        mapOf(0x00 to AxisMapping("X"), 0x03 to AxisMapping("RX"))
    )
    private val drumKeys = (304..317).toSet()
    private val hatAndSticks = setOf(0x00, 0x01, 0x02, 0x05, 0x10, 0x11)
    private val leftStick = setOf(0x00, 0x01)
    private val rightStick = setOf(0x03, 0x04)

    private fun node(vendor: Int, product: Int, keys: Set<Int>, name: String = "Pad") = NodeFacts(
        path = "/dev/input/event9",
        name = name,
        phys = "",
        vendor = vendor,
        product = product,
        keys = keys,
        hasAbs = true,
        underVirtualSysfs = false
    )

    private val drum = node(0x0f0d, 0x00f0, drumKeys, "HORI CO.,LTD. Taiko Controller")
    private val leftHalf = node(0x057e, 0x2006, setOf(309, 310, 311, 312, 313, 314, 317) + (544..547))
    private val rightHalf = node(0x057e, 0x2007, setOf(304, 305, 307, 308, 310, 311, 312, 313, 315, 316, 318))

    @Test
    fun `the drum's buttons are named as printed`() {
        val layout = generic.correctedFor(drum, hatAndSticks)

        val expected = listOf(
            "BUTTON_Y", "BUTTON_B", "BUTTON_A", "BUTTON_X", "BUTTON_L1", "BUTTON_R1", "BUTTON_L2", "BUTTON_R2",
            "BUTTON_SELECT", "BUTTON_START", "BUTTON_THUMBL", "BUTTON_THUMBR", "BUTTON_MODE", null
        )
        assertEquals(expected, (304..317).map(layout::keyLabel))
    }

    @Test
    fun `a drum with a layout of its own keeps it`() {
        val shipped = KeyLayout.parse(
            """
            key 0x130 BUTTON_X
            key 0x131 BUTTON_A
            key 0x132 BUTTON_B
            key 0x133 BUTTON_Y
            key 0x134 BUTTON_L1
            key 0x135 BUTTON_R1
            key 0x136 BUTTON_L2
            key 0x137 BUTTON_R2
            key 0x138 BUTTON_SELECT
            key 0x139 BUTTON_START
            key 0x13a BUTTON_THUMBL
            key 0x13b BUTTON_THUMBR
            key 0x13c HOME
            key 0x13d BUTTON_MODE
            """.trimIndent()
        )

        assertSame(shipped, shipped.correctedFor(drum, hatAndSticks))
    }

    @Test
    fun `a right half's face buttons are named as printed and its rail stays`() {
        val layout = generic.correctedFor(rightHalf, rightStick)

        assertEquals(listOf("BUTTON_B", "BUTTON_A", "BUTTON_X", "BUTTON_Y"), listOf(304, 305, 307, 308).map(layout::keyLabel))
        assertEquals(listOf("BUTTON_L1", "BUTTON_L2"), listOf(310, 312).map(layout::keyLabel))
    }

    @Test
    fun `a left half gains its arrows, loses Capture and keeps its rail`() {
        val layout = generic.correctedFor(leftHalf, leftStick)

        assertEquals(listOf("DPAD_UP", "DPAD_DOWN", "DPAD_LEFT", "DPAD_RIGHT"), (544..547).map(layout::keyLabel))
        assertNull(layout.keyLabel(309))
        assertEquals(listOf("BUTTON_R1", "BUTTON_R2"), listOf(311, 313).map(layout::keyLabel))
    }

    @Test
    fun `a left half's arrow moves the d-pad of its virtual pad`() {
        val translator = PadTranslator(generic.correctedFor(leftHalf, leftStick), emptyMap())

        translator.onEvent(EV_KEY, 544, 1)

        assertEquals(
            listOf(OutEvent(OutEvent.Target.PAD, VirtualPadLayout.EV_ABS, VirtualPadLayout.ABS_HAT0Y, -1)),
            translator.onEvent(EV_SYN, VirtualPadLayout.SYN_REPORT, 0)
        )
    }

    @Test
    fun `every other pad gets its own layout back`() {
        val xbox = node(0x045e, 0x028e, drumKeys)
        val switchPro = node(0x057e, 0x2009, drumKeys + (544..547))
        val combined = node(0x057e, 0x200e, drumKeys + (544..547))
        val wirelessHori = node(0x0f0d, 0x00f6, drumKeys)
        val retroidPad = node(0x2022, 0x3001, drumKeys, "Retroid Pocket Controller")

        listOf(xbox, switchPro, combined, wirelessHori, retroidPad).forEach { pad ->
            assertSame(generic, generic.correctedFor(pad, hatAndSticks))
        }
    }

    @Test
    fun `a Joy-Con behind a generic driver gets its own layout back`() {
        assertSame(generic, generic.correctedFor(leftHalf, hatAndSticks))
        assertSame(generic, generic.correctedFor(rightHalf, hatAndSticks))
    }
}
