package com.nendo.argosy.data.repository

import com.nendo.argosy.data.local.dao.CollectionCoverRow
import com.nendo.argosy.data.local.dao.CollectionDao
import com.nendo.argosy.data.local.dao.CollectionGameCount
import com.nendo.argosy.data.local.entity.CollectionEntity
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CollectionRepositoryTileSummariesTest {

    private val dao = mockk<CollectionDao>()
    private val repository = CollectionRepository(dao, mockk(relaxed = true))

    @Test
    fun `each requested collection gets its name, count, covers and the game behind the first cover`() = runTest {
        coEvery { dao.getCollectionsByIds(listOf(1L, 2L, 3L)) } returns listOf(
            CollectionEntity(id = 1L, name = "RPGs"),
            CollectionEntity(id = 2L, name = "Bare")
        )
        coEvery { dao.getGameCountsInCollections(listOf(1L, 2L, 3L)) } returns listOf(
            CollectionGameCount(collectionId = 1L, gameCount = 9),
            CollectionGameCount(collectionId = 2L, gameCount = 3)
        )
        coEvery { dao.getNewestCoverRowsInCollection(1L, 4) } returns listOf(
            CollectionCoverRow(collectionId = 1L, gameId = 30L, coverPath = "/c/30.jpg"),
            CollectionCoverRow(collectionId = 1L, gameId = 20L, coverPath = "/c/20.jpg")
        )
        coEvery { dao.getNewestCoverRowsInCollection(2L, 4) } returns emptyList()

        val summaries = repository.getTileSummaries(listOf(1L, 2L, 3L, 1L))

        assertEquals(
            mapOf(
                1L to CollectionTileSummary("RPGs", listOf("/c/30.jpg", "/c/20.jpg"), 9, 30L),
                2L to CollectionTileSummary("Bare", emptyList(), 3, null)
            ),
            summaries
        )
    }

    @Test
    fun `no ids reads nothing`() = runTest {
        assertTrue(repository.getTileSummaries(emptyList()).isEmpty())
        coVerify(exactly = 0) { dao.getCollectionsByIds(any()) }
    }
}
