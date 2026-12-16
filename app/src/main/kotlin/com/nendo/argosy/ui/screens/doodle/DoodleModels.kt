package com.nendo.argosy.ui.screens.doodle

import androidx.compose.ui.graphics.Color
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.repository.GameRepository

enum class DoodleColor(val index: Int, val hex: Long) {
    WHITE(0, 0xFFFFFFFF),
    BLACK(1, 0xFF000000),
    GRAY(2, 0xFF808080),
    RED(3, 0xFFFF0000),
    ORANGE(4, 0xFFFF8800),
    YELLOW(5, 0xFFFFFF00),
    GREEN(6, 0xFF00FF00),
    CYAN(7, 0xFF00FFFF),
    LIGHT_BLUE(8, 0xFF0088FF),
    BLUE(9, 0xFF0000FF),
    PURPLE(10, 0xFF8800FF),
    MAGENTA(11, 0xFFFF00FF),
    PINK(12, 0xFFFF88AA),
    BROWN(13, 0xFF884400),
    LIGHT_GREEN(14, 0xFF88FF88),
    SKIN(15, 0xFFFFCC88);

    val color: Color get() = Color(hex)

    companion object {
        fun fromIndex(index: Int): DoodleColor =
            entries.find { it.index == index } ?: WHITE
    }
}

enum class DoodleTool {
    PEN, LINE, FILL
}

enum class CanvasSize(val pixels: Int, val sizeEnum: Int) {
    SMALL(16, 0),
    MEDIUM(32, 1),
    LARGE(64, 2);

    companion object {
        fun fromEnum(value: Int): CanvasSize =
            entries.find { it.sizeEnum == value } ?: MEDIUM
    }
}

enum class DoodleSection {
    CANVAS, TOOL, SIZE, GAME, CLEAR, UNDO, REDO, PALETTE, DISCARD, DONE
}

enum class DoodleMove { UP, DOWN, LEFT, RIGHT }

const val PALETTE_COLUMNS = 4

/**
 * The editor's sections in the order LB and RB step through them. Avatar mode has no game.
 */
fun doodleSectionOrder(avatarMode: Boolean): List<DoodleSection> =
    DoodleSection.entries.filter { it != DoodleSection.GAME || !avatarMode }

/**
 * The section the d-pad reaches from [section], or null when the press stays inside it. The
 * tool list, the size pill and the palette move their own cursor first and ask here only at
 * an edge.
 */
fun doodleSectionNeighbor(section: DoodleSection, move: DoodleMove, avatarMode: Boolean): DoodleSection? {
    val belowSize = if (avatarMode) DoodleSection.CLEAR else DoodleSection.GAME
    val aboveClear = if (avatarMode) DoodleSection.SIZE else DoodleSection.GAME
    return when (section) {
        DoodleSection.CANVAS -> when (move) {
            DoodleMove.LEFT -> DoodleSection.TOOL
            DoodleMove.RIGHT -> DoodleSection.PALETTE
            else -> null
        }
        DoodleSection.TOOL -> when (move) {
            DoodleMove.DOWN -> DoodleSection.SIZE
            DoodleMove.RIGHT -> DoodleSection.CANVAS
            else -> null
        }
        DoodleSection.SIZE -> when (move) {
            DoodleMove.UP -> DoodleSection.TOOL
            DoodleMove.DOWN -> belowSize
            else -> null
        }
        DoodleSection.GAME -> when (move) {
            DoodleMove.UP -> DoodleSection.SIZE
            DoodleMove.DOWN -> DoodleSection.CLEAR
            DoodleMove.RIGHT -> DoodleSection.CANVAS
            DoodleMove.LEFT -> null
        }
        DoodleSection.CLEAR -> when (move) {
            DoodleMove.UP -> aboveClear
            DoodleMove.DOWN -> DoodleSection.UNDO
            DoodleMove.RIGHT -> DoodleSection.CANVAS
            DoodleMove.LEFT -> null
        }
        DoodleSection.UNDO -> when (move) {
            DoodleMove.UP -> DoodleSection.CLEAR
            DoodleMove.RIGHT -> DoodleSection.REDO
            else -> null
        }
        DoodleSection.REDO -> when (move) {
            DoodleMove.UP -> DoodleSection.CLEAR
            DoodleMove.LEFT -> DoodleSection.UNDO
            DoodleMove.RIGHT -> DoodleSection.CANVAS
            DoodleMove.DOWN -> null
        }
        DoodleSection.PALETTE -> when (move) {
            DoodleMove.LEFT -> DoodleSection.CANVAS
            DoodleMove.DOWN -> DoodleSection.DONE
            else -> null
        }
        DoodleSection.DISCARD -> when (move) {
            DoodleMove.UP -> DoodleSection.PALETTE
            DoodleMove.LEFT -> DoodleSection.CANVAS
            DoodleMove.RIGHT -> DoodleSection.DONE
            DoodleMove.DOWN -> null
        }
        DoodleSection.DONE -> when (move) {
            DoodleMove.UP -> DoodleSection.PALETTE
            DoodleMove.LEFT -> DoodleSection.DISCARD
            else -> null
        }
    }
}

enum class ZoomLevel(val scale: Float) {
    FIT(1f),
    X2(2f),
    X4(4f),
    X8(8f);

    fun next(): ZoomLevel = when (this) {
        FIT -> X2
        X2 -> X4
        X4 -> X8
        X8 -> FIT
    }
}

data class DoodleUiState(
    val avatarMode: Boolean = false,
    val canvasSize: CanvasSize = CanvasSize.MEDIUM,
    val pixels: Map<Pair<Int, Int>, DoodleColor> = emptyMap(),
    val selectedColor: DoodleColor = DoodleColor.BLACK,
    val selectedTool: DoodleTool = DoodleTool.PEN,
    val currentSection: DoodleSection = DoodleSection.CANVAS,
    val cursorX: Int = 0,
    val cursorY: Int = 0,
    val paletteFocusIndex: Int = 1,
    val toolFocusIndex: Int = 0,
    val editingExisting: Boolean = false,
    val sizeFocusIndex: Int = 1,
    val isDrawing: Boolean = false,
    val lineStartX: Int? = null,
    val lineStartY: Int? = null,
    val showDiscardDialog: Boolean = false,
    val discardDialogFocusIndex: Int = 0,
    val zoomLevel: ZoomLevel = ZoomLevel.FIT,
    val panOffsetX: Float = 0f,
    val panOffsetY: Float = 0f,
    val undoStack: List<Map<Pair<Int, Int>, DoodleColor>> = emptyList(),
    val redoStack: List<Map<Pair<Int, Int>, DoodleColor>> = emptyList(),
    val linkedGameId: Int? = null,
    val linkedGameTitle: String? = null,
    val linkedGameCoverPath: String? = null,
    val showGamePicker: Boolean = false,
    val gamePickerQuery: String = "",
    val gamePickerResults: List<GamePickerItem> = emptyList(),
    val gamePickerFocusIndex: Int = 0,
    val gamePickerSearchFocused: Boolean = true,
    val gamePickerKeyboardOpen: Boolean = false
) {
    val hasContent: Boolean get() = pixels.isNotEmpty()
    val canFinish: Boolean get() = hasContent || (editingExisting && !avatarMode)
    val anyModal: Boolean get() = showDiscardDialog || showGamePicker
    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    val availableSizes: List<CanvasSize>
        get() = if (avatarMode) listOf(CanvasSize.SMALL, CanvasSize.MEDIUM) else CanvasSize.entries

    val maxSizeFocusIndex: Int get() = availableSizes.size - 1

    val linePreview: List<Pair<Int, Int>>?
        get() = if (selectedTool == DoodleTool.LINE && lineStartX != null && lineStartY != null) {
            bresenhamLine(lineStartX, lineStartY, cursorX, cursorY)
        } else null
}

fun bresenhamLine(x0: Int, y0: Int, x1: Int, y1: Int): List<Pair<Int, Int>> {
    val points = mutableListOf<Pair<Int, Int>>()

    var dx = kotlin.math.abs(x1 - x0)
    var dy = -kotlin.math.abs(y1 - y0)
    val sx = if (x0 < x1) 1 else -1
    val sy = if (y0 < y1) 1 else -1
    var err = dx + dy

    var x = x0
    var y = y0

    while (true) {
        points.add(x to y)
        if (x == x1 && y == y1) break

        val e2 = 2 * err
        if (e2 >= dy) {
            if (x == x1) break
            err += dy
            x += sx
        }
        if (e2 <= dx) {
            if (y == y1) break
            err += dx
            y += sy
        }
    }

    return points
}

fun floodFill(
    pixels: Map<Pair<Int, Int>, DoodleColor>,
    startX: Int,
    startY: Int,
    newColor: DoodleColor,
    canvasSize: Int
): Map<Pair<Int, Int>, DoodleColor> {
    val targetColor = pixels[startX to startY] ?: DoodleColor.WHITE
    if (targetColor == newColor) return pixels

    val result = pixels.toMutableMap()
    val queue = ArrayDeque<Pair<Int, Int>>()
    val visited = mutableSetOf<Pair<Int, Int>>()

    queue.add(startX to startY)
    visited.add(startX to startY)

    while (queue.isNotEmpty()) {
        val (x, y) = queue.removeFirst()
        val currentColor = result[x to y] ?: DoodleColor.WHITE

        if (currentColor != targetColor) continue

        if (newColor == DoodleColor.WHITE) {
            result.remove(x to y)
        } else {
            result[x to y] = newColor
        }

        listOf(
            x - 1 to y,
            x + 1 to y,
            x to y - 1,
            x to y + 1
        ).filter { (nx, ny) ->
            nx in 0 until canvasSize &&
                ny in 0 until canvasSize &&
                (nx to ny) !in visited
        }.forEach { neighbor ->
            visited.add(neighbor)
            queue.add(neighbor)
        }
    }

    return result
}

data class GamePickerItem(
    val id: Long,
    val igdbId: Int?,
    val title: String,
    val platform: String?,
    val coverPath: String?
)

suspend fun List<GameEntity>.toGamePickerItems(gameRepository: GameRepository): List<GamePickerItem> {
    val art = gameRepository.getArt(map { it.id })
    return map { game ->
        GamePickerItem(
            id = game.id,
            igdbId = game.igdbId?.toInt(),
            title = game.title,
            platform = game.platformSlug,
            coverPath = art[game.id]?.coverPath
        )
    }
}

data class DecodedDoodle(
    val size: CanvasSize,
    val pixels: Map<Pair<Int, Int>, DoodleColor>
)
