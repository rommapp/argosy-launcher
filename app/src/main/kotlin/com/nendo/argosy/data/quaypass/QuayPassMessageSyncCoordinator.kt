package com.nendo.argosy.data.quaypass

import android.util.Log
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.social.ArgosSocialService
import com.nendo.argosy.libretro.slot.GameSlots
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps the account's greeting the same on this device and the social server. The server's answers
 * and live updates arrive in SocialRepository.
 */
@Singleton
class QuayPassMessageSyncCoordinator @Inject constructor(
    private val socialService: ArgosSocialService,
    private val syncPreferencesRepository: SyncPreferencesRepository
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        if (!GameSlots.isSlotProcess) scope.launch {
            socialService.sendThenRead(
                pending = syncPreferencesRepository.preferences.pendingFlag { it.quayPassMessageSyncPending },
                send = ::flush,
                read = socialService::requestQuayPassMessage
            )
        }
    }

    private suspend fun flush() {
        val message = syncPreferencesRepository.preferences.first().quayPassGreeting.orEmpty()
        val sent = socialService.sendQuayPassMessage(message)
        if (sent) {
            syncPreferencesRepository.setQuayPassMessageSyncPending(false)
            Log.i(TAG, "QuayPass message synced to server")
        } else {
            Log.w(TAG, "Failed to send QuayPass message; will retry on next connect")
        }
    }

    companion object {
        private const val TAG = "QuayPassMessageSync"
    }
}
