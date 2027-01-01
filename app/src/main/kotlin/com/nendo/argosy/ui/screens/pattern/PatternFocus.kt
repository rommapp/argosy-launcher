package com.nendo.argosy.ui.screens.pattern

enum class PatternToolButton { PEN, LINE, FILL, MOVE, SHAPE, HALF, BACK, FLIP, INVERT, CLEAR, UNDO, REDO, SMALL_STAMP, LARGE_STAMP }

enum class PatternOption {
    GAME, SERIES, NAME, PLATFORM, PICK, SPACING, OFFSET, CONSOLE, COVER, DARK, LIGHT, DISCARD, DONE;

    /**
     * Whether left and right change it once it is pressed.
     */
    val isValue: Boolean get() = this == SPACING || this == OFFSET
}

/**
 * The rows of the pane beside the canvas, from the top.
 */
val patternOptionRows: List<List<PatternOption>> = listOf(
    listOf(PatternOption.GAME, PatternOption.SERIES),
    listOf(PatternOption.NAME, PatternOption.PLATFORM),
    listOf(PatternOption.PICK),
    listOf(PatternOption.SPACING),
    listOf(PatternOption.OFFSET),
    listOf(PatternOption.CONSOLE, PatternOption.COVER),
    listOf(PatternOption.DARK, PatternOption.LIGHT),
    listOf(PatternOption.DISCARD, PatternOption.DONE)
)

private val tallTools = listOf(
    listOf(PatternToolButton.PEN),
    listOf(PatternToolButton.LINE),
    listOf(PatternToolButton.FILL),
    listOf(PatternToolButton.MOVE),
    listOf(PatternToolButton.SHAPE, PatternToolButton.HALF, PatternToolButton.BACK),
    listOf(PatternToolButton.UNDO, PatternToolButton.REDO),
    listOf(PatternToolButton.FLIP, PatternToolButton.INVERT),
    listOf(PatternToolButton.CLEAR),
    listOf(PatternToolButton.SMALL_STAMP, PatternToolButton.LARGE_STAMP)
)

private val flatTools = listOf(
    listOf(PatternToolButton.PEN, PatternToolButton.LINE, PatternToolButton.FILL, PatternToolButton.MOVE),
    listOf(PatternToolButton.SHAPE, PatternToolButton.HALF, PatternToolButton.BACK, PatternToolButton.CLEAR),
    listOf(PatternToolButton.UNDO, PatternToolButton.REDO, PatternToolButton.FLIP, PatternToolButton.INVERT),
    listOf(PatternToolButton.SMALL_STAMP, PatternToolButton.LARGE_STAMP)
)

/**
 * How the editor is laid out: the tools left of the canvas on a wide screen and under it on any other,
 * and the options at the right, or at the bottom of an upright screen. The stamps follow the tools,
 * [stampColumns] to a row.
 */
enum class PatternLayout(val tools: List<List<PatternToolButton>>, val stampColumns: Int) {
    WIDE(tallTools, 4), SQUARE(flatTools, 7), UPRIGHT(flatTools, 7)
}

enum class PatternMove(val dx: Int, val dy: Int) { UP(0, -1), DOWN(0, 1), LEFT(-1, 0), RIGHT(1, 0) }

sealed interface PatternFocus {
    data object Canvas : PatternFocus
    data class Tool(val button: PatternToolButton) : PatternFocus
    data class Stamp(val index: Int) : PatternFocus
    data class Option(val option: PatternOption) : PatternFocus
}

private val firstTool = PatternFocus.Tool(PatternToolButton.PEN)
private val firstOption = PatternFocus.Option(PatternOption.GAME)

/**
 * The place [move] goes to from this one, or null at an edge of the screen.
 */
fun PatternFocus.after(move: PatternMove, layout: PatternLayout): PatternFocus? = when (this) {
    PatternFocus.Canvas -> fromCanvas(move, layout)
    is PatternFocus.Tool -> fromTool(button, move, layout)
    is PatternFocus.Stamp -> fromStamp(index, move, layout)
    is PatternFocus.Option -> besideIn(patternOptionRows, option, move)?.let(PatternFocus::Option) ?: fromOptions(move, layout)
}

/**
 * The next part of the editor: from the canvas to the tools, the stamps, the options and back.
 */
fun PatternFocus.nextPart(): PatternFocus = when (this) {
    PatternFocus.Canvas -> firstTool
    is PatternFocus.Tool -> PatternFocus.Stamp(0)
    is PatternFocus.Stamp -> firstOption
    is PatternFocus.Option -> PatternFocus.Canvas
}

private fun fromCanvas(move: PatternMove, layout: PatternLayout): PatternFocus? = when (move) {
    PatternMove.LEFT -> firstTool.takeIf { layout == PatternLayout.WIDE }
    PatternMove.RIGHT -> firstOption.takeIf { layout != PatternLayout.UPRIGHT }
    PatternMove.DOWN -> firstTool.takeIf { layout != PatternLayout.WIDE }
    PatternMove.UP -> null
}

private fun fromTool(button: PatternToolButton, move: PatternMove, layout: PatternLayout): PatternFocus? {
    besideIn(layout.tools, button, move)?.let { return PatternFocus.Tool(it) }
    return when (move) {
        PatternMove.DOWN -> PatternFocus.Stamp(layout.tools.last().indexOf(button).coerceAtLeast(0))
        PatternMove.UP -> PatternFocus.Canvas.takeIf { layout != PatternLayout.WIDE }
        PatternMove.RIGHT -> rightOfTools(layout)
        PatternMove.LEFT -> null
    }
}

private fun fromStamp(index: Int, move: PatternMove, layout: PatternLayout): PatternFocus? {
    val columns = layout.stampColumns
    val column = index % columns + move.dx
    val next = index + move.dx + move.dy * columns
    return when {
        column in 0 until columns && next in patternStamps.indices -> PatternFocus.Stamp(next)
        move == PatternMove.UP -> PatternFocus.Tool(layout.tools.last().let { it.getOrElse(index) { _ -> it.last() } })
        move == PatternMove.RIGHT -> rightOfTools(layout)
        move == PatternMove.DOWN -> firstOption.takeIf { layout == PatternLayout.UPRIGHT }
        else -> null
    }
}

private fun rightOfTools(layout: PatternLayout): PatternFocus? = when (layout) {
    PatternLayout.WIDE -> PatternFocus.Canvas
    PatternLayout.SQUARE -> firstOption
    PatternLayout.UPRIGHT -> null
}

private fun fromOptions(move: PatternMove, layout: PatternLayout): PatternFocus? = when (move) {
    PatternMove.LEFT -> PatternFocus.Canvas.takeIf { layout != PatternLayout.UPRIGHT }
    PatternMove.UP -> PatternFocus.Stamp(0).takeIf { layout == PatternLayout.UPRIGHT }
    else -> null
}

private fun <T> besideIn(rows: List<List<T>>, item: T, move: PatternMove): T? {
    val row = rows.indexOfFirst { item in it }
    val column = rows[row].indexOf(item)
    if (move.dy == 0) return rows[row].getOrNull(column + move.dx)
    val next = rows.getOrNull(row + move.dy) ?: return null
    return next.getOrElse(column) { next.last() }
}
