package com.nendo.argosy.util

import android.os.Process
import android.os.SystemClock
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ProcessUptime @Inject constructor() {

    fun sinceStartMs(): Long = SystemClock.elapsedRealtime() - Process.getStartElapsedRealtime()

    fun startedAtWallClockMs(): Long = System.currentTimeMillis() - sinceStartMs()

    companion object {
        const val VERDICT_GRACE_MS = PermissionHelper.RECENT_USE_WINDOW_MS * 2

        fun insideVerdictGrace(msSinceStart: Long): Boolean = msSinceStart < VERDICT_GRACE_MS
    }
}
