package com.nendo.argosy.ui.home.grid

import android.content.Context
import com.nendo.argosy.domain.model.FeatureTileKind
import com.nendo.argosy.domain.model.GridCell
import com.nendo.argosy.domain.model.HomeTile
import com.nendo.argosy.domain.model.HomeTileTargetRef
import com.nendo.argosy.domain.model.LibraryLinkFilters
import com.nendo.argosy.domain.model.TileRect
import com.nendo.argosy.domain.model.TileStackSource
import com.nendo.argosy.ui.components.AppMenuRow
import com.nendo.argosy.ui.components.CustomGridState
import com.nendo.argosy.ui.components.CustomTileMenuAction
import com.nendo.argosy.ui.components.EditorLevel
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomGridTileScreenMenuTest {

    private val app = HomeTileTargetRef.App("com.example.app")

    private var state = CustomGridState(
        tiles = listOf(HomeTile(id = 1L, pageIndex = 0, rect = TileRect(0, 0), target = app)),
        page = 0,
        cell = GridCell(0, 0),
        columns = 4,
        rows = 4,
        storedPages = 2
    )

    private val launched = mutableListOf<Pair<HomeTileTargetRef, AppMenuRow.OpenOnScreen>>()

    private val openedStacks = mutableListOf<TileStackSource>()

    private val coordinator = CustomGridCoordinator(
        context = mockk<Context>(relaxed = true),
        scope = CoroutineScope(Dispatchers.Unconfined),
        repository = null,
        ownerUserId = { null },
        pickerEntries = { _, _, _ -> emptyList() },
        onOpenOnScreen = { target, screen -> launched += target to screen },
        onOpenStack = { source -> openedStacks += source },
        read = { state },
        write = { transform -> state = transform(state) }
    )

    private val screens = listOf(
        AppMenuRow.OpenOnScreen(displayId = 0, number = 1, screenKey = "a"),
        AppMenuRow.OpenOnScreen(displayId = 4, number = 2, screenKey = "b")
    )

    @Test
    fun `screen rows sit above the edit home row`() {
        coordinator.openMenu(screens)

        assertTrue(state.showMenu)
        assertEquals(screens.size + 1, state.menuEntryCount)
        assertEquals(screens[0], state.menuScreenAt(0))
        assertEquals(CustomTileMenuAction.EDIT_HOME, state.menuActionAt(screens.size))
        assertNull(state.menuActionAt(0))
    }

    @Test
    fun `a tile with no screens opens the menu on edit home alone`() {
        coordinator.openMenu()

        assertTrue(state.showMenu)
        assertEquals(1, state.menuEntryCount)
        assertEquals(CustomTileMenuAction.EDIT_HOME, state.menuActionAt(0))
    }

    @Test
    fun `the menu does not open on an empty slot`() {
        state = state.copy(cell = GridCell(2, 2))

        coordinator.openMenu(screens)

        assertFalse(state.showMenu)
    }

    @Test
    fun `confirming open all on a row opens its full list and leaves edit mode off`() {
        val filters = LibraryLinkFilters()
        val row = HomeTileTargetRef.Feature(FeatureTileKind.LIBRARY_LINK, libraryLink = filters)
        state = state.copy(
            tiles = listOf(HomeTile(id = 1L, pageIndex = 0, rect = TileRect(0, 0), target = row)),
            libraryStackSizes = mapOf(1L to 12)
        )

        coordinator.openMenu()
        coordinator.confirmMenu()

        assertEquals(listOf<TileStackSource>(TileStackSource.LibraryLink(filters)), openedStacks)
        assertFalse(state.showMenu)
        assertNull(state.editor)
    }

    @Test
    fun `confirming a screen row launches the tile there and closes the menu`() {
        coordinator.openMenu(screens)
        coordinator.moveMenuFocus(1)
        coordinator.confirmMenu()

        assertEquals(listOf<Pair<HomeTileTargetRef, AppMenuRow.OpenOnScreen>>(app to screens[1]), launched)
        assertFalse(state.showMenu)
        assertTrue(state.menuScreens.isEmpty())
    }

    @Test
    fun `confirming edit home after the screens enters edit mode at the tile level`() {
        coordinator.openMenu(screens)
        coordinator.moveMenuFocus(screens.size)

        coordinator.confirmMenu()

        assertTrue(launched.isEmpty())
        assertFalse(state.showMenu)
        assertEquals(EditorLevel.TILE, state.editor?.level)
        assertFalse(state.isEditing)
    }
}
