package com.nendo.argosy.ui.screens.pattern

import com.nendo.argosy.domain.model.PatternDrawing
import com.nendo.argosy.domain.model.PatternInk
import com.nendo.argosy.ui.screens.doodle.bresenhamLine

enum class PatternTool { PEN, LINE, FILL, MOVE, STAMP }

private const val MOST_UNDO = 60
private const val LAST = PatternDrawing.SIDE - 1

/**
 * A pattern being drawn. [ink] is the color in hand, and [isDown] holds from the press that starts
 * a stroke, a line or a move to the one that ends it. [lineStart] is where a line began. [stamp] is the
 * place in [patternStamps] of the one in hand, with cells [stampScale] pixels wide.
 */
data class PatternSketch(
    val drawing: PatternDrawing = PatternDrawing.BLANK,
    val cursorX: Int = PatternDrawing.SIDE / 2,
    val cursorY: Int = PatternDrawing.SIDE / 2,
    val tool: PatternTool = PatternTool.PEN,
    val ink: PatternInk = PatternInk.SHAPE,
    val isDown: Boolean = false,
    val lineStart: Pair<Int, Int>? = null,
    val stamp: Int = 0,
    val stampScale: Int = STAMP_SCALES.last(),
    val undo: List<PatternDrawing> = emptyList(),
    val redo: List<PatternDrawing> = emptyList()
) {
    private val cursor: Pair<Int, Int> get() = cursorX to cursorY

    private val stampSpots: List<Pair<Int, Int>> get() = patternStamps[stamp].spots(cursorX, cursorY, stampScale)

    /**
     * What the next press would paint: the rest of a line, or the stamp in hand.
     */
    val preview: List<Pair<Int, Int>>
        get() = when {
            tool == PatternTool.STAMP -> stampSpots
            else -> lineStart?.let { (x, y) -> bresenhamLine(x, y, cursorX, cursorY) }.orEmpty()
        }

    fun withTool(tool: PatternTool): PatternSketch = lifted().copy(tool = tool)

    fun withInk(ink: PatternInk): PatternSketch = copy(ink = ink)

    /**
     * The stamp at [index] in hand, over the middle of the canvas.
     */
    fun withStamp(index: Int): PatternSketch = withTool(PatternTool.STAMP)
        .copy(stamp = index, cursorX = PatternDrawing.SIDE / 2, cursorY = PatternDrawing.SIDE / 2)

    /**
     * Whether a step of [dx] and [dy] would take the cursor off the canvas. None does while a stroke
     * is under way.
     */
    fun leaves(dx: Int, dy: Int): Boolean =
        !isDown && (cursorX + dx !in 0..LAST || cursorY + dy !in 0..LAST)

    fun step(dx: Int, dy: Int): PatternSketch {
        if (tool == PatternTool.MOVE && isDown) return copy(drawing = drawing.moved(dx, dy))
        return at((cursorX + dx).coerceIn(0, LAST), (cursorY + dy).coerceIn(0, LAST))
    }

    private fun at(x: Int, y: Int): PatternSketch {
        val there = copy(cursorX = x, cursorY = y)
        return if (tool == PatternTool.PEN && isDown) there.painted() else there
    }

    private fun painted(): PatternSketch = copy(drawing = drawing.painted(listOf(cursor), ink))

    /**
     * The confirm button on the canvas.
     */
    fun pressed(): PatternSketch = when {
        isDown && tool == PatternTool.LINE -> kept().copy(drawing = drawing.painted(preview, ink)).lifted()
        isDown -> lifted()
        tool == PatternTool.PEN -> kept().copy(isDown = true).painted()
        tool == PatternTool.LINE -> copy(isDown = true, lineStart = cursor)
        tool == PatternTool.FILL -> changed { filled(cursorX, cursorY, ink) }
        tool == PatternTool.STAMP -> changed { painted(stampSpots, ink) }
        else -> kept().copy(isDown = true)
    }

    fun lifted(): PatternSketch = copy(isDown = false, lineStart = null)

    /**
     * A finger down at [x] and [y]. A stamp only follows it there.
     */
    fun touched(x: Int, y: Int): PatternSketch {
        val there = (if (tool == PatternTool.PEN) lifted() else this).copy(cursorX = x, cursorY = y)
        return if (tool == PatternTool.STAMP) there else there.pressed()
    }

    /**
     * The finger off the canvas. It sets a stamp down and ends a stroke, and a line stays open for the
     * tap that ends it.
     */
    fun released(): PatternSketch = when (tool) {
        PatternTool.STAMP -> pressed()
        PatternTool.LINE -> this
        else -> lifted()
    }

    /**
     * A finger sliding to [x] and [y].
     */
    fun dragged(x: Int, y: Int): PatternSketch = when {
        tool == PatternTool.MOVE && isDown ->
            copy(drawing = drawing.moved(x - cursorX, y - cursorY), cursorX = x, cursorY = y)
        tool == PatternTool.PEN && isDown ->
            copy(drawing = drawing.painted(bresenhamLine(cursorX, cursorY, x, y), ink), cursorX = x, cursorY = y)
        else -> copy(cursorX = x, cursorY = y)
    }

    fun inverted(): PatternSketch = changed { inverted() }

    fun flipped(): PatternSketch = changed { mirrored() }

    fun cleared(): PatternSketch = changed { PatternDrawing.BLANK }

    private fun changed(change: PatternDrawing.() -> PatternDrawing): PatternSketch {
        val next = drawing.change()
        return if (next == drawing) this else kept().copy(drawing = next)
    }

    private fun kept(): PatternSketch = copy(undo = (undo + drawing).takeLast(MOST_UNDO), redo = emptyList())

    fun undone(): PatternSketch {
        val last = undo.lastOrNull() ?: return this
        return lifted().copy(drawing = last, undo = undo.dropLast(1), redo = redo + drawing)
    }

    fun redone(): PatternSketch {
        val next = redo.lastOrNull() ?: return this
        return lifted().copy(drawing = next, redo = redo.dropLast(1), undo = undo + drawing)
    }
}
