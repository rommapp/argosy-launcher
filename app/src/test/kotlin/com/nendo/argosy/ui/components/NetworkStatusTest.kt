package com.nendo.argosy.ui.components

import android.net.NetworkCapabilities
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Test

class NetworkStatusTest {

    private fun network(vararg transports: Int, internet: Boolean = true) = mockk<NetworkCapabilities> {
        every { hasTransport(any()) } answers { firstArg<Int>() in transports }
        every { hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) } returns internet
    }

    @Test
    fun `a VPN shows beside the connection it runs over`() {
        val status = network(NetworkCapabilities.TRANSPORT_WIFI, NetworkCapabilities.TRANSPORT_VPN).toNetworkStatus()

        assertEquals(NetworkStatus(NetworkLink.WIFI, isVpn = true), status)
    }

    @Test
    fun `a VPN that hides what is under it is never offline`() {
        assertEquals(NetworkStatus(link = null, isVpn = true), network(NetworkCapabilities.TRANSPORT_VPN).toNetworkStatus())
        assertEquals(
            NetworkStatus(link = null, isVpn = true),
            network(NetworkCapabilities.TRANSPORT_VPN, internet = false).toNetworkStatus()
        )
    }

    @Test
    fun `without a VPN the connection shows as before`() {
        assertEquals(NetworkStatus(NetworkLink.WIFI), network(NetworkCapabilities.TRANSPORT_WIFI).toNetworkStatus())
        assertEquals(NetworkStatus.OFFLINE, network(NetworkCapabilities.TRANSPORT_WIFI, internet = false).toNetworkStatus())
        assertEquals(NetworkStatus.OFFLINE, null.toNetworkStatus())
    }
}
