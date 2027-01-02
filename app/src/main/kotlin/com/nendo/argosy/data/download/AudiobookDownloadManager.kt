package com.nendo.argosy.data.download

import android.content.Context
import com.nendo.argosy.data.audiobook.AudiobookFileAccess
import com.nendo.argosy.data.audiobook.AudiobookFolder
import com.nendo.argosy.data.audiobook.AudiobookRepository
import com.nendo.argosy.data.audiobook.onDevice
import com.nendo.argosy.data.download.transfer.TransferCheckpoint
import com.nendo.argosy.data.download.transfer.TransferResult
import com.nendo.argosy.data.local.dao.AudiobookDao
import com.nendo.argosy.data.local.dao.AudiobookDownloadDao
import com.nendo.argosy.data.local.entity.AudiobookDownloadEntity
import com.nendo.argosy.data.local.entity.AudiobookDownloadRow
import com.nendo.argosy.data.local.entity.AudiobookFileEntity
import com.nendo.argosy.data.model.AudiobookDownloadState
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfHttpException
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfSignedOutException
import com.nendo.argosy.libretro.slot.GameSlots
import com.nendo.argosy.util.Logger
import com.nendo.argosy.util.SafeCoroutineScope
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.IOException
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "AudiobookDownloads"
private const val SPARE_BYTES = 200 * 1024 * 1024L
private const val SHOWN_EVERY_MS = 500L
private const val MS_PER_SECOND = 1000L
private const val HTTP_UNAUTHORIZED = 401

data class AudiobookRef(val serverId: String, val itemId: String)

/**
 * An audiobook's download as shown to the player. [isNew] is true for a book that finished since the
 * app started and hasn't been cleared from the Downloads page.
 */
data class AudiobookDownload(
    val ref: AudiobookRef,
    val title: String,
    val author: String?,
    val state: DownloadState,
    val downloadedBytes: Long,
    val totalBytes: Long,
    val bytesPerSecond: Long = 0L,
    val failure: DownloadFailureReason? = null,
    val isNew: Boolean = false
) {
    val isOnDevice: Boolean get() = state == DownloadState.COMPLETED

    val isPending: Boolean get() = !isOnDevice && state != DownloadState.FAILED

    val fraction: Float
        get() = if (totalBytes > 0) (downloadedBytes.toFloat() / totalBytes).coerceIn(0f, 1f) else 0f
}

/**
 * Downloads audiobooks one at a time, file by file, in the slots all downloads share. A download
 * that was stopped goes on from the last byte it has.
 */
@Singleton
class AudiobookDownloadManager internal constructor(
    private val queue: AudiobookDownloadDao,
    private val books: AudiobookDao,
    private val repository: AudiobookRepository,
    private val files: AudiobookFileAccess,
    private val folder: AudiobookFolder,
    private val host: AudiobookDownloadHost,
    private val connectivity: DownloadConnectivity,
    private val scope: CoroutineScope
) {
    @Inject
    constructor(
        queue: AudiobookDownloadDao,
        books: AudiobookDao,
        repository: AudiobookRepository,
        files: AudiobookFileAccess,
        folder: AudiobookFolder,
        host: AppAudiobookDownloadHost,
        @ApplicationContext context: Context
    ) : this(
        queue, books, repository, files, folder, host, AndroidDownloadConnectivity(context),
        SafeCoroutineScope(Dispatchers.IO, TAG)
    ) {
        if (!GameSlots.isSlotProcess) start()
    }

    private data class Running(val ref: AudiobookRef, val state: DownloadState, val bytes: Long, val total: Long, val speed: Long)

    private val running = MutableStateFlow<Running?>(null)
    private val fresh = MutableStateFlow(emptySet<AudiobookRef>())
    private val turns = Mutex()
    private var job: Job? = null

    val downloads: StateFlow<List<AudiobookDownload>> =
        combine(queue.observeAll(), running, fresh) { rows, live, fresh -> rows.map { it.shown(live, fresh) } }
            .stateIn(scope, SharingStarted.Eagerly, emptyList())

    /**
     * The book being downloaded now.
     */
    val active: StateFlow<AudiobookDownload?> =
        combine(downloads, running) { all, live -> all.firstOrNull { it.ref == live?.ref } }
            .stateIn(scope, SharingStarted.Eagerly, null)

    val isRunning: Boolean get() = running.value != null

    /**
     * Forgets downloads whose files were deleted outside the app, and goes on with the queue.
     */
    fun start() {
        scope.launch {
            queue.getByState(AudiobookDownloadState.DONE).forEach { done ->
                val stored = books.getFiles(done.serverId, done.itemId)
                if (stored.isEmpty() || stored.any { it.onDevice() == null }) forget(done.ref)
            }
            goOn()
        }
    }

    fun download(ref: AudiobookRef) = change(ref) {
        val known = queue.get(ref.serverId, ref.itemId)
        when (known?.state) {
            null -> queue.upsert(
                AudiobookDownloadEntity(ref.serverId, ref.itemId, AudiobookDownloadState.QUEUED, Instant.ofEpochMilli(System.currentTimeMillis()))
            )
            AudiobookDownloadState.PAUSED, AudiobookDownloadState.FAILED ->
                queue.setState(ref.serverId, ref.itemId, AudiobookDownloadState.QUEUED)
            AudiobookDownloadState.QUEUED, AudiobookDownloadState.DONE -> Unit
        }
    }

    fun pause(ref: AudiobookRef) = change(ref) {
        if (queue.get(ref.serverId, ref.itemId)?.state != AudiobookDownloadState.QUEUED) return@change
        queue.setState(ref.serverId, ref.itemId, AudiobookDownloadState.PAUSED)
        stop(ref)
    }

    /**
     * Takes a book off this device, finished or not.
     */
    fun remove(ref: AudiobookRef) = change(ref) {
        stop(ref)
        forget(ref)
    }

    /**
     * Takes a finished book off the Downloads page. The book stays on this device.
     */
    fun clear(ref: AudiobookRef) = fresh.update { it - ref }

    fun clearAll() = fresh.update { emptySet() }

    fun onDownloadSlotFreed() {
        scope.launch { goOn() }
    }

    private fun change(ref: AudiobookRef, block: suspend () -> Unit) {
        scope.launch {
            turns.withLock { block() }
            goOn()
        }
    }

    private suspend fun stop(ref: AudiobookRef) {
        if (running.value?.ref == ref) job?.cancelAndJoin()
    }

    private suspend fun forget(ref: AudiobookRef) {
        if (!folder.delete(ref.serverId, ref.itemId)) Logger.warn(TAG, "Some files of a removed book are left")
        books.clearLocalPaths(ref.serverId, ref.itemId)
        queue.delete(ref.serverId, ref.itemId)
        clear(ref)
        host.onFilesChanged()
    }

    private suspend fun goOn() = turns.withLock {
        if (running.value != null) return@withLock
        val next = queue.getByState(AudiobookDownloadState.QUEUED).firstOrNull() ?: return@withLock
        if (!host.hasFreeSlot()) return@withLock
        running.value = Running(next.ref, DownloadState.DOWNLOADING, next.downloadedBytes, next.totalBytes, 0L)
        job = scope.launch {
            host.onStarted()
            finish(next.ref, download(next))
        }.also { started ->
            started.invokeOnCompletion {
                running.value = null
                onDownloadSlotFreed()
                host.onSlotFreed()
            }
        }
    }

    private suspend fun finish(ref: AudiobookRef, failure: DownloadFailureReason?) {
        if (failure == null) {
            queue.setState(ref.serverId, ref.itemId, AudiobookDownloadState.DONE)
            fresh.update { it + ref }
        } else {
            Logger.warn(TAG, "A book did not download: ${failure.javaClass.simpleName}")
            queue.setState(ref.serverId, ref.itemId, AudiobookDownloadState.FAILED, DownloadFailureReasonCodec.encode(failure))
        }
        host.onFilesChanged()
    }

    private suspend fun download(book: AudiobookDownloadEntity): DownloadFailureReason? = withContext(Dispatchers.IO) {
        awaitNetwork()
        repository.refreshBook(book.serverId, book.itemId).onFailure { error ->
            if (books.getFiles(book.serverId, book.itemId).isEmpty() || error is AudiobookshelfHttpException) {
                return@withContext error.toFailure()
            }
        }
        val wanted = books.getFiles(book.serverId, book.itemId)
        if (wanted.isEmpty()) return@withContext DownloadFailureReason.NoDownloadEntryFound
        val home = folder.of(book.serverId, book.itemId)
        if (!home.isDirectory && !home.mkdirs()) return@withContext DownloadFailureReason.StorageAccessFailed
        val total = wanted.sumOf { it.sizeBytes ?: 0L }
        val missing = total - wanted.sumOf { file -> file.onDevice()?.length() ?: folder.partFor(file).length() }
        val free = host.freeBytes(home)
        if (free < missing + SPARE_BYTES) {
            return@withContext DownloadFailureReason.InsufficientDeploySpace(missing + SPARE_BYTES, free)
        }
        saveCover(book.ref)
        var done = 0L
        for (file in wanted) {
            val stored = file.onDevice()
            if (stored == null) fetch(file, book.ref, done, total)?.let { return@withContext it }
            done += (stored ?: folder.fileFor(file)).length()
            queue.setBytes(book.serverId, book.itemId, done, maxOf(total, done))
        }
        null
    }

    private suspend fun awaitNetwork() {
        connectivity.availability().first { isThere ->
            if (!isThere) show(DownloadState.WAITING_FOR_NETWORK)
            isThere
        }
        show(DownloadState.DOWNLOADING)
    }

    private suspend fun fetch(file: AudiobookFileEntity, ref: AudiobookRef, before: Long, total: Long): DownloadFailureReason? {
        val calls = files.downloadCalls(file) ?: return DownloadFailureReason.HttpError(HTTP_UNAUTHORIZED)
        val part = folder.partFor(file)
        val known = queue.get(ref.serverId, ref.itemId)?.takeIf { it.partIno == file.ino }
        if (known == null) part.delete()
        val meter = Meter(before, maxOf(total, before))
        val result = DownloadTransferRunner(connectivity).run(
            partFile = part,
            initialCheckpoint = TransferCheckpoint(known?.partValidator, known?.partTotalBytes),
            initialAttempt = 0,
            initialRetryAt = null,
            newCall = calls,
            persist = { queue.setPart(ref.serverId, ref.itemId, file.ino, it.validator, it.totalBytes) },
            persistRetry = { _, _ -> },
            onState = ::show,
            onProgress = { bytes, _ -> meter.onBytes(bytes, ref) },
            beforeRead = host::awaitCool,
            afterWrite = host::slowDown
        )
        if (result !is TransferResult.Verified) {
            return (result as? TransferResult.Permanent)?.reason ?: DownloadFailureReason.Unexpected(null)
        }
        val target = folder.fileFor(file)
        target.delete()
        if (!part.renameTo(target)) return DownloadFailureReason.MoveToStorageFailed
        books.setLocalPath(file.serverId, file.itemId, file.ino, target.absolutePath)
        queue.setPart(ref.serverId, ref.itemId, null, null, null)
        return null
    }

    private inner class Meter(private val before: Long, private val total: Long) {
        private var shownAt = 0L
        private var shownBytes = 0L

        suspend fun onBytes(bytes: Long, ref: AudiobookRef) {
            val now = System.currentTimeMillis()
            val elapsed = now - shownAt
            if (elapsed < SHOWN_EVERY_MS) return
            val speed = if (shownAt == 0L) 0L else (bytes - shownBytes).coerceAtLeast(0) * MS_PER_SECOND / elapsed
            shownAt = now
            shownBytes = bytes
            val whole = before + bytes
            running.update { it?.copy(state = DownloadState.DOWNLOADING, bytes = whole, total = maxOf(total, whole), speed = speed) }
            queue.setBytes(ref.serverId, ref.itemId, whole, maxOf(total, whole))
        }
    }

    private fun show(state: DownloadState) = running.update { it?.copy(state = state, speed = 0L) }

    private suspend fun saveCover(ref: AudiobookRef) {
        val target = folder.coverFor(ref.serverId, ref.itemId)
        if (target.isFile) return
        val url = repository.coverUrl(ref.serverId, ref.itemId) ?: return
        try {
            files.clientFor(ref.serverId).newCall(Request.Builder().url(url).build()).execute().use { answer ->
                val image = answer.body?.takeIf { answer.isSuccessful }?.bytes() ?: return
                if (image.isNotEmpty()) target.writeBytes(image)
            }
        } catch (e: IOException) {
            target.delete()
            Logger.info(TAG, "No cover stored: ${e.javaClass.simpleName}")
        }
    }

    private fun Throwable.toFailure(): DownloadFailureReason = when (this) {
        is AudiobookshelfHttpException -> DownloadFailureReason.HttpError(code)
        is AudiobookshelfSignedOutException -> DownloadFailureReason.HttpError(HTTP_UNAUTHORIZED)
        else -> DownloadFailureReason.Unexpected(null)
    }

    private fun AudiobookDownloadRow.shown(live: Running?, fresh: Set<AudiobookRef>): AudiobookDownload {
        val now = live?.takeIf { it.ref == download.ref }
        val state = when (download.state) {
            AudiobookDownloadState.QUEUED -> now?.state ?: DownloadState.QUEUED
            AudiobookDownloadState.PAUSED -> DownloadState.PAUSED
            AudiobookDownloadState.FAILED -> DownloadState.FAILED
            AudiobookDownloadState.DONE -> DownloadState.COMPLETED
        }
        return AudiobookDownload(
            ref = download.ref,
            title = title,
            author = author,
            state = state,
            downloadedBytes = now?.bytes ?: download.downloadedBytes,
            totalBytes = now?.total?.takeIf { it > 0 } ?: download.totalBytes,
            bytesPerSecond = now?.speed ?: 0L,
            failure = download.failure?.let(DownloadFailureReasonCodec::decode),
            isNew = download.ref in fresh
        )
    }
}

private val AudiobookDownloadEntity.ref: AudiobookRef get() = AudiobookRef(serverId, itemId)
