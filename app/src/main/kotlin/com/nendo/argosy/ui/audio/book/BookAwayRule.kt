package com.nendo.argosy.ui.audio.book

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.nendo.argosy.data.preferences.ControlsPreferencesRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

private const val GAME_START_WAIT_MS = 5_000L

/**
 * Pauses the book when the device sleeps or the player leaves Argosy for another app. A game music
 * may play through doesn't count as leaving, and with Play in background on the book goes on.
 */
@Singleton
class BookAwayRule @Inject constructor(
    @ApplicationContext private val context: Context,
    private val player: AudiobookPlayer,
    private val controls: ControlsPreferencesRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var leaving: Job? = null

    private val sleepReceiver = object : BroadcastReceiver() {
        override fun onReceive(receiverContext: Context, intent: Intent) {
            scope.launch { if (!playsInBackground()) player.pause() }
        }
    }

    private val visibility = object : DefaultLifecycleObserver {
        override fun onStart(owner: LifecycleOwner) {
            leaving?.cancel()
        }

        override fun onStop(owner: LifecycleOwner) {
            leaving = scope.launch {
                delay(GAME_START_WAIT_MS)
                if (!player.playsThroughGame() && !playsInBackground()) player.pause()
            }
        }
    }

    fun start() {
        context.registerReceiver(sleepReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF))
        ProcessLifecycleOwner.get().lifecycle.addObserver(visibility)
    }

    private suspend fun playsInBackground(): Boolean = controls.preferences.first().ambientAudioPlayInBackground
}
