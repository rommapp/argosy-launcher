package com.nendo.argosy.ui.screens.webpage

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.lifecycle.lifecycleScope
import com.nendo.argosy.DualScreenManagerHolder
import com.nendo.argosy.core.input.ControllerProfiles
import com.nendo.argosy.core.input.HomeKeys
import com.nendo.argosy.core.input.forDevice
import com.nendo.argosy.core.input.pads.PadInput
import com.nendo.argosy.data.preferences.ControlsPreferencesRepository
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfBrowserSignIn
import com.nendo.argosy.ui.input.GamepadEvent
import com.nendo.argosy.ui.input.gamepadEventFor
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * The login page of an Audiobookshelf server, open for the sign-in [AudiobookshelfBrowserSignIn] is
 * running. It closes when the page sends the player back or can't be loaded.
 */
@AndroidEntryPoint
class AudiobookshelfLoginActivity : ComponentActivity() {

    @Inject
    lateinit var signIn: AudiobookshelfBrowserSignIn

    @Inject
    lateinit var controls: ControlsPreferencesRepository

    private lateinit var webView: WebView
    private var profiles = ControllerProfiles()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val page = signIn.pageUrl
        if (page == null) {
            finish()
            return
        }
        webView = buildWebView()
        setContentView(webView)
        keepClearOfSystemBars()
        onBackPressedDispatcher.addCallback(this) { goBack() }
        lifecycleScope.launch { controls.preferences.collect { profiles = it.controllerProfiles } }
        webView.loadUrl(page)
        webView.requestFocus()
    }

    override fun onDestroy() {
        if (isFinishing) signIn.cancel()
        if (::webView.isInitialized) webView.destroy()
        super.onDestroy()
    }

    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(received: KeyEvent): Boolean {
        val event = PadInput.translate(received) ?: return true
        if (HomeKeys.isHome(event)) return super.dispatchKeyEvent(event)
        if (DualScreenManagerHolder.instance?.claimInput(event) == false) return true
        if (!KeyEvent.isGamepadButton(event.keyCode)) return super.dispatchKeyEvent(event)
        return when (profiles.forDevice(event.deviceId).gamepadEventFor(event.keyCode)) {
            GamepadEvent.Confirm -> webView.dispatchKeyEvent(KeyEvent(event.action, KeyEvent.KEYCODE_DPAD_CENTER))
            GamepadEvent.Back -> {
                if (event.action == KeyEvent.ACTION_UP) goBack()
                true
            }
            else -> super.dispatchKeyEvent(event)
        }
    }

    private fun goBack() {
        if (webView.canGoBack()) webView.goBack() else finish()
    }

    private fun keepClearOfSystemBars() {
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(android.R.id.content)) { view, insets ->
            val covered = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or
                    WindowInsetsCompat.Type.displayCutout() or
                    WindowInsetsCompat.Type.ime()
            )
            view.updatePadding(covered.left, covered.top, covered.right, covered.bottom)
            WindowInsetsCompat.CONSUMED
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun buildWebView(): WebView = WebView(this).apply {
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                closeIfReturning(request.url.toString())

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (!request.isForMainFrame || closeIfReturning(request.url.toString())) return
                signIn.pageFailed()
                finish()
            }
        }
    }

    private fun closeIfReturning(url: String): Boolean {
        val isReturning = signIn.takeReturn(url)
        if (isReturning) finish()
        return isReturning
    }

    companion object {
        fun start(context: Context) {
            context.startActivity(Intent(context, AudiobookshelfLoginActivity::class.java))
        }
    }
}
