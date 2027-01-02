package com.nendo.argosy.data.audiobook

import com.nendo.argosy.data.local.entity.AudiobookDownloadEntity
import com.nendo.argosy.data.local.entity.genreList
import com.nendo.argosy.data.model.AudiobookDownloadState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant

private const val PAGE_SIZE = 100

class AudiobookLibrarySyncTest {

    private val server = MockWebServer()
    private val bench = AudiobookBench()
    private val items = mutableListOf<String>()
    private val asked = mutableListOf<String>()
    private var failingPage: Int? = null
    private var totalOnLaterPages: Int? = null
    private var libraries = """[{"id":"lib","mediaType":"book"},{"id":"pod","mediaType":"podcast"}]"""
    private var details = "{}"
    private lateinit var serverId: String

    @Before
    fun setUp() = runBlocking {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val url = request.requestUrl!!
                synchronized(asked) { asked += url.encodedPath }
                return when (url.encodedPath) {
                    "/api/me" -> ok("""{"mediaProgress":[]}""")
                    "/api/me/items-in-progress" -> ok("""{"libraryItems":[]}""")
                    "/api/libraries" -> ok("""{"libraries":$libraries}""")
                    "/api/libraries/lib/items" -> page(url.queryParameter("page")!!.toInt())
                    "/api/items/b1" -> ok(details)
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }
        server.start()
        serverId = bench.signIn(server.url("/").toString().trimEnd('/'))
    }

    @After
    fun tearDown() = server.shutdown()

    private fun ok(body: String) = MockResponse().setBody(body)

    private fun page(number: Int): MockResponse {
        if (number == failingPage) return MockResponse().setResponseCode(500)
        val total = totalOnLaterPages?.takeIf { number > 0 } ?: items.size
        val results = items.drop(number * PAGE_SIZE).take(PAGE_SIZE).joinToString(",")
        return ok("""{"results":[$results],"total":$total}""")
    }

    private fun item(id: String, title: String = "Book $id", numTracks: Int = 1) =
        """{"id":"$id","libraryId":"lib","mediaType":"book","updatedAt":1000,
        "media":{"id":"m-$id","metadata":{"title":"$title"},"duration":60,"numTracks":$numTracks}}"""

    private fun download(id: String) =
        AudiobookDownloadEntity(serverId, id, AudiobookDownloadState.DONE, Instant.ofEpochMilli(1))

    private fun storedIds() = bench.bookDao.books.value.map { it.itemId }.toSet()

    @Test
    fun `a listed book keeps what the server tells about it`() = runBlocking {
        items += """{"id":"b1","libraryId":"lib","mediaType":"book","addedAt":5,"updatedAt":9,"media":{"id":"m1",
            "metadata":{"title":"The Dark","titleIgnorePrefix":"Dark, The","subtitle":null,"authorName":"Ann Lee",
            "authorNameLF":"Lee, Ann","narratorName":"Bo","seriesName":"Night, Day #2.5","genres":["Horror","Short, old"],
            "publishedYear":"2008"},"duration":3600.5,"size":1234,"numTracks":2}}"""
        items += """{"id":"b2","media":{}}"""

        bench.repository.sync(serverId).getOrThrow()

        val book = bench.bookDao.getBook(serverId, "b1")!!
        assertEquals("Dark, The", book.sortTitle)
        assertEquals("Lee, Ann", book.authorSort)
        assertEquals("Night, Day", book.seriesName)
        assertEquals("2.5", book.seriesSequence)
        assertEquals(listOf("Horror", "Short, old"), book.genreList)
        assertEquals(2008, book.publishedYear)
        assertEquals(3600.5, book.durationSeconds, 0.0)
        assertEquals(1234L, book.sizeBytes)
        assertEquals("m1", book.mediaId)
        assertEquals("lib", bench.bookDao.getBook(serverId, "b2")!!.libraryId)
    }

    @Test
    fun `every page is read and podcasts and ebooks are left out`() = runBlocking {
        items += (1..250).map { item("b$it") }
        items += item("ebook", numTracks = 0)

        bench.repository.sync(serverId).getOrThrow()

        assertEquals(250, storedIds().size)
        assertEquals(3, asked.count { it == "/api/libraries/lib/items" })
        assertFalse(asked.any { it.startsWith("/api/libraries/pod") })
    }

    @Test
    fun `a book gone from the server goes, and one on the device stays`() = runBlocking {
        items += (1..120).map { item("b$it") }
        bench.repository.sync(serverId).getOrThrow()
        bench.bookDao.downloads.value = listOf(download("b2"))

        items.subList(0, 2).clear()
        bench.repository.sync(serverId).getOrThrow()

        assertEquals((2..120).map { "b$it" }.toSet(), storedIds())
    }

    @Test
    fun `a failed page removes nothing`() = runBlocking {
        items += (1..120).map { item("b$it") }
        bench.repository.sync(serverId).getOrThrow()

        items.removeAt(0)
        failingPage = 1
        assertTrue(bench.repository.sync(serverId).isFailure)

        assertEquals(120, storedIds().size)
    }

    @Test
    fun `a library that changes while it is read removes nothing`() = runBlocking {
        items += (1..120).map { item("b$it") }
        bench.repository.sync(serverId).getOrThrow()

        items.removeAt(0)
        totalOnLaterPages = 118
        bench.repository.sync(serverId).getOrThrow()

        assertEquals(120, storedIds().size)
    }

    @Test
    fun `the books of a library that is gone go with it`() = runBlocking {
        items += item("b1")
        bench.repository.sync(serverId).getOrThrow()

        libraries = "[]"
        bench.repository.sync(serverId).getOrThrow()

        assertTrue(storedIds().isEmpty())
    }

    @Test
    fun `covers are as tall as the library with books says`() = runBlocking {
        items += item("b1")
        suspend fun squareWith(vararg settings: String): Boolean {
            libraries = settings.withIndex().joinToString(",", "[", "]") { (index, value) ->
                """{"id":"${if (index == 0) "lib" else "empty"}","mediaType":"book"$value}"""
            }
            bench.repository.sync(serverId)
            return bench.repository.hasSquareCovers.first()
        }

        assertTrue(squareWith(""))
        assertTrue(squareWith(""","settings":{"coverAspectRatio":1}"""))
        assertFalse(squareWith(""","settings":{"coverAspectRatio":0}"""))
        assertTrue(squareWith(""","settings":{"coverAspectRatio":1}""", ""","settings":{"coverAspectRatio":0}"""))
    }

    @Test
    fun `a book on the device keeps its files and chapters when the server's change`() = runBlocking {
        fun detailsWith(ino: String, title: String) = """{"id":"b1","libraryId":"lib","mediaType":"book","updatedAt":1000,
            "media":{"id":"m1","metadata":{"title":"$title"},"duration":60,
            "tracks":[{"index":1,"ino":"$ino","duration":60,"contentUrl":"/api/items/b1/file/$ino"}],
            "chapters":[{"id":0,"start":0,"end":60,"title":"$title"}]}}"""
        details = detailsWith("11", "Old")
        bench.repository.refreshBook(serverId, "b1").getOrThrow()
        bench.bookDao.setLocalPath(serverId, "b1", "11", "/books/1.mp3")
        bench.bookDao.downloads.value = listOf(download("b1"))

        details = detailsWith("77", "New")
        bench.repository.refreshBook(serverId, "b1").getOrThrow()

        val kept = bench.repository.observeBook(serverId, "b1").first()!!
        assertEquals("New", kept.book.title)
        assertEquals(listOf("/books/1.mp3"), kept.files.map { it.localPath })
        assertEquals(listOf("Old"), kept.chapters.map { it.title })
    }

    @Test
    fun `one book brings its files and chapters and keeps its download`() = runBlocking {
        details = """{"id":"b1","libraryId":"lib","mediaType":"book","updatedAt":1000,"media":{"id":"m1",
            "metadata":{"title":"Dark","authorName":"Ann Lee","series":[{"id":"s","name":"Night, Day","sequence":"3"}]},
            "duration":90,"tracks":[
            {"index":2,"ino":"22","duration":30,"startOffset":60,"mimeType":"audio/mpeg","contentUrl":"/api/items/b1/file/22"},
            {"index":1,"duration":60,"contentUrl":"/api/items/b1/file/11","metadata":{"size":500}}],
            "chapters":[{"id":0,"start":0,"end":45.5,"title":"One"},{"id":1,"start":45.5,"end":90,"title":null}]}}"""
        bench.repository.refreshBook(serverId, "b1").getOrThrow()
        bench.bookDao.setLocalPath(serverId, "b1", "11", "/books/1.mp3")

        bench.repository.refreshBook(serverId, "b1").getOrThrow()

        val book = bench.repository.observeBook(serverId, "b1").first()!!
        assertEquals("3", book.book.seriesSequence)
        assertEquals(listOf("11", "22"), book.files.map { it.ino })
        assertEquals(listOf(0.0, 60.0), book.files.map { it.startOffsetSeconds })
        assertEquals(500L, book.files.first().sizeBytes)
        assertEquals("/books/1.mp3", book.files.first().localPath)
        assertNull(book.files.last().localPath)
        assertEquals(listOf("One", ""), book.chapters.map { it.title })
        assertEquals(45.5, book.chapters.last().startSeconds, 0.0)
    }

    @Test
    fun `a cover has an address without a token`() = runBlocking {
        items += item("b1")
        bench.repository.sync(serverId).getOrThrow()

        val cover = bench.repository.coverUrl(
            bench.repository.servers.first().single(),
            bench.repository.library.first().single(),
            isOnDevice = false
        )
        assertEquals(server.url("/api/items/b1/cover?ts=1000").toString(), cover)
    }
}
