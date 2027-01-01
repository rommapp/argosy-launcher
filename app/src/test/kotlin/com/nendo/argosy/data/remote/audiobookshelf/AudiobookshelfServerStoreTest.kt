package com.nendo.argosy.data.remote.audiobookshelf

import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import com.nendo.argosy.data.audiobook.AudiobookBench
import com.nendo.argosy.data.audiobook.MemoryPreferences
import com.nendo.argosy.data.preferences.AudiobookshelfTokens
import com.nendo.argosy.data.preferences.SecretPreferencesStore
import com.nendo.argosy.data.security.FakeSecretCipher
import com.nendo.argosy.data.security.SecretVault
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class AudiobookshelfServerStoreTest {

    private val url = stringPreferencesKey("audiobookshelf_server_url")
    private val username = stringPreferencesKey("audiobookshelf_username")
    private val access = stringPreferencesKey("audiobookshelf_access_token")
    private val refresh = stringPreferencesKey("audiobookshelf_refresh_token")
    private val serverTokens = stringPreferencesKey("audiobookshelf_server_tokens")

    private val first = MockWebServer()
    private val second = MockWebServer()
    private val cipher = FakeSecretCipher()

    @Before
    fun setUp() {
        first.start()
        second.start()
    }

    @After
    fun tearDown() {
        first.shutdown()
        second.shutdown()
    }

    private fun signedInBefore(): MemoryPreferences {
        val vault = SecretVault(cipher)
        return MemoryPreferences(
            preferencesOf(
                url to "https://books.example",
                username to "reader",
                access to vault.seal("a1"),
                refresh to vault.seal("r1")
            )
        )
    }

    private fun bench(disk: MemoryPreferences) = AudiobookBench(SecretPreferencesStore(disk, SecretVault(cipher)))

    private fun renewing(server: MockWebServer, fresh: String, renewals: AtomicInteger) {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when {
                request.path!!.endsWith("/auth/refresh") -> {
                    renewals.incrementAndGet()
                    MockResponse().setBody("""{"user":{"username":"reader","accessToken":"$fresh","refreshToken":"r-$fresh"}}""")
                }
                request.getHeader("Authorization") == "Bearer $fresh" -> MockResponse().setBody("""{"mediaProgress":[]}""")
                else -> MockResponse().setResponseCode(401)
            }
        }
    }

    @Test
    fun `the sign-in from the settings carries over and its keys go away`() = runBlocking {
        val disk = signedInBefore()
        val bench = bench(disk)

        val account = bench.servers.current.first()!!
        assertEquals("https://books.example", account.server.address)
        assertEquals("reader", account.server.username)
        assertEquals(AudiobookshelfTokens("a1", "r1"), account.tokens)

        listOf(url, username, access, refresh).forEach { assertNull(disk.state.value[it]) }
        assertTrue(SecretVault(cipher).isSealed(disk.state.value[serverTokens]!!))
        assertEquals(1, bench.serverDao.rows.value.size)
    }

    @Test
    fun `an address without a sign-in carries over as an address`() = runBlocking {
        val disk = MemoryPreferences(preferencesOf(url to "https://books.example"))

        val account = bench(disk).servers.current.first()!!
        assertEquals("https://books.example", account.server.address)
        assertNull(account.server.username)
        assertFalse(account.isSignedIn)
        assertNull(disk.state.value[url])
    }

    @Test
    fun `a login that can't be opened waits for the next start`() = runBlocking {
        val disk = signedInBefore()
        cipher.readable = false
        assertFalse(bench(disk).servers.current.first()!!.isSignedIn)

        cipher.readable = true
        assertEquals(AudiobookshelfTokens("a1", "r1"), bench(disk).servers.current.first()!!.tokens)
    }

    @Test
    fun `signing in to the same account again finds the same server`() = runBlocking {
        val bench = AudiobookBench()
        val id = bench.signIn("https://books.example")
        bench.servers.signOut(id)
        assertFalse(bench.servers.current.first()!!.isSignedIn)

        assertEquals(id, bench.signIn("https://books.example", access = "a2"))
        assertEquals(1, bench.serverDao.rows.value.size)
    }

    @Test
    fun `another account on the same server gets a row of its own`() = runBlocking {
        val bench = AudiobookBench()
        val id = bench.signIn("https://books.example")
        bench.servers.signIn(AudiobookshelfAccount("other", "b1", null))

        val other = bench.servers.current.first()!!
        assertNotEquals(id, other.server.id)
        assertEquals("other", other.server.username)
        assertNull(bench.servers.account(id)!!.tokens)
    }

    @Test
    fun `another address signs out of the one before it`() = runBlocking {
        val bench = AudiobookBench()
        val id = bench.signIn("https://books.example")
        bench.servers.setCurrentAddress("https://other.example")

        assertEquals("https://other.example", bench.servers.current.first()!!.server.address)
        assertFalse(bench.servers.account(id)!!.isSignedIn)
    }

    @Test
    fun `calls refused together renew each server's token once`() = runBlocking {
        val firstRenewals = AtomicInteger()
        val secondRenewals = AtomicInteger()
        renewing(first, "a2", firstRenewals)
        renewing(second, "b2", secondRenewals)
        val bench = AudiobookBench()
        bench.addServer("one", first.url("/").toString(), "a1", "r1")
        bench.addServer("two", second.url("/").toString(), "b1", "r1")

        val answers = (1..4).flatMap { listOf("one", "two") }
            .map { id -> async { bench.session.call(id, bench.api::allProgress) } }
            .awaitAll()

        assertTrue(answers.all { it.isSuccess })
        assertEquals(1, firstRenewals.get())
        assertEquals(1, secondRenewals.get())
        assertEquals(AudiobookshelfTokens("a2", "r-a2"), bench.servers.account("one")!!.tokens)
        assertEquals(AudiobookshelfTokens("b2", "r-b2"), bench.servers.account("two")!!.tokens)
    }

    @Test
    fun `a server that ends its sign-in leaves the other one signed in`() = runBlocking {
        repeat(2) { first.enqueue(MockResponse().setResponseCode(401)) }
        val bench = AudiobookBench()
        bench.addServer("one", first.url("/").toString(), "a1", "r1")
        bench.addServer("two", second.url("/").toString(), "b1", "r1")

        val answer = bench.session.call("one", bench.api::allProgress)

        assertTrue(answer.exceptionOrNull() is AudiobookshelfSignedOutException)
        val servers = bench.repository.servers.first().associateBy { it.id }
        assertTrue(servers.getValue("one").needsSignIn)
        assertFalse(servers.getValue("two").needsSignIn)
        assertTrue(bench.servers.account("two")!!.isSignedIn)
    }
}
