package com.nendo.argosy.data.emulator

import com.nendo.argosy.util.PermissionHelper

enum class UsageSignal(val isOfGame: Boolean = false) {
    GAME_IN_FRONT(isOfGame = true),
    GAME_LEFT(isOfGame = true),
    GAME_STOPPED(isOfGame = true),
    SCREEN_ON,
    SCREEN_OFF,
    SHUTDOWN,
    STARTUP,
    OTHER
}

/**
 * One of Android's usage events as play time reads it. [activity] is set for the game's signals.
 */
data class UsageRecord(val at: Long, val signal: UsageSignal, val activity: String = "")

/**
 * Works out from Android's usage events when a game was in front with the screen on. Records are in
 * time order and may start before the window, so the state at its start is known. They name an
 * activity by class only, so the late stop of an instance that a new one of the same class replaced
 * is told apart by time.
 */
object UsageTimeline {
    private const val REPLACED_ACTIVITY_STOPS_WITHIN_MS = 10_000L
    private val RESTARTS = setOf(UsageSignal.SHUTDOWN, UsageSignal.STARTUP)

    private class GameWindows {
        private val inFront = HashSet<String>()
        private val left = HashSet<String>()
        private val returnedAt = HashMap<String, Long>()

        val anyInFront: Boolean get() = inFront.isNotEmpty()

        fun apply(record: UsageRecord) {
            val activity = record.activity
            when (record.signal) {
                UsageSignal.GAME_IN_FRONT -> {
                    if (left.remove(activity)) returnedAt[activity] = record.at
                    inFront += activity
                }
                UsageSignal.GAME_LEFT -> {
                    inFront -= activity
                    left += activity
                }
                UsageSignal.GAME_STOPPED -> if (!isStopOfReplaced(record)) inFront -= activity
                UsageSignal.SHUTDOWN, UsageSignal.STARTUP -> {
                    inFront.clear()
                    left.clear()
                    returnedAt.clear()
                }
                else -> Unit
            }
        }

        private fun isStopOfReplaced(record: UsageRecord): Boolean =
            returnedAt[record.activity]?.let { record.at - it <= REPLACED_ACTIVITY_STOPS_WITHIN_MS } ?: false
    }

    /**
     * The stretches of [fromMs]..[toMs] the game was in front with the screen on. A stretch cut off
     * by a startup with no shutdown before it ends at the last sign of life: a record, or
     * [aliveAtMs] when that is later.
     */
    fun playedSpans(records: List<UsageRecord>, fromMs: Long, toMs: Long, aliveAtMs: Long? = null): List<LongRange> {
        val windows = GameWindows()
        val spans = ArrayList<LongRange>()
        var screenOn = true
        var openedAt: Long? = null
        var lastSeenAt = Long.MIN_VALUE

        fun close(at: Long) {
            val start = maxOf(openedAt ?: return, fromMs)
            openedAt = null
            val end = minOf(at, toMs)
            if (end > start) spans += start..end
        }

        for (record in records) {
            windows.apply(record)
            when (record.signal) {
                UsageSignal.SCREEN_ON -> screenOn = true
                UsageSignal.SCREEN_OFF -> screenOn = false
                UsageSignal.STARTUP -> {
                    close(maxOf(lastSeenAt, aliveAtMs?.takeIf { it <= record.at } ?: lastSeenAt))
                    screenOn = true
                }
                else -> Unit
            }
            val playing = screenOn && windows.anyInFront
            if (playing && openedAt == null) openedAt = record.at
            if (!playing) close(record.at)
            lastSeenAt = record.at
        }
        close(toMs)
        return spans
    }

    /**
     * The [playedSpans] that belong to a session nobody saw end. It is over once the device restarts
     * or the game stays away for more than [awayMs] with the screen on.
     */
    fun recoveredSpans(
        records: List<UsageRecord>,
        fromMs: Long,
        toMs: Long,
        aliveAtMs: Long?,
        awayMs: Long = BackgroundGrace.GRACE_MS
    ): List<LongRange> {
        val restartAt = records.firstOrNull { it.at > fromMs && it.signal in RESTARTS }?.at ?: Long.MAX_VALUE
        val spans = playedSpans(records, fromMs, toMs, aliveAtMs).takeWhile { it.first < restartAt }
        val gaps = spans.zipWithNext { played, next -> awakeMs(records, played.last, next.first) }
        val endsAt = gaps.indexOfFirst { it > awayMs }
        return if (endsAt < 0) spans else spans.take(endsAt + 1)
    }

    fun awakeMs(records: List<UsageRecord>, fromMs: Long, toMs: Long): Long {
        val screen = records
            .filter { it.at in fromMs..toMs && (it.signal == UsageSignal.SCREEN_ON || it.signal == UsageSignal.SCREEN_OFF) }
            .map { it.at to (it.signal == UsageSignal.SCREEN_ON) }
        return PermissionHelper.awakeMsBetween(fromMs, toMs, screen)
    }
}
