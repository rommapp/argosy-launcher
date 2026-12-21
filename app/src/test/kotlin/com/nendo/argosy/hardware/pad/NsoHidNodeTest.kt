package com.nendo.argosy.hardware.pad

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class NsoHidNodeTest {
    private val inputDir = File("/sys/class/hidraw/hidraw3/device/input")

    private fun uevent(bus: String, product: String, name: String, phys: String = "usb-xhci-hcd.1.auto-1/input0", uniq: String = "") =
        """
        DRIVER=hid-generic
        HID_ID=$bus:0000057E:0000$product
        HID_NAME=$name
        HID_PHYS=$phys
        HID_UNIQ=$uniq
        MODALIAS=hid:b${bus}g0001v0000057Ep0000$product
        """.trimIndent()

    @Test
    fun `a usb snes pad is described with its name and model`() {
        val node = NsoHidNode.parse(uevent("0003", "2017", "Nintendo Co., Ltd. SNES Controller"), "/dev/hidraw3", inputDir)

        assertEquals(NsoPadModel.SNES, node?.model)
        assertFalse(node!!.bluetooth)
        assertEquals("Nintendo Co., Ltd. SNES Controller", node.hidName)
        assertEquals("/dev/hidraw3", node.hidraw)
        assertEquals(inputDir, node.inputDir)
    }

    @Test
    fun `a bluetooth n64 pad keeps its uniq`() {
        val node = NsoHidNode.parse(uevent("0005", "2019", "N64 Controller", uniq = "aa:bb:cc:dd:ee:ff"), "/dev/hidraw4", inputDir)

        assertEquals(NsoPadModel.N64, node?.model)
        assertTrue(node!!.bluetooth)
        assertEquals("aa:bb:cc:dd:ee:ff", node.uniq)
    }

    @Test
    fun `argosy's own uhid gamepad and other pads are not described`() {
        assertNull(NsoHidNode.parse(uevent("0003", "2017", "Nintendo SNES Controller", phys = UhidGamepad.PHYS), "/dev/hidraw5", inputDir))
        assertNull(NsoHidNode.parse(uevent("0003", "2009", "Pro Controller"), "/dev/hidraw6", inputDir))
        assertNull(NsoHidNode.parse("HID_ID=0003:0000045E:000002EA\nHID_NAME=Xbox", "/dev/hidraw7", inputDir))
    }
}
