package com.nendo.argosy.ui.screens.home.delegates

import com.nendo.argosy.data.download.DownloadManager
import com.nendo.argosy.ui.screens.common.DownloadIndicatorSource
import com.nendo.argosy.ui.screens.common.GameActionsDelegate
import com.nendo.argosy.ui.screens.home.GameDownloadIndicator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

class HomeDownloadDelegate @Inject constructor(
    private val downloadManager: DownloadManager,
    private val gameActions: GameActionsDelegate,
    private val downloadIndicatorSource: DownloadIndicatorSource
) {
    val downloadIndicators: StateFlow<Map<Long, GameDownloadIndicator>> =
        downloadIndicatorSource.indicators

    private val completedGameIds = mutableSetOf<Long>()
    private var lastDownloadQueueTime = 0L
    private val downloadQueueDebounceMs = 300L

    fun observeDownloadState(scope: CoroutineScope, onNewlyCompleted: suspend () -> Unit) {
        scope.launch {
            downloadManager.state.collect { downloadState ->
                val newlyCompleted = downloadState.completed
                    .map { it.gameId }
                    .filter { it !in completedGameIds }

                if (newlyCompleted.isNotEmpty()) {
                    completedGameIds.addAll(newlyCompleted)
                    onNewlyCompleted()
                }
            }
        }
    }

    fun queueDownload(scope: CoroutineScope, gameId: Long) {
        val now = System.currentTimeMillis()
        if (now - lastDownloadQueueTime < downloadQueueDebounceMs) return
        lastDownloadQueueTime = now

        scope.launch { gameActions.downloads.queueDownload(gameId) }
    }

    fun installApk(scope: CoroutineScope, gameId: Long) {
        scope.launch { gameActions.downloads.installApk(gameId) }
    }

    fun resumeDownload(gameId: Long) {
        gameActions.downloads.resumeDownload(gameId)
    }

    fun pressWhileDownloading(gameId: Long, isExtracting: Boolean) =
        gameActions.downloads.pressWhileDownloading(gameId, isExtracting)

    fun deleteLocalFile(scope: CoroutineScope, gameId: Long, withSoundtrack: Boolean, onComplete: suspend () -> Unit) {
        scope.launch {
            gameActions.removal.deleteAndReport(gameId, withSoundtrack)
            onComplete()
        }
    }
}
