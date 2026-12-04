package com.nendo.argosy.data.repository

import com.nendo.argosy.data.local.entity.MissingLocalGame
import com.nendo.argosy.data.metadata.RomSearchOutcome
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class MissingLocalGamesRepositoryTest {

    @get:Rule
    val temp = TemporaryFolder()

    private class FakeStore(games: List<MissingLocalGame>) : MissingLocalGameStore {
        val games = MutableStateFlow(games)
        val relinked = mutableListOf<Pair<Long, String>>()

        override fun observe(): Flow<List<MissingLocalGame>> = games

        override suspend fun game(gameId: Long): MissingLocalGame? = games.value.firstOrNull { it.id == gameId }

        override suspend fun relink(gameId: Long, path: String): Boolean {
            relinked += gameId to path
            games.value = games.value.filterNot { it.id == gameId }
            return true
        }

        override suspend fun delete(gameId: Long): Boolean {
            val before = games.value.size
            games.value = games.value.filterNot { it.id == gameId }
            return games.value.size < before
        }
    }

    private fun game(id: Long, path: String?) = MissingLocalGame(
        id = id,
        title = "Game $id",
        platformId = -1001,
        platformSlug = "snes",
        platformName = "Super Nintendo",
        localPath = path,
        crcHash = null,
        md5Hash = null,
        sha1Hash = null
    )

    private fun TestScope.repository(
        store: FakeStore,
        outcomes: Map<Long, RomSearchOutcome> = emptyMap(),
        counted: MutableList<Collection<Long>> = mutableListOf()
    ) = MissingLocalGamesRepository(
        CoroutineScope(StandardTestDispatcher(testScheduler) + SupervisorJob()),
        store,
        { _, onProgress ->
            onProgress(3)
            outcomes
        },
        { counted += it }
    )

    @Test
    fun `deleting a missing game removes its row and leaves its save files on disk`() = runTest {
        val save = File(temp.newFolder("saves", "snes"), "Game 1.srm").apply { writeText("save") }
        val state = File(temp.newFolder("states"), "Game 1.state").apply { writeText("state") }
        val store = FakeStore(listOf(game(1, "/roms/Game 1.sfc"), game(2, "/roms/Game 2.sfc")))
        val counted = mutableListOf<Collection<Long>>()

        val deleted = repository(store, counted = counted).delete(listOf(store.games.value.first()))

        assertEquals(1, deleted)
        assertEquals(listOf(2L), store.games.value.map { it.id })
        assertTrue(save.exists())
        assertTrue(state.exists())
        assertEquals(listOf<Collection<Long>>(setOf(-1001L)), counted)
    }

    @Test
    fun `a search relinks found games, queues ambiguous ones and reports progress outside any screen`() = runTest {
        val store = FakeStore(listOf(game(1, "/old/a.sfc"), game(2, "/old/b.sfc"), game(3, "/old/c.sfc")))
        val repository = repository(
            store,
            outcomes = mapOf(
                1L to RomSearchOutcome.Found("/new/a.sfc", byHash = true),
                2L to RomSearchOutcome.Ambiguous(listOf("/x/b.sfc", "/y/b.sfc")),
                3L to RomSearchOutcome.NotFound
            )
        )

        assertTrue(repository.startSearch(store.games.value))
        assertFalse(repository.startSearch(store.games.value))
        assertTrue(repository.search.value.running)
        advanceUntilIdle()

        val search = repository.search.value
        assertFalse(search.running)
        assertEquals(3, search.scannedFiles)
        assertEquals(1, search.lastFound)
        assertEquals(setOf(3L), search.notFoundIds)
        assertEquals(listOf(2L), search.choices.map { it.gameId })
        assertEquals(listOf(1L to "/new/a.sfc"), store.relinked)

        repository.pickChoice(2, "/y/b.sfc")
        advanceUntilIdle()

        assertTrue(repository.search.value.choices.isEmpty())
        assertEquals(2L to "/y/b.sfc", store.relinked.last())
    }
}
