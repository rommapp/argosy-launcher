package com.nendo.argosy.ui.components

import com.nendo.argosy.data.model.SortOption
import com.nendo.argosy.data.model.SourceFilter
import com.nendo.argosy.domain.model.FeatureTileKind
import com.nendo.argosy.domain.model.HomeTileTargetRef
import com.nendo.argosy.domain.model.LibraryLinkFilters
import com.nendo.argosy.domain.model.PlayerCountBucket
import com.nendo.argosy.domain.model.RandomTileFilters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class TileFiltersTest {

    private val link = HomeTileTargetRef.Feature(FeatureTileKind.LIBRARY_LINK, libraryLink = LibraryLinkFilters())
    private val random = HomeTileTargetRef.Feature(FeatureTileKind.RANDOM_GAME, filters = RandomTileFilters())
    private val folder = HomeTileTargetRef.Folder(name = "A", rule = LibraryLinkFilters())

    @Test
    fun `a stored local row id shows as its platform's option`() {
        val options = listOf(
            FeatureSetupOption(id = 7, label = "SNES", memberIds = setOf(7L, -1001L)),
            FeatureSetupOption(id = 9, label = "NES")
        )

        assertEquals(setOf("7", "9"), options.standingPlatformKeys(setOf("-1001", "9")))
        assertEquals(setOf("7"), options.standingPlatformKeys(setOf("-1001", "7")))
        assertEquals(setOf("404"), options.standingPlatformKeys(setOf("404")))
    }

    @Test
    fun `a choice round-trips through its index on every single-choice row`() {
        listOf(
            TileFilterRow.SOURCE to SourceFilter.entries.size,
            TileFilterRow.PLAYERS to PLAYER_CHOICES.size,
            TileFilterRow.SORT to SortOption.entries.size,
            TileFilterRow.SORT_ORDER to 2,
            TileFilterRow.RELEASE_YEAR to ReleaseYearPreset.entries.size,
            TileFilterRow.RECENTLY_ADDED to RECENTLY_ADDED_DAYS.size,
            TileFilterRow.RA_PROGRESS to RA_PROGRESS_CHOICES.size
        ).forEach { (row, count) ->
            repeat(count) { index ->
                assertEquals("$row $index", index, filterChoiceIndex(withFilterChoice(folder, row, index), row))
            }
        }
    }

    @Test
    fun `choosing a sort takes that sort's own direction`() {
        val changed = withFilterChoice(link, TileFilterRow.SORT, SortOption.RATING.ordinal) as HomeTileTargetRef.Feature

        assertEquals(SortOption.RATING, changed.libraryLink?.sort?.option)
        assertTrue(changed.libraryLink?.sort?.descending == true)
    }

    @Test
    fun `players any is the first option and clears the bucket`() {
        val two = withFilterChoice(link, TileFilterRow.PLAYERS, PLAYER_CHOICES.indexOf(PlayerCountBucket.TWO))
        val any = withFilterChoice(two, TileFilterRow.PLAYERS, 0) as HomeTileTargetRef.Feature

        assertEquals(null, any.libraryLink?.players)
    }

    @Test
    fun `an out of range choice leaves the target as it was`() {
        assertSame(link, withFilterChoice(link, TileFilterRow.SOURCE, SourceFilter.entries.size))
    }

    @Test
    fun `list keys go to the filter the kind stores them in`() {
        val linked = withFilterKeys(link, TileFilterRow.PLATFORMS, setOf("3", "4")) as HomeTileTargetRef.Feature
        val picked = withFilterKeys(random, TileFilterRow.GENRES, setOf("RPG")) as HomeTileTargetRef.Feature

        assertEquals(setOf(3L, 4L), linked.libraryLink?.platformIds)
        assertEquals(setOf("RPG"), picked.filters.genres)
        assertEquals(setOf("3", "4"), selectedFilterKeys(linked, TileFilterRow.PLATFORMS))
    }

    @Test
    fun `toggles reach only a random game tile`() {
        val off = withFilterToggle(random, TileFilterRow.DOWNLOADED_ONLY, false)

        assertFalse(filterToggleOn(off, TileFilterRow.DOWNLOADED_ONLY))
        assertSame(link, withFilterToggle(link, TileFilterRow.NEVER_PLAYED, true))
    }

    @Test
    fun `a hand-filled folder has no rule to tune`() {
        assertTrue(tileFilterRows(HomeTileTargetRef.Folder(name = "A")).isEmpty())
    }
}
