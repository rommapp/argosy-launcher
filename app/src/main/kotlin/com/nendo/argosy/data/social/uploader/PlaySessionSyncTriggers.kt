package com.nendo.argosy.data.social.uploader

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.nendo.argosy.util.SafeCoroutineScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "PlaySessionSyncTriggers"

/**
 * Moves play sessions as Argosy comes and goes: the sessions still pending upload leave when the
 * app goes to the background, and the other devices' sessions are pulled when it comes back,
 * within [PLAY_SESSION_PULL_INTERVAL].
 */
@Singleton
class PlaySessionSyncTriggers internal constructor(
    private val backfill: PlaySessionBackfill,
    private val pullScheduler: PlaySessionPullScheduler,
    private val scope: CoroutineScope
) {
    @Inject constructor(
        backfill: PlaySessionBackfill,
        pullScheduler: PlaySessionPullScheduler
    ) : this(backfill, pullScheduler, SafeCoroutineScope(Dispatchers.IO, TAG))

    private val processObserver = object : DefaultLifecycleObserver {
        override fun onStart(owner: LifecycleOwner) = onAppForeground()
        override fun onStop(owner: LifecycleOwner) = onAppBackground()
    }

    fun start() {
        ProcessLifecycleOwner.get().lifecycle.addObserver(processObserver)
    }

    internal fun onAppForeground() = pullScheduler.requestIfDue()

    internal fun onAppBackground() {
        scope.launch { backfill.run() }
    }
}
