package com.nendo.argosy.data.netplay

import android.util.Log
import com.nendo.argosy.data.social.NetplayCandidate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

open class CandidateGatherer(
    private val stunClient: StunClient = StunClient(),
    private val upnpProbe: UpnpProbe = UpnpProbe(),
    private val stunServers: List<InetSocketAddress> = StunClient.newShuffledServerList(),
    private val longestUpnpWait: Duration = UpnpProbe.LONGEST,
    private val socketCheck: Duration = 5.seconds
) {
    private val background = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    open suspend fun gatherCandidates(localSocket: DatagramSocket): List<NetplayCandidate> = coroutineScope {
        val localPort = localSocket.localPort

        val lanDeferred = async { enumerateLocalAddresses(localPort) }
        val stunDeferred = async { queryStunCandidates(localPort, localSocket) }
        val upnpDeferred = async { queryUpnpCandidate(localSocket) }

        val (lan, stun, upnp) = awaitAll(lanDeferred, stunDeferred, upnpDeferred)

        @Suppress("UNCHECKED_CAST")
        val lanCandidates = lan as List<NetplayCandidate>

        @Suppress("UNCHECKED_CAST")
        val stunCandidates = stun as List<NetplayCandidate>

        @Suppress("UNCHECKED_CAST")
        val upnpCandidates = upnp as List<NetplayCandidate>

        (lanCandidates + stunCandidates + upnpCandidates)
            .distinctBy { "${it.type}:${it.address}:${it.port}" }
    }

    private fun enumerateLocalAddresses(port: Int): List<NetplayCandidate> {
        val out = mutableListOf<NetplayCandidate>()
        try {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return emptyList()
            for (nif in interfaces) {
                if (!nif.isUp || nif.isLoopback) continue
                for (addr in nif.inetAddresses) {
                    if (addr.isLoopbackAddress || addr.isAnyLocalAddress || addr.isLinkLocalAddress) continue
                    when (addr) {
                        is Inet4Address -> if (addr.isSiteLocalAddress) {
                            out += NetplayCandidate(
                                type = "lan",
                                address = addr.hostAddress ?: continue,
                                port = port,
                                priority = PRIORITY_LAN
                            )
                        }
                        is Inet6Address -> {
                            val host = addr.hostAddress?.substringBefore('%') ?: continue
                            if (!addr.isSiteLocalAddress) {
                                out += NetplayCandidate(
                                    type = "ipv6",
                                    address = host,
                                    port = port,
                                    priority = PRIORITY_IPV6
                                )
                            }
                        }
                    }
                }
            }
        } catch (_: Throwable) {
            return out
        }
        return out
    }

    private suspend fun queryStunCandidates(port: Int, localSocket: DatagramSocket): List<NetplayCandidate> = try {
        stunClient.discoverPublicAddresses(stunServers, localSocket).mapNotNull { mapped ->
            NetplayCandidate(
                type = "stun",
                address = mapped.address?.hostAddress ?: return@mapNotNull null,
                port = mapped.port.takeIf { it > 0 } ?: port,
                priority = PRIORITY_STUN
            )
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        emptyList()
    }

    private suspend fun mappingInTime(port: Int): UpnpProbe.PortMapping? {
        val answer = CompletableDeferred<UpnpProbe.PortMapping?>()
        background.launch {
            val mapping = runCatching { upnpProbe.requestPortMapping(localPort = port) }.getOrNull()
            if (!answer.complete(mapping) && mapping != null) remove(mapping)
        }
        try {
            withTimeoutOrNull(longestUpnpWait) { answer.await() }
        } finally {
            answer.complete(null)
        }
        return answer.await()
    }

    private suspend fun remove(mapping: UpnpProbe.PortMapping) {
        val isRemoved = upnpProbe.releaseMapping(mapping)
        Log.i(TAG, "the port mapping was ${if (isRemoved) "removed" else "not removed"}")
    }

    private fun removeOnceClosed(mapping: UpnpProbe.PortMapping, socket: DatagramSocket) = background.launch {
        while (!socket.isClosed) delay(socketCheck)
        remove(mapping)
    }

    private suspend fun queryUpnpCandidate(socket: DatagramSocket): List<NetplayCandidate> {
        return try {
            val mapping = mappingInTime(socket.localPort) ?: return emptyList()
            removeOnceClosed(mapping, socket)
            listOf(
                NetplayCandidate(
                    type = "upnp",
                    address = mapping.externalIp,
                    port = mapping.externalPort,
                    priority = PRIORITY_UPNP
                )
            )
        } catch (_: Throwable) {
            emptyList()
        }
    }

    companion object {
        private const val TAG = "CandidateGatherer"

        // RFC 8445 higher-is-better ordering. Phase 2b's candidate pair
        // selection latches the highest-priority successful pair first.
        // Ordering rationale: LAN (same subnet) > IPv6 (no NAT) > UPnP
        // (forced mapping, more stable than hole punch) > STUN (hole punch,
        // works broadly but fragile on symmetric NAT).
        const val PRIORITY_LAN = 250
        const val PRIORITY_IPV6 = 200
        const val PRIORITY_UPNP = 150
        const val PRIORITY_STUN = 100
    }
}
