package com.nendo.argosy.libretro.linkplay

import com.nendo.argosy.R
import com.nendo.argosy.core.notification.NotificationManager
import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.core.notification.showError
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.LaunchProgressTracker
import com.nendo.argosy.data.emulator.LaunchResult
import com.nendo.argosy.data.emulator.PlaySessionTracker
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.permissions.PermissionWatch
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.domain.usecase.game.LaunchGameUseCase
import com.nendo.argosy.ui.screens.common.BackgroundGameLaunch
import com.nendo.argosy.ui.screens.common.LaunchSaveStep
import com.nendo.argosy.ui.screens.common.LaunchVersion
import com.nendo.argosy.ui.screens.common.LaunchVersions
import com.nendo.argosy.ui.screens.common.RunningSessionEnd
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/**
 * Gets this device ready for a link match with the steps of a normal launch. It ends the running
 * session, closes what would hold the game's save or the player, and syncs the save.
 */
class LinkPlayPreparation @Inject constructor(
    private val progress: LaunchProgressTracker,
    private val permissionWatch: PermissionWatch,
    private val playSessions: PlaySessionTracker,
    private val sessionEnd: RunningSessionEnd,
    private val openGames: BackgroundGameLaunch,
    private val openMatches: LinkPlayScreens,
    private val versions: LaunchVersions,
    private val saveStep: LaunchSaveStep,
    private val syncPreferences: SyncPreferencesRepository,
    private val launchGame: LaunchGameUseCase,
    private val notifications: NotificationManager
) {
    /**
     * The launch of the built-in [game], or [LaunchResult.Cancelled] once the player stopped it or
     * was told why it can't start.
     */
    suspend fun launch(game: GameEntity): LaunchResult {
        if (sessionEnd.isSyncing) return refuse(R.string.notif_gamelaunch_busy_syncing)
        val ticket = progress.begin(game.id, game.title) ?: return refuse(R.string.notif_gamelaunch_busy_launching)
        var result: LaunchResult = LaunchResult.Cancelled
        try {
            val variantFileId = versions.variantFileIdFor(game, LaunchVersion.Active)
            if (isCleared(ticket, game, variantFileId) && isSaveReady(ticket, game, variantFileId)) {
                result = launchGame(
                    gameId = game.id,
                    variantFileId = variantFileId,
                    allowVariantPrompt = false,
                    prefetchedGame = game,
                    savesPrepared = true
                )
            }
            return result
        } finally {
            progress.finish(ticket, launched = result is LaunchResult.Success)
        }
    }

    private suspend fun isCleared(ticket: LaunchProgressTracker.Ticket, game: GameEntity, variantFileId: Long?): Boolean {
        if (!permissionWatch.clearForLaunch()) return false
        val isLastMatchClosed = openMatches.closeAll()
        if (!sessionEnd.awaitLast(ticket, channelName = null)) return false
        playSessions.activeSession.value?.let { sessionEnd.evictReturningStopped(it) }
        if (!sessionEnd.awaitLast(ticket, channelName = null)) return false
        if (!isLastMatchClosed || !openGames.closeOwnProcessGame() || !openGames.closeSlotHolding(game.id, variantFileId)) {
            refuse(R.string.notif_gamelaunch_running_copy_not_closed)
            return false
        }
        return openGames.makeRoomForBuiltIn(ticket, game.platformSlug) && !ticket.isCancelled
    }

    private suspend fun isSaveReady(ticket: LaunchProgressTracker.Ticket, game: GameEntity, variantFileId: Long?): Boolean {
        val target = LaunchSaveStep.Target(
            game = game,
            version = versions.saveVersionOf(game.id, variantFileId),
            emulatorPackage = EmulatorRegistry.BUILTIN_PACKAGE,
            isSyncOn = syncPreferences.preferences.first().saveSyncEnabled
        )
        return saveStep.run(ticket, target) != null
    }

    private fun refuse(reason: Int): LaunchResult {
        notifications.showError(NotificationText.Res(reason))
        return LaunchResult.Cancelled
    }
}
