package com.nendo.argosy.data.remote.audiobookshelf

import com.nendo.argosy.data.audiobook.AudiobookBench
import com.nendo.argosy.data.audiobook.AudiobookFileAccess
import com.nendo.argosy.data.local.entity.AudiobookEntity
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.Request
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Collections

class AudiobookshelfRoutesTest {

    private class House(private val knowsBook: () -> Boolean) {
        val server = MockWebServer()
        val signedIn: MutableList<String> = Collections.synchronizedList(mutableListOf())
        @Volatile var isOff = false

        fun start() {
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    if (isOff) return MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST)
                    request.getHeader("Authorization")?.let { signedIn += request.path!! }
                    val path = request.requestUrl!!.encodedPath
                    return when {
                        path == "/status" -> MockResponse().setBody("""{"app":"audiobookshelf","serverVersion":"3.0.1"}""")
                        path.endsWith("/cover") -> MockResponse().setResponseCode(if (knowsBook()) 200 else 404)
                        path == "/api/me" -> MockResponse().setBody("""{"mediaProgress":[]}""")
                        else -> MockResponse().setBody("sound")
                    }
                }
            }
            server.start()
        }
    }

    private var isHomeMine = true
    private val home = House { isHomeMine }
    private val away = House { true }
    private val bench = AudiobookBench()
    private lateinit var homeAddress: String
    private lateinit var awayAddress: String
    private lateinit var id: String

    @Before
    fun setUp() = runBlocking {
        home.start()
        away.start()
        homeAddress = "http://localhost:${home.server.port}"
        awayAddress = "http://127.0.0.1:${away.server.port}"
        id = bench.signIn(awayAddress)
        bench.bookDao.upsertBooks(listOf(book()))
        bench.servers.setSecondAddress(id, homeAddress)
    }

    @After
    fun tearDown() {
        home.server.shutdown()
        away.server.shutdown()
    }

    private fun book() = AudiobookEntity(
        serverId = id, itemId = "b1", libraryId = "l", mediaId = null, title = "Ash", sortTitle = "Ash",
        subtitle = null, author = null, authorSort = null, narrator = null, seriesName = null,
        seriesSequence = null, description = null, genres = null, publishedYear = null, language = null,
        durationSeconds = 1.0, sizeBytes = null, addedAt = null, updatedAt = null
    )

    private suspend fun server() = bench.servers.account(id)!!.server

    private suspend fun progress() = bench.session.call(id, bench.api::allProgress)

    @Test
    fun `the home address is used while it answers, and the other one when it doesn't`() = runBlocking {
        assertTrue(progress().isSuccess)
        assertEquals(1, home.signedIn.size)

        home.isOff = true
        assertTrue(progress().isSuccess)
        assertEquals(1, home.signedIn.size)
        assertEquals(1, away.signedIn.size)
    }

    @Test
    fun `somebody else's server at the home address never gets the login`() = runBlocking {
        isHomeMine = false

        assertTrue(progress().isSuccess)
        assertTrue(home.signedIn.isEmpty())

        away.isOff = true
        bench.routes.lookAgain(server())
        assertTrue(progress().exceptionOrNull() is AudiobookshelfOutOfReachException)
        assertTrue(home.signedIn.isEmpty())
    }

    @Test
    fun `another network has the addresses tried again`() = runBlocking {
        home.isOff = true
        assertEquals(awayAddress, bench.routes.lookAgain(server()))

        home.isOff = false
        assertEquals(awayAddress, bench.routes.addressOf(server()))
        withTimeout(10_000) {
            while (bench.networks.subscriptionCount.value == 0) delay(5)
            bench.networks.emit(Unit)
            while (bench.routes.addressOf(server()) != homeAddress) delay(5)
        }
    }

    @Test
    fun `a file is read from the address in use and then from the other one`() = runBlocking {
        val client = AudiobookFileAccess(bench.servers, bench.session, bench.api, bench.routes).clientFor(id)
        fun read() = client.newCall(Request.Builder().url("$awayAddress/api/items/b1/file/1").build()).execute()
            .use { it.request.url.toString() to it.body.string() }

        assertEquals("$homeAddress/api/items/b1/file/1" to "sound", read())
        home.isOff = true
        assertEquals("$awayAddress/api/items/b1/file/1" to "sound", read())
    }

    @Test
    fun `a second address is refused when it leads to a server without these books`() = runBlocking {
        isHomeMine = false
        assertTrue(bench.routes.leadsElsewhere(server(), homeAddress))
        isHomeMine = true
        assertFalse(bench.routes.leadsElsewhere(server(), homeAddress))
        home.isOff = true
        assertFalse(bench.routes.leadsElsewhere(server(), homeAddress))
    }

    @Test
    fun `another address of a server already there is recognised, and a stranger's isn't`() = runBlocking {
        bench.servers.setSecondAddress(id, null)
        assertEquals(id, bench.routes.knownServerAt(homeAddress)?.id)
        assertNull(bench.routes.knownServerAt(awayAddress))

        isHomeMine = false
        assertNull(bench.routes.knownServerAt(homeAddress))

        isHomeMine = true
        bench.servers.setSecondAddress(id, "https://books.example")
        assertNull(bench.routes.knownServerAt(homeAddress))
    }

    @Test
    fun `a server with one address is never checked, and covers belong to the server they name`() = runBlocking {
        bench.routes.lookAgain(server())
        val (addresses, live) = bench.routes.liveServerOf("$awayAddress/api/items/b1/cover")!!
        assertEquals(homeAddress, live)
        assertEquals(awayAddress, addresses.primary)
        assertNull(bench.routes.liveServerOf("https://romm.example/cover.png"))

        bench.servers.setSecondAddress(id, null)
        val before = home.server.requestCount + away.server.requestCount
        assertEquals(awayAddress, bench.routes.addressOf(server()))
        assertEquals(before, home.server.requestCount + away.server.requestCount)
    }
}
