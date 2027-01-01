package com.nendo.argosy.data.remote.audiobookshelf

import com.nendo.argosy.data.remote.ssl.UserCertStore
import com.nendo.argosy.data.remote.ssl.UserCertTrustManager.withUserCertTrust
import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.JsonDataException
import com.squareup.moshi.JsonEncodingException
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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

private const val CONNECT_TIMEOUT_SECONDS = 15L
private const val READ_TIMEOUT_SECONDS = 60L
private const val APP_NAME = "audiobookshelf"
private const val STATUS_PATH = "status"
private const val MAX_ERROR_LENGTH = 200L
private val JSON = "application/json".toMediaType()

@Singleton
class AudiobookshelfApiClient @Inject constructor(
    moshi: Moshi,
    private val userCertStore: UserCertStore
) {
    private val statusAdapter = moshi.adapter(AudiobookshelfStatusDto::class.java)
    private val loginAdapter = moshi.adapter(AudiobookshelfLoginDto::class.java)
    private val librariesAdapter = moshi.adapter(AudiobookshelfLibrariesDto::class.java)
    private val itemPageAdapter = moshi.adapter(AudiobookshelfItemPageDto::class.java)
    private val credentialsAdapter = moshi.adapter<Map<String, String>>(
        Types.newParameterizedType(Map::class.java, String::class.java, String::class.java)
    )

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .withUserCertTrust(userCertStore)
            .build()
    }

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

    suspend fun libraryIds(serverUrl: String, accessToken: String): Result<List<String>> = request {
        get(endpoint(serverUrl, "api/libraries").build(), accessToken, librariesAdapter)
            .libraries.orEmpty().map { it.id }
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

    private fun withRefreshToken(serverUrl: String, path: String, refreshToken: String): Request =
        Request.Builder()
            .url(endpoint(serverUrl, path).build())
            .header("x-refresh-token", refreshToken)
            .post(ByteArray(0).toRequestBody())
            .build()

    private fun <T : Any> get(url: HttpUrl, accessToken: String, adapter: JsonAdapter<T>): T {
        val call = Request.Builder().url(url).header("Authorization", "Bearer $accessToken").build()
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
