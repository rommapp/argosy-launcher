package com.nendo.argosy.data.download

import dagger.Lazy
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The download queues beside the one for games, which take their slots from the same number.
 */
@Singleton
class SideDownloadQueues @Inject constructor(
    private val media: Lazy<MediaDownloadManager>,
    private val audiobooks: Lazy<AudiobookDownloadManager>
) {
    val runningCount: Int
        get() = listOf(media.get().hasActiveMediaDownload(), audiobooks.get().isRunning).count { it }

    fun observeIsRunning(): Flow<Boolean> =
        combine(media.get().downloadState, audiobooks.get().active) { _, _ -> runningCount > 0 }.distinctUntilChanged()

    fun onDownloadSlotFreed() {
        media.get().onDownloadSlotFreed()
        audiobooks.get().onDownloadSlotFreed()
    }
}
