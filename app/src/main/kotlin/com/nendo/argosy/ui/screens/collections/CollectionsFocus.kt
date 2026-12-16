package com.nendo.argosy.ui.screens.collections

/**
 * Where focus sits on the Collections screen: on the section strip, on the jump list, on shelf
 * [index] of the section in view, or on cover [cover] of that shelf. [onViewButton] is the header's
 * View button above the strip, and is only ever set with [onStrip].
 */
data class CollectionsFocus(
    val tab: CollectionsTab = CollectionsTab.YOURS,
    val onStrip: Boolean = false,
    val index: Int = 0,
    val cover: Int? = null,
    val onJumpList: Boolean = false,
    val onViewButton: Boolean = false
)

/**
 * What a d-pad step needs to know about the section in view. [coverCount] is the focused shelf's
 * covers, [jumpStarts] the first shelf of each jump label in order, empty when the section has
 * no jump list.
 */
data class CollectionsSectionShape(
    val rowCount: Int,
    val coverCount: Int = 0,
    val jumpStarts: List<Int> = emptyList()
)

data class ShelfJumpStart(val label: String, val index: Int)

/**
 * Whether a shelf's fact line carries play time. A collection always does; a genre, mode or
 * series shelf does only while it is open.
 */
fun shelfShowsPlayTime(isCollection: Boolean, open: Boolean): Boolean = isCollection || open

const val SHELF_JUMP_OTHER = "#"

fun shelfJumpLabel(name: String): String {
    val first = name.trim().firstOrNull() ?: return SHELF_JUMP_OTHER
    return if (first.isLetter()) first.uppercaseChar().toString() else SHELF_JUMP_OTHER
}

/**
 * The first shelf of each jump label over [names], in shelf order. A label that comes back later
 * in the list keeps its first position.
 */
fun shelfJumpStarts(names: List<String>): List<ShelfJumpStart> {
    val seen = HashSet<String>()
    return names.mapIndexedNotNull { index, name ->
        val label = shelfJumpLabel(name)
        if (seen.add(label)) ShelfJumpStart(label, index) else null
    }
}

/**
 * The shelf a jump of [delta] labels lands on from shelf [index], or null at either end of
 * [jumpStarts].
 */
fun shelfJumpTarget(index: Int, delta: Int, jumpStarts: List<Int>): Int? {
    if (jumpStarts.isEmpty() || delta == 0) return null
    val position = jumpStarts.indexOfLast { it <= index }
    if (delta < 0 && position >= 0 && jumpStarts[position] < index) return jumpStarts[position]
    return jumpStarts.getOrNull(position + delta)
}

/**
 * [this] after one d-pad step over [section] with [tabs] on the strip, or null when the press
 * moves nothing.
 */
fun CollectionsFocus.moved(
    dx: Int,
    dy: Int,
    section: CollectionsSectionShape,
    tabs: List<CollectionsTab>
): CollectionsFocus? {
    val rowCount = section.rowCount
    val tabIndex = tabs.indexOf(tab).coerceAtLeast(0)
    if (onViewButton) return if (dy > 0) copy(onViewButton = false) else null
    if (onStrip) {
        return when {
            dy < 0 -> copy(onViewButton = true)
            dy > 0 -> if (rowCount > 0) CollectionsFocus(tab = tab, index = index) else null
            dx != 0 -> tabs.getOrNull(tabIndex + dx)?.let { CollectionsFocus(tab = it, onStrip = true) }
            else -> null
        }
    }
    val current = index.coerceIn(0, (rowCount - 1).coerceAtLeast(0))
    if (onJumpList) {
        return when {
            dy != 0 -> shelfJumpTarget(current, dy, section.jumpStarts)?.let { copy(index = it) }
            dx > 0 -> copy(onJumpList = false)
            else -> null
        }
    }
    if (dy != 0) {
        if (dy < 0 && current == 0) return CollectionsFocus(tab = tab, onStrip = true)
        return (current + dy).takeIf { it in 0 until rowCount }?.let { copy(index = it, cover = null) }
    }
    if (cover != null) {
        return when {
            dx > 0 -> (cover + 1).takeIf { it < section.coverCount }?.let { copy(cover = it) }
            dx < 0 -> copy(cover = (cover - 1).takeIf { it >= 0 })
            else -> null
        }
    }
    return when {
        dx > 0 -> if (section.coverCount > 0) copy(index = current, cover = 0) else null
        dx < 0 -> if (section.jumpStarts.isNotEmpty()) copy(index = current, onJumpList = true) else null
        else -> null
    }
}

/**
 * [this] after a shoulder step of [delta] sections, wrapping around [tabs]. Focus stays on the
 * View button, the strip or the shelves, wherever it was.
 */
fun CollectionsFocus.stepped(delta: Int, tabs: List<CollectionsTab>): CollectionsFocus {
    if (tabs.isEmpty()) return this
    val next = tabs[(tabs.indexOf(tab).coerceAtLeast(0) + delta).mod(tabs.size)]
    return CollectionsFocus(tab = next, onStrip = onStrip, onViewButton = onViewButton)
}
