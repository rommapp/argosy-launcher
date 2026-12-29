package com.nendo.argosy.libretro

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.preferences.PersistedSession
import com.nendo.argosy.data.preferences.SessionPreferencesRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

data class CoreCrashInfo(
    val coreId: String,
    val gameId: Long,
    val reason: Int,
    val exitTimestamp: Long
)

@Singleton
class CoreCrashDetector @Inject constructor(
    @ApplicationContext private val context: Context,
    private val sessionPreferences: SessionPreferencesRepository
) {
    suspend fun detect(): CoreCrashInfo? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val session = sessionPreferences.getPersistedSession() ?: return null
        val activityManager = context.getSystemService(ActivityManager::class.java) ?: return null
        val exits = runCatching {
            activityManager.getHistoricalProcessExitReasons(context.packageName, 0, 5)
        }.getOrNull().orEmpty()
        return coreCrashIn(session, exits.map { ProcessExit(it.reason, it.status, it.timestamp) })
    }
}

internal class ProcessExit(val reason: Int, val status: Int, val timestamp: Long) {
    val isCrash: Boolean
        get() = reason == ApplicationExitInfo.REASON_CRASH_NATIVE || reason == ApplicationExitInfo.REASON_SIGNALED && status != SIGKILL
}

internal fun coreCrashIn(session: PersistedSession, exits: List<ProcessExit>): CoreCrashInfo? {
    if (session.emulatorPackage != EmulatorRegistry.BUILTIN_PACKAGE || session.isLinkMatch) return null
    val coreId = session.coreName ?: return null
    val crash = exits.firstOrNull { it.isCrash && it.timestamp >= session.startTime.toEpochMilli() } ?: return null
    return CoreCrashInfo(coreId, session.gameId, crash.reason, crash.timestamp)
}

private const val SIGKILL = 9
