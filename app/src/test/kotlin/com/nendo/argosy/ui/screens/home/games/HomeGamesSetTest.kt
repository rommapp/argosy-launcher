package com.nendo.argosy.ui.screens.home.games

import com.nendo.argosy.domain.model.GamesLayoutConfig
import com.nendo.argosy.domain.model.GamesLayoutCount
import com.nendo.argosy.domain.model.GamesLayoutDensity
import com.nendo.argosy.domain.model.GamesLayoutMode
import com.nendo.argosy.domain.model.HomeLayoutKind
import com.nendo.argosy.domain.model.HomeScrollAxis
import com.nendo.argosy.ui.gamesview.GamesViewScroll
import com.nendo.argosy.ui.screens.home.HomeGameUi
import com.nendo.argosy.ui.screens.home.HomeMediaUi
import com.nendo.argosy.ui.screens.home.HomeRow
import com.nendo.argosy.ui.screens.home.HomeRowItem
import com.nendo.argosy.ui.screens.home.HomeUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeGamesSetTest {

    private fun game(
        id: Long,
        installed: Boolean = false,
        favorite: Boolean = false,
        lastPlayed: Long? = null
    ) = HomeGameUi(
        id = id,
        title = "Game $id",
        platformId = 7,
        platformSlug = "snes",
        platformDisplayName = "SNES",
        platformShortName = "SNES",
        coverPath = null,
        backgroundPath = null,
        developer = null,
        releaseYear = null,
        genre = null,
        isFavorite = favorite,
        isDownloaded = installed,
        lastPlayedAt = lastPlayed
    )

    private fun ids(set: HomeGamesSet) = set.items.map { it.game.id }

    private fun items(vararg games: HomeGameUi): List<HomeRowItem> = games.map { HomeRowItem.Game(it) }

    @Test
    fun `a door orders by ownership tier and then by last played`() {
        val set = homeGamesSet(
            items(
                game(1),
                game(2, favorite = true),
                game(3, installed = true, lastPlayed = 10),
                game(4, installed = true, lastPlayed = 90),
                game(5, installed = true, favorite = true),
                game(6, installed = true)
            ),
            GamesLayoutCount.ALL
        )

        assertEquals(listOf(5L, 4L, 3L, 6L, 2L, 1L), ids(set))
    }

    @Test
    fun `games that tie keep the order the door gave them`() {
        val set = homeGamesSet(items(game(3), game(1), game(2)), GamesLayoutCount.ALL)

        assertEquals(listOf(3L, 1L, 2L), ids(set))
    }

    @Test
    fun `the count cuts the ordered door and the total stays whole`() {
        val door = (1L..30L).map { game(it, installed = it > 25) }.map { HomeRowItem.Game(it) }

        val set = homeGamesSet(door, GamesLayoutCount.TEN)

        assertEquals(10, set.items.size)
        assertEquals(30, set.total)
        assertEquals(listOf(26L, 27L, 28L, 29L, 30L, 1L, 2L, 3L, 4L, 5L), ids(set))
        assertEquals(30, homeGamesSet(door, GamesLayoutCount.ALL).items.size)
    }

    @Test
    fun `titles and the view all tile stay out of the set`() {
        val media = HomeMediaUi(itemId = "m", title = "Show", subtitle = null, posterUrl = "")
        val set = homeGamesSet(
            listOf(HomeRowItem.Game(game(1)), HomeRowItem.Media(media), HomeRowItem.ViewAll()),
            GamesLayoutCount.ALL
        )

        assertEquals(listOf(1L), ids(set))
        assertEquals(1, set.total)
    }

    @Test
    fun `the jump list names each tier that holds a game, in order, and finds its first game`() {
        val set = homeGamesSet(
            items(game(1), game(2), game(3, installed = true), game(4, installed = true, favorite = true)),
            GamesLayoutCount.ALL
        )

        val labels = homeGamesJumpLabels(set)

        assertEquals(3, labels.size)
        assertEquals(labels, labels.distinct())
        assertEquals(listOf(0, 1, 2), labels.map { homeGamesJumpIndex(set, it) })
        assertEquals(labels.last(), homeGamesJumpLabel(game(9)))
        assertEquals(-1, homeGamesJumpIndex(set, "none"))
    }

    @Test
    fun `the games layout reads its door through the set and other layouts read the row`() {
        val recent = listOf(game(1), game(2, installed = true), game(3, installed = true, favorite = true))
        val games = HomeUiState(
            layoutKind = HomeLayoutKind.AUTO_GRID,
            currentRow = HomeRow.Continue,
            recentGames = recent,
            gamesConfig = GamesLayoutConfig(count = GamesLayoutCount.FIVE)
        )

        assertEquals(listOf(3L, 2L, 1L), games.currentItems.map { (it as HomeRowItem.Game).game.id })
        assertEquals(3L, games.focusedGame?.id)
        assertEquals(
            listOf(1L, 2L, 3L),
            games.copy(layoutKind = HomeLayoutKind.COLUMNS).currentItems.map { (it as HomeRowItem.Game).game.id }
        )
    }

    @Test
    fun `media doors and favorite titles leave the games layout`() {
        val media = HomeMediaUi(itemId = "m", title = "Show", subtitle = null, posterUrl = "")
        val carousel = HomeUiState(
            layoutKind = HomeLayoutKind.CAROUSEL,
            isMediaSignedIn = true,
            showNextUpRow = true,
            favoriteMedia = listOf(media)
        )
        val games = carousel.copy(layoutKind = HomeLayoutKind.AUTO_GRID)

        assertTrue(HomeRow.NextUp in carousel.availableRows)
        assertTrue(HomeRow.Favorites in carousel.availableRows)
        assertFalse(HomeRow.NextUp in games.availableRows)
        assertFalse(HomeRow.Favorites in games.availableRows)
    }

    @Test
    fun `home's settings map onto the games view and back unchanged`() {
        val config = GamesLayoutConfig(
            mode = GamesLayoutMode.LIST,
            density = GamesLayoutDensity.SMALL,
            scrollAxis = HomeScrollAxis.HORIZONTAL,
            count = GamesLayoutCount.THIRTY,
            showTitles = false,
            showPane = true
        )

        val settings = config.toGamesViewSettings(boxArt3d = true)

        assertTrue(settings.boxArt3d)
        assertTrue(settings.isList)
        assertEquals(GamesViewScroll.HORIZONTAL, settings.scroll)
        assertEquals(30, settings.count.limit)
        assertEquals(config, settings.toGamesLayoutConfig())
        GamesLayoutCount.entries.forEach { count ->
            assertEquals(count.limit, count.toGamesViewCount().limit)
        }
    }

    @Test
    fun `a game carries its list facts and pane details into the games view`() {
        val source = game(4, installed = true, lastPlayed = 77).copy(
            genre = "RPG, Adventure",
            releaseYear = 1995,
            rating = 91f,
            description = "About",
            developer = "Dev",
            players = "1",
            playCount = 6
        )

        val mapped = source.toGamesViewGame()
        val details = source.toGamesViewDetails()

        assertEquals("SNES", mapped.platformName)
        assertEquals("RPG", mapped.details.genre)
        assertEquals(1995, mapped.details.releaseYear)
        assertEquals(77L, mapped.details.lastPlayedEpochMilli)
        assertTrue(mapped.isDownloaded)
        assertEquals(4L, details.gameId)
        assertEquals("About", details.description)
        assertEquals("Dev", details.developer)
        assertEquals(6, details.playCount)
    }
}
