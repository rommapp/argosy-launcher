package com.nendo.argosy.data.netplay

import com.nendo.argosy.data.social.NetplayCandidate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.bitlet.weupnp.GatewayDevice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTimedValue

class CandidateGathererTest {

    private class FakeStunClient(private val answer: suspend () -> List<InetSocketAddress>) : StunClient() {
        override suspend fun discoverPublicAddresses(
            servers: List<InetSocketAddress>,
            socket: DatagramSocket,
            limit: Duration,
            grace: Duration
        ): List<InetSocketAddress> = answer()
    }

    private class FakeUpnpProbe(private val answer: suspend () -> PortMapping?) : UpnpProbe() {
        val released = CompletableDeferred<PortMapping>()

        override suspend fun requestPortMapping(localPort: Int, protocol: String, description: String, duration: Duration): PortMapping? = answer()

        override suspend fun releaseMapping(mapping: PortMapping): Boolean = released.complete(mapping)
    }

    private val mapping = UpnpProbe.PortMapping("198.51.100.7", 55555, 55555, "UDP", GatewayDevice())
    private val publicIpv4 = InetSocketAddress(InetAddress.getByName("203.0.113.5"), 44444)
    private val publicIpv6 = InetSocketAddress(InetAddress.getByName("2001:db8::5"), 44445)

    private fun gather(stun: StunClient, upnp: UpnpProbe): List<NetplayCandidate> = runBlocking {
        DatagramSocket(0, InetAddress.getByName("127.0.0.1")).use {
            CandidateGatherer(stun, upnp, emptyList(), longestUpnpWait = 300.milliseconds).gatherCandidates(it)
        }
    }

    private fun List<NetplayCandidate>.of(type: String) = filter { it.type == type }.map { "${it.address} ${it.port}" }

    @Test
    fun `every public address and the router's mapping are announced`() {
        val found = gather(FakeStunClient { listOf(publicIpv4, publicIpv6) }, FakeUpnpProbe { mapping })
        assertEquals(listOf("203.0.113.5 44444", "2001:db8:0:0:0:0:0:5 44445"), found.of("stun"))
        assertEquals(listOf("198.51.100.7 55555"), found.of("upnp"))
    }

    @Test
    fun `neither a lack of answers nor a failure stops the rest`() {
        val nothing = gather(FakeStunClient { emptyList() }, FakeUpnpProbe { null })
        val failing = gather(FakeStunClient { error("stun unreachable") }, FakeUpnpProbe { error("upnp exploded") })
        assertEquals(emptyList<String>(), (nothing + failing).flatMap { it.type.let { type -> listOf(type).filter { it == "stun" || it == "upnp" } } })
        assertEquals(1, gather(FakeStunClient { error("stun unreachable") }, FakeUpnpProbe { mapping }).of("upnp").size)
    }

    @Test
    fun `a router that never answers holds nothing up, and runs beside the public addresses`() {
        val stun = FakeStunClient {
            delay(300)
            listOf(publicIpv4)
        }
        val (found, took) = measureTimedValue { gather(stun, FakeUpnpProbe { awaitCancellation() }) }
        assertEquals(1, found.of("stun").size)
        assertEquals(0, found.of("upnp").size)
        assertTrue("took $took", took < 550.milliseconds)
    }

    @Test
    fun `a mapping that comes too late isn't announced and is removed from the router`() {
        val upnp = FakeUpnpProbe {
            delay(700)
            mapping
        }
        assertEquals(0, gather(FakeStunClient { listOf(publicIpv4) }, upnp).of("upnp").size)
        assertEquals(mapping, runBlocking { withTimeout(5.seconds) { upnp.released.await() } })
    }

    @Test
    fun `a mapping stays while its session runs and is removed once that is over`() = runBlocking {
        val upnp = FakeUpnpProbe { mapping }
        val socket = DatagramSocket(0, InetAddress.getByName("127.0.0.1"))
        CandidateGatherer(FakeStunClient { emptyList() }, upnp, emptyList(), socketCheck = 20.milliseconds).gatherCandidates(socket)
        delay(200)
        assertFalse(upnp.released.isCompleted)
        socket.close()
        assertEquals(mapping, withTimeout(5.seconds) { upnp.released.await() })
    }

    @Test
    fun `a router that answers only the last search is still in time`() = runBlocking {
        val searching = UpnpProbe.newDiscover().timeout.milliseconds * 3
        assertTrue("searches for $searching", searching in 3.seconds..4.5.seconds)
        val upnp = FakeUpnpProbe {
            delay(searching + 300.milliseconds)
            mapping
        }
        val (found, took) = measureTimedValue {
            DatagramSocket(0, InetAddress.getByName("127.0.0.1")).use {
                CandidateGatherer(FakeStunClient { listOf(publicIpv4) }, upnp, emptyList()).gatherCandidates(it)
            }
        }
        assertEquals(listOf("198.51.100.7 55555"), found.of("upnp"))
        assertTrue("took $took", took < 6.seconds && UpnpProbe.LONGEST < 6.seconds)
    }
}
