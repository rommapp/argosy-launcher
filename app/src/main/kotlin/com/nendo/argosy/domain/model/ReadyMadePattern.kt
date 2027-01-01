package com.nendo.argosy.domain.model

import org.json.JSONArray

private const val CELLS = ".+#"

/**
 * A pattern that comes with Argosy, for the games of one franchise. [names] are the words its series
 * or its titles carry, in plain lower case.
 */
data class ReadyMadePattern(val id: String, val label: String, val names: List<String>, val grid: PatternGrid) {
    val asDrawn: RetroPattern = RetroPattern(id, grid, uses = listOf(PatternUse(PatternUseKind.NAME, label)))
}

fun readyMadePatternsFromJson(json: String): List<ReadyMadePattern> {
    val stored = JSONArray(json)
    return (0 until stored.length()).map { index ->
        val pattern = stored.getJSONObject(index)
        ReadyMadePattern(
            id = pattern.getString("id"),
            label = pattern.getString("label"),
            names = pattern.getJSONArray("names").strings(),
            grid = PatternGrid(drawingOf(pattern.getJSONArray("rows").strings()), offset = 50)
        )
    }
}

private fun JSONArray.strings(): List<String> = (0 until length()).map(::getString)

private fun drawingOf(rows: List<String>): PatternDrawing {
    require(rows.size == PatternDrawing.SIDE && rows.all { it.length == PatternDrawing.SIDE })
    return PatternDrawing.of { x, y -> PatternInk.entries[CELLS.indexOf(rows[y][x])] }
}
