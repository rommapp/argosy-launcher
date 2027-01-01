package com.nendo.argosy.domain.model

import org.json.JSONArray
import org.json.JSONObject

/**
 * A color to draw a pattern with. [HALF] is halfway between the background and the shape.
 */
enum class PatternInk { BACK, HALF, SHAPE }

/**
 * A square drawing that repeats behind a page. [cells] has one digit for each pixel, row by row, which
 * is the place of its color in [PatternInk].
 */
data class PatternDrawing(val cells: String) {
    val isBlank: Boolean get() = cells.all { it == BLANK_CELL }

    operator fun get(x: Int, y: Int): PatternInk = PatternInk.entries[cells[y * SIDE + x] - BLANK_CELL]

    /**
     * The drawing slid by [dx] and [dy]. What leaves one edge comes back in at the opposite one.
     */
    fun moved(dx: Int, dy: Int): PatternDrawing = of { x, y -> this[(x - dx).mod(SIDE), (y - dy).mod(SIDE)] }

    /**
     * The drawing with the shape and the background swapped. What is halfway between them stays.
     */
    fun inverted(): PatternDrawing = of { x, y -> PatternInk.entries[PatternInk.entries.lastIndex - this[x, y].ordinal] }

    fun mirrored(): PatternDrawing = of { x, y -> this[SIDE - 1 - x, y] }

    fun painted(points: Collection<Pair<Int, Int>>, ink: PatternInk): PatternDrawing {
        val spots = points.toSet()
        return of { x, y -> if (x to y in spots) ink else this[x, y] }
    }

    /**
     * The drawing with the patch of one color around [x] and [y] painted over. A patch goes on past an
     * edge where the drawing repeats.
     */
    fun filled(x: Int, y: Int, ink: PatternInk): PatternDrawing {
        val before = this[x, y]
        if (before == ink) return this
        val patch = HashSet<Pair<Int, Int>>()
        val open = ArrayDeque(listOf(x to y))
        while (open.isNotEmpty()) {
            val (left, top) = open.removeLast()
            val spot = left.mod(SIDE) to top.mod(SIDE)
            if (this[spot.first, spot.second] != before || !patch.add(spot)) continue
            open += listOf(left + 1 to top, left - 1 to top, left to top + 1, left to top - 1)
                .map { it.first.mod(SIDE) to it.second.mod(SIDE) }
        }
        return painted(patch, ink)
    }

    companion object {
        const val SIDE = 32
        private const val BLANK_CELL = '0'

        val BLANK = of { _, _ -> PatternInk.BACK }

        fun of(inkAt: (x: Int, y: Int) -> PatternInk): PatternDrawing = PatternDrawing(
            String(CharArray(SIDE * SIDE) { BLANK_CELL + inkAt(it % SIDE, it / SIDE).ordinal })
        )

        fun parse(cells: String?): PatternDrawing? =
            cells?.takeIf { it.length == SIDE * SIDE && it.all { cell -> cell - BLANK_CELL in PatternInk.entries.indices } }
                ?.let(::PatternDrawing)
    }
}

/**
 * A drawn pixel of a [PatternGrid]: which of the two alternating copies it belongs to, 0 or 1, and its
 * color.
 */
data class PatternSpot(val copy: Int, val ink: PatternInk)

/**
 * [drawing] repeated every [spacing] pixels, so copies closer than its own side overlap. Every other
 * row is shifted by [offset] percent of the spacing.
 */
data class PatternGrid(val drawing: PatternDrawing, val spacing: Int = PatternDrawing.SIDE, val offset: Int = 0) {
    /**
     * How many pixels the whole grid repeats after, both across and down.
     */
    val period: Int get() = 2 * spacing

    /**
     * What is drawn at [x] and [y], or null on the background.
     */
    fun spotAt(x: Int, y: Int): PatternSpot? {
        for (row in y.floorDiv(spacing) downTo (y - PatternDrawing.SIDE).floorDiv(spacing)) {
            val down = y - row * spacing
            if (down >= PatternDrawing.SIDE) break
            val across = x - if (row.mod(2) == 1) spacing * offset / PERCENT else 0
            for (column in across.floorDiv(spacing) downTo (across - PatternDrawing.SIDE).floorDiv(spacing)) {
                val right = across - column * spacing
                if (right >= PatternDrawing.SIDE) break
                val ink = drawing[right, down]
                if (ink != PatternInk.BACK) return PatternSpot((row + column).mod(2), ink)
            }
        }
        return null
    }

    companion object {
        val SPACINGS: List<Int> = (12..64 step 4).toList()
        val OFFSETS: List<Int> = listOf(0, 25, 50, 75)
        private const val PERCENT = 100
    }
}

/**
 * Where a pattern's two shades come from: the console in view, or the cover of the selected game.
 */
enum class PatternColors { CONSOLE, COVER }

/**
 * What a pattern can be for, the closest match first.
 */
enum class PatternUseKind { GAME, NAME, SERIES, PLATFORM }

/**
 * One thing a pattern is for. [key] is what a game is matched by and [label] what the player reads.
 */
data class PatternUse(val kind: PatternUseKind, val key: String, val label: String = key) {
    fun isSameAs(other: PatternUse): Boolean = kind == other.kind && key.equals(other.key, ignoreCase = true)
}

data class RetroPattern(
    val id: String,
    val grid: PatternGrid,
    val colors: PatternColors = PatternColors.CONSOLE,
    val uses: List<PatternUse> = emptyList()
)

/**
 * These patterns with [pattern] in them, in the place of the one it replaces. What it is for is taken
 * from any other pattern that had it.
 */
fun List<RetroPattern>.with(pattern: RetroPattern): List<RetroPattern> {
    val others = map { other ->
        if (other.id == pattern.id) pattern
        else other.copy(uses = other.uses.filterNot { use -> pattern.uses.any(use::isSameAs) })
    }
    return if (any { it.id == pattern.id }) others else others + pattern
}

fun retroPatternsToJson(patterns: List<RetroPattern>): String = JSONArray().apply {
    patterns.forEach { pattern ->
        put(
            JSONObject()
                .put(KEY_ID, pattern.id)
                .put(KEY_DRAWING, pattern.grid.drawing.cells)
                .put(KEY_SPACING, pattern.grid.spacing)
                .put(KEY_OFFSET, pattern.grid.offset)
                .put(KEY_COLORS, pattern.colors.name)
                .put(KEY_USES, JSONArray(pattern.uses.map { it.toJson() }))
        )
    }
}.toString()

fun retroPatternsFromJson(json: String?): List<RetroPattern> {
    val stored = runCatching { JSONArray(json ?: return emptyList()) }.getOrNull() ?: return emptyList()
    return stored.objects().mapNotNull { pattern ->
        RetroPattern(
            id = pattern.optString(KEY_ID).ifEmpty { return@mapNotNull null },
            grid = PatternGrid(
                drawing = PatternDrawing.parse(pattern.optString(KEY_DRAWING)) ?: return@mapNotNull null,
                spacing = pattern.optInt(KEY_SPACING).takeIf { it in PatternGrid.SPACINGS } ?: PatternDrawing.SIDE,
                offset = pattern.optInt(KEY_OFFSET).takeIf { it in PatternGrid.OFFSETS } ?: 0
            ),
            colors = enumOrDefault(pattern.optString(KEY_COLORS), PatternColors.CONSOLE),
            uses = pattern.optJSONArray(KEY_USES)?.objects().orEmpty().mapNotNull(::patternUseOf)
        )
    }
}

private fun JSONArray.objects(): List<JSONObject> = (0 until length()).mapNotNull(::optJSONObject)

private fun PatternUse.toJson(): JSONObject =
    JSONObject().put(KEY_KIND, kind.name).put(KEY_KEY, key).put(KEY_LABEL, label)

private fun patternUseOf(json: JSONObject): PatternUse? {
    val kind = PatternUseKind.entries.firstOrNull { it.name == json.optString(KEY_KIND) } ?: return null
    val key = json.optString(KEY_KEY).ifEmpty { return null }
    return PatternUse(kind, key, json.optString(KEY_LABEL, key))
}

private const val KEY_ID = "id"
private const val KEY_DRAWING = "drawing"
private const val KEY_SPACING = "spacing"
private const val KEY_OFFSET = "offset"
private const val KEY_COLORS = "colors"
private const val KEY_USES = "uses"
private const val KEY_KIND = "kind"
private const val KEY_KEY = "key"
private const val KEY_LABEL = "label"
