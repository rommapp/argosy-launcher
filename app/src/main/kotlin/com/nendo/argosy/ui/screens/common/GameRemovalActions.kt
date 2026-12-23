package com.nendo.argosy.ui.screens.common

import com.nendo.argosy.R
import com.nendo.argosy.core.notification.NotificationManager
import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.core.notification.showError
import com.nendo.argosy.core.notification.showSuccess
import com.nendo.argosy.data.emulator.hasRemovableOriginal
import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.domain.usecase.download.FilePickerFlowUseCase
import com.nendo.argosy.domain.usecase.game.DeleteGameUseCase
import com.nendo.argosy.domain.usecase.game.RemoveOriginalDumpUseCase
import com.nendo.argosy.domain.usecase.game.RemoveOriginalResult
import com.nendo.argosy.domain.usecase.game.RemoveServerRemovedGameUseCase
import com.nendo.argosy.domain.usecase.storage.GameStorageBreakdownUseCase
import com.nendo.argosy.domain.usecase.storage.nativeAppNameOf
import com.nendo.argosy.ui.common.GameConfirm
import javax.inject.Inject
import javax.inject.Singleton

enum class GameDeletion { FILES_DELETED, LEFT_LIBRARY }

@Singleton
class GameRemovalActions @Inject constructor(
    private val gameRepository: GameRepository,
    private val deleteGameUseCase: DeleteGameUseCase,
    private val removeServerRemovedGame: RemoveServerRemovedGameUseCase,
    private val storageBreakdown: GameStorageBreakdownUseCase,
    private val filePickerFlowUseCase: FilePickerFlowUseCase,
    private val removeOriginalDump: RemoveOriginalDumpUseCase,
    private val notificationManager: NotificationManager
) {
    /**
     * Deletes the game's files, and its soundtrack when [withSoundtrack]. Returns
     * [GameDeletion.LEFT_LIBRARY] when the game itself is gone, which happens for a local-library
     * game; callers showing that game must leave it.
     */
    suspend fun deleteLocalFile(gameId: Long, withSoundtrack: Boolean): GameDeletion {
        val leavesLibrary = gameRepository.getById(gameId)?.source?.isUserLibrary == true
        if (withSoundtrack) filePickerFlowUseCase.purgeSoundtrack(gameId)
        val deleted = deleteGameUseCase(gameId)
        return if (deleted && leavesLibrary) GameDeletion.LEFT_LIBRARY else GameDeletion.FILES_DELETED
    }

    suspend fun deleteDownloadConfirm(gameId: Long): GameConfirm.DeleteDownload? =
        storageBreakdown.deleteSummary(gameId)?.let {
            GameConfirm.DeleteDownload(
                gameId,
                it.title,
                it.hasSoundtrack,
                it.unsyncedSaves,
                nativeAppName = it.nativeAppName,
                leavesLibrary = it.leavesLibraryOnDelete
            )
        }

    /**
     * Deletes the game's files as [deleteLocalFile] does and tells the player what went.
     */
    suspend fun deleteAndReport(gameId: Long, withSoundtrack: Boolean): GameDeletion {
        val deletion = deleteLocalFile(gameId, withSoundtrack)
        val notice = when (deletion) {
            GameDeletion.LEFT_LIBRARY -> R.string.common_notice_game_deleted
            GameDeletion.FILES_DELETED -> R.string.common_notice_download_deleted
        }
        notificationManager.showSuccess(NotificationText.Res(notice))
        return deletion
    }

    suspend fun removeOriginalConfirm(gameId: Long): GameConfirm.RemoveOriginal? {
        val game = gameRepository.getById(gameId) ?: return null
        if (!hasRemovableOriginal(game.playableInPeanuts, game.localPath)) return null
        val appName = nativeAppNameOf(game) ?: return null
        return GameConfirm.RemoveOriginal(gameId, game.title, appName)
    }

    /**
     * Removes the game's original dump and reports the outcome. True when the dump is gone and
     * the game plays from its build.
     */
    suspend fun removeOriginal(gameId: Long): Boolean {
        val removed = removeOriginalDump(gameId) == RemoveOriginalResult.REMOVED
        if (removed) {
            notificationManager.showSuccess(NotificationText.Res(R.string.common_notice_original_removed))
        } else {
            notificationManager.showError(NotificationText.Res(R.string.common_notice_original_remove_failed))
        }
        return removed
    }

    /**
     * Removes the game from the library and reports the outcome. True when it is gone.
     */
    suspend fun removeFromLibrary(gameId: Long): Boolean {
        val removed = removeServerRemovedGame(gameId) || deleteGameUseCase.removeFromLibrary(gameId)
        if (removed) {
            notificationManager.showSuccess(NotificationText.Res(R.string.common_notice_removed_from_library))
        } else {
            notificationManager.showError(NotificationText.Res(R.string.common_notice_remove_failed))
        }
        return removed
    }
}
