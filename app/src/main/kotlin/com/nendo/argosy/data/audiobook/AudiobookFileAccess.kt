package com.nendo.argosy.data.audiobook

import com.nendo.argosy.data.local.entity.AudiobookFileEntity
import com.nendo.argosy.data.local.entity.AudiobookServerEntity
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfApiClient
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfOutOfReachException
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfRoutes
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfServerStore
import com.nendo.argosy.data.remote.audiobookshelf.AudiobookshelfSession
import com.nendo.argosy.data.remote.audiobookshelf.accessToken
import com.nendo.argosy.data.remote.audiobookshelf.addresses
import com.nendo.argosy.data.remote.audiobookshelf.signedIn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody
import retrofit2.Call
import retrofit2.Retrofit
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Headers
import retrofit2.http.Streaming
import retrofit2.http.Url
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

private const val UNUSED_BASE_URL = "http://localhost/"

private interface AudiobookFileApi {
    @Streaming
    @Headers("Accept-Encoding: identity")
    @GET
    fun file(
        @Url url: String,
        @Header("Range") range: String?,
        @Header("If-Range") ifRange: String?
    ): Call<ResponseBody>
}

/**
 * Where the audio files of a book are, and the connection that may read them from its server.
 */
@Singleton
class AudiobookFileAccess @Inject constructor(
    private val servers: AudiobookshelfServerStore,
    private val session: AudiobookshelfSession,
    private val api: AudiobookshelfApiClient,
    private val routes: AudiobookshelfRoutes
) {
    /**
     * One address for each file in order, on this device for a downloaded one.
     */
    suspend fun addressesOf(details: AudiobookDetails): List<String> = withContext(Dispatchers.IO) {
        val address = servers.account(details.book.serverId)?.server?.address
        details.files.sortedBy { it.fileIndex }.mapNotNull { file ->
            file.onDevice()?.toURI()?.toString()
                ?: address?.let { api.fileUrl(it, file.itemId, file.ino) }
        }
    }

    /**
     * Makes calls that download [file], each from a given range on. Null without a server to ask.
     */
    suspend fun downloadCalls(file: AudiobookFileEntity): ((range: String?, ifRange: String?) -> Call<ResponseBody>)? {
        val address = servers.account(file.serverId)?.takeIf { it.isSignedIn }?.server?.address ?: return null
        val url = api.fileDownloadUrl(address, file.itemId, file.ino) ?: return null
        val files = Retrofit.Builder().baseUrl(UNUSED_BASE_URL).client(clientFor(file.serverId)).build()
            .create(AudiobookFileApi::class.java)
        return { range, ifRange -> files.file(url, range, ifRange) }
    }

    /**
     * Signs every request for [serverId] and sends it to the address the server is reached at. Renews
     * the token once when the server refuses it.
     */
    fun clientFor(serverId: String): OkHttpClient = api.newClient {
        addInterceptor { chain -> proceedWhereReached(chain, serverId) }
        addInterceptor { chain ->
            val token = runBlocking { session.accessToken(serverId) }
            val request = chain.request()
            chain.proceed(if (token == null) request else request.newBuilder().signedIn(token).build())
        }
        authenticator { _, response ->
            val refused = response.request.accessToken
            if (refused == null || response.priorResponse != null) return@authenticator null
            val renewed = runBlocking { session.renewedAccessToken(serverId, refused) } ?: return@authenticator null
            response.request.newBuilder().signedIn(renewed).build()
        }
    }

    private fun proceedWhereReached(chain: Interceptor.Chain, serverId: String): Response {
        val server = runBlocking { servers.account(serverId)?.server }
        if (server?.secondAddress == null) return chain.proceed(chain.request())
        val address = runBlocking { routes.addressOf(server) } ?: throw AudiobookshelfOutOfReachException()
        return try {
            chain.proceed(chain.request().movedTo(server, address))
        } catch (e: IOException) {
            val other = runBlocking { routes.otherThan(server, address) } ?: throw e
            chain.proceed(chain.request().movedTo(server, other))
        }
    }

    private fun Request.movedTo(server: AudiobookServerEntity, address: String): Request =
        server.addresses.moved(url.toString(), address)?.let { newBuilder().url(it).build() } ?: this
}

internal fun AudiobookFileEntity.onDevice(): File? = localPath?.let(::File)?.takeIf { it.isFile }
