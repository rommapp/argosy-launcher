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
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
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
    val folder: File,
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

    private val _isMoving = MutableStateFlow(false)

    /**
     * Whether books are on their way to another folder.
     */
    val isMoving: StateFlow<Boolean> = _isMoving.asStateFlow()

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
     * Forgets downloads whose files were deleted outside the app, and goes on with the queue. A book
     * on storage that isn't connected is kept.
     */
    fun start() {
        scope.launch {
            turns.withLock {
                queue.getByState(AudiobookDownloadState.DONE).forEach { done ->
                    val stored = books.getFiles(done.serverId, done.itemId)
                    val isWhole = stored.isNotEmpty() && stored.all { it.onDevice() != null }
                    if (isWhole || !host.isConnected(folder.of(done))) return@forEach
                    val chosen = folder.bookFolder(folder.root(), done.serverId, done.itemId)
                    val hasMoved = stored.isNotEmpty() && stored.all { folder.fileIn(chosen, it).isFile }
                    if (hasMoved) record(done, chosen) else forget(done)
                }
            }
            goOn()
        }
    }

    fun download(ref: AudiobookRef) = change(ref) {
        val known = queue.get(ref.serverId, ref.itemId)
        when (known?.state) {
            null -> queue.upsert(
                AudiobookDownloadEntity(
                    serverId = ref.serverId,
                    itemId = ref.itemId,
                    state = AudiobookDownloadState.QUEUED,
                    queuedAt = Instant.ofEpochMilli(System.currentTimeMillis()),
                    folder = folder.bookFolder(folder.root(), ref.serverId, ref.itemId).absolutePath
                )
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
     * Takes a book off this device, finished or not. A book on storage that isn't connected stays.
     */
    fun remove(ref: AudiobookRef) = change(ref) {
        val book = queue.get(ref.serverId, ref.itemId) ?: return@change
        if (!host.isConnected(folder.of(book))) {
            host.onDisconnected()
            return@change
        }
        stop(ref)
        forget(book)
    }

    /**
     * Takes every book of a server off this device. False, with nothing removed, when one of them is
     * on storage that isn't connected.
     */
    suspend fun removeAll(serverId: String): Boolean {
        val isRemoved = turns.withLock {
            val owned = queue.getAll().filter { it.serverId == serverId }
            val isReachable = owned.all { host.isConnected(folder.of(it)) }
            if (isReachable) {
                owned.forEach { book ->
                    stop(book.ref)
                    forget(book)
                }
            }
            isReachable
        }
        goOn()
        return isRemoved
    }

    /**
     * Moves every book to the folder new ones go in now. A book that doesn't fit, or whose storage
     * isn't connected, stays where it is.
     */
    fun moveToChosenFolder() {
        scope.launch {
            turns.withLock {
                _isMoving.value = true
                try {
                    running.value?.let { stop(it.ref) }
                    val root = folder.root()
                    val stayed = queue.getAll().count { !moved(it, root) }
                    if (stayed > 0) host.onBooksStayed(stayed)
                } finally {
                    _isMoving.value = false
                }
            }
            host.onFilesChanged()
            goOn()
        }
    }

    private suspend fun moved(book: AudiobookDownloadEntity, root: File): Boolean {
        val from = folder.of(book)
        val to = folder.bookFolder(root, book.serverId, book.itemId)
        if (from.canonicalPath == to.canonicalPath) return true
        if (!host.isConnected(from)) return false
        if (from.exists()) {
            val size = from.walkTopDown().filter { it.isFile }.sumOf { it.length() }
            if (host.freeBytes(root) < size + SPARE_BYTES || !folder.place(from, to)) return false
        }
        record(book, to)
        folder.delete(from)
        return true
    }

    private suspend fun record(book: AudiobookDownloadEntity, home: File) {
        books.getFiles(book.serverId, book.itemId).filter { it.localPath != null }.forEach { file ->
            books.setLocalPath(file.serverId, file.itemId, file.ino, folder.fileIn(home, file).absolutePath)
        }
        queue.setFolder(book.serverId, book.itemId, home.absolutePath)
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

    private suspend fun forget(book: AudiobookDownloadEntity) {
        if (!folder.delete(folder.of(book))) Logger.warn(TAG, "Some files of a removed book are left")
        books.clearLocalPaths(book.serverId, book.itemId)
        queue.delete(book.serverId, book.itemId)
        clear(book.ref)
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
            fresh.update { it + ref }
            queue.setState(ref.serverId, ref.itemId, AudiobookDownloadState.DONE)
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
        val home = folder.of(book)
        if (!home.isDirectory && !home.mkdirs()) return@withContext DownloadFailureReason.StorageAccessFailed
        val total = wanted.sumOf { it.sizeBytes ?: 0L }
        val missing = total - wanted.sumOf { file -> file.onDevice()?.length() ?: folder.partIn(home, file).length() }
        val free = host.freeBytes(home)
        if (free < missing + SPARE_BYTES) {
            return@withContext DownloadFailureReason.InsufficientDeploySpace(missing + SPARE_BYTES, free)
        }
        saveCover(book.ref, folder.coverIn(home))
        var done = 0L
        for (file in wanted) {
            val stored = file.onDevice()
            if (stored == null) fetch(file, home, done, total)?.let { return@withContext it }
            done += (stored ?: folder.fileIn(home, file)).length()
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

    private suspend fun fetch(file: AudiobookFileEntity, home: File, before: Long, total: Long): DownloadFailureReason? {
        val calls = files.downloadCalls(file) ?: return DownloadFailureReason.HttpError(HTTP_UNAUTHORIZED)
        val ref = AudiobookRef(file.serverId, file.itemId)
        val part = folder.partIn(home, file)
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
        val target = folder.fileIn(home, file)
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

    private suspend fun saveCover(ref: AudiobookRef, target: File) {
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
        val now = live?.takeIf { it.ref == download.ref && download.state != AudiobookDownloadState.DONE }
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
            folder = folder.of(download),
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
