package com.nendo.argosy.ui.home.sections

import com.nendo.argosy.domain.model.GridDirection2D
import com.nendo.argosy.domain.model.HomeColumnTheme
import com.nendo.argosy.domain.model.HomeSection
import com.nendo.argosy.domain.model.HomeSectionKey
import com.nendo.argosy.domain.model.HomeSections
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeSectionsEditorStateTest {

    private val recent = HomeSection(HomeSectionKey.theme(HomeColumnTheme.CONTINUE))
    private val snes = HomeSection(HomeSectionKey.platform("snes", null), "SNES", "snes")
    private val gba = HomeSection(HomeSectionKey.platform("gba", null), "GBA", "gba")
    private val psx = HomeSection(HomeSectionKey.platform("psx", null), "PSX", "psx")
    private val couch = HomeSection(HomeSectionKey("collection:1"), "Couch")
    private val offered = listOf(recent, snes, gba, psx, couch)

    private fun editing(vararg hidden: HomeSection, focus: Int = 0) = HomeSectionsEditorState(
        offered = offered,
        sections = HomeSections(hidden = hidden.map { it.key }.toSet()),
        focusedIndex = focus
    )

    @Test
    fun `the cursor counts on from the shown part into the hidden one`() {
        val state = editing(gba, focus = 4)

        assertEquals(listOf(recent, snes, psx, couch), state.shown)
        assertEquals(listOf(gba), state.hidden)
        assertEquals(gba, state.focused)
        assertFalse(state.focusedIsShown)
    }

    @Test
    fun `hiding focuses the next section in the part, or the one before at its end`() {
        assertEquals(gba, editing(focus = 1).swapped()?.focused)

        val last = editing(focus = 4).swapped()
        assertEquals(psx, last?.focused)
        assertEquals(listOf(couch), last?.hidden)
    }

    @Test
    fun `a section comes back to the place it had`() {
        val hidden = editing(focus = 2).swapped()!!
        assertEquals(listOf(recent, snes, psx, couch), hidden.shown)

        val back = hidden.focusing(4).swapped()!!

        assertEquals(offered, back.shown)
        assertEquals(gba, back.focused)
    }

    @Test
    fun `the whole kind goes and comes back together`() {
        val hidden = editing(focus = 2).swapped(wholeKind = true)!!

        assertEquals(listOf(recent, couch), hidden.shown)
        assertEquals(listOf(snes, gba, psx), hidden.hidden)
        assertEquals(couch, hidden.focused)

        assertEquals(offered, hidden.focusing(3).swapped(wholeKind = true)?.shown)
    }

    @Test
    fun `a kind of one section swaps only that section`() {
        assertEquals(listOf(recent), editing(focus = 0).swapped(wholeKind = true)?.hidden)
    }

    @Test
    fun `the last section on Home stays there`() {
        val one = editing(recent, snes, gba, psx, focus = 0)
        val platforms = editing(recent, couch, focus = 0)

        assertNull(one.swapped())
        assertNull(platforms.swapped(wholeKind = true))
        assertNull(one.lifted()!!.heldMovedBy(1))
    }

    @Test
    fun `a lifted section moves step by step through both parts and back`() {
        val lifted = editing(psx, focus = 3).lifted()!!
        assertEquals(couch, lifted.focused)

        val hidden = lifted.heldMovedBy(1)!!
        assertEquals(listOf(recent, snes, gba), hidden.shown)
        assertEquals(listOf(couch, psx), hidden.hidden)
        assertEquals(couch, hidden.focused)

        val bottom = hidden.heldMovedBy(1)!!
        assertEquals(listOf(psx, couch), bottom.hidden)
        assertNull(bottom.heldMovedBy(1))

        val up = bottom.heldMovedBy(-1)!!.heldMovedBy(-1)!!
        assertEquals(listOf(recent, snes, gba, couch), up.shown)
        assertTrue(up.focusedIsShown)
    }

    @Test
    fun `a drop keeps the order, and putting back leaves everything as it was`() {
        val start = editing(focus = 4)
        val moved = start.lifted()!!.heldAt(shown = true, index = 0)!!

        val dropped = moved.dropped()
        assertEquals(listOf(couch, recent, snes, gba, psx), dropped.shown)
        assertEquals(0, dropped.focusedIndex)
        assertFalse(dropped.isHolding)

        val back = moved.putBack()
        assertEquals(offered, back.shown)
        assertEquals(couch, back.focused)
        assertEquals(start.sections, back.sections)
    }

    @Test
    fun `dropped among the hidden ones a section is hidden`() {
        val dropped = editing(psx, focus = 1).lifted()!!.heldAt(shown = false, index = 1)!!.dropped()

        assertEquals(listOf(recent, gba, couch), dropped.shown)
        assertEquals(listOf(psx, snes), dropped.hidden)
    }

    @Test
    fun `a section that leaves the library while lifted is let go`() {
        val state = editing(focus = 1).lifted()!!.withSource(offered - snes)

        assertFalse(state.isHolding)
        assertEquals(listOf(recent, gba, psx, couch), state.shown)
    }

    private fun HomeSectionsEditorState.stepping(vararg directions: GridDirection2D) =
        directions.fold(this) { state, direction -> state.gridStepped(direction, columns = 3) ?: error("stopped at $direction") }

    @Test
    fun `on a grid the cursor crosses from one part to the other in its column`() {
        val state = editing(gba, psx, focus = 1)

        val hidden = state.stepping(GridDirection2D.DOWN)
        assertEquals(psx, hidden.focused)
        assertEquals(snes, hidden.stepping(GridDirection2D.UP).focused)
        assertEquals(gba, editing(gba, psx, focus = 2).stepping(GridDirection2D.RIGHT).focused)
        assertNull(state.gridStepped(GridDirection2D.UP, columns = 3))
        assertNull(editing(focus = 4).gridStepped(GridDirection2D.DOWN, columns = 3))
    }

    @Test
    fun `on a grid a step down to a short row lands on its last section`() {
        assertEquals(couch, editing(focus = 2).stepping(GridDirection2D.DOWN).focused)
    }

    @Test
    fun `on a grid a lifted section goes into the hidden part and back to where Home ends`() {
        val lifted = editing(focus = 3).lifted()!!

        val hidden = lifted.stepping(GridDirection2D.DOWN)
        assertEquals(listOf(psx), hidden.hidden)

        val back = hidden.stepping(GridDirection2D.LEFT)
        assertEquals(listOf(recent, snes, gba, couch, psx), back.shown)
        assertEquals(psx, back.focused)
    }

    @Test
    fun `the Overview alone is not enough to leave on Home`() {
        val overview = HomeSection(HomeSectionKey.OVERVIEW)
        val state = HomeSectionsEditorState(
            offered = listOf(overview, recent, snes),
            sections = HomeSections(order = listOf(overview.key, recent.key), hidden = setOf(snes.key)),
            focusedIndex = 1
        )

        assertEquals(listOf(overview, recent), state.shown)
        assertNull(state.swapped())
        assertNull(state.lifted()!!.heldAt(shown = false, index = 0))
        assertEquals(listOf(recent), state.swapped(index = 0)?.shown)
    }

    @Test
    fun `shoulders jump between the parts that hold something`() {
        assertEquals(4, editing(gba).jumpedToPart(shown = false)?.focusedIndex)
        assertEquals(0, editing(gba, focus = 4).jumpedToPart(shown = true)?.focusedIndex)
        assertNull(editing().jumpedToPart(shown = false))
        assertNull(editing(gba, focus = 2).jumpedToPart(shown = true))
    }
}
