package com.nendo.argosy.data.model

import com.nendo.argosy.data.local.entity.AchievementEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TrophyProgressTest {

    private fun achievement(raId: Long, casual: Long? = null, hardcore: Long? = null, cached: Boolean = true) =
        AchievementEntity(
            gameId = 1L,
            raId = raId,
            title = "Trophy $raId",
            description = null,
            points = 5,
            type = null,
            badgeUrl = null,
            badgeUrlLock = null,
            cachedBadgeUrl = "won$raId.png".takeIf { cached },
            cachedBadgeUrlLock = "locked$raId.png".takeIf { cached },
            unlockedAt = casual,
            unlockedHardcoreAt = hardcore
        )

    @Test
    fun `earned badges come newest first by either kind of unlock`() {
        val progress = TrophyProgress.of(
            listOf(achievement(1, casual = 10), achievement(2), achievement(3, hardcore = 30), achievement(4, casual = 20))
        )

        assertEquals(TrophyProgress(3, 4, listOf("won3.png", "won4.png", "won1.png")), progress)
    }

    @Test
    fun `a game with nothing earned shows its locked badges`() {
        val progress = TrophyProgress.of(listOf(achievement(1), achievement(2)))

        assertEquals(TrophyProgress(0, 2, listOf("locked1.png", "locked2.png")), progress)
    }

    @Test
    fun `an achievement without a stored badge still counts`() {
        val progress = TrophyProgress.of(listOf(achievement(1, casual = 10, cached = false), achievement(2)))

        assertEquals(TrophyProgress(1, 2, emptyList()), progress)
    }

    @Test
    fun `a game without achievements has no progress`() {
        assertNull(TrophyProgress.of(emptyList()))
    }
}
