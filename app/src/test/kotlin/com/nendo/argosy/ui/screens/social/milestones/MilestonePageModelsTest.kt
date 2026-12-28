package com.nendo.argosy.ui.screens.social.milestones

import com.nendo.argosy.data.social.milestones.Milestone
import com.nendo.argosy.data.social.milestones.MilestoneList
import com.nendo.argosy.data.social.milestones.MilestoneStep
import com.nendo.argosy.ui.screens.social.NavDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MilestonePageModelsTest {

    private fun milestone(key: String, isEarned: Boolean) =
        Milestone(key, key, "purpose", "", 1, listOf(MilestoneStep(1, 1, isEarned)))

    private val list = MilestoneList(
        milestones = ("abcdefg".map { milestone(it.toString(), isEarned = true) } + "xyz".map { milestone(it.toString(), isEarned = false) }),
        pinned = listOf("c", "a", "b"),
        recent = listOf("g", "f", "e", "d", "c", "b", "a"),
        maxPins = 4
    )
    private val own = MilestonePageState(list = list, ownList = list, isLive = true)

    private fun keys(state: MilestonePageState) = state.sections.map { section -> section.group to section.milestones.joinToString("") { it.key } }

    @Test
    fun `the player's page has pins, the rest and what is left, and a friend's has no pins of its own`() {
        assertEquals(
            listOf(MilestoneGroup.PINNED to "cab", MilestoneGroup.EARNED to "gfed", MilestoneGroup.NOT_EARNED to "xyz"),
            keys(own)
        )
        assertEquals(
            listOf(MilestoneGroup.EARNED to "cabgfed", MilestoneGroup.NOT_EARNED to "xyz"),
            keys(own.copy(isOwn = false))
        )
        assertEquals("c", own.focused?.key)
    }

    @Test
    fun `focus steps through rows of uneven length and stays inside`() {
        val sections = own.sections
        fun from(key: String, direction: NavDirection) = milestoneNeighbor(sections, key, direction, columns = 3)

        assertEquals("a", from("c", NavDirection.RIGHT))
        assertEquals("c", from("c", NavDirection.LEFT))
        assertEquals("b", from("b", NavDirection.RIGHT))
        assertEquals("e", from("b", NavDirection.DOWN))
        assertEquals("d", from("e", NavDirection.DOWN))
        assertEquals("x", from("d", NavDirection.DOWN))
        assertEquals("d", from("z", NavDirection.UP))
        assertEquals("z", from("z", NavDirection.DOWN))
        assertEquals("c", from("c", NavDirection.UP))
        assertEquals("c", from("gone", NavDirection.DOWN))
    }

    @Test
    fun `a lifted pin moves inside the pins and stops at both ends`() {
        assertEquals(listOf("a", "c", "b"), movedPin(listOf("c", "a", "b"), "c", 1))
        assertEquals(listOf("a", "b", "c"), movedPin(listOf("c", "a", "b"), "c", 9))
        assertEquals(listOf("c", "a", "b"), movedPin(listOf("c", "a", "b"), "c", -1))
        assertEquals(listOf("c", "a", "b"), movedPin(listOf("c", "a", "b"), "x", 0))
    }

    @Test
    fun `the page shows the order being tried while a pin is lifted`() {
        val lifted = own.copy(liftedOrder = listOf("a", "c", "b"), focusedKey = "c")

        assertEquals("acb", keys(lifted).first().second)
        assertTrue(lifted.isFocusedPinned)
    }

    @Test
    fun `somebody else's description shows only when the player has earned the same one`() {
        val mine = MilestoneList(listOf(milestone("a", isEarned = true), milestone("b", isEarned = false)))
        val friend = MilestonePageState(isOwn = false, list = list, ownList = mine, isLive = true)

        assertEquals(true, friend.copy(focusedKey = "a").details?.showsPurpose)
        assertEquals(false, friend.copy(focusedKey = "b").details?.showsPurpose)
        assertEquals(false, friend.copy(focusedKey = "c").details?.showsPurpose)
        assertEquals(false, friend.copy(focusedKey = "a", ownList = null).details?.showsPurpose)
    }

    @Test
    fun `the player's own description waits until it is earned`() {
        assertEquals(true, own.copy(focusedKey = "g").details?.showsPurpose)
        assertEquals(false, own.copy(focusedKey = "x").details?.showsPurpose)
    }

    @Test
    fun `pins change only on the player's own page, connected, on an earned one`() {
        assertTrue(own.canPin)
        assertTrue(own.canReorder)
        assertFalse(own.copy(isLive = false).canPin)
        assertFalse(own.copy(isOwn = false).canPin)
        assertFalse(own.copy(focusedKey = "x").canPin)
        assertFalse(own.copy(focusedKey = "g").canReorder)
        assertFalse(own.copy(isDetailOpen = true).canReorder)
        assertFalse(own.copy(list = list.copy(pinned = listOf("c"))).canReorder)
    }

    @Test
    fun `a page without a list has nothing in focus`() {
        assertNull(MilestonePageState().focused)
        assertNull(MilestonePageState().details)
    }

    @Test
    fun `the profile row fills up with the latest and stays short on a small screen`() {
        fun row(cells: Int, isSmall: Boolean) = profileRowMilestones(list, cells, isSmall).joinToString("") { it.key }

        assertEquals("cabgf", row(5, isSmall = false))
        assertEquals("cabgfed", row(9, isSmall = false))
        assertEquals("cabgf", row(6, isSmall = true))
        assertEquals(5, profileRowCells(300f, isSmall = false))
        assertEquals(8, profileRowCells(880f, isSmall = false))
        assertEquals(6, profileRowCells(460f, isSmall = true))
    }
}
