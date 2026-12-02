package com.nendo.argosy.ui.screens.home

import com.nendo.argosy.data.model.ActiveSort
import com.nendo.argosy.data.model.SortOption
import com.nendo.argosy.data.repository.LibraryLinkMatches
import com.nendo.argosy.data.repository.LibraryLinkSummary
import com.nendo.argosy.data.repository.titleSortedMatches
import com.nendo.argosy.domain.model.LibraryLinkFilters
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class LibraryLinkResolutionsTest {

    private val seriesCalls = mutableListOf<Set<String>>()
    private val matchCalls = mutableListOf<Pair<LibraryLinkFilters, Set<Long>?>>()
    private val summaryCalls = mutableListOf<Pair<LibraryLinkMatches<*>, Boolean>>()
    private val stackCalls = mutableListOf<LibraryLinkMatches<*>>()
    private val loadedMatches = mutableMapOf<LibraryLinkFilters, LibraryLinkMatches<*>>()

    private val zelda = LibraryLinkFilters(series = setOf("Zelda"))
    private val snes = LibraryLinkFilters(platformIds = setOf(4L))

    private fun resolutions(gate: CompletableDeferred<Unit>? = null) = LibraryLinkResolutions(
        loadSeriesGameIds = { names ->
            gate?.await()
            seriesCalls += names
            setOf(1L, 2L)
        },
        loadMatches = { filters, seriesIds ->
            matchCalls += filters to seriesIds
            titleSortedMatches(emptyList(), filters.sort.descending).also { loadedMatches[filters] = it }
        },
        summarize = { matches, collapse ->
            summaryCalls += matches to collapse
            LibraryLinkSummary(gameCount = if (collapse) 1 else 2, coverGameId = 1L, gameIds = listOf(1L, 2L))
        },
        orderStack = { matches ->
            stackCalls += matches
            listOf(2L, 1L)
        }
    )

    @Test
    fun `a link, its stack and an auto folder on one rule share one series lookup and one match scan`() = runTest {
        val links = resolutions()

        links.summary(zelda)
        links.stack(zelda)
        links.summary(zelda, collapseSiblings = true)

        assertEquals(listOf(setOf("Zelda")), seriesCalls)
        assertEquals(listOf(zelda to setOf(1L, 2L)), matchCalls)
        val scanned = summaryCalls.first().first
        assertSame(scanned, summaryCalls.last().first)
        assertSame(scanned, stackCalls.single())
    }

    @Test
    fun `the stack orders the matches loaded for the rule's own sort`() = runTest {
        val byLastPlayed = zelda.copy(sort = ActiveSort(SortOption.LAST_PLAYED))
        val links = resolutions()

        links.stack(zelda)
        links.stack(byLastPlayed)

        assertEquals(listOf(zelda, byLastPlayed), matchCalls.map { it.first })
        assertSame(loadedMatches.getValue(byLastPlayed), stackCalls.last())
    }

    @Test
    fun `the same summary asked twice in one publish is computed once`() = runTest {
        val links = resolutions()

        val first = links.summary(zelda)
        val second = links.summary(zelda)

        assertEquals(first, second)
        assertEquals(1, summaryCalls.size)
    }

    @Test
    fun `a collapsed and a plain summary of one rule are two answers`() = runTest {
        val links = resolutions()

        assertEquals(2, links.summary(zelda).gameCount)
        assertEquals(1, links.summary(zelda, collapseSiblings = true).gameCount)
        assertEquals(listOf(false, true), summaryCalls.map { it.second })
    }

    @Test
    fun `a rule without series never looks series up`() = runTest {
        val links = resolutions()

        links.summary(snes)
        links.stack(snes)

        assertEquals(emptyList<Set<String>>(), seriesCalls)
        assertNull(matchCalls.single().second)
    }

    @Test
    fun `concurrent callers waiting on one lookup share it`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val links = resolutions(gate)

        val a = async { links.summary(zelda) }
        val b = async { links.summary(zelda) }
        val c = async { links.stack(zelda) }
        runCurrent()
        gate.complete(Unit)

        assertEquals(a.await(), b.await())
        c.await()
        assertEquals(1, seriesCalls.size)
        assertEquals(1, matchCalls.size)
        assertEquals(1, summaryCalls.size)
    }

    @Test
    fun `a fresh publish asks again`() = runTest {
        resolutions().summary(zelda)
        resolutions().summary(zelda)

        assertEquals(2, matchCalls.size)
        assertEquals(2, summaryCalls.size)
    }
}
