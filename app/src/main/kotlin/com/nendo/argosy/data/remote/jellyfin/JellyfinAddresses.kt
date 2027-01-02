package com.nendo.argosy.data.remote.jellyfin

import com.nendo.argosy.util.AddressCheck
import com.nendo.argosy.util.AddressPick
import com.nendo.argosy.util.ServerAddresses

/**
 * The address that leads to the Jellyfin server with [serverId]. While that is null, only the
 * primary address counts.
 */
suspend fun ServerAddresses.pick(serverId: String?, probe: suspend (String) -> JellyfinPublicSystemInfo?): AddressPick =
    pick { address ->
        val info = probe(address)
        when {
            info == null -> AddressCheck.NO_ANSWER
            if (serverId == null) address == primary else info.id == serverId -> AddressCheck.SAME_SERVER
            else -> AddressCheck.OTHER_SERVER
        }
    }
