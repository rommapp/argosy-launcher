package com.nendo.argosy.data.netplay.external

import android.app.Application
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.PlaySessionTracker
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.util.RootShell
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Watches the external emulator of the active play session for a running netplay session, while
 * the player shares what they are playing. It reads the emulator's own sockets, which takes root.
 */
@Singleton
class ExternalNetplayDetector @Inject constructor(
    private val application: Application,
    private val playSessionTracker: PlaySessionTracker,
    private val syncPreferencesRepository: SyncPreferencesRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val debouncer = DetectionDebouncer()

    private val _current = MutableStateFlow<ExternalNetplay?>(null)
    val current: StateFlow<ExternalNetplay?> = _current.asStateFlow()

    init {
        if (!com.nendo.argosy.libretro.slot.GameSlots.isSlotProcess) observeSessions()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observeSessions() {
        scope.launch {
            combine(
                playSessionTracker.activeSession,
                syncPreferencesRepository.preferences
            ) { session, prefs ->
                session?.emulatorPackage?.takeIf {
                    prefs.socialSessionToken != null && prefs.socialOnlineStatusEnabled && prefs.socialShowNowPlaying
                }
            }
                .distinctUntilChanged()
                .collectLatest { packageName ->
                    debouncer.reset()
                    _current.value = null
                    val emulatorId = packageName
                        ?.takeIf { it != EmulatorRegistry.BUILTIN_PACKAGE }
                        ?.let(ExternalNetplaySignatures::emulatorIdForPackage)
                        ?: return@collectLatest
                    poll(packageName, emulatorId)
                }
        }
    }

    private suspend fun poll(packageName: String, emulatorId: String) {
        if (!RootShell.isAvailable) return
        val uid = runCatching { application.packageManager.getApplicationInfo(packageName, 0).uid }.getOrNull() ?: return
        while (true) {
            _current.value = debouncer.observe(detectFromSockets(emulatorId, uid))
            delay(POLL_INTERVAL_MS)
        }
    }

    private fun detectFromSockets(emulatorId: String, uid: Int): ExternalNetplay? {
        val result = RootShell.run(application, ProcNetSockets.readScript()) ?: return null
        val role = ExternalNetplaySignatures.match(emulatorId, uid, ProcNetSockets.parse(result.output))
        return role?.let { ExternalNetplay(emulatorId, it, ExternalNetplaySource.SOCKET) }
    }

    companion object {
        private const val POLL_INTERVAL_MS = 15_000L
    }
}
