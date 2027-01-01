package com.nendo.argosy.domain.model

import org.json.JSONArray
import org.json.JSONObject

private const val ROW_DIGITS = 8
private const val HEX = 16

/**
 * A square drawing in two colors that repeats behind a page. [bits] has a row of eight hex digits for
 * each line, and a set bit is part of the shape.
 */
data class PatternDrawing(val bits: String) {
    val isBlank: Boolean get() = bits.all { it == '0' }

    private val rows: LongArray = LongArray(SIDE) { bits.substring(it * ROW_DIGITS, (it + 1) * ROW_DIGITS).toLong(HEX) }

    operator fun get(x: Int, y: Int): Boolean = rows[y] shr (SIDE - 1 - x) and 1L == 1L

    /**
     * The drawing slid by [dx] and [dy]. What leaves one edge comes back in at the opposite one.
     */
    fun moved(dx: Int, dy: Int): PatternDrawing = of { x, y -> this[(x - dx).mod(SIDE), (y - dy).mod(SIDE)] }

    fun inverted(): PatternDrawing = of { x, y -> !this[x, y] }

    companion object {
        const val SIDE = 32

        val BLANK = PatternDrawing("0".repeat(SIDE * ROW_DIGITS))

        fun of(isShape: (x: Int, y: Int) -> Boolean): PatternDrawing = PatternDrawing(
            (0 until SIDE).joinToString("") { y ->
                (0 until SIDE).fold(0L) { row, x -> row shl 1 or if (isShape(x, y)) 1L else 0L }
                    .toString(HEX).padStart(ROW_DIGITS, '0')
            }
        )

        fun parse(bits: String?): PatternDrawing? =
            bits?.lowercase()?.takeIf { it.length == SIDE * ROW_DIGITS && it.all { digit -> digit in "0123456789abcdef" } }
                ?.let(::PatternDrawing)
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
    val drawing: PatternDrawing,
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
                .put(KEY_DRAWING, pattern.drawing.bits)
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
            drawing = PatternDrawing.parse(pattern.optString(KEY_DRAWING)) ?: return@mapNotNull null,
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
private const val KEY_COLORS = "colors"
private const val KEY_USES = "uses"
private const val KEY_KIND = "kind"
private const val KEY_KEY = "key"
private const val KEY_LABEL = "label"
