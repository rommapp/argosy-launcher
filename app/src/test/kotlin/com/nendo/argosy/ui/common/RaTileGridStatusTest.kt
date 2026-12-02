package com.nendo.argosy.ui.common

import com.nendo.argosy.domain.model.RaFeaturedMode
import com.nendo.argosy.domain.model.RaLockedAchievement
import com.nendo.argosy.domain.model.RaTileContent
import com.nendo.argosy.domain.model.RaUnlock
import com.nendo.argosy.ui.components.RaTileSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val GAME_ID = 5L
private const val GAME_TOTAL = 10

class RaTileGridStatusTest {

    @Test
    fun `signed out has nothing to browse at any size`() {
        val signedOut: RaTileContent? = null

        val status = signedOut.toGridStatus()

        assertFalse(status.signedIn)
        assertFalse(status.tracksGame)
        RaTileSize.entries.forEach { assertEquals(0, status.browseCount(it)) }
    }

    @Test
    fun `an account browses as many recent unlocks as its shelf shows`() {
        val status = account(recent = (1L..8L).map { unlock(it) }).toGridStatus()

        assertTrue(status.signedIn)
        assertFalse(status.tracksGame)
        assertEquals(0, status.browseCount(RaTileSize.SMALL))
        assertEquals(2, status.browseCount(RaTileSize.WIDE))
        assertEquals(6, status.browseCount(RaTileSize.TALL))
        assertEquals(8, status.browseCount(RaTileSize.LARGE))
    }

    @Test
    fun `an account with fewer unlocks than slots browses only what it has`() {
        val status = account(recent = listOf(unlock(1L), unlock(2L), unlock(3L))).toGridStatus()

        assertEquals(2, status.browseCount(RaTileSize.WIDE))
        assertEquals(3, status.browseCount(RaTileSize.TALL))
        assertEquals(3, status.browseCount(RaTileSize.LARGE))
    }

    @Test
    fun `a followed game browses its latest unlock and the locked ones its shelf shows`() {
        val status = tracked(nextLocked = (5L..8L).map { locked(it) }).toGridStatus()

        assertTrue(status.signedIn)
        assertTrue(status.tracksGame)
        assertEquals(2, status.browseCount(RaTileSize.SMALL))
        assertEquals(3, status.browseCount(RaTileSize.WIDE))
        assertEquals(4, status.browseCount(RaTileSize.TALL))
        assertEquals(5, status.browseCount(RaTileSize.LARGE))
    }

    @Test
    fun `a mastered game browses only its latest unlock`() {
        val status = tracked(nextLocked = emptyList(), mastered = true).toGridStatus()

        RaTileSize.entries.forEach { assertEquals(1, status.browseCount(it)) }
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

    private fun tracked(nextLocked: List<RaLockedAchievement>, mastered: Boolean = false) = RaTileContent.TrackedGame(
        username = "nendo",
        featuredMode = RaFeaturedMode.HARDCORE,
        points = 40,
        unlocks = if (mastered) GAME_TOTAL else 1,
        latestUnlock = unlock(1L),
        gameId = GAME_ID,
        gameTitle = "Metroid",
        gameCoverPath = null,
        total = GAME_TOTAL,
        nextLocked = nextLocked,
        mastered = mastered
    )

    private fun unlock(raId: Long) = RaUnlock(
        raId = raId,
        title = "Achievement $raId",
        description = null,
        points = 10,
        badgePath = null,
        unlockedAt = 1_000L + raId,
        hardcore = false,
        gameId = GAME_ID,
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
