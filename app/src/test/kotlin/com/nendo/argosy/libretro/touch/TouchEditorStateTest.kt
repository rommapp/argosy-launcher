package com.nendo.argosy.libretro.touch

import android.content.res.Configuration.ORIENTATION_LANDSCAPE
import android.content.res.Configuration.ORIENTATION_PORTRAIT
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.nendo.argosy.data.local.dao.TouchLayoutOverrideDao
import com.nendo.argosy.data.local.entity.HotkeyAction
import com.nendo.argosy.data.local.entity.TouchLayoutOverrideEntity
import com.nendo.argosy.data.repository.TouchLayoutRepository
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TouchEditorStateTest {

    private val rows = mutableMapOf<Pair<String, String>, TouchLayoutOverrideEntity>()
    private val dao = mockk<TouchLayoutOverrideDao> {
        coEvery { get(any(), any()) } answers { rows[firstArg<String>() to secondArg<String>()] }
        coEvery { upsert(any()) } answers {
            val row = firstArg<TouchLayoutOverrideEntity>()
            rows[row.platformSlug to row.orientation] = row
        }
        coEvery { delete(any(), any()) } answers {
            rows.remove(firstArg<String>() to secondArg<String>())
        }
    }
    private val repository = TouchLayoutRepository(dao)
    private val spec = TouchLayoutRegistry.forPlatform("psx").copy(hotkeys = TOUCH_HOTKEY_ACTIONS)
    private val stage = TouchStage(DpSize(1400.dp, 640.dp))

    private suspend fun opened(orientation: Int = ORIENTATION_LANDSCAPE) =
        TouchEditorState(spec, "psx", repository).apply { open(orientation) }

    private fun TouchLayoutDraft.control(kind: TouchControlKind): TouchControl =
        layoutTouchControls(spec, layout, stage).first { it.kind == kind }

    private fun TouchLayoutDraft.resize(kind: TouchControlKind, scale: Float) =
        place(control(kind), GroupPlacement(0.3f, 0.5f, scale))

    @Test
    fun `a resized d-pad and sticks keep their size after a save and a load`() = runTest {
        val state = opened()
        val draft = state.draft(ORIENTATION_LANDSCAPE)!!
        draft.resize(TouchControlKind.DPAD, 1.75f)
        draft.resize(TouchControlKind.LEFT_STICK, 0.5f)
        draft.resize(TouchControlKind.RIGHT_STICK, 2f)
        state.save()

        val reloaded = opened().draft(ORIENTATION_LANDSCAPE)!!
        assertEquals(336.dp, reloaded.control(TouchControlKind.DPAD).size.width)
        assertEquals(104.dp, reloaded.control(TouchControlKind.LEFT_STICK).size.width)
        assertEquals(416.dp, reloaded.control(TouchControlKind.RIGHT_STICK).size.width)
    }

    @Test
    fun `reset takes hotkey buttons and resizing away and clears what was stored`() = runTest {
        val first = opened()
        first.draft(ORIENTATION_LANDSCAPE)!!.apply {
            stage = this@TouchEditorStateTest.stage
            addHotkey(HotkeyAction.FAST_FORWARD, spec)
            resize(TouchControlKind.DPAD, 1.5f)
        }
        first.save()
        assertEquals(1, rows.size)

        val state = opened()
        val draft = state.draft(ORIENTATION_LANDSCAPE)!!
        assertEquals(setOf(HotkeyAction.FAST_FORWARD), draft.layout.hotkeys.keys)
        draft.restoreDefaults()
        assertTrue(state.hasUnsavedChanges)
        state.save()

        assertTrue(rows.isEmpty())
        assertEquals(LayoutDefaults.forOrientation(spec, ORIENTATION_LANDSCAPE), draft.layout)
    }

    @Test
    fun `leaving does not ask when nothing changed`() = runTest {
        var left = 0
        val state = opened()
        state.leave { left++ }
        assertFalse(state.asksToDiscard)
        assertEquals(1, left)
    }

    @Test
    fun `leaving with a change asks first and goes only when it is discarded`() = runTest {
        var left = 0
        val state = opened()
        state.draft(ORIENTATION_LANDSCAPE)!!.resize(TouchControlKind.DPAD, 1.5f)

        state.leave { left++ }
        assertTrue(state.asksToDiscard)
        assertEquals(0, left)

        state.keepEditing()
        assertFalse(state.asksToDiscard)
        assertEquals(0, left)

        state.leave { left++ }
        state.discardAndLeave()
        assertFalse(state.asksToDiscard)
        assertEquals(1, left)
        assertTrue(rows.isEmpty())
    }

    @Test
    fun `leaving after a save does not ask`() = runTest {
        var left = 0
        val state = opened()
        state.draft(ORIENTATION_LANDSCAPE)!!.resize(TouchControlKind.DPAD, 1.5f)
        state.save()
        state.leave { left++ }
        assertEquals(1, left)
    }

    @Test
    fun `turning the preview keeps the changes to the other side and one save stores both`() = runTest {
        val state = opened()
        state.draft(ORIENTATION_LANDSCAPE)!!.resize(TouchControlKind.DPAD, 1.5f)
        state.open(ORIENTATION_PORTRAIT)
        state.draft(ORIENTATION_PORTRAIT)!!.resize(TouchControlKind.DPAD, 0.75f)
        state.open(ORIENTATION_LANDSCAPE)
        assertEquals(1.5f, state.draft(ORIENTATION_LANDSCAPE)!!.layout.placements.getValue(GroupId.DPAD).scale, 0f)

        state.save()
        assertEquals(setOf("psx" to "landscape", "psx" to "portrait"), rows.keys)
        assertFalse(state.hasUnsavedChanges)
    }

    @Test
    fun `an added hotkey button is selected, clear of the others, and can be removed`() = runTest {
        val draft = opened().draft(ORIENTATION_LANDSCAPE)!!
        draft.stage = stage
        TOUCH_HOTKEY_ACTIONS.forEach { draft.addHotkey(it, spec) }
        assertEquals(TOUCH_HOTKEY_ACTIONS.last(), draft.selectedHotkey)
        val controls = layoutTouchControls(spec, draft.layout, stage)
        controls.filter { it.hotkey != null }.forEach { button ->
            controls.filter { it.key != button.key }.forEach { other ->
                assertEquals("${button.key} covers ${other.key}", 0f, button.sharedArea(other), 0f)
            }
        }

        draft.removeSelectedHotkey()
        assertEquals(TOUCH_HOTKEY_ACTIONS.dropLast(1).toSet(), draft.layout.hotkeys.keys)
        assertNull(draft.selectedHotkey)
    }

    @Test
    fun `dragging a hotkey button selects it and dragging another control lets it go`() = runTest {
        val draft = opened().draft(ORIENTATION_LANDSCAPE)!!
        draft.stage = stage
        draft.addHotkey(HotkeyAction.REWIND, spec)
        draft.select(null)
        val button = draft.control(TouchControlKind.HOTKEY)
        draft.place(button, GroupPlacement(0.4f, 0.4f))
        assertEquals(HotkeyAction.REWIND, draft.selectedHotkey)
        draft.resize(TouchControlKind.DPAD, 1f)
        assertNull(draft.selectedHotkey)
    }

    @Test
    fun `hotkey buttons added to a crowded screen each get their own spot`() = runTest {
        val crowded = TouchStage(DpSize(660.dp, 660.dp), sizeScale = 1.4f)
        val draft = opened(ORIENTATION_PORTRAIT).draft(ORIENTATION_PORTRAIT)!!
        draft.stage = crowded
        val added = TOUCH_HOTKEY_ACTIONS.take(4)
        added.forEach { draft.addHotkey(it, spec) }
        assertEquals(4, draft.layout.hotkeys.values.toSet().size)
    }
}
