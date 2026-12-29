package com.nendo.argosy.hardware.vpad

import org.junit.Assert.assertEquals
import org.junit.Test

class EventHubDevicesTest {

    private val dump = """
        INPUT MANAGER (dumpsys input)

        Event Hub State:
          BuiltInKeyboardId: -2
          Devices:
            18: ODIN Station Virtual Mouse
              Classes: CURSOR_ICON | EXTERNAL
              Path: /dev/input/event10
              Descriptor: 215005827afddf4e97a68b3679bcdfdf7635af91
              ControllerNumber: 0
              KeyLayoutFile:
            17: Odin Controller
              Classes: KEYBOARD | GAMEPAD | JOYSTICK | EXTERNAL
              Path: /dev/input/event9
              Descriptor: 8e1073ea5832500672194344d81498833991c43c
              Location:
              ControllerNumber: 1
              Identifier: bus=0x0003, vendor=0x2020, product=0x0111, version=0x0000
              KeyLayoutFile: /system/usr/keylayout/Vendor_2020_Product_0111.kl
            -1: Virtual
              Path: <virtual>
              Descriptor: a718a782d34bc767f4689c232d64d527998ea7fd
        Input Reader State:
          Device 17: Odin Controller
              Path: /dev/input/event99
    """.trimIndent().lines()

    @Test
    fun `reads path descriptor controller number and layout of each event hub device`() {
        val devices = EventHubDevices.parse(dump).associateBy { it.path }

        val pad = devices.getValue("/dev/input/event9")
        assertEquals("Odin Controller", pad.name)
        assertEquals("8e1073ea5832500672194344d81498833991c43c", pad.descriptor)
        assertEquals(1, pad.controllerNumber)
        assertEquals("/system/usr/keylayout/Vendor_2020_Product_0111.kl", pad.keyLayoutFile)
        assertEquals("", devices.getValue("/dev/input/event10").keyLayoutFile)
    }

    @Test
    fun `a pad that got the path of its own copy is not taken for it`() {
        val listed = EventHubDevices.parse(dump).first { it.path == "/dev/input/event9" }
        fun node(vendor: Int, product: Int) =
            NodeFacts("/dev/input/event9", "Odin Controller", "", vendor, product, emptySet(), hasAbs = true, underVirtualSysfs = true)

        assertEquals(true, listed.describes(node(0x2020, 0x0111)))
        assertEquals(false, listed.describes(node(0x057e, 0x2007)))
    }

    @Test
    fun `stops at the end of the event hub section`() {
        val paths = EventHubDevices.parse(dump).map { it.path }

        assertEquals(listOf("/dev/input/event10", "/dev/input/event9", "<virtual>"), paths)
    }
}
