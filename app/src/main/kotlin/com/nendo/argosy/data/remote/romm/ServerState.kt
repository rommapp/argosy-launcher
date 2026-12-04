package com.nendo.argosy.data.remote.romm

/**
 * Whether a RomM server is part of this install at all, and whether it answers right now.
 * [NOT_CONFIGURED] means no stored address for the active account; a live connection always
 * reads as [ONLINE].
 */
enum class ServerState {
    NOT_CONFIGURED,
    CONFIGURED_OFFLINE,
    ONLINE;

    val isConfigured: Boolean get() = this != NOT_CONFIGURED
}

fun serverStateOf(configured: Boolean, connection: ConnectionState): ServerState = when {
    connection is ConnectionState.Connected -> ServerState.ONLINE
    configured -> ServerState.CONFIGURED_OFFLINE
    else -> ServerState.NOT_CONFIGURED
}
