package com.nendo.argosy.data.local.dao

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nendo.argosy.data.local.ALauncherDatabase
import com.nendo.argosy.data.local.entity.CollectionEntity
import com.nendo.argosy.data.local.entity.CollectionGameEntity
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.PlatformEntity
import com.nendo.argosy.data.model.ArtSlot
import com.nendo.argosy.data.model.GameSource
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The batched collection tile queries against the per-collection queries they replaced, which
 * are run here as raw SQL.
 */
@RunWith(AndroidJUnit4::class)
class CollectionDaoTileSummarySqlTest {

    private lateinit var db: ALauncherDatabase
    private lateinit var dao: CollectionDao

    private var rpgs = 0L
    private var noArt = 0L
    private var empty = 0L

    @Before
    fun setup() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(
            InstrumentationRegistry.getInstrumentation().targetContext,
            ALauncherDatabase::class.java
        ).allowMainThreadQueries().build()
        dao = db.collectionDao()
        db.platformDao().insert(
            PlatformEntity(id = 1L, slug = "snes", name = "SNES", shortName = "SNES", romExtensions = "sfc")
        )
        (1L..7L).forEach { id ->
            db.gameDao().insert(
                GameEntity(
                    id = id,
                    platformId = 1L,
                    platformSlug = "snes",
                    title = "Game $id",
                    sortTitle = "game $id",
                    localPath = null,
                    rommId = id,
                    igdbId = null,
                    source = GameSource.ROMM_REMOTE
                )
            )
        }
        val art = db.gameArtDao()
        listOf(1L, 2L, 4L).forEach { id ->
            art.setSourceUrl(id, ArtSlot.COVER, "https://romm/covers/$id.png")
            art.setCached(id, ArtSlot.COVER, "/img/covers/$id.jpg", "https://romm/covers/$id.png")
        }
        art.setSourceUrl(5L, ArtSlot.COVER, "https://romm/covers/5.png")
        art.setSourceUrl(6L, ArtSlot.COVER, "https://romm/covers/6.png")
        art.setOverride(6L, ArtSlot.COVER, "/img/covers/override_6.jpg")
        art.setSourceUrl(7L, ArtSlot.BACKGROUND, "https://romm/backgrounds/7.png")

        rpgs = dao.insertCollection(CollectionEntity(name = "RPGs"))
        noArt = dao.insertCollection(CollectionEntity(name = "No art"))
        empty = dao.insertCollection(CollectionEntity(name = "Empty"))
        (1L..6L).forEach { id ->
            dao.addGameToCollection(CollectionGameEntity(collectionId = rpgs, gameId = id, addedAt = 1_000L * id))
        }
        dao.addGameToCollection(CollectionGameEntity(collectionId = noArt, gameId = 7L, addedAt = 500L))
        dao.addGameToCollection(CollectionGameEntity(collectionId = noArt, gameId = 3L, addedAt = 600L))
        Unit
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun batched_covers_counts_and_cover_games_match_the_per_collection_queries() = runBlocking {
        val ids = listOf(rpgs, noArt, empty)
        val rows = ids.associateWith { dao.getNewestCoverRowsInCollection(it, 4) }
        val counts = dao.getGameCountsInCollections(ids).associate { it.collectionId to it.gameCount }

        ids.forEach { id ->
            assertEquals("cover paths of $id", oldCoverPaths(id), rows[id].orEmpty().map { it.coverPath })
            assertEquals("cover game of $id", oldCoverGameId(id), rows[id]?.firstOrNull()?.gameId)
            assertEquals("count of $id", oldCount(id), counts[id] ?: 0)
        }
    }

    @Test
    fun the_newest_four_covered_games_come_first_with_the_override_winning() = runBlocking {
        val paths = dao.getNewestCoverRowsInCollection(rpgs, 4).map { it.coverPath }

        assertEquals(
            listOf("/img/covers/override_6.jpg", "https://romm/covers/5.png", "/img/covers/4.jpg", "/img/covers/2.jpg"),
            paths
        )
    }

    @Test
    fun only_the_requested_collections_come_back() = runBlocking {
        assertEquals(setOf(rpgs), dao.getNewestCoverRowsInCollection(rpgs, 4).map { it.collectionId }.toSet())
        assertEquals(listOf(noArt), dao.getCollectionsByIds(listOf(noArt)).map { it.id })
    }

    private fun oldCoverPaths(collectionId: Long): List<String> = rawColumn(
        """
        SELECT $RESOLVED_ART_SQL FROM collection_games cg
        INNER JOIN game_art art ON art.gameId = cg.gameId AND art.slot = 'COVER'
        WHERE cg.collectionId = ? AND $RESOLVED_ART_SQL IS NOT NULL
        ORDER BY cg.addedAt DESC
        LIMIT 4
        """,
        collectionId
    ) { it.getString(0) }

    private fun oldCoverGameId(collectionId: Long): Long? = rawColumn(
        """
        SELECT cg.gameId FROM collection_games cg
        INNER JOIN game_art art ON art.gameId = cg.gameId AND art.slot = 'COVER'
        WHERE cg.collectionId = ? AND $RESOLVED_ART_SQL IS NOT NULL
        ORDER BY cg.addedAt DESC
        LIMIT 1
        """,
        collectionId
    ) { it.getLong(0) }.firstOrNull()

    private fun oldCount(collectionId: Long): Int = rawColumn(
        "SELECT COUNT(*) FROM collection_games WHERE collectionId = ?",
        collectionId
    ) { it.getInt(0) }.single()

    private fun <T> rawColumn(sql: String, arg: Long, read: (android.database.Cursor) -> T): List<T> =
        db.openHelper.readableDatabase.query(sql.trimIndent(), arrayOf<Any>(arg)).use { cursor ->
            buildList { while (cursor.moveToNext()) add(read(cursor)) }
        }
}
