package com.nendo.argosy.data.remote.romm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ServerStateTest {

    @Test
    fun `no stored server reads as not configured whatever the connection says`() {
        assertEquals(ServerState.NOT_CONFIGURED, serverStateOf(false, ConnectionState.Disconnected))
        assertEquals(ServerState.NOT_CONFIGURED, serverStateOf(false, ConnectionState.Connecting))
        assertEquals(ServerState.NOT_CONFIGURED, serverStateOf(false, ConnectionState.Failed("down")))
    }

    @Test
    fun `a stored server that is not connected reads as configured offline`() {
        assertEquals(ServerState.CONFIGURED_OFFLINE, serverStateOf(true, ConnectionState.Disconnected))
        assertEquals(ServerState.CONFIGURED_OFFLINE, serverStateOf(true, ConnectionState.Connecting))
        assertEquals(ServerState.CONFIGURED_OFFLINE, serverStateOf(true, ConnectionState.Failed("down")))
    }

    @Test
    fun `a live connection reads as online`() {
        assertEquals(ServerState.ONLINE, serverStateOf(true, ConnectionState.Connected("5.0.0")))
        assertEquals(ServerState.ONLINE, serverStateOf(false, ConnectionState.Connected("5.0.0")))
    }

    @Test
    fun `only not configured lacks a server`() {
        assertFalse(ServerState.NOT_CONFIGURED.isConfigured)
        assertTrue(ServerState.CONFIGURED_OFFLINE.isConfigured)
        assertTrue(ServerState.ONLINE.isConfigured)
    }
}
