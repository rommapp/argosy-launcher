package com.nendo.argosy.ui.screens.social

import com.nendo.argosy.data.social.ActiveGameRow
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class RecentWeekGamesTest {

    private val now = Instant.parse("2026-12-11T12:00:00Z").toEpochMilli()

    private fun play(id: Int, at: String?) = ActiveGameRow(igdbId = id, lastPlayed = at)

    @Test
    fun `only games played inside the window are kept, newest first`() {
        val plays = listOf(
            play(1, "2026-12-10T12:00:00Z"),
            play(2, "2026-11-20T12:00:00Z"),
            play(3, "2026-12-11T09:00:00Z"),
            play(4, null)
        )

        assertEquals(listOf(3, 1), recentWeekIgdbIds(plays, now, days = 7, max = 4))
    }

    @Test
    fun `a game played twice appears once and the list stops at the cap`() {
        val plays = listOf(
            play(1, "2026-12-10T12:00:00Z"),
            play(1, "2026-12-09T12:00:00Z"),
            play(2, "2026-12-08T12:00:00Z"),
            play(3, "2026-12-07T12:00:00Z")
        )

        assertEquals(listOf(1, 2), recentWeekIgdbIds(plays, now, days = 7, max = 2))
    }
}
