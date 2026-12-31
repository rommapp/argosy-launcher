package com.nendo.argosy.ui.screens.home.retro

import com.nendo.argosy.ui.screens.home.HomeGameUi
import com.nendo.argosy.ui.screens.home.HomeRow
import com.nendo.argosy.ui.screens.home.HomeRowItem
import com.nendo.argosy.ui.screens.home.HomeUiState
import com.nendo.argosy.domain.model.HomeLayoutKind
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RetroGroupsTest {

    private fun game(id: Long, title: String, sortTitle: String = title) = mockk<HomeGameUi>(relaxed = true).also {
        every { it.id } returns id
        every { it.title } returns title
        every { it.sortTitle } returns sortTitle
    }

    private val alphabet = ('A'..'J').flatMap { letter -> (1..3).map { "$letter$it" } }

    @Test
    fun `thirty games in title order split by letter`() {
        val groups = retroGroupsOf(alphabet)

        assertEquals(('A'..'J').map { it.toString() }, groups.map { it.label })
        assertEquals(3..5, groups[1].range)
    }

    @Test
    fun `a shorter list, one letter and a list in another order don't split`() {
        assertEquals(emptyList<RetroGroup>(), retroGroupsOf(alphabet.dropLast(1)))
        assertEquals(emptyList<RetroGroup>(), retroGroupsOf(List(40) { "A$it" }))
        assertEquals(emptyList<RetroGroup>(), retroGroupsOf(alphabet + "A9"))
    }

    @Test
    fun `digits and signs share one group ahead of the letters`() {
        val games = listOf(game(1, "Banjo"), game(2, "7th Saga"), game(3, "actraiser"), game(4, "'Splosion"), game(5, "1942"))
        val ordered = retroOrder(games)

        assertEquals(listOf(4L, 5L, 2L, 3L, 1L), ordered.map { it.id })
        assertEquals("#", retroGroupsOf(List(30) { "$it" } + "A").first().label)
    }

    @Test
    fun `titles in Chinese characters and Hangul share the last group`() {
        val groups = retroGroupsOf(alphabet + listOf("ゼルダ", "獣魔奉還", "龍虎の拳", "코난"))

        assertEquals(listOf("J", "ゼ", "..."), groups.takeLast(3).map { it.label })
        assertEquals(3, groups.last().range.count())
    }

    @Test
    fun `a game without a sort title is ordered by its title`() {
        val games = listOf(game(1, "Zelda", sortTitle = ""), game(2, "Aladdin"))

        assertEquals(listOf(2L, 1L), retroOrder(games).map { it.id })
    }

    @Test
    fun `the row under the cursor splits unless it is Continue or the picks`() {
        val games = alphabet.mapIndexed { index, title -> game(index.toLong(), title) }
        val state = HomeUiState(
            layoutKind = HomeLayoutKind.RETRO,
            recentGames = games,
            recommendedGames = games,
            steamGames = games
        )

        assertEquals(10, retroGroups(state.copy(currentRow = HomeRow.Steam)).size)
        assertEquals(0, retroGroups(state.copy(currentRow = HomeRow.Continue)).size)
        assertEquals(0, retroGroups(state.copy(currentRow = HomeRow.Recommendations)).size)
    }

    @Test
    fun `the row holds games and titles only, with no View All card`() {
        val state = HomeUiState(layoutKind = HomeLayoutKind.RETRO, currentRow = HomeRow.Steam, steamGames = listOf(game(1, "A")))

        assertEquals(1, state.currentItems.size)
        assertEquals(1, state.currentItems.filterIsInstance<HomeRowItem.Game>().size)
    }

    @Test
    fun `the letters beside the current one go round when there are more than two`() {
        val three = retroGroupsOf(List(10) { "A" } + List(10) { "B" } + List(10) { "C" })
        val two = retroGroupsOf(List(15) { "A" } + List(15) { "B" })

        assertEquals("C", three.beside(0, -1)?.label)
        assertEquals("B", three.beside(0, 1)?.label)
        assertEquals("A", three.beside(29, 1)?.label)
        assertNull(two.beside(0, -1))
        assertEquals("B", two.beside(0, 1)?.label)
        assertNull(emptyList<RetroGroup>().beside(0, 1))
    }
}
