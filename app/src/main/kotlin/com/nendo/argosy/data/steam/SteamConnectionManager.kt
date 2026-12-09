package com.nendo.argosy.data.steam

import com.nendo.argosy.util.Logger
import com.nendo.argosy.util.SafeCoroutineScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

enum class SteamConnectionState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    LOGGING_IN,
    LOGGED_IN,
    LOGGED_OUT
}

data class SteamConnectionStatus(
    val connectionState: SteamConnectionState = SteamConnectionState.DISCONNECTED,
    val error: String? = null
)

sealed interface SteamClientEvent {
    data object Connected : SteamClientEvent
    data class Disconnected(val userInitiated: Boolean) : SteamClientEvent
    data object LoggedOn : SteamClientEvent
    data class LogOnFailed(val reason: String) : SteamClientEvent
    data object LoggedOff : SteamClientEvent
}

/**
 * The Steam client the connection manager drives. [connect] signs in with the saved account
 * unless [prepareForAuth] was called first, and every client callback reaches the listener.
 */
interface SteamClientDriver {
    val sessionDead: Boolean
    fun setListener(listener: (SteamClientEvent) -> Unit)
    suspend fun hasSavedAccount(): Boolean
    fun prepareForAuth()
    fun connect()
    fun disconnect()
}

/**
 * Owns the one Steam session in the process. A session opens on [acquire], [warm] or
 * [connectForAuth] and closes [IDLE_TIMEOUT_MS] after the last acquire or the last [hold] is
 * closed, whichever is later. An unexpected drop while the session is open reconnects with
 * backoff; a drop after it closes does not.
 */
@Singleton
class SteamConnectionManager internal constructor(
    private val driver: SteamClientDriver,
    private val scope: CoroutineScope,
    private val now: () -> Long
) {
    @Inject
    constructor(driver: JavaSteamClientDriver) : this(
        driver,
        SafeCoroutineScope(Dispatchers.IO, "SteamConnectionManager"),
        System::currentTimeMillis
    )

    private val lock = Any()
    private val _status = MutableStateFlow(SteamConnectionStatus())
    val status: StateFlow<SteamConnectionStatus> = _status.asStateFlow()

    private val holds = mutableSetOf<Hold>()
    private var sessionOpen = false
    private var idleJob: Job? = null
    private var reconnectJob: Job? = null
    private var reconnectAttempt = 0
    private var connectStartedAt = 0L

    init {
        driver.setListener(::onEvent)
    }

    /**
     * Connects and signs in with the saved account when needed, then waits up to [timeoutMs]
     * for the sign-in. False at once when no Steam account is saved; never starts a QR sign-in.
     */
    suspend fun acquire(timeoutMs: Long): Boolean {
        if (!driver.hasSavedAccount()) return false
        val connectNow = synchronized(lock) {
            sessionOpen = true
            refreshIdleTimer()
            beginConnectIfNeeded()
        }
        if (connectNow) driver.connect()
        return withTimeoutOrNull(timeoutMs) {
            _status.first { it.connectionState == SteamConnectionState.LOGGED_IN }
        } != null
    }

    fun warm() {
        scope.launch { acquire(WARM_TIMEOUT_MS) }
    }

    fun connectForAuth() {
        driver.prepareForAuth()
        synchronized(lock) {
            sessionOpen = true
            reconnectAttempt = 0
            refreshIdleTimer()
            cancelReconnect()
            beginConnect()
        }
        driver.connect()
    }

    /**
     * Keeps the session from closing for idleness until the returned handle is closed; closing
     * the last open handle starts a fresh idle timeout. [disconnect] voids every open handle.
     */
    fun hold(): AutoCloseable {
        val hold = Hold()
        synchronized(lock) {
            holds += hold
            idleJob?.cancel()
            idleJob = null
        }
        return hold
    }

    fun disconnect() {
        synchronized(lock) {
            sessionOpen = false
            holds.clear()
            idleJob?.cancel()
            idleJob = null
            cancelReconnect()
            reconnectAttempt = 0
            _status.value = SteamConnectionStatus()
        }
        driver.disconnect()
    }

    private inner class Hold : AutoCloseable {
        override fun close() {
            synchronized(lock) {
                if (holds.remove(this)) refreshIdleTimer()
            }
        }
    }

    private fun refreshIdleTimer() {
        if (!sessionOpen || holds.isNotEmpty()) return
        idleJob?.cancel()
        idleJob = scope.launch {
            delay(IDLE_TIMEOUT_MS)
            val idle = synchronized(lock) { sessionOpen && holds.isEmpty() }
            if (idle) {
                Logger.debug(TAG, "Steam idle for ${IDLE_TIMEOUT_MS / 1000}s, disconnecting")
                disconnect()
            }
        }
    }

    private fun beginConnectIfNeeded(): Boolean {
        when (_status.value.connectionState) {
            SteamConnectionState.CONNECTED,
            SteamConnectionState.LOGGING_IN,
            SteamConnectionState.LOGGED_IN -> return false
            SteamConnectionState.CONNECTING ->
                if (now() - connectStartedAt < CONNECT_STUCK_MS) return false
            SteamConnectionState.DISCONNECTED,
            SteamConnectionState.LOGGED_OUT -> Unit
        }
        cancelReconnect()
        beginConnect()
        return true
    }

    private fun cancelReconnect() {
        reconnectJob?.cancel()
        reconnectJob = null
    }

    private fun beginConnect() {
        connectStartedAt = now()
        _status.update { it.copy(connectionState = SteamConnectionState.CONNECTING, error = null) }
    }

    private fun onEvent(event: SteamClientEvent) {
        when (event) {
            SteamClientEvent.Connected -> onConnected()
            SteamClientEvent.LoggedOn -> onLoggedOn()
            is SteamClientEvent.LogOnFailed -> _status.update {
                it.copy(connectionState = SteamConnectionState.LOGGED_OUT, error = "Login failed: ${event.reason}")
            }
            SteamClientEvent.LoggedOff -> _status.update {
                it.copy(connectionState = SteamConnectionState.LOGGED_OUT)
            }
            is SteamClientEvent.Disconnected -> onDisconnected(event.userInitiated)
        }
    }

    private fun onConnected() {
        val closed = synchronized(lock) {
            if (sessionOpen) {
                _status.update { it.copy(connectionState = SteamConnectionState.CONNECTED, error = null) }
            }
            !sessionOpen
        }
        if (closed) driver.disconnect()
    }

    private fun onLoggedOn() {
        val closed = synchronized(lock) {
            if (sessionOpen) {
                reconnectAttempt = 0
                _status.update {
                    it.copy(connectionState = SteamConnectionState.LOGGED_IN, error = null)
                }
            }
            !sessionOpen
        }
        if (closed) driver.disconnect()
    }

    private fun onDisconnected(userInitiated: Boolean) {
        synchronized(lock) { recordDisconnect(userInitiated) }
    }

    private fun recordDisconnect(userInitiated: Boolean) {
        if (userInitiated && _status.value.connectionState == SteamConnectionState.CONNECTING) return
        val reconnect = !userInitiated && sessionOpen && !driver.sessionDead &&
            reconnectAttempt < MAX_RECONNECT_ATTEMPTS
        val error = when {
            userInitiated || reconnect -> null
            sessionOpen && reconnectAttempt >= MAX_RECONNECT_ATTEMPTS ->
                "Reconnect failed after $MAX_RECONNECT_ATTEMPTS attempts"
            else -> "Connection lost"
        }
        _status.update { it.copy(connectionState = SteamConnectionState.DISCONNECTED, error = error) }
        if (reconnect) scheduleReconnect()
    }

    private fun scheduleReconnect() {
        val delayMs = RECONNECT_SETTLE_MS + minOf(1L shl reconnectAttempt, MAX_BACKOFF_SECONDS) * 1000
        reconnectAttempt++
        Logger.debug(TAG, "Steam reconnect attempt $reconnectAttempt in ${delayMs}ms")
        cancelReconnect()
        reconnectJob = scope.launch {
            delay(delayMs)
            val connectNow = synchronized(lock) {
                reconnectJob = null
                if (sessionOpen && !driver.sessionDead) {
                    beginConnect()
                    true
                } else {
                    false
                }
            }
            if (connectNow) driver.connect()
        }
    }

    companion object {
        private const val TAG = "SteamConnectionManager"
        const val IDLE_TIMEOUT_MS = 5 * 60 * 1000L
        const val WARM_TIMEOUT_MS = 30_000L
        const val CONNECT_STUCK_MS = 30_000L
        const val RECONNECT_SETTLE_MS = 500L
        const val MAX_RECONNECT_ATTEMPTS = 5
        private const val MAX_BACKOFF_SECONDS = 60L
    }
}
