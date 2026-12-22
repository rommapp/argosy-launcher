package com.nendo.argosy.ui.screens.common

import androidx.annotation.StringRes
import com.nendo.argosy.R
import com.nendo.argosy.core.notification.NotificationManager
import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.core.notification.showError
import com.nendo.argosy.core.notification.showSuccess
import com.nendo.argosy.data.download.DownloadManager
import com.nendo.argosy.data.scanner.AndroidAppMetadataFetcher
import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.data.remote.romm.RomMRepository
import com.nendo.argosy.data.remote.romm.RomMResult
import com.nendo.argosy.data.update.ApkInstallManager
import com.nendo.argosy.domain.usecase.download.DownloadGameUseCase
import com.nendo.argosy.domain.usecase.download.DownloadResult
import com.nendo.argosy.domain.usecase.download.FilePickerFlowUseCase
import com.nendo.argosy.domain.usecase.storage.GameStorageBreakdownUseCase
import com.nendo.argosy.ui.common.GameConfirm
import com.nendo.argosy.ui.common.isAndroidApp
import com.nendo.argosy.ui.common.toNotificationText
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

@Singleton
class GameActionsDelegate @Inject constructor(
    private val gameRepository: GameRepository,
    private val deleteGameUseCase: DeleteGameUseCase,
    private val removeServerRemovedGame: RemoveServerRemovedGameUseCase,
    private val downloadGameUseCase: DownloadGameUseCase,
    private val soundManager: SoundFeedbackManager,
    private val romMRepository: RomMRepository,
    private val androidAppMetadata: AndroidAppMetadataFetcher,
    private val storageBreakdown: GameStorageBreakdownUseCase,
    private val filePickerFlowUseCase: FilePickerFlowUseCase,
    private val removeOriginalDump: RemoveOriginalDumpUseCase,
    private val notificationManager: NotificationManager,
    private val downloadManager: DownloadManager,
    private val apkInstallManager: ApkInstallManager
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

    /**
     * Deletes the game's files as [deleteLocalFile] does and tells the player what went.
     */
    suspend fun deleteAndReport(gameId: Long, withSoundtrack: Boolean): GameDeletion {
        val deletion = deleteLocalFile(gameId, withSoundtrack)
        showSuccess(
            when (deletion) {
                GameDeletion.LEFT_LIBRARY -> R.string.common_notice_game_deleted
                GameDeletion.FILES_DELETED -> R.string.common_notice_download_deleted
            }
        )
        return deletion
    }

    /**
     * Removes the game from the library and reports the outcome. True when it is gone.
     */
    suspend fun removeFromLibrary(gameId: Long): Boolean {
        val removed = removeServerRemovedGame(gameId) || deleteGameUseCase.removeFromLibrary(gameId)
        if (removed) {
            showSuccess(R.string.common_notice_removed_from_library)
        } else {
            showError(R.string.common_notice_remove_failed)
        }
        return removed
    }

    /**
     * Queues the game's download and reports anything the player would not see from the download
     * itself. A screen that can offer a retry passes [onExtractionFailed] and shows its own prompt
     * in place of the notice.
     */
    suspend fun queueDownload(
        gameId: Long,
        onExtractionFailed: ((DownloadResult.ExtractionFailed) -> Unit)? = null
    ) {
        when (val result = downloadGameUseCase(gameId)) {
            is DownloadResult.Queued -> Unit
            is DownloadResult.AlreadyDownloaded -> showSuccess(R.string.common_notice_already_downloaded)
            is DownloadResult.MultiDiscQueued -> notificationManager.showSuccess(
                NotificationText.Plural(
                    R.plurals.common_notice_discs_queued,
                    result.discCount,
                    listOf(result.discCount)
                )
            )
            is DownloadResult.Error -> notificationManager.showError(result.reason.toNotificationText())
            is DownloadResult.ExtractionFailed ->
                onExtractionFailed?.invoke(result) ?: showError(R.string.common_notice_extraction_failed)
        }
    }

    suspend fun installApk(gameId: Long) {
        if (!apkInstallManager.installApkForGame(gameId)) showError(R.string.common_notice_apk_install_failed)
    }

    fun resumeDownload(gameId: Long) = downloadManager.resumeDownload(gameId)

    suspend fun repairMissingDiscs(gameId: Long): DownloadResult {
        return downloadGameUseCase.repairMissingDiscs(gameId)
    }

    suspend fun retryExtraction(gameId: Long): DownloadResult {
        return downloadGameUseCase.retryExtraction(gameId)
    }

    suspend fun redownload(gameId: Long): DownloadResult {
        return downloadGameUseCase.redownload(gameId)
    }

    /**
     * Fetches the game's details again, from the app store for an Android game and from the server
     * for any other, and reports the outcome. True when the stored details were refreshed.
     */
    suspend fun refreshData(gameId: Long): Boolean {
        val game = gameRepository.getById(gameId) ?: return false
        if (game.isAndroidApp) return refreshAndroidData(gameId, game.packageName)
        return when (val result = romMRepository.refreshGameData(gameId)) {
            is RomMResult.Success -> {
                showSuccess(R.string.common_notice_game_data_refreshed)
                true
            }
            is RomMResult.Error -> {
                notificationManager.showError(NotificationText.Raw(result.message))
                false
            }
        }
    }

    private suspend fun refreshAndroidData(gameId: Long, packageName: String?): Boolean {
        val refreshed = packageName != null && androidAppMetadata.fetch(gameId, packageName)
        if (refreshed) {
            showSuccess(R.string.common_notice_game_data_refreshed)
        } else {
            showError(R.string.common_notice_app_data_failed)
        }
        return refreshed
    }

    private fun showSuccess(@StringRes text: Int) = notificationManager.showSuccess(NotificationText.Res(text))

    private fun showError(@StringRes text: Int) = notificationManager.showError(NotificationText.Res(text))
}
