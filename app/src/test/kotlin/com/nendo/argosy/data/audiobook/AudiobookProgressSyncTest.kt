package com.nendo.argosy.data.audiobook

import com.nendo.argosy.data.local.entity.AudiobookProgressEntity
import com.nendo.argosy.data.model.AudiobookListening
import com.nendo.argosy.data.model.AudiobookPosition
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfItemDto
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfMediaDto
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfMetadataDto
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant

class AudiobookProgressSyncTest {

    private class Sent(val path: String, val body: JSONObject)

    private val server = MockWebServer()
    private val bench = AudiobookBench()
    private val onServer = mutableMapOf<String, String>()
    private val sent = mutableListOf<Sent>()
    private val refusedBooks = mutableSetOf<String>()
    private var sessionResults = """{"results":[]}"""
    private var isDown = false
    private lateinit var serverId: String

    @Before
    fun setUp() = runBlocking {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = synchronized(sent) { answer(request) }
        }
        server.start()
        serverId = bench.signIn(server.url("/").toString().trimEnd('/'))
    }

    @After
    fun tearDown() = server.shutdown()

    private fun answer(request: RecordedRequest): MockResponse {
        val path = request.requestUrl!!.encodedPath
        val itemId = path.substringAfterLast('/')
        if (isDown) return MockResponse().setResponseCode(503)
        if (request.method != "GET") sent += Sent(path, JSONObject(request.body.readUtf8()))
        return when {
            path == "/api/me" -> MockResponse().setBody("""{"mediaProgress":[${onServer.values.joinToString(",")}]}""")
            path == "/api/me/items-in-progress" -> MockResponse().setBody("""{"libraryItems":[]}""")
            path == "/api/session/local-all" -> MockResponse().setBody(sessionResults)
            itemId in refusedBooks -> MockResponse().setResponseCode(404)
            request.method == "PATCH" -> MockResponse().setBody("OK")
            itemId in onServer -> MockResponse().setBody(onServer.getValue(itemId))
            else -> MockResponse().setResponseCode(404)
        }
    }

    private fun serverHas(itemId: String, seconds: Double, at: Long, isFinished: Boolean = false, isHidden: Boolean = false) {
        onServer[itemId] = """{"libraryItemId":"$itemId","episodeId":null,"duration":100,"progress":0.5,
            "currentTime":$seconds,"isFinished":$isFinished,"hideFromContinueListening":$isHidden,"lastUpdate":$at}"""
    }

    private suspend fun deviceHas(itemId: String, seconds: Double, at: Long, isPending: Boolean, speed: Float? = null) {
        bench.progressDao.upsert(
            listOf(
                AudiobookProgressEntity(
                    serverId = serverId,
                    itemId = itemId,
                    currentTimeSeconds = seconds,
                    durationSeconds = 100.0,
                    lastUpdate = Instant.ofEpochMilli(at),
                    isPending = isPending,
                    speed = speed
                )
            )
        )
    }

    private suspend fun row(itemId: String) = bench.progressDao.get(serverId, itemId)!!

    private suspend fun storeBook(itemId: String) {
        val media = AudiobookshelfMediaDto(
            id = "m-$itemId",
            metadata = AudiobookshelfMetadataDto(title = "Book $itemId", authorName = "Ann Lee"),
            duration = 100.0
        )
        val item = AudiobookshelfItemDto(id = itemId, libraryId = "lib", media = media)
        bench.bookDao.upsertBooks(listOf(item.toBook(serverId)!!))
    }

    @Test
    fun `a refresh never overwrites a pending position`() = runBlocking {
        deviceHas("b1", 40.0, at = 1000, isPending = true)
        serverHas("b1", 70.0, at = 2000)

        bench.progressDao.applyServerProgress(
            serverId,
            bench.session.call(serverId, bench.api::allProgress).getOrThrow().mapNotNull { it.toProgress(serverId) }
        )

        assertEquals(40.0, row("b1").currentTimeSeconds, 0.0)
        assertTrue(row("b1").isPending)
    }

    @Test
    fun `a pending position newer than the server's is sent`() = runBlocking {
        deviceHas("b1", 40.0, at = 2000, isPending = true)
        serverHas("b1", 70.0, at = 1000)

        bench.repository.sendPending()

        val update = sent.single()
        assertEquals("/api/me/progress/b1", update.path)
        assertEquals(40.0, update.body.getDouble("currentTime"), 0.0)
        assertEquals(0.4, update.body.getDouble("progress"), 0.0001)
        assertEquals(2000L, update.body.getLong("lastUpdate"))
        assertFalse(row("b1").isPending)
        assertEquals(40.0, row("b1").currentTimeSeconds, 0.0)
    }

    @Test
    fun `a position updated later on the server wins over a pending one`() = runBlocking {
        deviceHas("b1", 40.0, at = 1000, isPending = true, speed = 1.5f)
        serverHas("b1", 70.0, at = 2000)

        bench.repository.sendPending()

        assertTrue(sent.isEmpty())
        assertEquals(70.0, row("b1").currentTimeSeconds, 0.0)
        assertFalse(row("b1").isPending)
        assertEquals(1.5f, row("b1").speed)
    }

    @Test
    fun `a pending position as old as the server's is sent`() = runBlocking {
        deviceHas("b1", 40.0, at = 1000, isPending = true)
        serverHas("b1", 70.0, at = 1000)

        bench.repository.sendPending()

        assertEquals(40.0, sent.single().body.getDouble("currentTime"), 0.0)
        assertFalse(row("b1").isPending)
    }

    @Test
    fun `a refresh takes newer and equally old rows and keeps a newer one here`() = runBlocking {
        deviceHas("older", 1.0, at = 1000, isPending = false, speed = 2f)
        deviceHas("equal", 1.0, at = 1000, isPending = false)
        deviceHas("newer", 1.0, at = 3000, isPending = false)
        serverHas("older", 50.0, at = 2000)
        serverHas("equal", 50.0, at = 1000)
        serverHas("newer", 50.0, at = 2000)
        serverHas("unknown", 50.0, at = 2000)

        bench.repository.refreshContinueListening(serverId).getOrThrow()

        assertEquals(50.0, row("older").currentTimeSeconds, 0.0)
        assertEquals(2f, row("older").speed)
        assertEquals(50.0, row("equal").currentTimeSeconds, 0.0)
        assertEquals(1.0, row("newer").currentTimeSeconds, 0.0)
        assertEquals(50.0, row("unknown").currentTimeSeconds, 0.0)
    }

    @Test
    fun `progress removed on the server starts the book over and keeps its speed`() = runBlocking {
        deviceHas("b1", 40.0, at = 1000, isPending = false, speed = 1.5f)

        bench.repository.refreshContinueListening(serverId).getOrThrow()

        assertEquals(0.0, row("b1").currentTimeSeconds, 0.0)
        assertEquals(1.5f, row("b1").speed)
    }

    @Test
    fun `a position is kept while the server is away and sent when it is back`() = runBlocking {
        isDown = true
        assertTrue(bench.repository.saveProgress(serverId, "b1", AudiobookPosition(30.0, 100.0)).isFailure)
        assertTrue(row("b1").isPending)
        assertTrue(bench.repository.refreshContinueListening(serverId).isFailure)
        assertEquals(30.0, row("b1").currentTimeSeconds, 0.0)

        isDown = false
        bench.repository.sendPending()

        assertEquals(30.0, sent.single().body.getDouble("currentTime"), 0.0)
        assertFalse(row("b1").isPending)
    }

    @Test
    fun `a pending position outlives the end of the sign-in`() = runBlocking {
        deviceHas("b1", 40.0, at = 1000, isPending = true)
        val tokens = bench.servers.account(serverId)!!.tokens!!
        bench.servers.endSignIn(serverId, tokens)

        bench.repository.sendPending()
        assertTrue(sent.isEmpty())
        assertTrue(row("b1").isPending)

        assertEquals(serverId, bench.signIn(server.url("/").toString().trimEnd('/')))
        bench.repository.sendPending()
        assertFalse(row("b1").isPending)
    }

    @Test
    fun `a book the server turns down does not hold up the others`() = runBlocking {
        refusedBooks += "b1"
        deviceHas("b1", 40.0, at = 1000, isPending = true)
        deviceHas("b2", 50.0, at = 2000, isPending = true)

        bench.repository.sendPending()

        assertTrue(row("b1").isPending)
        assertFalse(row("b2").isPending)
    }

    @Test
    fun `a finished book picked up again is reopened before its position is sent`() = runBlocking {
        serverHas("b1", 100.0, at = 1000, isFinished = true)
        deviceHas("b1", 10.0, at = 2000, isPending = true)

        bench.repository.sendPending()

        assertEquals(2, sent.size)
        assertFalse(sent.first().body.has("currentTime"))
        assertFalse(sent.first().body.getBoolean("isFinished"))
        assertEquals(10.0, sent.last().body.getDouble("currentTime"), 0.0)
    }

    @Test
    fun `a position saved on a device whose clock is behind is still the newest`() = runBlocking {
        val ahead = System.currentTimeMillis() + 3_600_000
        deviceHas("b1", 40.0, at = ahead, isPending = false)
        serverHas("b1", 40.0, at = ahead)

        bench.repository.saveProgress(serverId, "b1", AudiobookPosition(45.0, 100.0)).getOrThrow()

        assertEquals(ahead + 1, sent.single().body.getLong("lastUpdate"))
    }

    @Test
    fun `continue listening is newest first without finished and hidden books`() = runBlocking {
        listOf("b1", "b2", "b3", "b4").forEach { storeBook(it) }
        serverHas("b1", 10.0, at = 1000)
        serverHas("b2", 20.0, at = 2000)
        serverHas("b3", 30.0, at = 3000, isFinished = true)
        serverHas("b4", 40.0, at = 4000, isHidden = true)

        bench.repository.refreshContinueListening(serverId).getOrThrow()

        assertEquals(listOf("b2", "b1"), bench.repository.continueListening.first().map { it.book.itemId })
    }

    @Test
    fun `a book taken out of continue listening keeps its place, tells the server and comes back when played`() = runBlocking {
        storeBook("b1")
        deviceHas("b1", 40.0, at = 1000, isPending = false)
        serverHas("b1", 40.0, at = 1000)

        bench.repository.removeFromContinueListening(serverId, "b1").getOrThrow()

        assertTrue(bench.repository.continueListening.first().isEmpty())
        assertEquals(40.0, row("b1").currentTimeSeconds, 0.0)
        assertFalse(row("b1").isPending)
        assertTrue(sent.last().body.getBoolean("hideFromContinueListening"))

        bench.repository.recordPosition(serverId, "b1", AudiobookPosition(50.0, 100.0))
        assertEquals(1, bench.repository.continueListening.first().size)
    }

    @Test
    fun `offline listening is sent once and a refused session stays`() = runBlocking {
        storeBook("b1")
        val started = Instant.ofEpochMilli(5000)
        bench.repository.recordListening(serverId, "b1", AudiobookListening("s1", 10.0, 30.0, 20.0, started))
        bench.repository.recordListening(serverId, "b1", AudiobookListening("s2", 30.0, 35.0, 5.0, started))
        sessionResults = """{"results":[{"id":"s1","success":true},{"id":"s2","success":false}]}"""

        bench.repository.sendPending()

        val request = sent.single()
        assertEquals("/api/session/local-all", request.path)
        assertTrue(request.body.getJSONObject("deviceInfo").getString("deviceId").isNotBlank())
        val first = request.body.getJSONArray("sessions").getJSONObject(0)
        assertEquals("b1", first.getString("libraryItemId"))
        assertEquals("m-b1", first.getString("bookId"))
        assertEquals("book", first.getString("mediaType"))
        assertEquals(3, first.getInt("playMethod"))
        assertEquals(20.0, first.getDouble("timeListening"), 0.0)
        assertEquals("Book b1", first.getJSONObject("mediaMetadata").getString("title"))
        assertEquals(listOf("s2"), bench.progressDao.getSessions(serverId).map { it.id })
    }
}
