package com.nendo.argosy.domain.model

import com.nendo.argosy.data.model.ActiveSort
import com.nendo.argosy.data.model.SortOption
import com.nendo.argosy.data.model.SourceFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryLinkRowFactsTest {

    private val now = 1_800_000_000_000L

    private val idOnlyRules = listOf(
        LibraryLinkFilters(),
        LibraryLinkFilters(source = SourceFilter.FAVORITES),
        LibraryLinkFilters(platformIds = setOf(4L, 7L)),
        LibraryLinkFilters(series = setOf("Zelda")),
        LibraryLinkFilters(sort = ActiveSort(SortOption.TITLE, descending = true)),
        LibraryLinkFilters(sort = ActiveSort(SortOption.LAST_PLAYED))
    )

    private val rowFactRules = listOf(
        LibraryLinkFilters(genres = setOf("RPG")),
        LibraryLinkFilters(players = PlayerCountBucket.TWO),
        LibraryLinkFilters(developers = setOf("Nintendo")),
        LibraryLinkFilters(releaseYearFrom = 1990),
        LibraryLinkFilters(releaseYearTo = 1999),
        LibraryLinkFilters(playStatuses = setOf("finished")),
        LibraryLinkFilters(addedWithinDays = 7),
        LibraryLinkFilters(raProgress = RaProgressFilter.MASTERED)
    )

    private val richFacts = listOf(
        LibraryFilterFacts(
            id = 1L, genre = "RPG", players = "1-2", developer = "Nintendo", releaseYear = 1995,
            status = "finished", addedAt = now - 86_400_000L, achievementCount = 10, earnedAchievementCount = 10
        ),
        LibraryFilterFacts(
            id = 2L, genre = "Racing", players = "1", developer = "Sega", releaseYear = 2004,
            status = "playing", addedAt = 0L, achievementCount = 0, earnedAchievementCount = 0
        )
    )

    @Test
    fun `source, platform, series and sort read no row facts`() {
        idOnlyRules.forEach { assertFalse("$it", it.needsRowFacts) }
    }

    @Test
    fun `every other category reads row facts`() {
        rowFactRules.forEach { assertTrue("$it", it.needsRowFacts) }
    }

    @Test
    fun `a rule reading no row facts admits a game the same from its id alone`() {
        val series = setOf(1L)
        idOnlyRules.forEach { rule ->
            listOf(series, null).forEach { seriesIds ->
                richFacts.forEach { facts ->
                    assertEquals(
                        "$rule $seriesIds ${facts.id}",
                        rule.admits(facts, seriesIds, now),
                        rule.admits(LibraryFilterFacts(id = facts.id, genre = null, players = null), seriesIds, now)
                    )
                }
            }
        }
    }

    @Test
    fun `a rule reading row facts admits differently once they are dropped`() {
        rowFactRules.forEach { rule ->
            val facts = richFacts.first()
            assertTrue("$rule", rule.admits(facts, null, now))
            assertFalse("$rule", rule.admits(LibraryFilterFacts(id = facts.id, genre = null, players = null), null, now))
        }
    }
}
