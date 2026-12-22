package com.nendo.argosy.hardware.pad

import com.nendo.argosy.data.emulator.config.binding.ControllerBindings
import com.nendo.argosy.hardware.vpad.VpadMode
import com.nendo.argosy.hardware.vpad.VpadState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VirtualControllersSwitchTest {

    @Test
    fun `a live game defers every binding change`() {
        listOf(VpadState.RUNNING, VpadState.SUSPENDED, VpadState.FAILED).forEach { state ->
            listOf(true, false).forEach { enabled ->
                assertEquals(
                    BindingAction.NONE,
                    VirtualControllersSwitch.actionFor(enabled, state, live = true, failureConfirmed = true)
                )
            }
        }
    }

    @Test
    fun `turning off with no game live restores and drops to NSO only`() {
        assertEquals(
            BindingAction.TURN_OFF,
            VirtualControllersSwitch.actionFor(enabled = false, VpadState.RUNNING, live = false, failureConfirmed = false)
        )
    }

    @Test
    fun `a suspended daemon restores at once and a failed one waits for confirmation`() {
        assertEquals(
            BindingAction.RESTORE,
            VirtualControllersSwitch.actionFor(enabled = true, VpadState.SUSPENDED, live = false, failureConfirmed = false)
        )
        assertEquals(
            BindingAction.AWAIT_CONFIRM,
            VirtualControllersSwitch.actionFor(enabled = true, VpadState.FAILED, live = false, failureConfirmed = false)
        )
        assertEquals(
            BindingAction.RESTORE,
            VirtualControllersSwitch.actionFor(enabled = true, VpadState.FAILED, live = false, failureConfirmed = true)
        )
        assertEquals(
            BindingAction.NONE,
            VirtualControllersSwitch.actionFor(enabled = true, VpadState.RUNNING, live = false, failureConfirmed = false)
        )
    }

    @Test
    fun `app start keeps a gatekeeper whose turn-off is still deferred`() {
        assertEquals(VpadMode.GATEKEEPER, VirtualControllersSwitch.startMode(enabled = true, VpadMode.NSO_ONLY))
        assertNull(VirtualControllersSwitch.startMode(enabled = false, VpadMode.GATEKEEPER))
        assertEquals(VpadMode.NSO_ONLY, VirtualControllersSwitch.startMode(enabled = false, VpadMode.NSO_ONLY))
    }

    @Test
    fun `a launch writes bindings only while the feature is on, rooted and healthy`() {
        assertTrue(ControllerBindings.launchGateOpen(enabled = true, VpadState.RUNNING, rootAvailable = true))
        assertFalse(ControllerBindings.launchGateOpen(enabled = false, VpadState.RUNNING, rootAvailable = true))
        assertFalse(ControllerBindings.launchGateOpen(enabled = true, VpadState.RUNNING, rootAvailable = false))
        assertFalse(ControllerBindings.launchGateOpen(enabled = true, VpadState.SUSPENDED, rootAvailable = true))
        assertFalse(ControllerBindings.launchGateOpen(enabled = true, VpadState.FAILED, rootAvailable = true))
    }
}
