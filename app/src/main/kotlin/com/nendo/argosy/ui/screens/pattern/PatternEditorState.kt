package com.nendo.argosy.ui.screens.pattern

import com.nendo.argosy.domain.model.PatternColors
import com.nendo.argosy.domain.model.PatternDrawing
import com.nendo.argosy.domain.model.PatternGrid
import com.nendo.argosy.domain.model.PatternUse
import com.nendo.argosy.domain.model.PatternUseKind
import com.nendo.argosy.domain.model.RetroPattern
import com.nendo.argosy.ui.retro.PatternGame

/**
 * The list a pattern's game, series, name or platform is picked from. Row 0 takes the typed [query]
 * itself while [takesQuery].
 */
data class PatternPicker(
    val kind: PatternUseKind,
    val query: String = "",
    val choices: List<PatternChoice> = emptyList(),
    val covers: Map<Long, String?> = emptyMap(),
    val focusIndex: Int = 0,
    val searchFocused: Boolean = true,
    val keyboardOpen: Boolean = false
) {
    val takesQuery: Boolean get() = kind == PatternUseKind.NAME && query.isNotBlank()
    val rowCount: Int get() = choices.size + if (takesQuery) 1 else 0
}

/**
 * The pattern editor. [use] is what the pattern is for, [matches] the games that covers, and
 * [sampleIndex] the one the sample shows. [isDark] is the mode the sample is in, null for the app's,
 * and [editing] the value left and right change.
 */
data class PatternEditorState(
    val sketch: PatternSketch = PatternSketch(),
    val focus: PatternFocus = PatternFocus.Canvas,
    val kind: PatternUseKind = PatternUseKind.GAME,
    val use: PatternUse? = null,
    val colors: PatternColors = PatternColors.CONSOLE,
    val spacing: Int = PatternDrawing.SIDE,
    val offset: Int = 0,
    val editing: PatternOption? = null,
    val matches: List<PatternGame> = emptyList(),
    val sampleIndex: Int = 0,
    val sampleCover: String? = null,
    val samplePlatform: String = "",
    val isDark: Boolean? = null,
    val picker: PatternPicker? = null,
    val discardFocus: Int? = null,
    val saved: RetroPattern? = null,
    val isLoaded: Boolean = false
) {
    val sample: PatternGame? get() = matches.getOrNull(sampleIndex)
    val canFinish: Boolean get() = isLoaded && !sketch.drawing.isBlank
    val hasModal: Boolean get() = picker != null || discardFocus != null

    val hasChanges: Boolean
        get() = if (saved == null) {
            !sketch.drawing.isBlank
        } else {
            pattern(saved.id) != saved
        }

    val grid: PatternGrid get() = PatternGrid(sketch.drawing, spacing, offset)

    /**
     * The pattern as it is now, under [id]. It stays for everything else it was saved for.
     */
    fun pattern(id: String): RetroPattern {
        val others = saved?.uses.orEmpty().drop(1).filterNot { use?.isSameAs(it) == true }
        return RetroPattern(id, grid, colors, listOfNotNull(use) + others)
    }

    /**
     * The state with the value of [option] moved [delta] places along its range.
     */
    fun stepped(option: PatternOption, delta: Int): PatternEditorState = when (option) {
        PatternOption.SPACING -> copy(spacing = PatternGrid.SPACINGS.beside(spacing, delta))
        PatternOption.OFFSET -> copy(offset = PatternGrid.OFFSETS.beside(offset, delta))
        else -> this
    }

    private fun List<Int>.beside(value: Int, delta: Int): Int = this[(indexOf(value) + delta).coerceIn(indices)]
}
