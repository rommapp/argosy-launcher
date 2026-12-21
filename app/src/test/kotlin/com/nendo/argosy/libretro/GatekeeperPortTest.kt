package com.nendo.argosy.libretro

import com.nendo.argosy.hardware.vpad.VirtualPadLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GatekeeperPortTest {

    private val vendor = VirtualPadLayout.VENDOR_ID

    @Test
    fun `each Argosy Pn holds port n minus one`() {
        (1..VirtualPadLayout.PAD_COUNT).forEach { player ->
            assertEquals(player - 1, ControllerPortResolver.gatekeeperPort(true, vendor, player, isGamepad = false))
        }
    }

    @Test
    fun `any other gamepad gets no port while the gatekeeper runs`() {
        assertEquals(
            ControllerPortResolver.NO_PORT,
            ControllerPortResolver.gatekeeperPort(true, 0x0F0D, 0x00DC, isGamepad = true)
        )
    }

    @Test
    fun `a device that is no gamepad is left to seat policy`() {
        assertNull(ControllerPortResolver.gatekeeperPort(true, 0x0F0D, 0x00DC, isGamepad = false))
        assertNull(ControllerPortResolver.gatekeeperPort(true, vendor, VirtualPadLayout.KEYS_PRODUCT_ID, isGamepad = false))
    }

    @Test
    fun `without the gatekeeper every device is left to seat policy`() {
        assertNull(ControllerPortResolver.gatekeeperPort(false, vendor, 1, isGamepad = true))
        assertNull(ControllerPortResolver.gatekeeperPort(false, 0x0F0D, 0x00DC, isGamepad = true))
    }
}
