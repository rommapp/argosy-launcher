package com.nendo.argosy.data.download

import com.nendo.argosy.data.audiobook.AudiobookRepository
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfServerStore
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfSession
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Takes an Audiobookshelf server off this device with its sign-in, downloads, books and progress.
 */
class AudiobookServerRemoval @Inject constructor(
    private val servers: AudiobookshelfServerStore,
    private val session: AudiobookshelfSession,
    private val downloads: AudiobookDownloadManager,
    private val repository: AudiobookRepository
) {
    /**
     * False, with nothing removed, when a downloaded book is on storage that isn't connected.
     */
    suspend fun remove(serverId: String): Boolean = withContext(NonCancellable) {
        val account = servers.account(serverId)
        if (!downloads.removeAll(serverId)) return@withContext false
        servers.remove(serverId)
        repository.forgetServer(serverId)
        account?.let { session.endOnServer(it) }
        true
    }
}
