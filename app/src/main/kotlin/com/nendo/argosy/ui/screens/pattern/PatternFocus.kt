package com.nendo.argosy.ui.screens.pattern

enum class PatternToolButton {
    PEN, LINE, FILL, MOVE, SHAPE, HALF, BACK, FLIP, INVERT, CLEAR, UNDO, REDO, SMALL_STAMP, LARGE_STAMP, STAMPS, OPTIONS, DISCARD, DONE
}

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

internal val stampSizes = listOf(PatternToolButton.SMALL_STAMP, PatternToolButton.LARGE_STAMP)

private val compactTools = listOf(
    listOf(PatternToolButton.PEN, PatternToolButton.LINE),
    listOf(PatternToolButton.FILL, PatternToolButton.MOVE),
    listOf(PatternToolButton.SHAPE, PatternToolButton.HALF, PatternToolButton.BACK),
    listOf(PatternToolButton.UNDO, PatternToolButton.REDO),
    listOf(PatternToolButton.FLIP, PatternToolButton.INVERT),
    listOf(PatternToolButton.CLEAR),
    listOf(PatternToolButton.STAMPS),
    listOf(PatternToolButton.OPTIONS),
    listOf(PatternToolButton.DISCARD, PatternToolButton.DONE)
)

/**
 * How the editor is laid out. The tools are left of the canvas on a [WIDE] screen, and under it on an
 * [UPRIGHT] one and on a [SPLIT] one, whose sample is on another screen. A [COMPACT] screen has them
 * right of the canvas, with the stamps and the options each in a [PatternDrawer]. [stampColumns] is how
 * many stamps are in a row.
 */
enum class PatternLayout(val tools: List<List<PatternToolButton>>, val stampColumns: Int) {
    WIDE(tallTools, 4), COMPACT(compactTools, 6), SPLIT(flatTools, 10), UPRIGHT(flatTools, 7);

    val options: List<List<PatternOption>>
        get() = if (this == COMPACT) patternOptionRows.dropLast(1) else patternOptionRows
}

/**
 * A part of the editor that covers the canvas while it has the focus, and the button that opens it.
 */
enum class PatternDrawer(val opener: PatternToolButton) { STAMPS(PatternToolButton.STAMPS), OPTIONS(PatternToolButton.OPTIONS) }

fun PatternFocus.drawerIn(layout: PatternLayout): PatternDrawer? = when {
    layout != PatternLayout.COMPACT -> null
    this is PatternFocus.Option -> PatternDrawer.OPTIONS
    this is PatternFocus.Stamp || this is PatternFocus.Tool && button in stampSizes -> PatternDrawer.STAMPS
    else -> null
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
    is PatternFocus.Tool -> if (layout == PatternLayout.COMPACT) fromCompactTool(button, move) else fromTool(button, move, layout)
    is PatternFocus.Stamp -> fromStamp(index, move, layout)
    is PatternFocus.Option -> besideIn(layout.options, option, move)?.let(PatternFocus::Option) ?: fromOptions(move, layout)
}

private fun fromCompactTool(button: PatternToolButton, move: PatternMove): PatternFocus? {
    val isInDrawer = button in stampSizes
    val rows = if (isInDrawer) listOf(stampSizes) else PatternLayout.COMPACT.tools
    return besideIn(rows, button, move)?.let(PatternFocus::Tool) ?: when {
        isInDrawer -> PatternFocus.Stamp(stampSizes.indexOf(button) * PatternLayout.COMPACT.stampColumns / 2)
            .takeIf { move == PatternMove.DOWN }
        else -> PatternFocus.Canvas.takeIf { move == PatternMove.LEFT }
    }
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
    PatternMove.RIGHT -> when (layout) {
        PatternLayout.COMPACT -> firstTool
        PatternLayout.UPRIGHT -> null
        else -> firstOption
    }
    PatternMove.DOWN -> firstTool.takeIf { layout == PatternLayout.SPLIT || layout == PatternLayout.UPRIGHT }
    PatternMove.UP -> null
}

private fun fromTool(button: PatternToolButton, move: PatternMove, layout: PatternLayout): PatternFocus? {
    besideIn(layout.tools, button, move)?.let { return PatternFocus.Tool(it) }
    return when (move) {
        PatternMove.DOWN ->
            PatternFocus.Stamp(layout.tools.last().indexOf(button).coerceAtLeast(0)).takeIf { layout != PatternLayout.SPLIT }
        PatternMove.UP -> PatternFocus.Canvas.takeIf { layout != PatternLayout.WIDE }
        PatternMove.RIGHT -> if (layout == PatternLayout.SPLIT) stampBeside(button, layout) else canvasRightOf(layout)
        PatternMove.LEFT -> null
    }
}

private fun stampBeside(button: PatternToolButton, layout: PatternLayout): PatternFocus {
    val row = layout.tools.indexOfFirst { button in it }
    return PatternFocus.Stamp((row * layout.stampColumns).coerceAtMost(patternStamps.lastIndex))
}

private fun fromStamp(index: Int, move: PatternMove, layout: PatternLayout): PatternFocus? {
    val columns = layout.stampColumns
    val column = index % columns + move.dx
    val next = index + move.dx + move.dy * columns
    return when {
        column in 0 until columns && next in patternStamps.indices -> PatternFocus.Stamp(next)
        layout == PatternLayout.SPLIT -> when (move) {
            PatternMove.LEFT -> PatternFocus.Tool(layout.tools[(index / columns).coerceAtMost(layout.tools.lastIndex)].last())
            PatternMove.UP -> PatternFocus.Option(PatternOption.DISCARD)
            else -> null
        }
        move == PatternMove.UP -> PatternFocus.Tool(stampSizes[if (index < columns / 2) 0 else 1])
        move == PatternMove.RIGHT -> canvasRightOf(layout)
        move == PatternMove.DOWN -> firstOption.takeIf { layout == PatternLayout.UPRIGHT }
        else -> null
    }
}

private fun canvasRightOf(layout: PatternLayout): PatternFocus? = PatternFocus.Canvas.takeIf { layout == PatternLayout.WIDE }

private fun fromOptions(move: PatternMove, layout: PatternLayout): PatternFocus? = when (move) {
    PatternMove.LEFT -> PatternFocus.Canvas.takeIf { layout == PatternLayout.WIDE || layout == PatternLayout.SPLIT }
    PatternMove.UP -> PatternFocus.Stamp(0).takeIf { layout == PatternLayout.UPRIGHT }
    PatternMove.DOWN -> PatternFocus.Stamp(layout.stampColumns / 2).takeIf { layout == PatternLayout.SPLIT }
    PatternMove.RIGHT -> null
}

private fun <T> besideIn(rows: List<List<T>>, item: T, move: PatternMove): T? {
    val row = rows.indexOfFirst { item in it }
    val column = rows[row].indexOf(item)
    if (move.dy == 0) return rows[row].getOrNull(column + move.dx)
    val next = rows.getOrNull(row + move.dy) ?: return null
    return next.getOrElse(column) { next.last() }
}
