package com.nendo.argosy.data.remote.github

import com.nendo.argosy.data.remote.ssl.PinnedHostTrust.withPinnedHostTrust
import com.nendo.argosy.util.Logger
import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.time.Instant
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "GitHubReleaseClient"
private const val API_BASE = "https://api.github.com/"
private const val CACHE_TTL_SECONDS = 300L
private const val PRERELEASE_PAGE_SIZE = 10

sealed class ReleaseLookup {
    data class Found(val release: GitHubRelease) : ReleaseLookup()
    data object NotFound : ReleaseLookup()
    data class RateLimited(val resetAt: Instant?) : ReleaseLookup()
    data class Failed(val code: Int?) : ReleaseLookup()
}

@Singleton
class GitHubReleaseClient @Inject constructor(
    private val budgetTracker: GitHubBudgetTracker
) {

    private val api: GitHubApi = Retrofit.Builder()
        .baseUrl(API_BASE)
        .client(
            OkHttpClient.Builder()
                .withPinnedHostTrust()
                .addInterceptor(budgetTracker.interceptor)
                .connectTimeout(30, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .build()
        )
        .addConverterFactory(MoshiConverterFactory.create(Moshi.Builder().build()))
        .build()
        .create(GitHubApi::class.java)

    private val mutex = Mutex()
    private val cache = mutableMapOf<String, CachedRelease>()

    /**
     * The newest published release of [owner]/[repo]. With [includePrereleases] the newest
     * non-draft release wins whether or not it is marked prerelease; without it, GitHub's own
     * latest release, which never is.
     */
    suspend fun latestRelease(
        owner: String,
        repo: String,
        includePrereleases: Boolean = false
    ): ReleaseLookup =
        withContext(Dispatchers.IO) {
            val key = cacheKey(owner, repo, includePrereleases)

            mutex.withLock { cache[key] }
                ?.takeIf { it.isFresh() }
                ?.let { return@withContext ReleaseLookup.Found(it.release) }

            budgetTracker.exhaustedUntil()?.let { return@withContext ReleaseLookup.RateLimited(it) }

            val lookup = try {
                if (includePrereleases) newestListedRelease(owner, repo) else githubLatestRelease(owner, repo)
            } catch (e: Exception) {
                Logger.warn(TAG, "Release lookup threw for $key: ${e.message}")
                return@withContext ReleaseLookup.Failed(null)
            }

            if (lookup is ReleaseLookup.Found) {
                mutex.withLock { cache[key] = CachedRelease(lookup.release, Instant.now()) }
            }
            lookup
        }

    private suspend fun githubLatestRelease(owner: String, repo: String): ReleaseLookup {
        val response = api.getRepoLatestRelease(owner, repo)
        return when {
            response.isSuccessful -> response.body()?.let { ReleaseLookup.Found(it) }
                ?: ReleaseLookup.Failed(response.code())
            else -> failedLookup(response)
        }
    }

    private suspend fun newestListedRelease(owner: String, repo: String): ReleaseLookup {
        val response = api.getRepoReleases(owner, repo, perPage = PRERELEASE_PAGE_SIZE)
        return when {
            response.isSuccessful -> {
                val releases = response.body() ?: return ReleaseLookup.Failed(response.code())
                releases.firstOrNull { !it.draft }?.let { ReleaseLookup.Found(it) } ?: ReleaseLookup.NotFound
            }
            else -> failedLookup(response)
        }
    }

    private fun failedLookup(response: Response<*>): ReleaseLookup = when {
        response.code() == 404 -> ReleaseLookup.NotFound
        isRateLimited(response) -> ReleaseLookup.RateLimited(budgetTracker.budget().resetAt)
        else -> ReleaseLookup.Failed(response.code())
    }

    suspend fun invalidate(owner: String, repo: String) {
        mutex.withLock {
            cache.remove(cacheKey(owner, repo, includePrereleases = false))
            cache.remove(cacheKey(owner, repo, includePrereleases = true))
        }
    }

    private fun cacheKey(owner: String, repo: String, includePrereleases: Boolean): String =
        if (includePrereleases) "$owner/$repo+prereleases" else "$owner/$repo"

    private fun isRateLimited(response: Response<*>): Boolean {
        if (response.code() == 429) return true
        return response.code() == 403 && budgetTracker.budget().remaining == 0
    }

    private data class CachedRelease(val release: GitHubRelease, val fetchedAt: Instant) {
        fun isFresh(): Boolean =
            fetchedAt.plusSeconds(CACHE_TTL_SECONDS).isAfter(Instant.now())
    }
}
