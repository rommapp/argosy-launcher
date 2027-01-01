package com.nendo.argosy.data.remote.audiobookshelf

import com.nendo.argosy.data.audiobook.AudiobookBench
import com.nendo.argosy.data.preferences.AudiobookshelfTokens
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AudiobookshelfSignInTest {

    private val server = MockWebServer()
    private val bench = AudiobookBench()
    private val api = bench.api
    private val browser = AudiobookshelfBrowserSignIn(api)
    private val session = bench.session
    private lateinit var address: String

    @Before
    fun setUp() {
        server.start()
        address = server.url("/books").toString()
    }

    @After
    fun tearDown() = server.shutdown()

    private fun json(body: String, code: Int = 200) = MockResponse().setResponseCode(code).setBody(body)

    private fun tokens(access: String, refresh: String) =
        json("""{"user":{"username":"reader","token":"old","accessToken":"$access","refreshToken":"$refresh"}}""")

    private fun handOver() = MockResponse().setResponseCode(302)
        .setHeader("Location", "https://auth.example.com/authorize?client_id=abs")
        .addHeader("Set-Cookie", "connect.sid=abc; Path=/; HttpOnly")

    private fun returnFor(startPath: String, code: String = "c0de"): String {
        val state = (server.url("/").toString().trimEnd('/') + startPath).toHttpUrl().queryParameter("state")
        return "audiobookshelf://oauth?code=$code&state=$state"
    }

    @Test
    fun `status tells which logins the server offers`() = runBlocking {
        server.enqueue(
            json(
                """{"app":"audiobookshelf","serverVersion":"2.30.0","authMethods":["local","openid"],
                "authFormData":{"authOpenIDButtonText":"Login with Authentik"}}"""
            )
        )
        val status = api.status(address).getOrThrow()
        assertTrue(status.allowsPassword)
        assertTrue(status.allowsBrowser)
        assertEquals("Login with Authentik", status.browserLoginLabel)
        assertEquals(address, status.address)
    }

    @Test
    fun `status keeps the address the server redirects to`() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(301).setHeader("Location", "/shelf/status"))
        server.enqueue(json("""{"app":"audiobookshelf","authMethods":["openid"]}"""))
        val status = api.status(address).getOrThrow()
        assertEquals(server.url("/shelf").toString(), status.address)
        assertFalse(status.allowsPassword)
    }

    @Test
    fun `another site at the address is not taken for the server`() = runBlocking {
        server.enqueue(json("<html>Welcome</html>"))
        assertTrue(api.status(address).exceptionOrNull() is NotAudiobookshelfException)
        server.enqueue(json("""{"app":"other"}"""))
        assertTrue(api.status(address).exceptionOrNull() is NotAudiobookshelfException)
    }

    @Test
    fun `a password sign-in asks for both tokens`() = runBlocking {
        server.enqueue(tokens("a1", "r1"))
        assertEquals(AudiobookshelfAccount("reader", "a1", "r1"), api.login(address, "reader", "pw").getOrThrow())
        val request = server.takeRequest()
        assertEquals("/books/login", request.path)
        assertEquals("true", request.getHeader("x-return-tokens"))
    }

    @Test
    fun `the login page's code is traded with the same cookies and the matching verifier`() = runBlocking {
        server.enqueue(handOver())
        server.enqueue(tokens("a1", "r1"))

        browser.begin(address).getOrThrow()
        assertEquals("https://auth.example.com/authorize?client_id=abs", browser.pageUrl)
        val start = server.takeRequest()
        assertFalse(browser.takeReturn("https://auth.example.com/next"))
        assertTrue(browser.takeReturn(returnFor(start.path!!)))
        assertEquals("a1", browser.finish().getOrThrow()?.accessToken)

        val callback = server.takeRequest()
        val sent = callback.requestUrl!!
        assertEquals("/books/auth/openid/callback", sent.encodedPath)
        assertEquals("c0de", sent.queryParameter("code"))
        assertEquals("connect.sid=abc", callback.getHeader("Cookie"))
        assertEquals(
            start.requestUrl!!.queryParameter("code_challenge"),
            AudiobookshelfBrowserSignIn.challengeFor(sent.queryParameter("code_verifier")!!)
        )
    }

    @Test
    fun `a code for another sign-in is never sent to the server`() = runBlocking {
        server.enqueue(handOver())
        browser.begin(address).getOrThrow()
        assertTrue(browser.takeReturn("audiobookshelf://oauth?code=c0de&state=someone-else"))
        assertTrue(browser.finish().isFailure)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `refusing on the login page fails the sign-in`() = runBlocking {
        server.enqueue(handOver())
        browser.begin(address).getOrThrow()
        browser.takeReturn(returnFor(server.takeRequest().path!!, code = "undefined"))
        assertTrue(browser.finish().isFailure)
    }

    @Test
    fun `a server that does not allow the return address says so`() = runBlocking {
        server.enqueue(json("Invalid redirect_uri", code = 400))
        assertTrue(browser.begin(address).exceptionOrNull() is AudiobookshelfReturnAddressException)
        assertNull(browser.pageUrl)
    }

    @Test
    fun `an expired token is renewed once and the call repeated`() = runBlocking {
        bench.signIn(address)
        server.enqueue(json("Unauthorized", code = 401))
        server.enqueue(tokens("a2", "r2"))
        server.enqueue(json("""{"libraries":[{"id":"lib"}]}"""))
        server.enqueue(json("""{"results":[],"total":42}"""))

        assertEquals(42, session.itemCount().getOrThrow())
        assertEquals(AudiobookshelfTokens("a2", "r2"), bench.servers.current.first()?.tokens)
        server.takeRequest()
        assertEquals("r1", server.takeRequest().getHeader("x-refresh-token"))
        assertEquals("Bearer a2", server.takeRequest().getHeader("Authorization"))
    }

    @Test
    fun `a refused renewal signs out and a broken server does not`() = runBlocking {
        bench.signIn(address)
        server.enqueue(json("Unauthorized", code = 401))
        server.enqueue(json("", code = 502))
        assertTrue(session.itemCount().isFailure)
        assertTrue(bench.servers.current.first()!!.isSignedIn)

        server.enqueue(json("Unauthorized", code = 401))
        server.enqueue(json("""{"error":"Invalid refresh token"}""", code = 401))
        assertTrue(session.itemCount().exceptionOrNull() is AudiobookshelfSignedOutException)
        val account = bench.servers.current.first()!!
        assertFalse(account.isSignedIn)
        assertTrue(account.server.needsSignIn)
        assertEquals(address, account.server.address)
    }
}
