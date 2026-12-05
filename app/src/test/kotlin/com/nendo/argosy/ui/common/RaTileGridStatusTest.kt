package com.nendo.argosy.ui.common

import com.nendo.argosy.domain.model.RaFeaturedMode
import com.nendo.argosy.domain.model.RaLockedAchievement
import com.nendo.argosy.domain.model.RaTileContent
import com.nendo.argosy.domain.model.RaUnlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val GAME_ID = 5L
private const val OTHER_GAME_ID = 6L
private const val GAME_TOTAL = 10

class RaTileGridStatusTest {

    @Test
    fun `signed out is neither signed in nor following a game`() {
        val signedOut: RaTileContent? = null

        val status = signedOut.toGridStatus()

        assertFalse(status.signedIn)
        assertFalse(status.tracksGame)
        assertNull(status.latestUnlockGame)
    }

    @Test
    fun `an account is signed in and follows no game`() {
        val status = account(recent = (1L..8L).map { unlock(it) }).toGridStatus()

        assertTrue(status.signedIn)
        assertFalse(status.tracksGame)
    }

    @Test
    fun `a followed game is signed in and follows its game`() {
        val status = tracked(nextLocked = (5L..8L).map { locked(it) }).toGridStatus()

        assertTrue(status.signedIn)
        assertTrue(status.tracksGame)
    }

    @Test
    fun `a followed game carries what the editor card names`() {
        val status = tracked(nextLocked = listOf(locked(5L))).toGridStatus()

        assertEquals("Metroid", status.gameTitle)
        assertEquals(1, status.earned)
        assertEquals(GAME_TOTAL, status.total)
        assertEquals("Metroid", status.latestUnlockGame)
    }

    @Test
    fun `an account carries the game of its newest unlock and no followed game`() {
        val status = account(recent = listOf(unlock(1L))).toGridStatus()

        assertNull(status.gameTitle)
        assertEquals("Metroid", status.latestUnlockGame)
    }

    @Test
    fun `the account tile opens the newest unlock's game on that unlock`() {
        val newest = unlock(3L, gameId = OTHER_GAME_ID)
        val content = account(recent = listOf(newest, unlock(2L), unlock(1L)))

        assertEquals(RaAchievementTarget(OTHER_GAME_ID, 3L), content.achievementsTarget)
    }

    @Test
    fun `an account with no unlocks has no achievements to open`() {
        assertNull(account(recent = emptyList()).achievementsTarget)
    }

    @Test
    fun `a followed game opens on its latest unlock`() {
        val content = tracked(nextLocked = listOf(locked(5L)))

        assertEquals(RaAchievementTarget(GAME_ID, 1L), content.achievementsTarget)
    }

    @Test
    fun `a followed game with no unlock opens on the first row`() {
        val content = tracked(nextLocked = listOf(locked(5L)), latestUnlock = null)

        assertEquals(RaAchievementTarget(GAME_ID, null), content.achievementsTarget)
    }

    @Test
    fun `a tapped account badge opens its own game on that badge`() {
        val content = account(recent = listOf(unlock(3L), unlock(2L, gameId = OTHER_GAME_ID), unlock(1L)))

        assertEquals(RaAchievementTarget(OTHER_GAME_ID, 2L), content.badgeTarget(1))
    }

    @Test
    fun `a tapped locked badge on a followed game opens that game on the locked achievement`() {
        val content = tracked(nextLocked = listOf(locked(5L), locked(6L)))

        assertEquals(RaAchievementTarget(GAME_ID, 1L), content.badgeTarget(0))
        assertEquals(RaAchievementTarget(GAME_ID, 6L), content.badgeTarget(2))
    }

    @Test
    fun `a tap past the shelf opens nothing`() {
        assertNull(account(recent = listOf(unlock(1L))).badgeTarget(4))
        assertNull(tracked(nextLocked = emptyList()).badgeTarget(-1))
    }

    private fun account(recent: List<RaUnlock>) = RaTileContent.Account(
        username = "nendo",
        featuredMode = RaFeaturedMode.SOFTCORE,
        points = 30,
        unlocks = recent.size,
        latestUnlock = recent.firstOrNull(),
        recentUnlocks = recent,
        latestGameEarned = 1,
        latestGameTotal = 10
    )

    private fun tracked(
        nextLocked: List<RaLockedAchievement>,
        mastered: Boolean = false,
        latestUnlock: RaUnlock? = unlock(1L)
    ) = RaTileContent.TrackedGame(
        username = "nendo",
        featuredMode = RaFeaturedMode.HARDCORE,
        points = 40,
        unlocks = if (mastered) GAME_TOTAL else 1,
        latestUnlock = latestUnlock,
        gameId = GAME_ID,
        gameTitle = "Metroid",
        gameCoverPath = null,
        total = GAME_TOTAL,
        nextLocked = nextLocked,
        mastered = mastered
    )

    private fun unlock(raId: Long, gameId: Long = GAME_ID) = RaUnlock(
        raId = raId,
        title = "Achievement $raId",
        description = null,
        points = 10,
        badgePath = null,
        unlockedAt = 1_000L + raId,
        hardcore = false,
        gameId = gameId,
        gameTitle = "Metroid",
        gameCoverPath = null
    )

    private fun locked(raId: Long) = RaLockedAchievement(
        raId = raId,
        title = "Locked $raId",
        description = null,
        points = 5,
        badgeLockPath = null
    )
}
