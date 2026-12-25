package com.nendo.argosy.data.netplay

import com.swordfish.libretrodroid.GLRetroView
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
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

    private class ToyCore : LibretroNetplayOps {
        var state = 1L
        var rewinds = 0
        private val ports = IntArray(2)

        override fun setInputPortState(port: Int, bitmask: Int) {
            ports[port] = bitmask
        }

        override fun getInputPortBitmask(port: Int): Int = 0
        override fun stepForNetplay(retroView: GLRetroView) = step(ports[1])
        override fun renderFrameOnly() = Unit

        fun step(remoteInput: Int) {
            state = state * 31 + remoteInput + 1
        }
    }

    private fun taps(random: Random): List<Int> = buildList {
        while (size < FRAMES) {
            repeat(random.nextInt(1, 12)) { add(0) }
            val button = 1 shl random.nextInt(8)
            repeat(random.nextInt(2, 8)) { add(button) }
        }
    }.take(FRAMES) + List(SETTLE_FRAMES) { 0 }

    @Test
    fun `quick taps that arrive late end in the same state as if they had been on time`() =
        runTest(UnconfinedTestDispatcher()) {
            repeat(20) { seed ->
                val random = Random(seed)
                val taps = taps(random)
                val core = ToyCore()
                val view = mockk<GLRetroView>(relaxed = true)
                every { view.serializeState() } answers { ByteBuffer.allocate(8).putLong(core.state).array() }
                every { view.unserializeState(any()) } answers {
                    core.state = ByteBuffer.wrap(firstArg<ByteArray>()).long
                    core.rewinds++
                    true
                }
                val packets = MutableSharedFlow<NetplayTransport.Incoming>(extraBufferCapacity = 256)
                val transport = mockk<NetplayTransport>(relaxed = true)
                every { transport.incomingPackets } returns packets.asSharedFlow()
                val driver = NetplayPeerDriver(
                    retroView = view,
                    transport = transport,
                    initialPeerAddress = PEER,
                    peerUserId = "peer",
                    localPort = 0,
                    remotePort = 1,
                    scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler) + Job()),
                    onSessionEnd = {},
                    inputDelay = 0,
                    desyncCheckInterval = 0,
                    libretroOps = core,
                    framePeriodNanos = 0L
                )
                suspend fun receive(frame: Int) = packets.emit(
                    NetplayTransport.Incoming(
                        PEER,
                        NetplayPacket.FrameInput(frame.toLong(), 1, taps.getOrElse(frame) { 0 }, frame.toLong().coerceAtLeast(0))
                    )
                )

                var received = -1
                receive(received)
                driver.tick()
                for (frame in taps.indices) {
                    val arrived = if (frame < FRAMES) frame - random.nextInt(2, 7) else frame
                    while (received < arrived) receive(++received)
                    driver.tick()
                }

                val onTime = ToyCore().apply { taps.forEach(::step) }
                assertEquals("seed $seed", onTime.state, core.state)
                assertTrue(core.rewinds > 0)
                driver.stop()
            }
        }

    private companion object {
        val PEER = InetSocketAddress("127.0.0.1", 50001)
        const val FRAMES = 300
        const val SETTLE_FRAMES = 12
    }
}
