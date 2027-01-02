package com.nendo.argosy.data.remote.audiobookshelf

import com.nendo.argosy.data.remote.ssl.UserCertStore
import com.nendo.argosy.data.remote.ssl.UserCertTrustManager.withUserCertTrust
import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.JsonDataException
import com.squareup.moshi.JsonEncodingException
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

private const val CONNECT_TIMEOUT_SECONDS = 15L
private const val READ_TIMEOUT_SECONDS = 60L
private const val PROBE_TIMEOUT_SECONDS = 5L
private const val APP_NAME = "audiobookshelf"
private const val STATUS_PATH = "status"
private const val MAX_ERROR_LENGTH = 200L
private const val ITEMS_IN_PROGRESS_LIMIT = 100
private const val HTTP_NOT_FOUND = 404
private const val AUTHORIZATION = "Authorization"
private const val BEARER = "Bearer "
private val JSON = "application/json".toMediaType()

internal fun Request.Builder.signedIn(accessToken: String): Request.Builder = header(AUTHORIZATION, BEARER + accessToken)

internal val Request.accessToken: String? get() = header(AUTHORIZATION)?.removePrefix(BEARER)

@Singleton
class AudiobookshelfApiClient @Inject constructor(
    moshi: Moshi,
    private val userCertStore: UserCertStore
) {
    private val statusAdapter = moshi.adapter(AudiobookshelfStatusDto::class.java)
    private val loginAdapter = moshi.adapter(AudiobookshelfLoginDto::class.java)
    private val librariesAdapter = moshi.adapter(AudiobookshelfLibrariesDto::class.java)
    private val itemPageAdapter = moshi.adapter(AudiobookshelfItemPageDto::class.java)
    private val itemAdapter = moshi.adapter(AudiobookshelfItemDto::class.java)
    private val itemsInProgressAdapter = moshi.adapter(AudiobookshelfItemsInProgressDto::class.java)
    private val meAdapter = moshi.adapter(AudiobookshelfMeDto::class.java)
    private val progressAdapter = moshi.adapter(AudiobookshelfProgressDto::class.java)
    private val progressUpdateAdapter = moshi.adapter(AudiobookshelfProgressUpdate::class.java)
    private val sessionsAdapter = moshi.adapter(AudiobookshelfSessionsRequest::class.java)
    private val sessionResultsAdapter = moshi.adapter(AudiobookshelfSessionResultsDto::class.java)
    private val credentialsAdapter =moshi.adapter<Map<String, String>>(
        Types.newParameterizedType(Map::class.java, String::class.java, String::class.java)
    )

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .withUserCertTrust(userCertStore)
            .build()
    }

    private val probeClient: OkHttpClient by lazy { newClient { callTimeout(PROBE_TIMEOUT_SECONDS, TimeUnit.SECONDS) } }

    internal fun newClient(configure: OkHttpClient.Builder.() -> Unit): OkHttpClient =
        httpClient.newBuilder().apply(configure).build()

    internal fun browserSignInClient(cookies: CookieJar): OkHttpClient =
        httpClient.newBuilder().followRedirects(false).cookieJar(cookies).build()

    suspend fun status(serverUrl: String): Result<AudiobookshelfServer> = request {
        val url = endpoint(serverUrl, STATUS_PATH).build()
        httpClient.newCall(Request.Builder().url(url).build()).execute().use { response ->
            val status = try {
                decode(response, statusAdapter)
            } catch (_: JsonEncodingException) {
                throw NotAudiobookshelfException()
            } catch (_: JsonDataException) {
                throw NotAudiobookshelfException()
            }
            if (status.app != APP_NAME) throw NotAudiobookshelfException()
            val address = response.request.url.toString().removeSuffix(STATUS_PATH).trimEnd('/')
            status.toServer(address)
        }
    }

    /**
     * Whether Audiobookshelf answers at [serverUrl] within a few seconds.
     */
    suspend fun answersAt(serverUrl: String): Boolean = probe({ endpoint(serverUrl, STATUS_PATH) }) { response ->
        runCatching { decode(response, statusAdapter).app == APP_NAME }.getOrDefault(false)
    }

    /**
     * Whether the server at [serverUrl] has a cover for the book with [itemId].
     */
    suspend fun showsCover(serverUrl: String, itemId: String): Boolean = probe(
        { endpoint(serverUrl, "api/items").addPathSegment(itemId).addPathSegment("cover").addQueryParameter("raw", "1") }
    ) { it.isSuccessful }

    private suspend fun probe(url: () -> HttpUrl.Builder, accepts: (Response) -> Boolean): Boolean {
        val address = runCatching { url().build() }.getOrElse { return false }
        val call = probeClient.newCall(Request.Builder().url(address).build())
        return suspendCancellableCoroutine { waiting ->
            waiting.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) = waiting.resume(false)
                override fun onResponse(call: Call, response: Response) = waiting.resume(response.use(accepts))
            })
        }
    }

    suspend fun login(serverUrl: String, username: String, password: String): Result<AudiobookshelfAccount> =
        request {
            val body = credentialsAdapter.toJson(mapOf("username" to username, "password" to password))
            val call = Request.Builder()
                .url(endpoint(serverUrl, "login").build())
                .header("x-return-tokens", "true")
                .post(body.toRequestBody(JSON))
                .build()
            httpClient.newCall(call).execute().use(::accountFrom)
        }

    suspend fun refresh(serverUrl: String, refreshToken: String): Result<AudiobookshelfAccount> = request {
        httpClient.newCall(withRefreshToken(serverUrl, "auth/refresh", refreshToken)).execute().use(::accountFrom)
    }

    suspend fun logout(serverUrl: String, refreshToken: String): Result<Unit> = request {
        httpClient.newCall(withRefreshToken(serverUrl, "logout", refreshToken)).execute().use(::requireSuccess)
    }

    suspend fun libraries(serverUrl: String, accessToken: String): Result<List<AudiobookshelfLibraryDto>> = request {
        get(endpoint(serverUrl, "api/libraries").build(), accessToken, librariesAdapter)
            .libraries ?: throw IOException("The answer has no libraries")
    }

    /**
     * One page of a library, oldest book first, with [page] counted from 0.
     */
    suspend fun items(
        serverUrl: String,
        accessToken: String,
        libraryId: String,
        page: Int,
        limit: Int
    ): Result<AudiobookshelfItemPageDto> = request {
        val url = endpoint(serverUrl, "api/libraries").addPathSegment(libraryId).addPathSegment("items")
            .addQueryParameter("limit", limit.toString())
            .addQueryParameter("page", page.toString())
            .addQueryParameter("sort", "addedAt")
            .addQueryParameter("minified", "1")
            .build()
        get(url, accessToken, itemPageAdapter)
    }

    suspend fun item(serverUrl: String, accessToken: String, itemId: String): Result<AudiobookshelfItemDto> = request {
        val url = endpoint(serverUrl, "api/items").addPathSegment(itemId).addQueryParameter("expanded", "1").build()
        get(url, accessToken, itemAdapter)
    }

    suspend fun itemsInProgress(serverUrl: String, accessToken: String): Result<List<AudiobookshelfItemDto>> =
        request {
            val url = endpoint(serverUrl, "api/me/items-in-progress")
                .addQueryParameter("limit", ITEMS_IN_PROGRESS_LIMIT.toString())
                .build()
            get(url, accessToken, itemsInProgressAdapter).libraryItems.orEmpty()
        }

    /**
     * The address of a book's cover, which the server gives out without a sign-in. A new [version]
     * makes it a new address.
     */
    fun coverUrl(serverUrl: String, itemId: String, version: Long?): String? = runCatching {
        endpoint(serverUrl, "api/items").addPathSegment(itemId).addPathSegment("cover")
            .apply { if (version != null) addQueryParameter("ts", version.toString()) }
            .build().toString()
    }.getOrNull()

    fun fileUrl(serverUrl: String, itemId: String, ino: String): String? = runCatching {
        endpoint(serverUrl, "api/items").addPathSegment(itemId).addPathSegment("file").addPathSegment(ino)
            .build().toString()
    }.getOrNull()

    /**
     * Where to download a file, which a server refuses to accounts that may only stream.
     */
    fun fileDownloadUrl(serverUrl: String, itemId: String, ino: String): String? = runCatching {
        endpoint(serverUrl, "api/items").addPathSegment(itemId).addPathSegment("file").addPathSegment(ino)
            .addPathSegment("download").build().toString()
    }.getOrNull()

    suspend fun allProgress(serverUrl: String, accessToken: String): Result<List<AudiobookshelfProgressDto>> =
        request {
            get(endpoint(serverUrl, "api/me").build(), accessToken, meAdapter)
                .mediaProgress ?: throw IOException("The answer has no progress")
        }

    /**
     * The server's progress for one book, or null when it has none.
     */
    suspend fun itemProgress(
        serverUrl: String,
        accessToken: String,
        itemId: String
    ): Result<AudiobookshelfProgressDto?> = request {
        try {
            get(progressUrl(serverUrl, itemId), accessToken, progressAdapter)
        } catch (e: AudiobookshelfHttpException) {
            if (e.code == HTTP_NOT_FOUND) null else throw e
        }
    }

    suspend fun updateProgress(
        serverUrl: String,
        accessToken: String,
        itemId: String,
        update: AudiobookshelfProgressUpdate
    ): Result<Unit> = request {
        val call = Request.Builder()
            .url(progressUrl(serverUrl, itemId))
            .signedIn(accessToken)
            .patch(progressUpdateAdapter.toJson(update).toRequestBody(JSON))
            .build()
        httpClient.newCall(call).execute().use(::requireSuccess)
    }

    /**
     * Sends listening done away from the server and returns the ids of the sessions it turned down.
     */
    suspend fun sendSessions(
        serverUrl: String,
        accessToken: String,
        sessions: AudiobookshelfSessionsRequest
    ): Result<Set<String>> = request {
        val call = Request.Builder()
            .url(endpoint(serverUrl, "api/session/local-all").build())
            .signedIn(accessToken)
            .post(sessionsAdapter.toJson(sessions).toRequestBody(JSON))
            .build()
        httpClient.newCall(call).execute().use { decode(it, sessionResultsAdapter) }
            .results.orEmpty()
            .filter { it.success == false }
            .mapNotNullTo(mutableSetOf()) { it.id }
    }

    suspend fun itemCount(serverUrl: String, accessToken: String, libraryId: String): Result<Int> = request {
        val url = endpoint(serverUrl, "api/libraries").addPathSegment(libraryId).addPathSegment("items")
            .addQueryParameter("limit", "1")
            .addQueryParameter("minified", "1")
            .build()
        get(url, accessToken, itemPageAdapter).total ?: 0
    }

    internal fun accountFrom(response: Response): AudiobookshelfAccount =
        decode(response, loginAdapter).user?.toAccount() ?: throw IOException("The sign-in returned no token")

    internal fun endpoint(serverUrl: String, path: String): HttpUrl.Builder =
        serverUrl.trim().trimEnd('/').toHttpUrlOrNull()?.newBuilder()?.addPathSegments(path)
            ?: throw IOException("Invalid server address")

    internal suspend fun <T> request(block: () -> T): Result<T> =
        withContext(Dispatchers.IO) { runCatching(block) }

    private fun progressUrl(serverUrl: String, itemId: String): HttpUrl =
        endpoint(serverUrl, "api/me/progress").addPathSegment(itemId).build()

    private fun withRefreshToken(serverUrl: String, path: String, refreshToken: String): Request =
        Request.Builder()
            .url(endpoint(serverUrl, path).build())
            .header("x-refresh-token", refreshToken)
            .post(ByteArray(0).toRequestBody())
            .build()

    private fun <T : Any> get(url: HttpUrl, accessToken: String, adapter: JsonAdapter<T>): T {
        val call = Request.Builder().url(url).signedIn(accessToken).build()
        return httpClient.newCall(call).execute().use { decode(it, adapter) }
    }

    private fun <T : Any> decode(response: Response, adapter: JsonAdapter<T>): T {
        requireSuccess(response)
        return adapter.fromJson(response.body.source()) ?: throw IOException("Empty answer")
    }

    private fun requireSuccess(response: Response) {
        if (response.isSuccessful) return
        val message = response.peekBody(MAX_ERROR_LENGTH).string().takeIf { it.isNotBlank() }
        throw AudiobookshelfHttpException(response.code, message)
    }
}
