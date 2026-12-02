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
