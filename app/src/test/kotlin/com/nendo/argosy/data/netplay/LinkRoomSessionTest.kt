package com.nendo.argosy.data.netplay

import com.nendo.argosy.data.social.ArgosSocialService
import com.nendo.argosy.data.social.LINK_PEER_VERSION
import com.nendo.argosy.data.social.NetplayAccess
import com.nendo.argosy.data.social.NetplayOpenPayload
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LinkRoomSessionTest {

    private class Player(val name: String, server: FakeRoomServer, scope: CoroutineScope, isReachable: () -> Boolean) {
        val links = ArrayList<String>()
        val takesAnyQuality = ArrayList<Boolean>()
        val presence = ArrayList<String>()
        private val social = mockk<ArgosSocialService> {
            every { sessionMessages } returns server.device(name)
            every { sendText(any()) } answers { server.receive(name, firstArg()) }
        }
        val session = LinkRoomSession(
            messages = NetplayRoomLink(social),
            connector = { call ->
                takesAnyQuality += call.takesAnyQuality
                if (isReachable()) RoomConnected(DeadLink(call.userId), NetplayMeasuredLink(20, 2, "host")) else null
            },
            selfId = { name },
            presence = object : HostedRoomPresence {
                override fun begin(isHidden: Boolean) { presence += "begin after ${server.sent.size} messages, hidden=$isHidden" }
                override fun end() { presence += "end" }
            },
            onLink = { links += it.link.userId },
            scope = scope
        )
        val state get() = session.state.value
        val partner get() = (state as? LinkRoomState.Connected)?.partner?.userId
    }

    private class DeadLink(override val userId: String) : RoomLink {
        override val incoming = emptyFlow<NetplayPacket>()
        override suspend fun send(packet: NetplayPacket) = Unit
        override fun close() = Unit
    }

    private class World(private val test: TestScope) {
        val server = FakeRoomServer()
        var isReachable = true
        private val scopes = ArrayList<CoroutineScope>()

        fun player(name: String): Player {
            val scope = CoroutineScope(UnconfinedTestDispatcher(test.testScheduler) + Job()).also { scopes += it }
            return Player(name, server, scope) { isReachable }
        }

        fun host(access: NetplayAccess = NetplayAccess.OPEN) = player("host").also { it.session.open(GAME, access, isHidden = false) }
        fun join(name: String) = player(name).also { it.session.join("room-1", hasConfirmed = false) }
        fun close() = scopes.forEach { it.cancel() }
    }

    private fun world(body: suspend World.() -> Unit) = runTest(UnconfinedTestDispatcher()) {
        World(this).apply {
            body()
            close()
        }
    }

    @Test
    fun `only the host's game stands for the room, from before it opens until it is over`() = world {
        val host = host()
        val guest = join("ana")
        assertEquals(listOf("begin after 0 messages, hidden=false"), host.presence)
        host.session.leave()
        assertEquals(listOf("begin after 0 messages, hidden=false", "end"), host.presence)
        assertEquals(emptyList<String>(), guest.presence)
    }

    @Test
    fun `a room for two opens under its own peer version, and both get one link`() = world {
        val host = host()
        assertEquals(LinkRoomState.Open("room-1", emptyList()), host.state)
        val opened = server.sent.first().second.getJSONObject("payload")
        assertTrue(opened.getBoolean("link"))
        assertEquals(listOf(LINK_PEER_VERSION, 2, 0),listOf("peer_version", "max_players", "max_spectators").map(opened::getInt))

        val ana = join("ana")
        assertEquals(listOf("ana", "host"), listOf(host.partner, ana.partner))
        assertEquals(listOf("ana"), host.links)
        assertEquals(listOf("host"), ana.links)
    }

    @Test
    fun `however a link room is opened, older apps can't take it for one of theirs`() {
        for (access in NetplayAccess.entries) for (isHidden in listOf(false, true)) world {
            repeat(2) {
                val host = player("host")
                host.session.open(GAME, access, isHidden)
                join("ana").session.onLinkLost()
                host.session.leave()
            }
            val opened = server.sent.map { it.second }.filter { it.getString("type") == "netplay_open" }.map { it.getJSONObject("payload") }
            assertEquals("one message for each room", 2, opened.size)
            opened.forEach { assertEquals(2001 to true, it.getInt("peer_version") to it.getBoolean("link")) }
            assertEquals("no other message names a version", 2, server.sent.count { "peer_version" in it.second.toString() })
        }
    }

    @Test
    fun `a private room asks the host, who can say no`() = world {
        val host = host(NetplayAccess.PRIVATE)
        val ana = join("ana")
        assertEquals(LinkRoomState.AskingHost, ana.state)
        assertEquals("ana", (host.state as LinkRoomState.Open).requests.single().person.userId)
        host.session.answer("ana", isAccepted = false)
        assertEquals(LinkRoomState.Ended(LinkRoomSession.REASON_DECLINED), ana.state)

        val ben = join("ben")
        host.session.answer("ben", isAccepted = true)
        assertEquals("host", ben.partner)
    }

    @Test
    fun `a lost connection is built again and handed over again`() = world {
        val host = host()
        val ana = join("ana")
        ana.session.onLinkLost()
        assertEquals(listOf("ana", "ana"), host.links)
        assertEquals(listOf("host", "host"), ana.links)
        assertEquals("ana", host.partner)
    }

    @Test
    fun `an unsteady connection is good enough for both players, a rebuilt one too`() = world {
        val host = host()
        val ana = join("ana")
        ana.session.onLinkLost()
        assertEquals(listOf(true, true), host.takesAnyQuality)
        assertEquals(listOf(true, true), ana.takesAnyQuality)
    }

    @Test
    fun `a partner who leaves ends the room for the host`() = world {
        val host = host()
        join("ana").session.leave()
        assertEquals(LinkRoomState.Ended("guest_left"), host.state)
    }

    @Test
    fun `a guest who can't connect is told, and the host's room stays open`() = world {
        val host = host()
        isReachable = false
        assertEquals(LinkRoomState.Ended("connection_failed"), join("ana").state)
        assertEquals(LinkRoomState.Open("room-1", emptyList()), host.state)
        assertTrue(host.links.isEmpty())
    }

    @Test
    fun `a host who leaves closes the room`() = world {
        val host = host()
        val ana = join("ana")
        host.session.leave()
        assertEquals(LinkRoomState.Ended("host_closed"), ana.state)
        assertNull(server.host)
    }

    @Test
    fun `a server out of reach and a room that is gone both end the attempt with their reason`() = world {
        server.away += "host"
        assertEquals(LinkRoomState.Ended(LinkRoomSession.REASON_UNREACHABLE), host().state)
        assertEquals(LinkRoomState.Ended("not_found"), join("ana").state)
    }

    private companion object {
        val GAME = NetplayOpenPayload(gameIgdbId = 1, gameTitle = "Game", coreId = "gpsp", romHashPrefix = "r", coreHash = "c")
    }
}
