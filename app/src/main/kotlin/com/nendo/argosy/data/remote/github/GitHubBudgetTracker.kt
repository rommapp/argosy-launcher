package com.nendo.argosy.data.remote.github

import com.nendo.argosy.util.Logger
import okhttp3.Headers
import okhttp3.Interceptor
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "GitHubBudget"
private const val API_HOST = "api.github.com"
private const val LOW_WARNING = 5

data class GitHubBudget(
    val remaining: Int?,
    val limit: Int?,
    val resetAt: Instant?
)

/**
 * The GitHub API allowance as the last response from api.github.com reported it, recorded by
 * [interceptor] on every client that calls api.github.com. [sparesBackgroundCheck] is false
 * while fewer than [BACKGROUND_RESERVE] requests remain before the reset.
 */
@Singleton
class GitHubBudgetTracker @Inject constructor() {

    @Volatile
    private var budget = GitHubBudget(remaining = null, limit = null, resetAt = null)

    val interceptor = Interceptor { chain ->
        chain.proceed(chain.request()).also { response ->
            if (response.request.url.host == API_HOST) record(response.headers)
        }
    }

    fun budget(): GitHubBudget = budget

    fun exhaustedUntil(now: Instant = Instant.now()): Instant? {
        val current = budget
        val remaining = current.remaining ?: return null
        if (remaining > 0) return null
        return current.resetAt?.takeIf { it.isAfter(now) }
    }

    fun sparesBackgroundCheck(now: Instant = Instant.now()): Boolean {
        val current = budget
        val remaining = current.remaining ?: return true
        val resetAt = current.resetAt ?: return remaining >= BACKGROUND_RESERVE
        return remaining >= BACKGROUND_RESERVE || !resetAt.isAfter(now)
    }

    internal fun record(headers: Headers) {
        val remaining = headers["x-ratelimit-remaining"]?.toIntOrNull()
        val limit = headers["x-ratelimit-limit"]?.toIntOrNull()
        val resetAt = headers["x-ratelimit-reset"]?.toLongOrNull()?.let(Instant::ofEpochSecond)
        if (remaining == null && limit == null && resetAt == null) return
        budget = GitHubBudget(remaining = remaining, limit = limit, resetAt = resetAt)
        if (remaining != null && remaining <= LOW_WARNING) {
            Logger.warn(TAG, "GitHub allowance low: $remaining left, resets at $resetAt")
        }
    }

    companion object {
        const val BACKGROUND_RESERVE = 20
    }
}
