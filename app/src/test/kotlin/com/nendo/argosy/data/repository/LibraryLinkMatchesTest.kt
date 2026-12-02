package com.nendo.argosy.data.repository

import com.nendo.argosy.data.local.dao.LibraryLinkCandidate
import com.nendo.argosy.data.local.dao.LibraryLinkTitleRow
import com.nendo.argosy.data.model.ActiveSort
import com.nendo.argosy.data.model.SortOption
import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryLinkMatchesTest {

    private val titles = listOf(
        "007 Racing", "alpha", "Alpha", "alpha", "beta", "Beta Quest", "eclair", "Eclair", "Elite",
        "zeta", "Zelda", "#hash", "[bracket]", "omega", "Omega", "Ys"
    )

    private val wide = titles.mapIndexed { index, title ->
        LibraryLinkCandidate(
            id = index + 1L,
            genre = "RPG",
            players = "1",
            sortTitle = title,
            isGroupVisible = index % 4 != 1,
            rating = (index * 7 % 100).toFloat(),
            lastPlayed = if (index % 3 == 0) null else index * 1000L
        )
    }

    private val narrow = wide.map { LibraryLinkTitleRow(it.id, it.sortTitle, it.isGroupVisible) }

    @Test
    fun `a title row stack orders like a full candidate stack in both directions`() {
        listOf(false, true).forEach { descending ->
            assertEquals(
                "descending=$descending",
                sortedMatches(wide, ActiveSort(SortOption.TITLE, descending)).stack(),
                titleSortedMatches(narrow, descending).stack()
            )
        }
    }

    @Test
    fun `title rows list the same games as full candidates in either sibling mode`() {
        listOf(false, true).forEach { collapse ->
            assertEquals(
                "collapse=$collapse",
                sortedMatches(wide, ActiveSort()).listed(collapse).map { it.id },
                titleSortedMatches(narrow, descending = false).listed(collapse).map { it.id }
            )
        }
    }

    @Test
    fun `a stack holds one game per sibling group`() {
        val stack = titleSortedMatches(narrow, descending = false).stack()

        assertEquals(narrow.filter { it.isGroupVisible }.map { it.id }.toSet(), stack.toSet())
        assertEquals(stack.size, stack.distinct().size)
    }

    @Test
    fun `a non-title sort orders by its own key`() {
        val stack = sortedMatches(wide, ActiveSort(SortOption.RATING)).stack()
        val ratings = stack.map { id -> wide.first { it.id == id }.rating ?: -1f }

        assertEquals(ratings.sortedDescending(), ratings)
    }
}
