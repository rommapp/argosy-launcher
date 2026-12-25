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
 * Keeps the account's drawn avatar the same on this device and the social server. The server's
 * answers and live updates arrive in SocialRepository.
 */
@Singleton
class QuayPassAvatarSyncCoordinator @Inject constructor(
    private val socialService: ArgosSocialService,
    private val syncPreferencesRepository: SyncPreferencesRepository
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        if (!GameSlots.isSlotProcess) scope.launch {
            socialService.sendThenRead(
                pending = syncPreferencesRepository.preferences.pendingFlag { it.quayPassAvatarSyncPending },
                send = ::flush,
                read = socialService::requestQuayPassAvatar
            )
        }
    }

    private suspend fun flush() {
        val prefs = syncPreferencesRepository.preferences.first()
        val sparse = if (prefs.socialAvatarUseDoodle) prefs.socialAvatarDoodle.orEmpty() else ""
        val raster = QuayPassRasterPng.fromSparseBase64(sparse.takeIf { it.isNotEmpty() }).orEmpty()
        val sent = socialService.sendQuayPassAvatar(sparse, raster)
        if (sent) {
            syncPreferencesRepository.setQuayPassAvatarSyncPending(false)
            Log.i(TAG, "QuayPass avatar synced to server")
        } else {
            Log.w(TAG, "Failed to send QuayPass avatar; will retry on next connect")
        }
    }

    companion object {
        private const val TAG = "QuayPassAvatarSync"
    }
}
