package com.nendo.argosy.ui.screens.gamedetail.layout

import com.nendo.argosy.core.game.AchievementUi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AchievementTallyTest {

    private fun achievement(points: Int?, unlocked: Boolean) = AchievementUi(
        raId = null,
        title = "a",
        description = null,
        points = points,
        type = null,
        badgeUrl = null,
        isUnlocked = unlocked
    )

    @Test
    fun `counts unlocked achievements and sums only their points`() {
        val tally = achievementTally(
            listOf(achievement(10, true), achievement(25, false), achievement(5, true), achievement(null, true))
        )

        assertEquals(4, tally.total)
        assertEquals(3, tally.unlocked)
        assertEquals(15, tally.points)
        assertFalse(tally.showsPlayerShare)
    }

    @Test
    fun `a list with no points shows the player share`() {
        val tally = achievementTally(listOf(achievement(null, true), achievement(null, false)))

        assertTrue(tally.showsPlayerShare)
        assertEquals(0, tally.points)
    }

    @Test
    fun `an empty list shows no player share`() {
        val tally = achievementTally(emptyList())

        assertEquals(0, tally.total)
        assertFalse(tally.showsPlayerShare)
    }
}
