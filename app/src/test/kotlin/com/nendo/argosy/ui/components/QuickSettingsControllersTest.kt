package com.nendo.argosy.ui.components

import com.nendo.argosy.core.input.GrabbedPad
import com.nendo.argosy.core.input.VirtualPadStatus
import com.nendo.argosy.hardware.vpad.VpadMode
import com.nendo.argosy.hardware.vpad.VpadState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickSettingsControllersTest {

    private val pad = GrabbedPad(player = 2, vendorId = 1, productId = 2, descriptor = "d", name = "Pad", isBuiltIn = false)

    @Test
    fun `controllers page stays out of the rail unless the gatekeeper runs`() {
        assertFalse(QuickSettingsPage.CONTROLLERS in quickSettingsVisiblePages(QuickSettingsState()))
        assertNull(quickControllersOf(VirtualPadStatus(state = VpadState.RUNNING, mode = VpadMode.NSO_ONLY)))
    }

    @Test
    fun `controllers page lists four seats and offers reseating`() {
        val controllers = quickControllersOf(
            VirtualPadStatus(state = VpadState.RUNNING, mode = VpadMode.GATEKEEPER, pads = listOf(pad))
        )
        val state = QuickSettingsState(controllers = controllers)

        assertTrue(QuickSettingsPage.CONTROLLERS in quickSettingsVisiblePages(state))
        assertEquals(listOf(1, 2, 3, 4), controllers?.seats?.map { it.player })
        assertEquals(pad.controllerId, controllers?.seats?.get(1)?.controllerId)
        assertNull(controllers?.seats?.get(0)?.controllerId)
        assertEquals(
            listOf(QuickSettingsItem.ControllersReseat),
            quickSettingsFocusableItems(QuickSettingsPage.CONTROLLERS, state)
        )
    }
}
