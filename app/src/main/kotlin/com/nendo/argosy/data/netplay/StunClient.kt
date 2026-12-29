package com.nendo.argosy.data.netplay

import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.SecureRandom
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/**
 * Asks STUN servers for this device's public addresses. [resolve] gives every address of a server.
 */
open class StunClient(
    private val resolve: (host: String) -> List<InetAddress> = { InetAddress.getAllByName(it).toList() }
) {
    private class Question(val server: InetSocketAddress, val target: InetSocketAddress, val id: ByteArray) {
        val isIpv4 = target.address is Inet4Address
        var answer: InetSocketAddress? = null
        var hasFailed = false
        var sentAt: TimeMark? = null
        val isOpen: Boolean get() = answer == null && !hasFailed
    }

    private val secureRandom = SecureRandom()
    private val lookups = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * The public addresses of [socket], IPv4 before IPv6. Two [servers] are asked at once over both,
     * and through NAT64 on a network that has it, which can give a second IPv4 address. The next two
     * are asked when none answers. After the first answer the rest have [grace] left, so a way that
     * stays silent holds nothing up.
     */
    open suspend fun discoverPublicAddresses(
        servers: List<InetSocketAddress>,
        socket: DatagramSocket,
        limit: Duration = 4.seconds,
        grace: Duration = 1.seconds
    ): List<InetSocketAddress> = withContext(Dispatchers.IO) {
        val startedAt = TimeSource.Monotonic.markNow()
        val found = ConcurrentLinkedQueue<Question>()
        val questions = mutableListOf<Question>()
        val waves = servers.chunked(SERVERS_AT_ONCE)
        val asked = mutableListOf<Job>()
        var firstAnswerAt: TimeMark? = null
        val translators = NAT64_NAMES.map { name -> lookups.async { nat64PrefixIn(addressesOf(name)) } }
        while (startedAt.elapsedNow() < limit && !socket.isClosed) {
            ensureActive()
            val wave = asked.size
            if (wave < waves.size && firstAnswerAt == null && startedAt.elapsedNow() >= WAVE_PAUSE * wave) {
                asked += lookups.launch { waves[wave].forEach { server -> launch { findTargets(server, translators, found::add) } } }
            }
            while (true) {
                val next = found.poll() ?: break
                if (questions.none { it.target == next.target }) questions += next
            }
            questions.filter { it.isOpen }.forEach { ask(it, socket) }
            receive(socket, questions)
            if (firstAnswerAt == null && questions.any { it.answer != null }) firstAnswerAt = TimeSource.Monotonic.markNow()
            val answeredAt = firstAnswerAt ?: continue
            val isDone = asked.all { it.isCompleted } && found.isEmpty() && questions.none { it.isOpen }
            if (isDone || answeredAt.elapsedNow() >= grace) break
        }
        logPorts(questions)
        questions.sortedByDescending { it.isIpv4 }.mapNotNull { it.answer }.distinct().sortedByDescending { it.address is Inet4Address }
    }

    private suspend fun findTargets(server: InetSocketAddress, translators: List<Deferred<ByteArray?>>, onFound: (Question) -> Unit) {
        fun ask(address: InetAddress) =
            onFound(Question(server, InetSocketAddress(address, server.port), ByteArray(TRANSACTION_ID_BYTES).also(secureRandom::nextBytes)))
        val addresses = if (server.isUnresolved) addressesOf(server.hostString) else listOf(server.address)
        val ipv4 = addresses.firstOrNull { it is Inet4Address }
        ipv4?.let(::ask)
        addresses.firstOrNull { it is Inet6Address }?.let(::ask)
        if (ipv4 == null) return
        coroutineScope {
            translators.forEach { prefix -> launch { prefix.await()?.let { ask(InetAddress.getByAddress(it + ipv4.address)) } } }
        }
    }

    private fun addressesOf(host: String): List<InetAddress> = runCatching { resolve(host) }.getOrDefault(emptyList())

    private fun nat64PrefixIn(addresses: List<InetAddress>): ByteArray? {
        val ipv4 = addresses.filterIsInstance<Inet4Address>().map { it.address.toList() }
        return addresses.filterIsInstance<Inet6Address>().map { it.address }
            .firstOrNull { it.takeLast(IPV4_BYTES) in ipv4 }?.copyOf(NAT64_PREFIX_BYTES)
    }

    private fun ask(question: Question, socket: DatagramSocket) {
        if (question.sentAt?.let { it.elapsedNow() < RESEND_PAUSE } == true) return
        question.sentAt = TimeSource.Monotonic.markNow()
        val request = buildBindingRequest(question.id)
        try {
            socket.send(DatagramPacket(request, request.size, question.target))
        } catch (_: IOException) {
            question.hasFailed = true
        }
    }

    private fun receive(socket: DatagramSocket, questions: List<Question>) {
        val packet = DatagramPacket(ByteArray(MAX_ANSWER_BYTES), MAX_ANSWER_BYTES)
        try {
            socket.soTimeout = RECEIVE_PAUSE_MS
            socket.receive(packet)
        } catch (_: IOException) {
            return
        }
        for (question in questions) {
            val answer = parseBindingResponse(packet.data, packet.offset, packet.length, question.id) ?: continue
            question.answer = answer
            return
        }
    }

    private fun logPorts(questions: List<Question>) {
        val ports = questions.filter { it.isIpv4 && it.answer != null }.distinctBy { it.target.address }
            .mapNotNull { question -> question.answer?.port?.let { question.server.hostString to it } }
        if (ports.size < 2) {
            Log.i(TAG, "public IPv4 port seen by ${ports.size} server(s)")
            return
        }
        val isSame = ports.map { it.second }.distinct().size == 1
        Log.i(TAG, "public IPv4 port is ${if (isSame) "the same" else "different"} for each server: ${ports.joinToString { "${it.first}=${it.second}" }}")
    }

    companion object {
        private const val TAG = "StunClient"
        private const val SERVERS_AT_ONCE = 2
        private const val IPV4_BYTES = 4
        private const val NAT64_PREFIX_BYTES = 12
        private const val IPV4_ONLY_SERVER = "global.stun.twilio.com"
        private val NAT64_NAMES = listOf("ipv4only.arpa", IPV4_ONLY_SERVER)
        private const val RECEIVE_PAUSE_MS = 50
        private const val MAX_ANSWER_BYTES = 1500
        private val WAVE_PAUSE = 1.seconds
        private val RESEND_PAUSE = 500.milliseconds
        private const val TRANSACTION_ID_BYTES = 12
        private const val MAGIC_COOKIE = 0x2112A442.toInt()
        private const val MSG_BINDING_REQUEST: Short = 0x0001
        private const val MSG_BINDING_SUCCESS: Short = 0x0101
        private const val ATTR_MAPPED_ADDRESS: Short = 0x0001
        private const val ATTR_XOR_MAPPED_ADDRESS: Short = 0x0020
        private const val STUN_HEADER_BYTES = 20

        val PRIMARY_STUN_SERVERS: List<InetSocketAddress> = listOf(
            InetSocketAddress.createUnresolved("stun.l.google.com", 19302),
            InetSocketAddress.createUnresolved("stun1.l.google.com", 19302),
            InetSocketAddress.createUnresolved("stun2.l.google.com", 19302),
            InetSocketAddress.createUnresolved("stun3.l.google.com", 19302),
            InetSocketAddress.createUnresolved("stun4.l.google.com", 19302),
            InetSocketAddress.createUnresolved("stun.cloudflare.com", 3478),
            InetSocketAddress.createUnresolved(IPV4_ONLY_SERVER, 3478)
        )

        val FALLBACK_STUN_SERVERS: List<InetSocketAddress> = listOf(
            InetSocketAddress.createUnresolved("stun.nextcloud.com", 443)
        )

        /**
         * The servers in random order, with two providers first, as one provider's names can share an address.
         */
        fun newShuffledServerList(): List<InetSocketAddress> {
            val shuffled = PRIMARY_STUN_SERVERS.shuffled()
            val firstOfEach = shuffled.distinctBy { it.hostString.split('.').takeLast(2) }.take(SERVERS_AT_ONCE)
            return firstOfEach + (shuffled - firstOfEach.toSet()) + FALLBACK_STUN_SERVERS
        }

        internal fun buildBindingRequest(txid: ByteArray): ByteArray {
            require(txid.size == TRANSACTION_ID_BYTES)
            val buf = ByteBuffer.allocate(STUN_HEADER_BYTES).order(ByteOrder.BIG_ENDIAN)
            buf.putShort(MSG_BINDING_REQUEST)
            buf.putShort(0)
            buf.putInt(MAGIC_COOKIE)
            buf.put(txid)
            return buf.array()
        }

        internal fun parseBindingResponse(
            data: ByteArray,
            offset: Int,
            length: Int,
            expectedTxid: ByteArray
        ): InetSocketAddress? {
            if (length < STUN_HEADER_BYTES) return null
            val buf = ByteBuffer.wrap(data, offset, length).order(ByteOrder.BIG_ENDIAN)
            val messageType = buf.short
            val messageLength = buf.short.toInt() and 0xFFFF
            val cookie = buf.int
            val txid = ByteArray(TRANSACTION_ID_BYTES)
            buf.get(txid)

            if (messageType != MSG_BINDING_SUCCESS) return null
            if (cookie != MAGIC_COOKIE) return null
            if (!txid.contentEquals(expectedTxid)) return null
            if (length < STUN_HEADER_BYTES + messageLength) return null

            var mapped: InetSocketAddress? = null
            var xorMapped: InetSocketAddress? = null

            var consumed = 0
            while (consumed + 4 <= messageLength) {
                val attrType = buf.short
                val attrLen = buf.short.toInt() and 0xFFFF
                if (consumed + 4 + attrLen > messageLength) return null
                val attrData = ByteArray(attrLen)
                buf.get(attrData)
                val padding = (4 - (attrLen % 4)) % 4
                if (padding > 0) {
                    repeat(padding) {
                        if (buf.remaining() > 0) buf.get()
                    }
                }
                consumed += 4 + attrLen + padding

                when (attrType) {
                    ATTR_XOR_MAPPED_ADDRESS -> xorMapped = parseXorMappedAddress(attrData, txid)
                    ATTR_MAPPED_ADDRESS -> mapped = parseMappedAddress(attrData)
                }
            }

            return xorMapped ?: mapped
        }

        private fun parseMappedAddress(attr: ByteArray): InetSocketAddress? {
            if (attr.size < 8) return null
            val family = attr[1].toInt() and 0xFF
            val port = ((attr[2].toInt() and 0xFF) shl 8) or (attr[3].toInt() and 0xFF)
            val addrBytes: ByteArray = when (family) {
                0x01 -> if (attr.size >= 8) attr.copyOfRange(4, 8) else return null
                0x02 -> if (attr.size >= 20) attr.copyOfRange(4, 20) else return null
                else -> return null
            }
            val inet = InetAddress.getByAddress(addrBytes)
            return InetSocketAddress(inet, port)
        }

        private fun parseXorMappedAddress(attr: ByteArray, txid: ByteArray): InetSocketAddress? {
            if (attr.size < 8) return null
            val family = attr[1].toInt() and 0xFF
            val xPort = ((attr[2].toInt() and 0xFF) shl 8) or (attr[3].toInt() and 0xFF)
            val port = xPort xor ((MAGIC_COOKIE ushr 16) and 0xFFFF)

            val addrBytes: ByteArray = when (family) {
                0x01 -> {
                    if (attr.size < 8) return null
                    val raw = attr.copyOfRange(4, 8)
                    val cookieBytes = ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(MAGIC_COOKIE).array()
                    ByteArray(4) { i -> (raw[i].toInt() xor cookieBytes[i].toInt()).toByte() }
                }
                0x02 -> {
                    if (attr.size < 20) return null
                    val raw = attr.copyOfRange(4, 20)
                    val mask = ByteBuffer.allocate(16).order(ByteOrder.BIG_ENDIAN)
                    mask.putInt(MAGIC_COOKIE)
                    mask.put(txid)
                    val maskBytes = mask.array()
                    ByteArray(16) { i -> (raw[i].toInt() xor maskBytes[i].toInt()).toByte() }
                }
                else -> return null
            }
            val inet = when (family) {
                0x01 -> Inet4Address.getByAddress(addrBytes) as InetAddress
                else -> Inet6Address.getByAddress(addrBytes) as InetAddress
            }
            return InetSocketAddress(inet, port)
        }
    }
}
