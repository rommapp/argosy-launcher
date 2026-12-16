package com.nendo.argosy.data.launcher

import com.nendo.argosy.data.remote.ssl.PinnedHostTrust.withPinnedHostTrust
import com.nendo.argosy.data.remote.steam.SteamStoreApi
import com.nendo.argosy.data.remote.steam.SteamStoreSearchApi
import com.nendo.argosy.util.Logger
import com.squareup.moshi.Moshi
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

data class StoreGameMetadata(
    val title: String,
    val coverUrl: String? = null,
    val backgroundUrl: String? = null,
    val developer: String? = null,
    val releaseYear: Int? = null,
    val genre: String? = null,
    val description: String? = null,
    val screenshotUrls: List<String> = emptyList()
)

/**
 * Title, art and details for a store game found by a Frontend Sync marker. A GOG product id reads
 * GOG's own catalogue; every other game is matched on the Steam store by its marker name.
 */
@Singleton
class StoreMetadataSource @Inject constructor() {
    private val httpClient by lazy {
        OkHttpClient.Builder()
            .withPinnedHostTrust()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    private val steamRetrofit by lazy {
        Retrofit.Builder()
            .baseUrl("https://store.steampowered.com/")
            .client(httpClient)
            .addConverterFactory(MoshiConverterFactory.create(Moshi.Builder().build()))
            .build()
    }

    private val steamSearchApi: SteamStoreSearchApi by lazy { steamRetrofit.create(SteamStoreSearchApi::class.java) }
    private val steamStoreApi: SteamStoreApi by lazy { steamRetrofit.create(SteamStoreApi::class.java) }

    suspend fun fetch(store: StorePlatform, gogProductId: Long?, markerName: String): StoreGameMetadata {
        val fallback = StoreGameMetadata(title = markerName)
        return try {
            if (gogProductId != null) {
                fetchGogMetadata(gogProductId) ?: fallback
            } else {
                fetchSteamSearchMetadata(markerName) ?: fallback
            }
        } catch (e: Exception) {
            Logger.warn(TAG, "fetch: failed | store=${store.slug}, name=$markerName, ${e.message}")
            fallback
        }
    }

    private fun fetchGogMetadata(productId: Long): StoreGameMetadata? {
        val request = Request.Builder()
            .url("https://api.gog.com/v2/games/$productId")
            .build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val body = response.body?.string() ?: return null
            val json = JSONObject(body)
            val product = json.optJSONObject("_embedded")?.optJSONObject("product")
            val title = product?.optString("title")?.takeIf { it.isNotBlank() } ?: return null
            val links = json.optJSONObject("_links")
            val cover = links?.optJSONObject("boxArtImage")?.optString("href")?.takeIf { it.isNotBlank() }
            val background = links?.optJSONObject("backgroundImage")?.optString("href")?.takeIf { it.isNotBlank() }
            val developer = json.optJSONObject("_embedded")
                ?.optJSONArray("developers")?.optJSONObject(0)?.optString("name")?.takeIf { it.isNotBlank() }
            val releaseYear = product.optString("globalReleaseDate").takeIf { it.length >= 4 }
                ?.take(4)?.toIntOrNull()
            val details = fetchGogDetails(productId)
            return StoreGameMetadata(
                title = title,
                coverUrl = cover,
                backgroundUrl = background,
                developer = developer,
                releaseYear = releaseYear,
                description = details?.first,
                screenshotUrls = details?.second ?: emptyList()
            )
        }
    }

    private fun fetchGogDetails(productId: Long): Pair<String?, List<String>>? {
        val request = Request.Builder()
            .url("https://api.gog.com/products/$productId?expand=description,screenshots")
            .build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val body = response.body?.string() ?: return null
            val json = JSONObject(body)
            val lead = json.optJSONObject("description")?.optString("lead")
                ?.replace(Regex("<[^>]*>"), " ")
                ?.replace(Regex("\\s+"), " ")
                ?.trim()
                ?.takeIf { it.isNotBlank() }
            val screenshots = json.optJSONArray("screenshots")?.let { arr ->
                (0 until minOf(arr.length(), MAX_SCREENSHOTS)).mapNotNull { i ->
                    arr.optJSONObject(i)?.optString("formatter_template_url")
                        ?.takeIf { it.isNotBlank() }
                        ?.replace("{formatter}", "1600")
                }
            } ?: emptyList()
            return lead to screenshots
        }
    }

    private suspend fun fetchSteamSearchMetadata(name: String): StoreGameMetadata? {
        val response = steamSearchApi.search(name)
        if (!response.isSuccessful) return null
        val items = response.body()?.items ?: return null
        val match = items.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: items.firstOrNull() ?: return null
        val details = runCatching {
            steamStoreApi.getAppDetails(match.id).body()?.get(match.id.toString())?.data
        }.getOrNull()
        val screenshots = details?.screenshots
            ?.mapNotNull { it.pathFull }
            ?.take(MAX_SCREENSHOTS)
            ?: emptyList()
        return StoreGameMetadata(
            title = name,
            coverUrl = "https://steamcdn-a.akamaihd.net/steam/apps/${match.id}/library_600x900.jpg",
            backgroundUrl = "https://steamcdn-a.akamaihd.net/steam/apps/${match.id}/library_hero.jpg",
            description = details?.plainShortDescription,
            genre = details?.genres?.mapNotNull { it.description }?.joinToString(", ")?.takeIf { it.isNotBlank() },
            screenshotUrls = screenshots
        )
    }

    private companion object {
        const val TAG = "StoreMetadataSource"
        const val MAX_SCREENSHOTS = 10
    }
}
