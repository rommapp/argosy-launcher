package com.nendo.argosy.data.social.uploader

import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.remote.romm.ConnectionState
import com.nendo.argosy.data.remote.romm.RomMConnectionManager
import com.nendo.argosy.util.Logger
import com.nendo.argosy.util.SafeCoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "PlaySessionPullScheduler"

internal val PLAY_SESSION_PULL_INTERVAL: Duration = Duration.ofHours(2)

internal val RECAP_PULL_REUSE: Duration = Duration.ofMinutes(2)

internal fun isPlaySessionPullDue(lastPull: Instant?, now: Instant): Boolean =
    lastPull == null || !lastPull.plus(PLAY_SESSION_PULL_INTERVAL).isAfter(now)

internal fun isRecapPullFresh(lastPull: Instant?, now: Instant): Boolean =
    lastPull != null && lastPull.plus(RECAP_PULL_REUSE).isAfter(now)

@Singleton
class PlaySessionPullScheduler internal constructor(
    private val pull: PlaySessionPull,
    private val syncPreferencesRepository: SyncPreferencesRepository,
    private val connectionManager: RomMConnectionManager,
    private val scope: CoroutineScope,
    private val clock: () -> Instant
) {
    @Inject constructor(
        pull: PlaySessionPull,
        syncPreferencesRepository: SyncPreferencesRepository,
        connectionManager: RomMConnectionManager
    ) : this(
        pull,
        syncPreferencesRepository,
        connectionManager,
        SafeCoroutineScope(Dispatchers.IO, TAG),
        { Instant.now() }
    )

    private var inFlight: Deferred<PlaySessionPull.Summary>? = null
    private var inFlightFull = false

    init {
        if (!com.nendo.argosy.libretro.slot.GameSlots.isSlotProcess) startMainProcessWork()
    }

    private fun startMainProcessWork() {
        scope.launch {
            connectionManager.connectionState.collect { state ->
                if (state is ConnectionState.Connected) pullIfDue()
            }
        }
    }

    fun requestIfDue() {
        scope.launch { pullIfDue() }
    }

    /**
     * True when every other device's sessions and the streamed ones are stored: a full pull
     * completed within [RECAP_PULL_REUSE], or a shared full pull finished inside
     * [RECAP_PULL_TIMEOUT_MS]. Ignores the cadence throttle. A pull still running at the timeout
     * carries on in the background.
     */
    suspend fun pullForRecap(): Boolean {
        if (!pull.canPull) return false
        if (isRecapPullFresh(pull.lastFullPullAt, clock())) return true
        val summary = withTimeoutOrNull(RECAP_PULL_TIMEOUT_MS) { awaitSharedPull(full = true) }
        return summary != null && summary.stoppedBy == null
    }

    internal suspend fun pullIfDue(): PlaySessionPull.Summary? {
        if (!pull.canPull) return null
        val startup = pull.awaitsStartupPull
        if (!startup) {
            val lastPull = syncPreferencesRepository.getRommPlaySessionLastPull()
            if (!isPlaySessionPullDue(lastPull, clock())) return null
        }
        return awaitSharedPull(full = startup)
    }

    private suspend fun awaitSharedPull(full: Boolean): PlaySessionPull.Summary? = try {
        sharedPull(full).await()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Logger.warn(TAG, "pull failed | ${e.message}")
        null
    }

    @Synchronized
    private fun sharedPull(full: Boolean): Deferred<PlaySessionPull.Summary> {
        val running = inFlight?.takeIf { it.isActive }
        if (running != null && (inFlightFull || !full)) return running
        return scope.async { pull.run(full) }.also {
            inFlight = it
            inFlightFull = full
        }
    }

    companion object {
        const val RECAP_PULL_TIMEOUT_MS = 25_000L
    }
}
