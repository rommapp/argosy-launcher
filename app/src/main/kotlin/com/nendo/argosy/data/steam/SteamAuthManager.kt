package com.nendo.argosy.data.steam

import android.util.Log
import com.nendo.argosy.R
import com.nendo.argosy.data.local.dao.SteamAccountDao
import com.nendo.argosy.core.notification.NotificationManager
import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.core.notification.NotificationType
import com.nendo.argosy.data.local.entity.SteamAccountEntity
import com.nendo.argosy.data.security.StoredSecret
import `in`.dragonbra.javasteam.enums.EOSType
import `in`.dragonbra.javasteam.enums.EResult
import `in`.dragonbra.javasteam.protobufs.steamclient.SteammessagesAuthSteamclient.CAuthentication_Token_Revoke_Request
import `in`.dragonbra.javasteam.protobufs.steamclient.SteammessagesAuthSteamclient.EAuthTokenRevokeAction
import `in`.dragonbra.javasteam.rpc.service.Authentication
import `in`.dragonbra.javasteam.steam.handlers.steamunifiedmessages.SteamUnifiedMessages
import `in`.dragonbra.javasteam.steam.authentication.AuthPollResult
import `in`.dragonbra.javasteam.steam.authentication.AuthSessionDetails
import `in`.dragonbra.javasteam.steam.authentication.QrAuthSession
import `in`.dragonbra.javasteam.steam.steamclient.SteamClient
import `in`.dragonbra.javasteam.steam.handlers.steamuser.SteamUser
import `in`.dragonbra.javasteam.steam.handlers.steamuser.LogOnDetails
import `in`.dragonbra.javasteam.steam.handlers.steamuser.callback.LoggedOnCallback
import `in`.dragonbra.javasteam.types.SteamID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.future.await
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "SteamAuthManager"
private const val TOKEN_REVOKE_TIMEOUT_MS = 5_000L

sealed class QrAuthState {
    data object Idle : QrAuthState()
    data object Starting : QrAuthState()
    data class WaitingForScan(val challengeUrl: String) : QrAuthState()
    data object Polling : QrAuthState()
    data class Success(val username: String, val steamId: Long) : QrAuthState()
    data class Error(val message: String) : QrAuthState()
}

sealed class SteamAuthEvent {
    data class LoggedIn(val steamId: Long, val username: String) : SteamAuthEvent()
    data object LoggedOut : SteamAuthEvent()
    data class LoginFailed(val reason: String) : SteamAuthEvent()
}

@Singleton
class SteamAuthManager @Inject constructor(
    private val steamAccountDao: SteamAccountDao,
    private val steamAchievementDao: com.nendo.argosy.data.local.dao.SteamAchievementDao,
    private val notificationManager: NotificationManager,
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context,
    private val steamConnection: dagger.Lazy<SteamConnectionManager>
) {
    private val loginID: Int by lazy {
        val androidId = android.provider.Settings.Secure.getString(
            context.contentResolver,
            android.provider.Settings.Secure.ANDROID_ID
        ).orEmpty()
        "${android.os.Build.MANUFACTURER}_${android.os.Build.MODEL}_${androidId}_argosy".hashCode() and 0x7FFFFFFF
    }

    private val machineName: String by lazy {
        "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}"
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var steamClient: SteamClient? = null
    private var steamUser: SteamUser? = null
    private var qrAuthSession: QrAuthSession? = null
    private var authPollJob: Job? = null
    var connectingForAuth = false
    private var lastClientId: Long? = null
    @Volatile var sessionDead = false
        private set
    @Volatile private var rateLimited = false

    private val _qrAuthState = MutableStateFlow<QrAuthState>(QrAuthState.Idle)
    val qrAuthState: StateFlow<QrAuthState> = _qrAuthState.asStateFlow()

    private val _authEvents = MutableSharedFlow<SteamAuthEvent>()
    val authEvents: SharedFlow<SteamAuthEvent> = _authEvents.asSharedFlow()

    private val _isLoggedIn = MutableStateFlow(false)
    val isLoggedIn: StateFlow<Boolean> = _isLoggedIn.asStateFlow()

    private var pendingAuthResult: AuthPollResult? = null

    fun onConnected(client: SteamClient, user: SteamUser) {
        steamClient = client
        steamUser = user
        Log.d(TAG, "Steam client connected, ready for auth")

        val qrActive = connectingForAuth ||
            _qrAuthState.value is QrAuthState.WaitingForScan ||
            _qrAuthState.value is QrAuthState.Polling ||
            _qrAuthState.value is QrAuthState.Starting
        if (qrActive) {
            Log.d(TAG, "QR auth in progress, skipping auto-login")
            return
        }

        scope.launch {
            if (rateLimited) {
                Log.d(TAG, "Rate limited, skipping auto-login")
                return@launch
            }
            val savedAccount = steamAccountDao.getAnyAccount()
            if (savedAccount != null && savedAccount.refreshToken.value.isNotBlank()) {
                Log.d(TAG, "Found saved account: ${savedAccount.username}, attempting auto-login")
                var attempts = 0
                while (attempts < 5 && !client.isConnected) {
                    delay(500)
                    attempts++
                }
                if (client.isConnected) {
                    loginWithRefreshToken(savedAccount)
                } else {
                    Log.e(TAG, "Client not connected after ${attempts * 500}ms, cannot auto-login")
                }
            } else {
                Log.d(TAG, "No saved account found")
            }
        }
    }

    fun onDisconnected() {
        _isLoggedIn.value = false
    }

    fun onLoggedOn(callback: LoggedOnCallback) {
        val steamId = callback.clientSteamID ?: return
        val result = pendingAuthResult
        pendingAuthResult = null
        sessionDead = false
        rateLimited = false
        connectingForAuth = false

        _isLoggedIn.value = true
        Log.d(TAG, "Set isLoggedIn = true")

        scope.launch {
            if (result != null) {
                saveAccount(steamId, result)
                _authEvents.emit(
                    SteamAuthEvent.LoggedIn(
                        steamId.convertToUInt64(),
                        result.accountName
                    )
                )
            } else {
                val account = steamAccountDao.getBySteamId(steamId.convertToUInt64())
                if (account != null) {
                    steamAccountDao.update(account.copy(lastLoginAt = Instant.now()))
                    Log.d(TAG, "Refreshed lastLoginAt for ${account.username}")
                }
            }
        }

        if (result != null) {
            _qrAuthState.value = QrAuthState.Success(
                username = result.accountName,
                steamId = steamId.convertToUInt64()
            )
        }
    }

    private val AUTH_FATAL_RESULTS = setOf(
        EResult.InvalidPassword, EResult.Expired,
        EResult.InvalidLoginAuthCode, EResult.AccountLogonDenied,
        EResult.AccountLogonDeniedNoMail, EResult.AccountLoginDeniedNeedTwoFactor,
        EResult.ExpiredLoginAuthCode, EResult.ParentalControlRestricted
    )

    private val RATE_LIMIT_RESULTS = setOf(
        EResult.AccessDenied, EResult.RateLimitExceeded, EResult.TryAnotherCM
    )

    fun onLoginFailed(result: EResult) {
        scope.launch {
            _authEvents.emit(SteamAuthEvent.LoginFailed(result.name))
            when {
                result in AUTH_FATAL_RESULTS && pendingAuthResult != null -> {
                    Log.w(TAG, "QR auth login rejected ($result) during cooldown, keeping account")
                    pendingAuthResult = null
                    rateLimited = true
                    notificationManager.show(
                        title = NotificationText.Res(R.string.sync_steam_rate_limited_title),
                        subtitle = NotificationText.Res(R.string.sync_steam_rate_limited_subtitle),
                        type = NotificationType.INFO,
                        key = "steam_rate_limited"
                    )
                    _qrAuthState.value =
                        QrAuthState.Error(context.getString(R.string.sync_steam_qr_rate_limited))
                }
                result in AUTH_FATAL_RESULTS -> {
                    Log.w(TAG, "Auth permanently failed ($result), clearing saved account")
                    sessionDead = true
                    steamAccountDao.deactivateAll()
                    notificationManager.show(
                        title = NotificationText.Res(R.string.sync_steam_auth_expired_title),
                        subtitle = NotificationText.Res(R.string.sync_steam_auth_expired_subtitle),
                        type = NotificationType.WARNING,
                        key = "steam_auth_expired"
                    )
                    _qrAuthState.value = QrAuthState.Error(
                        context.getString(R.string.sync_steam_qr_login_failed, result.name)
                    )
                }
                result in RATE_LIMIT_RESULTS -> {
                    Log.w(TAG, "Steam rate limiting ($result), keeping account")
                    rateLimited = true
                    notificationManager.show(
                        title = NotificationText.Res(R.string.sync_steam_rate_limited_title),
                        subtitle = NotificationText.Res(R.string.sync_steam_rate_limited_subtitle),
                        type = NotificationType.INFO,
                        key = "steam_rate_limited"
                    )
                }
                else -> {
                    Log.w(TAG, "Login failed ($result), keeping account for retry")
                }
            }
        }
    }

    fun startQrAuth() {
        sessionDead = false
        rateLimited = false
        connectingForAuth = false
        val client = steamClient ?: run {
            _qrAuthState.value =
                QrAuthState.Error(context.getString(R.string.sync_steam_qr_not_connected))
            return
        }

        cancelQrAuth()
        _qrAuthState.value = QrAuthState.Starting

        scope.launch {
            try {
                Log.d(TAG, "Starting QR auth session")
                val authDetails = AuthSessionDetails()
                authDetails.deviceFriendlyName = "Argosy on $machineName"
                authDetails.persistentSession = true
                authDetails.clientOSType = EOSType.AndroidUnknown

                val session = client.authentication.beginAuthSessionViaQR(authDetails).await()
                qrAuthSession = session
                lastClientId = session.clientID

                _qrAuthState.value = QrAuthState.WaitingForScan(session.challengeUrl)
                Log.d(TAG, "QR challenge ready")

                startAuthPolling(session)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start QR auth", e)
                _qrAuthState.value = QrAuthState.Error(
                    e.message ?: context.getString(R.string.sync_steam_qr_start_failed)
                )
            }
        }
    }

    private fun startAuthPolling(session: QrAuthSession) {
        authPollJob?.cancel()
        authPollJob = scope.launch {
            steamConnection.get().hold().use {
                Log.d(TAG, "Starting auth poll loop")
                while (isActive) {
                    try {
                        val result = session.pollAuthSessionStatus().await()
                        if (result != null) {
                            Log.d(TAG, "Auth poll success: ${result.accountName}")
                            pendingAuthResult = result
                            loginWithAuthResult(result)
                            break
                        }

                        val currentState = _qrAuthState.value
                        if (currentState is QrAuthState.WaitingForScan &&
                            session.challengeUrl != currentState.challengeUrl
                        ) {
                            Log.d(TAG, "QR challenge URL refreshed")
                            _qrAuthState.value = QrAuthState.WaitingForScan(session.challengeUrl)
                        }

                        delay(maxOf(session.pollingInterval.toLong(), 5) * 1000)
                    } catch (e: Exception) {
                        Log.e(TAG, "Auth poll error", e)
                        _qrAuthState.value = QrAuthState.Error(
                            e.message ?: context.getString(R.string.sync_steam_qr_polling_failed)
                        )
                        break
                    }
                }
            }
        }
    }

    private fun loginWithAuthResult(result: AuthPollResult) {
        val user = steamUser
        val client = steamClient
        if (user == null || client == null) {
            _qrAuthState.value =
                QrAuthState.Error(context.getString(R.string.sync_steam_qr_disconnected))
            return
        }

        Log.d(TAG, "Logging in with auth result for ${result.accountName} (client connected: ${client.isConnected}, loginID=$loginID)")
        user.logOn(logOnDetails(result.accountName, result.refreshToken))
    }

    private fun logOnDetails(username: String, refreshToken: String?) = LogOnDetails().apply {
        this.username = username
        accessToken = refreshToken
        shouldRememberPassword = true
        loginID = this@SteamAuthManager.loginID
        machineName = this@SteamAuthManager.machineName
        clientOSType = EOSType.AndroidUnknown
    }

    private fun loginWithRefreshToken(account: SteamAccountEntity) {
        val user = steamUser
        if (user == null) {
            Log.e(TAG, "Steam user handler not available for auto-login")
            return
        }

        Log.d(TAG, "Auto-login with saved token for ${account.username} (loginID=$loginID)")
        user.logOn(logOnDetails(account.username, account.refreshToken.value))
    }

    private suspend fun saveAccount(steamId: SteamID, result: AuthPollResult) {
        steamAccountDao.deactivateAll()

        val clientId = lastClientId
        val existing = steamAccountDao.getBySteamId(steamId.convertToUInt64())
        if (existing != null) {
            steamAccountDao.update(
                existing.copy(
                    username = result.accountName,
                    refreshToken = StoredSecret(result.refreshToken),
                    accessToken = StoredSecret(result.accessToken),
                    clientId = clientId,
                    isActive = true,
                    lastLoginAt = Instant.now()
                )
            )
            Log.d(TAG, "Updated existing account: ${result.accountName}")
        } else {
            steamAccountDao.insert(
                SteamAccountEntity(
                    steamId = steamId.convertToUInt64(),
                    username = result.accountName,
                    refreshToken = StoredSecret(result.refreshToken),
                    accessToken = StoredSecret(result.accessToken),
                    clientId = clientId,
                    isActive = true,
                    lastLoginAt = Instant.now()
                )
            )
            Log.d(TAG, "Saved new account: ${result.accountName}")
        }
    }

    fun cancelQrAuth() {
        authPollJob?.cancel()
        authPollJob = null
        qrAuthSession = null
        pendingAuthResult = null
        _qrAuthState.value = QrAuthState.Idle
    }

    /**
     * Revokes the saved refresh token with Steam when a session is live, then disconnects and
     * deletes the local account and its achievements. A failed or slow revoke never stops the local sign-out, and the
     * local sign-out completes even if the caller is cancelled.
     */
    suspend fun logout() {
        val wasLoggedIn = _isLoggedIn.value
        _isLoggedIn.value = false
        cancelQrAuth()
        withContext(NonCancellable + Dispatchers.IO) {
            if (wasLoggedIn) revokeSavedToken()
            steamClient?.disconnect()
            steamAccountDao.deleteAll()
            steamAchievementDao.forgetAll()
            _authEvents.emit(SteamAuthEvent.LoggedOut)
        }
    }

    private suspend fun revokeSavedToken() {
        val client = steamClient ?: return
        try {
            val token = steamAccountDao.getAnyAccount()?.refreshToken?.value?.takeIf { it.isNotBlank() } ?: return
            val authService = client.getHandler(SteamUnifiedMessages::class.java)
                ?.createService(Authentication::class.java)
                ?: return
            val request = CAuthentication_Token_Revoke_Request.newBuilder()
                .setToken(token)
                .setRevokeAction(EAuthTokenRevokeAction.k_EAuthTokenRevokeLogout)
                .build()
            val response = withTimeout(TOKEN_REVOKE_TIMEOUT_MS) {
                authService.revokeToken(request).toFuture().await()
            }
            Log.d(TAG, "Steam token revoke result: ${response.result}")
        } catch (e: Exception) {
            Log.w(TAG, "Steam token revoke failed, signing out locally", e)
        }
    }

    suspend fun getActiveAccount(): SteamAccountEntity? {
        return steamAccountDao.getAnyAccount()
    }

    fun observeActiveAccount(): Flow<SteamAccountEntity?> = steamAccountDao.observeAnyAccount()

    suspend fun deleteAccount(accountId: Long) {
        steamAccountDao.delete(accountId)
    }
}
