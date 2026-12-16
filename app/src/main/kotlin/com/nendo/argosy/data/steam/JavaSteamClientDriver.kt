package com.nendo.argosy.data.steam

import android.util.Log
import com.nendo.argosy.data.remote.ssl.PinnedHostTrust.withPinnedHostTrust
import com.nendo.argosy.data.repository.SteamAchievementsRepository
import com.nendo.argosy.data.steam.achievements.SteamAchievementReader
import com.nendo.argosy.data.steam.cloud.SteamCloudReader
import com.nendo.argosy.util.SafeCoroutineScope
import `in`.dragonbra.javasteam.enums.EResult
import `in`.dragonbra.javasteam.networking.steam3.ProtocolTypes
import `in`.dragonbra.javasteam.steam.handlers.steamapps.SteamApps
import `in`.dragonbra.javasteam.steam.handlers.steamcloud.SteamCloud
import `in`.dragonbra.javasteam.steam.handlers.steamuser.SteamUser
import `in`.dragonbra.javasteam.steam.handlers.steamuser.callback.LoggedOffCallback
import `in`.dragonbra.javasteam.steam.handlers.steamuser.callback.LoggedOnCallback
import `in`.dragonbra.javasteam.steam.steamclient.SteamClient
import `in`.dragonbra.javasteam.steam.steamclient.callbackmgr.CallbackManager
import `in`.dragonbra.javasteam.steam.steamclient.callbacks.ConnectedCallback
import `in`.dragonbra.javasteam.steam.steamclient.callbacks.DisconnectedCallback
import `in`.dragonbra.javasteam.steam.steamclient.configuration.SteamConfiguration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.io.Closeable
import java.util.EnumSet
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "JavaSteamClientDriver"
private const val CM_CONNECT_TIMEOUT_MS = 10_000L

@Singleton
class JavaSteamClientDriver @Inject constructor(
    private val steamAuthManager: SteamAuthManager,
    private val steamLibraryManager: SteamLibraryManager,
    private val steamCloudReader: SteamCloudReader,
    private val steamAchievementReader: SteamAchievementReader,
    private val steamAchievements: dagger.Lazy<SteamAchievementsRepository>
): SteamClientDriver {

    private class Session(
        val client: SteamClient,
        val callbackManager: CallbackManager,
        val user: SteamUser,
        val subscriptions: List<Closeable>
    )

    private val scope = SafeCoroutineScope(Dispatchers.IO, TAG)
    private val lock = Any()

    @Volatile
    private var listener: (SteamClientEvent) -> Unit = {}
    private var session: Session? = null
    private var callbackJob: Job? = null
    private var javaSteamLogging = false

    override val sessionDead: Boolean get() = steamAuthManager.sessionDead

    override fun setListener(listener: (SteamClientEvent) -> Unit) {
        this.listener = listener
    }

    override suspend fun hasSavedAccount(): Boolean =
        !steamAuthManager.sessionDead && steamAuthManager.getActiveAccount() != null

    override fun prepareForAuth() {
        steamAuthManager.connectingForAuth = true
    }

    override fun connect() {
        scope.launch {
            val first = synchronized(lock) { session ?: build() }
            try {
                Log.d(TAG, "Connecting to Steam")
                if (first.client.isConnected) first.client.disconnect()
                first.client.connect()
                startCallbackLoop(first)
            } catch (e: Throwable) {
                Log.e(TAG, "Connect failed: ${e::class.simpleName}, rebuilding client")
                val retry = synchronized(lock) { rebuild() }
                try {
                    retry.client.connect()
                    startCallbackLoop(retry)
                } catch (e2: Throwable) {
                    Log.e(TAG, "Retry connect also failed", e2)
                    listener(SteamClientEvent.Disconnected(userInitiated = false))
                }
            }
        }
    }

    override fun disconnect() {
        val current = synchronized(lock) {
            callbackJob?.cancel()
            callbackJob = null
            session
        } ?: return
        steamAuthManager.onDisconnected()
        try {
            current.user.logOff()
            current.client.disconnect()
        } catch (e: Exception) {
            Log.e(TAG, "Error during disconnect", e)
        }
    }

    private fun rebuild(): Session {
        val old = session
        callbackJob?.cancel()
        callbackJob = null
        if (old != null) {
            old.subscriptions.forEach { it.close() }
            try { old.client.disconnect() } catch (_: Throwable) {}
        }
        return build()
    }

    private fun build(): Session {
        if (com.nendo.argosy.BuildConfig.DEBUG && !javaSteamLogging) {
            javaSteamLogging = true
            `in`.dragonbra.javasteam.util.log.LogManager.addListener(
                `in`.dragonbra.javasteam.util.log.DefaultLogListener()
            )
        }
        val httpClient = OkHttpClient.Builder()
            .withPinnedHostTrust()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .pingInterval(15, TimeUnit.SECONDS)
            .build()
        val configuration = SteamConfiguration.create { builder ->
            builder
                .withConnectionTimeout(CM_CONNECT_TIMEOUT_MS)
                .withProtocolTypes(EnumSet.of(ProtocolTypes.TCP, ProtocolTypes.WEB_SOCKET))
                .withServerListProvider(SteamServerListProvider(httpClient))
                .withHttpClient(httpClient)
        }
        val client = SteamClient(configuration)
        val callbackManager = CallbackManager(client)
        val user = client.getHandler(SteamUser::class.java)!!
        val apps = client.getHandler(SteamApps::class.java)!!
        val cloud = client.getHandler(SteamCloud::class.java)

        steamLibraryManager.initialize(apps, callbackManager)
        if (cloud != null) {
            steamCloudReader.attach(client, cloud, httpClient)
        } else {
            steamCloudReader.detach()
        }
        steamAchievementReader.attach(client)

        val built = Session(client, callbackManager, user, subscribe(client, callbackManager, user))
        session = built
        return built
    }

    private fun subscribe(client: SteamClient, cm: CallbackManager, user: SteamUser): List<Closeable> = listOf(
        cm.subscribe(ConnectedCallback::class.java) { _ ->
            Log.d(TAG, "Connected to Steam")
            steamAuthManager.onConnected(client, user)
            listener(SteamClientEvent.Connected)
        },
        cm.subscribe(DisconnectedCallback::class.java) { callback ->
            Log.d(TAG, "Disconnected from Steam, userInitiated=${callback.isUserInitiated}")
            steamAuthManager.onDisconnected()
            listener(SteamClientEvent.Disconnected(callback.isUserInitiated))
        },
        cm.subscribe(LoggedOnCallback::class.java) { callback ->
            if (callback.result == EResult.OK) {
                Log.d(TAG, "Logged on as ${callback.clientSteamID}")
                steamAuthManager.onLoggedOn(callback)
                listener(SteamClientEvent.LoggedOn)
                steamAchievements.get().requestCounts()
            } else {
                Log.e(TAG, "Login failed: ${callback.result}")
                steamAuthManager.onLoginFailed(callback.result)
                listener(SteamClientEvent.LogOnFailed(callback.result.name))
            }
        },
        cm.subscribe(LoggedOffCallback::class.java) { callback ->
            Log.d(TAG, "Logged off: ${callback.result}")
            listener(SteamClientEvent.LoggedOff)
        }
    )

    private fun startCallbackLoop(target: Session) {
        synchronized(lock) {
            callbackJob?.cancel()
            callbackJob = scope.launch {
                while (isActive) {
                    try {
                        target.callbackManager.runWaitCallbacks(1000L)
                    } catch (e: Exception) {
                        Log.e(TAG, "Callback error", e)
                    }
                }
            }
        }
    }
}
