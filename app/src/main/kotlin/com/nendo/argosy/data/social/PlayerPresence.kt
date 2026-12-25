package com.nendo.argosy.data.social

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PlayerPresence @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val power = context.getSystemService(PowerManager::class.java)
    private val keyguard = context.getSystemService(KeyguardManager::class.java)
    private val wakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKE_LOCK_TAG)
        .apply { setReferenceCounted(false) }

    private val grace = SleepGrace(
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
        startsPresent = isUnlocked(),
        elapsedMs = SystemClock::elapsedRealtime
    )

    val present: StateFlow<Boolean> = grace.present

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            Log.d(TAG, "${intent.action}, unlocked=${isUnlocked()}")
            when (intent.action) {
                Intent.ACTION_USER_PRESENT -> onUnlocked()
                Intent.ACTION_SCREEN_ON -> if (isUnlocked()) onUnlocked() else onLocked()
                Intent.ACTION_SCREEN_OFF -> onLocked()
            }
        }
    }

    fun start() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        context.registerReceiver(receiver, filter)
    }

    fun refresh() {
        if (isUnlocked()) onUnlocked()
    }

    private fun isUnlocked(): Boolean = power.isInteractive && !keyguard.isKeyguardLocked

    private fun onLocked() {
        if (grace.present.value) wakeLock.acquire(grace.graceMs + SEND_OFFLINE_MS)
        grace.onLocked()
    }

    private fun onUnlocked() {
        grace.onUnlocked()
        if (wakeLock.isHeld) wakeLock.release()
    }

    private companion object {
        const val TAG = "PlayerPresence"
        const val WAKE_LOCK_TAG = "Argosy:PlayerPresence"
        const val SEND_OFFLINE_MS = 5_000L
    }
}
