package com.nendo.argosy.ui.screens.pattern

import com.nendo.argosy.domain.model.PatternDrawing
import com.nendo.argosy.domain.model.PatternInk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PatternSketchTest {

    private val start = PatternSketch(cursorX = 0, cursorY = 0)

    private fun shape(isShape: (x: Int, y: Int) -> Boolean) =
        PatternDrawing.of { x, y -> if (isShape(x, y)) PatternInk.SHAPE else PatternInk.BACK }

    private fun PatternDrawing.hasShape(x: Int, y: Int) = this[x, y] == PatternInk.SHAPE

    private fun PatternDrawing.count() = (0 until 32).sumOf { y -> (0 until 32).count { x -> hasShape(x, y) } }

    @Test
    fun `a stroke runs from one press to the next and is undone in one go`() {
        val drawn = start.pressed().step(1, 0).step(1, 0).pressed().step(1, 0)

        assertEquals(3, drawn.drawing.count())
        assertFalse(drawn.isDown)
        assertTrue(drawn.undone().drawing.isBlank)
        assertEquals(drawn.drawing, drawn.undone().redone().drawing)
    }

    @Test
    fun `a line is drawn by its second press`() {
        val started = start.withTool(PatternTool.LINE).pressed().step(0, 1).step(0, 1)

        assertTrue(started.drawing.isBlank)
        assertEquals(3, started.preview.size)
        assertEquals(3, started.pressed().drawing.count())
        assertTrue(started.lifted().pressed().drawing.isBlank)
    }

    @Test
    fun `a fill goes around the edges and stops at the other color`() {
        val wall = PatternSketch(drawing = shape { x, _ -> x == 5 || x == 10 }, cursorX = 0, cursorY = 0)

        val filled = wall.withTool(PatternTool.FILL).pressed()

        assertTrue(filled.drawing.hasShape(31, 31))
        assertFalse(filled.drawing.hasShape(7, 0))
        assertEquals(filled, filled.pressed())
    }

    @Test
    fun `a half fill covers only the color it starts on`() {
        val wall = PatternSketch(drawing = shape { x, _ -> x == 5 || x == 10 }, cursorX = 0, cursorY = 0)

        val filled = wall.withTool(PatternTool.FILL).withInk(PatternInk.HALF).pressed().drawing

        assertEquals(
            listOf(PatternInk.HALF, PatternInk.SHAPE, PatternInk.BACK, PatternInk.SHAPE, PatternInk.HALF),
            listOf(0, 5, 7, 10, 31).map { filled[it, 0] }
        )
    }

    @Test
    fun `the move tool slides the drawing around the edges, and a finger drags it`() {
        val dot = PatternSketch(drawing = shape { x, y -> x == 0 && y == 0 }).withTool(PatternTool.MOVE)

        assertTrue(dot.pressed().step(-1, 0).drawing.hasShape(31, 0))
        assertTrue(dot.touched(10, 10).dragged(13, 12).drawing.hasShape(3, 2))
        assertEquals(dot.drawing, dot.step(-1, 0).drawing)
    }

    @Test
    fun `a stamp starts in the middle, fills what its outline showed and comes off in one go`() {
        val drawn = start.pressed().pressed()

        val held = drawn.withStamp(0)
        val stamped = held.pressed()

        assertEquals(16 to 16, held.cursorX to held.cursorY)
        assertEquals(drawn.drawing, held.drawing)
        assertTrue(held.preview.all { (x, y) -> stamped.drawing.hasShape(x, y) })
        assertEquals(1 + held.preview.size, stamped.drawing.count())
        assertEquals(drawn.drawing, stamped.undone().drawing)
    }

    @Test
    fun `a stamp goes where the cursor is, in the size and color in hand`() {
        val large = start.withStamp(0)
        val small = large.copy(stampScale = 1)

        assertEquals(large.preview.size, 4 * small.preview.size)
        assertEquals(small.preview.map { (x, y) -> x + 1 to y }, small.step(1, 0).preview)
        assertTrue(large.pressed().withInk(PatternInk.BACK).pressed().drawing.isBlank)
    }

    @Test
    fun `a finger slides a stamp around and sets it down when it lifts`() {
        val sliding = start.withStamp(0).touched(10, 10).dragged(20, 20)

        assertTrue(sliding.drawing.isBlank)
        assertEquals(sliding.preview.size, sliding.released().drawing.count())
    }

    @Test
    fun `every stamp has a shape of its own that fits the canvas at every size`() {
        assertEquals(patternStamps.size, patternStamps.distinctBy { it.cells }.size)
        patternStamps.forEach { stamp ->
            assertTrue(stamp.cells.size in 15..225)
            STAMP_SCALES.forEach { scale ->
                val spots = stamp.spots(16, 16, scale)
                assertEquals(spots.size, spots.distinct().size)
            }
        }
    }

    @Test
    fun `a fast finger leaves no gaps`() {
        assertEquals(11, start.touched(0, 0).dragged(10, 0).drawing.count())
    }

    @Test
    fun `the cursor leaves the canvas only between strokes`() {
        assertTrue(start.leaves(-1, 0))
        assertFalse(start.pressed().leaves(-1, 0))
        assertFalse(start.leaves(1, 0))
    }

    @Test
    fun `every button is reachable on every screen and no press leads back to where it came from`() {
        PatternLayout.entries.forEach { layout ->
            val drawers = setOf(PatternFocus.Stamp(0), PatternFocus.Option(PatternOption.GAME)).filter { it.drawerIn(layout) != null }
            val seen = (drawers + PatternFocus.Canvas).toMutableSet()
            val open = ArrayDeque(seen)
            while (open.isNotEmpty()) {
                val from = open.removeFirst()
                PatternMove.entries.mapNotNull { from.after(it, layout) }.forEach { next ->
                    assertTrue("$layout $from", next != from)
                    from.drawerIn(layout)?.let { assertEquals("$layout $from", it, next.drawerIn(layout)) }
                    if (seen.add(next)) open += next
                }
            }
            val all = 1 + (layout.tools.flatten() + stampSizes).distinct().size + patternStamps.size + layout.options.flatten().size
            assertEquals("$layout", all, seen.size)
        }
        assertNull(PatternFocus.Canvas.after(PatternMove.UP, PatternLayout.WIDE))
    }
}
