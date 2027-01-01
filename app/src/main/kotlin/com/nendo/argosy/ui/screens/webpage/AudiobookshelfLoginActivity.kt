package com.nendo.argosy.ui.screens.webpage

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfBrowserSignIn
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * The login page of an Audiobookshelf server, open for the sign-in [AudiobookshelfBrowserSignIn] is
 * running. It closes when the page sends the player back or can't be loaded.
 */
@AndroidEntryPoint
class AudiobookshelfLoginActivity : WebPageActivity() {

    @Inject
    lateinit var signIn: AudiobookshelfBrowserSignIn

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val page = signIn.pageUrl
        if (page == null) finish() else openPage(page, LoginPageClient())
    }

    override fun onDestroy() {
        if (isFinishing) signIn.cancel()
        super.onDestroy()
    }

    private fun closeIfReturning(url: String): Boolean {
        val isReturning = signIn.takeReturn(url)
        if (isReturning) finish()
        return isReturning
    }

    private inner class LoginPageClient : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
            closeIfReturning(request.url.toString())

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            if (!request.isForMainFrame || closeIfReturning(request.url.toString())) return
            signIn.pageFailed()
            finish()
        }
    }

    companion object {
        fun start(context: Context) {
            context.startActivity(Intent(context, AudiobookshelfLoginActivity::class.java))
        }
    }
}
