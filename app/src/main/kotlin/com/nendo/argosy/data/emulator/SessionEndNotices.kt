package com.nendo.argosy.data.emulator

import android.app.Application
import com.nendo.argosy.core.notification.NoticeImage
import com.nendo.argosy.core.notification.NotificationCategory
import com.nendo.argosy.core.notification.NotificationDuration
import com.nendo.argosy.core.notification.NotificationManager
import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.core.notification.NotificationType
import com.nendo.argosy.data.local.dao.GameArtDao
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.resolved
import com.nendo.argosy.data.repository.SaveSyncFailure
import com.nendo.argosy.data.sync.VersionNames
import com.nendo.argosy.domain.usecase.save.SyncSaveOnSessionEndUseCase
import com.nendo.argosy.util.Logger
import kotlinx.coroutines.CancellationException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The toasts a session end posts about its save, each keyed `sync-<gameId>` so it replaces any
 * earlier toast for that game, and each naming the version when the game has more than one. A
 * notice that fails to post is logged and never thrown, so it cannot change how the session end
 * that called it turns out.
 */
@Singleton
class SessionEndNotices @Inject constructor(
    private val application: Application,
    private val gameDao: GameDao,
    private val gameArtDao: GameArtDao,
    private val notificationManager: NotificationManager,
    private val copy: SessionEndNoticeCopy,
    private val versionNames: VersionNames
) {
    companion object {
        private const val TAG = "SessionEndNotices"
    }

    suspend fun sessionSaveSynced(
        gameId: Long,
        result: SyncSaveOnSessionEndUseCase.Result,
        variantFileId: Long? = null
    ) = guarded(gameId) {
        when (result) {
            is SyncSaveOnSessionEndUseCase.Result.Conflict -> Unit
            is SyncSaveOnSessionEndUseCase.Result.Uploaded -> {
                Logger.debug(TAG, "[SaveSync] SESSION gameId=$gameId | Sync result: UPLOADED")
                notificationManager.show(
                    title = NotificationText.Res(copy.uploaded),
                    subtitle = gameNamed(gameId, variantFileId),
                    type = NotificationType.SUCCESS,
                    images = coverFor(gameId),
                    duration = NotificationDuration.MEDIUM,
                    key = syncKey(gameId),
                    immediate = true,
                    category = NotificationCategory.SAVE
                )
            }
            is SyncSaveOnSessionEndUseCase.Result.NoChange -> {
                Logger.debug(TAG, "[SaveSync] SESSION gameId=$gameId | Sync result: NO_CHANGE")
                notificationManager.show(
                    title = NotificationText.Res(copy.unchanged),
                    subtitle = gameNamed(gameId, variantFileId),
                    type = NotificationType.INFO,
                    images = coverFor(gameId),
                    duration = NotificationDuration.SHORT,
                    key = syncKey(gameId),
                    immediate = true,
                    category = NotificationCategory.SAVE
                )
            }
            is SyncSaveOnSessionEndUseCase.Result.Queued -> {
                Logger.info(TAG, "[SaveSync] SESSION gameId=$gameId | Sync result: QUEUED")
                notificationManager.show(
                    title = NotificationText.Res(copy.queued),
                    subtitle = gameNamed(gameId, variantFileId),
                    type = NotificationType.INFO,
                    images = coverFor(gameId),
                    duration = NotificationDuration.MEDIUM,
                    key = syncKey(gameId),
                    immediate = true,
                    category = NotificationCategory.SAVE
                )
            }
            is SyncSaveOnSessionEndUseCase.Result.NoSaveFound -> {
                Logger.info(TAG, "[SaveSync] SESSION gameId=$gameId | Sync result: NO_SAVE_FOUND")
            }
            is SyncSaveOnSessionEndUseCase.Result.NotConfigured -> {
                Logger.info(TAG, "[SaveSync] SESSION gameId=$gameId | Sync result: NOT_CONFIGURED")
            }
            is SyncSaveOnSessionEndUseCase.Result.Error -> {
                Logger.error(TAG, "[SaveSync] SESSION gameId=$gameId | Sync result: ERROR | ${result.message}")
                notificationManager.show(
                    title = NotificationText.Res(copy.uploadFailed),
                    subtitle = NotificationText.Res(
                        copy.uploadFailedSubtitle,
                        listOf(nameInSentence(gameId, variantFileId), reasonOf(result))
                    ),
                    type = NotificationType.ERROR,
                    images = coverFor(gameId),
                    duration = NotificationDuration.MEDIUM,
                    key = syncKey(gameId),
                    immediate = true,
                    category = NotificationCategory.SAVE
                )
            }
        }
    }

    suspend fun sessionSaveNotKept(gameId: Long, variantFileId: Long? = null) = guarded(gameId) {
        notificationManager.show(
            title = NotificationText.Res(copy.notKept),
            subtitle = gameNamed(gameId, variantFileId),
            type = NotificationType.ERROR,
            images = coverFor(gameId),
            duration = NotificationDuration.LONG,
            key = syncKey(gameId),
            immediate = true,
            category = NotificationCategory.SAVE
        )
    }

    suspend fun orphanSaveRecovered(gameId: Long, outcome: SessionSaveOutcome, variantFileId: Long? = null) = guarded(gameId) {
        val (title, type) = when ((outcome as? SessionSaveOutcome.Synced)?.sync) {
            is SyncSaveOnSessionEndUseCase.Result.Uploaded ->
                copy.uploadedOrphan to NotificationType.SUCCESS
            is SyncSaveOnSessionEndUseCase.Result.Queued ->
                copy.queuedOrphan to NotificationType.INFO
            else -> return@guarded
        }
        notificationManager.show(
            title = NotificationText.Res(title),
            subtitle = gameNamed(gameId, variantFileId),
            type = type,
            images = coverFor(gameId),
            duration = NotificationDuration.MEDIUM,
            key = syncKey(gameId),
            immediate = true
        )
    }

    private suspend fun gameNamed(gameId: Long, variantFileId: Long?): NotificationText? {
        val title = gameDao.getById(gameId)?.title ?: return null
        val version = versionNames.nameOfSession(gameId, variantFileId) ?: return NotificationText.Raw(title)
        return NotificationText.Res(copy.gameWithVersion, listOf(title, version))
    }

    private suspend fun nameInSentence(gameId: Long, variantFileId: Long?): String {
        val title = gameDao.getById(gameId)?.title ?: return application.getString(copy.uploadFailedNameFallback)
        val version = versionNames.nameOfSession(gameId, variantFileId) ?: return title
        return application.getString(copy.gameWithVersion, title, version)
    }

    private fun reasonOf(result: SyncSaveOnSessionEndUseCase.Result.Error): String = when (result.reason) {
        SaveSyncFailure.NO_MATCHING_FILE -> application.getString(copy.reasonNotMatched)
        SaveSyncFailure.SERVER_UNREACHABLE -> application.getString(copy.reasonUnreachable)
        null -> result.message
    }

    private suspend inline fun guarded(gameId: Long, post: () -> Unit) {
        try {
            post()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.error(TAG, "[SaveSync] SESSION gameId=$gameId | Could not post the session-end notice", e)
        }
    }

    private fun syncKey(gameId: Long): String = "sync-$gameId"

    private suspend fun coverFor(gameId: Long): List<NoticeImage> =
        NoticeImage.coverOf(gameArtDao.resolved(gameId).coverPath)
}
