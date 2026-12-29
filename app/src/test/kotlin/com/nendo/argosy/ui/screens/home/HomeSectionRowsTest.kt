package com.nendo.argosy.ui.screens.home

import com.nendo.argosy.domain.model.HomeColumnTheme
import com.nendo.argosy.domain.model.HomeLayoutKind
import com.nendo.argosy.domain.model.HomeMediaColumnKind
import com.nendo.argosy.domain.model.HomeSectionGroup
import com.nendo.argosy.domain.model.HomeSectionKey
import com.nendo.argosy.domain.model.HomeSections
import com.nendo.argosy.domain.model.PinnedCollection
import com.nendo.argosy.ui.screens.home.delegates.HomeNavigationDelegate
import com.nendo.argosy.ui.screens.home.delegates.PlatformChangeResult
import com.nendo.argosy.ui.screens.media.MediaLibraryUi
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class HomeSectionRowsTest {

    private fun platform(id: Long, slug: String, fsSlug: String? = null) = HomePlatformUi(
        id = id,
        slug = slug,
        name = slug,
        shortName = slug,
        displayName = slug,
        logoPath = null,
        fsSlug = fsSlug
    )

    private fun game(id: Long) = HomeGameUi(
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
        isFavorite = false,
        isDownloaded = true,
        isRommGame = true,
        isSteamGame = false,
        needsInstall = false
    )

    private val couch = PinnedCollection.Regular(id = 31, collectionId = 4, displayName = "Couch", displayOrder = 1, gameCount = 2)
    private val couchRow = HomeRow.PinnedRegular(pinId = 31, collectionId = 4, name = "Couch")

    private val home = HomeUiState(
        recentGames = listOf(game(1)),
        androidGames = listOf(game(2)),
        platforms = listOf(platform(5, "snes"), platform(6, "gba")),
        pinnedCollections = listOf(couch),
        mediaLibraries = listOf(MediaLibraryUi(libraryId = "tv", name = "Shows", itemCount = 3)),
        isMediaSignedIn = true
    )

    private val recentKey = HomeSectionKey.theme(HomeColumnTheme.CONTINUE)
    private val snesKey = HomeSectionKey.platform("snes", null)

    @Test
    fun `without changes the rows stand in the order they always had`() {
        assertEquals(
            listOf(
                HomeRow.Continue, HomeRow.Android, HomeRow.Platform(0), HomeRow.Platform(1), couchRow,
                HomeRow.MediaLibrary(0), HomeRow.NextUp
            ),
            home.availableRows
        )
    }

    @Test
    fun `rows of every kind follow the player's order`() {
        val order = listOf(
            HomeSectionKey.library("tv"), HomeSectionKey.collection(couch), snesKey, recentKey,
            HomeSectionKey.media(HomeMediaColumnKind.NEXT_UP), HomeSectionKey.platform("gba", null), HomeSectionKey.ANDROID
        )

        assertEquals(
            listOf(
                HomeRow.MediaLibrary(0), couchRow, HomeRow.Platform(0), HomeRow.Continue, HomeRow.NextUp,
                HomeRow.Platform(1), HomeRow.Android
            ),
            home.copy(sections = HomeSections(order = order)).availableRows
        )
    }

    @Test
    fun `every platform hidden takes Android with it`() {
        val hidden = HomeSections(hidden = setOf(HomeSectionKey.everyOf(HomeSectionGroup.PLATFORM)))
        val rows = home.copy(sections = hidden).availableRows

        assertFalse(rows.any { it is HomeRow.Platform || it == HomeRow.Android })
    }

    @Test
    fun `platforms split from one slug are separate sections, and rows that share a key both stay`() {
        val split = home.copy(platforms = listOf(platform(5, "arcade", "cps1"), platform(6, "arcade", "cps2")))
        val shared = home.copy(platforms = listOf(platform(5, "snes"), platform(6, "snes", "snes")))

        assertEquals(
            listOf(HomeRow.Platform(1)),
            split.copy(sections = HomeSections(hidden = setOf(HomeSectionKey.platform("arcade", "cps1"))))
                .availableRows.filterIsInstance<HomeRow.Platform>()
        )
        assertEquals(
            listOf(HomeRow.Platform(0), HomeRow.Platform(1)),
            shared.availableRows.filterIsInstance<HomeRow.Platform>()
        )
    }

    @Test
    fun `when its platform goes away the cursor moves to one that is shown`() {
        val delegate = HomeNavigationDelegate(mockk(relaxed = true), mockk(relaxed = true))
        val state = home.copy(
            layoutKind = HomeLayoutKind.CAROUSEL,
            currentRow = HomeRow.Platform(1),
            sections = HomeSections(hidden = setOf(snesKey))
        )
        val left = listOf(platform(5, "snes"), platform(8, "psx"))

        val result = delegate.reconcilePlatformChange(state, state.platforms, left)

        assertEquals(HomeRow.Platform(1), (result as PlatformChangeResult.StructuralChange).row)
    }

    @Test
    fun `back returns to the player's first section, and nowhere from there`() {
        val delegate = HomeNavigationDelegate(mockk(relaxed = true), mockk(relaxed = true))
        val state = home.copy(currentRow = HomeRow.Continue, sections = HomeSections(order = listOf(snesKey, recentKey)))

        assertEquals(HomeRow.Platform(0), delegate.firstRowToReturnTo(state))
        assertNull(delegate.firstRowToReturnTo(state.copy(currentRow = HomeRow.Platform(0))))
    }

    @Test
    fun `the first platforms to load give way to the section that comes first`() {
        val delegate = HomeNavigationDelegate(mockk(relaxed = true), mockk(relaxed = true))
        val empty = HomeUiState(sections = HomeSections(hidden = setOf(snesKey)))

        val result = delegate.reconcilePlatformChange(empty, emptyList(), home.platforms)

        assertEquals(HomeRow.Platform(1), (result as PlatformChangeResult.Initial).row)
    }
}
