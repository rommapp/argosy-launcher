package com.nendo.argosy.ui.screens.downloads

import com.nendo.argosy.R
import com.nendo.argosy.data.audiobook.AudiobookRepository
import com.nendo.argosy.data.download.AudiobookDownload
import com.nendo.argosy.data.download.AudiobookDownloadManager
import com.nendo.argosy.data.download.AudiobookRef
import com.nendo.argosy.data.download.DownloadFailureReason
import com.nendo.argosy.data.download.DownloadProgress
import com.nendo.argosy.data.download.DownloadQueueState
import com.nendo.argosy.data.download.DownloadState
import com.nendo.argosy.data.download.MediaDownloadManager
import com.nendo.argosy.data.download.MediaDownloadProgress
import com.nendo.argosy.data.download.MediaDownloadState
import com.nendo.argosy.data.download.QueuedMediaDownload
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import javax.inject.Inject

private const val MEDIA_SLUG = "media"
private const val AUDIOBOOK_SLUG = "audiobook"
private const val MEDIA_ROW_ID_BASE = -1_000_000_000_000L
private const val AUDIOBOOK_ROW_ID_BASE = -2_000_000_000_000L

/**
 * The name of what this row downloads when that is no game, and null for a game.
 */
val DownloadProgress.sideKindRes: Int?
    get() = when (platformSlug) {
        MEDIA_SLUG -> R.string.downloads_kind_video
        AUDIOBOOK_SLUG -> R.string.downloads_kind_audiobook
        else -> null
    }

val DownloadProgress.isSideDownload: Boolean get() = sideKindRes != null

/**
 * These downloads with [rows] among them, each where a game's download in the same state would be.
 */
fun DownloadQueueState.with(rows: List<DownloadProgress>): DownloadQueueState {
    val (ended, going) = rows.partition { it.state == DownloadState.COMPLETED || it.state == DownloadState.FAILED }
    val (waiting, running) = going.partition { it.state == DownloadState.QUEUED || it.state == DownloadState.PAUSED }
    return copy(
        activeDownloads = activeDownloads + running,
        queue = queue + waiting,
        completed = completed + ended
    )
}

/**
 * The Downloads page's rows for films, episodes and audiobooks, and what their buttons do. Each row
 * has a number of its own below zero, where no game's download is.
 */
class SideDownloadRows @Inject constructor(
    private val media: MediaDownloadManager,
    private val audiobooks: AudiobookDownloadManager,
    private val library: AudiobookRepository
) {
    private var mediaItems: Map<Long, String> = emptyMap()
    private var books: Map<Long, AudiobookRef> = emptyMap()
    private val covers = HashMap<AudiobookRef, String?>()

    val rows: Flow<List<DownloadProgress>> = combine(mediaRows(), bookRows()) { media, books -> media + books }

    fun toggle(row: DownloadProgress) {
        mediaItems[row.id]?.let { itemId ->
            when (row.state) {
                DownloadState.DOWNLOADING -> media.pauseActiveDownload()
                DownloadState.PAUSED, DownloadState.FAILED -> media.resumeDownload(itemId)
                else -> Unit
            }
        }
        books[row.id]?.let { ref ->
            when (row.state) {
                DownloadState.PAUSED, DownloadState.FAILED -> audiobooks.download(ref)
                else -> audiobooks.pause(ref)
            }
        }
    }

    fun cancel(rowId: Long) {
        mediaItems[rowId]?.let(media::cancelDownload)
        books[rowId]?.let(audiobooks::remove)
    }

    /**
     * Takes a row off the page. A download that failed goes with what it had fetched, and a finished
     * one stays on the device.
     */
    fun dismiss(row: DownloadProgress) {
        mediaItems[row.id]?.let(media::removeFromCompleted)
        books[row.id]?.let { ref ->
            if (row.state == DownloadState.COMPLETED) audiobooks.clear(ref) else audiobooks.remove(ref)
        }
    }

    fun clearFinished() {
        media.clearCompletedDownloads()
        audiobooks.clearAll()
    }

    private fun bookRows(): Flow<List<DownloadProgress>> = audiobooks.downloads.map { all ->
        val shown = all.filter { !it.isOnDevice || it.isNew }
        books = shown.associate { bookRowId(it.ref) to it.ref }
        shown.map { it.toRow(coverOf(it.ref)) }
    }

    private suspend fun coverOf(ref: AudiobookRef): String? =
        covers[ref] ?: library.coverUrl(ref.serverId, ref.itemId).also { covers[ref] = it }

    private fun mediaRows(): Flow<List<DownloadProgress>> = combine(
        media.activeDownload,
        media.downloadState,
        media.downloadQueue,
        media.completedDownloads
    ) { active, state, queue, completed ->
        val isStale = state is MediaDownloadState.Completed || state is MediaDownloadState.Idle
        val current = active?.takeUnless { isStale }
        val shown = listOfNotNull(current?.let { it.itemId to it.toRow() }) +
            queue.filter { it.itemId != active?.itemId }.map { it.itemId to it.toRow() } +
            completed.filter { it.itemId != current?.itemId }.map { it.itemId to it.toRow() }
        mediaItems = shown.associate { (itemId, row) -> row.id to itemId }
        shown.map { it.second }
    }
}

private fun mediaRowId(itemId: String): Long = MEDIA_ROW_ID_BASE - itemId.rowNumber()

private fun bookRowId(ref: AudiobookRef): Long = AUDIOBOOK_ROW_ID_BASE - "${ref.serverId}/${ref.itemId}".rowNumber()

private fun String.rowNumber(): Long = hashCode().toLong() and Int.MAX_VALUE.toLong()

private fun sideRow(id: Long, slug: String, title: String, coverUrl: String?, state: DownloadState, status: String?) =
    DownloadProgress(
        id = id,
        gameId = 0L,
        rommId = 0L,
        platformSlug = slug,
        gameTitle = title,
        fileName = "",
        totalBytes = 0L,
        bytesDownloaded = 0L,
        state = state,
        coverPath = coverUrl,
        statusMessage = status
    )

private fun AudiobookDownload.toRow(coverUrl: String?): DownloadProgress =
    sideRow(bookRowId(ref), AUDIOBOOK_SLUG, title, coverUrl, state, status = null).copy(
        totalBytes = totalBytes,
        bytesDownloaded = downloadedBytes,
        bytesPerSecond = bytesPerSecond,
        errorReason = failure
    )

private fun MediaDownloadProgress.toRow(): DownloadProgress {
    val (mappedState, status) = when (val current = state) {
        is MediaDownloadState.Preparing -> DownloadState.QUEUED to current.detail
        is MediaDownloadState.Downloading -> DownloadState.DOWNLOADING to quality.displayName
        is MediaDownloadState.Paused -> DownloadState.PAUSED to current.reason
        is MediaDownloadState.Completed -> DownloadState.COMPLETED to quality.displayName
        is MediaDownloadState.Failed -> DownloadState.FAILED to null
        MediaDownloadState.Idle -> DownloadState.QUEUED to null
    }
    return sideRow(mediaRowId(itemId), MEDIA_SLUG, displayTitle, posterUrl, mappedState, status).copy(
        totalBytes = totalBytes,
        bytesDownloaded = bytesDownloaded,
        bytesPerSecond = bytesPerSecond,
        errorReason = (state as? MediaDownloadState.Failed)?.let { DownloadFailureReason.LegacyRaw(it.error) }
    )
}

private fun QueuedMediaDownload.toRow(): DownloadProgress = sideRow(
    id = mediaRowId(itemId),
    slug = MEDIA_SLUG,
    title = if (seriesName.isNullOrBlank()) itemName else "$seriesName - $itemName",
    coverUrl = posterUrl,
    state = DownloadState.QUEUED,
    status = quality.displayName
)
