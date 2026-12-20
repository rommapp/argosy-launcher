package com.nendo.argosy.hardware.vpad

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class KeyLayoutTest {

    @Test
    fun `reads hex and decimal key codes and skips usage lines and comments`() {
        val layout = KeyLayout.parse(
            """
            # vendor layout
            key 0x66  HOME
            key 304   BUTTON_A   # south
            key usage 0x0c0223 HOME
            led 0x00 NUM_LOCK
            """.trimIndent()
        )

        assertEquals("HOME", layout.keyLabel(0x66))
        assertEquals("BUTTON_A", layout.keyLabel(304))
        assertNull(layout.keyLabel(0x0c0223))
    }

    @Test
    fun `reads normal invert and split axis lines`() {
        val layout = KeyLayout.parse(
            """
            axis 0x00 X flat 4096
            axis 0x01 invert Y
            axis 0x02 split 0x7f LTRIGGER RTRIGGER
            """.trimIndent()
        )

        assertEquals(AxisMapping("X"), layout.axisMapping(0x00))
        assertEquals(AxisMapping("Y", AxisMode.INVERT), layout.axisMapping(0x01))
        assertEquals(AxisMapping("LTRIGGER", AxisMode.SPLIT, 0x7f, "RTRIGGER"), layout.axisMapping(0x02))
    }

    @Test
    fun `scan code lookup returns the lowest code for a label`() {
        val layout = KeyLayout.parse("key 139 MENU\nkey 127 MENU\naxis 0x09 GAS")

        assertEquals(127, layout.scanCodeFor("MENU"))
        assertEquals(0x09, layout.absCodeFor("GAS"))
        assertNull(layout.scanCodeFor("BACK"))
    }
}
