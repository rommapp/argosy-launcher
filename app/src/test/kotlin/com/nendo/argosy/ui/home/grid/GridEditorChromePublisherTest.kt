package com.nendo.argosy.ui.home.grid

import android.content.Context
import com.nendo.argosy.data.repository.HomeTileRepository
import com.nendo.argosy.domain.model.GridCell
import com.nendo.argosy.domain.model.HomeTile
import com.nendo.argosy.domain.model.HomeTileTargetRef
import com.nendo.argosy.domain.model.TileRect
import com.nendo.argosy.ui.components.CustomGridState
import com.nendo.argosy.ui.components.CustomGridTileContent
import com.nendo.argosy.ui.components.EditorArea
import com.nendo.argosy.ui.components.EditorCardId
import com.nendo.argosy.ui.components.EditorLevel
import com.nendo.argosy.ui.components.GridEditorState
import com.nendo.argosy.ui.components.GridPickerKind
import com.nendo.argosy.ui.components.TilePickerCategory
import com.nendo.argosy.ui.components.TilePickerEntry
import com.nendo.argosy.ui.dualscreen.GridEditorChromeRelay
import com.nendo.argosy.ui.dualscreen.GridEditorCommand
import com.nendo.argosy.ui.dualscreen.SlotOwner
import com.nendo.argosy.ui.dualscreen.gridEditorChrome
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class GridEditorChromePublisherTest {

    private val owner = SlotOwner("home")

    private val game = HomeTile(id = 1L, pageIndex = 0, rect = TileRect(0, 0), target = HomeTileTargetRef.Game(9L))

    private val editing = CustomGridState(
        tiles = listOf(game),
        page = 0,
        cell = GridCell(0, 0),
        columns = 4,
        rows = 1,
        storedPages = 2,
        editor = GridEditorState(level = EditorLevel.TILE, area = EditorArea.STRIP, cardIndex = Int.MAX_VALUE)
    )

    private val grid = MutableStateFlow<CustomGridState?>(editing)
    private val focusedContent = MutableStateFlow<CustomGridTileContent?>(null)
    private val relay = GridEditorChromeRelay()
    private val channels = MutableStateFlow<GridEditorChromeRelay?>(relay)
    private val commands = mutableListOf<GridEditorCommand>()

    private fun TestScope.publisher(scope: CoroutineScope = backgroundScope) = GridEditorChromePublisher(
        scope = scope,
        owner = owner,
        grid = grid,
        focusedContent = focusedContent,
        channels = channels,
        onCommand = { commands += it }
    ).also { runCurrent() }

    @Test
    fun `nothing is published until Home is on screen`() = runTest(UnconfinedTestDispatcher()) {
        val publisher = publisher()
        assertNull(relay.chrome.value)

        publisher.show()
        runCurrent()

        assertEquals(editing.gridEditorChrome(owner, hold = null, focusedContent = null), relay.chrome.value)
    }

    @Test
    fun `the focused tile's look reaches the published preview`() = runTest(UnconfinedTestDispatcher()) {
        publisher().show()
        runCurrent()
        assertNull(relay.chrome.value?.tilePreview)

        val content = CustomGridTileContent(game = null, label = "Ico")
        focusedContent.value = content
        runCurrent()

        assertEquals(content, relay.chrome.value?.tilePreview?.content)
    }

    @Test
    fun `leaving edit mode leaves no controls behind`() = runTest(UnconfinedTestDispatcher()) {
        publisher().show()
        runCurrent()

        grid.value = editing.copy(editor = null)
        runCurrent()

        assertNull(relay.chrome.value)
    }

    @Test
    fun `leaving Home withdraws the controls`() = runTest(UnconfinedTestDispatcher()) {
        val publisher = publisher()
        publisher.show()
        runCurrent()

        publisher.hide()
        runCurrent()

        assertNull(relay.chrome.value)
    }

    @Test
    fun `switching Home to another layout withdraws the controls`() = runTest(UnconfinedTestDispatcher()) {
        publisher().show()
        runCurrent()

        grid.value = null
        runCurrent()

        assertNull(relay.chrome.value)
    }

    @Test
    fun `the end of the view model withdraws the controls`() = runTest(UnconfinedTestDispatcher()) {
        val scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler))
        publisher(scope).show()
        runCurrent()
        assertNotNull(relay.chrome.value)

        scope.cancel()
        runCurrent()

        assertNull(relay.chrome.value)
    }

    @Test
    fun `a replaced relay is cleared and the new one carries the controls`() = runTest(UnconfinedTestDispatcher()) {
        publisher().show()
        runCurrent()
        val next = GridEditorChromeRelay()

        channels.value = next
        runCurrent()

        assertNull(relay.chrome.value)
        assertEquals(owner, next.chrome.value?.owner)
    }

    @Test
    fun `a gamepad hold reaches the controls until it ends`() = runTest(UnconfinedTestDispatcher()) {
        val publisher = publisher()
        publisher.show()

        publisher.holdStarted(EditorCardId.REMOVE, atMs = 500L)
        runCurrent()
        assertEquals(500L, relay.chrome.value?.holdStartedAtMs)

        publisher.holdEnded()
        runCurrent()
        assertNull(relay.chrome.value?.holdStartedAtMs)
    }

    @Test
    fun `touches for this Home run and touches for another are ignored`() = runTest(UnconfinedTestDispatcher()) {
        publisher().show()
        runCurrent()

        relay.send(GridEditorCommand.FocusCard(1))
        runCurrent()
        relay.publish(relay.chrome.value!!.copy(owner = SlotOwner("other")))
        relay.send(GridEditorCommand.FocusCard(2))
        runCurrent()

        assertEquals(listOf<GridEditorCommand>(GridEditorCommand.FocusCard(1)), commands)
    }

    private val repository = mockk<HomeTileRepository>(relaxed = true)

    private var state = editing.copy(editor = null)

    private val coordinator = CustomGridCoordinator(
        context = mockk<Context>(relaxed = true),
        scope = CoroutineScope(Dispatchers.Unconfined),
        repository = repository,
        ownerUserId = { null },
        pickerEntries = { category, _, _ ->
            if (category == TilePickerCategory.GAMES) listOf(TilePickerEntry(HomeTileTargetRef.Game(9L), "Ico", "PS2")) else emptyList()
        },
        read = { state },
        write = { transform -> state = transform(state) }
    )

    @Test
    fun `card and level touches drive the editor the way local touches do`() {
        coordinator.editor.enter(EditorLevel.TILE)

        coordinator.runGridEditorCommand(GridEditorCommand.FocusCard(1))
        assertEquals(EditorArea.STRIP, state.editor?.area)
        assertEquals(1, state.editor?.cardIndex)

        coordinator.runGridEditorCommand(GridEditorCommand.SetLevel(EditorLevel.PAGE))
        assertEquals(EditorLevel.PAGE, state.editor?.level)
    }

    @Test
    fun `a destructive touch for a card no longer focused does nothing`() {
        coordinator.editor.enter(EditorLevel.TILE)
        coordinator.runGridEditorCommand(GridEditorCommand.FocusCard(0))

        coordinator.runGridEditorCommand(GridEditorCommand.ConfirmDestructive(EditorCardId.REMOVE))

        assertEquals(listOf(game), state.tiles)
        assertEquals(0, state.editor?.cardIndex)
        assertEquals(EditorArea.STRIP, state.editor?.area)
    }

    @Test
    fun `picker touches pick a source and dismiss`() {
        state = state.copy(cell = GridCell(1, 0))
        coordinator.openPicker()
        assertEquals(GridPickerKind.TILE, state.activePicker)

        coordinator.runGridEditorCommand(
            GridEditorCommand.SelectPickerTab(state.pickerCategories.indexOf(TilePickerCategory.COLLECTIONS))
        )
        assertEquals(TilePickerCategory.COLLECTIONS, state.pickerCategory)

        coordinator.runGridEditorCommand(GridEditorCommand.DismissPicker)
        assertNull(state.activePicker)
    }
}
