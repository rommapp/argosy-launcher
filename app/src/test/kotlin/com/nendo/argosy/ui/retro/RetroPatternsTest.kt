package com.nendo.argosy.ui.retro

import androidx.compose.ui.graphics.Color
import com.nendo.argosy.domain.model.PatternColors
import com.nendo.argosy.domain.model.PatternDrawing
import com.nendo.argosy.domain.model.PatternUse
import com.nendo.argosy.domain.model.PatternUseKind
import com.nendo.argosy.domain.model.RetroPattern
import com.nendo.argosy.domain.model.retroPatternsFromJson
import com.nendo.argosy.domain.model.retroPatternsToJson
import com.nendo.argosy.domain.model.with
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RetroPatternsTest {

    private val corner = PatternDrawing.of { x, y -> x == 0 && y == 0 }
    private val ocarina = PatternGame(7, "The Legend of Zelda: Ocarina of Time", "The Legend of Zelda, Zelda", "n64")

    private fun pattern(id: String, kind: PatternUseKind, key: String) =
        RetroPattern(id, corner, uses = listOf(PatternUse(kind, key)))

    @Test
    fun `a drawing keeps its pixels, and moving it wraps around the edges`() {
        assertTrue(corner[0, 0])
        assertFalse(corner[1, 0])
        assertTrue(corner.moved(-1, -1)[31, 31])
        assertEquals(corner, corner.moved(5, 3).moved(-5, -3))
        assertEquals(corner, corner.inverted().inverted())
        assertTrue(PatternDrawing.BLANK.isBlank)
    }

    @Test
    fun `patterns come back from storage as they were`() {
        val stored = listOf(
            RetroPattern("a", corner.inverted(), PatternColors.COVER, listOf(PatternUse(PatternUseKind.GAME, "7", "Ocarina of Time"))),
            pattern("b", PatternUseKind.NAME, "zelda")
        )

        assertEquals(stored, retroPatternsFromJson(retroPatternsToJson(stored)))
        assertEquals(emptyList<RetroPattern>(), retroPatternsFromJson("not json"))
        assertEquals(emptyList<RetroPattern>(), retroPatternsFromJson("""[{"id":"a","drawing":"xyz"}]"""))
    }

    @Test
    fun `the closest match wins whatever order the patterns are in`() {
        val byCloseness = listOf(
            pattern("game", PatternUseKind.GAME, "7"),
            pattern("long name", PatternUseKind.NAME, "ocarina of time"),
            pattern("name", PatternUseKind.NAME, "zelda"),
            pattern("series", PatternUseKind.SERIES, "the legend of zelda"),
            pattern("platform", PatternUseKind.PLATFORM, "n64")
        )

        byCloseness.indices.forEach { closest ->
            val left = byCloseness.drop(closest)
            assertEquals(left.first(), left.patternFor(ocarina, "n64"))
            assertEquals(left.first(), left.reversed().patternFor(ocarina, "n64"))
        }
        assertNull(byCloseness.patternFor(PatternGame(8, "Contra", null as String?, "nes"), "nes"))
    }

    @Test
    fun `a name matches without its accents, and a page with no game only takes a platform's pattern`() {
        val pokemon = PatternGame(9, "Pokémon Crystal", null as String?, "gbc")
        val patterns = listOf(pattern("name", PatternUseKind.NAME, "POKEMON"), pattern("platform", PatternUseKind.PLATFORM, "gbc"))

        assertEquals("name", patterns.patternFor(pokemon, "gbc")?.id)
        assertEquals("platform", patterns.patternFor(null, "gbc")?.id)
        assertNull(patterns.patternFor(null, null))
    }

    @Test
    fun `giving a pattern something another one had takes it from that one`() {
        val first = pattern("first", PatternUseKind.SERIES, "Metroid")
        val second = RetroPattern("second", corner)

        val changed = listOf(first, second).with(second.copy(uses = listOf(PatternUse(PatternUseKind.SERIES, "METROID"))))

        assertEquals(listOf("first", "second"), changed.map { it.id })
        assertEquals(listOf(0, 1), changed.map { it.uses.size })
    }

    @Test
    fun `the cover's color keeps the console's brightness`() {
        val skin = retroSkinFor("n64")
        val console = pattern("a", PatternUseKind.GAME, "7")
        val cover = console.copy(colors = PatternColors.COVER)

        assertEquals(skin.patternHigh, skin.drawnWith(console, Color.Red).patternHigh)
        assertEquals(skin.patternHigh, skin.drawnWith(cover, null).patternHigh)
        val red = skin.drawnWith(cover, Color.Red)
        assertEquals(luminanceOf(skin.patternHigh), luminanceOf(red.patternHigh), 0.005f)
        assertTrue(red.patternHigh.red > red.patternHigh.blue)
    }
}
