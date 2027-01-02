package com.nendo.argosy.data.remote.audiobookshelf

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

    private val serverTokens = stringPreferencesKey("audiobookshelf_server_tokens")

    private val first = MockWebServer()
    private val second = MockWebServer()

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
    fun `a login is sealed on disk`() = runBlocking {
        val disk = MemoryPreferences()
        val vault = SecretVault(FakeSecretCipher())
        val bench = AudiobookBench(SecretPreferencesStore(disk, vault))

        val id = bench.signIn("https://books.example")

        assertTrue(vault.isSealed(disk.state.value[serverTokens]!!))
        assertEquals(AudiobookshelfTokens("a1", "r1"), bench.servers.account(id)!!.tokens)
    }

    @Test
    fun `signing in to the same account again finds the same server`() = runBlocking {
        val bench = AudiobookBench()
        val id = bench.signIn("https://books.example")
        bench.servers.signOut(id)
        assertFalse(bench.servers.account(id)!!.isSignedIn)

        assertEquals(id, bench.signIn("https://books.example", access = "a2"))
        assertEquals(1, bench.serverDao.rows.value.size)
    }

    @Test
    fun `adding a server again and signing in to the account there changes its login only`() = runBlocking {
        val bench = AudiobookBench()
        val id = bench.signIn("https://books.example")

        assertEquals(id, bench.signIn("https://books.example", access = "a2"))

        assertEquals(1, bench.serverDao.rows.value.size)
        assertEquals("a2", bench.servers.account(id)!!.tokens!!.access)
    }

    @Test
    fun `two accounts on one server are signed in side by side`() = runBlocking {
        val bench = AudiobookBench()
        val id = bench.signIn("https://books.example")
        val other = bench.signIn("https://books.example", access = "b1", username = "other")

        assertNotEquals(id, other)
        assertEquals("a1", bench.servers.account(id)!!.tokens!!.access)
        assertEquals("b1", bench.servers.account(other)!!.tokens!!.access)
        assertEquals(listOf("reader", "other"), bench.servers.accounts.first().map { it.server.username })
    }

    @Test
    fun `somebody else signing in where an account signed out leaves that account's row`() = runBlocking {
        val bench = AudiobookBench()
        val id = bench.signIn("https://books.example")
        bench.servers.signOut(id)
        val other = bench.servers.signIn(id, AudiobookshelfAccount("other", "b1", null))!!

        assertNotEquals(id, other)
        assertEquals("reader", bench.servers.account(id)!!.server.username)
        assertNull(bench.servers.account(id)!!.tokens)
    }

    @Test
    fun `another server leaves the one before it signed in`() = runBlocking {
        val bench = AudiobookBench()
        val id = bench.signIn("https://books.example")
        bench.signIn("https://other.example", access = "b1")

        assertTrue(bench.servers.account(id)!!.isSignedIn)
        assertEquals(
            listOf("https://books.example", "https://other.example"),
            bench.repository.servers.first().map { it.address }
        )
    }

    @Test
    fun `a server is out of the audiobooks until somebody signs in to it`() = runBlocking {
        val bench = AudiobookBench()
        val id = bench.servers.add("https://books.example")

        assertEquals(id, bench.servers.add("https://books.example"))
        assertTrue(bench.repository.servers.first().isEmpty())
    }

    @Test
    fun `a sign-in to a server removed meanwhile is dropped`() = runBlocking {
        val bench = AudiobookBench()
        val id = bench.servers.add("https://books.example")
        bench.servers.remove(id)

        assertNull(bench.servers.signIn(id, AudiobookshelfAccount("reader", "a1", "r1")))
        assertTrue(bench.servers.accounts.first().isEmpty())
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
