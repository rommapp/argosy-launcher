package com.nendo.argosy.ui.screens.home.delegates

import androidx.compose.ui.graphics.toArgb
import com.nendo.argosy.BuildConfig
import com.nendo.argosy.ui.theme.generated.ColorTokens
import com.nendo.argosy.data.preferences.AppPreferencesRepository
import com.nendo.argosy.data.preferences.DisplayPreferencesRepository
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.preferences.UserPreferences
import com.nendo.argosy.data.preferences.UserPreferencesRepository
import com.nendo.argosy.data.remote.romm.RomMRepository
import com.nendo.argosy.data.setup.SetupStateRepository
import com.nendo.argosy.data.social.uploader.PlaySessionPullScheduler
import com.nendo.argosy.data.steam.SteamAuthManager
import com.nendo.argosy.domain.model.AppStyle
import com.nendo.argosy.domain.model.Changelog
import com.nendo.argosy.domain.model.ChangelogEntry
import com.nendo.argosy.domain.model.RequiredAction
import com.nendo.argosy.domain.model.WhatsNew
import com.nendo.argosy.data.sync.PlatformSyncQueue
import com.nendo.argosy.ui.retro.StyleCurtain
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
    val changelogEntry: ChangelogEntry? = null,
    val inputTourOpen: Boolean = false,
    val classicOffer: ClassicOfferFocus? = null
)

/**
 * The button under the cursor in the offer of the Classic style.
 */
enum class ClassicOfferFocus { DECLINE, ACCEPT }

class HomeSyncDelegate @Inject constructor(
    private val romMRepository: RomMRepository,
    private val platformSyncQueue: PlatformSyncQueue,
    private val preferencesRepository: UserPreferencesRepository,
    private val syncPreferencesRepository: SyncPreferencesRepository,
    private val appPreferencesRepository: AppPreferencesRepository,
    private val displayPreferencesRepository: DisplayPreferencesRepository,
    private val steamAuthManager: SteamAuthManager,
    private val playSessionPullScheduler: PlaySessionPullScheduler,
    private val setupStateRepository: SetupStateRepository
) {
    private val _state = MutableStateFlow(SyncState())
    val state: StateFlow<SyncState> = _state.asStateFlow()

    fun initializeRomM(scope: CoroutineScope, onSyncComplete: () -> Unit, onFavoritesRefreshed: suspend () -> Unit) {
        scope.launch {
            romMRepository.initialize()

            if (romMRepository.isConnected()) {
                val prefs = syncPreferencesRepository.preferences.first()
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
        val open = _state.value
        if (open.changelogEntry != null || open.inputTourOpen || open.classicOffer != null) return
        val prefs = preferencesRepository.preferences.first()
        val entry = takeReleaseEntry(prefs)
        val seen = prefs.app.seenRelease
        val knowsClassic = seen.classicOffer || prefs.display.homeLayout.style == AppStyle.CLASSIC
        if (knowsClassic && !seen.classicOffer) appPreferencesRepository.setClassicOfferSeen()
        val classicDue = seen.version != null && !knowsClassic && offersClassic(prefs)
        val setupPending = (!seen.inputTour || classicDue) && setupStateRepository.needsSetup.first()
        when (val popup = WhatsNew.pick(entry, seen.inputTour, setupPending, classicDue)) {
            is WhatsNew.Release -> _state.update { it.copy(changelogEntry = popup.entry) }
            WhatsNew.InputTour -> _state.update { it.copy(inputTourOpen = true) }
            WhatsNew.ClassicOffer -> _state.update { it.copy(classicOffer = ClassicOfferFocus.ACCEPT) }
            null -> Unit
        }
    }

    private fun offersClassic(prefs: UserPreferences): Boolean =
        AppStyle.CLASSIC in displayPreferencesRepository.homeLayoutOnScreen(prefs.display.homeLayout).offeredStyles

    fun focusClassicOffer(focus: ClassicOfferFocus) =
        _state.update { if (it.classicOffer == null) it else it.copy(classicOffer = focus) }

    fun answerClassicOffer(scope: CoroutineScope, accepted: Boolean) {
        if (_state.value.classicOffer == null) return
        scope.launch {
            appPreferencesRepository.setClassicOfferSeen()
            if (accepted) {
                StyleCurtain.changeTo(AppStyle.CLASSIC) {
                    _state.update { it.copy(classicOffer = null) }
                    val layout = displayPreferencesRepository.preferences.first().homeLayout
                    displayPreferencesRepository.setHomeLayout(layout.styled(AppStyle.CLASSIC))
                }
            }
            _state.update { it.copy(classicOffer = null) }
        }
    }

    private suspend fun takeReleaseEntry(prefs: UserPreferences): ChangelogEntry? {
        val lastSeenVersion = prefs.app.seenRelease.version
        val currentVersion = BuildConfig.VERSION_NAME

        if (lastSeenVersion == null) {
            appPreferencesRepository.setLastSeenVersion(currentVersion)
            appPreferencesRepository.setClassicOfferSeen()
            Changelog.getEntry(currentVersion)?.let { appPreferencesRepository.setLastWhatsNewShown(it.version) }
            return null
        }
        if (lastSeenVersion == currentVersion) return null

        val majorBefore = lastSeenVersion.substringBefore('.').toIntOrNull()
        if (majorBefore != null && majorBefore < 2 && prefs.display.primaryColor == null) {
            displayPreferencesRepository.setPrimaryColor(ColorTokens.Domain.legacyAccent.toArgb())
        }
        val entry = Changelog.entryToShow(currentVersion, lastSeenVersion, prefs.app.seenRelease.whatsNew)
        if (entry != null && entry.requiresActiveSteamAccount && steamAuthManager.getActiveAccount() == null) {
            return null
        }
        appPreferencesRepository.setLastSeenVersion(currentVersion)
        entry?.let { appPreferencesRepository.setLastWhatsNewShown(it.version) }
        return entry
    }

    fun dismissChangelog(scope: CoroutineScope) {
        scope.launch {
            appPreferencesRepository.setLastSeenVersion(BuildConfig.VERSION_NAME)
            val afterRelease = _state.value.changelogEntry != null
            if (_state.value.inputTourOpen) appPreferencesRepository.setInputTourSeen()
            _state.update { it.copy(changelogEntry = null, inputTourOpen = false) }
            if (afterRelease) checkForChangelog()
        }
    }

    fun handleChangelogAction(scope: CoroutineScope, action: RequiredAction): RequiredAction {
        scope.launch {
            appPreferencesRepository.setLastSeenVersion(BuildConfig.VERSION_NAME)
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

