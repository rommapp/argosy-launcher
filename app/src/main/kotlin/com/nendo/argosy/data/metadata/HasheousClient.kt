package com.nendo.argosy.data.metadata

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import javax.inject.Inject
import javax.inject.Singleton

interface HasheousClient {
    suspend fun lookup(hashes: RomHashes): ProviderResult<HasheousMatch>
}

@JsonClass(generateAdapter = true)
data class HasheousLookupRequest(
    @Json(name = "crc") val crc: String?,
    @Json(name = "md5") val md5: String?,
    @Json(name = "sha1") val sha1: String?
)

@JsonClass(generateAdapter = true)
data class HasheousLookupResponse(
    @Json(name = "id") val id: Long? = null,
    @Json(name = "name") val name: String? = null,
    @Json(name = "signature") val signature: HasheousSignature? = null,
    @Json(name = "metadata") val metadata: List<HasheousMetadataItem>? = null
)

@JsonClass(generateAdapter = true)
data class HasheousSignature(
    @Json(name = "game") val game: HasheousSignatureGame? = null
)

@JsonClass(generateAdapter = true)
data class HasheousSignatureGame(
    @Json(name = "name") val name: String? = null
)

@JsonClass(generateAdapter = true)
data class HasheousMetadataItem(
    @Json(name = "source") val source: String? = null,
    @Json(name = "id") val id: String? = null
)

/**
 * The match a Hasheous lookup answer names: the provider ids its metadata items carry under
 * the `IGDB` and `RetroAchievements` sources, and the DAT signature's game name.
 */
fun HasheousLookupResponse.toMatch(): HasheousMatch = HasheousMatch(
    hasheousId = id,
    name = name?.takeIf { it.isNotBlank() },
    signatureName = signature?.game?.name?.takeIf { it.isNotBlank() },
    igdbId = metadataId(HasheousClientImpl.SOURCE_IGDB),
    raId = metadataId(HasheousClientImpl.SOURCE_RETROACHIEVEMENTS)
)

private fun HasheousLookupResponse.metadataId(source: String): Long? =
    metadata.orEmpty().firstNotNullOfOrNull { item ->
        item.id?.trim()?.toLongOrNull()?.takeIf { item.source == source && it > 0 }
    }

@Singleton
class HasheousClientImpl @Inject constructor() : HasheousClient {
    private val moshi = Moshi.Builder().build()
    private val requestAdapter = moshi.adapter(HasheousLookupRequest::class.java)
    private val responseAdapter = moshi.adapter(HasheousLookupResponse::class.java)

    override suspend fun lookup(hashes: RomHashes): ProviderResult<HasheousMatch> {
        if (hashes.isEmpty) return ProviderResult.NotFound
        val body = requestAdapter.toJson(
            HasheousLookupRequest(hashes.crc?.lowercase(), hashes.md5?.lowercase(), hashes.sha1?.lowercase())
        )
        val request = Request.Builder()
            .url(LOOKUP_URL)
            .post(body.toRequestBody(JSON))
            .build()
        val reply = MetadataHttp.execute(request) ?: return ProviderResult.NetworkError
        return when (reply.code) {
            HTTP_OK -> runCatching { responseAdapter.fromJson(reply.body) }.getOrNull()
                ?.let { ProviderResult.Found(it.toMatch()) }
                ?: ProviderResult.NotFound
            HTTP_BAD_REQUEST, HTTP_NOT_FOUND -> ProviderResult.NotFound
            else -> ProviderResult.NetworkError
        }
    }

    companion object {
        const val LOOKUP_URL = "https://hasheous.org/api/v1/Lookup/ByHash"
        const val SOURCE_IGDB = "IGDB"
        const val SOURCE_RETROACHIEVEMENTS = "RetroAchievements"
        private const val HTTP_OK = 200
        private const val HTTP_BAD_REQUEST = 400
        private const val HTTP_NOT_FOUND = 404
        private val JSON = "application/json".toMediaType()
    }
}
