package com.nendo.argosy.data.netplay

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.nio.ByteBuffer
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.milliseconds

class StunNat64Test {

    /**
     * A phone network with a public address of its own for IPv4, for NAT64 and for IPv6. Null for a
     * way that never answers.
     */
    private class PhoneNetwork(val ipv4: String?, val nat64: String?, val ipv6: String?) : DatagramSocket() {
        private val answers = LinkedBlockingQueue<ByteArray>()

        override fun send(packet: DatagramPacket) {
            val target = packet.address.address
            val seenAs = when {
                target.size == 4 -> ipv4
                target.take(4) == PREFIX.take(4) -> nat64
                else -> ipv6
            } ?: return
            val ip = InetAddress.getByName(seenAs).address
            answers += ByteBuffer.allocate(28 + ip.size).putShort(0x0101).putShort((8 + ip.size).toShort()).putInt(0x2112A442)
                .put(packet.data.copyOfRange(8, 20)).putShort(1).putShort((4 + ip.size).toShort())
                .put(0).put(if (ip.size == 4) 1 else 2).putShort(PORT.toShort()).put(ip).array()
        }

        override fun receive(packet: DatagramPacket) {
            val answer = answers.poll(5, TimeUnit.MILLISECONDS) ?: throw SocketTimeoutException()
            answer.copyInto(packet.data)
            packet.length = answer.size
        }
    }

    private val servers = StunClient.PRIMARY_STUN_SERVERS.map { it.hostString }

    private fun ipv4Of(name: String): InetAddress =
        InetAddress.getByAddress(byteArrayOf(192.toByte(), 0, 2, (1 + servers.indexOf(name)).toByte()))

    private fun translated(address: InetAddress): InetAddress = InetAddress.getByAddress(PREFIX + address.address)

    private fun realIpv6(name: String): InetAddress = InetAddress.getByName("2001:db8:1::${1 + servers.indexOf(name)}")

    /**
     * What a DNS server that offers NAT64 answers: a made-up IPv6 address for a name without one.
     */
    private fun lookup(name: String, namesWithoutIpv6: Set<String>, hasNat64: Boolean = true): List<InetAddress> {
        val ipv4 = ipv4Of(name)
        return listOfNotNull(if (name !in namesWithoutIpv6) realIpv6(name) else translated(ipv4).takeIf { hasNat64 }, ipv4)
    }

    private fun announced(network: PhoneNetwork, resolve: (String) -> List<InetAddress>): List<String> = network.use {
        runBlocking { StunClient(resolve).discoverPublicAddresses(StunClient.newShuffledServerList(), it, 1500.milliseconds, 60.milliseconds) }
            .map { it.address.hostAddress.orEmpty() }
    }

    private fun phone(nat64: String? = NAT64) = PhoneNetwork(IPV4, nat64, "2001:db8::5")

    @Test
    fun `both public IPv4 addresses are announced on every run, before IPv6`() = repeat(40) {
        val found = announced(phone()) { lookup(it, setOf(WELL_KNOWN, TWILIO)) }
        assertEquals(setOf(IPV4, NAT64), found.take(2).toSet())
        assertEquals(listOf("2001:db8:0:0:0:0:0:5"), found.drop(2))
    }

    @Test
    fun `one of the two names that give NAT64 away is enough`() {
        for (missing in listOf(WELL_KNOWN, TWILIO)) repeat(10) {
            val found = announced(phone()) { if (it == missing && it == WELL_KNOWN) emptyList() else lookup(it, setOf(WELL_KNOWN, TWILIO) - missing) }
            assertTrue("without $missing: $found", found.containsAll(listOf(IPV4, NAT64)))
        }
    }

    @Test
    fun `a network without NAT64, or whose NAT64 stays silent, announces its own addresses`() {
        val without = announced(phone()) { lookup(it, setOf(WELL_KNOWN, TWILIO), hasNat64 = false) }
        val silent = announced(phone(nat64 = null)) { lookup(it, setOf(WELL_KNOWN, TWILIO)) }
        for (found in listOf(without, silent)) assertEquals(listOf(IPV4, "2001:db8:0:0:0:0:0:5"), found)
    }

    @Test
    fun `a home network with only IPv4 announces the one address it has`() {
        val found = announced(PhoneNetwork(IPV4, null, null)) { name -> lookup(name, setOf(WELL_KNOWN, TWILIO)).filterIsInstance<Inet4Address>() }
        assertEquals(listOf(IPV4), found)
    }

    private companion object {
        const val IPV4 = "203.0.113.5"
        const val NAT64 = "203.0.113.77"
        const val PORT = 40000
        const val WELL_KNOWN = "ipv4only.arpa"
        const val TWILIO = "global.stun.twilio.com"
        val PREFIX = byteArrayOf(0, 0x64, 0xff.toByte(), 0x9b.toByte()) + ByteArray(8)
    }
}
