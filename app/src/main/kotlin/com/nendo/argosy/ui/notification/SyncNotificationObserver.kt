package com.nendo.argosy.core.notification

import android.content.Context
import com.nendo.argosy.R
import com.nendo.argosy.data.emulator.PlaySessionTracker
import com.nendo.argosy.data.repository.SaveSyncRepository
import com.nendo.argosy.data.sync.SyncDirection
import com.nendo.argosy.data.sync.SyncOperation
import com.nendo.argosy.data.sync.SyncQueueState
import com.nendo.argosy.data.sync.SyncStatus
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

private val SUCCESS_COOLDOWN: Duration = Duration.ofHours(1)
private const val BATCH_WINDOW_MS = 3_000L

@Singleton
class SyncNotificationObserver @Inject constructor(
    @ApplicationContext private val context: Context,
    private val saveSyncRepository: SaveSyncRepository,
    private val notificationManager: NotificationManager,
    private val playSessionTracker: PlaySessionTracker
) {
    private var previousState: SyncQueueState? = null
    private var isInitialLoad = true

    private val lastSuccessAt = mutableMapOf<Long, Instant>()

    private var observerScope: CoroutineScope? = null
    private val pendingSuccesses = mutableListOf<SyncOperation>()
    private var batchFlushJob: Job? = null

    fun observe(scope: CoroutineScope) {
        observerScope = scope
        scope.launch {
            saveSyncRepository.syncQueueState
                .map { it.toNotificationState() }
                .distinctUntilChanged()
                .collect {
                    val previous = previousState
                    val current = saveSyncRepository.syncQueueState.value
                    previousState = current

                    if (previous == null) {
                        isInitialLoad = true
                        return@collect
                    }

                    detectStateChanges(previous, current)
                    isInitialLoad = false
                }
        }
    }

    private fun detectStateChanges(previous: SyncQueueState, current: SyncQueueState) {
        val previousGameIds = previous.operations.map { it.gameId }.toSet()
        val currentGameIds = current.operations.map { it.gameId }.toSet()

        for (gameId in currentGameIds) {
            val prevOp = previous.operations.find { it.gameId == gameId }
            val currOp = current.operations.find { it.gameId == gameId }

            if (prevOp?.status != currOp?.status && currOp != null) {
                handleStatusTransition(currOp)
            }
        }

        for (gameId in previousGameIds - currentGameIds) {
            notificationManager.dismissByKey("sync-$gameId")
        }
    }

    private fun handleStatusTransition(operation: SyncOperation) {
        when (operation.status) {
            SyncStatus.PENDING, SyncStatus.IN_PROGRESS, SyncStatus.CONFLICT_PENDING -> return
            SyncStatus.COMPLETED -> {
                if (isInitialLoad) return
                val now = Instant.now()
                val last = lastSuccessAt[operation.gameId]
                if (last != null && Duration.between(last, now) < SUCCESS_COOLDOWN) return
                lastSuccessAt[operation.gameId] = now
                enqueueSuccess(operation)
            }
            SyncStatus.FAILED -> showFailureNotification(operation)
        }
    }

    private fun enqueueSuccess(operation: SyncOperation) {
        val scope = observerScope ?: return
        pendingSuccesses.removeAll { it.gameId == operation.gameId }
        pendingSuccesses.add(operation)
        batchFlushJob?.cancel()
        batchFlushJob = scope.launch {
            delay(BATCH_WINDOW_MS)
            flushPendingSuccesses()
        }
    }

    private fun flushPendingSuccesses() {
        val batch = pendingSuccesses.toList()
        pendingSuccesses.clear()
        batchFlushJob = null
        if (batch.isEmpty()) return

        if (batch.size == 1) {
            val op = batch.first()
            val subtitle = op.channelName?.let {
                NotificationText.Res(R.string.ui_sync_notice_game_with_slot, listOf(op.gameName, it))
            } ?: NotificationText.Raw(op.gameName)
            notificationManager.show(
                title = NotificationText.Res(R.string.ui_sync_notice_success_title),
                subtitle = subtitle,
                type = NotificationType.SUCCESS,
                images = NoticeImage.coverOf(op.coverPath),
                duration = NotificationDuration.SHORT,
                key = "sync-${op.gameId}",
                immediate = true,
                category = categoryFor(op.gameId)
            )
            return
        }

        val newestFirst = batch.asReversed()
        notificationManager.show(
            title = NotificationText.Plural(
                R.plurals.ui_sync_notice_batch_title,
                batch.size,
                listOf(batch.size)
            ),
            subtitle = syncBatchNames(newestFirst.map { it.gameName }),
            type = NotificationType.SUCCESS,
            images = newestFirst.flatMap { NoticeImage.coverOf(it.coverPath) },
            duration = NotificationDuration.SHORT,
            key = "sync-batch",
            immediate = true
        )
    }

    private fun showFailureNotification(operation: SyncOperation) {
        val title = when (operation.direction) {
            SyncDirection.UPLOAD -> NotificationText.Res(R.string.ui_sync_notice_upload_failed_title)
            SyncDirection.DOWNLOAD ->
                NotificationText.Res(R.string.ui_sync_notice_download_failed_title)
        }
        val gameLine = operation.channelName?.let {
            context.getString(
                R.string.ui_sync_notice_failed_game_with_slot,
                operation.gameName,
                it
            )
        } ?: operation.gameName
        val subtitle = operation.error?.let {
            NotificationText.Res(R.string.ui_sync_notice_failed_subtitle, listOf(gameLine, it))
        } ?: NotificationText.Raw(gameLine)
        notificationManager.show(
            title = title,
            subtitle = subtitle,
            type = NotificationType.ERROR,
            images = NoticeImage.coverOf(operation.coverPath),
            duration = NotificationDuration.MEDIUM,
            key = "sync-${operation.gameId}",
            immediate = true,
            category = categoryFor(operation.gameId)
        )
    }

    private fun categoryFor(gameId: Long): NotificationCategory =
        if (playSessionTracker.activeSession.value?.gameId == gameId) {
            NotificationCategory.SAVE
        } else {
            NotificationCategory.GENERAL
        }

    private fun SyncQueueState.toNotificationState(): List<Pair<Long, SyncStatus>> {
        return operations.map { it.gameId to it.status }
    }
}

internal fun syncBatchNames(names: List<String>): NotificationText? =
    truncatedNames(names, R.string.ui_sync_notice_batch_names_two, R.string.ui_sync_notice_batch_names_more)
