package com.nendo.argosy.ui.screens.doodle

import com.nendo.argosy.ui.primitives.codeEntryFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DoodleSectionNavTest {

    @Test
    fun `avatar mode has no game section`() {
        assertFalse(DoodleSection.GAME in doodleSectionOrder(avatarMode = true))
        assertTrue(DoodleSection.GAME in doodleSectionOrder(avatarMode = false))
        assertEquals(DoodleSection.CANVAS, doodleSectionOrder(avatarMode = false).first())
    }

    @Test
    fun `every section is reachable from the canvas with the d-pad`() {
        for (avatarMode in listOf(false, true)) {
            val reached = mutableSetOf(DoodleSection.CANVAS)
            val queue = ArrayDeque(listOf(DoodleSection.CANVAS))
            while (queue.isNotEmpty()) {
                val section = queue.removeFirst()
                DoodleMove.entries.mapNotNull { doodleSectionNeighbor(section, it, avatarMode) }.forEach {
                    if (reached.add(it)) queue.add(it)
                }
            }
            assertEquals(doodleSectionOrder(avatarMode).toSet(), reached)
        }
    }

    @Test
    fun `the canvas is reachable back from every section`() {
        for (avatarMode in listOf(false, true)) {
            doodleSectionOrder(avatarMode).forEach { start ->
                val seen = mutableSetOf(start)
                val queue = ArrayDeque(listOf(start))
                while (queue.isNotEmpty()) {
                    val section = queue.removeFirst()
                    DoodleMove.entries.mapNotNull { doodleSectionNeighbor(section, it, avatarMode) }.forEach {
                        if (seen.add(it)) queue.add(it)
                    }
                }
                assertTrue("$start cannot reach the canvas", DoodleSection.CANVAS in seen)
            }
        }
    }

    @Test
    fun `size skips the game in avatar mode`() {
        assertEquals(DoodleSection.CLEAR, doodleSectionNeighbor(DoodleSection.SIZE, DoodleMove.DOWN, avatarMode = true))
        assertEquals(DoodleSection.GAME, doodleSectionNeighbor(DoodleSection.SIZE, DoodleMove.DOWN, avatarMode = false))
        assertEquals(DoodleSection.SIZE, doodleSectionNeighbor(DoodleSection.CLEAR, DoodleMove.UP, avatarMode = true))
        assertNull(doodleSectionNeighbor(DoodleSection.TOOL, DoodleMove.LEFT, avatarMode = false))
    }

    @Test
    fun `code entry keeps letters and digits in capitals and refuses an overlong code`() {
        assertEquals("AB12", codeEntryFilter("ab-1 2", 6))
        assertEquals("ABCDEF", codeEntryFilter("abcdef", 6))
        assertNull(codeEntryFilter("abcdefg", 6))
    }
}
