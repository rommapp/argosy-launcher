package com.nendo.argosy.data.netplay

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.bitlet.weupnp.GatewayDevice
import org.bitlet.weupnp.GatewayDiscover
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

/**
 * Asks the router for port mappings. The library searches for one in up to [SEARCHES] rounds, and a
 * round that a second network interface doesn't answer lasts [ROUND], which this keeps short.
 */
open class UpnpProbe {

    data class PortMapping(
        val externalIp: String,
        val externalPort: Int,
        val internalPort: Int,
        val protocol: String,
        val gatewayDevice: GatewayDevice
    )

    @Suppress("UNUSED_PARAMETER")
    open suspend fun requestPortMapping(
        localPort: Int,
        protocol: String = "UDP",
        description: String = "Argosy Netplay",
        duration: Duration = 10.minutes
    ): PortMapping? = withContext(Dispatchers.IO) {
        try {
            val discover = newDiscover()
            discover.discover()
            val gateway = discover.validGateway ?: return@withContext null
            val externalIp = gateway.externalIPAddress ?: return@withContext null
            val localAddress = gateway.localAddress?.hostAddress ?: return@withContext null
            val added = gateway.addPortMapping(
                localPort,
                localPort,
                localAddress,
                protocol,
                description
            )
            if (!added) return@withContext null
            PortMapping(
                externalIp = externalIp,
                externalPort = localPort,
                internalPort = localPort,
                protocol = protocol,
                gatewayDevice = gateway
            )
        } catch (_: Throwable) {
            null
        }
    }

    open suspend fun releaseMapping(mapping: PortMapping): Boolean = withContext(Dispatchers.IO) {
        try {
            mapping.gatewayDevice.deletePortMapping(mapping.externalPort, mapping.protocol)
        } catch (_: Throwable) {
            false
        }
    }

    companion object {
        private const val SEARCHES = 3
        private val ROUND = 1_200.milliseconds
        private val ASKING = 1_400.milliseconds

        /**
         * Long enough for every round and for the router to add the mapping.
         */
        val LONGEST = ROUND * SEARCHES + ASKING

        internal fun newDiscover() = GatewayDiscover().apply { timeout = ROUND.inWholeMilliseconds.toInt() }
    }
}
