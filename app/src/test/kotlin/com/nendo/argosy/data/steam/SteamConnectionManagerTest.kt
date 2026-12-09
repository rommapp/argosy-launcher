package com.nendo.argosy.data.steam

import kotlinx.coroutines.async
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SteamConnectionManagerTest {

    private class FakeDriver : SteamClientDriver {
        var hasAccount = true
        override var sessionDead = false
        var connects = 0
        var disconnects = 0
        var authPrepared = false
        private var listener: (SteamClientEvent) -> Unit = {}

        override fun setListener(listener: (SteamClientEvent) -> Unit) {
            this.listener = listener
        }

        override suspend fun hasSavedAccount(): Boolean = hasAccount

        override fun prepareForAuth() {
            authPrepared = true
        }

        override fun connect() {
            connects++
        }

        override fun disconnect() {
            disconnects++
        }

        fun emit(event: SteamClientEvent) = listener(event)
    }

    private val driver = FakeDriver()

    private fun TestScope.manager() =
        SteamConnectionManager(driver, backgroundScope) { testScheduler.currentTime }

    private fun TestScope.signIn(manager: SteamConnectionManager) {
        val acquired = async { manager.acquire(ACQUIRE_TIMEOUT_MS) }
        runCurrent()
        driver.emit(SteamClientEvent.Connected)
        driver.emit(SteamClientEvent.LoggedOn)
        runCurrent()
        assertTrue(acquired.isCompleted)
        assertEquals(SteamConnectionState.LOGGED_IN, manager.state)
    }

    private val SteamConnectionManager.state get() = status.value.connectionState

    @Test
    fun `acquire without a saved account returns false at once and never connects`() = runTest {
        driver.hasAccount = false
        val manager = manager()

        assertFalse(manager.acquire(ACQUIRE_TIMEOUT_MS))

        assertEquals(0L, testScheduler.currentTime)
        assertEquals(0, driver.connects)
        assertFalse(driver.authPrepared)
        assertEquals(SteamConnectionState.DISCONNECTED, manager.state)
    }

    @Test
    fun `acquire with a saved account connects and returns true once signed in`() = runTest {
        val manager = manager()
        val acquired = async { manager.acquire(ACQUIRE_TIMEOUT_MS) }
        runCurrent()

        assertEquals(1, driver.connects)
        assertEquals(SteamConnectionState.CONNECTING, manager.state)
        assertFalse(acquired.isCompleted)

        driver.emit(SteamClientEvent.Connected)
        runCurrent()
        assertFalse(acquired.isCompleted)

        driver.emit(SteamClientEvent.LoggedOn)
        runCurrent()

        assertTrue(acquired.await())
        assertEquals(SteamConnectionState.LOGGED_IN, manager.state)
    }

    @Test
    fun `acquire gives up at the timeout when sign-in never comes`() = runTest {
        val manager = manager()
        val acquired = async { manager.acquire(SHORT_TIMEOUT_MS) }
        runCurrent()

        advanceTimeBy(SHORT_TIMEOUT_MS - 1)
        runCurrent()
        assertFalse(acquired.isCompleted)

        advanceTimeBy(2)
        runCurrent()
        assertFalse(acquired.await())
    }

    @Test
    fun `acquire while signed in returns at once without connecting again`() = runTest {
        val manager = manager()
        signIn(manager)

        assertTrue(manager.acquire(ACQUIRE_TIMEOUT_MS))

        assertEquals(1, driver.connects)
    }

    @Test
    fun `a second acquire while connecting does not connect again`() = runTest {
        val manager = manager()
        val first = async { manager.acquire(SHORT_TIMEOUT_MS) }
        runCurrent()
        val second = async { manager.acquire(SHORT_TIMEOUT_MS) }
        runCurrent()

        assertEquals(1, driver.connects)
        advanceTimeBy(SHORT_TIMEOUT_MS + 1)
        runCurrent()
        assertFalse(first.await())
        assertFalse(second.await())
    }

    @Test
    fun `an acquire after a connect stuck past the limit connects again`() = runTest {
        val manager = manager()
        val first = async { manager.acquire(SteamConnectionManager.CONNECT_STUCK_MS + 1) }
        runCurrent()
        advanceTimeBy(SteamConnectionManager.CONNECT_STUCK_MS + 2)
        runCurrent()
        assertFalse(first.await())
        assertEquals(SteamConnectionState.CONNECTING, manager.state)

        val second = async { manager.acquire(SHORT_TIMEOUT_MS) }
        runCurrent()

        assertEquals(2, driver.connects)
        advanceTimeBy(SHORT_TIMEOUT_MS + 1)
        runCurrent()
        assertFalse(second.await())
    }

    @Test
    fun `the session closes five minutes after the last acquire`() = runTest {
        val manager = manager()
        signIn(manager)

        advanceTimeBy(SteamConnectionManager.IDLE_TIMEOUT_MS - 1)
        runCurrent()
        assertEquals(0, driver.disconnects)
        assertEquals(SteamConnectionState.LOGGED_IN, manager.state)

        advanceTimeBy(2)
        runCurrent()
        assertEquals(1, driver.disconnects)
        assertEquals(SteamConnectionState.DISCONNECTED, manager.state)
    }

    @Test
    fun `another acquire restarts the idle timeout`() = runTest {
        val manager = manager()
        signIn(manager)
        advanceTimeBy(HALF_IDLE_MS)
        runCurrent()

        assertTrue(manager.acquire(ACQUIRE_TIMEOUT_MS))
        advanceTimeBy(HALF_IDLE_MS + 1)
        runCurrent()
        assertEquals(0, driver.disconnects)

        advanceTimeBy(HALF_IDLE_MS)
        runCurrent()
        assertEquals(1, driver.disconnects)
    }

    @Test
    fun `an open hold keeps the session past the idle timeout and closing it restarts the timeout`() = runTest {
        val manager = manager()
        signIn(manager)
        val hold = manager.hold()

        advanceTimeBy(SteamConnectionManager.IDLE_TIMEOUT_MS * 2)
        runCurrent()
        assertEquals(0, driver.disconnects)

        hold.close()
        advanceTimeBy(SteamConnectionManager.IDLE_TIMEOUT_MS - 1)
        runCurrent()
        assertEquals(0, driver.disconnects)

        advanceTimeBy(2)
        runCurrent()
        assertEquals(1, driver.disconnects)
    }

    @Test
    fun `an unexpected drop inside the session reconnects after the backoff`() = runTest {
        val manager = manager()
        signIn(manager)

        driver.emit(SteamClientEvent.Disconnected(userInitiated = false))
        runCurrent()
        assertEquals(SteamConnectionState.DISCONNECTED, manager.state)
        assertNull(manager.status.value.error)

        advanceTimeBy(FIRST_BACKOFF_MS - 1)
        runCurrent()
        assertEquals(1, driver.connects)

        advanceTimeBy(2)
        runCurrent()
        assertEquals(2, driver.connects)
        assertEquals(SteamConnectionState.CONNECTING, manager.state)
    }

    @Test
    fun `a drop after the idle close never reconnects`() = runTest {
        val manager = manager()
        signIn(manager)
        advanceTimeBy(SteamConnectionManager.IDLE_TIMEOUT_MS + 1)
        runCurrent()

        driver.emit(SteamClientEvent.Disconnected(userInitiated = false))
        advanceTimeBy(SteamConnectionManager.IDLE_TIMEOUT_MS)
        runCurrent()

        assertEquals(1, driver.connects)
    }

    @Test
    fun `a user initiated drop never reconnects`() = runTest {
        val manager = manager()
        signIn(manager)

        driver.emit(SteamClientEvent.Disconnected(userInitiated = true))
        advanceTimeBy(FIRST_BACKOFF_MS * 10)
        runCurrent()

        assertEquals(1, driver.connects)
        assertEquals(SteamConnectionState.DISCONNECTED, manager.state)
    }

    @Test
    fun `a drop with a dead session never reconnects`() = runTest {
        val manager = manager()
        signIn(manager)
        driver.sessionDead = true

        driver.emit(SteamClientEvent.Disconnected(userInitiated = false))
        advanceTimeBy(FIRST_BACKOFF_MS * 10)
        runCurrent()

        assertEquals(1, driver.connects)
    }

    @Test
    fun `reconnecting stops after the attempt limit`() = runTest {
        val manager = manager()
        signIn(manager)

        repeat(SteamConnectionManager.MAX_RECONNECT_ATTEMPTS) { attempt ->
            driver.emit(SteamClientEvent.Disconnected(userInitiated = false))
            advanceTimeBy(SteamConnectionManager.RECONNECT_SETTLE_MS + (1L shl attempt) * 1_000L + 1)
            runCurrent()
        }
        assertEquals(1 + SteamConnectionManager.MAX_RECONNECT_ATTEMPTS, driver.connects)

        driver.emit(SteamClientEvent.Disconnected(userInitiated = false))
        advanceTimeBy(MAX_BACKOFF_MS)
        runCurrent()

        assertTrue(testScheduler.currentTime < SteamConnectionManager.IDLE_TIMEOUT_MS)
        assertEquals(1 + SteamConnectionManager.MAX_RECONNECT_ATTEMPTS, driver.connects)
        assertEquals(SteamConnectionState.DISCONNECTED, manager.state)
    }

    @Test
    fun `a user initiated drop while connecting keeps connecting`() = runTest {
        val manager = manager()
        val acquired = async { manager.acquire(SHORT_TIMEOUT_MS) }
        runCurrent()

        driver.emit(SteamClientEvent.Disconnected(userInitiated = true))
        runCurrent()

        assertEquals(SteamConnectionState.CONNECTING, manager.state)
        advanceTimeBy(SHORT_TIMEOUT_MS + 1)
        runCurrent()
        assertFalse(acquired.await())
    }

    @Test
    fun `a sign-in arriving after the session closed is disconnected`() = runTest {
        val manager = manager()
        val acquired = async { manager.acquire(SHORT_TIMEOUT_MS) }
        runCurrent()
        manager.disconnect()
        assertEquals(1, driver.disconnects)

        driver.emit(SteamClientEvent.LoggedOn)
        runCurrent()

        assertEquals(2, driver.disconnects)
        assertEquals(SteamConnectionState.DISCONNECTED, manager.state)
        advanceTimeBy(SHORT_TIMEOUT_MS + 1)
        runCurrent()
        assertFalse(acquired.await())
    }

    @Test
    fun `warm returns before connecting and connects in the background`() = runTest {
        val manager = manager()

        manager.warm()
        assertEquals(0, driver.connects)

        runCurrent()
        assertEquals(1, driver.connects)
    }

    @Test
    fun `warm without a saved account connects nothing`() = runTest {
        driver.hasAccount = false
        val manager = manager()

        manager.warm()
        runCurrent()

        assertEquals(0, driver.connects)
    }

    @Test
    fun `connecting for auth needs no saved account and skips the saved sign-in`() = runTest {
        driver.hasAccount = false
        val manager = manager()

        manager.connectForAuth()
        assertTrue(driver.authPrepared)
        assertEquals(1, driver.connects)

        driver.emit(SteamClientEvent.Connected)
        assertEquals(SteamConnectionState.CONNECTED, manager.state)
    }

    private companion object {
        const val ACQUIRE_TIMEOUT_MS = 30_000L
        const val SHORT_TIMEOUT_MS = 1_000L
        const val HALF_IDLE_MS = SteamConnectionManager.IDLE_TIMEOUT_MS / 2
        const val FIRST_BACKOFF_MS = SteamConnectionManager.RECONNECT_SETTLE_MS + 1_000L
        const val MAX_BACKOFF_MS = SteamConnectionManager.RECONNECT_SETTLE_MS + 60_000L
    }
}
