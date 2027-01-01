package com.nendo.argosy.ui.retro

import com.nendo.argosy.domain.model.PatternDrawing
import com.nendo.argosy.domain.model.PatternGrid
import com.nendo.argosy.domain.model.PatternInk
import com.nendo.argosy.domain.model.RetroPattern
import com.nendo.argosy.domain.model.readyMadePatternsFromJson
import com.nendo.argosy.ui.screens.pattern.PatternBrowserState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ReadyMadePatternsTest {

    private val patterns = readyMadePatternsFromJson(File("src/main/assets/ready-made-patterns.json").readText())

    private fun idFor(title: String, series: String? = null) =
        patterns.readyMadeFor(PatternGame(1, title, series, "snes"))?.id

    @Test
    fun `every pattern that comes with the app is drawn and has names to go by`() {
        assertEquals(17, patterns.map { it.id }.toSet().size)
        patterns.forEach { pattern ->
            assertTrue(pattern.id, !pattern.grid.drawing.isBlank)
            assertTrue(pattern.id, pattern.names.isNotEmpty() && pattern.names.all { it == it.lowercase() })
            assertTrue(pattern.id, PatternInk.entries.size >= pattern.grid.drawing.cells.toSet().size)
        }
    }

    @Test
    fun `a game without a series goes by whole words in its title`() {
        assertEquals("zelda", idFor("The Legend of Zelda: Oracle of Ages"))
        assertEquals("pokemon", idFor("Pokémon Crystal"))
        assertEquals("mega-man", idFor("Rockman X"))
        assertNull(idFor("Marionette Handler"))
        assertNull(idFor("Contra"))
    }

    @Test
    fun `a game's series decides over its title`() {
        assertEquals("mario", idFor("Yoshi's Island", "Yoshi, Super Mario"))
        assertNull(idFor("Sonic Wings", "Aero Fighters"))
    }

    @Test
    fun `a game of several franchises takes the one named first in its title, or none`() {
        assertEquals("donkey-kong", idFor("Donkey Kong Country", "Donkey Kong, Mario"))
        assertEquals("mario", idFor("Mario & Sonic at the Olympic Games", "Sonic The Hedgehog, Mario"))
        assertNull(idFor("Super Smash Bros. Melee", "Mario, Kirby, The Legend of Zelda"))
    }

    @Test
    fun `the page steps from the player's patterns over the switch into the ready-made ones`() {
        val own = (1..5).map { RetroPattern("$it", PatternGrid(PatternDrawing.BLANK)) }
        val page = PatternBrowserState(own, patterns, columns = 4)
        fun from(index: Int, dx: Int, dy: Int) = page.copy(focusedIndex = index).beside(dx, dy)

        assertEquals(5, from(3, 0, 1))
        assertEquals(page.switchIndex, from(5, 0, 1))
        assertEquals(4, from(page.switchIndex, 0, -1))
        assertNull(from(page.switchIndex, -1, 0))
        assertEquals(page.switchIndex + 1, from(page.switchIndex, 0, 1))
        assertEquals(page.switchIndex, from(page.switchIndex + 3, 0, -1))
        assertEquals(page.lastIndex, from(page.lastIndex - 3, 0, 1))
        assertNull(from(page.lastIndex, 0, 1))
        assertNull(page.copy(focusedIndex = page.switchIndex, usesReadyMade = false).beside(0, 1))
    }
}
