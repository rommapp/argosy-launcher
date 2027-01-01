package com.nendo.argosy.hardware

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.provider.Settings

private const val PROBE_URL_SETTING = "captive_portal_http_url"
private const val DEFAULT_PROBE_URL = "http://connectivitycheck.gstatic.com/generate_204"

/**
 * Wi-Fi networks with a login page, such as a hotel's. Android marks them, and they have no internet
 * until the player signs in there.
 */
class WifiPortal(private val context: Context) {
    private val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    /**
     * An address such a network answers with its login page.
     */
    val loginPageUrl: String
        get() = runCatching { Settings.Global.getString(context.contentResolver, PROBE_URL_SETTING) }
            .getOrNull()
            ?.takeIf { it.startsWith("http://") }
            ?: DEFAULT_PROBE_URL

    @Suppress("DEPRECATION")
    fun waiting(): Network? = manager?.allNetworks?.firstOrNull { network ->
        manager.getNetworkCapabilities(network)?.let { isWifi(it) && needsSignIn(it) } == true
    }

    /**
     * Calls [onChange] with the joined Wi-Fi network that waits for a sign-in, and with null once it
     * is signed in or gone, until the returned handle is closed.
     */
    fun watch(onChange: (Network?) -> Unit): AutoCloseable {
        val connectivity = manager ?: return AutoCloseable {}
        val callback = object : ConnectivityManager.NetworkCallback() {
            private var waiting: Network? = null

            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                if (needsSignIn(capabilities)) report(network) else onLost(network)
            }

            override fun onLost(network: Network) {
                if (network == waiting) report(null)
            }

            private fun report(network: Network?) {
                if (network == waiting) return
                waiting = network
                onChange(network)
            }
        }
        val wifi = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build()
        connectivity.registerNetworkCallback(wifi, callback)
        return AutoCloseable { runCatching { connectivity.unregisterNetworkCallback(callback) } }
    }

    /**
     * Sends Argosy's traffic over [network] until the returned handle is closed, when Android has
     * another network in front of it.
     */
    fun route(network: Network): AutoCloseable {
        val connectivity = manager ?: return AutoCloseable {}
        if (connectivity.activeNetwork == network) return AutoCloseable {}
        connectivity.bindProcessToNetwork(network)
        return AutoCloseable { connectivity.bindProcessToNetwork(null) }
    }

    /**
     * Asks Android to test again whether [network] reaches the internet.
     */
    fun checkAgain(network: Network) {
        manager?.reportNetworkConnectivity(network, true)
    }

    private fun isWifi(capabilities: NetworkCapabilities): Boolean =
        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)

    private fun needsSignIn(capabilities: NetworkCapabilities): Boolean =
        capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL)
}
