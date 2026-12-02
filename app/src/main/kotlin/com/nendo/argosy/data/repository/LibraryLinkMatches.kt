package com.nendo.argosy.data.repository

import com.nendo.argosy.data.local.dao.LibraryLinkCandidate
import com.nendo.argosy.data.model.SortableProps

/**
 * Every game a library link's filters admit, sibling-group members included, in the candidate
 * query's title order. One instance answers the link's summary in either sibling mode and its stack.
 */
class LibraryLinkMatches(private val candidates: List<LibraryLinkCandidate>) {

    fun listed(collapseSiblings: Boolean): List<LibraryLinkCandidate> =
        if (collapseSiblings) candidates.filter { it.isGroupVisible } else candidates
}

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
