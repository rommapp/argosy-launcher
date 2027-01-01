package com.nendo.argosy.data.remote.romm

import com.nendo.argosy.data.local.dao.PlatformDao
import com.nendo.argosy.data.remote.ssl.ClientCertStore
import com.nendo.argosy.data.remote.ssl.UserCertStore
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RomMConversionTest {
    private fun client(server: MockWebServer): RomMApiClient {
        val certs = mockk<UserCertStore>()
        every { certs.trustManager() } returns null
        val api = RomMApiFactory(certs, mockk<ClientCertStore>(relaxed = true), mockk()).create(
            server.url("/").toString(), "synthetic-test-token", probeTimeoutSeconds = 5
        )
        val connection = mockk<RomMConnectionManager>()
        every { connection.getApi() } returns api
        return RomMApiClient(connection, mockk<PlatformDao>())
    }

    private fun answerTo(response: MockResponse): ConvertedCopy = MockWebServer().use { server ->
        server.enqueue(response)
        runBlocking { client(server).convertedCopy(42, "Game.iso", "chd") }.also {
            val request = server.takeRequest()
            assertEquals("/api/roms/42/content/Game.iso?format=chd", request.path)
            assertEquals("bytes=0-0", request.getHeader("Range"))
        }
    }

    @Test
    fun `a copy that is ready gives its own name and whole size`() {
        val ready = answerTo(
            MockResponse().setResponseCode(206).setBody("x")
                .setHeader("Content-Range", "bytes 0-0/734003200")
                .setHeader("Content-Disposition", "attachment; filename*=UTF-8''Pok%C3%A9mon%20XD.chd; filename=\"Pokemon XD.chd\"")
        )
        assertEquals(ConvertedCopy.Ready("Pokémon XD.chd", 734003200L), ready)
    }

    @Test
    fun `the other answers say whether to wait, to try again or to give up`() {
        assertEquals(ConvertedCopy.Converting("30"), answerTo(MockResponse().setResponseCode(202).setHeader("Retry-After", "30")))
        assertEquals(ConvertedCopy.Unavailable, answerTo(MockResponse().setResponseCode(406)))
        assertEquals(ConvertedCopy.Unreachable("HTTP 502"), answerTo(MockResponse().setResponseCode(502)))
    }

    @Test
    fun `a file name never brings a folder along`() {
        assertEquals("b+c.chd", fileNameIn("attachment; filename*=utf-8''..%2Fa%2Fb+c.chd"))
        assertEquals("Game.chd", fileNameIn("attachment; filename=\"Game.chd\""))
        assertNull(fileNameIn("attachment"))
        assertNull(fileNameIn(null))
    }

    @Test
    fun `a partial file of one format is never continued with another`() {
        MockWebServer().use { server ->
            val client = client(server)
            assertNotEquals(client.downloadRequestKey(42, "Game.chd", format = "chd"), client.downloadRequestKey(42, "Game.chd"))
        }
    }

    @Test
    fun `the server converts downloads only when its settings say so`() {
        fun converts(body: String) = MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody(body))
            runBlocking { client(server).convertsDownloads() }
        }
        assertTrue(converts("""{"CONVERTO": {"download_conversion_enabled": true}}"""))
        assertFalse(converts("""{"CONVERTO": {"download_conversion_enabled": false}}"""))
        assertFalse(converts("{}"))
    }
}
