package com.nendo.argosy.data.metadata

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.FormBody
import okhttp3.Request
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

sealed interface TwitchTokenResult {
    data class Token(val accessToken: String) : TwitchTokenResult
    data object Rejected : TwitchTokenResult
    data object NetworkError : TwitchTokenResult
}

@JsonClass(generateAdapter = true)
data class TwitchTokenResponse(
    @Json(name = "access_token") val accessToken: String? = null,
    @Json(name = "expires_in") val expiresInSeconds: Long? = null
)

/**
 * Twitch client-credentials app tokens, one cached per credential pair until shortly before
 * it expires.
 */
@Singleton
class TwitchTokenSource internal constructor(
    private val clock: () -> Instant
) {
    @Inject constructor() : this({ Instant.now() })

    private data class Cached(val credentials: IgdbCredentials, val token: String, val expiresAt: Instant)

    private val adapter = Moshi.Builder().build().adapter(TwitchTokenResponse::class.java)
    private val lock = Mutex()
    private var cached: Cached? = null

    suspend fun token(credentials: IgdbCredentials, forceRefresh: Boolean = false): TwitchTokenResult = lock.withLock {
        val current = cached
        if (!forceRefresh && current != null && current.credentials == credentials && clock().isBefore(current.expiresAt)) {
            return@withLock TwitchTokenResult.Token(current.token)
        }
        val request = Request.Builder()
            .url(TOKEN_URL)
            .post(
                FormBody.Builder()
                    .add("client_id", credentials.clientId)
                    .add("client_secret", credentials.secret)
                    .add("grant_type", "client_credentials")
                    .build()
            )
            .build()
        val reply = MetadataHttp.execute(request) ?: return@withLock TwitchTokenResult.NetworkError
        when (reply.code) {
            in HTTP_SUCCESS -> {
                val parsed = runCatching { adapter.fromJson(reply.body) }.getOrNull()
                val token = parsed?.accessToken?.takeIf { it.isNotBlank() }
                    ?: return@withLock TwitchTokenResult.NetworkError
                val lifetime = (parsed.expiresInSeconds ?: 0L) - EXPIRY_MARGIN_SECONDS
                cached = Cached(credentials, token, clock().plusSeconds(lifetime.coerceAtLeast(0L)))
                TwitchTokenResult.Token(token)
            }
            HTTP_TOO_MANY_REQUESTS -> TwitchTokenResult.NetworkError
            in HTTP_CLIENT_ERROR -> {
                if (cached?.credentials == credentials) cached = null
                TwitchTokenResult.Rejected
            }
            else -> TwitchTokenResult.NetworkError
        }
    }

    suspend fun invalidate(credentials: IgdbCredentials) {
        lock.withLock {
            if (cached?.credentials == credentials) cached = null
        }
    }

    companion object {
        const val TOKEN_URL = "https://id.twitch.tv/oauth2/token"
        private const val EXPIRY_MARGIN_SECONDS = 300L
        private const val HTTP_TOO_MANY_REQUESTS = 429
        private val HTTP_SUCCESS = 200..299
        private val HTTP_CLIENT_ERROR = 400..499
    }
}
