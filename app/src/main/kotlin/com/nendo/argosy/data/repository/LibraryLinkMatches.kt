package com.nendo.argosy.data.repository

import com.nendo.argosy.data.local.dao.LibraryLinkCandidate
import com.nendo.argosy.data.local.dao.LibraryLinkRow
import com.nendo.argosy.data.local.dao.LibraryLinkTitleRow
import com.nendo.argosy.data.model.ActiveSort
import com.nendo.argosy.data.model.SortableProps
import com.nendo.argosy.data.model.flatOrdered
import com.nendo.argosy.data.model.titleOrdered

/**
 * Every game a library link's filters admit, sibling-group members included, in the candidate
 * query's title order. One instance answers the link's summary in either sibling mode and its
 * stack, which [stackOrder] orders by the sort the rows were fetched for.
 */
class LibraryLinkMatches<T : LibraryLinkRow>(
    private val rows: List<T>,
    private val stackOrder: (List<T>) -> List<T>
) {

    fun listed(collapseSiblings: Boolean): List<T> =
        if (collapseSiblings) rows.filter { it.isGroupVisible } else rows

    fun stack(): List<Long> = stackOrder(listed(collapseSiblings = true)).map { it.id }
}

fun titleSortedMatches(rows: List<LibraryLinkTitleRow>, descending: Boolean): LibraryLinkMatches<LibraryLinkTitleRow> =
    LibraryLinkMatches(rows) { listed -> titleOrdered(listed, descending) { it.sortTitle } }

fun sortedMatches(candidates: List<LibraryLinkCandidate>, sort: ActiveSort): LibraryLinkMatches<LibraryLinkCandidate> =
    LibraryLinkMatches(candidates) { listed -> flatOrdered(listed, sort, LibraryLinkCandidateProps) }

data class LibraryLinkSummary(
    val gameCount: Int,
    val coverGameId: Long?,
    val gameIds: List<Long> = emptyList()
)

internal object LibraryLinkCandidateProps : SortableProps<LibraryLinkCandidate> {
    override fun isInstalled(item: LibraryLinkCandidate) = item.isInstalled
    override fun isFavorite(item: LibraryLinkCandidate) = item.isFavorite
    override fun sortTitle(item: LibraryLinkCandidate) = item.sortTitle
    override fun rating(item: LibraryLinkCandidate) = item.rating
    override fun userRating(item: LibraryLinkCandidate) = item.userRating
    override fun userDifficulty(item: LibraryLinkCandidate) = item.userDifficulty
    override fun releaseYear(item: LibraryLinkCandidate) = item.releaseYear
    override fun playCount(item: LibraryLinkCandidate) = item.playCount
    override fun playTimeMinutes(item: LibraryLinkCandidate) = item.playTimeMinutes
    override fun lastPlayedEpochMilli(item: LibraryLinkCandidate) = item.lastPlayed
    override fun addedAtEpochMilli(item: LibraryLinkCandidate) = item.addedAt
}
