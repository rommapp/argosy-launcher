package com.nendo.argosy.ui.screens.home.retro

import com.nendo.argosy.ui.screens.collections.shelfJumpLabel
import com.nendo.argosy.ui.screens.home.HomeGameUi
import com.nendo.argosy.ui.screens.home.HomeRow
import com.nendo.argosy.ui.screens.home.HomeRowItem
import com.nendo.argosy.ui.screens.home.HomeUiState

const val RETRO_SPLIT_FROM = 30

const val RETRO_LOOP_FROM = 6

/**
 * A run of [range] in a row whose titles start with [label].
 */
data class RetroGroup(val label: String, val range: IntRange)

private val HomeGameUi.nameForOrder: String get() = sortTitle.ifBlank { title }

/**
 * [games] in title order, with digits and signs ahead of the letters.
 */
fun retroOrder(games: List<HomeGameUi>): List<HomeGameUi> =
    games.sortedWith(
        compareBy<HomeGameUi> { it.nameForOrder.firstOrNull()?.isLetter() == true }
            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.nameForOrder }
            .thenBy { it.id }
    )

private fun nameOf(item: HomeRowItem): String = when (item) {
    is HomeRowItem.Game -> item.game.nameForOrder
    is HomeRowItem.Media -> item.media.title
    is HomeRowItem.ViewAll, is HomeRowItem.Section -> ""
}

private const val OTHER_SCRIPTS = "..."

private fun labelOf(name: String): String {
    val label = shelfJumpLabel(name)
    val script = Character.UnicodeScript.of(label.first().code)
    val isWritten = script == Character.UnicodeScript.HAN || script == Character.UnicodeScript.HANGUL
    return if (isWritten) OTHER_SCRIPTS else label
}

/**
 * The letter groups of [names], with Chinese characters and Hangul sharing one, or nothing for a short list and one that isn't in title order.
 */
fun retroGroupsOf(names: List<String>): List<RetroGroup> {
    if (names.size < RETRO_SPLIT_FROM) return emptyList()
    val groups = mutableListOf<RetroGroup>()
    names.forEachIndexed { index, name ->
        val label = labelOf(name)
        val last = groups.lastOrNull()
        if (last?.label == label) {
            groups[groups.lastIndex] = last.copy(range = last.range.first..index)
        } else {
            groups += RetroGroup(label, index..index)
        }
    }
    val inOrder = groups.distinctBy { it.label }.size == groups.size
    return if (inOrder && groups.size > 1) groups else emptyList()
}

/**
 * The letter groups of the row under the cursor. Continue and For You never have any.
 */
fun retroGroups(state: HomeUiState): List<RetroGroup> = when (state.currentRow) {
    HomeRow.Continue, HomeRow.Recommendations -> emptyList()
    else -> retroGroupsOf(state.currentItems.map(::nameOf))
}

/**
 * The group [delta] steps from the one holding [index]. It goes round at either end when there are
 * more than two.
 */
fun List<RetroGroup>.beside(index: Int, delta: Int): RetroGroup? {
    val current = indexOfFirst { index in it.range }
    if (current < 0) return null
    return getOrNull(current + delta) ?: if (size > 2) this[(current + delta).mod(size)] else null
}
