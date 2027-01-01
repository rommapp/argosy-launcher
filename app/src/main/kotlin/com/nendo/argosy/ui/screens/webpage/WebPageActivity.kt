package com.nendo.argosy.ui.screens.webpage

import android.annotation.SuppressLint
import android.view.KeyEvent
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
import com.nendo.argosy.ui.input.GamepadEvent
import com.nendo.argosy.ui.input.gamepadEventFor
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * One web page over the whole screen, used by touch or with a controller. Back goes to the previous
 * page, and closes the screen on the first.
 */
abstract class WebPageActivity : ComponentActivity() {

    @Inject
    lateinit var controls: ControlsPreferencesRepository

    private var webView: WebView? = null
    private var profiles = ControllerProfiles()

    protected fun openPage(url: String, client: WebViewClient) {
        val page = buildWebView(client)
        webView = page
        setContentView(page)
        keepClearOfSystemBars()
        onBackPressedDispatcher.addCallback(this) { goBack() }
        lifecycleScope.launch { controls.preferences.collect { profiles = it.controllerProfiles } }
        page.loadUrl(url)
        page.requestFocus()
    }

    override fun onDestroy() {
        webView?.destroy()
        webView = null
        super.onDestroy()
    }

    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(received: KeyEvent): Boolean {
        val event = PadInput.translate(received) ?: return true
        if (HomeKeys.isHome(event)) return super.dispatchKeyEvent(event)
        if (DualScreenManagerHolder.instance?.claimInput(event) == false) return true
        if (!KeyEvent.isGamepadButton(event.keyCode)) return super.dispatchKeyEvent(event)
        return when (profiles.forDevice(event.deviceId).gamepadEventFor(event.keyCode)) {
            GamepadEvent.Confirm ->
                webView?.dispatchKeyEvent(KeyEvent(event.action, KeyEvent.KEYCODE_DPAD_CENTER)) ?: true
            GamepadEvent.Back -> {
                if (event.action == KeyEvent.ACTION_UP) goBack()
                true
            }
            else -> super.dispatchKeyEvent(event)
        }
    }

    private fun goBack() {
        val page = webView
        if (page?.canGoBack() == true) page.goBack() else finish()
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
    private fun buildWebView(client: WebViewClient): WebView = WebView(this).apply {
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        webViewClient = client
    }
}
