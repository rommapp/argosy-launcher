package com.nendo.argosy.ui.screens.common

import androidx.annotation.StringRes
import com.nendo.argosy.R
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.core.notification.NotificationManager
import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.core.notification.showError
import com.nendo.argosy.core.notification.showSuccess
import com.nendo.argosy.data.remote.romm.RomMRepository
import com.nendo.argosy.data.remote.romm.RomMResult
import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.data.scanner.AndroidAppMetadataFetcher
import com.nendo.argosy.ui.common.GameConfirm
import com.nendo.argosy.ui.common.isAndroidApp
import com.nendo.argosy.ui.input.SoundFeedbackManager
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GameActionsDelegate @Inject constructor(
    val downloads: GameDownloadActions,
    val removal: GameRemovalActions,
    private val gameRepository: GameRepository,
    private val soundManager: SoundFeedbackManager,
    private val romMRepository: RomMRepository,
    private val androidAppMetadata: AndroidAppMetadataFetcher,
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

    suspend fun hideConfirm(gameId: Long): GameConfirm.Hide? =
        gameRepository.getById(gameId)?.let { GameConfirm.Hide(gameId, it.title) }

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
            showSuccess(R.string.common_notice_android_data_refreshed)
        } else {
            notificationManager.showError(NotificationText.Res(R.string.common_notice_app_data_failed))
        }
        return refreshed
    }

    private fun showSuccess(@StringRes text: Int) = notificationManager.showSuccess(NotificationText.Res(text))
}
