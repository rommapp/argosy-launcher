package com.nendo.argosy.data.local.dao

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nendo.argosy.data.local.ALauncherDatabase
import com.nendo.argosy.data.local.entity.PlaySessionEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

@RunWith(AndroidJUnit4::class)
class PlaySessionDaoPrivateGamesSqlTest {

    private lateinit var db: ALauncherDatabase
    private lateinit var dao: PlaySessionDao
    private val start = Instant.parse("2026-12-02T10:00:00Z")
    private val end = Instant.parse("2026-12-02T11:00:00Z")

    @Before
    fun setup() {
        db = Room.inMemoryDatabaseBuilder(
            InstrumentationRegistry.getInstrumentation().targetContext,
            ALauncherDatabase::class.java
        ).allowMainThreadQueries().build()
        dao = db.playSessionDao()
    }

    @After
    fun tearDown() = db.close()

    private suspend fun insert(gameId: Long, igdbId: Long?) = dao.insert(
        PlaySessionEntity(
            userId = null, gameId = gameId, igdbId = igdbId, gameTitle = "Game $gameId", platformSlug = "gba",
            startTime = start, endTime = end, deviceId = "d", deviceManufacturer = "m", deviceModel = "d",
            activePlayMs = 3_600_000L, ownerUserId = OWNER
        )
    )

    private suspend fun totals(igdbIds: List<Long>, gameIds: List<Long>) =
        dao.getActiveMsPerGame(OWNER, start, 0L, 10, igdbIds, gameIds).map { it.gameId }.sorted()

    @Test
    fun a_private_game_is_left_out_by_igdb_id_or_by_local_id() = runBlocking {
        insert(gameId = 1L, igdbId = null)
        insert(gameId = 2L, igdbId = 1070L)
        insert(gameId = 3L, igdbId = 5L)

        assertEquals(listOf(1L, 2L, 3L), totals(emptyList(), emptyList()))
        assertEquals(listOf(1L, 3L), totals(listOf(1070L), emptyList()))
        assertEquals(listOf(2L, 3L), totals(emptyList(), listOf(1L)))
        assertEquals(listOf(3L), totals(listOf(1070L), listOf(1L)))
        assertFalse(dao.hasSessionsForOwnerInRange(OWNER, start, end, listOf(1070L, 5L), listOf(1L)))
    }

    private companion object {
        const val OWNER = 3L
    }
}
