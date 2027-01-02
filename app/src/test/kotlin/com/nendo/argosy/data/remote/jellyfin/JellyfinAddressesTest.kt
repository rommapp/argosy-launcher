package com.nendo.argosy.data.remote.jellyfin

import com.nendo.argosy.util.AddressPick
import com.nendo.argosy.util.ServerAddresses
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JellyfinAddressesTest {

    private val home = "http://192.168.1.20:8096"
    private val away = "http://100.101.102.103:8096"

    private fun server(id: String) = JellyfinPublicSystemInfo(id = id, version = "10.10.0")

    private suspend fun ServerAddresses.pickFrom(serverId: String?, vararg answers: Pair<String, String>) =
        pick(serverId) { address -> answers.toMap()[address]?.let(::server) }

    @Test
    fun `the home address is tried first whichever field it is in`() {
        assertEquals(listOf(home, away), ServerAddresses(home, away).inOrder)
        assertEquals(listOf(home, away), ServerAddresses(away, home).inOrder)
    }

    @Test
    fun `two addresses of the same kind keep the order they were given`() {
        val other = "https://media.example.com"
        assertEquals(listOf(other, away), ServerAddresses(other, away).inOrder)
        assertEquals(listOf(away, other), ServerAddresses(away, other).inOrder)
    }

    @Test
    fun `home network addresses are told apart from the others`() {
        listOf(home, "10.0.0.5:8096", "http://172.16.0.9", "http://media.local", "http://nas:8096").forEach {
            assertTrue(it, ServerAddresses.isOnHomeNetwork(it))
        }
        listOf(away, "http://172.32.0.9", "https://jellyfin.example.com", "http://nas.tail1234.ts.net", "http://[fd7a::1]:8096")
            .forEach { assertFalse(it, ServerAddresses.isOnHomeNetwork(it)) }
    }

    @Test
    fun `both answering picks home, one answering picks that one`() = runTest {
        val addresses = ServerAddresses(away, home)

        assertEquals(AddressPick.Found(home), addresses.pickFrom("a", home to "a", away to "a"))
        assertEquals(AddressPick.Found(away), addresses.pickFrom("a", away to "a"))
        assertEquals(AddressPick.Unreachable, addresses.pickFrom("a"))
    }

    @Test
    fun `somebody else's server at the home address is passed over`() = runTest {
        val addresses = ServerAddresses(home, away)

        assertEquals(AddressPick.Found(away), addresses.pickFrom("a", home to "b", away to "a"))
        assertEquals(AddressPick.DifferentServer, addresses.pickFrom("a", home to "b"))
    }

    @Test
    fun `a server whose id is not known yet is only trusted at its primary address`() = runTest {
        val addresses = ServerAddresses(away, home)

        assertEquals(AddressPick.Found(away), addresses.pickFrom(null, home to "a", away to "a"))
        assertEquals(AddressPick.DifferentServer, addresses.pickFrom(null, home to "a"))
    }

    @Test
    fun `home answering does not wait for the other address`() = runTest {
        val pick = ServerAddresses(home, away).pick("a") { if (it == away) awaitCancellation() else server("a") }

        assertEquals(AddressPick.Found(home), pick)
    }

    @Test
    fun `home that never answers gives way soon after the other address answers`() = runTest {
        val pick = ServerAddresses(home, away).pick("a") { if (it == home) awaitCancellation() else server("a") }

        assertEquals(AddressPick.Found(away), pick)
        assertEquals(ServerAddresses.HEAD_START_MS, testScheduler.currentTime)
    }

    @Test
    fun `a slow server is waited for while nothing else answers`() = runTest {
        val pick = ServerAddresses(home, away).pick("a") { if (it == home) null else server("a").also { delay(12_000) } }

        assertEquals(AddressPick.Found(away), pick)
    }

    @Test
    fun `home answering a little later still wins`() = runTest {
        val pick = ServerAddresses(home, away).pick("a") { server("a").also { _ -> if (it == home) delay(1_000) } }

        assertEquals(AddressPick.Found(home), pick)
    }

    @Test
    fun `a url moves between the two addresses and nothing else does`() {
        val addresses = ServerAddresses(home, away)

        assertEquals("$away/Items/1/Images/Primary", addresses.moved("$home/Items/1/Images/Primary", away))
        assertEquals("$home/Items/1/Images/Primary", addresses.moved("$away/Items/1/Images/Primary", home))
        assertNull(addresses.moved("https://romm.example.com/cover.png", away))
        assertNull(addresses.moved("${home}1/cover.png", away))
    }
}
