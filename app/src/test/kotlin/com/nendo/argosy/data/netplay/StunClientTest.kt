package com.nendo.argosy.data.netplay

import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.Closeable
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class StunClientTest {

    @Test
    fun parseXorMappedAddress_ipv4() {
        val txid = ByteArray(12) { (it + 1).toByte() }
        val response = buildResponse(
            txid = txid,
            attributes = listOf(xorMappedAddressAttr("1.2.3.4", 5555, txid))
        )
        val parsed = StunClient.parseBindingResponse(response, 0, response.size, txid)
        assertNotNull(parsed)
        assertEquals("1.2.3.4", parsed!!.address.hostAddress)
        assertEquals(5555, parsed.port)
    }

    @Test
    fun parseMappedAddress_fallback() {
        val txid = ByteArray(12) { (it + 9).toByte() }
        val response = buildResponse(
            txid = txid,
            attributes = listOf(mappedAddressAttr("8.8.8.8", 4321))
        )
        val parsed = StunClient.parseBindingResponse(response, 0, response.size, txid)
        assertNotNull(parsed)
        assertEquals("8.8.8.8", parsed!!.address.hostAddress)
        assertEquals(4321, parsed.port)
    }

    @Test
    fun xorMappedAddressTakesPrecedence() {
        val txid = ByteArray(12) { (it + 3).toByte() }
        val response = buildResponse(
            txid = txid,
            attributes = listOf(
                mappedAddressAttr("10.0.0.1", 1111),
                xorMappedAddressAttr("10.0.0.2", 2222, txid)
            )
        )
        val parsed = StunClient.parseBindingResponse(response, 0, response.size, txid)
        assertEquals("10.0.0.2", parsed!!.address.hostAddress)
        assertEquals(2222, parsed.port)
    }

    @Test
    fun wrongTransactionId_returnsNull() {
        val txid = ByteArray(12) { (it + 1).toByte() }
        val different = ByteArray(12) { (it + 99).toByte() }
        val response = buildResponse(
            txid = txid,
            attributes = listOf(xorMappedAddressAttr("1.2.3.4", 5555, txid))
        )
        assertNull(StunClient.parseBindingResponse(response, 0, response.size, different))
    }

    @Test
    fun buildBindingRequest_hasCorrectShape() {
        val txid = ByteArray(12) { (it + 5).toByte() }
        val req = StunClient.buildBindingRequest(txid)
        assertEquals(20, req.size)
        val buf = ByteBuffer.wrap(req).order(ByteOrder.BIG_ENDIAN)
        assertEquals(0x0001.toShort(), buf.short)
        assertEquals(0.toShort(), buf.short)
        assertEquals(0x2112A442.toInt(), buf.int)
        val outTxid = ByteArray(12)
        buf.get(outTxid)
        assertEquals(txid.toList(), outTxid.toList())
    }

    @Test
    fun newShuffledServerList_containsAllPrimaries() {
        val list = StunClient.newShuffledServerList()
        for (primary in StunClient.PRIMARY_STUN_SERVERS) {
            assertTrue("missing primary $primary", list.contains(primary))
        }
    }

    @Test
    fun newShuffledServerList_containsFallback() {
        val list = StunClient.newShuffledServerList()
        val fallback = InetSocketAddress.createUnresolved("stun.nextcloud.com", 443)
        assertTrue("fallback should be present", list.contains(fallback))
    }

    @Test
    fun newShuffledServerList_fallbackIsAfterAllPrimaries() {
        repeat(5) {
            val list = StunClient.newShuffledServerList()
            val fallbackIdx = list.indexOfFirst { it.hostString == "stun.nextcloud.com" && it.port == 443 }
            assertTrue("fallback not found", fallbackIdx >= 0)
            val lastPrimaryIdx = list.indices
                .filter { idx -> StunClient.PRIMARY_STUN_SERVERS.contains(list[idx]) }
                .maxOrNull() ?: -1
            assertTrue(
                "fallback ($fallbackIdx) should come after all primaries (last=$lastPrimaryIdx)",
                fallbackIdx > lastPrimaryIdx
            )
        }
    }

    @Test
    fun newShuffledServerList_actuallyShuffles() {
        val baseline = StunClient.newShuffledServerList()
        var sawDifferent = false
        repeat(10) {
            val next = StunClient.newShuffledServerList()
            if (next != baseline) {
                sawDifferent = true
                return@repeat
            }
        }
        assertTrue("expected at least one different ordering across 10 shuffles", sawDifferent)
    }

    @Test
    fun `the first two servers belong to two providers`() = repeat(20) {
        val first = StunClient.newShuffledServerList().take(2).map { it.hostString.split('.').takeLast(2) }
        assertEquals(2, first.distinct().size)
    }

    private val open = CopyOnWriteArrayList<Closeable>()

    @After
    fun tearDown() = open.forEach { it.close() }

    private val v4 = InetAddress.getByName("127.0.0.1")
    private val v6 = InetAddress.getByName("::1")

    /**
     * A STUN server on [at] that says the asker is [publicIp] with the asker's own port, or never answers.
     */
    private fun server(at: InetAddress, port: Int, publicIp: String?): DatagramSocket {
        val socket = DatagramSocket(port, at).also(open::add)
        thread(isDaemon = true) {
            val packet = DatagramPacket(ByteArray(100), 100)
            while (runCatching { socket.receive(packet) }.isSuccess) {
                val id = packet.data.copyOfRange(8, 20)
                val answer = buildResponse(id, listOf(mappedAddress(InetAddress.getByName(publicIp ?: continue), packet.port)))
                runCatching { socket.send(DatagramPacket(answer, answer.size, packet.socketAddress)) }
            }
        }
        return socket
    }

    private fun mappedAddress(ip: InetAddress, port: Int): ByteArray =
        ByteBuffer.allocate(8 + ip.address.size).order(ByteOrder.BIG_ENDIAN).putShort(1).putShort((4 + ip.address.size).toShort())
            .put(0).put(if (ip.address.size == 4) 1 else 2).putShort(port.toShort()).put(ip.address).array()

    private fun publicAddresses(servers: List<InetSocketAddress>, resolve: (String) -> List<InetAddress>): Pair<List<InetSocketAddress>, Int> {
        val socket = DatagramSocket().also(open::add)
        return runBlocking { StunClient(resolve).discoverPublicAddresses(servers, socket, limit = 3.seconds, grace = 500.milliseconds) } to socket.localPort
    }

    @Test
    fun `a device with IPv4 and IPv6 learns both public addresses for the port it plays on, IPv4 first`() {
        val port = server(v4, 0, "203.0.113.5").localPort
        server(v6, port, "2001:db8::5")
        val (found, own) = publicAddresses(listOf(InetSocketAddress.createUnresolved("stun", port))) { listOf(v6, v4) }
        assertEquals(listOf("203.0.113.5", "2001:db8:0:0:0:0:0:5").map { InetSocketAddress(it, own) }, found)
    }

    @Test
    fun `a device with only one address family learns that one`() {
        val port = server(v4, 0, "203.0.113.5").localPort
        server(v6, port, "2001:db8::5")
        val name = listOf(InetSocketAddress.createUnresolved("stun", port))
        assertEquals(listOf("203.0.113.5"), publicAddresses(name) { listOf(v4) }.first.map { it.address.hostAddress })
        assertEquals(listOf("2001:db8:0:0:0:0:0:5"), publicAddresses(name) { listOf(v6) }.first.map { it.address.hostAddress })
    }

    @Test
    fun `an address family that never answers holds the other up for the grace only`() {
        for ((answering, silent) in listOf(v4 to v6, v6 to v4)) {
            val port = server(answering, 0, "203.0.113.5").localPort
            server(silent, port, null)
            val startedAt = System.nanoTime()
            val (found, _) = publicAddresses(listOf(InetSocketAddress.createUnresolved("stun", port))) { listOf(v4, v6) }
            assertEquals(1, found.size)
            assertTrue("waited too long", System.nanoTime() - startedAt < 1_500_000_000L)
        }
    }

    @Test
    fun `a name that takes forever to look up doesn't hold up another server's answer`() {
        val port = server(v4, 0, "203.0.113.5").localPort
        val names = listOf("stuck", "fine").map { InetSocketAddress.createUnresolved(it, port) }
        val startedAt = System.nanoTime()
        val (found, _) = publicAddresses(names) { if (it == "stuck") Thread.sleep(10_000).let { emptyList() } else listOf(v4) }
        assertEquals(1, found.size)
        assertTrue("waited too long", System.nanoTime() - startedAt < 1_500_000_000L)
    }

    @Test
    fun `the next servers are asked when the first two stay silent, and nothing is found without any`() {
        val silent = server(v4, 0, null).localPort
        val answering = server(v4, 0, "203.0.113.5").localPort
        fun at(port: Int) = InetSocketAddress(v4, port)
        assertEquals(1, publicAddresses(listOf(at(silent), at(silent), at(answering))) { emptyList() }.first.size)
        assertEquals(0, publicAddresses(listOf(at(silent))) { emptyList() }.first.size)
    }

    private fun buildResponse(txid: ByteArray, attributes: List<ByteArray>): ByteArray {
        val attrsConcat = ByteArray(attributes.sumOf { it.size })
        var pos = 0
        for (a in attributes) {
            System.arraycopy(a, 0, attrsConcat, pos, a.size)
            pos += a.size
        }
        val header = ByteBuffer.allocate(20).order(ByteOrder.BIG_ENDIAN)
        header.putShort(0x0101.toShort())
        header.putShort(attrsConcat.size.toShort())
        header.putInt(0x2112A442.toInt())
        header.put(txid)
        return header.array() + attrsConcat
    }

    private fun mappedAddressAttr(ip: String, port: Int): ByteArray {
        val parts = ip.split('.').map { it.toInt().toByte() }.toByteArray()
        val buf = ByteBuffer.allocate(12).order(ByteOrder.BIG_ENDIAN)
        buf.putShort(0x0001.toShort())
        buf.putShort(8.toShort())
        buf.put(0.toByte())
        buf.put(0x01.toByte())
        buf.putShort(port.toShort())
        buf.put(parts)
        return buf.array()
    }

    private fun xorMappedAddressAttr(ip: String, port: Int, txid: ByteArray): ByteArray {
        val parts = ip.split('.').map { it.toInt().toByte() }.toByteArray()
        val cookie = 0x2112A442.toInt()
        val xPort = port xor ((cookie ushr 16) and 0xFFFF)
        val cookieBytes = ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(cookie).array()
        val xAddr = ByteArray(4) { i -> (parts[i].toInt() xor cookieBytes[i].toInt()).toByte() }
        val buf = ByteBuffer.allocate(12).order(ByteOrder.BIG_ENDIAN)
        buf.putShort(0x0020.toShort())
        buf.putShort(8.toShort())
        buf.put(0.toByte())
        buf.put(0x01.toByte())
        buf.putShort(xPort.toShort())
        buf.put(xAddr)
        return buf.array()
    }
}
