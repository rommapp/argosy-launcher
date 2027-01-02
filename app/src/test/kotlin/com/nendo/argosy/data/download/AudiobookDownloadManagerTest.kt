package com.nendo.argosy.data.download

import com.nendo.argosy.data.audiobook.AudiobookBench
import com.nendo.argosy.data.audiobook.AudiobookFileAccess
import com.nendo.argosy.data.audiobook.AudiobookFolder
import com.nendo.argosy.data.audiobook.FakeAudiobookDownloadDao
import com.nendo.argosy.data.model.AudiobookDownloadState
import com.nendo.argosy.data.model.AudiobookListening
import com.nendo.argosy.data.model.AudiobookPosition
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.Instant
import java.util.Collections
import java.util.concurrent.TimeUnit

private const val WAIT_MS = 20_000L
private const val CHANGED = "Sat, 02 Jan 2027 10:00:00 GMT"
private const val ANSWERED = "Sat, 02 Jan 2027 12:00:00 GMT"

class AudiobookDownloadManagerTest {

    @get:Rule
    val temporary = TemporaryFolder()

    private val server = MockWebServer()
    private val ranges = Collections.synchronizedList(mutableListOf<String?>())
    private val bodies = mapOf("11" to sound(300_000, 1), "22" to sound(200_000, 2))
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val host = object : AudiobookDownloadHost {
        @Volatile var slots = true
        @Volatile var free = Long.MAX_VALUE
        override suspend fun hasFreeSlot() = slots
        override fun onSlotFreed() = Unit
        override fun onStarted() = Unit
        override fun onFilesChanged() = Unit
        override suspend fun awaitCool() = Unit
        override suspend fun slowDown() = Unit
        override fun freeBytes(folder: File) = free
        override fun isConnected(folder: File) = connected
        override fun onDisconnected() = Unit
        override fun onBooksStayed(count: Int) { stayed = count }
        @Volatile var connected = true
        @Volatile var stayed = 0
    }
    @Volatile private var chosen: String? = null
    @Volatile private var fileAnswer: (ino: String, request: RecordedRequest) -> MockResponse = ::wholeOrRest
    @Volatile private var itemCode = 200
    private lateinit var bench: AudiobookBench
    private lateinit var manager: AudiobookDownloadManager
    private lateinit var book: AudiobookRef

    @Before
    fun setUp() = runBlocking {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.requestUrl!!.encodedPath
                return when {
                    path.endsWith("/cover") -> MockResponse().setBody("picture")
                    path.endsWith("/download") -> {
                        ranges += request.getHeader("Range")
                        fileAnswer(path.split("/")[5], request)
                    }
                    path.startsWith("/api/items/") -> MockResponse().setResponseCode(itemCode).setBody(details(path.substringAfterLast('/')))
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }
        server.start()
        bench = AudiobookBench(folder = AudiobookFolder({ temporary.root }, { chosen }))
        val serverId = bench.signIn(server.url("/").toString().trimEnd('/'))
        book = AudiobookRef(serverId, "b1")
        manager = manager()
    }

    @After
    fun tearDown() {
        scope.cancel()
        server.shutdown()
    }

    private fun manager() = AudiobookDownloadManager(
        queue = FakeAudiobookDownloadDao(bench.bookDao),
        books = bench.bookDao,
        repository = bench.repository,
        files = AudiobookFileAccess(bench.servers, bench.session, bench.api, bench.routes),
        folder = bench.folder,
        host = host,
        connectivity = DownloadConnectivity.AlwaysAvailable,
        scope = scope
    )

    private fun sound(size: Int, seed: Int) = ByteArray(size) { ((it * 31 + seed) % 251).toByte() }

    private fun details(id: String) = """{"id":"$id","libraryId":"lib","mediaType":"book","updatedAt":1000,
        "media":{"id":"m","metadata":{"title":"Dark $id"},"duration":90,"tracks":[
        {"index":1,"ino":"11","duration":60,"contentUrl":"/x/11","metadata":{"size":300000}},
        {"index":2,"ino":"22","duration":30,"contentUrl":"/x/22","metadata":{"size":200000}}],"chapters":[]}}"""

    private fun wholeOrRest(ino: String, request: RecordedRequest): MockResponse {
        val body = bodies.getValue(ino)
        val from = request.getHeader("Range")?.removePrefix("bytes=")?.removeSuffix("-")?.toInt()
        val answer = MockResponse().setHeader("Last-Modified", CHANGED).setHeader("Date", ANSWERED)
        if (from == null) return answer.setBody(Buffer().write(body))
        return answer.setResponseCode(206).setHeader("Content-Range", "bytes $from-${body.size - 1}/${body.size}")
            .setBody(Buffer().write(body, from, body.size - from))
    }

    private suspend fun awaitState(state: DownloadState, ref: AudiobookRef = book): AudiobookDownload =
        withTimeout(WAIT_MS) {
            manager.downloads.first { all -> all.any { it.ref == ref && it.state == state } }.first { it.ref == ref }
        }

    private suspend fun stored() = bench.bookDao.getFiles(book.serverId, book.itemId)

    private fun home(root: File = bench.folder.internalRoot) = bench.folder.bookFolder(root, book.serverId, book.itemId)

    private suspend fun awaitMoved(root: File) = withTimeout(WAIT_MS) {
        manager.downloads.first { all -> all.single().folder == home(root) }
    }

    private fun assertWhole() = runBlocking {
        assertEquals(listOf("11", "22"), stored().map { it.ino })
        stored().forEach { assertArrayEquals(bodies.getValue(it.ino), File(it.localPath!!).readBytes()) }
    }

    @Test
    fun `a book comes with every file and its cover, and plays from the device`() = runBlocking {
        manager.download(book)

        val done = awaitState(DownloadState.COMPLETED)

        assertWhole()
        assertEquals(500_000L, done.downloadedBytes)
        assertTrue(done.isNew)
        val details = bench.repository.observeBook(book.serverId, book.itemId).first()!!
        val addresses = AudiobookFileAccess(bench.servers, bench.session, bench.api, bench.routes).addressesOf(details)
        assertTrue(addresses.all { it.startsWith("file:") })
        assertTrue(bench.repository.coverUrl(details.book)!!.startsWith("file:"))
    }

    @Test
    fun `a dropped connection goes on from the last byte`() = runBlocking {
        var drops = 1
        fileAnswer = { ino, request ->
            val answer = wholeOrRest(ino, request)
            if (drops-- > 0) answer.setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY) else answer
        }

        manager.download(book)
        awaitState(DownloadState.COMPLETED)

        assertWhole()
        assertNull(ranges.first())
        assertTrue(ranges[1]!!.removePrefix("bytes=").removeSuffix("-").toLong() > 0)
    }

    @Test
    fun `a paused book goes on where it stopped, after a restart too`() = runBlocking {
        fileAnswer = { ino, request ->
            wholeOrRest(ino, request).throttleBody(50_000, 200, TimeUnit.MILLISECONDS)
        }
        manager.download(book)
        withTimeout(WAIT_MS) {
            while (stored().firstOrNull()?.let { bench.folder.partIn(home(), it).length() > 0 } != true) delay(5)
        }

        manager.pause(book)
        awaitState(DownloadState.PAUSED)
        withTimeout(WAIT_MS) { while (manager.isRunning) delay(5) }
        val kept = bench.folder.partIn(home(), stored().first()).length()
        assertTrue(kept in 1 until 300_000)

        fileAnswer = ::wholeOrRest
        manager = manager()
        manager.start()
        manager.download(book)
        awaitState(DownloadState.COMPLETED)

        assertWhole()
        assertEquals("bytes=$kept-", ranges[1])
    }

    @Test
    fun `a server that forbids downloads says so, and a retry can work`() = runBlocking {
        fileAnswer = { _, _ -> MockResponse().setResponseCode(403) }
        manager.download(book)

        assertEquals(DownloadFailureReason.HttpError(403), awaitState(DownloadState.FAILED).failure)

        fileAnswer = ::wholeOrRest
        manager.download(book)
        assertNull(awaitState(DownloadState.COMPLETED).failure)
    }

    @Test
    fun `a book that doesn't fit isn't started`() = runBlocking {
        host.free = 1_000
        manager.download(book)

        val failure = awaitState(DownloadState.FAILED).failure

        assertTrue(failure is DownloadFailureReason.InsufficientDeploySpace)
        assertTrue(ranges.isEmpty())
    }

    @Test
    fun `books wait for a free slot and then come one after another`() = runBlocking {
        val second = AudiobookRef(book.serverId, "b2")
        bench.repository.refreshBook(book.serverId, "b1")
        bench.repository.refreshBook(book.serverId, "b2")
        host.slots = false
        manager.download(book)
        awaitState(DownloadState.QUEUED)
        manager.download(second)
        awaitState(DownloadState.QUEUED, second)
        assertFalse(manager.isRunning)

        host.slots = true
        manager.onDownloadSlotFreed()

        awaitState(DownloadState.COMPLETED)
        awaitState(DownloadState.COMPLETED, second)
        assertEquals(4, ranges.size)
    }

    @Test
    fun `removing a book deletes its files and leaves it to stream`() = runBlocking {
        manager.download(book)
        awaitState(DownloadState.COMPLETED)

        manager.remove(book)
        withTimeout(WAIT_MS) { manager.downloads.first { it.isEmpty() } }

        assertFalse(home().exists())
        assertTrue(stored().all { it.localPath == null })
    }

    @Test
    fun `a book whose files were deleted elsewhere is not on the device`() = runBlocking {
        manager.download(book)
        awaitState(DownloadState.COMPLETED)
        File(stored().last().localPath!!).delete()

        manager().start()

        withTimeout(WAIT_MS) { bench.bookDao.downloads.first { it.isEmpty() } }
        assertTrue(stored().all { it.localPath == null })
    }

    @Test
    fun `a book on a card that isn't connected is kept, and can't be removed`() = runBlocking {
        manager.download(book)
        awaitState(DownloadState.COMPLETED)
        val away = File(temporary.root, "away")
        assertTrue(home().renameTo(away))
        host.connected = false

        val restarted = manager()
        restarted.start()
        restarted.remove(book)
        delay(300)
        assertEquals(1, bench.bookDao.downloads.value.size)

        assertTrue(away.renameTo(home()))
        assertWhole()
    }

    private suspend fun listenOn(serverId: String) {
        val place = AudiobookPosition(60.0, 600.0)
        bench.repository.recordPosition(serverId, "b1", place)
        val heard = AudiobookListening("heard-$serverId", 0.0, 60.0, 60.0, Instant.EPOCH)
        bench.repository.recordListening(serverId, "b1", heard)
    }

    @Test
    fun `a removed server takes its books and progress along and leaves the other server alone`() = runBlocking {
        val other = bench.signIn(server.url("/other").toString(), access = "b1")
        manager.download(book)
        awaitState(DownloadState.COMPLETED)
        listenOn(book.serverId)
        listenOn(other)
        assertEquals(1, bench.repository.unsentBooks(book.serverId))

        assertTrue(removal().remove(book.serverId))

        assertFalse(home().exists())
        assertNull(bench.servers.account(book.serverId))
        assertTrue(stored().isEmpty())
        assertTrue(bench.bookDao.books.value.none { it.serverId == book.serverId })
        assertTrue(bench.bookDao.chapters.value.none { it.serverId == book.serverId })
        assertEquals(0, bench.repository.unsentBooks(book.serverId))
        assertEquals(1, bench.repository.unsentBooks(other))
        assertTrue(bench.servers.account(other)!!.isSignedIn)
    }

    @Test
    fun `a server with a book on a card that isn't connected stays whole`() = runBlocking {
        manager.download(book)
        awaitState(DownloadState.COMPLETED)
        host.connected = false

        assertFalse(removal().remove(book.serverId))

        assertWhole()
        assertTrue(bench.servers.account(book.serverId)!!.isSignedIn)
        assertEquals(1, bench.bookDao.downloads.value.size)
    }

    private fun removal() = AudiobookServerRemoval(bench.servers, bench.session, manager, bench.repository)

    @Test
    fun `books move to the chosen folder and leave the player's own files alone`() = runBlocking {
        manager.download(book)
        awaitState(DownloadState.COMPLETED)
        val card = temporary.newFolder("card")
        val own = File(card, "own.mp3").apply { writeText("mine") }
        chosen = card.absolutePath

        manager.moveToChosenFolder()
        awaitMoved(card)
        withTimeout(WAIT_MS) { manager.isMoving.first { !it } }

        assertWhole()
        assertTrue(stored().all { it.localPath!!.startsWith(home(card).path) })
        assertTrue(bench.folder.coverIn(home(card)).isFile)
        assertFalse(home().exists())

        chosen = null
        manager.moveToChosenFolder()
        awaitMoved(bench.folder.internalRoot)
        withTimeout(WAIT_MS) { manager.isMoving.first { !it } }
        assertWhole()
        assertEquals("mine", own.readText())
        assertEquals(listOf("own.mp3"), card.list()!!.toList())
    }

    @Test
    fun `a book that doesn't fit stays and still plays`() = runBlocking {
        manager.download(book)
        awaitState(DownloadState.COMPLETED)
        chosen = temporary.newFolder("card").absolutePath
        host.free = 1_000

        manager.moveToChosenFolder()
        withTimeout(WAIT_MS) { while (host.stayed == 0) delay(5) }

        assertEquals(1, host.stayed)
        assertTrue(stored().all { it.localPath!!.startsWith(home().path) })
        assertWhole()
    }

    @Test
    fun `a move the app closed in the middle of is picked up`() = runBlocking {
        manager.download(book)
        awaitState(DownloadState.COMPLETED)
        val card = temporary.newFolder("card")
        chosen = card.absolutePath
        assertTrue(bench.folder.place(home(), home(card)))

        manager().start()
        awaitMoved(card)

        assertWhole()
    }

    @Test
    fun `a half done book goes on in the folder it moved to`() = runBlocking {
        fileAnswer = { ino, request -> wholeOrRest(ino, request).throttleBody(50_000, 200, TimeUnit.MILLISECONDS) }
        manager.download(book)
        withTimeout(WAIT_MS) {
            while (stored().firstOrNull()?.let { bench.folder.partIn(home(), it).length() > 0 } != true) delay(5)
        }
        val card = temporary.newFolder("card")
        chosen = card.absolutePath

        fileAnswer = ::wholeOrRest
        manager.moveToChosenFolder()
        awaitState(DownloadState.COMPLETED)

        assertWhole()
        assertTrue(stored().all { it.localPath!!.startsWith(home(card).path) })
        assertTrue(ranges[1]!!.removePrefix("bytes=").removeSuffix("-").toLong() > 0)
    }

    @Test
    fun `a book still waiting when the app closed starts by itself`() = runBlocking {
        host.slots = false
        bench.repository.refreshBook(book.serverId, "b1")
        manager.download(book)
        awaitState(DownloadState.QUEUED)
        assertEquals(AudiobookDownloadState.QUEUED, bench.bookDao.downloads.value.single().state)

        host.slots = true
        manager = manager()
        manager.start()

        awaitState(DownloadState.COMPLETED)
        assertWhole()
    }
}
