package com.nendo.argosy.data.music.jellyfin

import com.nendo.argosy.data.local.dao.MusicListenDao
import com.nendo.argosy.data.local.entity.MusicListenEntity
import com.nendo.argosy.data.music.identity.MusicAccountReader
import com.nendo.argosy.data.music.identity.MusicAccounts
import com.nendo.argosy.data.remote.jellyfin.JellyfinApi
import com.nendo.argosy.data.remote.jellyfin.JellyfinApiClient
import com.nendo.argosy.data.remote.jellyfin.JellyfinCapabilities
import com.nendo.argosy.data.remote.jellyfin.JellyfinConnectionManager
import com.nendo.argosy.data.remote.jellyfin.JellyfinConnectionState
import com.squareup.moshi.Moshi
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

class JellyfinScrobblerTest {

    private val owner = 7L
    private val account = "u1@jf.lan"

    private val rows = mutableListOf<MusicListenEntity>()

    private fun listen(
        id: Long,
        startedAt: Long,
        state: String,
        source: String = "jellyfin",
        accountKey: String = account
    ) = MusicListenEntity(
        id = id,
        ownerKey = owner,
        startedAt = startedAt,
        endedAt = startedAt + 1,
        localDay = 20261216,
        listenedMs = 200_000,
        endPositionMs = 200_000,
        durationMs = 240_000,
        counted = true,
        endReason = null,
        source = source,
        sourceAccountKey = accountKey,
        sourceTrackId = "item-$id",
        trackKey = "$source:track:item-$id",
        recordingKey = null,
        albumKey = null,
        selectionId = null,
        romId = null,
        romFileId = null,
        isrc = null,
        title = "Song $id",
        artistCredit = null,
        albumTitle = null,
        trackGameTitle = null,
        contextId = null,
        scrobbleState = state,
        scrobbledAt = null
    )

    private fun state(id: Long): String = synchronized(rows) { rows.single { it.id == id }.scrobbleState }

    private fun dao(): MusicListenDao {
        val dao = mockk<MusicListenDao>()
        coEvery { dao.pendingScrobbles(any(), any(), any(), any()) } answers {
            synchronized(rows) {
                rows.filter {
                    it.ownerKey == firstArg<Long>() && it.source == secondArg<String>() &&
                        it.sourceAccountKey == thirdArg<String>() && it.scrobbleState == MusicListenEntity.SCROBBLE_PENDING
                }.sortedBy { it.startedAt }.take(arg(3))
            }
        }
        coEvery { dao.markScrobbleSent(any(), any(), any()) } answers {
            replace(secondArg()) { it.copy(scrobbleState = MusicListenEntity.SCROBBLE_SENT, scrobbledAt = thirdArg()) }
        }
        coEvery { dao.markScrobblePending(any(), any()) } answers {
            replace(secondArg()) {
                if (it.scrobbleState == MusicListenEntity.SCROBBLE_NONE) it.copy(scrobbleState = MusicListenEntity.SCROBBLE_PENDING) else it
            }
        }
        return dao
    }

    private fun replace(id: Long, change: (MusicListenEntity) -> MusicListenEntity) = synchronized(rows) {
        val index = rows.indexOfFirst { it.id == id }
        if (index >= 0) rows[index] = change(rows[index])
    }

    private fun accounts(): MusicAccountReader {
        val reader = mockk<MusicAccountReader>()
        coEvery { reader.current() } returns MusicAccounts(owner, "romm", "$owner@romm", "alice@nd", account)
        return reader
    }

    private fun scrobbler(server: MockWebServer, state: JellyfinConnectionState): JellyfinScrobbler {
        val api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .addConverterFactory(MoshiConverterFactory.create(Moshi.Builder().build()))
            .build()
            .create(JellyfinApi::class.java)
        val connection = mockk<JellyfinConnectionManager>()
        every { connection.getApi() } returns api.takeIf { state != JellyfinConnectionState.Disconnected }
        every { connection.getUserId() } returns "u1"
        every { connection.isConnected() } returns (state is JellyfinConnectionState.Connected)
        every { connection.connectionState } returns MutableStateFlow(state)
        return JellyfinScrobbler(JellyfinApiClient(connection), connection, dao(), accounts())
    }

    private fun reconnecting(server: MockWebServer) = scrobbler(server, JellyfinConnectionState.Connecting)

    @Test
    fun `pending jellyfin listens are marked played at their start time, oldest first`() = runTest {
        MockWebServer().use { server ->
            repeat(2) { server.enqueue(MockResponse().setResponseCode(200).setBody("{}")) }
            rows += listen(1, startedAt = 2_000, state = MusicListenEntity.SCROBBLE_PENDING)
            rows += listen(2, startedAt = 1_000, state = MusicListenEntity.SCROBBLE_PENDING)
            rows += listen(3, startedAt = 500, state = MusicListenEntity.SCROBBLE_NONE)

            val sent = reconnecting(server).flushPending("u1", owner, account)

            assertEquals(2, sent)
            val first = server.takeRequest(1, TimeUnit.SECONDS)!!
            val second = server.takeRequest(1, TimeUnit.SECONDS)!!
            assertEquals("POST", first.method)
            assertEquals("/UserPlayedItems/item-2", first.requestUrl!!.encodedPath)
            assertEquals("/UserPlayedItems/item-1", second.requestUrl!!.encodedPath)
            assertEquals("u1", first.requestUrl!!.queryParameter("userId"))
            assertEquals("1970-01-01T00:00:01Z", first.requestUrl!!.queryParameter("datePlayed"))
            assertEquals("1970-01-01T00:00:02Z", second.requestUrl!!.queryParameter("datePlayed"))
            assertEquals(MusicListenEntity.SCROBBLE_SENT, state(1))
            assertEquals(MusicListenEntity.SCROBBLE_SENT, state(2))
            assertEquals(MusicListenEntity.SCROBBLE_NONE, state(3))
        }
    }

    @Test
    fun `a listen the server cannot take stays pending and holds the later ones back`() = runTest {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(503))
            rows += listen(1, startedAt = 1_000, state = MusicListenEntity.SCROBBLE_PENDING)
            rows += listen(2, startedAt = 2_000, state = MusicListenEntity.SCROBBLE_PENDING)

            val sent = reconnecting(server).flushPending("u1", owner, account)

            assertEquals(0, sent)
            assertEquals(1, server.requestCount)
            assertEquals(MusicListenEntity.SCROBBLE_PENDING, state(1))
            assertEquals(MusicListenEntity.SCROBBLE_PENDING, state(2))
        }
    }

    @Test
    fun `navidrome listens and other jellyfin accounts are left alone`() = runTest {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(200).setBody("{}"))
            rows += listen(1, startedAt = 1_000, state = MusicListenEntity.SCROBBLE_PENDING, source = "navidrome")
            rows += listen(2, startedAt = 1_500, state = MusicListenEntity.SCROBBLE_PENDING, accountKey = "u2@jf.lan")
            rows += listen(3, startedAt = 2_000, state = MusicListenEntity.SCROBBLE_PENDING)

            val sent = reconnecting(server).flushPending("u1", owner, account)

            assertEquals(1, sent)
            assertEquals(MusicListenEntity.SCROBBLE_PENDING, state(1))
            assertEquals(MusicListenEntity.SCROBBLE_PENDING, state(2))
            assertEquals(MusicListenEntity.SCROBBLE_SENT, state(3))
        }
    }

    @Test
    fun `a counted listen goes pending and is sent once the server is connected`() = runTest {
        MockWebServer().use { server ->
            repeat(3) { server.enqueue(MockResponse().setResponseCode(200).setBody("{}")) }
            rows += listen(1, startedAt = 1_000, state = MusicListenEntity.SCROBBLE_NONE)

            scrobbler(server, JellyfinConnectionState.Connected(JellyfinCapabilities.NONE)).submitCounted(owner, 1)

            assertEquals(MusicListenEntity.SCROBBLE_SENT, state(1))
            assertEquals("/UserPlayedItems/item-1", server.takeRequest(1, TimeUnit.SECONDS)!!.requestUrl!!.encodedPath)
            assertEquals(1, server.requestCount)
        }
    }

    @Test
    fun `a counted listen while offline stays pending`() = runTest {
        MockWebServer().use { server ->
            rows += listen(1, startedAt = 1_000, state = MusicListenEntity.SCROBBLE_NONE)

            scrobbler(server, JellyfinConnectionState.Disconnected).submitCounted(owner, 1)

            assertEquals(MusicListenEntity.SCROBBLE_PENDING, state(1))
            assertEquals(0, server.requestCount)
        }
    }
}
