package com.nendo.argosy.data.remote.playstore

import android.util.Log
import com.nendo.argosy.data.remote.ssl.PinnedHostTrust.withPinnedHostTrust
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "PlayStoreService"
private const val PLAY_STORE_URL = "https://play.google.com/store/apps/details"
private const val PLAY_STORE_SEARCH_URL = "https://play.google.com/store/search"
private const val THROTTLE_DELAY_MS = 500L
private const val TITLE_SIMILARITY_THRESHOLD = 0.7
private const val MAX_SEARCH_RESULTS_TO_CHECK = 5

@Singleton
class PlayStoreService @Inject constructor() {

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .withPinnedHostTrust()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    private val throttleMutex = Mutex()
    private var lastRequestTime = 0L

    suspend fun getAppDetails(packageName: String): Result<PlayStoreAppDetails?> = withContext(Dispatchers.IO) {
        throttleMutex.withLock {
            val now = System.currentTimeMillis()
            val elapsed = now - lastRequestTime
            if (elapsed < THROTTLE_DELAY_MS) {
                delay(THROTTLE_DELAY_MS - elapsed)
            }
            lastRequestTime = System.currentTimeMillis()
        }

        try {
            val url = "$PLAY_STORE_URL?id=$packageName&hl=en&gl=US"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36")
                .header("Accept-Language", "en-US,en;q=0.9")
                .build()

            val response = client.newCall(request).execute()
            if (!response.isSuccessful) {
                Log.w(TAG, "Play Store request failed for $packageName: ${response.code}")
                return@withContext Result.success(null)
            }

            val body = response.body?.string() ?: return@withContext Result.success(null)
            val details = PlayStorePage(body).details()

            Log.d(TAG, "Details for $packageName: category=${details.category}, rating=${details.rating}, screenshots=${details.screenshotUrls.size}")
            Result.success(details)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to fetch details for $packageName: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun getAppCategory(packageName: String): Result<String?> = withContext(Dispatchers.IO) {
        getAppDetails(packageName).map { it?.category }
    }

    fun isGameCategory(category: String?): Boolean {
        return category?.startsWith("GAME_", ignoreCase = true) == true
    }

    suspend fun findGameByTitle(appLabel: String): Result<PlayStoreAppDetails?> = withContext(Dispatchers.IO) {
        try {
            val packageIds = searchByTitle(appLabel)
            if (packageIds.isEmpty()) {
                Log.d(TAG, "No search results for title: $appLabel")
                return@withContext Result.success(null)
            }

            Log.d(TAG, "Checking ${packageIds.size} results for title match: $appLabel")

            for (packageId in packageIds.take(MAX_SEARCH_RESULTS_TO_CHECK)) {
                val detailsResult = getAppDetails(packageId)
                val details = detailsResult.getOrNull() ?: continue

                val similarity = calculateTitleSimilarity(appLabel, details.title ?: "")

                Log.d(TAG, "  $packageId: '${details.title}' similarity=${"%.2f".format(similarity)} isGame=${details.isGame}")

                if (similarity >= TITLE_SIMILARITY_THRESHOLD && details.isGame) {
                    Log.d(TAG, "Found matching game: $packageId for '$appLabel'")
                    return@withContext Result.success(details)
                }
            }

            Log.d(TAG, "No matching game found for title: $appLabel")
            Result.success(null)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to find game by title '$appLabel': ${e.message}")
            Result.failure(e)
        }
    }

    private suspend fun searchByTitle(title: String): List<String> {
        throttleMutex.withLock {
            val now = System.currentTimeMillis()
            val elapsed = now - lastRequestTime
            if (elapsed < THROTTLE_DELAY_MS) {
                delay(THROTTLE_DELAY_MS - elapsed)
            }
            lastRequestTime = System.currentTimeMillis()
        }

        val encodedQuery = java.net.URLEncoder.encode(title, "UTF-8")
        val url = "$PLAY_STORE_SEARCH_URL?q=$encodedQuery&c=apps&hl=en&gl=US"

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36")
            .header("Accept-Language", "en-US,en;q=0.9")
            .build()

        return try {
            val response = client.newCall(request).execute()
            if (!response.isSuccessful) {
                Log.w(TAG, "Play Store search failed: ${response.code}")
                return emptyList()
            }

            val body = response.body?.string() ?: return emptyList()
            val packagePattern = Regex("""/store/apps/details\?id=([a-zA-Z0-9._]+)""")
            val matches = packagePattern.findAll(body)
                .map { it.groupValues[1] }
                .distinct()
                .toList()

            Log.d(TAG, "Search for '$title' found ${matches.size} packages")
            matches
        } catch (e: Exception) {
            Log.e(TAG, "Search failed for '$title': ${e.message}")
            emptyList()
        }
    }

    private fun calculateTitleSimilarity(a: String, b: String): Double {
        val aNorm = a.lowercase().trim()
        val bNorm = b.lowercase().trim()

        if (aNorm == bNorm) return 1.0
        if (aNorm.isEmpty() || bNorm.isEmpty()) return 0.0

        val longer = if (aNorm.length > bNorm.length) aNorm else bNorm
        val shorter = if (aNorm.length > bNorm.length) bNorm else aNorm

        val editDistance = levenshteinDistance(longer, shorter)
        return (longer.length - editDistance).toDouble() / longer.length
    }

    private fun levenshteinDistance(a: String, b: String): Int {
        val dp = Array(a.length + 1) { IntArray(b.length + 1) }

        for (i in 0..a.length) dp[i][0] = i
        for (j in 0..b.length) dp[0][j] = j

        for (i in 1..a.length) {
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                dp[i][j] = minOf(
                    dp[i - 1][j] + 1,
                    dp[i][j - 1] + 1,
                    dp[i - 1][j - 1] + cost
                )
            }
        }

        return dp[a.length][b.length]
    }

    companion object {
        const val CACHE_TTL_DAYS = 7
        val CACHE_TTL_MS = TimeUnit.DAYS.toMillis(CACHE_TTL_DAYS.toLong())
    }
}
