package com.nendo.argosy.ui.home.sections

import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.domain.model.GridDirection2D
import com.nendo.argosy.domain.model.HomeColumnTheme
import com.nendo.argosy.domain.model.HomeSection
import com.nendo.argosy.domain.model.HomeSectionKey
import com.nendo.argosy.ui.input.GamepadEvent
import com.nendo.argosy.ui.input.InputResult
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeSectionsInputTest {

    private val recent = HomeSection(HomeSectionKey.theme(HomeColumnTheme.CONTINUE))
    private val snes = HomeSection(HomeSectionKey.platform("snes", null), "SNES", "snes")
    private val resting = HomeSectionsEditorState(offered = listOf(recent, snes))
    private var closed = 0

    private fun grid(state: HomeSectionsEditorState): Pair<HomeSectionsGridInput, HomeSectionsEditor> {
        val editor = mockk<HomeSectionsEditor>(relaxed = true)
        every { editor.state } returns MutableStateFlow(state)
        return HomeSectionsGridInput(editor, columns = { 5 }, onDone = { closed++ }) to editor
    }

    @Test
    fun `X waits for a hold on every section, so holding it never swaps one after another`() {
        assertTrue(grid(resting).first.armsHold(GamepadEvent.ContextMenu))
        assertTrue(grid(resting.focusing(1)).first.armsHold(GamepadEvent.ContextMenu))
    }

    @Test
    fun `B puts a lifted section back before it closes the page`() {
        val (holding, editor) = grid(resting.lifted(1)!!)
        assertEquals(InputResult.handled(SoundType.BACK), holding.onBack())
        verify { editor.putBack() }
        assertEquals(0, closed)

        grid(resting).first.onBack()
        assertEquals(1, closed)
    }

    @Test
    fun `the d-pad steps by the columns on screen`() {
        val (handler, editor) = grid(resting)

        handler.onDown()

        verify { editor.stepOnGrid(GridDirection2D.DOWN, 5) }
    }
}
