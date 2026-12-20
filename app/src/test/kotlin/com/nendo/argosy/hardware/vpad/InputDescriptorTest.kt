package com.nendo.argosy.hardware.vpad

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class InputDescriptorTest {

    @Test
    fun `matches the descriptors Android gave the Thor built-in pad and its nonce twin`() {
        assertEquals("8e1073ea5832500672194344d81498833991c43c", InputDescriptor.of(0x2020, 0x0111))
        assertEquals("215005827afddf4e97a68b3679bcdfdf7635af91", InputDescriptor.of(0x2020, 0x0111, nonce = 1))
    }

    @Test
    fun `each virtual pad gets a distinct descriptor from its product id alone`() {
        val descriptors = (1..4).map { InputDescriptor.of(VirtualPadLayout.VENDOR_ID, it) }

        assertEquals(4, descriptors.toSet().size)
    }

    @Test
    fun `uniq takes part in the descriptor`() {
        assertNotEquals(InputDescriptor.of(0x045e, 0x0b13), InputDescriptor.of(0x045e, 0x0b13, uniq = "aa:bb"))
    }

    @Test
    fun `name then location stand in only when vendor and product are both zero`() {
        val named = InputDescriptor.of(0, 0, name = "virtual_gamepad", location = "loc")
        val located = InputDescriptor.of(0, 0, location = "loc")

        assertNotEquals(InputDescriptor.of(0, 0), named)
        assertNotEquals(named, located)
        assertNotEquals(InputDescriptor.of(0, 0), located)
        assertEquals(InputDescriptor.of(0x1234, 0x5678), InputDescriptor.of(0x1234, 0x5678, name = "ignored"))
    }
}
