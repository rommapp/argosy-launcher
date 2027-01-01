package com.nendo.argosy.ui.retro

import androidx.compose.ui.graphics.Color
import com.nendo.argosy.domain.model.PatternColors
import com.nendo.argosy.domain.model.PatternDrawing
import com.nendo.argosy.domain.model.PatternGrid
import com.nendo.argosy.domain.model.PatternInk
import com.nendo.argosy.domain.model.PatternUse
import com.nendo.argosy.domain.model.PatternUseKind
import com.nendo.argosy.domain.model.RetroPattern
import com.nendo.argosy.domain.model.RetroShell
import com.nendo.argosy.domain.model.retroPatternsFromJson
import com.nendo.argosy.domain.model.retroPatternsToJson
import com.nendo.argosy.domain.model.with
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RetroPatternsTest {

    private fun shape(isShape: (x: Int, y: Int) -> Boolean) =
        PatternDrawing.of { x, y -> if (isShape(x, y)) PatternInk.SHAPE else PatternInk.BACK }

    private fun PatternGrid.copyAt(x: Int, y: Int) = spotAt(x, y)?.copy

    private val corner = shape { x, y -> x == 0 && y == 0 }
    private val half = PatternDrawing.of { _, _ -> PatternInk.HALF }
    private val ocarina =PatternGame(7, "The Legend of Zelda: Ocarina of Time", "The Legend of Zelda, Zelda", "n64")

    private fun pattern(id: String, kind: PatternUseKind, key: String) =
        RetroPattern(id, PatternGrid(corner), uses = listOf(PatternUse(kind, key)))

    @Test
    fun `copies repeat at the spacing, overlap when it is tight, and shift on every other row`() {
        val dot = shape { x, y -> x == 0 && y == 0 || x == 20 && y == 0 }
        val tight = PatternGrid(dot, spacing = 16, offset = 50)

        assertEquals(listOf(0, 1, 0), listOf(tight.copyAt(0, 0), tight.copyAt(16, 0), tight.copyAt(32, 0)))
        assertNull(tight.copyAt(1, 0))
        assertEquals(1, tight.copyAt(8, 16))
        assertEquals(tight.copyAt(0, 0), tight.copyAt(20, 0))
        for (y in 0..63) for (x in 0..63) {
            assertEquals(tight.copyAt(x, y), tight.copyAt(x + tight.period, y + tight.period))
        }
    }

    @Test
    fun `at its own size with no offset a pattern tiles as it was drawn`() {
        val grid = PatternGrid(PatternDrawing.of { x, y -> if ((x + y) % 5 == 0) PatternInk.SHAPE else PatternInk.entries[y % 2] })

        for (y in 0..63) for (x in 0..63) {
            assertEquals(grid.drawing[x % 32, y % 32], grid.spotAt(x, y)?.ink ?: PatternInk.BACK)
        }
        assertEquals(0, grid.copyAt(5, 0))
        assertEquals(1, grid.copyAt(37, 0))
    }

    @Test
    fun `a drawing keeps its pixels, and moving it wraps around the edges`() {
        assertEquals(PatternInk.SHAPE, corner[0, 0])
        assertEquals(PatternInk.BACK, corner[1, 0])
        assertEquals(PatternInk.SHAPE, corner.moved(-1, -1)[31, 31])
        assertEquals(corner, corner.moved(5, 3).moved(-5, -3))
        assertEquals(PatternInk.BACK, corner.inverted()[0, 0])
        assertEquals(corner, corner.inverted().inverted())
        assertEquals(half, half.inverted())
        assertFalse(half.isBlank)
        assertTrue(PatternDrawing.BLANK.isBlank)
    }

    @Test
    fun `patterns come back from storage as they were`() {
        val stored = listOf(
            RetroPattern("a", PatternGrid(corner.inverted(), spacing = 20, offset = 75), PatternColors.COVER, listOf(PatternUse(PatternUseKind.GAME, "7", "Ocarina of Time"))),
            pattern("b", PatternUseKind.NAME, "zelda"),
            RetroPattern("c", PatternGrid(half))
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
        val second = RetroPattern("second", PatternGrid(corner))

        val changed = listOf(first, second).with(second.copy(uses = listOf(PatternUse(PatternUseKind.SERIES, "METROID"))))

        assertEquals(listOf("first", "second"), changed.map { it.id })
        assertEquals(listOf(0, 1), changed.map { it.uses.size })
    }

    @Test
    fun `a drawn pattern stands out more in light mode and is unchanged in dark`() {
        val drawing = pattern("a", PatternUseKind.GAME, "7")
        fun contrast(skin: RetroSkin) = luminanceOf(skin.ground) - luminanceOf(skin.pattern)

        listOf("n64", "gba", "nes", null).forEach { platform ->
            val light = pageSkin(platform, RetroShell.MATCH_GAME, isDark = false)
            val dark = pageSkin(platform, RetroShell.MATCH_GAME, isDark = true)

            assertTrue(contrast(light.drawnWith(drawing, null)) > 1.3f * contrast(light))
            assertEquals(dark.pattern, dark.drawnWith(drawing, null).pattern)
        }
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
