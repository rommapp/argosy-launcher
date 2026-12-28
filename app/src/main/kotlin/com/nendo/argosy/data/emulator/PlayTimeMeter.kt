package com.nendo.argosy.data.emulator

import android.app.Application
import com.nendo.argosy.util.Logger
import com.nendo.argosy.util.PermissionHelper
import com.nendo.argosy.util.SafeCoroutineScope
import com.nendo.argosy.util.UsageStatsAvailability
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * How long a session ran and how much of that was play. [measured] is false when any part of it
 * went unwatched.
 */
data class PlayTime(val totalMs: Long, val activeMs: Long, val measured: Boolean) {
    val standbyMs: Long get() = totalMs - activeMs

    fun endOf(startTime: Instant): Instant = startTime.plusMillis(totalMs)
}

/**
 * Times the running session. The built-in player is timed by its own clock. Everything else is
 * timed from Android's usage records, and has no play time at all without usage access.
 *
 * [measure] answers both during a session and at its end, so the two agree. Its play time never
 * goes down while the session lasts, and what it has answered survives a restart of Argosy.
 */
@Singleton
class PlayTimeMeter internal constructor(
    private val application: Application,
    private val permissionHelper: PermissionHelper,
    private val notes: SessionNoteStore,
    private val deviceClock: DeviceClock,
    private val scope: CoroutineScope
) {
    @Inject constructor(
        application: Application,
        permissionHelper: PermissionHelper,
        notes: SessionNoteStore,
        deviceClock: DeviceClock
    ) : this(application, permissionHelper, notes, deviceClock, SafeCoroutineScope(Dispatchers.IO, TAG))

    private class Running(
        val startTime: Instant,
        val isBuiltIn: Boolean,
        val isResumed: Boolean,
        val startedAt: BootTime
    ) {
        @Volatile var usageAccess = true
        @Volatile var awaySinceBootMs: Long? = null
        @Volatile var stoppedSinceBootMs: Long? = null
        var playedMs = 0L
    }

    private val builtInClock = ForegroundClock(deviceClock::sinceBootMs)
    private val noteLock = Any()

    @Volatile private var running: Running? = null
    private var noting: Job? = null

    fun onBuiltInResumed() {
        builtInClock.resume()
        onBuiltInClockChanged()
    }

    fun onBuiltInPaused() {
        builtInClock.pause()
        onBuiltInClockChanged()
    }

    fun onSpectatingChanged(spectating: Boolean) {
        builtInClock.setSpectating(spectating)
        onBuiltInClockChanged()
    }

    /**
     * The game left the front. Until [onGameBack] the session counts as over at this moment.
     */
    fun onGameAway() {
        running?.let { if (it.awaySinceBootMs == null) it.awaySinceBootMs = deviceClock.sinceBootMs() }
    }

    fun onGameBack() {
        running?.awaySinceBootMs = null
    }

    fun start(startTime: Instant, emulatorPackage: String) {
        val isBuiltIn = isBuiltIn(emulatorPackage)
        builtInClock.reset(running = isBuiltIn)
        begin(Running(startTime, isBuiltIn, isResumed = false, startedAt = bootTime(deviceClock.sinceBootMs())))
    }

    /**
     * Picks up a session that outlived the process timing it. The built-in clock goes on from the
     * last note, once the game reports itself on screen.
     */
    fun resume(startTime: Instant, emulatorPackage: String) {
        val note = notes.read(startTime)
        builtInClock.reset(running = false, playedMs = note?.playedMs ?: 0L)
        val sinceStartMs = sinceStartMs(startTime, note)
        val resumed = Running(
            startTime = startTime,
            isBuiltIn = isBuiltIn(emulatorPackage),
            isResumed = true,
            startedAt = bootTime(deviceClock.sinceBootMs() - sinceStartMs)
        )
        resumed.usageAccess = note?.usageAccess ?: false
        resumed.playedMs = note?.playedMs ?: 0L
        begin(resumed)
    }

    fun stop(startTime: Instant) {
        if (running?.startTime != startTime) return
        noting?.cancel()
        running = null
    }

    /**
     * The play time so far of the session that started at [startTime], which at its end is its final
     * one, or null while it can't be measured. Reads the system's usage records, so it blocks.
     */
    fun measure(startTime: Instant, emulatorPackage: String): PlayTime? = guarded {
        val session = running?.takeIf { it.startTime == startTime } ?: return measureRecovered(startTime, emulatorPackage)
        if (session.isBuiltIn) builtInPlayTime(session) else externalPlayTime(session, emulatorPackage)
    }

    /**
     * The play time of a session nobody saw end, up to the last moment its game is known to have
     * been running, or null when nothing says so.
     */
    fun measureRecovered(startTime: Instant, emulatorPackage: String): PlayTime? = guarded {
        val note = notes.read(startTime)
        if (isBuiltIn(emulatorPackage)) note?.let(::playTimeOf) else recoveredPlayTime(startTime, emulatorPackage, note)
    }

    private fun recoveredPlayTime(startTime: Instant, emulatorPackage: String, note: SessionNote?): PlayTime? {
        if (!hasUsageAccess()) return null
        val nowMs = deviceClock.wallMs()
        val fromMs = nowMs - sinceStartMs(startTime, note)
        val records = permissionHelper.usageRecords(application, emulatorPackage, fromMs, nowMs) ?: return null
        val spans = UsageTimeline.recoveredSpans(
            records = withLastBoot(records, nowMs),
            fromMs = fromMs,
            toMs = nowMs,
            aliveAtMs = note?.let { fromMs + it.totalMs }
        )
        val fromRecords = spans.lastOrNull()?.let { PlayTime(it.last - fromMs, spans.sumMs(), measured = false) }
        val fromNote = note?.takeIf { it.playedMs > (fromRecords?.activeMs ?: 0L) }?.let(::playTimeOf)
        return fromNote ?: fromRecords
    }

    private fun begin(session: Running) {
        noting?.cancel()
        running = session
        noting = scope.launch {
            while (isActive && running === session) {
                noteProgress()
                delay(NOTE_EVERY_MS)
            }
        }
    }

    internal fun noteProgress() {
        val session = running ?: return
        if (!session.isBuiltIn && !hasUsageAccess()) session.usageAccess = false
        note(session)
    }

    private fun onBuiltInClockChanged() {
        val session = running?.takeIf { it.isBuiltIn } ?: return
        session.stoppedSinceBootMs = if (builtInClock.isRunning) null else session.stoppedSinceBootMs ?: deviceClock.sinceBootMs()
        scope.launch { note(session) }
    }

    private fun note(session: Running) = synchronized(noteLock) {
        if (running !== session || (session.isBuiltIn && !builtInClock.hasRunSinceReset)) return@synchronized
        if (session.isBuiltIn) session.playedMs = maxOf(session.playedMs, builtInClock.elapsedMs())
        val lastRunningMs = session.stoppedSinceBootMs ?: session.awaySinceBootMs ?: deviceClock.sinceBootMs()
        notes.write(
            session.startTime,
            SessionNote(ranMs(session, lastRunningMs), session.playedMs, session.usageAccess, session.startedAt)
        )
    }

    private fun answer(session: Running, totalMs: Long, playedMs: Long, measured: Boolean): PlayTime = synchronized(noteLock) {
        session.playedMs = maxOf(session.playedMs, playedMs.coerceIn(0L, totalMs))
        note(session)
        PlayTime(maxOf(totalMs, session.playedMs), session.playedMs, measured)
    }

    private fun builtInPlayTime(session: Running): PlayTime? {
        if (session.isResumed && !builtInClock.hasRunSinceReset) return notes.read(session.startTime)?.let(::playTimeOf)
        val playedMs = builtInClock.elapsedMs()
        return answer(session, ranMs(session, endSinceBootMs(session)), playedMs, measured = !session.isResumed)
    }

    private fun externalPlayTime(session: Running, emulatorPackage: String): PlayTime? {
        if (!hasUsageAccess()) return null
        val endSinceBootMs = endSinceBootMs(session)
        val totalMs = ranMs(session, endSinceBootMs)
        val toMs = deviceClock.wallMs() - (deviceClock.sinceBootMs() - endSinceBootMs)
        val records = permissionHelper.usageRecords(application, emulatorPackage, toMs - totalMs, toMs) ?: return null
        val playedMs = UsageTimeline.playedSpans(records, toMs - totalMs, toMs).sumMs()
        if (playedMs <= 0L && session.playedMs <= 0L) return null
        return answer(session, totalMs, playedMs, session.usageAccess)
    }

    private fun endSinceBootMs(session: Running): Long = session.awaySinceBootMs ?: deviceClock.sinceBootMs()

    private fun ranMs(session: Running, untilSinceBootMs: Long): Long =
        (untilSinceBootMs - session.startedAt.sinceBootMs).coerceAtLeast(0L)

    private fun sinceStartMs(startTime: Instant, note: SessionNote?): Long {
        val sameBoot = note?.startedAt?.takeIf { it.bootCount == deviceClock.bootCount() }
        val ran = sameBoot?.let { deviceClock.sinceBootMs() - it.sinceBootMs }
            ?: (deviceClock.wallMs() - startTime.toEpochMilli())
        return ran.coerceAtLeast(0L)
    }

    private fun bootTime(sinceBootMs: Long) = BootTime(deviceClock.bootCount(), sinceBootMs)

    private fun withLastBoot(records: List<UsageRecord>, nowMs: Long): List<UsageRecord> =
        (records + UsageRecord(nowMs - deviceClock.sinceBootMs(), UsageSignal.STARTUP)).sortedBy { it.at }

    private inline fun guarded(measure: () -> PlayTime?): PlayTime? = try {
        measure()
    } catch (e: Exception) {
        Logger.error(TAG, "Play time could not be measured", e)
        null
    }

    private fun hasUsageAccess(): Boolean =
        permissionHelper.usageStatsAvailability(application) == UsageStatsAvailability.AVAILABLE

    private fun isBuiltIn(emulatorPackage: String): Boolean = emulatorPackage == EmulatorRegistry.BUILTIN_PACKAGE

    private fun playTimeOf(note: SessionNote) =
        PlayTime(note.totalMs, note.playedMs.coerceIn(0L, note.totalMs), measured = false)

    private fun List<LongRange>.sumMs(): Long = sumOf { it.last - it.first }

    private companion object {
        const val TAG = "PlayTimeMeter"
        const val NOTE_EVERY_MS = 60_000L
    }
}
