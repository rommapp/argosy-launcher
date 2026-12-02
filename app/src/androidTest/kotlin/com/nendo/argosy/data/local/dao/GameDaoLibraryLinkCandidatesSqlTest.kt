package com.nendo.argosy.data.local.dao

import androidx.room.Room
import androidx.sqlite.db.SimpleSQLiteQuery
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nendo.argosy.data.local.ALauncherDatabase
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.PlatformEntity
import com.nendo.argosy.data.model.ActiveSort
import com.nendo.argosy.data.model.ArtSlot
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.repository.LibraryLinkMatches
import com.nendo.argosy.data.repository.sortedMatches
import com.nendo.argosy.data.repository.titleSortedMatches
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GameDaoLibraryLinkCandidatesSqlTest {

    private lateinit var db: ALauncherDatabase
    private lateinit var gameDao: GameDao
    private lateinit var artDao: GameArtDao

    private val enabledPlatform = 1L
    private val disabledPlatform = 2L
    private val secondEnabledPlatform = 3L

    private fun game(
        id: Long,
        sortTitle: String,
        platformId: Long = enabledPlatform,
        visible: Boolean = true,
        favorite: Boolean = false,
        localPath: String? = null
    ) = GameEntity(
        id = id,
        platformId = platformId,
        platformSlug = "p$platformId",
        title = sortTitle,
        sortTitle = sortTitle,
        localPath = localPath,
        rommId = 100L + id,
        igdbId = null,
        source = if (localPath != null) GameSource.ROMM_SYNCED else GameSource.ROMM_REMOTE,
        isFavorite = favorite,
        siblingGroupKey = if (sortTitle == "alpha") "group-alpha" else null,
        isGroupVisible = visible
    )

    @Before
    fun setup() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(
            InstrumentationRegistry.getInstrumentation().targetContext,
            ALauncherDatabase::class.java
        ).allowMainThreadQueries().build()
        gameDao = db.gameDao()
        artDao = db.gameArtDao()
        db.platformDao().insert(
            PlatformEntity(id = enabledPlatform, slug = "p1", name = "P1", shortName = "P1", romExtensions = "a")
        )
        db.platformDao().insert(
            PlatformEntity(
                id = disabledPlatform, slug = "p2", name = "P2", shortName = "P2", romExtensions = "b",
                isVisible = false
            )
        )
        db.platformDao().insert(
            PlatformEntity(id = secondEnabledPlatform, slug = "p3", name = "P3", shortName = "P3", romExtensions = "c")
        )
        gameDao.insert(game(id = 1L, sortTitle = "alpha", visible = false))
        gameDao.insert(game(id = 2L, sortTitle = "alpha", visible = true, localPath = "/roms/2.a"))
        gameDao.insert(game(id = 3L, sortTitle = "beta"))
        gameDao.insert(game(id = 4L, sortTitle = "gamma", platformId = secondEnabledPlatform))
        gameDao.insert(game(id = 5L, sortTitle = "delta", platformId = disabledPlatform))
        gameDao.insert(game(id = 6L, sortTitle = "epsilon"))
        gameDao.insert(game(id = 7L, sortTitle = "zeta", favorite = true))
        gameDao.insert(game(id = 8L, sortTitle = "alpha", platformId = secondEnabledPlatform, favorite = true))
        artDao.setCached(1L, ArtSlot.COVER, "/covers/1.jpg", null)
        artDao.setCached(3L, ArtSlot.COVER, "/covers/3.jpg", null)
        artDao.setOverride(3L, ArtSlot.COVER, "   ")
        artDao.setSourceUrl(4L, ArtSlot.COVER, "https://romm/covers/4.png")
        artDao.setCached(6L, ArtSlot.COVER, "/covers/6.jpg", null)
        artDao.setCached(7L, ArtSlot.LOGO, "/logos/7.png", null)
        db.userRomsHiddenDao().hide(null, 6L)
        Unit
    }

    @After
    fun tearDown() {
        db.close()
    }

    private data class Listing(val ids: List<Long>, val coverGameId: Long?)

    private fun previousQuery(source: String, collapseSiblings: Boolean, platformIds: List<Long>): Listing {
        val platformClause = if (platformIds.isEmpty()) "" else "AND platformId IN (${platformIds.joinToString()})"
        val sql = """
            SELECT games.id, $RESOLVED_ART_SQL AS coverPath FROM games
            $COVER_ART_JOIN
            WHERE (
                (?1 = 'HIDDEN') = EXISTS (SELECT 1 FROM user_roms_hidden h WHERE h.gameId = games.id AND (h.ownerUserId IS NULL OR h.ownerUserId IS ?2))
            )
            AND (?3 = 0 OR isGroupVisible = 1)
            $platformClause
            AND (?1 != 'FAVORITES' OR isFavorite = 1)
            AND (?1 != 'PLAYABLE' OR $PLAYABLE_SOURCE_SQL)
            AND $ENABLED_PLATFORM_SQL
            ORDER BY sortTitle ASC
        """
        val rows = mutableListOf<Pair<Long, String?>>()
        db.query(SimpleSQLiteQuery(sql, arrayOf<Any?>(source, null, if (collapseSiblings) 1 else 0))).use { cursor ->
            while (cursor.moveToNext()) {
                rows += cursor.getLong(0) to (if (cursor.isNull(1)) null else cursor.getString(1))
            }
        }
        return Listing(
            ids = rows.map { it.first },
            coverGameId = rows.firstOrNull { !it.second.isNullOrBlank() }?.first
        )
    }

    private suspend fun wideMatches(source: String, platformIds: List<Long>) = sortedMatches(
        gameDao.getLibraryLinkCandidates(
            ownerUserId = null,
            platformCount = platformIds.size,
            platformIds = platformIds,
            source = source
        ),
        ActiveSort()
    )

    private suspend fun narrowMatches(source: String, platformIds: List<Long>) = titleSortedMatches(
        gameDao.getLibraryLinkTitleRows(
            ownerUserId = null,
            platformCount = platformIds.size,
            platformIds = platformIds,
            source = source
        ),
        descending = false
    )

    private suspend fun listing(matches: LibraryLinkMatches<*>, collapseSiblings: Boolean): Listing {
        val ids = matches.listed(collapseSiblings).map { it.id }
        return Listing(ids = ids, coverGameId = artDao.firstWithCover(ids))
    }

    private suspend fun currentQuery(source: String, collapseSiblings: Boolean, platformIds: List<Long>): Listing =
        listing(wideMatches(source, platformIds), collapseSiblings)

    private fun assertSameListing(source: String, collapseSiblings: Boolean, platformIds: List<Long> = emptyList()) =
        runBlocking {
            val label = "source=$source collapse=$collapseSiblings platforms=$platformIds"
            val previous = previousQuery(source, collapseSiblings, platformIds)
            assertEquals(label, previous, currentQuery(source, collapseSiblings, platformIds))
            assertEquals(label, previous, listing(narrowMatches(source, platformIds), collapseSiblings))
        }

    private fun assertSameStack(source: String, platformIds: List<Long> = emptyList()) = runBlocking {
        assertEquals(
            "source=$source platforms=$platformIds",
            wideMatches(source, platformIds).stack(),
            narrowMatches(source, platformIds).stack()
        )
    }

    @Test
    fun every_source_and_sibling_mode_lists_what_the_per_mode_query_listed() {
        listOf("ALL", "FAVORITES", "PLAYABLE", "HIDDEN").forEach { source ->
            listOf(false, true).forEach { collapse ->
                assertSameListing(source, collapse)
                assertSameListing(source, collapse, listOf(enabledPlatform))
                assertSameListing(source, collapse, listOf(enabledPlatform, secondEnabledPlatform))
                assertSameListing(source, collapse, listOf(disabledPlatform))
            }
        }
    }

    @Test
    fun title_rows_stack_like_full_candidates_for_every_source() {
        listOf("ALL", "FAVORITES", "PLAYABLE", "HIDDEN").forEach { source ->
            assertSameStack(source)
            assertSameStack(source, listOf(enabledPlatform))
            assertSameStack(source, listOf(enabledPlatform, secondEnabledPlatform))
            assertSameStack(source, listOf(disabledPlatform))
        }
    }

    @Test
    fun all_games_lists_every_member_or_one_per_group_with_the_first_real_cover() = runBlocking {
        val plain = currentQuery("ALL", collapseSiblings = false, platformIds = emptyList())
        val collapsed = currentQuery("ALL", collapseSiblings = true, platformIds = emptyList())

        assertEquals(setOf(1L, 2L, 8L), plain.ids.take(3).toSet())
        assertEquals(listOf(3L, 4L, 7L), plain.ids.drop(3))
        assertEquals(1L, plain.coverGameId)
        assertEquals(setOf(2L, 8L), collapsed.ids.take(2).toSet())
        assertEquals(listOf(3L, 4L, 7L), collapsed.ids.drop(2))
        assertEquals(4L, collapsed.coverGameId)
    }

    @Test
    fun a_cover_past_the_first_probe_chunk_is_still_found() = runBlocking {
        val ids = (1000L until 1250L).toList()
        ids.forEach { gameDao.insert(game(id = it, sortTitle = "omega $it")) }
        artDao.setCached(1240L, ArtSlot.COVER, "/covers/1240.jpg", null)

        assertEquals(1240L, artDao.firstWithCover(ids))
        assertEquals(null, artDao.firstWithCover(ids.take(200)))
    }
}
