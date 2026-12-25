package com.nendo.argosy.data.netplay

import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import kotlin.random.Random

@OptIn(ExperimentalCoroutinesApi::class)
class NetplayRoomDriverTest {

    private class ToyGame(seed: Int, private val button: Int) : RoomGame {
        private val random = Random(seed)
        private var held = 0
        private var steps = 0L
        private var state = seed.toLong()
        val states = HashMap<Long, Long>()
        val inputs = HashMap<Long, List<Int>>()

        var failingLoads = 0

        override fun save(frame: Long): ByteArray = ByteBuffer.allocate(16).putLong(state).putLong(steps).array()

        override fun load(state: ByteArray, frame: Long): Boolean {
            if (failingLoads > 0) {
                failingLoads--
                return false
            }
            val saved = ByteBuffer.wrap(state)
            this.state = saved.long
            steps = saved.long
            return true
        }

        override fun buttons(): Int {
            if (random.nextInt(5) == 0) held = if (held == 0) button else 0
            return held
        }

        override fun redraw() = Unit

        override fun step(inputs: IntArray) {
            states[steps] = state
            this.inputs[steps] = inputs.toList()
            state = inputs.fold(state * 31 + 1) { total, value -> total * 31 + value }
            steps++
        }
    }

    private class Delivery(val at: Int, val packet: NetplayPacket)

    private inner class Wire(val from: Device, val to: Device) {
        val inbox = mutableListOf<Delivery>()
        val packets = MutableSharedFlow<NetplayPacket>(extraBufferCapacity = 4096)
    }

    private inner class Device(val room: Room, val name: String, isHost: Boolean, seed: Int) : NetplayRoomDriver.Listener {
        val button = 1 shl name.hashCode().mod(16)
        val core = ToyGame(seed, button)
        val lost = mutableListOf<String>()
        val passes = mutableListOf<Pair<String, String>>()
        val seats = mutableListOf<Int?>()
        val waits = mutableListOf<Boolean>()
        val driver = NetplayRoomDriver(
            game = core,
            scope = room.scope,
            self = NetplayRoomDriver.Self(name, isHost, PORTS),
            listener = this,
            framePeriodNanos = 0L
        )

        override fun onSeatChanged(port: Int?) { seats += port }
        override fun onLoaded() = Unit
        override fun onWaiting(isWaiting: Boolean) { waits += isWaiting }
        override fun onLinkLost(userId: String) { lost += userId }
        override fun onPassRequested(fromUserId: String, toUserId: String) { passes += fromUserId to toUserId }
    }

    private inner class Room(val scope: CoroutineScope, seed: Int) {
        val random = Random(seed)
        val devices = mutableListOf<Device>()
        private val wires = mutableListOf<Wire>()
        private var tick = 0
        var arrives: (Random) -> Boolean = { it.nextInt(10) != 0 }
        var delay = 1..5

        fun device(name: String, isHost: Boolean = false) =
            Device(this, name, isHost, seed = random.nextInt()).also { devices += it }

        fun connect(feeder: Device, follower: Device) {
            wires.removeAll { setOf(it.from, it.to) == setOf(feeder, follower) }
            val down = Wire(feeder, follower)
            val up = Wire(follower, feeder)
            wires += listOf(down, up)
            feeder.driver.feed(link(follower.name, sends = down, hears = up))
            follower.driver.follow(link(feeder.name, sends = up, hears = down))
        }

        fun disconnect(one: Device, other: Device) {
            wires.removeAll { setOf(it.from, it.to) == setOf(one, other) }
        }

        private fun link(name: String, sends: Wire, hears: Wire) = object : RoomLink {
            override val userId = name
            override val incoming = hears.packets
            override suspend fun send(packet: NetplayPacket) {
                val copy = requireNotNull(NetplayPacket.deserialize(packet.serialize()))
                if (sends in wires && arrives(random)) sends.inbox += Delivery(tick + random.nextInt(delay.first, delay.last + 1), copy)
            }
            override fun close() = Unit
        }

        suspend fun run(ticks: Int, frozen: Device? = null) = repeat(ticks) {
            for (device in devices) {
                if (device === frozen) continue
                for (wire in wires.filter { it.to === device }) {
                    val due = wire.inbox.filter { it.at <= tick }
                    wire.inbox.removeAll(due)
                    due.forEach { wire.packets.emit(it.packet) }
                }
                device.driver.tick()
            }
            tick++
        }

        fun assertSameGame(label: String, vararg among: Device, least: Int = 200) {
            val decided = among.minOf { it.driver.currentFrame } - NetplayRoomDriver.GUESSED_FRAMES
            val host = among.first()
            for (other in among.drop(1)) {
                val shared = (host.core.states.keys intersect other.core.states.keys).filter { it < decided }
                assertTrue("$label: ${other.name} shared only ${shared.size}", shared.size > least)
                assertNull("$label: ${other.name}", shared.filter { host.core.states[it] != other.core.states[it] }.minOrNull())
            }
        }

        fun pressedOnPort(port: Int, last: Int, on: Device): Set<Int> {
            val decided = on.driver.currentFrame - NetplayRoomDriver.GUESSED_FRAMES
            return (decided - last until decided).mapNotNull { on.core.inputs[it]?.get(port) }.toSet() - 0
        }

        fun stop() = devices.forEach { it.driver.stop() }
    }

    private fun rooms(count: Int = 12, body: suspend Room.(label: String) -> Unit) = runTest(UnconfinedTestDispatcher()) {
        repeat(count) { seed ->
            Room(CoroutineScope(UnconfinedTestDispatcher(testScheduler) + Job()), seed).apply {
                body("seed $seed")
                stop()
            }
        }
    }

    private class Guest(scope: CoroutineScope) {
        val core = ToyGame(seed = 1, button = 1)
        val sent = mutableListOf<NetplayPacket>()
        private val packets = MutableSharedFlow<NetplayPacket>(extraBufferCapacity = 8)
        val driver = NetplayRoomDriver(
            game = core,
            scope = scope,
            self = NetplayRoomDriver.Self("ana", isHost = false, ports = PORTS),
            listener = mockk(relaxed = true),
            framePeriodNanos = 0L
        )

        init {
            driver.follow(object : RoomLink {
                override val userId = "host"
                override val incoming = packets
                override suspend fun send(packet: NetplayPacket) { sent += packet }
                override fun close() = Unit
            })
            driver.tick()
        }

        suspend fun receive(vararg received: NetplayPacket) {
            received.forEach { packets.emit(it) }
            driver.tick()
        }

        fun state(id: Int, frame: Long) =
            NetplayPacket.SnapshotChunk(id, 0, 1, ByteBuffer.allocate(16).putLong(1L).putLong(frame).array(), frame)
    }

    private fun guest(body: suspend Guest.() -> Unit) = runTest(UnconfinedTestDispatcher()) {
        Guest(CoroutineScope(UnconfinedTestDispatcher(testScheduler) + Job())).apply {
            body()
            driver.stop()
        }
    }

    @Test
    fun `two players on a bad connection see the same game`() = rooms { label ->
        val (host, ana) = pair()
        run(1500)

        assertSameGame(label, host, ana, least = 1000)
        assertEquals(label, setOf(host.button), pressedOnPort(0, 400, on = ana))
        assertEquals(label, setOf(ana.button), pressedOnPort(1, 400, on = host))
        assertTrue("$label: host at ${host.driver.currentFrame}", host.driver.currentFrame > 1300)
    }

    @Test
    fun `four players and two spectators see the same game`() = rooms(6) { label ->
        val host = device("host", isHost = true)
        val guests = listOf("ana", "ben", "cat", "dan", "eve").map { device(it) }
        host.driver.setSeats(mapOf(0 to "host"))
        guests.forEach { connect(host, it) }
        run(100)
        host.driver.setSeats(mapOf(0 to "host", 1 to "ana", 2 to "ben", 3 to "cat"))
        run(1500)

        assertSameGame(label, host, *guests.toTypedArray(), least = 1000)
        guests.take(3).forEachIndexed { index, guest ->
            assertEquals("$label ${guest.name}", setOf(guest.button), pressedOnPort(index + 1, 300, on = guests.last()))
        }
        assertEquals(label, listOf(null, null), guests.drop(3).map { it.driver.heldPort })
    }

    @Test
    fun `somebody can join while others play`() = rooms { label ->
        val (host, ana) = pair()
        run(600)
        val ben = device("ben")
        connect(host, ben)
        run(200)
        host.driver.setSeats(mapOf(0 to "host", 1 to "ana", 2 to "ben"))
        run(800)

        assertSameGame(label, host, ana, ben)
        assertEquals(label, setOf(ben.button), pressedOnPort(2, 300, on = ana))
    }

    @Test
    fun `a controller goes to a spectator and back without the game splitting`() = rooms { label ->
        val (host, ana) = pair()
        val ben = device("ben")
        connect(host, ben)
        run(400)
        repeat(3) { round ->
            host.driver.setSeats(mapOf(0 to "host", 1 to "ben"))
            run(400)
            assertEquals("$label round $round", listOf(null, 1), listOf(ana, ben).map { it.driver.heldPort })
            assertEquals("$label round $round", setOf(ben.button), pressedOnPort(1, 200, on = ana))
            host.driver.setSeats(mapOf(0 to "host", 1 to "ana"))
            run(400)
            assertEquals("$label round $round", listOf(1, null), listOf(ana, ben).map { it.driver.heldPort })
        }
        assertSameGame(label, host, ana, ben)
    }

    @Test
    fun `the host can hand over the only controller, spectate and take it back`() = rooms { label ->
        val host = device("host", isHost = true)
        val ana = device("ana")
        host.driver.setSeats(mapOf(0 to "host"))
        connect(host, ana)
        run(300)
        host.driver.setSeats(mapOf(0 to "ana"))
        run(600)
        assertEquals(label, listOf(null, 0), listOf(host, ana).map { it.driver.heldPort })
        assertEquals(label, setOf(ana.button), pressedOnPort(0, 300, on = host))
        host.driver.setSeats(mapOf(0 to "host"))
        run(600)

        assertEquals(label, listOf(0, null), listOf(host, ana).map { it.driver.heldPort })
        assertEquals(label, setOf(host.button), pressedOnPort(0, 300, on = ana))
        assertSameGame(label, host, ana)
    }

    @Test
    fun `the game goes on when a player leaves`() = rooms { label ->
        val (host, ana) = pair()
        val ben = device("ben")
        connect(host, ben)
        run(200)
        host.driver.setSeats(mapOf(0 to "host", 1 to "ana", 2 to "ben"))
        run(400)
        ana.driver.stop()
        devices -= ana
        host.driver.setSeats(mapOf(0 to "host", 2 to "ben"))
        host.driver.unlink("ana")
        val before = host.driver.currentFrame
        run(600)

        assertTrue(label, host.driver.currentFrame > before + 500)
        assertSameGame(label, host, ben)
        assertEquals(label, emptySet<Int>(), pressedOnPort(1, 300, on = ben))
    }

    @Test
    fun `a player who comes back on a new connection goes on where they were`() = rooms { label ->
        val (host, ana) = pair()
        run(400)
        disconnect(host, ana)
        run(120)
        connect(host, ana)
        host.driver.setSeats(mapOf(0 to "host", 1 to "ana"))
        run(800)

        assertSameGame(label, host, ana)
        assertEquals(label, 1, ana.driver.heldPort)
        assertEquals(label, setOf(ana.button), pressedOnPort(1, 300, on = host))
    }

    @Test
    fun `a guest who comes back finds a host who started over`() = rooms { label ->
        val (host, ana) = pair()
        run(900)
        disconnect(host, ana)
        host.driver.stop()
        devices -= host
        run(60)
        val again = device("host", isHost = true)
        again.driver.setSeats(mapOf(0 to "host"))
        connect(again, ana)
        run(100)
        ana.core.states.clear()
        again.driver.setSeats(mapOf(0 to "host", 1 to "ana"))
        run(700)

        assertEquals(label, 1, ana.driver.heldPort)
        assertSameGame(label, again, ana)
        assertEquals(label, setOf(ana.button), pressedOnPort(1, 300, on = again))
    }

    @Test
    fun `a spectator can get the game from another guest`() = rooms { label ->
        val (host, ana) = pair()
        run(200)
        val ben = device("ben")
        connect(ana, ben)
        run(900)

        assertSameGame(label, host, ana, ben)
    }

    @Test
    fun `a frozen spectator holds nobody up and catches up`() = rooms { label ->
        val (host, ana) = pair()
        val ben = device("ben")
        connect(host, ben)
        run(300)
        val before = host.driver.currentFrame
        run(300, frozen = ben)
        assertTrue(label, host.driver.currentFrame > before + 250)
        run(600)
        assertEquals(label, emptyList<Boolean>(), host.waits)
        run(120, frozen = ana)
        assertEquals(label, listOf(true), host.waits)
        run(300)
        assertEquals(label, listOf(true, false), host.waits)

        assertTrue(label, host.driver.currentFrame - ben.driver.currentFrame < 60)
        assertSameGame(label, host, ana, ben)
    }

    @Test
    fun `only the holder's request to pass on a controller reaches the host as asked`() = rooms(1) { label ->
        val (host, ana) = pair()
        arrives = { true }
        run(50)
        ana.driver.passTo("ben")
        run(20)

        assertEquals(label, listOf("ana" to "ben"), host.passes)
    }

    @Test
    fun `state checks are kept only for frames near the one being played`() = guest {
        val furthest = RoomTimeline.KEPT_FRAMES
        receive(*listOf(60L, furthest, furthest + 60, Long.MAX_VALUE).map { NetplayPacket.DesyncCheck(it, 1L) }.toTypedArray())

        assertEquals(setOf(60L, furthest), driver.storedChecksForTest())
    }

    @Test
    fun `a guest whose rollback fails asks for the state and goes on from it`() = guest {
        receive(state(id = 0, frame = 0), RoomPacket.Seat(1, port = 1, from = 0, sole = LongRange.EMPTY))
        repeat(3) { driver.tick() }
        sent.clear()
        core.failingLoads = Int.MAX_VALUE
        val decided = RoomFrame().apply { for (port in 0 until PORTS) this[port] = 5 }
        receive(RoomPacket.Inputs(from = 0, ack = 0, live = 4, frames = listOf(decided)))
        repeat(6) { driver.tick() }
        assertTrue(sent.toString(), RoomPacket.Ready(null) in sent)

        core.failingLoads = 0
        receive(state(id = 1, frame = 40))
        assertEquals(41L, driver.currentFrame)
        sent.clear()
        repeat(12) { driver.tick() }
        assertTrue(sent.toString(), sent.none { it is RoomPacket.Ready })
    }

    @Test
    fun `a host whose rollback fails still gives its game to the others`() = rooms { label ->
        val (host, ana) = pair()
        host.core.failingLoads = 1
        run(500)
        assertEquals(label, 0, host.core.failingLoads)
        listOf(host, ana).forEach { it.core.states.clear() }
        run(400)

        assertSameGame(label, host, ana)
    }

    @Test(timeout = 30_000)
    fun `a controller held since the start is taken up far into a match`() = guest {
        val far = 1L shl 31
        receive(state(id = 0, frame = far), RoomPacket.Seat(1, port = 1, from = 0, sole = LongRange.EMPTY))

        assertEquals(1, driver.heldPort)
        assertEquals(far + 1, driver.currentFrame)
    }

    @Test
    fun `a state from a frame no match reaches is refused`() = guest {
        val last = NetplaySecurityBounds.MAX_SNAPSHOT_FRAME
        listOf(-1L, last + 1, Long.MAX_VALUE).forEachIndexed { id, frame ->
            receive(state(id, frame))
            assertEquals("frame $frame", 0L, driver.currentFrame)
        }

        receive(state(id = 3, frame = last))
        assertEquals(last, driver.currentFrame)
    }

    @Test
    fun `room packets read back as they were sent`() {
        val frame = RoomFrame().apply { this[0] = 5; this[7] = -1 }
        listOf(
            RoomPacket.Inputs(9, 8, 7, listOf(frame, RoomFrame())),
            RoomPacket.Ready(null), RoomPacket.Ready(12),
            RoomPacket.Seat(3, null, 4, LongRange.EMPTY), RoomPacket.Seat(3, 2, 4, 5L..6L),
            RoomPacket.SeatAck(3), RoomPacket.PassTo("some-id")
        ).forEach { assertEquals(it, NetplayPacket.deserialize(it.serialize())) }
    }

    private suspend fun Room.pair(): Pair<Device, Device> {
        val host = device("host", isHost = true)
        val ana = device("ana")
        host.driver.setSeats(mapOf(0 to "host"))
        connect(host, ana)
        run(60)
        host.driver.setSeats(mapOf(0 to "host", 1 to "ana"))
        run(120)
        return host to ana
    }

    private companion object {
        const val PORTS = 4
    }
}
