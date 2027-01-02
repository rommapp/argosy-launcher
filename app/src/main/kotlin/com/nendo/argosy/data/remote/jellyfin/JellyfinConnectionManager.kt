package com.nendo.argosy.data.remote.jellyfin

import android.annotation.SuppressLint
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import com.nendo.argosy.data.preferences.JellyfinPreferences
import com.nendo.argosy.data.preferences.JellyfinPreferencesRepository
import com.nendo.argosy.data.remote.ssl.isClientCertificateRejection
import com.nendo.argosy.util.AddressPick
import com.nendo.argosy.util.Logger
import com.nendo.argosy.util.ServerAddresses
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.TimeSource

private const val TAG = "JellyfinConnectionManager"
private const val QUICK_CONNECT_POLL_INTERVAL_MS = 2_000L
private const val QUICK_CONNECT_TIMEOUT_MS = 300_000L
private const val QUICK_CONNECT_MAX_CONSECUTIVE_FAILURES = 5
private const val RECENT_CONNECT_MS = 5_000L
private const val ADDRESS_CHECK_TIMEOUT_MS = 15_000L
private const val HTTP_UNAUTHORIZED = 401
private const val HTTP_FORBIDDEN = 403
private const val HTTP_NOT_FOUND = 404
private const val SIGN_IN_EXPIRED_MESSAGE = "Sign in to Jellyfin again"
private const val UNREACHABLE_MESSAGE = "Could not reach the server"
const val JELLYFIN_CLIENT_CERTIFICATE_REQUIRED = "client_certificate_required"

sealed class JellyfinConnectionState {
    data object Disconnected : JellyfinConnectionState()
    data object Connecting : JellyfinConnectionState()
    data class Connected(val capabilities: JellyfinCapabilities) : JellyfinConnectionState()
    data class Failed(val reason: String) : JellyfinConnectionState()
}

/**
 * What the user needs to see while a Quick Connect attempt is in flight. [AwaitingApproval] carries
 * the code the user types into a client that is already signed in; there is nothing else for them
 * to act on, so the code is the whole state.
 */
sealed class JellyfinQuickConnectState {
    data object Idle : JellyfinQuickConnectState()
    data class AwaitingApproval(val code: String) : JellyfinQuickConnectState()
    data object Authenticating : JellyfinQuickConnectState()
    data class Succeeded(val userName: String?) : JellyfinQuickConnectState()
    data class Failed(val reason: String) : JellyfinQuickConnectState()
}

sealed class JellyfinSignInResult {
    data class Success(val userId: String, val userName: String?) : JellyfinSignInResult()
    data object Expired : JellyfinSignInResult()
    data class Failed(val reason: String) : JellyfinSignInResult()
}

/**
 * The three moments a sign-in caller has to render, in the order they happen.
 *
 * Kept as a plain callback bundle rather than a reference to the settings delegate so this stays a
 * data-layer type: the settings delegate lives in the ui layer and dependencies run inward only.
 * The three map one-to-one onto its `onQuickConnectStarted` / `onSignedIn` / `onSignInFailed`.
 */
data class JellyfinSignInCallbacks(
    val onCodeIssued: (String) -> Unit = {},
    val onSignedIn: (String?) -> Unit = {},
    val onFailed: (String) -> Unit = {}
)

/**
 * Owns the Jellyfin identity: which server, which device, which token, and whether any of it still
 * works.
 *
 * Quick Connect is the primary path because a controller has no keyboard. Username and password
 * remain as the fallback for a server that has Quick Connect switched off, which is a per-server
 * setting rather than a version fact and so is read from the server rather than assumed.
 *
 * A typed address is validated against `/System/Info/Public` before any credential is collected, so
 * a typo fails at the address rather than as a rejected login.
 */
@Singleton
class JellyfinConnectionManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val jellyfinPreferencesRepository: JellyfinPreferencesRepository,
    private val apiFactory: JellyfinApiFactory,
    private val serverDiscovery: JellyfinServerDiscovery
) {
    private var api: JellyfinApi? = null
    @Volatile private var baseUrl: String = ""
    @Volatile var addresses: ServerAddresses? = null
        private set
    private var userId: String? = null
    private var deviceId: String? = null

    private val connectMutex = Mutex()
    @Volatile private var lastConnect: RecentConnect? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var networkCallbackRegistered = false

    private val _connectionState = MutableStateFlow<JellyfinConnectionState>(
        JellyfinConnectionState.Disconnected
    )
    val connectionState: StateFlow<JellyfinConnectionState> = _connectionState.asStateFlow()

    private val _quickConnectState = MutableStateFlow<JellyfinQuickConnectState>(
        JellyfinQuickConnectState.Idle
    )
    val quickConnectState: StateFlow<JellyfinQuickConnectState> = _quickConnectState.asStateFlow()

    fun getApi(): JellyfinApi? = api

    fun getBaseUrl(): String = baseUrl

    fun getUserId(): String? = userId

    fun getDeviceId(): String? = deviceId

    fun getDeviceName(): String = "${Build.MANUFACTURER} ${Build.MODEL}".trim()

    fun isConnected(): Boolean = _connectionState.value is JellyfinConnectionState.Connected

    fun getCapabilities(): JellyfinCapabilities =
        (_connectionState.value as? JellyfinConnectionState.Connected)?.capabilities
            ?: JellyfinCapabilities.NONE

    /**
     * Restores the stored session at startup. A stored token that no longer works leaves the state
     * failed rather than clearing the credentials: a server that is merely unreachable must not cost
     * the user their sign-in.
     */
    suspend fun initialize(force: Boolean = false) {
        val prefs = jellyfinPreferencesRepository.preferences.first()
        deviceId = prefs.deviceId ?: ensureDeviceId()
        val stored = adoptStoredIdentity(prefs) ?: return
        registerNetworkCallback()
        if (!force && isRecentConnect(baseUrl, prefs.accessToken)) return
        val pick = pickAddress(stored, prefs.serverId)
        if (pick !is AddressPick.Found) Logger.info(TAG, "no address leads to the server: ${pick::class.simpleName}")
        when (pick) {
            is AddressPick.Found -> connect(pick.address, prefs.accessToken, prefs.userId, force)
            AddressPick.DifferentServer -> failConnection(SIGN_IN_EXPIRED_MESSAGE)
            AddressPick.Unreachable -> failConnection(UNREACHABLE_MESSAGE)
        }
    }

    private suspend fun pickAddress(stored: ServerAddresses, serverId: String?): AddressPick =
        if (stored.second == null) {
            AddressPick.Found(stored.primary)
        } else {
            stored.pick(serverId, ::publicInfoAt)
        }

    private suspend fun publicInfoAt(address: String): JellyfinPublicSystemInfo? =
        withTimeoutOrNull(ADDRESS_CHECK_TIMEOUT_MS) { (validateServer(address) as? JellyfinResult.Success)?.data }

    suspend fun answersAt(address: String): Boolean = publicInfoAt(address) != null

    /**
     * Whether [second] is known to lead to another server than [primary] does. False when either
     * cannot be asked.
     */
    suspend fun leadsElsewhere(primary: String, second: String): Boolean = coroutineScope {
        val probes = listOf(primary, second).map { async { publicInfoAt(it) } }
        val known = probes.first().await()?.id ?: jellyfinPreferencesRepository.preferences.first().serverId
        val other = probes.last().await()?.id
        known != null && other != null && known != other
    }

    private suspend fun failConnection(reason: String) = connectMutex.withLock {
        api = null
        _connectionState.value = JellyfinConnectionState.Failed(reason)
    }

    /**
     * Makes the configured server and account current before anything is asked of the network.
     *
     * Image addresses are built from the base address, so a cold start with no reachable server
     * would otherwise produce relative addresses: no artwork offline, and a cache keyed on those
     * addresses missing bytes it already holds for the same images.
     */
    private fun adoptStoredIdentity(prefs: JellyfinPreferences): ServerAddresses? {
        val primary = prefs.serverUrl?.takeIf { it.isNotBlank() }?.let(::normalizeServerUrl) ?: return null
        val stored = ServerAddresses(primary, prefs.secondServerUrl?.takeIf { it.isNotBlank() }?.let(::normalizeServerUrl))
        addresses = stored
        if (baseUrl !in stored.inOrder) baseUrl = primary
        if (userId == null) userId = prefs.userId
        return stored
    }

    private fun registerNetworkCallback() {
        if (networkCallbackRegistered) return
        val connectivity = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return
        networkCallbackRegistered = true
        connectivity.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                if (isConnected() && addresses?.second == null) return
                scope.launch { reconnectStoredSession() }
            }
        })
    }

    private suspend fun reconnectStoredSession() {
        val prefs = jellyfinPreferencesRepository.preferences.first()
        val stored = adoptStoredIdentity(prefs) ?: return
        if (prefs.accessToken.isNullOrBlank() || isRecentConnect(baseUrl, prefs.accessToken)) return
        val found = pickAddress(stored, prefs.serverId) as? AddressPick.Found ?: return
        if (isConnected() && found.address == baseUrl) return
        Logger.info(TAG, "network available, retrying the stored session")
        connect(found.address, prefs.accessToken, prefs.userId)
    }

    suspend fun discoverServers(): List<JellyfinDiscoveredServer> = serverDiscovery.discover()

    /**
     * Confirms an address is a Jellyfin server before anything is asked of the user. Runs
     * unauthenticated, so it works while the client holds no token at all.
     */
    suspend fun validateServer(serverUrl: String): JellyfinResult<JellyfinPublicSystemInfo> {
        val normalized = normalizeServerUrl(serverUrl)
        val probe = apiFactory.create(normalized, ensureDeviceId(), getDeviceName(), null)
        return try {
            val response = probe.getPublicSystemInfo()
            val body = response.body()
            when {
                !response.isSuccessful -> JellyfinResult.Error(
                    "Server did not answer as Jellyfin",
                    response.code()
                )
                body == null || body.version.isNullOrBlank() ->
                    JellyfinResult.Error("Server did not report a version")
                else -> JellyfinResult.Success(body)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            JellyfinResult.Error(e.message ?: UNREACHABLE_MESSAGE)
        }
    }

    /**
     * Runs the whole Quick Connect exchange: initiate, hand the code to the caller, poll until the
     * user approves it on a signed-in client, then redeem the secret for a token.
     *
     * The poll is bounded on a monotonic clock rather than by counting sleeps, so a slow network
     * cannot stretch the attempt past the window the server keeps the request open for. Transient
     * failures are retried; only an outright rejection of the secret ends it early, because a device
     * that gives up on one bad response strands a user who is mid-approval.
     */
    suspend fun signInWithQuickConnect(
        serverUrl: String,
        callbacks: JellyfinSignInCallbacks = JellyfinSignInCallbacks()
    ): JellyfinSignInResult {
        val normalized = signInAddress(serverUrl)
        val device = ensureDeviceId()
        val client = apiFactory.create(normalized, device, getDeviceName(), null)

        val initiated = try {
            val response = client.initiateQuickConnect()
            if (response.rejectedClientCertificate()) {
                return failQuickConnect(callbacks, JELLYFIN_CLIENT_CERTIFICATE_REQUIRED)
            }
            response.body().takeIf { response.isSuccessful }
                ?: return failQuickConnect(callbacks, "Quick Connect is not available on this server")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val reason = e.failureReason(normalized, "Could not start Quick Connect")
            return failQuickConnect(callbacks, reason)
        }

        _quickConnectState.value = JellyfinQuickConnectState.AwaitingApproval(initiated.code)
        callbacks.onCodeIssued(initiated.code)

        return when (val polled = pollQuickConnectUntilResolved(client, initiated.secret)) {
            is QuickConnectPoll.Approved -> redeemQuickConnect(normalized, client, initiated.secret, callbacks)
            QuickConnectPoll.Expired -> {
                _quickConnectState.value = JellyfinQuickConnectState.Failed("The code expired")
                callbacks.onFailed("The code expired")
                JellyfinSignInResult.Expired
            }
            is QuickConnectPoll.Failed -> failQuickConnect(callbacks, polled.message)
        }
    }

    suspend fun signInWithPassword(
        serverUrl: String,
        username: String,
        password: String,
        callbacks: JellyfinSignInCallbacks = JellyfinSignInCallbacks()
    ): JellyfinSignInResult {
        val normalized = signInAddress(serverUrl)
        val client = apiFactory.create(normalized, ensureDeviceId(), getDeviceName(), null)
        return try {
            val response = client.authenticateByName(
                JellyfinAuthenticateByNameRequest(username = username, pw = password)
            )
            val body = response.body()?.takeIf { !it.accessToken.isNullOrBlank() }
            if (!response.isSuccessful || body == null) {
                val reason = when {
                    response.code() == HTTP_UNAUTHORIZED -> "Wrong username or password"
                    response.rejectedClientCertificate() -> JELLYFIN_CLIENT_CERTIFICATE_REQUIRED
                    else -> "Sign-in was refused by the server"
                }
                callbacks.onFailed(reason)
                JellyfinSignInResult.Failed(reason)
            } else {
                completeSignIn(normalized, body, callbacks)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val reason = e.failureReason(normalized, UNREACHABLE_MESSAGE)
            callbacks.onFailed(reason)
            JellyfinSignInResult.Failed(reason)
        }
    }

    private suspend fun signInAddress(serverUrl: String): String {
        val primary = normalizeServerUrl(serverUrl)
        val prefs = jellyfinPreferencesRepository.preferences.first()
        val stored = adoptStoredIdentity(prefs)?.takeIf { it.primary == primary } ?: return primary
        return (pickAddress(stored, prefs.serverId) as? AddressPick.Found)?.address ?: primary
    }

    private fun Throwable.failureReason(url: String, fallback: String): String =
        if (isClientCertificateRejection(apiFactory.requestedClientCertificate(url))) {
            JELLYFIN_CLIENT_CERTIFICATE_REQUIRED
        } else {
            message ?: fallback
        }

    private fun retrofit2.Response<*>.rejectedClientCertificate(): Boolean =
        !isSuccessful && isClientCertificateRejection(code(), runCatching { errorBody()?.string() }.getOrNull())

    suspend fun signOut() {
        connectMutex.withLock {
            api = null
            userId = null
            baseUrl = ""
            addresses = null
            _connectionState.value = JellyfinConnectionState.Disconnected
            _quickConnectState.value = JellyfinQuickConnectState.Idle
        }
        jellyfinPreferencesRepository.clearCredentials()
    }

    fun clearQuickConnectState() {
        _quickConnectState.value = JellyfinQuickConnectState.Idle
    }

    private suspend fun redeemQuickConnect(
        normalizedUrl: String,
        client: JellyfinApi,
        secret: String,
        callbacks: JellyfinSignInCallbacks
    ): JellyfinSignInResult {
        _quickConnectState.value = JellyfinQuickConnectState.Authenticating
        return try {
            val response = client.authenticateWithQuickConnect(
                JellyfinAuthenticateWithQuickConnectRequest(secret)
            )
            val body = response.body()?.takeIf { !it.accessToken.isNullOrBlank() }
            if (!response.isSuccessful || body == null) {
                failQuickConnect(callbacks, "The server would not complete the sign-in")
            } else {
                val outcome = completeSignIn(normalizedUrl, body, callbacks)
                if (outcome is JellyfinSignInResult.Success) {
                    _quickConnectState.value = JellyfinQuickConnectState.Succeeded(outcome.userName)
                }
                outcome
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failQuickConnect(callbacks, e.message ?: "The sign-in could not be completed")
        }
    }

    private suspend fun completeSignIn(
        normalizedUrl: String,
        auth: JellyfinAuthenticationResult,
        callbacks: JellyfinSignInCallbacks
    ): JellyfinSignInResult {
        val token = auth.accessToken.orEmpty()
        val signedInUser = auth.user
            ?: return failQuickConnect(callbacks, "The server did not identify the signed-in user")
        if (normalizedUrl != addresses?.second) jellyfinPreferencesRepository.setServerUrl(normalizedUrl)
        adoptStoredIdentity(jellyfinPreferencesRepository.preferences.first())
        jellyfinPreferencesRepository.setCredentials(token, signedInUser.id, signedInUser.name)
        connect(normalizedUrl, token, signedInUser.id)
        callbacks.onSignedIn(signedInUser.name)
        Logger.info(TAG, "signed in as ${signedInUser.id}")
        return JellyfinSignInResult.Success(signedInUser.id, signedInUser.name)
    }

    private fun failQuickConnect(
        callbacks: JellyfinSignInCallbacks,
        reason: String
    ): JellyfinSignInResult {
        _quickConnectState.value = JellyfinQuickConnectState.Failed(reason)
        callbacks.onFailed(reason)
        return JellyfinSignInResult.Failed(reason)
    }

    private sealed class QuickConnectPoll {
        data object Approved : QuickConnectPoll()
        data object Expired : QuickConnectPoll()
        data class Failed(val message: String) : QuickConnectPoll()
    }

    private enum class QuickConnectAttempt { APPROVED, PENDING, EXPIRED, UNREACHABLE }

    private suspend fun pollQuickConnectUntilResolved(
        client: JellyfinApi,
        secret: String
    ): QuickConnectPoll {
        val started = TimeSource.Monotonic.markNow()
        var consecutiveFailures = 0
        while (true) {
            currentCoroutineContext().ensureActive()
            delay(QUICK_CONNECT_POLL_INTERVAL_MS)
            if (started.elapsedNow().inWholeMilliseconds >= QUICK_CONNECT_TIMEOUT_MS) {
                return QuickConnectPoll.Expired
            }
            when (attemptQuickConnectPoll(client, secret)) {
                QuickConnectAttempt.APPROVED -> return QuickConnectPoll.Approved
                QuickConnectAttempt.EXPIRED -> return QuickConnectPoll.Expired
                QuickConnectAttempt.PENDING -> consecutiveFailures = 0
                QuickConnectAttempt.UNREACHABLE -> {
                    consecutiveFailures++
                    if (consecutiveFailures >= QUICK_CONNECT_MAX_CONSECUTIVE_FAILURES) {
                        return QuickConnectPoll.Failed("Lost contact with the server")
                    }
                }
            }
        }
    }

    private suspend fun attemptQuickConnectPoll(
        client: JellyfinApi,
        secret: String
    ): QuickConnectAttempt = try {
        val response = client.pollQuickConnect(secret)
        when {
            response.code() == HTTP_NOT_FOUND -> QuickConnectAttempt.EXPIRED
            !response.isSuccessful -> QuickConnectAttempt.UNREACHABLE
            response.body()?.authenticated == true -> QuickConnectAttempt.APPROVED
            else -> QuickConnectAttempt.PENDING
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Logger.debug(TAG, "quick connect poll failed: ${e.message}")
        QuickConnectAttempt.UNREACHABLE
    }

    /**
     * Establishes the connection and proves the token still works.
     *
     * `/System/Info/Public` answers the same to a client with no credentials at all, so on its own it
     * says only that a Jellyfin server is there. The identity call is what separates a live session
     * from a revoked one - without it a token the server has forgotten reads as connected while every
     * request behind it is refused.
     */
    private suspend fun connect(
        serverUrl: String,
        token: String?,
        signedInUserId: String?,
        force: Boolean = false
    ) = withContext(Dispatchers.IO) { connectOnIo(serverUrl, token, signedInUserId, force) }

    private suspend fun connectOnIo(serverUrl: String, token: String?, signedInUserId: String?, force: Boolean) {
        connectMutex.withLock {
            val normalized = normalizeServerUrl(serverUrl)
            if (!force && isRecentConnect(normalized, token)) return
            _connectionState.value = JellyfinConnectionState.Connecting
            baseUrl = normalized
            val device = ensureDeviceId()
            val client = apiFactory.create(normalized, device, getDeviceName(), token)
            val info = try {
                client.getPublicSystemInfo().takeIf { it.isSuccessful }?.body()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.info(TAG, "connect failed: ${e.message}")
                null
            }
            val version = info?.version
            if (info == null || version.isNullOrBlank()) {
                api = null
                _connectionState.value = JellyfinConnectionState.Failed(UNREACHABLE_MESSAGE)
                return
            }
            val identity = if (token.isNullOrBlank()) TokenCheck.Skipped else verifyToken(client)
            if (identity is TokenCheck.Rejected) {
                api = null
                _connectionState.value = JellyfinConnectionState.Failed(SIGN_IN_EXPIRED_MESSAGE)
                Logger.info(TAG, "stored token was refused by ${info.serverName}")
                return
            }
            if (identity is TokenCheck.Unreachable) {
                api = null
                _connectionState.value = JellyfinConnectionState.Failed(UNREACHABLE_MESSAGE)
                return
            }
            if (identity is TokenCheck.Valid) rememberServerId(info.id)
            api = client
            userId = (identity as? TokenCheck.Valid)?.userId ?: signedInUserId ?: userId
            _connectionState.value = JellyfinConnectionState.Connected(
                JellyfinCapabilities.from(
                    version = version,
                    serverName = info.serverName,
                    quickConnectEnabled = readQuickConnectEnabled(client)
                )
            )
            lastConnect = RecentConnect(normalized, token, SystemClock.elapsedRealtime())
            Logger.info(TAG, "connected to ${info.serverName} $version")
        }
    }

    private data class RecentConnect(val serverUrl: String, val token: String?, val at: Long)

    private fun isRecentConnect(serverUrl: String, token: String?): Boolean {
        val recent = lastConnect ?: return false
        return isConnected() && recent.serverUrl == serverUrl && recent.token == token &&
            SystemClock.elapsedRealtime() - recent.at < RECENT_CONNECT_MS
    }

    private suspend fun rememberServerId(serverId: String?) {
        if (serverId.isNullOrBlank() || jellyfinPreferencesRepository.preferences.first().serverId == serverId) return
        jellyfinPreferencesRepository.setServerId(serverId)
    }

    private sealed class TokenCheck {
        data object Skipped : TokenCheck()
        data class Valid(val userId: String?) : TokenCheck()
        data object Rejected : TokenCheck()
        data object Unreachable : TokenCheck()
    }

    private suspend fun verifyToken(client: JellyfinApi): TokenCheck = try {
        val response = client.getCurrentUser()
        when {
            response.code() == HTTP_UNAUTHORIZED || response.code() == HTTP_FORBIDDEN -> TokenCheck.Rejected
            response.isSuccessful -> TokenCheck.Valid(response.body()?.id)
            else -> TokenCheck.Unreachable
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Logger.info(TAG, "identity check failed: ${e.message}")
        TokenCheck.Unreachable
    }

    private suspend fun readQuickConnectEnabled(client: JellyfinApi): Boolean? = try {
        val response = client.isQuickConnectEnabled()
        if (response.isSuccessful) response.body() else null
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    /**
     * The device id is the identity the server ties Quick Connect approvals and transcode sessions
     * to, so it has to outlive a process and survive a reinstall of the app's caches. It is derived
     * once and then persisted; a device that refuses to report an android id gets a random one,
     * which is stable from the moment it is stored.
     */
    @SuppressLint("HardwareIds")
    private suspend fun ensureDeviceId(): String {
        deviceId?.let { return it }
        val stored = jellyfinPreferencesRepository.preferences.first().deviceId
        if (!stored.isNullOrBlank()) {
            deviceId = stored
            return stored
        }
        val androidId = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        val generated = if (!androidId.isNullOrBlank()) "argosy-$androidId" else "argosy-${UUID.randomUUID()}"
        jellyfinPreferencesRepository.setDeviceId(generated)
        deviceId = generated
        return generated
    }

    companion object {
        fun normalizeServerUrl(url: String): String = url.trim().trimEnd('/')
    }
}
