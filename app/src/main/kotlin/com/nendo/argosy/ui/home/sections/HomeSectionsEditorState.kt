package com.nendo.argosy.ui.home.sections

import com.nendo.argosy.domain.model.GridDirection2D
import com.nendo.argosy.domain.model.HomeLayoutKind
import com.nendo.argosy.domain.model.HomeSection
import com.nendo.argosy.domain.model.HomeSectionKey
import com.nendo.argosy.domain.model.HomeSections

/**
 * Where a lifted section is: at [index] of the shown or the hidden part.
 */
data class HeldSection(val key: HomeSectionKey, val shown: Boolean, val index: Int)

/**
 * The editor for [sections]: a part with what Home shows and one with what it hides. The cursor
 * runs through both, [focusedIndex] counting on from the shown part into the hidden one.
 */
data class HomeSectionsEditorState(
    val layout: HomeLayoutKind = HomeLayoutKind.CAROUSEL,
    val offered: List<HomeSection> = emptyList(),
    val sections: HomeSections = HomeSections(),
    val focusedIndex: Int = 0,
    val held: HeldSection? = null
) {
    private val byKey = offered.associateBy { it.key }
    private val keys = offered.map { it.key }
    private val rest: Pair<List<HomeSectionKey>, List<HomeSectionKey>> =
        sections.arrange(keys).filterNot { it == held?.key }.partition { !sections.isHidden(it) }

    val shown: List<HomeSection> = part(rest.first, held?.takeIf { it.shown })
    val hidden: List<HomeSection> = part(rest.second, held?.takeIf { !it.shown })

    val isHolding: Boolean get() = held != null
    val focused: HomeSection? get() = shown.getOrNull(focusedIndex) ?: hidden.getOrNull(focusedIndex - shown.size)
    val focusedIsShown: Boolean get() = focusedIndex < shown.size

    private fun part(keys: List<HomeSectionKey>, held: HeldSection?): List<HomeSection> {
        val all = if (held == null) keys else keys.toMutableList().apply { add(held.index.coerceIn(0, size), held.key) }
        return all.mapNotNull { byKey[it] }
    }

    fun withSource(offered: List<HomeSection>): HomeSectionsEditorState {
        val held = held?.takeIf { lifted -> offered.any { it.key == lifted.key } }
        return copy(offered = offered, held = held).focusing(focusedIndex)
    }

    fun focusing(index: Int): HomeSectionsEditorState =
        copy(focusedIndex = index.coerceIn(0, (offered.size - 1).coerceAtLeast(0)))

    fun jumpedToPart(shown: Boolean): HomeSectionsEditorState? {
        val part = if (shown) this.shown else hidden
        if (part.isEmpty() || focusedIsShown == shown) return null
        return copy(focusedIndex = if (shown) 0 else this.shown.size)
    }

    /**
     * Swaps the section at [index] into the other part, with [wholeKind] along with the others of
     * its kind there, and focuses the one after it. Null when Home would be left with nothing.
     */
    fun swapped(index: Int = focusedIndex, wholeKind: Boolean = false): HomeSectionsEditorState? {
        if (isHolding) return null
        val hiding = index < shown.size
        val part = if (hiding) shown else hidden
        val section = part.getOrNull(if (hiding) index else index - shown.size) ?: return null
        val group = section.key.group?.takeIf { wholeKind && it.repeat }
        val moving = if (group == null) setOf(section.key) else part.map { it.key }.filter { it.group == group }.toSet()
        if (hiding && shown.none { it.key !in moving && it.key != HomeSectionKey.OVERVIEW }) return null
        val settled = sections.settled(keys)
        val next = copy(
            sections = settled.copy(hidden = if (hiding) settled.hidden + moving else settled.hidden - moving)
        )
        val at = part.indexOf(section)
        val follower = part.drop(at + 1).firstOrNull { it.key !in moving } ?: part.take(at).lastOrNull { it.key !in moving }
        return next.focusing(next.indexOf((follower ?: section).key))
    }

    fun indexOf(key: HomeSectionKey): Int = (shown + hidden).indexOfFirst { it.key == key }

    fun lifted(index: Int = focusedIndex): HomeSectionsEditorState? {
        if (isHolding) return null
        val inShown = index < shown.size
        val section = (shown + hidden).getOrNull(index) ?: return null
        return copy(
            held = HeldSection(section.key, inShown, if (inShown) index else index - shown.size),
            focusedIndex = index
        )
    }

    /**
     * Takes the lifted section one step. The end of one part leads into the other.
     */
    fun heldMovedBy(delta: Int): HomeSectionsEditorState? {
        val held = held ?: return null
        val index = held.index + delta
        val target = when {
            held.shown && index > rest.first.size -> held.copy(shown = false, index = 0)
            !held.shown && index < 0 -> held.copy(shown = true, index = rest.first.size)
            else -> held.copy(index = index)
        }
        return heldAt(target.shown, target.index)
    }

    /**
     * One step of the cursor, or of the lifted section, where each part is a grid of [columns]. The
     * last row of the shown part leads into the first of the hidden one. Null at an edge.
     */
    fun gridStepped(direction: GridDirection2D, columns: Int): HomeSectionsEditorState? {
        val inShown = focusedIsShown
        val size = if (inShown) shown.size else hidden.size
        val index = if (inShown) focusedIndex else focusedIndex - shown.size
        val forward = direction == GridDirection2D.RIGHT || direction == GridDirection2D.DOWN
        val sideways = direction == GridDirection2D.LEFT || direction == GridDirection2D.RIGHT
        val step = if (sideways) 1 else columns
        val next = if (forward) index + step else index - step
        val lastRow = (size - 1).coerceAtLeast(0) / columns
        return when {
            next in 0 until size -> steppedTo(inShown, next)
            forward && !sideways && index / columns < lastRow -> steppedTo(inShown, size - 1)
            forward && inShown -> steppedTo(shown = false, index = if (sideways) 0 else index % columns)
            !forward && !inShown -> {
                val rowStart = (shown.size - 1).coerceAtLeast(0) / columns * columns
                steppedTo(shown = true, index = if (sideways) shown.size else rowStart + index % columns)
            }
            else -> null
        }
    }

    private fun steppedTo(shown: Boolean, index: Int): HomeSectionsEditorState? {
        if (isHolding) return heldAt(shown, index.coerceAtMost((if (shown) rest.first else rest.second).size))
        val part = if (shown) this.shown else hidden
        if (part.isEmpty()) return null
        val base = if (shown) 0 else this.shown.size
        return copy(focusedIndex = base + index.coerceAtMost(part.lastIndex))
    }

    fun heldAt(shown: Boolean, index: Int): HomeSectionsEditorState? {
        val held = held ?: return null
        if (!shown && rest.first.none { it != HomeSectionKey.OVERVIEW }) return null
        if (index !in 0..(if (shown) rest.first else rest.second).size) return null
        val moved = copy(held = held.copy(shown = shown, index = index))
        return moved.copy(focusedIndex = moved.indexOf(held.key))
    }

    fun dropped(): HomeSectionsEditorState {
        val held = held ?: return this
        val part = if (held.shown) rest.first else rest.second
        val placed = sections.settled(keys).placing(held.key, held.shown, part, held.index)
        val next = copy(sections = placed, held = null)
        return next.focusing(next.indexOf(held.key))
    }

    fun putBack(): HomeSectionsEditorState {
        val key = held?.key ?: return this
        val next = copy(held = null)
        return next.focusing(next.indexOf(key))
    }
}
