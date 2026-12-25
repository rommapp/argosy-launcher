package com.nendo.argosy.data.netplay

import com.swordfish.libretrodroid.GLRetroView
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetSocketAddress
import java.nio.ByteBuffer
import kotlin.random.Random

@OptIn(ExperimentalCoroutinesApi::class)
class NetplayRewindTest {

    private class ToyCore(private val presses: () -> Int) : LibretroNetplayOps {
        var state = 1L
        var steps = 0L
        var rewinds = 0
        val history = HashMap<Long, Long>()
        private val ports = IntArray(2)

        val view = mockk<GLRetroView>(relaxed = true).also { view ->
            every { view.serializeState() } answers {
                ByteBuffer.allocate(16).putLong(state).putLong(steps).array()
            }
            every { view.unserializeState(any()) } answers {
                val saved = ByteBuffer.wrap(firstArg<ByteArray>())
                state = saved.long
                steps = saved.long
                rewinds++
                true
            }
        }

        override fun setInputPortState(port: Int, bitmask: Int) {
            ports[port] = bitmask
        }

        override fun getInputPortBitmask(port: Int): Int = presses()
        override fun renderFrameOnly() = Unit

        override fun stepForNetplay(retroView: GLRetroView) {
            history[steps] = state
            state = (state * 31 + ports[0] + 1) * 31 + ports[1]
            steps++
        }
    }

    private class Delivery(val at: Int, val packet: NetplayPacket)

    private class Player(scope: TestScope, port: Int, random: Random, repeats: Int) {
        private var held = 0
        val core = ToyCore {
            if (random.nextInt(5) == 0) held = random.nextInt(256)
            held
        }
        val inbox = mutableListOf<Delivery>()
        val sent = mutableListOf<NetplayPacket>()
        val packets = MutableSharedFlow<NetplayTransport.Incoming>(extraBufferCapacity = 256)
        private val transport = mockk<NetplayTransport>(relaxed = true).also { transport ->
            every { transport.incomingPackets } returns packets.asSharedFlow()
            coEvery { transport.send(any(), any()) } answers {
                val packet = secondArg<NetplayPacket>()
                sent += (packet as? NetplayPacket.FrameInput)
                    ?.let { it.copy(redundant = it.redundant.take(repeats)) }
                    ?: packet
            }
        }
        val driver = NetplayPeerDriver(
            retroView = core.view,
            transport = transport,
            initialPeerAddress = PEER,
            peerUserId = "peer",
            localPort = port,
            remotePort = 1 - port,
            scope = CoroutineScope(UnconfinedTestDispatcher(scope.testScheduler) + Job()),
            onSessionEnd = {},
            desyncCheckInterval = 0,
            libretroOps = core,
            framePeriodNanos = 0L
        )

        suspend fun receive(packet: NetplayPacket) = packets.emit(NetplayTransport.Incoming(PEER, packet))
    }

    private suspend fun TestScope.match(
        seed: Int,
        guestRepeats: Int = Int.MAX_VALUE,
        arrives: (tick: Int, toHost: Boolean, random: Random) -> Boolean
    ): Pair<Player, Player> {
        val random = Random(seed)
        val host = Player(this, 0, random, Int.MAX_VALUE)
        val guest = Player(this, 1, random, guestRepeats)
        for (player in listOf(host, guest)) {
            player.receive(NetplayPacket.FrameInput(-1, 0, 0, 0))
        }
        for (tick in 0 until TICKS) {
            for ((me, other) in listOf(host to guest, guest to host)) {
                val due = me.inbox.filter { it.at <= tick }
                me.inbox.removeAll(due)
                due.forEach { me.receive(it.packet) }
                me.driver.tick()
                me.sent.filter { arrives(tick, other === host, random) }
                    .mapTo(other.inbox) { Delivery(tick + random.nextInt(1, 6), it) }
                me.sent.clear()
            }
        }
        host.driver.stop()
        guest.driver.stop()
        return host to guest
    }

    private fun assertInStep(seed: Int, players: Pair<Player, Player>, atLeast: Long) {
        val (host, guest) = players
        val settled = minOf(host.driver.currentFrame, guest.driver.currentFrame) - 2 * NetplayPeerDriver.DEFAULT_ROLLBACK_WINDOW
        assertTrue("seed $seed only reached $settled", settled >= atLeast)
        val firstSplit = (0 until settled).firstOrNull { host.core.history[it] != guest.core.history[it] }
        assertEquals("seed $seed", null, firstSplit)
        assertTrue(host.core.rewinds + guest.core.rewinds > 0)
    }

    @Test
    fun `late presses leave both games in the same state`() = runTest(UnconfinedTestDispatcher()) {
        repeat(20) { seed -> assertInStep(seed, match(seed) { _, _, _ -> true }, atLeast = 500) }
    }

    @Test
    fun `a connection that goes quiet for a third of a second leaves both games in the same state`() =
        runTest(UnconfinedTestDispatcher()) {
            repeat(20) { seed ->
                val players = match(seed) { tick, toHost, _ -> !(toHost && tick % 60 in 20..40) }
                assertInStep(seed, players, atLeast = 300)
            }
        }

    @Test
    fun `packets lost in both directions leave both games in the same state`() =
        runTest(UnconfinedTestDispatcher()) {
            repeat(20) { seed ->
                val players = match(seed) { tick, _, random -> tick % 90 !in 30..55 && random.nextInt(3) != 0 }
                assertInStep(seed, players, atLeast = 200)
            }
        }

    @Test
    fun `a guest that repeats only three presses does not freeze the match`() = runTest(UnconfinedTestDispatcher()) {
        val (host, guest) = match(seed = 1, guestRepeats = 3) { tick, toHost, _ -> !(toHost && tick % 60 in 20..40) }
        assertTrue("host at ${host.driver.currentFrame}", host.driver.currentFrame > 300)
        assertTrue("guest at ${guest.driver.currentFrame}", guest.driver.currentFrame > 300)
    }

    private companion object {
        val PEER = InetSocketAddress("127.0.0.1", 50001)
        const val TICKS = 600
    }
}
