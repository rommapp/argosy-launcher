package com.nendo.argosy.ui.inputtour

import com.nendo.argosy.R
import com.nendo.argosy.ui.screens.home.HomeGameUi
import com.nendo.argosy.ui.screens.home.HomePlatformUi
import com.nendo.argosy.ui.screens.home.HomeRowItem
import com.nendo.argosy.ui.screens.home.HomeUiState
import com.nendo.argosy.ui.quickmenu.QuickMenuOrb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InputTourLibraryTest {

    private val snes = HomePlatformUi(id = 7, slug = "snes", name = "SNES", shortName = "SNES", displayName = "SNES", logoPath = null)
    private val gba = HomePlatformUi(id = 8, slug = "gba", name = "GBA", shortName = "GBA", displayName = "GBA", logoPath = null)

    private fun game(
        id: Long,
        title: String,
        platform: HomePlatformUi = snes,
        minutes: Int = 0,
        hidden: Boolean = false,
        cover: String? = "/covers/$id.png",
        background: String? = "/backgrounds/$id.png"
    ) = HomeGameUi(
        id = id,
        title = title,
        platformId = platform.id,
        platformSlug = platform.slug,
        platformDisplayName = platform.displayName,
        platformShortName = platform.shortName,
        coverPath = cover,
        backgroundPath = background,
        developer = null,
        releaseYear = null,
        genre = null,
        isFavorite = false,
        isDownloaded = true,
        playTimeMinutes = minutes,
        isHidden = hidden
    )

    @Test
    fun `an empty Home gives an empty library with nothing to draw`() {
        val library = tourLibrary(HomeUiState())
        assertEquals(TourLibrary(), library)
        assertEquals(emptyList<Char>(), library.rail)
        QuickMenuOrb.entries.forEach { orb -> assertEquals(emptyList<TourGame>(), quickMenuGames(orb, library)) }
    }

    @Test
    fun `games without a cover come after games with one in sections and recent`() {
        val bare = game(1, "uke-torne [PCSC80003]", cover = null)
        val covered = game(2, "Zelda")
        val library = tourLibrary(HomeUiState(recentGames = listOf(bare, covered)))

        assertEquals(listOf(2L, 1L), library.sections.single().games.map { it.id })
        assertEquals(listOf(2L, 1L), library.recent.map { it.id })
    }

    @Test
    fun `one game fills every demo with that game`() {
        val only = game(1, "Chrono Trigger", minutes = 0)
        val library = tourLibrary(HomeUiState(recentGames = listOf(only)))
        val expected = TourGame(1, "Chrono Trigger", "SNES", "/covers/1.png", 0, backgroundPath = "/backgrounds/1.png")

        assertEquals(listOf(TourSection(R.string.home_breadcrumb_continue, "", listOf(expected))), library.sections)
        assertEquals(listOf(expected), library.games)
        assertEquals(listOf(expected), library.mostPlayed)
        assertEquals(listOf(expected), library.recent)
        assertEquals(listOf(expected), library.favorites)
        assertEquals(listOf('C'), library.rail)
        QuickMenuOrb.entries.forEach { orb -> assertEquals(listOf(expected), quickMenuGames(orb, library)) }
    }

    @Test
    fun `the most recent game carries its background art for the quick panel preview`() {
        val latest = game(1, "Okami", background = "/art/okami.jpg")
        val bare = game(2, "Ico", background = null)
        val library = tourLibrary(HomeUiState(recentGames = listOf(latest, bare)))

        assertEquals("/art/okami.jpg", library.recent.first().backgroundPath)
        assertEquals(null, library.recent.first { it.id == 2L }.backgroundPath)
    }

    @Test
    fun `a full Home gives row sections, a thinned letter list and play time order`() {
        val titles = ('A'..'Z').flatMap { letter -> (1..3).map { "$letter-game $it" } }
        val pool = titles.mapIndexed { index, title ->
            game(index + 1L, title, platform = if (index % 2 == 0) snes else gba, minutes = index)
        }
        val hidden = game(999, "AAA Hidden", hidden = true)
        val state = HomeUiState(
            platforms = listOf(snes, gba),
            recentGames = pool.take(5) + hidden,
            favoriteGames = pool.drop(10).take(3),
            platformItems = pool.drop(20).map { HomeRowItem.Game(it) },
            repairedCoverPaths = mapOf(1L to "/repaired/1.png")
        )
        val library = tourLibrary(state)

        assertTrue(library.games.size <= TOUR_MAX_LIST)
        assertEquals('A', library.rail.first())
        assertTrue(library.rail.last() >= 'Y')
        assertEquals(library.games.sortedWith(compareBy({ it.letter }, { it.title.lowercase() })), library.games)
        assertFalse(library.games.any { it.id == 999L })
        assertEquals("/repaired/1.png", library.games.first { it.id == 1L }.coverPath)

        assertEquals(TOUR_MAX_SHORTLIST, library.mostPlayed.size)
        assertEquals(library.mostPlayed.sortedByDescending { it.playMinutes }, library.mostPlayed)
        assertEquals(pool.maxOf { it.playTimeMinutes }, library.mostPlayed.first().playMinutes)

        assertEquals(
            listOf(R.string.home_breadcrumb_continue, R.string.home_breadcrumb_favorites, null, null),
            library.sections.map { it.labelRes }
        )
        assertEquals(listOf(1L, 2L, 3L, 4L, 5L), library.sections.first().games.map { it.id })
        assertTrue(library.sections.drop(2).all { section -> section.games.size in 1..TOUR_SECTION_COVERS })
        assertTrue(library.sections[2].games.all { it.platform == "SNES" })
        assertTrue(library.sections[3].games.all { it.platform == "GBA" })
    }

    @Test
    fun `a title that starts with a digit files under the other letter, ahead of A`() {
        val library = tourLibrary(HomeUiState(recentGames = listOf(game(1, "Banjo"), game(2, "1942"), game(3, "Alpha"))))
        assertEquals(listOf("1942", "Alpha", "Banjo"), library.games.map { it.title })
        assertEquals(listOf(OTHER_LETTER, 'A', 'B'), library.rail)
    }

    @Test
    fun `the cover grid drops columns rather than overlap covers in a narrow box`() {
        val narrow = coverGridLayout(width = 454f, height = 350f, gap = 12f)
        assertEquals(3, narrow.columns)
        assertEquals(126.75f, narrow.coverWidth, 0.01f)

        val wide = coverGridLayout(width = 590f, height = 380f, gap = 12f)
        assertEquals(4, wide.columns)
        assertEquals(138f, wide.coverWidth, 0.01f)

        val sliver = coverGridLayout(width = 50f, height = 400f, gap = 12f)
        assertEquals(1, sliver.columns)
        assertEquals(50f, sliver.coverWidth, 0.01f)

        val unbounded = coverGridLayout(width = 400f, height = Float.POSITIVE_INFINITY, gap = 12f)
        assertEquals(4, unbounded.columns)
        assertEquals(91f, unbounded.coverWidth, 0.01f)
    }

    @Test
    fun `cover grid tiles always fit both bounds with their gaps`() {
        listOf(300f to 200f, 454f to 350f, 590f to 380f, 800f to 260f, 120f to 600f).forEach { (width, height) ->
            val layout = coverGridLayout(width, height, gap = 12f)
            assertTrue(layout.columns in 1..4)
            assertTrue(layout.coverWidth * layout.columns + 12f * (layout.columns - 1) <= width + 0.01f)
            assertTrue((layout.coverWidth / (3f / 4f)) * 2 + 12f <= height + 0.01f)
        }
    }

    @Test
    fun `thinning keeps order and never exceeds the cap`() {
        val items = (1..100).toList()
        val thin = thinned(items, 40)
        assertTrue(thin.size <= 40)
        assertEquals(1, thin.first())
        assertEquals(thin.sorted(), thin)
        assertEquals(listOf(1, 2, 3), thinned(listOf(1, 2, 3), 40))
        assertEquals(emptyList<Int>(), thinned(emptyList<Int>(), 40))
    }

    @Test
    fun `the rail window keeps the current letter and fits a long rail`() {
        val rail = ('A'..'Z').toList()
        val window = railWindow(rail, 'M')
        assertTrue('M' in window)
        assertTrue(window.size <= rail.size)
        assertEquals(window, railWindow(rail, 'M').sorted())
        assertEquals(listOf('A', 'B'), railWindow(listOf('A', 'B'), 'A'))
        assertEquals('Z', railWindow(rail, 'Z').last())
        assertEquals('A', railWindow(rail, 'A').first())
    }
}
