package com.nendo.argosy.data.permissions

import com.nendo.argosy.data.emulator.LaunchProgressTracker
import com.nendo.argosy.data.emulator.PlaySessionTracker
import com.nendo.argosy.data.preferences.AppPreferencesRepository
import com.nendo.argosy.data.setup.SetupStateRepository
import com.nendo.argosy.domain.model.ArgosyPermission
import com.nendo.argosy.domain.model.PermissionAvailability
import com.nendo.argosy.domain.model.PermissionSheetKind
import com.nendo.argosy.domain.model.PermissionSheetRequest
import com.nendo.argosy.util.SafeCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Says once that play time in other emulators and Android games needs usage access, and offers to
 * allow it. Waits until the player is back in Argosy after such a game, with nothing else going on.
 * Says nothing while setup is due, whose permissions page asks for the same thing.
 */
@Singleton
class PlayTimeAccessPrompt @Inject constructor(
    private val registry: PermissionRegistry,
    private val sheets: PermissionSheetController,
    private val appPreferences: AppPreferencesRepository,
    private val setupState: dagger.Lazy<SetupStateRepository>,
    private val tracker: PlaySessionTracker,
    private val launchProgress: LaunchProgressTracker
) {
    private val scope = SafeCoroutineScope(Dispatchers.IO, "PlayTimeAccessPrompt")

    fun start() {
        scope.launch { tracker.uncountedSessions.collect { offerOnce() } }
    }

    internal suspend fun offerOnce() {
        if (!isDue()) return
        launcherIsFree().first { it }
        if (!isDue()) return
        val request = PermissionSheetRequest(PermissionSheetKind.PLAY_TIME, listOf(ArgosyPermission.USAGE_ACCESS))
        sheets.showIfFree(request) { appPreferences.markPlayTimeAccessTold() }
    }

    private suspend fun isDue(): Boolean {
        if (appPreferences.wasPlayTimeAccessTold()) return false
        if (setupState.get().needsSetup.first()) return false
        val access = withContext(Dispatchers.IO) { registry.availabilityOf(ArgosyPermission.USAGE_ACCESS) }
        return access == PermissionAvailability.MISSING
    }

    @OptIn(FlowPreview::class)
    private fun launcherIsFree(): Flow<Boolean> {
        val nothingPlaying = combine(
            tracker.activeSession, tracker.sessionEnding, tracker.pendingSessionConflict, launchProgress.launchLive
        ) { session, ending, conflict, launching -> session == null && !ending && conflict == null && !launching }
        return combine(nothingPlaying, sheets.isFree) { idle, free -> idle && free }.debounce(SETTLE_MS)
    }

    private companion object {
        const val SETTLE_MS = 1_500L
    }
}
