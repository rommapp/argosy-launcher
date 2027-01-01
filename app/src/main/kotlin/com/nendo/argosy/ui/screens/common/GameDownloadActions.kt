package com.nendo.argosy.ui.screens.common

import com.nendo.argosy.R
import com.nendo.argosy.core.notification.NotificationManager
import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.core.notification.showError
import com.nendo.argosy.core.notification.showSuccess
import com.nendo.argosy.data.download.DownloadManager
import com.nendo.argosy.data.update.ApkInstallManager
import com.nendo.argosy.domain.usecase.download.DownloadGameUseCase
import com.nendo.argosy.domain.usecase.download.DownloadResult
import com.nendo.argosy.ui.common.toNotificationText
import com.nendo.argosy.ui.theme.PixelLook
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GameDownloadActions @Inject constructor(
    private val downloadGameUseCase: DownloadGameUseCase,
    private val downloadManager: DownloadManager,
    private val apkInstallManager: ApkInstallManager,
    private val notificationManager: NotificationManager
) {
    /**
     * Queues the game's download and reports anything the player would not see from the download
     * itself. A screen that can offer a retry passes [onExtractionFailed] and shows its own prompt
     * in place of the notice. [format] is the one picked for this download, if any.
     */
    suspend fun queueDownload(
        gameId: Long,
        format: String? = null,
        onExtractionFailed: ((DownloadResult.ExtractionFailed) -> Unit)? = null
    ) {
        when (val result = downloadGameUseCase(gameId, format = format)) {
            is DownloadResult.Queued -> Unit
            is DownloadResult.AlreadyDownloaded ->
                notificationManager.showSuccess(NotificationText.Res(R.string.common_notice_already_downloaded))
            is DownloadResult.MultiDiscQueued -> notificationManager.showSuccess(
                NotificationText.Plural(
                    R.plurals.common_notice_discs_queued,
                    result.discCount,
                    listOf(result.discCount)
                )
            )
            is DownloadResult.Error -> notificationManager.showError(result.reason.toNotificationText())
            is DownloadResult.ExtractionFailed -> onExtractionFailed?.invoke(result)
                ?: notificationManager.showError(NotificationText.Res(R.string.common_notice_extraction_failed))
        }
    }

    suspend fun installApk(gameId: Long) {
        if (!apkInstallManager.installApkForGame(gameId)) {
            notificationManager.showError(NotificationText.Res(R.string.common_notice_apk_install_failed))
        }
    }

    fun resumeDownload(gameId: Long) = downloadManager.resumeDownload(gameId)

    /**
     * What a press on a game that is downloading does: it pauses in the 16-bit look, and nothing
     * happens in the normal one or once the files are being unpacked.
     */
    fun pressWhileDownloading(gameId: Long, isExtracting: Boolean) {
        if (!PixelLook.isOn || isExtracting) return
        val downloads = downloadManager.state.value
        (downloads.activeDownloads + downloads.queue).firstOrNull { it.gameId == gameId }
            ?.let { downloadManager.pauseDownload(it.rommId) }
    }

    suspend fun repairMissingDiscs(gameId: Long): DownloadResult = downloadGameUseCase.repairMissingDiscs(gameId)

    suspend fun retryExtraction(gameId: Long): DownloadResult = downloadGameUseCase.retryExtraction(gameId)

    suspend fun redownload(gameId: Long): DownloadResult = downloadGameUseCase.redownload(gameId)
}
