package com.nendo.argosy.ui.screens.common

import com.nendo.argosy.R
import com.nendo.argosy.core.notification.NotificationManager
import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.core.notification.showError
import com.nendo.argosy.core.notification.showSuccess
import com.nendo.argosy.data.cache.ArtSourceRecorder
import com.nendo.argosy.data.cache.ImageCacheManager
import com.nendo.argosy.data.model.ArtSlot
import com.nendo.argosy.data.remote.playstore.PlayStoreService
import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.data.remote.romm.RomMRepository
import com.nendo.argosy.data.remote.romm.RomMResult
import com.nendo.argosy.domain.usecase.download.DownloadGameUseCase
import com.nendo.argosy.domain.usecase.download.DownloadResult
import com.nendo.argosy.domain.usecase.download.FilePickerFlowUseCase
import com.nendo.argosy.domain.usecase.storage.GameStorageBreakdownUseCase
import com.nendo.argosy.ui.common.GameConfirm
import com.nendo.argosy.data.emulator.hasRemovableOriginal
import com.nendo.argosy.domain.usecase.game.DeleteGameUseCase
import com.nendo.argosy.domain.usecase.game.RemoveOriginalDumpUseCase
import com.nendo.argosy.domain.usecase.game.RemoveOriginalResult
import com.nendo.argosy.domain.usecase.game.RemoveServerRemovedGameUseCase
import com.nendo.argosy.domain.usecase.storage.nativeAppNameOf
import com.nendo.argosy.ui.input.SoundFeedbackManager
import com.nendo.argosy.core.input.SoundType
import javax.inject.Inject
import javax.inject.Singleton

enum class GameDeletion { FILES_DELETED, LEFT_LIBRARY }

sealed class RefreshAndroidResult {
    data object Success : RefreshAndroidResult()
    data class Error(val message: String) : RefreshAndroidResult()
}

@Singleton
class GameActionsDelegate @Inject constructor(
    private val gameRepository: GameRepository,
    private val deleteGameUseCase: DeleteGameUseCase,
    private val removeServerRemovedGame: RemoveServerRemovedGameUseCase,
    private val downloadGameUseCase: DownloadGameUseCase,
    private val soundManager: SoundFeedbackManager,
    private val romMRepository: RomMRepository,
    private val playStoreService: PlayStoreService,
    private val imageCacheManager: ImageCacheManager,
    private val artSourceRecorder: ArtSourceRecorder,
    private val storageBreakdown: GameStorageBreakdownUseCase,
    private val filePickerFlowUseCase: FilePickerFlowUseCase,
    private val removeOriginalDump: RemoveOriginalDumpUseCase,
    private val notificationManager: NotificationManager
) {
    suspend fun toggleFavorite(gameId: Long): Boolean? {
        val game = gameRepository.getById(gameId) ?: return null
        val newFavoriteState = !game.isFavorite

        val rommId = game.rommId
        if (rommId != null) {
            romMRepository.toggleFavoriteWithSync(gameId, rommId, newFavoriteState)
        } else {
            gameRepository.updateFavorite(gameId, newFavoriteState)
        }

        soundManager.play(if (newFavoriteState) SoundType.FAVORITE else SoundType.UNFAVORITE)
        return newFavoriteState
    }

    suspend fun hideGame(gameId: Long) {
        gameRepository.updateHidden(gameId, true)
    }

    suspend fun unhideGame(gameId: Long) {
        gameRepository.updateHidden(gameId, false)
    }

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

    suspend fun hideConfirm(gameId: Long): GameConfirm.Hide? =
        gameRepository.getById(gameId)?.let { GameConfirm.Hide(gameId, it.title) }

    suspend fun removeFromLibrary(gameId: Long): Boolean =
        removeServerRemovedGame(gameId) || deleteGameUseCase.removeFromLibrary(gameId)

    suspend fun queueDownload(gameId: Long): DownloadResult {
        return downloadGameUseCase(gameId)
    }

    suspend fun repairMissingDiscs(gameId: Long): DownloadResult {
        return downloadGameUseCase.repairMissingDiscs(gameId)
    }

    suspend fun retryExtraction(gameId: Long): DownloadResult {
        return downloadGameUseCase.retryExtraction(gameId)
    }

    suspend fun redownload(gameId: Long): DownloadResult {
        return downloadGameUseCase.redownload(gameId)
    }

    suspend fun refreshGameData(gameId: Long): RomMResult<Unit> {
        return romMRepository.refreshGameData(gameId)
    }

    suspend fun refreshAndroidGameData(gameId: Long): RefreshAndroidResult {
        val game = gameRepository.getById(gameId)
            ?: return RefreshAndroidResult.Error("Game not found")
        val packageName = game.packageName
            ?: return RefreshAndroidResult.Error("Package name not available")

        return try {
            val details = playStoreService.getAppDetails(packageName).getOrNull()
            if (details != null) {
                val updated = game.copy(
                    description = details.description ?: game.description,
                    developer = details.developer ?: game.developer,
                    genre = details.genre ?: game.genre,
                    rating = details.ratingPercent ?: game.rating
                )
                gameRepository.update(updated)

                details.coverUrl?.let { url ->
                    artSourceRecorder.record(gameId, ArtSlot.COVER, listOf(url), game.title)
                }
                details.screenshotUrls.firstOrNull()?.let { url ->
                    artSourceRecorder.record(gameId, ArtSlot.BACKGROUND, listOf(url), game.title)
                }
                if (details.screenshotUrls.isNotEmpty()) {
                    gameRepository.replaceScreenshotSources(gameId, details.screenshotUrls)
                    imageCacheManager.queueScreenshotCacheByGameId(gameId)
                }

                RefreshAndroidResult.Success
            } else {
                RefreshAndroidResult.Error("App not found on Play Store")
            }
        } catch (e: Exception) {
            RefreshAndroidResult.Error("Failed to refresh: ${e.message}")
        }
    }
}
