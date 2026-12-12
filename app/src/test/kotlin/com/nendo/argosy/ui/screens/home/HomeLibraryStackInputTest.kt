package com.nendo.argosy.ui.screens.home

import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.domain.model.FeatureTileKind
import com.nendo.argosy.domain.model.HomeLayoutKind
import com.nendo.argosy.domain.model.HomeTile
import com.nendo.argosy.domain.model.HomeTileTargetRef
import com.nendo.argosy.domain.model.LibraryLinkFilters
import com.nendo.argosy.domain.model.TileLook
import com.nendo.argosy.domain.model.TileRect
import com.nendo.argosy.data.model.SourceFilter
import com.nendo.argosy.ui.components.CustomGridState
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.home.delegates.HomeInputActions
import com.nendo.argosy.ui.screens.home.delegates.HomeInputHandler
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Test

private const val TILE_ID = 1L
private const val FIRST_GAME = 5L
private const val SECOND_GAME = 6L
private const val COLLECTION_ID = 9L

class HomeLibraryStackInputTest {

    private val filters = LibraryLinkFilters(source = SourceFilter.FAVORITES)

    private val game = HomeGameUi(
        id = FIRST_GAME,
        title = "Game",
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

    private val libraryLink = HomeTileTargetRef.Feature(kind = FeatureTileKind.LIBRARY_LINK, libraryLink = filters)

    private val collectionStack = HomeTileTargetRef.Collection(
        collectionId = COLLECTION_ID,
        look = TileLook.STACK
    )

    private fun state(engagedIndex: Int?, target: HomeTileTargetRef = libraryLink) = HomeUiState(
        layoutKind = HomeLayoutKind.CUSTOM_GRID,
        customGrid = CustomGridState(
            tiles = listOf(HomeTile(TILE_ID, 0, TileRect(0, 0), target)),
            columns = 4,
            rows = 2,
            libraryStackSizes = mapOf(TILE_ID to 2),
            engagedTileId = engagedIndex?.let { TILE_ID },
            engagedIndex = engagedIndex ?: 0
        ),
        tileStacks = mapOf(TILE_ID to listOf(FIRST_GAME, SECOND_GAME)),
        tileGames = mapOf(FIRST_GAME to game)
    )

    private fun handler(
        state: HomeUiState,
        onGameSelect: (Long) -> Unit = {}
    ): Pair<HomeInputHandler, HomeInputActions> {
        val actions = mockk<HomeInputActions>(relaxed = true)
        every { actions.uiState } returns MutableStateFlow(state)
        return HomeInputHandler(actions, true, onGameSelect, {}, {}) to actions
    }

    @Test
    fun `left and right do nothing to a stack until it is engaged`() {
        val (handler, actions) = handler(state(engagedIndex = null))

        handler.onRight()

        verify(exactly = 0) { actions.stepLibraryStack(any()) }
        verify(exactly = 1) { actions.moveCustomGridFocus(any()) }
    }

    @Test
    fun `an engaged stack takes left and right and sounds the boundary at an end`() {
        val (handler, actions) = handler(state(engagedIndex = 0))
        every { actions.stepLibraryStack(-1) } returns false
        every { actions.stepLibraryStack(1) } returns true

        assertEquals(InputResult.handled(SoundType.BOUNDARY), handler.onLeft())
        assertEquals(InputResult.HANDLED, handler.onRight())
        verify(exactly = 0) { actions.seekEngagedTile(any()) }
    }

    @Test
    fun `confirm on a cover activates that exact game`() {
        val (handler, actions) = handler(state(engagedIndex = 0))

        handler.onConfirm()

        verify(exactly = 1) { actions.activateExactGame(game) }
        verify(exactly = 0) { actions.openTileLibraryLink(any()) }
        verify(exactly = 0) { actions.toggleEngagedPlayback() }
    }

    @Test
    fun `confirm on a cover not yet resolved launches it by id`() {
        val (handler, actions) = handler(state(engagedIndex = 1))

        handler.onConfirm()

        verify(exactly = 1) { actions.launchGame(SECOND_GAME) }
    }

    @Test
    fun `confirm on the all games card lets go and opens the library on the tile filters`() {
        val (handler, actions) = handler(state(engagedIndex = 2))

        handler.onConfirm()

        verify(exactly = 1) { actions.disengageTile() }
        verify(exactly = 1) { actions.openTileLibraryLink(filters) }
        verify(exactly = 0) { actions.activateExactGame(any()) }
    }

    @Test
    fun `confirm on a collection stack's all games card lets go and opens that collection`() {
        val (handler, actions) = handler(state(engagedIndex = 2, target = collectionStack))

        handler.onConfirm()

        verify(exactly = 1) { actions.disengageTile() }
        verify(exactly = 1) { actions.openTileCollection(COLLECTION_ID) }
        verify(exactly = 0) { actions.openTileLibraryLink(any()) }
    }

    @Test
    fun `confirm on a collection stack's cover activates that exact game`() {
        val (handler, actions) = handler(state(engagedIndex = 0, target = collectionStack))

        handler.onConfirm()

        verify(exactly = 1) { actions.activateExactGame(game) }
        verify(exactly = 0) { actions.openTileCollection(any()) }
    }

    @Test
    fun `a held confirm opens the cover on top and falls back to the tile hold on the all games card`() {
        val selected = mutableListOf<Long>()
        val (onCover, coverActions) = handler(state(engagedIndex = 0)) { selected += it }
        onCover.onLongConfirm()
        assertEquals(listOf(FIRST_GAME), selected)
        verify(exactly = 0) { coverActions.holdGridCell() }
        verify(exactly = 0) { coverActions.activateExactGame(any()) }

        val (onAll, actions) = handler(state(engagedIndex = 2)) { selected += it }
        onAll.onLongConfirm()
        assertEquals(listOf(FIRST_GAME), selected)
        verify(exactly = 1) { actions.holdGridCell() }
    }

    @Test
    fun `X runs its game binding on a stacked cover and never opens the stack fullscreen`() {
        val selected = mutableListOf<Long>()
        val (handler, actions) = handler(state(engagedIndex = 0)) { selected += it }

        assertEquals(InputResult.HANDLED, handler.onContextMenu())

        verify(exactly = 1) { actions.toggleFavoriteGame(any()) }
        assertEquals(emptyList<Long>(), selected)
        verify(exactly = 0) { actions.openEngagedFullscreen() }
    }

    @Test
    fun `the bumpers jump an engaged stack instead of turning the page`() {
        val (handler, actions) = handler(state(engagedIndex = 0))
        every { actions.jumpLibraryStack(1) } returns true
        every { actions.jumpLibraryStack(-1) } returns false

        assertEquals(InputResult.HANDLED, handler.onNextSection())
        assertEquals(InputResult.handled(SoundType.BOUNDARY), handler.onPrevSection())
        verify(exactly = 1) { actions.jumpLibraryStack(1) }
        verify(exactly = 1) { actions.jumpLibraryStack(-1) }
        verify(exactly = 0) { actions.turnCustomGridPage(any()) }
    }

    @Test
    fun `the bumpers jump an engaged collection stack too`() {
        val (handler, actions) = handler(state(engagedIndex = 0, target = collectionStack))
        every { actions.jumpLibraryStack(1) } returns true

        assertEquals(InputResult.HANDLED, handler.onNextSection())
        verify(exactly = 1) { actions.jumpLibraryStack(1) }
    }

    @Test
    fun `the bumpers leave a stack alone until it is engaged`() {
        val (handler, actions) = handler(state(engagedIndex = null))

        handler.onNextSection()

        verify(exactly = 0) { actions.jumpLibraryStack(any()) }
    }

    @Test
    fun `back lets go of an engaged stack`() {
        val (handler, actions) = handler(state(engagedIndex = 1))
        every { actions.disengageTile() } returns true

        handler.onBack()

        verify(exactly = 1) { actions.disengageTile() }
    }

    @Test
    fun `up and down leave an engaged stack for the tile above or below`() {
        val (handler, actions) = handler(state(engagedIndex = 1))
        every { actions.moveCustomGridFocus(any()) } returns true

        assertEquals(InputResult.HANDLED, handler.onUp())
        assertEquals(InputResult.HANDLED, handler.onDown())

        verify(exactly = 2) { actions.disengageTile() }
        verify(exactly = 1) { actions.moveCustomGridFocus(com.nendo.argosy.domain.model.GridDirection2D.UP) }
        verify(exactly = 1) { actions.moveCustomGridFocus(com.nendo.argosy.domain.model.GridDirection2D.DOWN) }
        verify(exactly = 0) { actions.stepLibraryStack(any()) }
    }

    @Test
    fun `the top face button opens the full list from the row and from inside it`() {
        val (onRow, rowActions) = handler(state(engagedIndex = null))
        assertEquals(InputResult.HANDLED, onRow.onSecondaryAction())
        verify(exactly = 1) { rowActions.openTileLibraryLink(filters) }

        val (inside, insideActions) = handler(state(engagedIndex = 0, target = collectionStack))
        assertEquals(InputResult.HANDLED, inside.onSecondaryAction())
        verify(exactly = 1) { insideActions.disengageTile() }
        verify(exactly = 1) { insideActions.openTileCollection(COLLECTION_ID) }
    }

    @Test
    fun `the top face button leaves a stack with no games alone`() {
        val empty = state(engagedIndex = null).let {
            it.copy(customGrid = it.customGrid.copy(libraryStackSizes = emptyMap()))
        }
        val (handler, actions) = handler(empty)

        handler.onSecondaryAction()

        verify(exactly = 0) { actions.openTileLibraryLink(any()) }
    }

    @Test
    fun `a held confirm on the row hands the hold to the tile menu`() {
        val selected = mutableListOf<Long>()
        val (handler, actions) = handler(state(engagedIndex = null)) { selected += it }

        handler.onLongConfirm()

        verify(exactly = 1) { actions.holdGridCell() }
        verify(exactly = 0) { actions.enterEditMode(any()) }
        assertEquals(emptyList<Long>(), selected)
    }
}
