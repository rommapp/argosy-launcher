package com.nendo.argosy.domain.model

/**
 * The start line of the section holding [line] on a scrolling grid whose sections begin at
 * [starts]: the greatest start at or before [line], or null when [line] comes before every section.
 */
fun sectionStartFor(line: Int, starts: Collection<Int>): Int? =
    starts.filter { it <= line }.maxOrNull()

/**
 * [proposed] moved back to the first line of the scroll band holding it, so a section never begins
 * inside a band. A line past every band is already a boundary and comes back unchanged; a negative
 * line comes back as 0.
 */
fun snapSectionStart(proposed: Int, bands: List<IntRange>): Int {
    val line = proposed.coerceAtLeast(0)
    return bands.firstOrNull { line in it }?.first ?: line
}

/**
 * The section holding [line] when the lines before every stored start form an implicit first
 * section at line 0.
 */
fun sectionHolding(line: Int, starts: Collection<Int>): Int = sectionStartFor(line, starts) ?: 0

/**
 * Where a section created for a cursor on [line] begins: the first line of the band holding it.
 * Null when a section already begins there, which line 0 always does.
 */
fun newSectionStart(line: Int, bands: List<IntRange>, starts: Collection<Int>): Int? =
    snapSectionStart(line, bands).takeIf { it > 0 && it !in starts }

/**
 * The section that takes over the lines of the section at [start] once it is deleted: the nearest
 * earlier start, or the implicit first section at 0. Null for the first section.
 */
fun mergeTargetFor(start: Int, starts: Collection<Int>): Int? =
    if (start <= 0) null else starts.filter { it < start }.maxOrNull() ?: 0
