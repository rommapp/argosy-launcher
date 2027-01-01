package com.nendo.argosy.ui.components

import android.net.Network
import com.nendo.argosy.data.preferences.MenuWrapMode
import com.nendo.argosy.hardware.RadioController
import com.nendo.argosy.hardware.RadioStatus
import com.nendo.argosy.hardware.WifiSecurity
import com.nendo.argosy.ui.components.connections.OutsideLaunch
import com.nendo.argosy.ui.components.connections.QuickConnectionsController
import com.nendo.argosy.ui.components.connections.QuickConnectionsInputHandler
import com.nendo.argosy.ui.components.connections.QuickConnectionsRow
import com.nendo.argosy.ui.components.connections.WifiNearbyUi
import com.nendo.argosy.ui.components.connections.quickConnectionsFocusableRows
import com.nendo.argosy.ui.components.connections.quickConnectionsFocusedRow
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WifiSignInTest {

    private val hotel = WifiNearbyUi("Hotel", signalLevel = 3, security = WifiSecurity.OPEN)
    private val network = mockk<Network>()
    private val portal = slot<(Network?) -> Unit>()
    private val opened = mutableListOf<OutsideLaunch>()
    private val radio = mockk<RadioController>(relaxed = true) {
        every { canToggle } returns true
        every { status() } returns RadioStatus(wifiEnabled = true, wifiConnected = true)
        every { portal.watch(capture(this@WifiSignInTest.portal)) } returns AutoCloseable {}
    }

    private fun TestScope.controller(): QuickConnectionsController {
        val controller = QuickConnectionsController(radio, backgroundScope, UnconfinedTestDispatcher(testScheduler))
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { controller.outsideLaunches.collect(opened::add) }
        controller.onPageShown()
        return controller
    }

    private fun QuickConnectionsController.offersSignIn(): Boolean =
        QuickConnectionsRow.WifiSignIn in quickConnectionsFocusableRows(state.value)

    @Test
    fun `joining a network with a login page opens that page once`() = runTest {
        every { radio.wifi.join("Hotel", WifiSecurity.OPEN, null) } returns true
        val controller = controller()

        controller.selectNearby(hotel)
        portal.captured(network)
        portal.captured(null)
        portal.captured(network)

        assertEquals(listOf(OutsideLaunch.WIFI_SIGN_IN), opened)
    }

    @Test
    fun `a network that was already joined offers its login page without opening it`() = runTest {
        val controller = controller()

        portal.captured(network)

        assertTrue(controller.offersSignIn())
        assertEquals(emptyList<OutsideLaunch>(), opened)
    }

    @Test
    fun `a refused join opens nothing later`() = runTest {
        every { radio.wifi.join(any(), any(), any()) } returns false
        val controller = controller()

        controller.selectNearby(hotel)
        portal.captured(network)

        assertEquals(emptyList<OutsideLaunch>(), opened)
    }

    @Test
    fun `the sign-in row opens the page and goes once the network is online`() = runTest {
        val controller = controller()
        portal.captured(network)
        controller.setFocus(quickConnectionsFocusableRows(controller.state.value).indexOf(QuickConnectionsRow.WifiSignIn))

        QuickConnectionsInputHandler(controller) { MenuWrapMode.OFF }.onConfirm()
        portal.captured(null)

        assertEquals(listOf(OutsideLaunch.WIFI_SIGN_IN), opened)
        assertFalse(controller.offersSignIn())
    }

    @Test
    fun `the row appearing keeps the focus where it was`() = runTest {
        val controller = controller()
        controller.setFocus(quickConnectionsFocusableRows(controller.state.value).indexOf(QuickConnectionsRow.ScanNetworks))

        portal.captured(network)

        assertEquals(QuickConnectionsRow.ScanNetworks, quickConnectionsFocusedRow(controller.state.value))
    }
}
