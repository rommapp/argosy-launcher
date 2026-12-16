package com.nendo.argosy.data.steam

import `in`.dragonbra.javasteam.networking.steam3.ProtocolTypes
import `in`.dragonbra.javasteam.steam.discovery.SmartCMServerList
import `in`.dragonbra.javasteam.steam.steamclient.configuration.SteamConfiguration
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.EnumSet

class SteamServerListProviderTest {

    private val server = MockWebServer()

    @Before
    fun setUp() = server.start()

    @After
    fun tearDown() = server.shutdown()

    private fun provider() = SteamServerListProvider(OkHttpClient(), server.url("/"))

    private fun answer(body: String, code: Int = 200) =
        server.enqueue(MockResponse().setResponseCode(code).setBody(body))

    private fun labels(provider: SteamServerListProvider) =
        provider.fetchServerList().map { "${it.protocolTypes.single()} ${it.host}:${it.port}" }

    @Test
    fun `every websocket server comes before any tcp one`() {
        answer(
            """{"response":{"serverlist":["127.0.0.1:27017","127.0.0.2:27018","127.0.0.3:27019"],
               "serverlist_websockets":["127.0.0.4:443","127.0.0.5:443"],"result":1}}"""
        )

        assertEquals(
            listOf(
                "WEB_SOCKET 127.0.0.4:443",
                "WEB_SOCKET 127.0.0.5:443",
                "TCP 127.0.0.1:27017",
                "TCP 127.0.0.2:27018",
                "TCP 127.0.0.3:27019"
            ),
            labels(provider())
        )
    }

    @Test
    fun `websocket servers are used when no tcp ones are listed`() {
        answer("""{"response":{"serverlist_websockets":["127.0.0.4:443"],"result":1}}""")

        assertEquals(listOf("WEB_SOCKET 127.0.0.4:443"), labels(provider()))
    }

    @Test
    fun `malformed addresses are skipped`() {
        answer("""{"response":{"serverlist":["127.0.0.1",":27017","127.0.0.1:x","127.0.0.1:70000","127.0.0.1:27017"]}}""")

        assertEquals(listOf("TCP 127.0.0.1:27017"), labels(provider()))
    }

    @Test
    fun `an unreadable directory gives an empty list`() {
        answer("", code = 503)
        assertTrue(provider().fetchServerList().isEmpty())

        answer("<html>")
        assertTrue(provider().fetchServerList().isEmpty())
    }

    @Test
    fun `javasteam takes its first server from the provider`() {
        answer("""{"response":{"serverlist":["127.0.0.1:27017"],"serverlist_websockets":["127.0.0.4:443"]}}""")
        val types = EnumSet.of(ProtocolTypes.TCP, ProtocolTypes.WEB_SOCKET)
        val configuration = SteamConfiguration.create { builder ->
            builder.withProtocolTypes(types).withServerListProvider(provider())
        }

        val candidate = SmartCMServerList(configuration).getNextServerCandidate(types)

        assertEquals("127.0.0.4:443", candidate?.let { "${it.host}:${it.port}" })
        assertEquals(EnumSet.of(ProtocolTypes.WEB_SOCKET), candidate?.protocolTypes)
    }
}
