package com.nendo.argosy.data.remote.github

import okhttp3.Headers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class GitHubBudgetTrackerTest {

    private val now = Instant.ofEpochSecond(1_000_000)
    private val later = now.plusSeconds(600)

    private fun tracker(remaining: Int, resetAt: Instant = later) = GitHubBudgetTracker().apply {
        record(
            Headers.headersOf(
                "x-ratelimit-remaining", remaining.toString(),
                "x-ratelimit-limit", "60",
                "x-ratelimit-reset", resetAt.epochSecond.toString()
            )
        )
    }

    @Test
    fun `an unknown allowance spares a background check`() {
        assertTrue(GitHubBudgetTracker().sparesBackgroundCheck(now))
    }

    @Test
    fun `the reserve itself spares a background check`() {
        assertTrue(tracker(GitHubBudgetTracker.BACKGROUND_RESERVE).sparesBackgroundCheck(now))
    }

    @Test
    fun `below the reserve a background check stands down until the reset`() {
        assertFalse(tracker(GitHubBudgetTracker.BACKGROUND_RESERVE - 1).sparesBackgroundCheck(now))
    }

    @Test
    fun `below the reserve after the reset has passed a background check runs`() {
        assertTrue(tracker(0, resetAt = now.minusSeconds(1)).sparesBackgroundCheck(now))
    }

    @Test
    fun `an exhausted allowance reports its reset`() {
        assertEquals(later, tracker(0).exhaustedUntil(now))
        assertNull(tracker(1).exhaustedUntil(now))
    }
}
