package com.nendo.argosy.data.steam

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.util.Log
import androidx.annotation.StringRes
import com.nendo.argosy.R
import com.nendo.argosy.core.service.ServiceNotificationIds
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val TAG = "SteamService"

@AndroidEntryPoint
class SteamService : Service() {

    override fun attachBaseContext(newBase: Context) {
        val tag = com.nendo.argosy.data.preferences.SessionStateStore(newBase).getAppLanguage()
        super.attachBaseContext(com.nendo.argosy.core.locale.LocaleHelper.wrap(newBase, tag))
    }

    @Inject
    lateinit var steamLibraryManager: SteamLibraryManager

    @Inject
    lateinit var steamConnection: SteamConnectionManager

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "SteamService created")
        com.nendo.argosy.data.sync.SyncNotificationChannel.create(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.d(TAG, "SteamService started")

        if (intent?.getBooleanExtra(EXTRA_CONNECT_FOR_AUTH, false) == true) {
            promoteToForeground(R.string.steam_service_signing_in)
            observeStateForNotification()
            stopAfterNextSync(startId)
            scope.launch {
                Log.d(TAG, "Connecting for QR auth")
                kotlinx.coroutines.delay(500)
                steamConnection.connectForAuth()
            }
        } else if (intent?.getBooleanExtra(EXTRA_FORCE_CONNECT, false) == true) {
            promoteToForeground(R.string.steam_service_connecting)
            observeStateForNotification()
            stopAfterNextSync(startId)
            scope.launch {
                Log.d(TAG, "Connecting to Steam for library sync")
                steamConnection.acquire(FORCE_CONNECT_TIMEOUT_MS)
            }
        } else {
            stopSelf()
        }

        return START_NOT_STICKY
    }

    private var stopAfterSyncJob: Job? = null

    private fun stopAfterNextSync(startId: Int) {
        val settledBefore = steamLibraryManager.settledSyncRuns.value
        stopAfterSyncJob?.cancel()
        stopAfterSyncJob = scope.launch {
            steamLibraryManager.settledSyncRuns.first { it > settledBefore }
            Log.d(TAG, "Library sync settled, stopping service start $startId")
            stopSelf(startId)
        }
    }

    private var notificationObserverJob: Job? = null
    private var lastNotificationStatus: Int? = null

    private fun observeStateForNotification() {
        if (notificationObserverJob?.isActive == true) return
        notificationObserverJob = scope.launch {
            steamConnection.status.collect { state ->
                when (state.connectionState) {
                    SteamConnectionState.CONNECTING ->
                        updateForegroundNotification(R.string.steam_service_connecting)
                    SteamConnectionState.CONNECTED,
                    SteamConnectionState.LOGGING_IN ->
                        updateForegroundNotification(R.string.steam_service_signing_in)
                    SteamConnectionState.LOGGED_IN,
                    SteamConnectionState.DISCONNECTED,
                    SteamConnectionState.LOGGED_OUT -> {
                        lastNotificationStatus = null
                        stopForeground(STOP_FOREGROUND_REMOVE)
                    }
                }
            }
        }
    }

    private fun updateForegroundNotification(@StringRes status: Int) {
        if (status == lastNotificationStatus) return
        lastNotificationStatus = status
        val notification = buildNotification(status)
        val nm = getSystemService(NOTIFICATION_SERVICE) as android.app.NotificationManager
        nm.notify(NOTIFICATION_ID, notification)
    }

    companion object {
        const val EXTRA_FORCE_CONNECT = "force_connect"
        const val EXTRA_CONNECT_FOR_AUTH = "connect_for_auth"
        const val FORCE_CONNECT_TIMEOUT_MS = 30_000L
        private const val NOTIFICATION_ID = ServiceNotificationIds.STEAM
    }

    private fun promoteToForeground(@StringRes status: Int) {
        lastNotificationStatus = status
        val notification = buildNotification(status)
        try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to promote to foreground: ${e.message}")
        }
    }

    private fun buildNotification(@StringRes status: Int): android.app.Notification {
        return androidx.core.app.NotificationCompat.Builder(
            this, com.nendo.argosy.data.sync.SyncNotificationChannel.CHANNEL_ID
        )
            .setSmallIcon(com.nendo.argosy.R.drawable.ic_helm)
            .setContentTitle(getString(R.string.steam_service_title))
            .setContentText(getString(status))
            .setPriority(androidx.core.app.NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .build()
    }

    override fun onDestroy() {
        super.onDestroy()
        Log.d(TAG, "SteamService destroyed")
        scope.cancel()
    }
}
