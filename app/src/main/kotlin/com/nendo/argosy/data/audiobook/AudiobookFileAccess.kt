package com.nendo.argosy.data.audiobook

import com.nendo.argosy.data.local.entity.AudiobookFileEntity
import com.nendo.argosy.data.model.AudiobookDownloadState
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfApiClient
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfServerStore
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

private const val AUTHORIZATION = "Authorization"
private const val BEARER = "Bearer "

/**
 * Where the audio files of a book are, and the connection that may read them from its server.
 */
@Singleton
class AudiobookFileAccess @Inject constructor(
    private val servers: AudiobookshelfServerStore,
    private val session: AudiobookshelfSession,
    private val api: AudiobookshelfApiClient
) {
    /**
     * One address for each file in order, on this device for a downloaded one.
     */
    suspend fun addressesOf(details: AudiobookDetails): List<String> = withContext(Dispatchers.IO) {
        val address = servers.account(details.book.serverId)?.server?.address
        details.files.sortedBy { it.fileIndex }.mapNotNull { file ->
            downloadedFile(file)?.toURI()?.toString()
                ?: address?.let { api.fileUrl(it, file.itemId, file.ino) }
        }
    }

    /**
     * Signs every request for [serverId], and renews the token once when the server refuses it.
     */
    fun clientFor(serverId: String): OkHttpClient = api.newClient {
        addInterceptor { chain ->
            val token = runBlocking { session.accessToken(serverId) }
            val request = chain.request()
            chain.proceed(
                if (token == null) request else request.newBuilder().header(AUTHORIZATION, BEARER + token).build()
            )
        }
        authenticator { _, response ->
            val refused = response.request.header(AUTHORIZATION)?.removePrefix(BEARER)
            if (refused == null || response.priorResponse != null) return@authenticator null
            val renewed = runBlocking { session.renewedAccessToken(serverId, refused) } ?: return@authenticator null
            response.request.newBuilder().header(AUTHORIZATION, BEARER + renewed).build()
        }
    }

    private fun downloadedFile(file: AudiobookFileEntity): File? =
        file.localPath.takeIf { file.downloadState == AudiobookDownloadState.DONE }?.let(::File)?.takeIf { it.isFile }
}
