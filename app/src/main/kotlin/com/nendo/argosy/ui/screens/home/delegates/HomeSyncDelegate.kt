package com.nendo.argosy.ui.screens.home.delegates

import androidx.compose.ui.graphics.toArgb
import com.nendo.argosy.BuildConfig
import com.nendo.argosy.ui.theme.generated.ColorTokens
import com.nendo.argosy.data.preferences.UserPreferencesRepository
import com.nendo.argosy.data.remote.romm.RomMRepository
import com.nendo.argosy.data.social.uploader.PlaySessionPullScheduler
import com.nendo.argosy.data.steam.SteamAuthManager
import com.nendo.argosy.domain.model.Changelog
import com.nendo.argosy.domain.model.ChangelogEntry
import com.nendo.argosy.domain.model.RequiredAction
import com.nendo.argosy.data.sync.PlatformSyncQueue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.temporal.ChronoUnit
import javax.inject.Inject

private const val AUTO_SYNC_DAYS = 7L

data class SyncState(
    val changelogEntry: ChangelogEntry? = null
)

class HomeSyncDelegate @Inject constructor(
    private val romMRepository: RomMRepository,
    private val platformSyncQueue: PlatformSyncQueue,
    private val preferencesRepository: UserPreferencesRepository,
    private val steamAuthManager: SteamAuthManager,
    private val playSessionPullScheduler: PlaySessionPullScheduler
) {
    private val _state = MutableStateFlow(SyncState())
    val state: StateFlow<SyncState> = _state.asStateFlow()

    fun initializeRomM(scope: CoroutineScope, onSyncComplete: () -> Unit, onFavoritesRefreshed: suspend () -> Unit) {
        scope.launch {
            romMRepository.initialize()

            if (romMRepository.isConnected()) {
                val prefs = preferencesRepository.preferences.first()
                val lastSync = prefs.lastRommSync
                val oneWeekAgo = Instant.now().minus(AUTO_SYNC_DAYS, ChronoUnit.DAYS)
                val isStale = lastSync == null || lastSync.isBefore(oneWeekAgo)

                if (isStale && !platformSyncQueue.isLibraryBusyNow()) {
                    platformSyncQueue.enqueueLibrary(
                        initializeFirst = true,
                        changesSince = prefs.rommChangesWatermark ?: lastSync,
                        onComplete = onSyncComplete
                    )
                } else {
                    romMRepository.refreshFavoritesIfNeeded()
                    onFavoritesRefreshed()
                }
            }
        }
    }

    fun syncFromRomm(@Suppress("UNUSED_PARAMETER") scope: CoroutineScope, onSyncComplete: () -> Unit) {
        platformSyncQueue.enqueueLibrary(initializeFirst = true, onComplete = onSyncComplete)
    }

    fun refreshFavoritesIfConnected(scope: CoroutineScope, onFavoritesRefreshed: suspend () -> Unit) {
        if (romMRepository.isConnected()) {
            scope.launch {
                romMRepository.refreshFavoritesIfNeeded()
                onFavoritesRefreshed()
            }
        }
    }

    fun pullPlaySessionsIfDue() = playSessionPullScheduler.requestIfDue()

    suspend fun checkForChangelog() {
        val prefs = preferencesRepository.preferences.first()
        val lastSeenVersion = prefs.seenRelease.version
        val currentVersion = BuildConfig.VERSION_NAME

        if (lastSeenVersion == null) {
            preferencesRepository.setLastSeenVersion(currentVersion)
            Changelog.getEntry(currentVersion)?.let { preferencesRepository.setLastWhatsNewShown(it.version) }
            return
        }

        if (lastSeenVersion != currentVersion) {
            val majorBefore = lastSeenVersion.substringBefore('.').toIntOrNull()
            if (majorBefore != null && majorBefore < 2 && prefs.primaryColor == null) {
                preferencesRepository.setPrimaryColor(ColorTokens.Domain.legacyAccent.toArgb())
            }
            val entry = Changelog.entryToShow(currentVersion, lastSeenVersion, prefs.seenRelease.whatsNew)
            if (entry != null) {
                if (entry.requiresActiveSteamAccount && steamAuthManager.getActiveAccount() == null) {
                    return
                }
                preferencesRepository.setLastSeenVersion(currentVersion)
                preferencesRepository.setLastWhatsNewShown(entry.version)
                _state.update { it.copy(changelogEntry = entry) }
            } else {
                preferencesRepository.setLastSeenVersion(currentVersion)
            }
        }
    }

    fun dismissChangelog(scope: CoroutineScope) {
        scope.launch {
            preferencesRepository.setLastSeenVersion(BuildConfig.VERSION_NAME)
            _state.update { it.copy(changelogEntry = null) }
        }
    }

    fun handleChangelogAction(scope: CoroutineScope, action: RequiredAction): RequiredAction {
        scope.launch {
            preferencesRepository.setLastSeenVersion(BuildConfig.VERSION_NAME)
            _state.update { it.copy(changelogEntry = null) }
        }
        return action
    }

    fun resyncPlatform(
        scope: CoroutineScope,
        platformId: Long,
        platformName: String,
        onComplete: suspend () -> Unit
    ) {
        platformSyncQueue.enqueuePlatform(platformId, platformName) {
            scope.launch { onComplete() }
        }
    }
}

