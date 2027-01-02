package com.nendo.argosy.ui.screens.webpage

import android.net.Network
import android.os.Bundle
import android.webkit.WebView
import android.webkit.WebViewClient
import com.nendo.argosy.hardware.RadioController
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * The login page of the joined Wi-Fi network, as hotels and airports have. It closes once the
 * network has internet.
 */
@AndroidEntryPoint
class WifiSignInActivity : WebPageActivity() {

    @Inject
    lateinit var radioController: RadioController

    private val portal get() = radioController.portal
    private var network: Network? = null
    private var route: AutoCloseable? = null
    private var watch: AutoCloseable? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val waitingNetwork = portal.waiting()
        if (waitingNetwork == null) {
            finish()
            return
        }
        network = waitingNetwork
        route = portal.route(waitingNetwork)
        watch = portal.watch { waiting -> if (waiting != waitingNetwork) runOnUiThread { finish() } }
        openPage(portal.loginPageUrl, SignInPageClient(waitingNetwork))
    }

    override fun onStart() {
        super.onStart()
        if (route == null) route = network?.let(portal::route)
    }

    override fun onStop() {
        super.onStop()
        route?.close()
        route = null
    }

    override fun onDestroy() {
        super.onDestroy()
        watch?.close()
    }

    private inner class SignInPageClient(private val network: Network) : WebViewClient() {
        override fun onPageFinished(view: WebView, url: String) = portal.checkAgain(network)
    }
}
