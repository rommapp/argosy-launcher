package com.nendo.argosy.data.emulator

import android.content.Context
import android.net.wifi.WifiManager
import com.nendo.argosy.util.Logger
import com.nendo.argosy.util.processorModel

internal object SessionWifi {
    private const val TAG = "SessionWifi"
    private const val LOCK_TAG = "argosy:game_session_wifilock"
    private val RESETS_UNDER_LOCK = setOf("CQ8725S")

    fun isLockSafeOn(processor: String?): Boolean = processor !in RESETS_UNDER_LOCK

    fun acquire(context: Context): WifiManager.WifiLock? {
        if (!isLockSafeOn(processorModel())) {
            Logger.info(TAG, "no Wi-Fi lock for this session, the device can reset while one is held")
            return null
        }
        val wifi = context.applicationContext.getSystemService(WifiManager::class.java)
        @Suppress("DEPRECATION")
        return wifi.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, LOCK_TAG).apply { acquire() }
    }
}
