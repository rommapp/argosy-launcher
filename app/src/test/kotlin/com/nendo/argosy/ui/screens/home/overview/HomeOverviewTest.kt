package com.nendo.argosy.ui.screens.home.overview

import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.domain.model.HomeColumnTheme
import com.nendo.argosy.domain.model.HomeLayoutKind
import com.nendo.argosy.domain.model.HomeSectionKey
import com.nendo.argosy.domain.model.HomeSections
import com.nendo.argosy.domain.model.PinnedCollection
import com.nendo.argosy.ui.gamesview.GamesViewDirection
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.home.HomeGameUi
import com.nendo.argosy.ui.screens.home.HomeMediaUi
import com.nendo.argosy.ui.screens.home.HomePlatformUi
import com.nendo.argosy.ui.screens.home.HomeRow
import com.nendo.argosy.ui.screens.home.HomeRowItem
import com.nendo.argosy.ui.screens.home.HomeUiState
import com.nendo.argosy.ui.screens.home.carousel.CarouselFocusRow
import com.nendo.argosy.ui.screens.home.delegates.HomeInputActions
import com.nendo.argosy.ui.screens.home.delegates.HomeInputHandler
import com.nendo.argosy.ui.screens.media.MediaLibraryUi
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeOverviewTest {

    private fun game(id: Long, cover: String? = "/c/$id.webp") = HomeGameUi(
        id = id,
        title = "Game $id",
        platformId = 7,
        platformSlug = "snes",
        platformDisplayName = "SNES",
        platformShortName = "SNES",
        coverPath = cover,
        backgroundPath = null,
        developer = null,
        releaseYear = null,
        genre = null,
        isFavorite = false,
        isDownloaded = true
    )

    private fun media(id: String, poster: String) =
        HomeMediaUi(itemId = id, title = id, subtitle = null, posterUrl = poster)

    private val couch = PinnedCollection.Regular(id = 31, collectionId = 4, displayName = "Couch", displayOrder = 1, gameCount = 9)
    private val couchRow = HomeRow.PinnedRegular(pinId = 31, collectionId = 4, name = "Couch")
    private val recentKey = HomeSectionKey.theme(HomeColumnTheme.CONTINUE)
    private val snesKey = HomeSectionKey.platform("snes", null)
    private val withOverview = HomeSections(order = listOf(HomeSectionKey.OVERVIEW, recentKey))

    private val home = HomeUiState(
        recentGames = listOf(game(1), game(2, cover = null), game(3), game(4), game(5)),
        platforms = listOf(
            HomePlatformUi(5, "snes", "SNES", "SNES", "Super Nintendo", logoPath = null)
        ),
        platformSets = mapOf(snesKey to HomeSectionSet(count = 1820, covers = listOf("/c/a.webp"))),
        pinnedCollections = listOf(couch),
        sections = withOverview,
        currentRow = HomeRow.Overview
    )

    private fun handler(state: HomeUiState, setup: HomeInputActions.() -> Unit = {}): Pair<HomeInputHandler, HomeInputActions> {
        val actions = mockk<HomeInputActions>(relaxed = true)
        every { actions.uiState } returns MutableStateFlow(state)
        actions.setup()
        return HomeInputHandler(actions, true, {}, {}, {}) to actions
    }

    @Test
    fun `Overview stays away until the player shows it, and only where a layout draws it`() {
        assertFalse(HomeRow.Overview in home.copy(sections = HomeSections()).availableRows)
        assertFalse(HomeRow.Overview in home.copy(sections = HomeSections(order = listOf(snesKey))).availableRows)
        assertEquals(HomeRow.Overview, home.availableRows.first())
        assertTrue(HomeRow.Overview in home.copy(layoutKind = HomeLayoutKind.AUTO_GRID).availableRows)
        assertFalse(HomeRow.Overview in home.copy(layoutKind = HomeLayoutKind.COLUMNS).availableRows)
    }

    @Test
    fun `Overview goes with the last section it has a card for`() {
        assertTrue(HomeUiState(sections = withOverview).availableRows.isEmpty())
    }

    @Test
    fun `it has a card for every other section, in Home's order`() {
        listOf(HomeLayoutKind.CAROUSEL, HomeLayoutKind.AUTO_GRID).forEach { layout ->
            val cards = home.copy(layoutKind = layout).currentItems.map { it as HomeRowItem.Section }

            assertEquals(listOf(HomeRow.Continue, HomeRow.Platform(0), couchRow), cards.map { it.row })
            assertEquals(listOf(null, "Super Nintendo", "Couch"), cards.map { it.section.name })
        }
    }

    @Test
    fun `a card counts what its section holds and fans out its first covers`() {
        assertEquals(HomeSectionSet(5, listOf("/c/1.webp", "/c/3.webp", "/c/4.webp")), home.sectionSetOf(recentKey))
        assertEquals(1820, home.sectionSetOf(snesKey)?.count)
        assertNull(home.sectionSetOf(HomeSectionKey.platform("gba", null)))
    }

    @Test
    fun `a collection counts its games before they load`() {
        val key = HomeSectionKey.collection(couch)

        assertEquals(HomeSectionSet(9), home.sectionSetOf(key))
        assertEquals(1, home.copy(pinnedGames = mapOf(31L to listOf(game(8)))).sectionSetOf(key)?.count)
    }

    @Test
    fun `favorites count films with games, and a library its titles`() {
        val state = home.copy(
            isMediaSignedIn = true,
            favoriteGames = listOf(game(1)),
            favoriteMedia = listOf(media("a", "http://a"), media("b", "")),
            mediaLibraries = listOf(MediaLibraryUi("tv", "Shows", itemCount = 12))
        )

        assertEquals(
            HomeSectionSet(3, listOf("/c/1.webp", "http://a"), hasMedia = true),
            state.sectionSetOf(HomeSectionKey.theme(HomeColumnTheme.FAVORITES))
        )
        assertEquals(HomeSectionSet(12, hasMedia = true), state.sectionSetOf(HomeSectionKey.library("tv")))
    }

    @Test
    fun `the d-pad walks the cards and leaves them at the edges`() {
        val (moves, movesActions) = handler(home) { every { moveOnOverview(any()) } returns true }
        assertEquals(InputResult.HANDLED, moves.onDown())
        assertEquals(InputResult.HANDLED, moves.onRight())
        verify { movesActions.moveOnOverview(GamesViewDirection.DOWN) }
        verify { movesActions.moveOnOverview(GamesViewDirection.RIGHT) }

        val (edge, edgeActions) = handler(home) { every { moveOnOverview(any()) } returns false }
        edge.onUp()
        verify { edgeActions.setCarouselRow(CarouselFocusRow.SECTIONS) }
        assertEquals(InputResult.handled(SoundType.BOUNDARY), edge.onLeft())
    }

    @Test
    fun `on the section list the d-pad still changes section`() {
        val (handler, actions) = handler(home.copy(carouselRow = CarouselFocusRow.SECTIONS))

        handler.onRight()

        verify { actions.nextRow() }
        verify(exactly = 0) { actions.moveOnOverview(any()) }
    }

    @Test
    fun `confirm opens the card's section, and the top button and a hold edit`() {
        val (handler, actions) = handler(home.copy(focusedGameIndex = 1))

        handler.onConfirm()
        handler.onSecondaryAction()
        handler.onLongConfirm()

        verify { actions.openOverviewCard(HomeRow.Platform(0)) }
        verify(exactly = 2) { actions.editSections() }
    }

    @Test
    fun `the left button opens the focused card's picture, and only on the cards`() {
        val (handler, actions) = handler(home.copy(focusedGameIndex = 1))
        handler.onContextMenu()
        verify { actions.openCardArt(match { it.key == snesKey }) }

        val (onStrip, stripActions) = handler(home.copy(carouselRow = CarouselFocusRow.SECTIONS))
        onStrip.onContextMenu()
        verify(exactly = 0) { stripActions.openCardArt(any()) }
    }

    @Test
    fun `back from an opened section returns to its card before anything else`() {
        val (handler, actions) = handler(home.copy(currentRow = HomeRow.Continue)) {
            every { returnToOverview() } returns true
        }

        assertEquals(InputResult.handled(SoundType.SECTION_CHANGE), handler.onBack())
        verify(exactly = 0) { actions.focusAppBar() }
    }

    @Test
    fun `only a section opened from a card leads back to it`() {
        val delegate = HomeOverviewDelegate(mockk(), mockk(), mockk(), mockk(), mockk())
        val opened = home.copy(currentRow = HomeRow.Platform(0))
        assertNull(delegate.cardToReturnTo(opened))

        delegate.openedFrom(home.copy(focusedGameIndex = 1), HomeRow.Platform(0))
        assertEquals(1, delegate.cardToReturnTo(opened))
        assertNull(delegate.cardToReturnTo(home.copy(currentRow = HomeRow.Continue)))

        delegate.leftRow()
        assertNull(delegate.cardToReturnTo(opened))
    }
}
