package com.nendo.argosy.ui.components

import com.nendo.argosy.data.preferences.MenuWrapMode
import com.nendo.argosy.hardware.BluetoothDeviceKind
import com.nendo.argosy.hardware.BluetoothPairing
import com.nendo.argosy.hardware.PairedBluetoothDevice
import com.nendo.argosy.hardware.RadioController
import com.nendo.argosy.hardware.RadioStatus
import com.nendo.argosy.ui.components.connections.ConnectionsList
import com.nendo.argosy.ui.components.connections.ConnectionsRowAction
import com.nendo.argosy.ui.components.connections.OutsideLaunch
import com.nendo.argosy.ui.components.connections.QuickConnectionsController
import com.nendo.argosy.ui.components.connections.QuickConnectionsInputHandler
import com.nendo.argosy.ui.components.connections.QuickConnectionsRow
import com.nendo.argosy.ui.components.connections.quickConnectionsCanForget
import com.nendo.argosy.ui.components.connections.quickConnectionsFocusableRows
import com.nendo.argosy.ui.components.connections.quickConnectionsRowAction
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val HEADPHONES = "00:11"

@OptIn(ExperimentalCoroutinesApi::class)
class BluetoothLinkTest {

    private var connected = false
    private var answers = true
    private val opened = mutableListOf<OutsideLaunch>()
    private val pairing = slot<BluetoothPairing.Listener>()
    private val radio = mockk<RadioController>(relaxed = true) {
        every { canToggle } returns true
        every { canLinkDevice } returns true
        every { status() } returns RadioStatus(bluetoothEnabled = true)
        every { hasBluetoothPermission() } returns true
        every { bluetooth.canForget } returns true
        every { bluetooth.watch(capture(pairing)) } returns AutoCloseable {}
        every { pairedDevices() } answers {
            listOf(PairedBluetoothDevice(HEADPHONES, "Headphones", connected, BluetoothDeviceKind.AUDIO, batteryPercent = null))
        }
        every { linkDevice(HEADPHONES, any()) } answers {
            if (answers) connected = secondArg()
            true
        }
    }

    private fun TestScope.controller(): QuickConnectionsController {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val controller = QuickConnectionsController(radio, backgroundScope, dispatcher)
        backgroundScope.launch(dispatcher) { controller.outsideLaunches.collect(opened::add) }
        controller.onPageShown()
        controller.showList(ConnectionsList.BLUETOOTH)
        controller.setFocus(quickConnectionsFocusableRows(controller.state.value).indexOf(pairedRow(controller)))
        return controller
    }

    private fun pairedRow(controller: QuickConnectionsController) =
        QuickConnectionsRow.Paired(controller.state.value.paired.single())

    private fun press(controller: QuickConnectionsController) =
        QuickConnectionsInputHandler(controller) { MenuWrapMode.OFF }.onConfirm()

    private fun action(controller: QuickConnectionsController) =
        quickConnectionsRowAction(controller.state.value, pairedRow(controller))

    @Test
    fun `pressing a paired device connects it, and pressing again disconnects it`() = runTest {
        val controller = controller()
        assertEquals(ConnectionsRowAction.CONNECT, action(controller))

        press(controller)
        assertEquals(HEADPHONES, controller.state.value.linkingAddress)
        advanceTimeBy(1_100)

        assertTrue(controller.state.value.paired.single().connected)
        assertNull(controller.state.value.linkingAddress)
        assertEquals(ConnectionsRowAction.DISCONNECT, action(controller))

        press(controller)
        advanceTimeBy(1_100)
        assertFalse(controller.state.value.paired.single().connected)
    }

    @Test
    fun `a device that never answers is asked twice and then says so`() = runTest {
        answers = false
        val controller = controller()

        press(controller)
        advanceTimeBy(20_000)

        verify(exactly = 2) { radio.linkDevice(HEADPHONES, true) }
        assertEquals(HEADPHONES, controller.state.value.linkFailedAddress)
        assertEquals(ConnectionsRowAction.CONNECT, action(controller))
    }

    @Test
    fun `a device can't be forgotten while it connects`() = runTest {
        val controller = controller()
        assertTrue(quickConnectionsCanForget(controller.state.value, pairedRow(controller)))

        press(controller)

        assertFalse(quickConnectionsCanForget(controller.state.value, pairedRow(controller)))
        assertNull(action(controller))
    }

    @Test
    fun `without root a paired device opens Android's Bluetooth settings`() = runTest {
        every { radio.canLinkDevice } returns false
        val controller = controller()
        assertEquals(ConnectionsRowAction.LINK_OUTSIDE, action(controller))

        press(controller)

        assertEquals(listOf(OutsideLaunch.BLUETOOTH_SETTINGS), opened)
        verify(exactly = 0) { radio.linkDevice(any(), any()) }
    }

    @Test
    fun `a device connects by itself once it is paired`() = runTest {
        controller()

        pairing.captured.onBondChanged(HEADPHONES, bonded = true, failed = false)
        advanceTimeBy(20_000)

        verify(exactly = 1) { radio.linkDevice(HEADPHONES, true) }
        assertTrue(connected)
    }
}
