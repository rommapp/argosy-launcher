package com.nendo.argosy.data.metadata

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.time.Instant
import java.time.ZoneOffset
import javax.inject.Inject
import javax.inject.Singleton

interface IgdbClient {
    suspend fun searchGames(
        credentials: IgdbCredentials,
        query: String,
        igdbPlatformId: Int?
    ): ProviderResult<List<IgdbGame>>

    suspend fun game(credentials: IgdbCredentials, igdbId: Long): ProviderResult<IgdbGame>
}

@JsonClass(generateAdapter = true)
data class IgdbNamed(@Json(name = "name") val name: String? = null)

@JsonClass(generateAdapter = true)
data class IgdbImage(@Json(name = "image_id") val imageId: String? = null)

@JsonClass(generateAdapter = true)
data class IgdbInvolvedCompany(
    @Json(name = "company") val company: IgdbNamed? = null,
    @Json(name = "developer") val developer: Boolean? = null,
    @Json(name = "publisher") val publisher: Boolean? = null
)

@JsonClass(generateAdapter = true)
data class IgdbGameResponse(
    @Json(name = "id") val id: Long,
    @Json(name = "name") val name: String? = null,
    @Json(name = "summary") val summary: String? = null,
    @Json(name = "first_release_date") val firstReleaseDate: Long? = null,
    @Json(name = "total_rating") val totalRating: Double? = null,
    @Json(name = "cover") val cover: IgdbImage? = null,
    @Json(name = "screenshots") val screenshots: List<IgdbImage>? = null,
    @Json(name = "artworks") val artworks: List<IgdbImage>? = null,
    @Json(name = "genres") val genres: List<IgdbNamed>? = null,
    @Json(name = "franchises") val franchises: List<IgdbNamed>? = null,
    @Json(name = "game_modes") val gameModes: List<IgdbNamed>? = null,
    @Json(name = "alternative_names") val alternativeNames: List<IgdbNamed>? = null,
    @Json(name = "involved_companies") val involvedCompanies: List<IgdbInvolvedCompany>? = null
)

fun IgdbGameResponse.toGame(): IgdbGame? {
    val title = name?.takeIf { it.isNotBlank() } ?: return null
    return IgdbGame(
        id = id,
        name = title,
        summary = summary?.takeIf { it.isNotBlank() },
        releaseYear = firstReleaseDate?.let { Instant.ofEpochSecond(it).atZone(ZoneOffset.UTC).year },
        rating = totalRating?.toFloat(),
        developer = involvedCompanies.orEmpty().firstOrNull { it.developer == true }?.company?.name,
        publisher = involvedCompanies.orEmpty().firstOrNull { it.publisher == true }?.company?.name,
        genres = genres.names(),
        franchises = franchises.names(),
        gameModes = gameModes.names(),
        alternativeNames = alternativeNames.names(),
        coverUrl = cover?.imageId?.let { IgdbClientImpl.imageUrl(it, IgdbClientImpl.SIZE_COVER) },
        screenshotUrls = screenshots.imageUrls(IgdbClientImpl.SIZE_WIDE),
        artworkUrls = artworks.imageUrls(IgdbClientImpl.SIZE_WIDE)
    )
}

private fun List<IgdbNamed>?.names(): List<String> = orEmpty().mapNotNull { it.name?.takeIf(String::isNotBlank) }

private fun List<IgdbImage>?.imageUrls(size: String): List<String> =
    orEmpty().mapNotNull { image -> image.imageId?.let { IgdbClientImpl.imageUrl(it, size) } }

/**
 * IGDB v4 over Apicalypse bodies, spaced to at most [REQUESTS_PER_SECOND] requests a second.
 * A refused token is refreshed once before the call reports [ProviderResult.Unauthorized].
 */
@Singleton
class IgdbClientImpl @Inject constructor(
    private val tokens: TwitchTokenSource
) : IgdbClient {
    private val adapter = Moshi.Builder().build().adapter<List<IgdbGameResponse>>(
        Types.newParameterizedType(List::class.java, IgdbGameResponse::class.java)
    )
    private val throttle = Mutex()
    private var lastRequestAtMs = 0L

    override suspend fun searchGames(
        credentials: IgdbCredentials,
        query: String,
        igdbPlatformId: Int?
    ): ProviderResult<List<IgdbGame>> {
        val term = query.trim()
        if (term.isEmpty()) return ProviderResult.NotFound
        val platformFilter = igdbPlatformId?.let { " where platforms = ($it);" }.orEmpty()
        val body = "search \"${escape(term)}\"; $GAME_FIELDS$platformFilter limit $SEARCH_LIMIT;"
        return when (val result = post(credentials, body)) {
            is ProviderResult.Found -> result.value.mapNotNull { it.toGame() }
                .takeIf { it.isNotEmpty() }
                ?.let { ProviderResult.Found(it) }
                ?: ProviderResult.NotFound
            ProviderResult.NotFound -> ProviderResult.NotFound
            ProviderResult.Unauthorized -> ProviderResult.Unauthorized
            ProviderResult.NetworkError -> ProviderResult.NetworkError
        }
    }

    override suspend fun game(credentials: IgdbCredentials, igdbId: Long): ProviderResult<IgdbGame> {
        return when (val result = post(credentials, "$GAME_FIELDS where id = $igdbId;")) {
            is ProviderResult.Found -> result.value.firstNotNullOfOrNull { it.toGame() }
                ?.let { ProviderResult.Found(it) }
                ?: ProviderResult.NotFound
            ProviderResult.NotFound -> ProviderResult.NotFound
            ProviderResult.Unauthorized -> ProviderResult.Unauthorized
            ProviderResult.NetworkError -> ProviderResult.NetworkError
        }
    }

    private suspend fun post(credentials: IgdbCredentials, body: String): ProviderResult<List<IgdbGameResponse>> {
        repeat(AUTH_ATTEMPTS) { attempt ->
            val token = when (val result = tokens.token(credentials, forceRefresh = attempt > 0)) {
                is TwitchTokenResult.Token -> result.accessToken
                TwitchTokenResult.Rejected -> return ProviderResult.Unauthorized
                TwitchTokenResult.NetworkError -> return ProviderResult.NetworkError
            }
            val request = Request.Builder()
                .url(GAMES_URL)
                .header("Client-ID", credentials.clientId)
                .header("Authorization", "Bearer $token")
                .post(body.toRequestBody(TEXT))
                .build()
            val reply = throttled { MetadataHttp.execute(request) } ?: return ProviderResult.NetworkError
            when (reply.code) {
                in HTTP_SUCCESS -> return runCatching { adapter.fromJson(reply.body) }.getOrNull()
                    ?.let { ProviderResult.Found(it) }
                    ?: ProviderResult.NotFound
                HTTP_UNAUTHORIZED, HTTP_FORBIDDEN -> tokens.invalidate(credentials)
                else -> return ProviderResult.NetworkError
            }
        }
        return ProviderResult.Unauthorized
    }

    private suspend fun <T> throttled(block: suspend () -> T): T = throttle.withLock {
        val wait = lastRequestAtMs + MIN_SPACING_MS - System.currentTimeMillis()
        if (wait > 0) delay(wait)
        lastRequestAtMs = System.currentTimeMillis()
        block()
    }

    companion object {
        const val GAMES_URL = "https://api.igdb.com/v4/games"
        const val REQUESTS_PER_SECOND = 4
        const val SIZE_COVER = "t_cover_big"
        const val SIZE_WIDE = "t_1080p"
        private const val MIN_SPACING_MS = 1000L / REQUESTS_PER_SECOND
        private const val SEARCH_LIMIT = 20
        private const val AUTH_ATTEMPTS = 2
        private const val HTTP_UNAUTHORIZED = 401
        private const val HTTP_FORBIDDEN = 403
        private val HTTP_SUCCESS = 200..299
        private val TEXT = "text/plain".toMediaType()
        private const val GAME_FIELDS = "fields name,summary,first_release_date,total_rating,cover.image_id," +
            "screenshots.image_id,artworks.image_id,genres.name,franchises.name,game_modes.name," +
            "alternative_names.name,involved_companies.developer,involved_companies.publisher," +
            "involved_companies.company.name;"

        fun imageUrl(imageId: String, size: String): String =
            "https://images.igdb.com/igdb/image/upload/$size/$imageId.jpg"

        fun escape(term: String): String = term.replace("\\", "\\\\").replace("\"", "\\\"")
    }
}
