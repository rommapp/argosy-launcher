package com.nendo.argosy.ui.home.grid

import android.content.Context
import com.nendo.argosy.R
import com.nendo.argosy.data.model.SortOption
import com.nendo.argosy.data.repository.HomeTileRepository
import com.nendo.argosy.domain.model.FeatureTileKind
import com.nendo.argosy.domain.model.GridCell
import com.nendo.argosy.domain.model.HomeTile
import com.nendo.argosy.domain.model.HomeTileTargetRef
import com.nendo.argosy.domain.model.LibraryLinkFilters
import com.nendo.argosy.domain.model.RandomTileFilters
import com.nendo.argosy.domain.model.TileRect
import com.nendo.argosy.ui.components.CustomGridState
import com.nendo.argosy.ui.components.EditorLevel
import com.nendo.argosy.ui.components.FeatureFilterOptions
import com.nendo.argosy.ui.components.FeatureSetupOption
import com.nendo.argosy.ui.components.GridPickerKind
import com.nendo.argosy.ui.components.TileEditMode
import com.nendo.argosy.ui.components.TileFilterRow
import com.nendo.argosy.ui.components.TilePickerAction
import com.nendo.argosy.ui.components.TilePickerCategory
import com.nendo.argosy.ui.components.TilePickerEntry
import com.nendo.argosy.ui.components.TilePickerPurpose
import com.nendo.argosy.ui.components.pickerUi
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GridPickerControllerTest {

    private val repository = mockk<HomeTileRepository>(relaxed = true).also {
        coEvery { it.place(any(), any(), any(), any(), any(), any()) } returns PLACED_ID
    }

    private val gameRow = TilePickerEntry(HomeTileTargetRef.Game(9L), "Ico", "PS2")
    private val randomRow = TilePickerEntry(HomeTileTargetRef.Feature(FeatureTileKind.RANDOM_GAME), "Random", "")
    private val raRow = TilePickerEntry(HomeTileTargetRef.Feature(FeatureTileKind.RA_SUMMARY), "RA", "")
    private val linkRow = TilePickerEntry(
        HomeTileTargetRef.Feature(FeatureTileKind.LIBRARY_LINK, libraryLink = LibraryLinkFilters()),
        "Library",
        ""
    )
    private val raGameRow = TilePickerEntry(HomeTileTargetRef.Game(31L), "Metroid", "GBA")

    private var state = CustomGridState(
        page = 0,
        cell = GridCell(1, 0),
        columns = 4,
        rows = 2,
        storedPages = 1
    )

    private val context = mockk<Context>(relaxed = true).also {
        every { it.getString(R.string.ui_folder_default_name) } returns DEFAULT_FOLDER_NAME
    }

    private val coordinator = CustomGridCoordinator(
        context = context,
        scope = CoroutineScope(Dispatchers.Unconfined),
        repository = repository,
        ownerUserId = { null },
        pickerEntries = { category, _, _ ->
            when (category) {
                TilePickerCategory.FEATURES -> listOf(randomRow, raRow, linkRow)
                TilePickerCategory.GAMES -> listOf(gameRow)
                else -> emptyList()
            }
        },
        featureFilterOptions = {
            FeatureFilterOptions(
                platforms = listOf(FeatureSetupOption(3L, "SNES"), FeatureSetupOption(4L, "GBA")),
                genres = listOf("RPG")
            )
        },
        raGamePickerEntries = { listOf(raGameRow) },
        read = { state },
        write = { transform -> state = transform(state) }
    )

    private val pickers = coordinator.pickers

    @Test
    fun `adding outside edit mode enters edit mode with the picker open on games`() {
        coordinator.openPicker()

        assertEquals(EditorLevel.TILE, state.editor?.level)
        assertEquals(GridPickerKind.TILE, state.activePicker)
        assertEquals(TilePickerCategory.GAMES, state.pickerCategory)
    }

    @Test
    fun `up past the search field reaches the tabs, where left and right change source`() {
        coordinator.openPicker()
        pickers.move(-1)
        assertTrue(state.pickerSearchFocused)

        assertTrue(pickers.move(-1))
        assertTrue(state.pickerTabsFocused)
        assertFalse(pickers.move(-1))

        assertTrue(pickers.moveSideways(1))
        assertEquals(TilePickerCategory.COLLECTIONS, state.pickerCategory)
        assertTrue(state.pickerTabsFocused)

        pickers.move(1)
        assertFalse(state.pickerTabsFocused)
        assertTrue(state.pickerSearchFocused)
    }

    @Test
    fun `left and right do nothing while the list holds the cursor`() {
        coordinator.openPicker()

        assertFalse(pickers.moveSideways(1))
        assertEquals(TilePickerCategory.GAMES, state.pickerCategory)
    }

    @Test
    fun `the bumpers and a tapped tab change source and reset the cursor`() {
        coordinator.openPicker()
        pickers.cycleTab(-1)
        assertEquals(state.pickerCategories.last(), state.pickerCategory)

        pickers.selectTab(state.pickerCategories.indexOf(TilePickerCategory.GAMES))
        assertEquals(TilePickerCategory.GAMES, state.pickerCategory)
        assertEquals(0, state.pickerFocusIndex)
    }

    @Test
    fun `back leaves the picker without placing anything`() {
        coordinator.openPicker()
        pickers.back()

        assertNull(state.activePicker)
        coVerify(exactly = 0) { repository.place(any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun `a game arrives on the cursor's cell held`() {
        coordinator.openPicker()
        pickers.confirm()

        coVerify { repository.place(any(), any(), 0, TileRect(1, 0), HomeTileTargetRef.Game(9L), any()) }
        assertNull(state.activePicker)
        assertEquals(TileEditMode.MOVE, state.editMode)
        assertEquals(PLACED_ID, state.editingTileId)
        assertNull(state.editingRect)
    }

    @Test
    fun `feature tiles are placed with their defaults and no setup`() {
        coordinator.openPicker()
        coordinator.setPickerCategory(TilePickerCategory.FEATURES)
        pickers.selectRow(state.pickerEntries.indexOf(randomRow))

        coVerify {
            repository.place(
                any(),
                any(),
                any(),
                any(),
                HomeTileTargetRef.Feature(FeatureTileKind.RANDOM_GAME, filters = RandomTileFilters()),
                any()
            )
        }
        assertEquals(PLACED_ID, state.editingTileId)
    }

    @Test
    fun `the features tab leads with the new folder row`() {
        coordinator.openPicker()
        coordinator.setPickerCategory(TilePickerCategory.FEATURES)

        val lead = state.pickerEntries.first()
        assertEquals(HomeTileTargetRef.Folder(name = ""), lead.target)
        assertEquals(TilePickerAction.PLACE, lead.action)
        assertEquals(lead.key, state.pickerUi()?.rows?.first()?.key)
        assertEquals(1, state.pickerEntries.count { it.target == HomeTileTargetRef.Folder(name = "") })
    }

    @Test
    fun `no other tab offers the new folder row`() {
        coordinator.openPicker()

        state.pickerCategories.filter { it != TilePickerCategory.FEATURES }.forEach { category ->
            coordinator.setPickerCategory(category)
            assertTrue(state.pickerEntries.none { it.target is HomeTileTargetRef.Folder })
        }
    }

    @Test
    fun `a new folder arrives empty under the default name on the cursor's cell, held`() {
        coordinator.openPicker()
        coordinator.setPickerCategory(TilePickerCategory.FEATURES)
        pickers.selectRow(0)

        coVerify {
            repository.place(
                any(),
                any(),
                0,
                TileRect(1, 0),
                HomeTileTargetRef.Folder(name = DEFAULT_FOLDER_NAME),
                emptyList()
            )
        }
        coVerify(exactly = 0) { repository.moveIntoFolder(any(), any()) }
        assertNull(state.activePicker)
        assertEquals(TileEditMode.MOVE, state.editMode)
        assertEquals(PLACED_ID, state.editingTileId)
    }

    @Test
    fun `an auto folder keeps its rule under the same default name`() {
        coordinator.openPicker()
        coordinator.setPickerCategory(TilePickerCategory.FEATURES)
        pickers.selectRow(state.pickerEntries.indexOfFirst { (it.target as? HomeTileTargetRef.Folder)?.rule != null })

        coVerify {
            repository.place(
                any(),
                any(),
                any(),
                any(),
                HomeTileTargetRef.Folder(name = DEFAULT_FOLDER_NAME, rule = LibraryLinkFilters()),
                any()
            )
        }
    }

    @Test
    fun `a library link defaults to every game sorted by title`() {
        coordinator.openPicker()
        coordinator.setPickerCategory(TilePickerCategory.FEATURES)
        pickers.selectRow(state.pickerEntries.indexOf(linkRow))

        coVerify {
            repository.place(
                any(),
                any(),
                any(),
                any(),
                match { (it as HomeTileTargetRef.Feature).libraryLink?.sort?.option == SortOption.TITLE },
                any()
            )
        }
    }

    @Test
    fun `following a game opens the game list, and the pick arrives held`() {
        coordinator.openPicker()
        coordinator.setPickerCategory(TilePickerCategory.FEATURES)
        val track = state.pickerEntries.indexOfFirst { it.action == TilePickerAction.TRACK_RA_GAME }
        assertEquals(state.pickerEntries.indexOf(raRow) + 1, track)

        pickers.selectRow(track)
        assertEquals(TilePickerPurpose.TRACK_RA_GAME, state.pickerPurpose)
        assertEquals(listOf(raGameRow), state.pickerEntries)

        pickers.confirm()
        coVerify {
            repository.place(
                any(),
                any(),
                any(),
                any(),
                HomeTileTargetRef.Feature(FeatureTileKind.RA_SUMMARY, pickedGameId = 31L),
                any()
            )
        }
        assertEquals(PLACED_ID, state.editingTileId)
    }

    @Test
    fun `back from a new tile's game list returns to the features tab`() {
        coordinator.openPicker()
        coordinator.setPickerCategory(TilePickerCategory.FEATURES)
        pickers.selectRow(state.pickerEntries.indexOfFirst { it.action == TilePickerAction.TRACK_RA_GAME })

        pickers.back()

        assertEquals(TilePickerPurpose.PLACE, state.pickerPurpose)
        assertEquals(TilePickerCategory.FEATURES, state.pickerCategory)
        assertEquals(GridPickerKind.TILE, state.activePicker)
    }

    @Test
    fun `a filter list ticks in place and stores only on done`() {
        val link = HomeTile(
            id = 5L,
            pageIndex = 0,
            rect = TileRect(1, 0),
            target = HomeTileTargetRef.Feature(FeatureTileKind.LIBRARY_LINK, libraryLink = LibraryLinkFilters())
        )
        state = state.copy(tiles = listOf(link))
        coordinator.editor.enter(EditorLevel.TILE)
        coordinator.filters.openPicker(TileFilterRow.PLATFORMS)

        assertEquals(GridPickerKind.FILTER, state.activePicker)
        assertEquals(3, state.pickerUi()?.rows?.size)
        pickers.move(1)
        pickers.confirm()
        assertEquals(setOf("3"), state.filterPicker?.selected)
        coVerify(exactly = 0) { repository.retarget(any(), any(), any()) }

        pickers.selectRow(0)

        assertNull(state.filterPicker)
        val stored = state.tiles.single().target as HomeTileTargetRef.Feature
        assertEquals(setOf(3L), stored.libraryLink?.platformIds)
        coVerify { repository.retarget(5L, stored, any()) }
    }

    @Test
    fun `back from a filter list keeps the stored filters`() {
        val link = HomeTile(
            id = 5L,
            pageIndex = 0,
            rect = TileRect(1, 0),
            target = HomeTileTargetRef.Feature(FeatureTileKind.LIBRARY_LINK, libraryLink = LibraryLinkFilters())
        )
        state = state.copy(tiles = listOf(link))
        coordinator.editor.enter(EditorLevel.TILE)
        coordinator.filters.openPicker(TileFilterRow.PLATFORMS)
        pickers.selectRow(1)

        pickers.back()

        assertNull(state.filterPicker)
        assertEquals(link.target, state.tiles.single().target)
        coVerify(exactly = 0) { repository.retarget(any(), any(), any()) }
    }

    @Test
    fun `the retroachievements mode card opens the game list for that tile`() {
        val ra = HomeTile(
            id = 6L,
            pageIndex = 0,
            rect = TileRect(1, 0),
            target = HomeTileTargetRef.Feature(FeatureTileKind.RA_SUMMARY)
        )
        state = state.copy(tiles = listOf(ra))
        coordinator.editor.enter(EditorLevel.TILE)
        coordinator.chooseRaGame()

        assertEquals(TilePickerPurpose.TRACK_RA_GAME, state.pickerPurpose)
        assertEquals(6L, state.pickerTileId)
        pickers.confirm()

        assertEquals(31L, (state.tiles.single().target as HomeTileTargetRef.Feature).pickedGameId)
        coVerify(exactly = 0) { repository.place(any(), any(), any(), any(), any(), any()) }
        assertNull(state.activePicker)
    }

    private companion object {
        const val PLACED_ID = 42L
        const val DEFAULT_FOLDER_NAME = "Folder"
    }
}
