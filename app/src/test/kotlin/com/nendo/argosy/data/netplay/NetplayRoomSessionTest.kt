package com.nendo.argosy.data.netplay

import com.nendo.argosy.data.social.ArgosSocialService
import com.nendo.argosy.data.social.NetplayOpenPayload
import com.nendo.argosy.data.social.NetplayRoomSize
import com.nendo.argosy.data.social.NetplaySessionMode
import com.nendo.argosy.data.social.NetplaySessionState
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NetplayRoomSessionTest {

    private class CountingGame(private val button: Int) : RoomGame {
        var state = 0L
        val pressed = ArrayDeque<List<Int>>()
        override fun save(frame: Long): ByteArray = state.toString().toByteArray()
        override fun load(state: ByteArray, frame: Long): Boolean {
            this.state = String(state).toLong()
            return true
        }
        override fun buttons(): Int = button
        override fun redraw() = Unit
        override fun step(inputs: IntArray) {
            state = inputs.fold(state * 31 + 1) { total, value -> total * 31 + value }
            pressed += inputs.toList()
            if (pressed.size > 200) pressed.removeFirst()
        }
    }

    private class Wires {
        private val waiting = HashMap<String, CompletableDeferred<Pair<MutableSharedFlow<NetplayPacket>, MutableSharedFlow<NetplayPacket>>>>()
        val broken = HashSet<Set<String>>()

        suspend fun connect(self: String, call: RoomCall): RoomConnected? {
            if (setOf(self, call.userId) in broken) return null
            val id = "${call.attempt.connectionId}/${call.attempt.attempt}"
            val first = waiting[id]
            val (mine, theirs) = if (first != null) {
                val pair = pipe() to pipe()
                first.complete(pair.second to pair.first)
                pair
            } else {
                CompletableDeferred<Pair<MutableSharedFlow<NetplayPacket>, MutableSharedFlow<NetplayPacket>>>().also { waiting[id] = it }.await()
            }
            return RoomConnected(link(self, call.userId, mine, theirs), NetplayMeasuredLink(20, 2, "host"))
        }

        private fun pipe() = MutableSharedFlow<NetplayPacket>(extraBufferCapacity = 4096)

        private fun link(self: String, other: String, mine: MutableSharedFlow<NetplayPacket>, theirs: MutableSharedFlow<NetplayPacket>) =
            object : RoomLink {
                override val userId = other
                override val incoming = mine
                override suspend fun send(packet: NetplayPacket) {
                    if (setOf(self, other) !in broken) theirs.emit(packet)
                }
                override fun close() = Unit
            }
    }

    private inner class Player(val name: String, private val world: World) : RoomStage {
        val button = 1 shl name.hashCode().mod(12)
        override val game = CountingGame(button)
        var driver: NetplayDriver? = null
        private val social = mockk<ArgosSocialService> {
            every { sessionMessages } returns world.server.device(name)
            every { sendText(any()) } answers { world.server.receive(name, firstArg()) }
        }
        val session = NetplayRoomSession(
            messages = NetplayRoomLink(social),
            connector = { call -> world.wires.connect(name, call) },
            stage = this,
            selfId = { name },
            scope = world.newScope(),
            gameScope = world.newScope()
        )

        override suspend fun begin(driver: NetplayDriver, isHost: Boolean) { this.driver = driver }
        override fun end() { driver = null }

        val state get() = session.sessionState.value
        val port get() = (session.currentDriver() as? NetplayRoomDriver)?.heldPort
    }

    private inner class World(private val test: TestScope) {
        val server = FakeRoomServer()
        val wires = Wires()
        val players = mutableListOf<Player>()

        fun newScope() = CoroutineScope(UnconfinedTestDispatcher(test.testScheduler) + Job())

        fun player(name: String) = Player(name, this).also { players += it }

        suspend fun host(name: String = "host", seats: Int = 2, mode: NetplaySessionMode = NetplaySessionMode.OPEN): Player =
            player(name).also {
                it.session.sessionMode = mode
                it.session.size = NetplayRoomSize(seats, 4)
                assertTrue(it.session.openServer(GAME, seats).isSuccess)
            }

        fun join(name: String, spectates: Boolean = false): Player = player(name).also {
            it.session.prefersSpectating = spectates
            test.launch(UnconfinedTestDispatcher(test.testScheduler)) { it.session.joinSession("room-1", "host") }
        }

        fun close() = players.forEach { it.session.shutdown() }
    }

    private fun world(body: suspend World.() -> Unit) = runTest(UnconfinedTestDispatcher()) {
        World(this).apply {
            body()
            close()
        }
    }

    private fun World.settle() = playFor(1500)

    private fun World.playFor(millis: Long) {
        val end = System.currentTimeMillis() + millis
        while (System.currentTimeMillis() < end) {
            players.forEach { it.driver?.tick() }
            Thread.sleep(2)
        }
    }

    @Test
    fun `two people open, join and play, and the room stays when one leaves`() = world {
        val host = host()
        assertEquals(NetplaySessionState.Waiting("room-1", "Game"), host.state)
        assertNull(host.driver)

        val ana = join("ana")
        settle()
        assertEquals(NetplaySessionState.Connected("room-1", "ana"), host.state)
        assertEquals(NetplaySessionState.Connected("room-1", "host"), ana.state)
        assertEquals(listOf(0, 1), listOf(host.port, ana.port))
        assertEquals(listOf(host.button, ana.button, 0, 0), host.game.pressed.last())
        assertNull(ana.session.seat.value)

        ana.session.leaveSession()
        assertEquals(NetplaySessionState.Idle, ana.state)
        assertEquals(NetplaySessionState.Waiting("room-1", "Game"), host.state)
        assertNull(host.driver)

        host.session.closeServer()
        assertEquals(NetplaySessionState.Idle, host.state)
        assertNull(server.host)
    }

    @Test
    fun `a third person spectates, from the host only, and trades places with a player`() = world {
        val host = host()
        val ana = join("ana")
        settle()
        val ben = join("ben")
        settle()

        assertEquals(NetplaySeat.SPECTATING, ben.session.seat.value)
        assertEquals(NetplaySeat.PLAYING, host.session.seat.value)
        assertEquals(listOf("host"), server.connections.filter { it.taker == "ben" }.map { it.giver })

        ana.session.passTo("ben")
        settle()
        assertEquals(listOf(0, null, 1), listOf(host, ana, ben).map { it.port })
        assertEquals(NetplaySeat.SPECTATING, ana.session.seat.value)
        assertEquals(listOf(host.button, ben.button, 0, 0), ana.game.pressed.last())
    }

    @Test
    fun `with one controller the host can pass it on and take it back`() = world {
        val host = host(seats = 1)
        val ana = join("ana")
        settle()
        assertEquals(NetplaySeat.SPECTATING, ana.session.seat.value)

        host.session.passController()
        settle()
        assertEquals(listOf(null, 0), listOf(host.port, ana.port))
        assertEquals(listOf(ana.button, 0, 0, 0), host.game.pressed.last())

        host.session.takeController()
        settle()
        assertEquals(listOf(0, null), listOf(host.port, ana.port))
    }

    @Test
    fun `the last player leaving gives the controller back to the host`() = world {
        val host = host(seats = 1)
        val ana = join("ana")
        val ben = join("ben")
        settle()
        host.session.passTo("ana")
        settle()
        ana.session.leaveSession()
        settle()

        assertEquals(listOf(0, null), listOf(host.port, ben.port))
        assertEquals(listOf(host.button, 0, 0, 0), ben.game.pressed.last())
    }

    @Test
    fun `a private room asks the host first`() = world {
        val host = host(mode = NetplaySessionMode.PRIVATE)
        val ana = join("ana")
        assertEquals("ana", host.session.joinRequestQueue.value.single().fromUserId)

        host.session.acceptJoin("ana")
        settle()
        assertEquals(NetplaySessionState.Connected("room-1", "host"), ana.state)

        val ben = join("ben")
        host.session.declineJoin("ben")
        assertEquals(NetplaySessionState.Error("host_declined"), ben.state)
        assertTrue(host.session.joinRequestQueue.value.isEmpty())
    }

    @Test
    fun `a match goes on while the server is out of reach, and the room comes back after`() = world {
        val host = host()
        val ana = join("ana")
        settle()
        server.away += "ana"
        val before = ana.game.state
        settle()
        server.signIn("ana")

        assertTrue(ana.game.state != before)
        assertEquals(NetplaySessionState.Connected("room-1", "host"), ana.state)
        assertEquals(NetplaySessionState.Connected("room-1", "ana"), host.state)
    }

    @Test
    fun `a room that ended while away is closed on return`() = world {
        val host = host()
        val ana = join("ana")
        settle()
        server.away += "ana"
        server.removePlace("ana", "disconnected")
        server.signIn("ana")

        assertEquals(NetplaySessionState.Error("disconnected"), ana.state)
        assertNull(ana.driver)
        assertEquals(NetplaySessionState.Waiting("room-1", "Game"), host.state)
    }

    @Test
    fun `a guest who can't connect is told, and the host goes on waiting`() = world {
        val host = host()
        wires.broken += setOf("host", "ana")
        val ana = join("ana")

        assertEquals(NetplaySessionState.Error("connection_failed"), ana.state)
        assertEquals(NetplaySessionState.Waiting("room-1", "Game"), host.state)
    }

    @Test
    fun `only the host can remove somebody, who is told and stops playing`() = world {
        val host = host()
        val ana = join("ana")
        settle()

        ana.session.remove("host")
        assertTrue(server.sent.none { (_, message) -> message.getString("type") == "netplay_kick" })
        assertEquals(NetplaySessionState.Connected("room-1", "ana"), host.state)

        host.session.remove("ana")
        assertEquals(NetplaySessionState.Error("kicked_by_host"), ana.state)
        assertNull(ana.driver)
        assertEquals(NetplaySessionState.Waiting("room-1", "Game"), host.state)
        assertNull(host.driver)
    }

    @Test
    fun `the server is told to hide a room only when it is hidden`() = world {
        for (isHidden in listOf(true, false)) {
            val host = player("host-$isHidden")
            host.session.isHidden = isHidden
            assertTrue(host.session.openServer(GAME, 2).isSuccess)

            val opened = server.sent.last { (_, message) -> message.getString("type") == "netplay_open" }.second
            assertEquals(isHidden, opened.getJSONObject("payload").optBoolean("hidden"))
            host.session.closeServer()
        }
    }

    @Test
    fun `a full room refuses with its reason`() = world {
        val host = player("host")
        host.session.size = NetplayRoomSize(2, 0)
        host.session.openServer(GAME, 2)
        join("ana")

        assertEquals(NetplaySessionState.Error("session_full"), join("ben").state)
    }

    private companion object {
        val GAME = NetplayOpenPayload(gameIgdbId = 1, gameTitle = "Game", coreId = "snes9x", romHashPrefix = "r", coreHash = "c")
    }
}
