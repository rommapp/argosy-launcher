package com.nendo.argosy.ui.dualscreen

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
import com.nendo.argosy.ui.components.TileEditMode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class GridEditorChromeTest {

    private val owner = SlotOwner("home")

    private val game = HomeTile(id = 1L, pageIndex = 0, rect = TileRect(0, 0), target = HomeTileTargetRef.Game(9L))

    private val onRemove = CustomGridState(
        tiles = listOf(game),
        page = 0,
        cell = GridCell(0, 0),
        columns = 4,
        rows = 1,
        storedPages = 2,
        editor = GridEditorState(level = EditorLevel.TILE, area = EditorArea.STRIP, cardIndex = Int.MAX_VALUE)
    )

    private val content = CustomGridTileContent(game = null, label = "Ico")

    private val chrome = onRemove.gridEditorChrome(owner, hold = null, focusedContent = null)!!

    private val detail = PresentationSlot.Detail(CompanionDetail(title = "Ico"))

    @Test
    fun `a grid outside edit mode has no controls to draw`() {
        assertNull(onRemove.copy(editor = null).gridEditorChrome(owner, hold = null, focusedContent = content))
    }

    @Test
    fun `the tile level previews the focused tile with what it draws`() {
        val shown = onRemove.gridEditorChrome(owner, hold = null, focusedContent = content)

        assertEquals(GridEditorTilePreview(game, content), shown?.tilePreview)
    }

    @Test
    fun `the page and all pages levels and an empty cell preview nothing`() {
        val page = onRemove.copy(editor = GridEditorState(level = EditorLevel.PAGE))
        val all = onRemove.copy(editor = GridEditorState(level = EditorLevel.ALL))
        val emptyCell = onRemove.copy(cell = GridCell(3, 0))

        listOf(page, all, emptyCell).forEach { state ->
            assertNull(state.gridEditorChrome(owner, hold = null, focusedContent = content)?.tilePreview)
        }
        assertNull(chrome.tilePreview)
    }

    @Test
    fun `the add page stub leaves the strip off below the all pages level`() {
        val stub = onRemove.copy(page = 2)

        assertTrue(chrome.showsStrip)
        assertFalse(stub.gridEditorChrome(owner, hold = null, focusedContent = null)!!.showsStrip)
        assertTrue(
            stub.copy(editor = GridEditorState(level = EditorLevel.ALL))
                .gridEditorChrome(owner, hold = null, focusedContent = null)!!.showsStrip
        )
    }

    @Test
    fun `the controls carry the editor's level, focus and cards`() {
        assertEquals(owner, chrome.owner)
        assertEquals(EditorLevel.TILE, chrome.level)
        assertTrue(chrome.stripFocused)
        assertFalse(chrome.pillFocused)
        assertEquals(onRemove.editorStrip, chrome.cards)
        assertTrue(chrome.showsControls)
        assertTrue(chrome.thumbs.isEmpty())
        assertNull(chrome.picker)
    }

    @Test
    fun `a lifted tile hides the controls`() {
        val lifted = onRemove.copy(editMode = TileEditMode.MOVE).gridEditorChrome(owner, hold = null, focusedContent = null)

        assertFalse(lifted!!.showsControls)
    }

    @Test
    fun `the all pages level carries the page thumbnails`() {
        val all = onRemove.copy(editor = GridEditorState(level = EditorLevel.ALL))
            .gridEditorChrome(owner, hold = null, focusedContent = null)

        assertTrue(all!!.thumbs.isNotEmpty())
    }

    @Test
    fun `a hold shows only while it names the card a held confirm commits`() {
        assertEquals(EditorCardId.REMOVE, onRemove.editorHoldTarget)

        val onTarget = onRemove.gridEditorChrome(owner, GridEditorHold(EditorCardId.REMOVE, startedAtMs = 120L), null)
        val elsewhere = onRemove.gridEditorChrome(owner, GridEditorHold(EditorCardId.WIDTH, startedAtMs = 120L), null)

        assertEquals(120L, onTarget?.holdStartedAtMs)
        assertNull(elsewhere?.holdStartedAtMs)
    }

    @Test
    fun `the editor takes over what Home describes while the second screen is up`() {
        listOf(PresentationSlot.Fallback, detail, PresentationSlot.MediaPlayback("m1")).forEach { slot ->
            val shown = slot.withGridEditor(chrome, presentationUp = true, dualScreen = true, gameActive = false)

            assertEquals(PresentationSlot.GridEditor(chrome), shown)
        }
    }

    @Test
    fun `the editor stays on the edited screen when there is no second screen to take it`() {
        val single = detail.withGridEditor(chrome, presentationUp = true, dualScreen = false, gameActive = false)
        val down = detail.withGridEditor(chrome, presentationUp = false, dualScreen = true, gameActive = false)
        val playing = detail.withGridEditor(chrome, presentationUp = true, dualScreen = true, gameActive = true)

        assertSame(detail, single)
        assertSame(detail, down)
        assertSame(detail, playing)
    }

    @Test
    fun `a slot another surface owns keeps the presentation screen`() {
        val breakdown = PresentationSlot.Breakdown(title = "Time", subtitle = null, rows = emptyList())

        assertSame(breakdown, breakdown.withGridEditor(chrome, presentationUp = true, dualScreen = true, gameActive = false))
    }

    @Test
    fun `no published controls leaves the slot alone`() {
        assertSame(detail, detail.withGridEditor(null, presentationUp = true, dualScreen = true, gameActive = false))
    }

    @Test
    fun `a touch with nothing published goes nowhere`() {
        val hooked = mutableListOf<GridEditorCommand>()
        val relay = GridEditorChromeRelay(onSent = { hooked += it })

        assertFalse(relay.send(GridEditorCommand.DismissPicker))
        assertTrue(hooked.isEmpty())
    }

    @Test
    fun `a touch is tagged with the publishing Home and runs the sent hook`() = runTest(UnconfinedTestDispatcher()) {
        val hooked = mutableListOf<GridEditorCommand>()
        val relay = GridEditorChromeRelay(onSent = { hooked += it })
        val received = mutableListOf<GridEditorTouch>()
        backgroundScope.launch { relay.touches.collect { received += it } }
        relay.publish(chrome)

        assertTrue(relay.send(GridEditorCommand.FocusCard(2)))
        runCurrent()

        assertEquals(listOf(GridEditorTouch(owner, GridEditorCommand.FocusCard(2))), received)
        assertEquals(listOf<GridEditorCommand>(GridEditorCommand.FocusCard(2)), hooked)
    }

    @Test
    fun `only the publishing Home clears the controls`() {
        val relay = GridEditorChromeRelay()
        relay.publish(chrome)

        relay.clear(SlotOwner("other"))
        assertNotNull(relay.chrome.value)

        relay.clear(owner)
        assertNull(relay.chrome.value)
    }
}
