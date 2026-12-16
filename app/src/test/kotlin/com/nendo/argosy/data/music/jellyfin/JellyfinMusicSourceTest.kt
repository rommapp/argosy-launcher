package com.nendo.argosy.data.music.jellyfin

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.nendo.argosy.data.music.library.MusicPermissionException
import com.nendo.argosy.data.preferences.JellyfinPreferencesRepository
import com.nendo.argosy.data.remote.jellyfin.JellyfinApi
import com.nendo.argosy.data.remote.jellyfin.JellyfinApiClient
import com.nendo.argosy.data.remote.jellyfin.JellyfinConnectionManager
import com.nendo.argosy.data.remote.jellyfin.JellyfinConnectionState
import com.nendo.argosy.domain.model.MusicArt
import com.nendo.argosy.domain.model.MusicSourceKind
import com.squareup.moshi.Moshi
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.io.IOException

class JellyfinMusicSourceTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val views = """
        {"Items":[{"Id":"mv","Name":"Music","CollectionType":"music"},
                  {"Id":"tv","Name":"Shows","CollectionType":"tvshows"}],"TotalRecordCount":2}
    """.trimIndent()

    private val videoOnlyViews = """{"Items":[{"Id":"tv","Name":"Shows","CollectionType":"tvshows"}]}"""

    private val filledProbe = """{"Items":[{"Id":"al1"}],"TotalRecordCount":40}"""

    private val emptyProbe = """{"Items":[],"TotalRecordCount":0}"""

    private val albums = """
        {"Items":[
          {"Id":"al1","Name":"Slit","Type":"MusicAlbum","AlbumArtist":"YASUHIRO ABE",
           "AlbumArtists":[{"Name":"YASUHIRO ABE","Id":"ar1"}],"ProductionYear":1984,"Genres":["City Pop"],
           "ChildCount":9,"RunTimeTicks":24000000000,"ImageTags":{"Primary":"tagA"}},
          {"Id":"al2","Name":"Bare","Type":"MusicAlbum","ImageTags":{}}
        ]}
    """.trimIndent()

    private val artists = """{"Items":[{"Id":"ar1","Name":"YASUHIRO ABE","ImageTags":{"Primary":"p1"}}]}"""

    private val tracks = """
        {"Items":[
          {"Id":"t3","Name":"C","Type":"Audio","IndexNumber":1,"ParentIndexNumber":2,"RunTimeTicks":1855000000,
           "AlbumId":"al1","Album":"Slit","AlbumPrimaryImageTag":"tagA","ArtistItems":[{"Name":"YASUHIRO ABE","Id":"ar1"}]},
          {"Id":"t2","Name":"B","Type":"Audio","IndexNumber":2,"ParentIndexNumber":1,"AlbumId":"al1",
           "AlbumPrimaryImageTag":"tagA"},
          {"Id":"t1","Name":"A","Type":"Audio","IndexNumber":1,"ParentIndexNumber":1,"AlbumId":"al1",
           "AlbumPrimaryImageTag":"tagA","ImageTags":{"Primary":"own"}},
          {"Id":"t4","Name":"D","Type":"Audio","IndexNumber":3,"ParentIndexNumber":1,"AlbumId":"al1"}
        ]}
    """.trimIndent()

    private val playlists = """
        {"Items":[
          {"Id":"pl1","Name":"Night","Type":"Playlist","MediaType":"Audio","ChildCount":3,"RunTimeTicks":6000000000},
          {"Id":"pl2","Name":"Movies","Type":"Playlist","MediaType":"Video","ChildCount":2}
        ]}
    """.trimIndent()

    private val playlistItems = """
        {"Items":[
          {"Id":"t1","Name":"A","Type":"Audio","MediaType":"Audio","PlaylistItemId":"e1"},
          {"Id":"v1","Name":"Clip","Type":"MusicVideo","MediaType":"Video","PlaylistItemId":"e2"},
          {"Id":"t1","Name":"A","Type":"Audio","MediaType":"Audio","PlaylistItemId":"e3"}
        ]}
    """.trimIndent()

    private fun library(viewsBody: String = views, probe: String = filledProbe, writeCode: Int = 204) =
        object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val url = request.requestUrl!!
                val types = url.queryParameter("includeItemTypes")
                val parent = url.queryParameter("parentId")
                val body = when {
                    url.encodedPath == "/UserViews" -> viewsBody
                    url.encodedPath == "/Items" && types == "MusicAlbum,Audio" -> probe
                    url.encodedPath == "/Items" && types == "MusicAlbum" && parent == "mv" -> albums
                    url.encodedPath == "/Items" && types == "MusicArtist" && parent == "mv" -> artists
                    url.encodedPath == "/Items" && types == "Audio" && parent == "al1" -> tracks
                    url.encodedPath == "/Items" && types == "Playlist" -> playlists
                    url.encodedPath == "/Playlists/pl1/Items" && request.method == "GET" -> playlistItems
                    url.encodedPath == "/Playlists" && request.method == "POST" && writeCode < 300 -> """{"Id":"pl9"}"""
                    else -> return MockResponse().setResponseCode(writeCode)
                }
                return MockResponse().setBody(body)
            }
        }

    private fun requests(server: MockWebServer): List<RecordedRequest> =
        List(server.requestCount) { server.takeRequest() }

    private suspend fun TestScope.preferences(server: MockWebServer?, signedIn: Boolean = true): JellyfinPreferencesRepository {
        val file = tempFolder.newFile("jellyfin.preferences_pb")
        val prefs = JellyfinPreferencesRepository(
            PreferenceDataStoreFactory.create(scope = CoroutineScope(StandardTestDispatcher(testScheduler))) { file }
        )
        server?.let { prefs.setServerUrl(it.url("/").toString()) }
        if (signedIn) prefs.setCredentials("tok", "u1", "alice")
        return prefs
    }

    private fun source(
        server: MockWebServer,
        prefs: JellyfinPreferencesRepository,
        connected: Boolean = true
    ): JellyfinMusicSource {
        val api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .addConverterFactory(MoshiConverterFactory.create(Moshi.Builder().build()))
            .build()
            .create(JellyfinApi::class.java)
        val connection = mockk<JellyfinConnectionManager>()
        every { connection.getApi() } returns if (connected) api else null
        every { connection.getBaseUrl() } returns server.url("/").toString().trimEnd('/')
        every { connection.getUserId() } returns "u1"
        every { connection.getDeviceId() } returns "dev-1"
        every { connection.getDeviceName() } returns "Odin"
        every { connection.connectionState } returns MutableStateFlow(JellyfinConnectionState.Disconnected)
        return JellyfinMusicSource(prefs, connection, JellyfinApiClient(connection))
    }

    @Test
    fun `albums come from the music library only and map keys, durations and art`() = runTest {
        MockWebServer().use { server ->
            server.dispatcher = library()
            val source = source(server, preferences(server))

            val result = source.albums().getOrThrow()

            assertEquals(listOf("jellyfin:album:al1", "jellyfin:album:al2"), result.map { it.key })
            val album = result[0]
            assertEquals(MusicSourceKind.JELLYFIN, album.source)
            assertEquals("Slit", album.title)
            assertEquals("YASUHIRO ABE", album.artist)
            assertEquals("ar1", album.artistId)
            assertEquals(listOf("YASUHIRO ABE"), album.credits)
            assertEquals(1984, album.year)
            assertEquals("City Pop", album.genre)
            assertEquals(9, album.trackCount)
            assertEquals(2400, album.durationSec)
            val art = album.art as MusicArt.Remote
            assertEquals("jellyfin:cover:al1:tagA", art.cacheKey)
            val artUrl = art.url.toHttpUrl()
            assertEquals("/Items/al1/Images/Primary", artUrl.encodedPath)
            assertEquals("tagA", artUrl.queryParameter("tag"))
            assertEquals("600", artUrl.queryParameter("maxWidth"))
            val bare = result[1]
            assertNull(bare.art)
            assertNull(bare.artist)
            assertNull(bare.year)
            assertTrue(bare.credits.isEmpty())

            val albumQueries = requests(server).filter { it.requestUrl!!.queryParameter("includeItemTypes") == "MusicAlbum" }
            assertEquals(listOf("mv"), albumQueries.map { it.requestUrl!!.queryParameter("parentId") })
            assertEquals("500", albumQueries.single().requestUrl!!.queryParameter("limit"))
        }
    }

    @Test
    fun `album tracks sort by disc then track and fall back to the album cover`() = runTest {
        MockWebServer().use { server ->
            server.dispatcher = library()
            val source = source(server, preferences(server))

            val result = source.albumTracks("al1").getOrThrow()

            assertEquals(listOf("t1", "t2", "t4", "t3"), result.map { it.id })
            assertEquals("jellyfin:track:t1", result[0].key)
            assertEquals("jellyfin:cover:t1:own", (result[0].art as MusicArt.Remote).cacheKey)
            assertEquals("jellyfin:cover:al1:tagA", (result[1].art as MusicArt.Remote).cacheKey)
            assertNull(result[2].art)
            val last = result[3]
            assertEquals(185, last.durationSec)
            assertEquals(1, last.trackNumber)
            assertEquals("YASUHIRO ABE", last.artist)
            assertEquals("Slit", last.album)
            assertEquals("al1", last.albumId)
            assertNull(last.downloadedPath)
        }
    }

    @Test
    fun `artists carry their photo under a credential-free cache key`() = runTest {
        MockWebServer().use { server ->
            server.dispatcher = library()
            val source = source(server, preferences(server))

            val artist = source.artists().getOrThrow().single()

            assertEquals("jellyfin:artist:ar1", artist.key)
            assertEquals("YASUHIRO ABE", artist.name)
            assertEquals("jellyfin:artist:ar1:p1", (artist.photo as MusicArt.Remote).cacheKey)
        }
    }

    @Test
    fun `only audio playlists are listed, all writable, and their entries skip non-audio items`() = runTest {
        MockWebServer().use { server ->
            server.dispatcher = library()
            val source = source(server, preferences(server))

            val playlist = source.playlists().getOrThrow().single()
            val entries = source.playlistTracks("pl1").getOrThrow()

            assertEquals("jellyfin:playlist:pl1", playlist.key)
            assertEquals("Night", playlist.name)
            assertEquals(3, playlist.trackCount)
            assertEquals(600, playlist.durationSec)
            assertTrue(playlist.writable)
            assertEquals(listOf("jellyfin:track:t1", "jellyfin:track:t1"), entries.map { it.key })
        }
    }

    @Test
    fun `removing an entry deletes the playlist item id at that audio position`() = runTest {
        MockWebServer().use { server ->
            server.dispatcher = library()
            val source = source(server, preferences(server))

            assertTrue(source.removeFromPlaylist("pl1", 1, "t1").isSuccess)

            val delete = requests(server).single { it.method == "DELETE" }.requestUrl!!
            assertEquals("/Playlists/pl1/Items", delete.encodedPath)
            assertEquals("e3", delete.queryParameter("entryIds"))
        }
    }

    @Test
    fun `an entry index that no longer holds the track deletes nothing`() = runTest {
        MockWebServer().use { server ->
            server.dispatcher = library()
            val source = source(server, preferences(server))

            assertTrue(source.removeFromPlaylist("pl1", 1, "t2").isFailure)
            assertTrue(source.removeFromPlaylist("pl1", 5, "t1").isFailure)

            assertTrue(requests(server).none { it.method == "DELETE" })
        }
    }

    @Test
    fun `playlist writes hit the playlist endpoints`() = runTest {
        MockWebServer().use { server ->
            server.dispatcher = library()
            val source = source(server, preferences(server))

            source.addToPlaylist("pl1", listOf("t1", "t2")).getOrThrow()
            val created = source.createPlaylist("Road", listOf("t1")).getOrThrow()
            source.renamePlaylist("pl1", "Day").getOrThrow()
            source.deletePlaylist("pl1").getOrThrow()

            val sent = requests(server)
            val add = sent.single { it.method == "POST" && it.requestUrl!!.encodedPath == "/Playlists/pl1/Items" }
            assertEquals("t1,t2", add.requestUrl!!.queryParameter("ids"))
            assertEquals("u1", add.requestUrl!!.queryParameter("userId"))
            val create = sent.single { it.method == "POST" && it.requestUrl!!.encodedPath == "/Playlists" }.body.readUtf8()
            assertTrue(create.contains("\"Name\":\"Road\""))
            assertTrue(create.contains("\"Ids\":[\"t1\"]"))
            assertTrue(create.contains("\"UserId\":\"u1\""))
            assertTrue(create.contains("\"MediaType\":\"Audio\""))
            assertEquals("pl9", created.id)
            assertEquals("jellyfin:playlist:pl9", created.key)
            assertTrue(created.writable)
            val rename = sent.single { it.method == "POST" && it.requestUrl!!.encodedPath == "/Playlists/pl1" }
            assertEquals("{\"Name\":\"Day\"}", rename.body.readUtf8())
            assertEquals("/Items/pl1", sent.single { it.method == "DELETE" }.requestUrl!!.encodedPath)
        }
    }

    @Test
    fun `a refused write is a plain failure, never the RomM sign-in prompt`() = runTest {
        MockWebServer().use { server ->
            val source = source(server, preferences(server))
            for (code in listOf(401, 403, 500)) {
                server.dispatcher = library(writeCode = code)
                for (failure in listOf(
                    source.deletePlaylist("pl1").exceptionOrNull(),
                    source.createPlaylist("Road", listOf("t1")).exceptionOrNull(),
                    source.addToPlaylist("pl1", listOf("t1")).exceptionOrNull(),
                    source.renamePlaylist("pl1", "Day").exceptionOrNull()
                )) {
                    assertTrue(failure is IOException)
                    assertFalse(failure is MusicPermissionException)
                }
            }
        }
    }

    @Test
    fun `signed out is not configured and asks the server nothing`() = runTest {
        MockWebServer().use { server ->
            server.dispatcher = library()
            val source = source(server, preferences(server, signedIn = false))

            assertFalse(source.isConfigured())
            assertTrue(source.albums().isFailure)
            assertEquals(0, server.requestCount)
        }
    }

    @Test
    fun `a server without a music library is not configured`() = runTest {
        MockWebServer().use { server ->
            server.dispatcher = library(viewsBody = videoOnlyViews)
            val source = source(server, preferences(server))

            assertFalse(source.isConfigured())
            assertTrue(source.albums().getOrThrow().isEmpty())
        }
    }

    @Test
    fun `an empty music library is not configured`() = runTest {
        MockWebServer().use { server ->
            server.dispatcher = library(probe = emptyProbe)
            val source = source(server, preferences(server))

            assertFalse(source.isConfigured())
        }
    }

    @Test
    fun `a music library with an album is configured`() = runTest {
        MockWebServer().use { server ->
            server.dispatcher = library()
            val source = source(server, preferences(server))

            assertTrue(source.isConfigured())
            val probe = requests(server).single { it.requestUrl!!.queryParameter("includeItemTypes") == "MusicAlbum,Audio" }
            assertEquals("mv", probe.requestUrl!!.queryParameter("parentId"))
        }
    }

    @Test
    fun `a signed-in account the server could never be asked about counts as configured but has no albums`() = runTest {
        MockWebServer().use { server ->
            val source = source(server, preferences(server), connected = false)

            assertTrue(source.isConfigured())
            assertTrue(source.albums().isFailure)
        }
    }

    @Test
    fun `stream source is the original file with the MediaBrowser authorization header`() = runTest {
        MockWebServer().use { server ->
            server.dispatcher = library()
            val source = source(server, preferences(server))
            val track = source.albumTracks("al1").getOrThrow().first()

            val stream = source.streamSource(track)!!

            val url = stream.url.toHttpUrl()
            assertEquals("/Audio/t1/stream", url.encodedPath)
            assertEquals("true", url.queryParameter("static"))
            val authorization = stream.headers.getValue("Authorization")
            assertTrue(authorization.startsWith("MediaBrowser "))
            assertTrue(authorization.contains("Token=\"tok\""))
            assertTrue(authorization.contains("DeviceId=\"dev-1\""))
            assertNull(source.streamSource(track.copy(source = MusicSourceKind.NAVIDROME)))
        }
    }
}
