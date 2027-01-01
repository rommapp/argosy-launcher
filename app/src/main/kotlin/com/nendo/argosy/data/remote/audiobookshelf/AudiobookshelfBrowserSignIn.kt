package com.nendo.argosy.data.remote.audiobookshelf

import com.nendo.argosy.util.Logger
import kotlinx.coroutines.CompletableDeferred
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "AudiobookshelfSignIn"
private const val RETURN_SCHEME = "audiobookshelf://"
private const val RETURN_ADDRESS = "audiobookshelf://oauth"
private const val CLIENT_ID = "Argosy"
private const val START_PATH = "auth/openid"
private const val CALLBACK_PATH = "auth/openid/callback"
private const val MAX_ADDRESS_REDIRECTS = 3
private const val RANDOM_BYTES = 32

/**
 * The server refuses to send its login page's answer to [RETURN_ADDRESS].
 */
class AudiobookshelfReturnAddressException : IOException("Return address not allowed")

/**
 * The login page could not be opened.
 */
class AudiobookshelfLoginPageException : IOException("Login page failed to load")

/**
 * Signs in through the login page an Audiobookshelf server hands over to, such as Authentik. One
 * sign-in runs at a time: [begin] prepares it, a web page shows [pageUrl] and passes each address it
 * is about to open to [takeReturn], and [finish] waits for that and trades it for an account.
 */
@Singleton
class AudiobookshelfBrowserSignIn @Inject constructor(private val api: AudiobookshelfApiClient) {

    private class Attempt(
        val serverUrl: String,
        val state: String,
        val verifier: String,
        val client: OkHttpClient,
        val pageUrl: String
    ) {
        val code = CompletableDeferred<String?>()
    }

    @Volatile
    private var attempt: Attempt? = null

    val pageUrl: String? get() = attempt?.pageUrl

    suspend fun begin(serverUrl: String): Result<Unit> {
        cancel()
        val state = randomToken()
        val verifier = randomToken()
        return api.request {
            val client = api.browserSignInClient(SignInCookies())
            val start = api.endpoint(serverUrl, START_PATH)
                .addQueryParameter("response_type", "code")
                .addQueryParameter("redirect_uri", RETURN_ADDRESS)
                .addQueryParameter("client_id", CLIENT_ID)
                .addQueryParameter("code_challenge", challengeFor(verifier))
                .addQueryParameter("code_challenge_method", "S256")
                .addQueryParameter("state", state)
                .build()
            attempt = Attempt(serverUrl, state, verifier, client, loginPageFrom(client, start))
            Logger.info(TAG, "The server handed over its login page")
        }.onFailure { Logger.warn(TAG, "No login page: ${reasonFor(it)}") }
    }

    /**
     * True when [url] is the login page's way back to the app, which the web page must not open.
     */
    fun takeReturn(url: String): Boolean {
        if (!url.startsWith(RETURN_SCHEME)) return false
        val current = attempt ?: return true
        val answer = url.replaceFirst(RETURN_SCHEME, "http://").toHttpUrlOrNull()
        val code = answer?.queryParameter("code")?.takeUnless { it.isBlank() || it == "undefined" }
        val stateMatches = answer?.queryParameter("state") == current.state
        Logger.info(TAG, "Back from the login page: code=${code != null}, stateMatches=$stateMatches")
        if (code != null && stateMatches) {
            current.code.complete(code)
        } else {
            current.code.completeExceptionally(IOException("The login page returned no code"))
        }
        return true
    }

    fun pageFailed() {
        Logger.warn(TAG, "The login page did not load")
        attempt?.code?.completeExceptionally(AudiobookshelfLoginPageException())
    }

    fun cancel() {
        attempt?.code?.complete(null)
        attempt = null
    }

    /**
     * The account signed in to, or null when the player closed the login page.
     */
    suspend fun finish(): Result<AudiobookshelfAccount?> {
        val current = attempt ?: return Result.success(null)
        val code = try {
            current.code.await() ?: return Result.success(null)
        } catch (e: IOException) {
            return Result.failure(e)
        }
        return api.request<AudiobookshelfAccount?> {
            val callback = api.endpoint(current.serverUrl, CALLBACK_PATH)
                .addQueryParameter("state", current.state)
                .addQueryParameter("code", code)
                .addQueryParameter("code_verifier", current.verifier)
                .build()
            current.client.newCall(Request.Builder().url(callback).build()).execute().use(api::accountFrom)
        }.onSuccess { Logger.info(TAG, "Signed in") }
            .onFailure { Logger.warn(TAG, "The server refused the code: ${reasonFor(it)}") }
            .also { if (attempt === current) attempt = null }
    }

    private fun loginPageFrom(client: OkHttpClient, start: HttpUrl): String {
        var url = start
        repeat(MAX_ADDRESS_REDIRECTS) {
            client.newCall(Request.Builder().url(url).build()).execute().use { response ->
                if (!response.isRedirect) {
                    val message = response.body.string().trim()
                    if (message == "Invalid redirect_uri") throw AudiobookshelfReturnAddressException()
                    throw AudiobookshelfHttpException(response.code, null)
                }
                val next = response.header("Location")?.let(url::resolve) ?: throw IOException("Unreadable redirect")
                if (!next.encodedPath.endsWith("/$START_PATH")) return next.toString()
                url = next
            }
        }
        throw IOException("Too many redirects")
    }

    private fun reasonFor(error: Throwable): String =
        if (error is AudiobookshelfHttpException) "HTTP ${error.code}" else error.javaClass.simpleName

    companion object {
        private val encoder = Base64.getUrlEncoder().withoutPadding()

        private fun randomToken(): String =
            encoder.encodeToString(ByteArray(RANDOM_BYTES).also(SecureRandom()::nextBytes))

        fun challengeFor(verifier: String): String =
            encoder.encodeToString(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray()))
    }
}

private class SignInCookies : CookieJar {
    private val cookies = mutableListOf<Cookie>()

    @Synchronized
    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        cookies.forEach { fresh ->
            this.cookies.removeAll { it.name == fresh.name && it.domain == fresh.domain && it.path == fresh.path }
            this.cookies += fresh
        }
    }

    @Synchronized
    override fun loadForRequest(url: HttpUrl): List<Cookie> = cookies.filter { it.matches(url) }
}
