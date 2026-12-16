package com.nendo.argosy.data.model

import com.nendo.argosy.data.local.entity.AchievementEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TrophyProgressTest {

    private fun achievement(raId: Long, casual: Long? = null, hardcore: Long? = null) = AchievementEntity(
        gameId = 1L,
        raId = raId,
        title = "Trophy $raId",
        description = null,
        points = 5,
        type = null,
        badgeUrl = null,
        badgeUrlLock = null,
        unlockedAt = casual,
        unlockedHardcoreAt = hardcore
    )

    @Test
    fun `either kind of unlock counts, and both kinds count once`() {
        val rows = listOf(
            achievement(1, casual = 10), achievement(2), achievement(3, hardcore = 30), achievement(4, casual = 20, hardcore = 20)
        )

        assertEquals(TrophyProgress(3, 4), TrophyProgress.of(rows))
    }

    @Test
    fun `a game with nothing earned still has a total`() {
        assertEquals(TrophyProgress(0, 2), TrophyProgress.of(listOf(achievement(1), achievement(2))))
    }

    @Test
    fun `a game without achievements has no progress`() {
        assertNull(TrophyProgress.of(emptyList()))
    }
}
