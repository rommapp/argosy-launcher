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
    private val held = mutableListOf<AutoCloseable>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val network = portal.waiting()
        if (network == null) {
            finish()
            return
        }
        held += portal.route(network)
        held += portal.watch { waiting -> if (waiting != network) runOnUiThread { finish() } }
        openPage(portal.loginPageUrl, SignInPageClient(network))
    }

    override fun onDestroy() {
        super.onDestroy()
        held.forEach { it.close() }
    }

    private inner class SignInPageClient(private val network: Network) : WebViewClient() {
        override fun onPageFinished(view: WebView, url: String) = portal.checkAgain(network)
    }
}
