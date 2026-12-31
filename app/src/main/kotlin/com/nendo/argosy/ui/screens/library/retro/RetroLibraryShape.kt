package com.nendo.argosy.ui.screens.library.retro

const val TILE_WIDTH = 52
const val TILE_HEIGHT = 48
const val CONSOLE_ROW = 18
const val HEADER_TOP = 2
const val HEADER_HEIGHT = 16
const val INFO_HEIGHT = 57
const val TICKS_WIDTH = 16
const val BAR_WIDTH = 4

private const val ROOMY = 560
private const val WIDE_LIST_FROM = 440
private const val MARGIN = 16
private const val SLIM_MARGIN = 8
private const val LIST_WIDTH = 146
private const val SLIM_LIST_WIDTH = 106
private const val GAP = 8
private const val WINDOW_GAP = 3
private const val FRAME = 12
private const val TICKS_INSET = 2
private const val TICKS_ROOM = TICKS_INSET + TICKS_WIDTH
private const val BAR_ROOM = 20
private const val BAR_INSET = 14
private const val TICK_PITCH = 7
private const val TICK_SIDE = 5

/**
 * Where everything on the 16-bit Library goes, in grid pixels, on a page [width] by [height] between
 * the console's bars.
 */
data class RetroLibraryShape(val width: Int, val height: Int) {
    val margin: Int = if (width < ROOMY) SLIM_MARGIN else MARGIN
    val innerWidth: Int = width - 2 * margin
    val listWidth: Int = if (width < WIDE_LIST_FROM) SLIM_LIST_WIDTH else LIST_WIDTH
    val windowTop: Int = HEADER_TOP + HEADER_HEIGHT + HEADER_TOP
    val infoTop: Int = height - WINDOW_GAP - INFO_HEIGHT
    val windowHeight: Int = infoTop - WINDOW_GAP - windowTop
    val listRows: Int = ((windowHeight - FRAME) / CONSOLE_ROW).coerceAtLeast(1)
    val gamesLeft: Int = margin + listWidth + GAP
    val gamesWidth: Int = width - margin - gamesLeft
    private val tilesRoom: Int = gamesWidth - TICKS_ROOM - BAR_ROOM
    val columns: Int = (tilesRoom / TILE_WIDTH).coerceAtLeast(1)
    val rows: Int = ((windowHeight - FRAME) / TILE_HEIGHT).coerceAtLeast(1)
    val tilesWidth: Int = columns * TILE_WIDTH
    val tilesHeight: Int = rows * TILE_HEIGHT
    val ticksLeft: Int = gamesLeft + TICKS_INSET
    val tilesLeft: Int = gamesLeft + TICKS_ROOM + (tilesRoom - tilesWidth) / 2
    val tilesTop: Int = windowTop + (windowHeight - tilesHeight) / 2
    val barLeft: Int = gamesLeft + gamesWidth - BAR_INSET
}

fun rowCount(items: Int, columns: Int): Int = (items + columns - 1) / columns

/**
 * The first of [shown] rows that has [row] in view, moving as little as it can from [first].
 */
fun firstRowShowing(first: Int, row: Int, shown: Int, count: Int): Int =
    minOf(first, row).coerceAtLeast(row - shown + 1).coerceIn(0, (count - shown).coerceAtLeast(0))

/**
 * The rows to have covers ready for: the [shown] ones from [first] on, one that is partly in view,
 * and one more on each side.
 */
fun rowsAround(first: Int, shown: Int, count: Int): IntRange =
    (first - 1).coerceAtLeast(0)..(first + shown + 1).coerceAtMost(count - 1)

/**
 * [count] ticks for the jump labels, spread over [height] grid pixels.
 */
data class RetroTicks(val count: Int, val height: Int) {
    private val hasRoom: Boolean = count * TICK_PITCH <= height

    val side: Int = if (hasRoom || count == 0) TICK_SIDE else (height / count - 1).coerceIn(1, TICK_SIDE)

    fun topOf(index: Int): Int = if (hasRoom) index * TICK_PITCH else index * height / count

    fun indexAt(y: Int): Int? {
        if (count == 0) return null
        return (if (hasRoom) y / TICK_PITCH else y * count / height).coerceIn(0, count - 1)
    }
}

private const val FIRST_UNSPACED_SCRIPT = 0x2E80

private fun breaksAfter(text: String, index: Int): Boolean =
    text[index] == ' ' || text[index].code >= FIRST_UNSPACED_SCRIPT

/**
 * [text] split into lines that each pass [fits], broken at spaces and between letters of scripts
 * that don't use them. A single word that doesn't fit gets a line to itself.
 */
fun wrapText(text: String, fits: (String) -> Boolean): List<String> {
    val lines = mutableListOf<String>()
    var line = ""
    var word = ""
    text.forEachIndexed { index, letter ->
        word += letter
        if (index < text.lastIndex && !breaksAfter(text, index)) return@forEachIndexed
        if (line.isNotEmpty() && !fits((line + word).trimEnd())) {
            lines += line.trimEnd()
            line = ""
        }
        line += word
        word = ""
    }
    if (line.isNotBlank()) lines += line.trimEnd()
    return lines
}
