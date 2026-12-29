package com.nendo.argosy.hardware.vpad

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MapperCopiesTest {

    private val retroid = """
        I: Bus=0003 Vendor=2022 Product=3001 Version=0000
        N: Name="Retroid Pocket Controller"
        P: Phys=
        S: Sysfs=/devices/virtual/input/input7
        U: Uniq=
        H: Handlers=event7 cpufreq
        B: PROP=0

        I: Bus=0003 Vendor=0f0d Product=00f0 Version=0111
        N: Name="HORI CO.,LTD. Taiko Controller"
        P: Phys=usb-xhci-hcd.2.auto-1/input0
        S: Sysfs=/devices/platform/soc/usb1/1-1/1-1:1.0/0003:0F0D:00F0.0002/input/input11
        U: Uniq=
        H: Handlers=event9 cpufreq
        B: PROP=0

        I: Bus=0003 Vendor=2022 Product=3001 Version=0064
        N: Name="HORI CO.,LTD. Taiko Controller"
        P: Phys=
        S: Sysfs=/devices/virtual/input/input12
        U: Uniq=
        H: Handlers=event10 cpufreq
        B: PROP=0

        I: Bus=0005 Vendor=057e Product=2017 Version=8001
        N: Name="SNES Controller"
        U: Uniq=aa:bb:cc:dd:ee:ff
        H: Handlers=event12

        I: Bus=0003 Vendor=e1c4 Product=0001 Version=0001
        N: Name="Argosy P1"
        U: Uniq=
        H: Handlers=event15 cpufreq

        I: Bus=0000 Vendor=0000 Product=0000 Version=0000
        N: Name="No event node"
        U: Uniq=
        H: Handlers=kbd
    """.trimIndent()

    private val inputs = MapperCopies.parse(retroid)
    private val drum = "HORI CO.,LTD. Taiko Controller"
    private val present = setOf("/dev/input/event7", "/dev/input/event10")

    @Test
    fun `the kernel's list is read with ids, serial and node`() {
        assertEquals(
            KernelInput("SNES Controller", 0x057e, 0x2017, "aa:bb:cc:dd:ee:ff", "/dev/input/event12"),
            inputs.first { it.vendor == 0x057e }
        )
        assertEquals(5, inputs.size)
    }

    @Test
    fun `a copy stands for the pad of its name whose node is gone`() {
        val original = MapperCopies.originalOf(drum, inputs, present, read = emptySet())

        assertEquals(0x0f0d to 0x00f0, original?.vendor to original?.product)
        assertEquals("/dev/input/event9", original?.path)
    }

    @Test
    fun `a copy is left alone while the real pad is there or already read`() {
        assertNull(MapperCopies.originalOf(drum, inputs, present + "/dev/input/event9", emptySet()))
        assertNull(MapperCopies.originalOf(drum, inputs, present, read = setOf("/dev/input/event9")))
    }

    @Test
    fun `with two pads alike the copy stands for the hidden one`() {
        val second = MapperCopies.parse(retroid.replace("event12 ", "event13 ").replace("SNES Controller", drum).replace("Product=2017", "Product=2009"))

        val original = MapperCopies.originalOf(drum, second, present + "/dev/input/event13", emptySet())

        assertEquals("/dev/input/event9", original?.path)
    }

    @Test
    fun `copies of Argosy's own pads, NSO pads and the handheld's pad are never taken`() {
        listOf("Argosy P1", "Argosy P4", "Argosy Keys", "SNES Controller", "Retroid Pocket Controller").forEach {
            assertNull(it, MapperCopies.originalOf(it, inputs, present = emptySet(), read = emptySet()))
        }
    }
}
