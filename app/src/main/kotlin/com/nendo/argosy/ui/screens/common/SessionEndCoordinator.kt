package com.nendo.argosy.ui.screens.common

import android.app.Application
import android.util.Log
import com.nendo.argosy.data.emulator.ActiveSession
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.EmulatorResolver
import com.nendo.argosy.data.emulator.GameLauncher
import com.nendo.argosy.data.emulator.LaunchProgressTracker
import com.nendo.argosy.data.emulator.PlaySessionTracker
import com.nendo.argosy.data.emulator.SavePathRegistry
import com.nendo.argosy.data.emulator.SavePathValidator
import com.nendo.argosy.data.emulator.SessionEndResult
import com.nendo.argosy.data.emulator.background.KeepAlivePolicy
import com.nendo.argosy.data.preferences.AppPreferencesRepository
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.domain.model.SyncProgress
import com.nendo.argosy.util.SafeCoroutineScope
import com.nendo.argosy.util.openStorageAccessSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "SessionEnd"
private const val SHORT_SESSION_SECONDS = 30L

@Singleton
class SessionEndCoordinator @Inject constructor(
    private val application: Application,
    private val playSessionTracker: PlaySessionTracker,
    private val emulatorResolver: EmulatorResolver,
    private val appPreferencesRepository: AppPreferencesRepository,
    private val syncPreferencesRepository: SyncPreferencesRepository,
    private val gameRepository: GameRepository,
    private val savePathValidator: SavePathValidator,
    private val gameLauncher: GameLauncher,
    private val launchProgressTracker: LaunchProgressTracker,
    private val keepAlivePolicy: KeepAlivePolicy
) {
    private val scope = SafeCoroutineScope(Dispatchers.Main.immediate, "SessionEnd")

    private val _syncOverlayState = MutableStateFlow<SyncOverlayState?>(null)
    val syncOverlayState: StateFlow<SyncOverlayState?> = _syncOverlayState.asStateFlow()

    private val _sessionEndRunning = MutableStateFlow(false)

    /**
     * True while a session end this coordinator started is capturing and syncing its save, until
     * [PlaySessionTracker.endSession] has returned or thrown and its result is handled. False on the
     * short-session, unresolved-emulator and sync-off paths, while a blocked prompt is up, and for
     * the session end that answering the prompt starts.
     */
    val sessionEndRunning: StateFlow<Boolean> = _sessionEndRunning.asStateFlow()

    /**
     * Ends the session whose game has closed, or recovers a persisted one when none is live. The
     * returned job completes once the session end and its save work have returned.
     */
    fun endClosedSession(): Job {
        val session = playSessionTracker.activeSession.value
            ?: return playSessionTracker.endSessionInBackground()
        return scope.launch { endSession(session) }
    }

    suspend fun stopBackgroundEmulator(packageName: String) = gameLauncher.forceStopEmulator(packageName)

    /**
     * Whether a session stays on hold after the player returns to Argosy: only for an external
     * emulator Argosy can find, resume and stop. Any other game counts as closed once Argosy is in
     * front.
     */
    suspend fun holdsWhileAway(emulatorPackage: String): Boolean =
        emulatorPackage != EmulatorRegistry.BUILTIN_PACKAGE && keepAlivePolicy.keepsAlive(emulatorPackage)

    /**
     * Whether an emulator that left its screen is stopped. The built-in game stops unless games
     * stay open. An external emulator stays in the background unless [shouldStopAfterSession]
     * closes it or it draws on both screens, where leaving it would hold a window on the other one.
     */
    suspend fun stopsAfterLeavingScreen(emulatorPackage: String): Boolean =
        if (emulatorPackage == EmulatorRegistry.BUILTIN_PACKAGE) {
            !keepAlivePolicy.keepsAlive(emulatorPackage)
        } else {
            shouldStopAfterSession(emulatorPackage) ||
                EmulatorLaunchTargetResolver.drawsBothScreens(emulatorPackage)
        }

    /**
     * Whether an external emulator is stopped when its session ends: the emulator requires it, or
     * the user closes emulators on session end. Never true for the built-in emulator or Argosy.
     */
    suspend fun shouldStopAfterSession(emulatorPackage: String): Boolean {
        if (emulatorPackage == EmulatorRegistry.BUILTIN_PACKAGE) return false
        if (emulatorPackage == application.packageName) return false
        val emulator = emulatorResolver.resolveEmulatorId(emulatorPackage)
            ?.let { EmulatorRegistry.getById(it) }
            ?: return false
        return emulator.launchConfig.requiresEmulatorKill ||
            appPreferencesRepository.preferences.first().closeEmulatorOnSessionEnd
    }

    private fun stopEmulatorAfterSession(session: ActiveSession) {
        scope.launch(Dispatchers.IO) { stopEmulatorUnlessLaunching(session, launchWaiting = false) }
    }

    private suspend fun stopEmulatorUnlessLaunching(session: ActiveSession, launchWaiting: Boolean) {
        val current = playSessionTracker.activeSession.value
        if (current?.emulatorPackage == session.emulatorPackage) return
        if (launchProgressTracker.launchLive.value && !launchWaiting) {
            Log.d(TAG, "launch in progress, leaving ${session.emulatorPackage} running")
            return
        }
        if (shouldStopAfterSession(session.emulatorPackage)) {
            gameLauncher.forceStopEmulator(session.emulatorPackage)
        }
    }

    private suspend fun endSession(session: ActiveSession) {
        val sessionDuration = playSessionTracker.getSessionDuration()
        val sawSave = playSessionTracker.sawSaveActivity()
        val isShort = sessionDuration != null && sessionDuration.seconds < SHORT_SESSION_SECONDS
        if (isShort && !sawSave) {
            Log.d(TAG, "short session (${sessionDuration?.seconds}s), cancelling without backup")
            playSessionTracker.cancelSession()
            stopEmulatorAfterSession(session)
            return
        }

        val emulatorId = emulatorResolver.resolveEmulatorId(session.emulatorPackage)
        if (emulatorId == null) {
            Log.d(TAG, "cannot resolve emulatorId, ending session without sync")
            playSessionTracker.endSession()
            stopEmulatorAfterSession(session)
            return
        }

        try {
            val prefs = syncPreferencesRepository.preferences.first()
            val game = gameRepository.getById(session.gameId)
            if (!SavePathRegistry.canSyncWithSettings(emulatorId, prefs.saveSyncEnabled, game?.platformSlug)) {
                playSessionTracker.endSession()
                stopEmulatorAfterSession(session)
                return
            }

            val gameTitle = game?.title ?: "Game"
            val emulatorName = EmulatorRegistry.getById(emulatorId)?.displayName

            when (val validation = savePathValidator.validateAccess(emulatorId, session.emulatorPackage)) {
                is SavePathValidator.Result.PermissionRequired -> {
                    showBlockedOverlay(gameTitle, SyncProgress.BlockedReason.PermissionRequired(emulatorName), session)
                    return
                }
                is SavePathValidator.Result.AccessDenied -> {
                    showBlockedOverlay(
                        gameTitle,
                        SyncProgress.BlockedReason.AccessDenied(emulatorName, validation.path, platformSlug = game?.platformSlug),
                        session
                    )
                    return
                }
                is SavePathValidator.Result.SavePathNotFound,
                is SavePathValidator.Result.Valid,
                is SavePathValidator.Result.NotFolderBased,
                is SavePathValidator.Result.NoConfig -> Unit
            }

            Log.d(TAG, "[DualSync] Starting post-session sync | game=$gameTitle, channel=${session.channelName}, emulator=$emulatorId")
            val launchLiveBefore = launchProgressTracker.launchLive.value
            _sessionEndRunning.value = true
            try {
                val result = playSessionTracker.endSession()
                Log.d(TAG, "[DualSync] endSession result: ${result::class.simpleName}")

                when (result) {
                    is SessionEndResult.Success, is SessionEndResult.Duplicate, is SessionEndResult.Skipped -> Unit
                    is SessionEndResult.SaveUnreadable -> {
                        stopEmulatorAfterSession(session)
                        val blockedEmulator = EmulatorRegistry.getById(result.emulatorId)?.displayName ?: emulatorName
                        val damagedFile = result.lookup.damagedFile
                        val reason = when {
                            damagedFile != null ->
                                SyncProgress.BlockedReason.SaveDamaged(blockedEmulator, damagedFile)
                            result.lookup.missingSaveId ->
                                SyncProgress.BlockedReason.SaveIdMissing(blockedEmulator)
                            else -> SyncProgress.BlockedReason.AccessDenied(
                                blockedEmulator,
                                result.lookup.dirPath,
                                platformSlug = game?.platformSlug
                            )
                        }
                        showBlockedOverlay(gameTitle, reason, session = null)
                        return
                    }
                    is SessionEndResult.Error -> Log.w(TAG, "[DualSync] Session end error: ${result.message}")
                }
                withContext(Dispatchers.IO) { stopEmulatorUnlessLaunching(session, launchWaiting = !launchLiveBefore) }
            } finally {
                _sessionEndRunning.value = false
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "session end failed", e)
            _syncOverlayState.value = null
            playSessionTracker.endSessionInBackground().join()
            stopEmulatorAfterSession(session)
        }
    }

    private fun showBlockedOverlay(gameTitle: String, progress: SyncProgress.BlockedReason, session: ActiveSession?) {
        val isSwitchAccessDenied = progress is SyncProgress.BlockedReason.AccessDenied &&
            progress.platformSlug == "switch"
        _syncOverlayState.value = SyncOverlayState(
            gameTitle = gameTitle,
            syncProgress = progress,
            onGrantPermission = {
                openAllFilesAccessSettings()
                dismissBlockedOverlay(session)
            },
            onOpenSettings = if (isSwitchAccessDenied) {
                { dismissBlockedOverlay(session) }
            } else null,
            onDisableSync = {
                scope.launch { syncPreferencesRepository.setSaveSyncEnabled(false) }
                dismissBlockedOverlay(session)
            },
            onSkip = { dismissBlockedOverlay(session) }
        )
    }

    private fun dismissBlockedOverlay(session: ActiveSession?) {
        _syncOverlayState.value = null
        scope.launch {
            playSessionTracker.endSession()
            session?.let { stopEmulatorAfterSession(it) }
        }
    }

    private fun openAllFilesAccessSettings() {
        application.openStorageAccessSettings()
    }
}
