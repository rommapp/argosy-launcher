package com.nendo.argosy.data.emulator

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The last sign that a session was still going: [totalMs] after its start, with at least [playedMs]
 * of play. [usageAccess] is whether usage access had been there the whole time, and [startedAt]
 * places its start on the clock that nobody can change.
 */
data class SessionNote(val totalMs: Long, val playedMs: Long, val usageAccess: Boolean, val startedAt: BootTime)

/**
 * A moment [sinceBootMs] into the device's boot number [bootCount].
 */
data class BootTime(val bootCount: Int, val sinceBootMs: Long)

/**
 * The note of the running session, kept through the death of Argosy or the device.
 */
@Singleton
class SessionNoteStore @Inject constructor(@ApplicationContext private val context: Context) {
    private val prefs by lazy { context.getSharedPreferences(FILE, Context.MODE_PRIVATE) }

    fun write(startTime: Instant, note: SessionNote) {
        prefs.edit()
            .putLong(START, startTime.toEpochMilli())
            .putLong(TOTAL_MS, note.totalMs)
            .putLong(PLAYED_MS, note.playedMs)
            .putBoolean(USAGE_ACCESS, note.usageAccess)
            .putInt(BOOT_COUNT, note.startedAt.bootCount)
            .putLong(STARTED_SINCE_BOOT_MS, note.startedAt.sinceBootMs)
            .commit()
    }

    /**
     * The note of the session that started at [startTime], null when the stored one is another's.
     */
    fun read(startTime: Instant): SessionNote? {
        if (prefs.getLong(START, NO_SESSION) != startTime.toEpochMilli()) return null
        return SessionNote(
            totalMs = prefs.getLong(TOTAL_MS, 0L),
            playedMs = prefs.getLong(PLAYED_MS, 0L),
            usageAccess = prefs.getBoolean(USAGE_ACCESS, false),
            startedAt = BootTime(prefs.getInt(BOOT_COUNT, 0), prefs.getLong(STARTED_SINCE_BOOT_MS, 0L))
        )
    }

    private companion object {
        const val FILE = "argosy_session_note"
        const val NO_SESSION = Long.MIN_VALUE
        const val START = "start"
        const val TOTAL_MS = "total_ms"
        const val PLAYED_MS = "played_ms"
        const val USAGE_ACCESS = "usage_access"
        const val BOOT_COUNT = "boot_count"
        const val STARTED_SINCE_BOOT_MS = "started_since_boot_ms"
    }
}

/**
 * The device's two clocks: the wall clock, which can be changed, and the time since boot.
 */
class DeviceClock @Inject constructor(@ApplicationContext private val context: Context) {
    fun wallMs(): Long = System.currentTimeMillis()

    fun sinceBootMs(): Long = SystemClock.elapsedRealtime()

    fun bootCount(): Int = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)
}
