package com.nendo.argosy.data.netplay

import com.nendo.argosy.data.social.ArgosSocialService.IncomingMessage
import com.nendo.argosy.data.social.NetplayCandidate
import com.nendo.argosy.data.social.NetplayHandshakeResultPayload
import com.nendo.argosy.data.social.NetplayPeerCandidatesPayload
import com.nendo.argosy.data.social.NetplayPunchStartPayload
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import java.util.concurrent.CopyOnWriteArrayList

class NetplayPunchTest {

    private val loopback = InetAddress.getByName("127.0.0.1")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val sockets = CopyOnWriteArrayList<DatagramSocket>()
    private val roomKey = ByteArray(32) { (it * 7).toByte() }
    private val results = CopyOnWriteArrayList<NetplayHandshakeResultPayload>()

    @After
    fun tearDown() {
        scope.cancel()
        sockets.forEach { it.close() }
    }

    private fun socket() = DatagramSocket(0, loopback).also { sockets += it }

    private val DatagramSocket.address get() = InetSocketAddress(loopback, localPort)

    private suspend fun shake(own: DatagramSocket, role: NetplayHandshake.Role, partnerSays: List<Int>) =
        NetplayHandshake(
            candidateGatherer = mockk { coEvery { gatherCandidates(any()) } returns listOf(NetplayCandidate("lan", "127.0.0.1", own.localPort)) },
            socialService = mockk(relaxed = true)
        ).performHandshake(
            NetplayHandshake.HandshakeArgs(
                sessionId = "room",
                sessionKey = roomKey.copyOf(),
                role = role,
                peerUserId = "partner",
                localSocket = own,
                peerCandidatesChannel = Channel<IncomingMessage.NetplayPeerCandidates>(1).apply {
                    trySend(
                        IncomingMessage.NetplayPeerCandidates(
                            NetplayPeerCandidatesPayload("room", "partner", partnerSays.map { NetplayCandidate("lan", "127.0.0.1", it) })
                        )
                    )
                },
                punchStartChannel = Channel<IncomingMessage.NetplayPunchStart>(1).apply {
                    val now = System.currentTimeMillis()
                    trySend(IncomingMessage.NetplayPunchStart(NetplayPunchStartPayload("room", now, now)))
                },
                scope = scope,
                signals = object : NetplayHandshake.Signals {
                    override fun sendCandidates(candidates: List<NetplayCandidate>) = Unit
                    override fun report(result: NetplayHandshakeResultPayload) {
                        results += result
                    }
                },
                policy = NetplayHandshake.Policy(takesAnyQuality = true)
            )
        )

    private fun peerOf(result: NetplayHandshake.HandshakeResult): InetSocketAddress? = when (result) {
        is NetplayHandshake.HandshakeResult.Success -> result.peerAddress
        is NetplayHandshake.HandshakeResult.QualityWarning -> result.peerAddress
        is NetplayHandshake.HandshakeResult.Failure -> null
    }

    private fun DatagramSocket.next(withinMs: Int): DatagramPacket? {
        soTimeout = withinMs
        val packet = DatagramPacket(ByteArray(2048), 2048)
        return try {
            receive(packet)
            packet
        } catch (_: SocketTimeoutException) {
            null
        }
    }

    private fun packetFromGuest(key: ByteArray, packet: NetplayPacket = NetplayPacket.Ping(1L)): ByteArray =
        PacketCrypto.fromMasterKey(key.copyOf()).use { it.encrypt(packet.serialize(), PacketCrypto.Direction.GuestToHost) }

    private fun DatagramSocket.sendTo(target: DatagramSocket, wire: ByteArray) = send(DatagramPacket(wire, wire.size, target.address))

    @Test
    fun `two partners on announced addresses connect to those`() = runBlocking {
        val host = socket()
        val guest = socket()
        val atHost = async(Dispatchers.IO) { shake(host, NetplayHandshake.Role.Host, listOf(guest.localPort)) }
        val atGuest = async(Dispatchers.IO) { shake(guest, NetplayHandshake.Role.Guest, listOf(host.localPort)) }
        assertEquals(guest.address, peerOf(atHost.await()))
        assertEquals(host.address, peerOf(atGuest.await()))
        assertEquals(setOf("lan"), results.map { it.latchedCandidate }.toSet())
    }

    @Test
    fun `a guest whose packets come from an address nobody named still connects`() = runBlocking {
        val host = socket()
        val guest = socket()
        val named = socket()
        val atHost = async(Dispatchers.IO) { shake(host, NetplayHandshake.Role.Host, listOf(named.localPort)) }
        val atGuest = async(Dispatchers.IO) { shake(guest, NetplayHandshake.Role.Guest, listOf(host.localPort)) }
        assertEquals(guest.address, peerOf(atHost.await()))
        assertEquals(host.address, peerOf(atGuest.await()))
        assertTrue(results.all { it.success })
    }

    private fun carry(from: DatagramSocket, to: DatagramSocket, target: DatagramSocket, oneWayMs: Long) = scope.launch {
        while (!from.isClosed) {
            val packet = runCatching { from.next(withinMs = 5_000) }.getOrNull() ?: continue
            val wire = packet.data.copyOf(packet.length)
            launch {
                delay(oneWayMs)
                runCatching { to.sendTo(target, wire) }
            }
        }
    }

    @Test
    fun `answers to older questions don't count as a swing of a slow connection`() = runBlocking {
        repeat(4) {
            results.clear()
            val (host, guest) = socket() to socket()
            val (guestSide, hostSide) = socket() to socket()
            carry(guestSide, hostSide, host, oneWayMs = 80)
            carry(hostSide, guestSide, guest, oneWayMs = 80)
            val atHost = async(Dispatchers.IO) { shake(host, NetplayHandshake.Role.Host, listOf(socket().localPort)) }
            val atGuest = async(Dispatchers.IO) { shake(guest, NetplayHandshake.Role.Guest, listOf(guestSide.localPort)) }
            assertEquals(hostSide.address, peerOf(atHost.await()))
            assertEquals(guestSide.address, peerOf(atGuest.await()))
            results.forEach {
                assertTrue("measured ${it.measuredRttMs} ms", it.measuredRttMs in 150..260)
                assertTrue("swings by ${it.measuredJitterMs} ms", it.measuredJitterMs in 0..45)
            }
        }
    }

    @Test
    fun `a stranger without the room's key gets no answer and no connection`() = runBlocking {
        val host = socket()
        val stranger = socket()
        val atHost = async(Dispatchers.IO) { shake(host, NetplayHandshake.Role.Host, listOf(socket().localPort)) }
        repeat(10) {
            stranger.sendTo(host, packetFromGuest(ByteArray(32) { 1 }))
            stranger.sendTo(host, ByteArray(200) { 5 })
            Thread.sleep(50)
        }
        assertNull(stranger.next(withinMs = 300))
        assertNull(peerOf(atHost.await()))
    }

    @Test
    fun `a copied packet gets one answer no larger than itself, and no connection`() = runBlocking {
        val host = socket()
        val copier = socket()
        val atHost = async(Dispatchers.IO) { shake(host, NetplayHandshake.Role.Host, listOf(socket().localPort)) }
        val copied = listOf(packetFromGuest(roomKey), packetFromGuest(roomKey, NetplayPacket.Pong(1L)))
        Thread.sleep(200)
        repeat(5) { copied.forEach { copier.sendTo(host, it) } }

        val answer = copier.next(withinMs = 1_000)
        assertTrue("larger than what was sent", requireNotNull(answer).length <= copied.first().size)
        assertNull("a copy was answered again", copier.next(withinMs = 300))
        assertNull(peerOf(atHost.await()))
    }

    @Test
    fun `a forged packet doesn't use up the number of the real one`() = runBlocking {
        val host = socket()
        val guest = socket()
        val atHost = async(Dispatchers.IO) { shake(host, NetplayHandshake.Role.Host, listOf(socket().localPort)) }
        val real = packetFromGuest(roomKey)
        val forged = real.copyOf().also { it[it.lastIndex] = (it.last() + 1).toByte() }
        Thread.sleep(200)
        socket().sendTo(host, forged)
        guest.sendTo(host, real)
        assertTrue(guest.next(withinMs = 1_000) != null)
        atHost.await()
        Unit
    }
}
