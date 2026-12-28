package com.nendo.argosy.ui.screens.social.milestones

import com.nendo.argosy.data.social.milestones.Milestone
import com.nendo.argosy.data.social.milestones.MilestoneList
import com.nendo.argosy.ui.screens.social.NavDirection

enum class MilestoneGroup { PINNED, EARNED, NOT_EARNED }

data class MilestoneSection(val group: MilestoneGroup, val milestones: List<Milestone>)

/**
 * Why the page has no milestones to show.
 */
enum class MilestoneGap { LOADING, SIGNED_OUT, UNREACHABLE }

/**
 * What the page tells about one milestone. The purpose of somebody else's shows only when the
 * player has earned the same one.
 */
data class MilestoneDetails(val milestone: Milestone, val isOwn: Boolean, val showsPurpose: Boolean)

/**
 * The page of [list], which is the player's own while [isOwn]. [ownList] is always the player's.
 * [liftedOrder] is the order of the pins while one of them is being moved. [isTouchMode] is true
 * from a touch until the next button.
 */
data class MilestonePageState(
    val isOwn: Boolean = true,
    val ownerName: String? = null,
    val list: MilestoneList? = null,
    val ownList: MilestoneList? = null,
    val gap: MilestoneGap = MilestoneGap.LOADING,
    val isLive: Boolean = false,
    val updatedAtMillis: Long? = null,
    val focusedKey: String? = null,
    val liftedOrder: List<String>? = null,
    val isDetailOpen: Boolean = false,
    val isTouchMode: Boolean = false
) {
    val pins: List<String> get() = liftedOrder ?: list?.pinned.orEmpty()

    val isLifted: Boolean get() = liftedOrder != null

    val sections: List<MilestoneSection>
        get() = list?.let { milestoneSections(it.copy(pinned = pins), isOwn) }.orEmpty()

    val focused: Milestone?
        get() {
            val shown = sections.flatMap { it.milestones }
            return shown.firstOrNull { it.key == focusedKey } ?: shown.firstOrNull()
        }

    val details: MilestoneDetails?
        get() = focused?.let {
            val isEarnedByPlayer = isOwn || ownList?.get(it.key)?.isEarned == true
            MilestoneDetails(it, isOwn, showsPurpose = it.isEarned && isEarnedByPlayer)
        }

    val canPin: Boolean get() = isOwn && isLive && focused?.isEarned == true

    val isFocusedPinned: Boolean get() = focused?.key in pins

    val canReorder: Boolean get() = canPin && !isDetailOpen && isFocusedPinned && list?.pinnedEarned.orEmpty().size > 1
}

internal fun milestoneSections(list: MilestoneList, isOwn: Boolean): List<MilestoneSection> {
    val earned = if (isOwn) {
        listOf(
            MilestoneSection(MilestoneGroup.PINNED, list.pinnedEarned),
            MilestoneSection(MilestoneGroup.EARNED, list.unpinnedEarned)
        )
    } else {
        listOf(MilestoneSection(MilestoneGroup.EARNED, list.pinnedEarned + list.unpinnedEarned))
    }
    return (earned + MilestoneSection(MilestoneGroup.NOT_EARNED, list.notEarned)).filter { it.milestones.isNotEmpty() }
}

internal fun milestoneNeighbor(sections: List<MilestoneSection>, key: String, direction: NavDirection, columns: Int): String {
    val rows = sections.flatMap { section -> section.milestones.map { it.key }.chunked(columns.coerceAtLeast(1)) }
    val row = rows.indexOfFirst { key in it }
    if (row < 0) return rows.firstOrNull()?.firstOrNull() ?: key
    val column = rows[row].indexOf(key)
    return when (direction) {
        NavDirection.LEFT -> rows[row].getOrNull(column - 1)
        NavDirection.RIGHT -> rows[row].getOrNull(column + 1)
        NavDirection.UP -> rows.getOrNull(row - 1)?.let { it[column.coerceAtMost(it.lastIndex)] }
        NavDirection.DOWN -> rows.getOrNull(row + 1)?.let { it[column.coerceAtMost(it.lastIndex)] }
    } ?: key
}

internal fun movedPin(order: List<String>, key: String, index: Int): List<String> {
    if (key !in order) return order
    return (order - key).toMutableList().apply { add(index.coerceIn(0, order.lastIndex), key) }
}
