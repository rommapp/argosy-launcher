package com.nendo.argosy.data.netplay

import com.nendo.argosy.util.Logger
import com.swordfish.libretrodroid.GLRetroView
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import io.mockk.verify
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetSocketAddress
import java.nio.ByteBuffer
import kotlin.random.Random

@OptIn(ExperimentalCoroutinesApi::class)
class NetplaySeatDriverTest {

    private class ToyCore(seed: Int, private val button: Int) : LibretroNetplayOps {
        private val random = Random(seed)
        private var held = 0
        private var port = 0
        private var steps = 0L
        var state = seed.toLong()
        val history = HashMap<Long, Long>()
        val pressed = HashMap<Long, Int>()

        val view = mockk<GLRetroView>(relaxed = true).also { view ->
            every { view.serializeState() } answers {
                ByteBuffer.allocate(16).putLong(state).putLong(steps).array()
            }
            every { view.unserializeState(any()) } answers {
                val saved = ByteBuffer.wrap(firstArg<ByteArray>())
                state = saved.long
                steps = saved.long
                true
            }
        }

        override fun getInputPortBitmask(port: Int): Int {
            if (random.nextInt(5) == 0) held = if (held == 0) button else 0
            return held
        }

        override fun setInputPortState(port: Int, bitmask: Int) {
            if (port == 0) this.port = bitmask
        }

        override fun renderFrameOnly() = Unit

        override fun stepForNetplay(retroView: GLRetroView) {
            history[steps] = state
            pressed[steps] = port
            state = state * 31 + port + 1
            steps++
        }
    }

    private class Delivery(val at: Int, val packet: NetplayPacket)

    private class Device(scope: TestScope, val isHost: Boolean, seed: Int) {
        val core = ToyCore(seed, button = if (isHost) HOST_BUTTON else GUEST_BUTTON)
        val inbox = mutableListOf<Delivery>()
        val sent = mutableListOf<NetplayPacket>()
        val packets = MutableSharedFlow<NetplayTransport.Incoming>(extraBufferCapacity = 1024)
        var ended: String? = null
        private val transport = mockk<NetplayTransport>(relaxed = true).also { transport ->
            every { transport.incomingPackets } returns packets.asSharedFlow()
            coEvery { transport.send(any(), any()) } answers {
                sent += requireNotNull(NetplayPacket.deserialize(secondArg<NetplayPacket>().serialize()))
            }
        }
        val driver = NetplaySeatDriver(
            retroView = core.view,
            transport = transport,
            initialPeerAddress = PEER,
            scope = CoroutineScope(UnconfinedTestDispatcher(scope.testScheduler) + Job()),
            isHost = isHost,
            onSessionEnd = { ended = it },
            libretroOps = core,
            framePeriodNanos = 0L
        )

        suspend fun receive(packet: NetplayPacket) = packets.emit(NetplayTransport.Incoming(PEER, packet))
    }

    private class Match(scope: TestScope, seed: Int) {
        val random = Random(seed)
        val host = Device(scope, isHost = true, seed = seed + 1)
        val guest = Device(scope, isHost = false, seed = seed + 1000)
        private var tick = 0

        suspend fun run(
            ticks: Int,
            frozen: Device? = null,
            arrives: (Random) -> Boolean = { true }
        ) {
            repeat(ticks) {
                for ((me, other) in listOf(host to guest, guest to host)) {
                    if (me === frozen) continue
                    val due = me.inbox.filter { it.at <= tick }
                    me.inbox.removeAll(due)
                    due.forEach { me.receive(it.packet) }
                    me.driver.tick()
                    me.sent.filter { arrives(random) }
                        .mapTo(other.inbox) { Delivery(tick + random.nextInt(1, 6), it) }
                    me.sent.clear()
                }
                tick++
            }
        }

        fun assertSameGame(label: String) {
            val shared = host.core.history.keys intersect guest.core.history.keys
            assertTrue("$label shared only ${shared.size}", shared.size > 200)
            val split = shared.filter { host.core.history[it] != guest.core.history[it] }.minOrNull()
            assertEquals(label, null, split)
        }

        fun stop() {
            host.driver.stop()
            guest.driver.stop()
        }
    }

    private fun match(seeds: Int = 10, body: suspend Match.(seed: Int) -> Unit) = runTest(UnconfinedTestDispatcher()) {
        repeat(seeds) { seed ->
            Match(this@runTest, seed).apply {
                body(seed)
                stop()
            }
        }
    }

    @Test
    fun `a spectator joining mid-game sees the same game`() = match { seed ->
        run(300)
        run(600)
        assertSameGame("seed $seed")
        assertTrue(guest.driver.currentFrame > 800)
    }

    @Test
    fun `lost packets never split the two games`() = match { seed ->
        run(1200) { it.nextInt(3) != 0 }
        run(100)
        assertSameGame("seed $seed")
        assertTrue(guest.driver.currentFrame > 1100)
    }

    @Test
    fun `passing the controller back and forth keeps one game and one player`() = match { seed ->
        run(200)
        repeat(10) { round ->
            val holder = if (host.driver.holdsSeat) host else guest
            holder.driver.passSeat()
            run(120) { it.nextInt(5) != 0 }
            assertFalse("seed $seed round $round", holder.driver.holdsSeat)
            assertTrue("seed $seed round $round", host.driver.holdsSeat != guest.driver.holdsSeat)
        }
        run(100)
        assertSameGame("seed $seed")
        val buttons = host.core.pressed.values.toSet()
        assertEquals(setOf(0, HOST_BUTTON, GUEST_BUTTON), buttons)
    }

    @Test
    fun `the host can take the controller back`() = match { seed ->
        run(200)
        host.driver.passSeat()
        run(60)
        assertTrue(guest.driver.holdsSeat)

        host.driver.takeSeat()
        run(120) { it.nextInt(3) != 0 }

        assertTrue("seed $seed", host.driver.holdsSeat)
        assertFalse("seed $seed", guest.driver.holdsSeat)
        run(200)
        assertSameGame("seed $seed")
    }

    @Test
    fun `a guest cannot take the controller`() = match(seeds = 1) {
        run(200)
        guest.driver.takeSeat()
        run(120)
        assertTrue(host.driver.holdsSeat)
        assertFalse(guest.driver.holdsSeat)
    }

    @Test
    fun `a frozen spectator never holds up the player and catches up`() = match { seed ->
        run(200)
        val before = host.driver.currentFrame
        run(300, frozen = guest)
        assertEquals("seed $seed", before + 300, host.driver.currentFrame)
        run(400)
        assertSameGame("seed $seed")
        val behind = host.driver.currentFrame - guest.driver.currentFrame
        assertTrue("seed $seed is $behind frames behind", behind < 25)
    }

    @Test
    fun `a spectator gone longer than the kept frames gets a new state`() = match { seed ->
        run(200)
        guest.inbox.clear()
        run(NetplaySeatDriver.KEPT_FRAMES.toInt() + 300) { false }
        run(500)
        assertSameGame("seed $seed")
        assertTrue("seed $seed", host.driver.currentFrame - guest.driver.currentFrame < 60)
    }

    @Test
    fun `a spectator whose game differs is given the player's state`() = match { seed ->
        run(300)
        guest.core.state += 1
        run(400)
        val latest = guest.driver.currentFrame - 1
        assertEquals("seed $seed", host.core.history[latest], guest.core.history[latest])
    }

    @Test
    fun `a state the core can't save is logged and never sent`() = match(seeds = 1) {
        val logged = mutableListOf<String>()
        mockkObject(Logger)
        every { Logger.warn("NetplaySeatDriver", any(), any()) } answers { logged += secondArg<String>() }
        try {
            every { host.core.view.serializeState() } returns ByteArray(0)
            run(50)
        } finally {
            unmockkObject(Logger)
        }

        assertEquals(1, logged.size)
        assertTrue(logged.single(), logged.single().startsWith("couldn't save the state at frame "))
        verify(exactly = 0) { guest.core.view.unserializeState(any()) }
    }

    @Test
    fun `buttons and states from a spectator are ignored`() = match(seeds = 1) {
        run(200)
        val frame = host.driver.currentFrame
        host.receive(NetplayPacket.FrameInput(frame, 0, GUEST_BUTTON, frame, listOf(frame + 1 to GUEST_BUTTON)))
        host.receive(NetplayPacket.SnapshotChunk(99, 0, 1, ByteArray(16), frame + 5))
        run(200)
        assertFalse(GUEST_BUTTON in host.core.pressed.values)
        assertSameGame("ignored")
    }

    @Test
    fun `a host who passed the controller on ignores a state it doesn't need`() = match { seed ->
        run(200)
        host.driver.passSeat()
        run(60)
        assertFalse("seed $seed", host.driver.holdsSeat)

        val frame = host.driver.currentFrame + 5
        val state = ByteBuffer.allocate(16).putLong(1234L).putLong(frame).array()
        host.receive(NetplayPacket.SnapshotChunk(99, 0, 1, state, frame))
        run(200)

        verify(exactly = 0) { host.core.view.unserializeState(any()) }
        assertSameGame("seed $seed")
    }

    @Test
    fun `a host who spectates and is gone longer than the kept frames gets a new state`() = match { seed ->
        run(200)
        host.driver.passSeat()
        run(60)
        assertTrue("seed $seed", guest.driver.holdsSeat)

        host.inbox.clear()
        run(NetplaySeatDriver.KEPT_FRAMES.toInt() + 300) { false }
        run(500)

        verify(atLeast = 1) { host.core.view.unserializeState(any()) }
        assertSameGame("seed $seed")
        assertTrue("seed $seed", guest.driver.currentFrame - host.driver.currentFrame < 60)
    }

    private companion object {
        val PEER = InetSocketAddress("127.0.0.1", 50001)
        const val HOST_BUTTON = 1
        const val GUEST_BUTTON = 2
    }
}
