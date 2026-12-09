package com.nendo.argosy.data.local.dao

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nendo.argosy.data.local.ALauncherDatabase
import com.nendo.argosy.data.local.entity.CheatEntity
import com.nendo.argosy.data.local.entity.CollectionEntity
import com.nendo.argosy.data.local.entity.CollectionGameEntity
import com.nendo.argosy.data.local.entity.CollectionType
import com.nendo.argosy.data.local.entity.EmulatorConfigEntity
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.GameUserOverlayEntity
import com.nendo.argosy.data.local.entity.PlatformEntity
import com.nendo.argosy.data.model.GameSource
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

@RunWith(AndroidJUnit4::class)
class GameDaoMoveChildRowsSqlTest {

    private lateinit var db: ALauncherDatabase
    private lateinit var gameDao: GameDao

    private val localId = 98L
    private val twinId = 700L
    private val activeOwner = 1L
    private val secondOwner = 2L

    private fun game(id: Long, source: GameSource, rommId: Long?) = GameEntity(
        id = id,
        platformId = 1L,
        platformSlug = "snes",
        title = "Ogre Battle",
        sortTitle = "ogre battle",
        localPath = if (source == GameSource.LOCAL_ONLY) "/storage/roms/snes/ogre.sfc" else null,
        rommId = rommId,
        igdbId = null,
        source = source
    )

    private fun cheat(gameId: Long, index: Int, userCreated: Boolean) = CheatEntity(
        gameId = gameId,
        cheatIndex = index,
        description = "cheat $index",
        code = "7E0000:0$index",
        isUserCreated = userCreated
    )

    @Before
    fun setup() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(
            InstrumentationRegistry.getInstrumentation().targetContext,
            ALauncherDatabase::class.java
        ).allowMainThreadQueries().build()
        gameDao = db.gameDao()
        db.platformDao().insert(
            PlatformEntity(id = 1L, slug = "snes", name = "SNES", shortName = "SNES", romExtensions = "sfc")
        )
        gameDao.insert(game(localId, GameSource.LOCAL_ONLY, rommId = null))
        gameDao.insert(game(twinId, GameSource.ROMM_REMOTE, rommId = 5314L))
        Unit
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun retireTwin() {
        gameDao.moveChildRows(twinId, localId)
        gameDao.delete(twinId)
    }

    @Test
    fun collection_membership_of_the_twin_survives_on_the_local_game() = runBlocking {
        val collectionDao = db.collectionDao()
        val collectionId = collectionDao.insertCollection(CollectionEntity(name = "RPGs"))
        collectionDao.addGameToCollection(CollectionGameEntity(collectionId, twinId))

        retireTwin()

        assertEquals(listOf(localId), collectionDao.getGameIdsInCollection(collectionId))
    }

    @Test
    fun a_collection_both_games_belong_to_keeps_one_row_for_the_local_game() = runBlocking {
        val collectionDao = db.collectionDao()
        val collectionId = collectionDao.insertCollection(CollectionEntity(name = "RPGs"))
        collectionDao.addGameToCollection(CollectionGameEntity(collectionId, twinId))
        collectionDao.addGameToCollection(CollectionGameEntity(collectionId, localId))

        retireTwin()

        assertEquals(listOf(localId), collectionDao.getGameIdsInCollection(collectionId))
    }

    @Test
    fun a_second_accounts_favorite_on_the_twin_survives_on_the_local_game() = runBlocking {
        val overlayDao = db.gameUserOverlayDao()
        overlayDao.upsert(GameUserOverlayEntity(ownerUserId = secondOwner, gameId = twinId, isFavorite = true, userRating = 8))

        retireTwin()

        val moved = overlayDao.get(secondOwner, localId)!!
        assertTrue(moved.isFavorite)
        assertEquals(8, moved.userRating)
    }

    @Test
    fun an_overlay_the_local_game_already_holds_for_the_same_account_is_kept() = runBlocking {
        val overlayDao = db.gameUserOverlayDao()
        overlayDao.upsert(GameUserOverlayEntity(ownerUserId = activeOwner, gameId = localId, userRating = 3))
        overlayDao.upsert(GameUserOverlayEntity(ownerUserId = activeOwner, gameId = twinId, userRating = 9))
        overlayDao.upsert(GameUserOverlayEntity(ownerUserId = secondOwner, gameId = twinId, isFavorite = true))

        retireTwin()

        assertEquals(3, overlayDao.get(activeOwner, localId)!!.userRating)
        assertTrue(overlayDao.get(secondOwner, localId)!!.isFavorite)
        assertEquals(2, overlayDao.getRowsForGame(localId).size)
    }

    @Test
    fun the_local_games_own_emulator_config_wins_over_the_twins() = runBlocking {
        val configDao = db.emulatorConfigDao()
        configDao.insert(EmulatorConfigEntity(platformId = null, gameId = twinId, packageName = "twin.emu", displayName = null, coreName = null))
        configDao.insert(EmulatorConfigEntity(platformId = null, gameId = localId, packageName = "local.emu", displayName = null, coreName = null))

        retireTwin()

        assertEquals("local.emu", configDao.getByGameId(localId)?.packageName)
    }

    @Test
    fun the_twins_emulator_config_moves_when_the_local_game_has_none() = runBlocking {
        val configDao = db.emulatorConfigDao()
        configDao.insert(EmulatorConfigEntity(platformId = null, gameId = twinId, packageName = "twin.emu", displayName = null, coreName = null))

        retireTwin()

        assertEquals("twin.emu", configDao.getByGameId(localId)?.packageName)
    }

    @Test
    fun user_cheats_always_move_and_server_cheats_move_only_to_a_game_without_any() = runBlocking {
        val cheatDao = db.cheatDao()
        cheatDao.insertAll(listOf(cheat(twinId, 0, userCreated = false), cheat(twinId, 1, userCreated = true)))
        cheatDao.insert(cheat(localId, 0, userCreated = false))

        retireTwin()

        val cheats = cheatDao.getCheatsForGame(localId)
        assertEquals(1, cheats.count { it.isUserCreated })
        assertEquals(1, cheats.count { !it.isUserCreated })
    }

    @Test
    fun a_bare_twin_owns_no_user_rows_and_a_genre_collection_does_not_change_that() = runBlocking {
        val collectionDao = db.collectionDao()
        val genreId = collectionDao.insertCollection(CollectionEntity(name = "RPG", type = CollectionType.GENRE))
        collectionDao.addGameToCollection(CollectionGameEntity(genreId, twinId))
        db.gameUserOverlayDao().upsert(GameUserOverlayEntity(ownerUserId = activeOwner, gameId = twinId))

        assertFalse(gameDao.ownsUserRows(twinId))
    }

    @Test
    fun a_twin_in_a_regular_collection_owns_user_rows() = runBlocking {
        val collectionDao = db.collectionDao()
        val collectionId = collectionDao.insertCollection(CollectionEntity(name = "Favourites"))
        collectionDao.addGameToCollection(CollectionGameEntity(collectionId, twinId))

        assertTrue(gameDao.ownsUserRows(twinId))
    }

    @Test
    fun a_second_accounts_rating_on_the_twin_counts_as_user_rows() = runBlocking {
        db.gameUserOverlayDao().upsert(GameUserOverlayEntity(ownerUserId = secondOwner, gameId = twinId, userRating = 6))

        assertTrue(gameDao.ownsUserRows(twinId))
    }

    @Test
    fun play_history_on_the_twin_row_counts_as_user_rows() = runBlocking {
        gameDao.insert(game(twinId, GameSource.ROMM_REMOTE, rommId = 5314L).copy(playTimeMinutes = 45))

        assertTrue(gameDao.ownsUserRows(twinId))
    }

    @Test
    fun server_cheats_move_when_the_local_game_has_none() = runBlocking {
        val cheatDao = db.cheatDao()
        cheatDao.insertAll(listOf(cheat(twinId, 0, userCreated = false), cheat(twinId, 1, userCreated = false)))

        retireTwin()

        assertEquals(2, cheatDao.getCheatsForGame(localId).size)
    }

    private fun sql(statement: String) = db.openHelper.writableDatabase.execSQL(statement)

    private fun count(query: String): Long =
        db.openHelper.readableDatabase.query(query).use { cursor -> cursor.moveToFirst(); cursor.getLong(0) }

    private fun longAt(query: String): Long? = db.openHelper.readableDatabase.query(query).use { row ->
        if (row.moveToFirst() && !row.isNull(0)) row.getLong(0) else null
    }

    private fun stringAt(query: String): String? = db.openHelper.readableDatabase.query(query).use { row ->
        if (row.moveToFirst() && !row.isNull(0)) row.getString(0) else null
    }

    private fun achievement(gameId: Long, raId: Long, unlockedAt: Long?, hardcoreAt: Long?) = sql(
        "INSERT INTO achievements (gameId, raId, title, points, ownerUserId, unlockedAt, unlockedHardcoreAt) " +
            "VALUES ($gameId, $raId, 'a$raId', 5, $activeOwner, ${unlockedAt ?: "NULL"}, ${hardcoreAt ?: "NULL"})"
    )

    private fun unlockOf(column: String, raId: Long): Long? =
        longAt("SELECT $column FROM achievements WHERE gameId = $localId AND raId = $raId AND ownerUserId = $activeOwner")

    @Test
    fun same_account_overlays_merge_instead_of_dropping_the_twins_values() = runBlocking {
        val overlayDao = db.gameUserOverlayDao()
        overlayDao.upsert(
            GameUserOverlayEntity(
                ownerUserId = activeOwner, gameId = localId, userRating = 3, playCount = 2,
                playTimeMinutes = 100, lastPlayed = Instant.ofEpochMilli(1_000)
            )
        )
        overlayDao.upsert(
            GameUserOverlayEntity(
                ownerUserId = activeOwner, gameId = twinId, isFavorite = true, userRating = 9, completion = 50,
                status = "PLAYING", backlogged = true, playCount = 5, playTimeMinutes = 40,
                lastPlayed = Instant.ofEpochMilli(2_000)
            )
        )

        retireTwin()

        val merged = overlayDao.get(activeOwner, localId)!!
        assertEquals(3, merged.userRating)
        assertTrue(merged.isFavorite)
        assertTrue(merged.backlogged)
        assertEquals(50, merged.completion)
        assertEquals("PLAYING", merged.status)
        assertEquals(5, merged.playCount)
        assertEquals(100, merged.playTimeMinutes)
        assertEquals(Instant.ofEpochMilli(2_000), merged.lastPlayed)
        assertEquals(1, overlayDao.getRowsForGame(localId).size)
    }

    @Test
    fun the_local_overlays_later_play_and_set_status_win_and_an_unset_rating_takes_the_twins() = runBlocking {
        val overlayDao = db.gameUserOverlayDao()
        overlayDao.upsert(
            GameUserOverlayEntity(
                ownerUserId = activeOwner, gameId = localId, status = "FINISHED", playCount = 4,
                lastPlayed = Instant.ofEpochMilli(3_000)
            )
        )
        overlayDao.upsert(
            GameUserOverlayEntity(
                ownerUserId = activeOwner, gameId = twinId, userRating = 7, status = "PLAYING", playCount = 4,
                lastPlayed = Instant.ofEpochMilli(2_000)
            )
        )
        overlayDao.upsert(
            GameUserOverlayEntity(ownerUserId = secondOwner, gameId = localId, lastPlayed = Instant.ofEpochMilli(1_000))
        )
        overlayDao.upsert(GameUserOverlayEntity(ownerUserId = secondOwner, gameId = twinId, lastPlayed = null))

        retireTwin()

        val merged = overlayDao.get(activeOwner, localId)!!
        assertEquals(7, merged.userRating)
        assertEquals("FINISHED", merged.status)
        assertEquals(4, merged.playCount)
        assertEquals(Instant.ofEpochMilli(3_000), merged.lastPlayed)
        assertEquals(Instant.ofEpochMilli(1_000), overlayDao.get(secondOwner, localId)!!.lastPlayed)
    }

    @Test
    fun a_null_local_last_played_takes_the_twins() = runBlocking {
        val overlayDao = db.gameUserOverlayDao()
        overlayDao.upsert(GameUserOverlayEntity(ownerUserId = activeOwner, gameId = localId))
        overlayDao.upsert(
            GameUserOverlayEntity(ownerUserId = activeOwner, gameId = twinId, lastPlayed = Instant.ofEpochMilli(2_000))
        )

        retireTwin()

        assertEquals(Instant.ofEpochMilli(2_000), overlayDao.get(activeOwner, localId)!!.lastPlayed)
    }

    @Test
    fun the_twins_games_row_user_columns_merge_into_the_local_game() = runBlocking {
        gameDao.insert(
            game(localId, GameSource.LOCAL_ONLY, rommId = null).copy(playTimeMinutes = 310, playCount = 1)
        )
        gameDao.insert(
            game(twinId, GameSource.ROMM_REMOTE, rommId = 5314L).copy(
                isFavorite = true, userRating = 6, playTimeMinutes = 30, playCount = 3,
                lastPlayed = Instant.ofEpochMilli(5_000), perGameSettingsEnabled = true
            )
        )

        retireTwin()

        val merged = gameDao.getById(localId)!!
        assertTrue(merged.isFavorite)
        assertEquals(6, merged.userRating)
        assertEquals(310, merged.playTimeMinutes)
        assertEquals(3, merged.playCount)
        assertEquals(Instant.ofEpochMilli(5_000), merged.lastPlayed)
        assertTrue(merged.perGameSettingsEnabled)
    }

    @Test
    fun the_local_games_own_rating_and_status_win_over_the_twins() = runBlocking {
        gameDao.insert(game(localId, GameSource.LOCAL_ONLY, rommId = null).copy(userRating = 4, status = "FINISHED"))
        gameDao.insert(game(twinId, GameSource.ROMM_REMOTE, rommId = 5314L).copy(userRating = 6, status = "PLAYING"))

        retireTwin()

        val merged = gameDao.getById(localId)!!
        assertEquals(4, merged.userRating)
        assertEquals("FINISHED", merged.status)
    }

    @Test
    fun achievement_unlocks_both_games_hold_keep_the_earliest_time() = runBlocking {
        achievement(localId, raId = 1, unlockedAt = 5_000, hardcoreAt = null)
        achievement(twinId, raId = 1, unlockedAt = 2_000, hardcoreAt = 2_000)
        achievement(localId, raId = 2, unlockedAt = 1_000, hardcoreAt = null)
        achievement(twinId, raId = 2, unlockedAt = 4_000, hardcoreAt = null)
        achievement(localId, raId = 3, unlockedAt = null, hardcoreAt = null)
        achievement(twinId, raId = 3, unlockedAt = 3_000, hardcoreAt = null)
        achievement(localId, raId = 4, unlockedAt = 6_000, hardcoreAt = null)
        achievement(twinId, raId = 4, unlockedAt = 6_000, hardcoreAt = null)

        retireTwin()

        assertEquals(2_000L, unlockOf("unlockedAt", 1))
        assertEquals(2_000L, unlockOf("unlockedHardcoreAt", 1))
        assertEquals(1_000L, unlockOf("unlockedAt", 2))
        assertEquals(3_000L, unlockOf("unlockedAt", 3))
        assertEquals(6_000L, unlockOf("unlockedAt", 4))
        assertEquals(null, unlockOf("unlockedHardcoreAt", 2))
    }

    @Test
    fun a_game_tile_page_background_and_profile_assignment_follow_the_local_game() = runBlocking {
        sql(
            "INSERT INTO home_tiles (pageIndex, columnIndex, rowIndex, columnSpan, rowSpan, targetType, gameId, createdAt) " +
                "VALUES (0, 0, 0, 1, 1, 'GAME', $twinId, 0)"
        )
        sql(
            "INSERT INTO home_grid_pages (sortOrder, backgroundKind, backgroundGameId, audioKind, createdAt) " +
                "VALUES (0, 'GAME', $twinId, 'NONE', 0)"
        )
        sql("INSERT INTO performance_profile_assignments (tier, scopeKey, profileId) VALUES ('game', '$twinId', 'user:a')")

        retireTwin()

        assertEquals(localId, longAt("SELECT gameId FROM home_tiles WHERE targetType = 'GAME'"))
        assertEquals(localId, longAt("SELECT backgroundGameId FROM home_grid_pages"))
        assertEquals("user:a", stringAt("SELECT profileId FROM performance_profile_assignments WHERE scopeKey = '$localId'"))
    }

    @Test
    fun the_local_games_own_profile_assignment_wins_over_the_twins() = runBlocking {
        sql("INSERT INTO performance_profile_assignments (tier, scopeKey, profileId) VALUES ('game', '$localId', 'user:local')")
        sql("INSERT INTO performance_profile_assignments (tier, scopeKey, profileId) VALUES ('game', '$twinId', 'user:twin')")

        retireTwin()

        assertEquals("user:local", stringAt("SELECT profileId FROM performance_profile_assignments WHERE scopeKey = '$localId'"))
    }

    @Test
    fun a_home_tile_page_background_or_profile_assignment_counts_as_user_rows() = runBlocking {
        val owners = listOf(
            "INSERT INTO home_tiles (pageIndex, columnIndex, rowIndex, columnSpan, rowSpan, targetType, gameId, createdAt) " +
                "VALUES (0, 0, 0, 1, 1, 'GAME', $twinId, 0)" to "DELETE FROM home_tiles",
            "INSERT INTO home_grid_pages (sortOrder, backgroundKind, backgroundGameId, audioKind, createdAt) " +
                "VALUES (0, 'GAME', $twinId, 'NONE', 0)" to "DELETE FROM home_grid_pages",
            "INSERT INTO performance_profile_assignments (tier, scopeKey, profileId) VALUES ('game', '$twinId', 'user:a')" to
                "DELETE FROM performance_profile_assignments"
        )
        assertFalse(gameDao.ownsUserRows(twinId))
        for ((insert, clear) in owners) {
            sql(insert)
            assertTrue(insert, gameDao.ownsUserRows(twinId))
            sql(clear)
        }
    }

    @Test
    fun every_table_moveChildRows_leaves_behind_holds_the_twin() = runBlocking {
        val unmoved = mapOf(
            "download_queue" to "INSERT INTO download_queue (gameId, rommId, fileName, gameTitle, platformSlug, " +
                "bytesDownloaded, totalBytes, state, createdAt, isMultiFileRom) " +
                "VALUES ($twinId, 5314, 'f', 't', 'snes', 0, 1, 'QUEUED', 0, 0)",
            "pending_sync_queue" to "INSERT INTO pending_sync_queue (gameId, rommId, syncType, priority, payloadJson, " +
                "status, retryCount, maxRetries, createdAt, updatedAt) " +
                "VALUES ($twinId, 5314, 'SAVE_FILE', 2, '{}', 'PENDING', 0, 3, 0, 0)",
            "save_cache" to "INSERT INTO save_cache (gameId, emulatorId, cachedAt, saveSize, cachePath, isLocked, " +
                "cheatsUsed, isHardcore, isRollback, needsRemoteSync) VALUES ($twinId, 'e', 0, 1, '/c', 0, 0, 0, 0, 0)",
            "save_sync" to "INSERT INTO save_sync (gameId, rommId, emulatorId, syncStatus, userSelectedRestorePoint) " +
                "VALUES ($twinId, 5314, 'e', 'SYNCED', 0)",
            "save_channels" to "INSERT INTO save_channels (gameId, channelName, isActive, createdAt) " +
                "VALUES ($twinId, 'c', 1, 0)",
            "snapshot_channels" to "INSERT INTO snapshot_channels (ownerUserId, gameId, label, channelId, romFileId, " +
                "updatedAt) VALUES ($activeOwner, $twinId, 'l', 'c', 1, 0)",
            "pending_conflicts" to "INSERT INTO pending_conflicts (gameId, fileName, reason, discoveredAt, dismissed) " +
                "VALUES ($twinId, 'f', 'r', 0, 0)",
            "save_ownership" to "INSERT INTO save_ownership (savePath, emulatorId, transitionState, updatedAt, gameId) " +
                "VALUES ('/s', 'e', 'OWNED', 0, $twinId)",
            "state_cache" to "INSERT INTO state_cache (gameId, platformSlug, emulatorId, slotNumber, cachedAt, " +
                "stateSize, cachePath, isLocked) VALUES ($twinId, 'snes', 'e', 0, 0, 1, '/c', 0)",
            "state_ownership" to "INSERT INTO state_ownership (statePath, emulatorId, transitionState, updatedAt, gameId) " +
                "VALUES ('/s', 'e', 'OWNED', 0, $twinId)",
            "state_tombstones" to "INSERT INTO state_tombstones (gameId, rommSaveId, createdAt) VALUES ($twinId, 1, 0)"
        )
        assertFalse(gameDao.holdsUnmovedRows(twinId))
        for ((table, insert) in unmoved) {
            sql(insert)
            assertTrue(table, gameDao.holdsUnmovedRows(twinId))
            sql("DELETE FROM $table")
        }
    }

    @Test
    fun rows_moveChildRows_carries_do_not_hold_the_twin() = runBlocking {
        val collectionDao = db.collectionDao()
        val collectionId = collectionDao.insertCollection(CollectionEntity(name = "RPGs"))
        collectionDao.addGameToCollection(CollectionGameEntity(collectionId, twinId))
        db.gameUserOverlayDao().upsert(GameUserOverlayEntity(ownerUserId = activeOwner, gameId = twinId, isFavorite = true))
        sql(
            "INSERT INTO home_tiles (pageIndex, columnIndex, rowIndex, columnSpan, rowSpan, targetType, gameId, createdAt) " +
                "VALUES (0, 0, 0, 1, 1, 'GAME', $twinId, 0)"
        )
        sql("INSERT INTO play_sessions (gameId, gameTitle, platformSlug, startTime, endTime, continued, deviceId, " +
            "deviceManufacturer, deviceModel, activePlayMs, standbyMs) VALUES ($localId, 't', 'snes', 0, 1, 0, 'd', 'm', 'x', 1, 0)")

        assertFalse(gameDao.holdsUnmovedRows(twinId))
    }

    @Test
    fun play_history_music_and_queued_metadata_follow_the_local_game_and_finished_downloads_go() = runBlocking {
        sql("INSERT INTO play_sessions (gameId, gameTitle, platformSlug, startTime, endTime, continued, deviceId, " +
            "deviceManufacturer, deviceModel, activePlayMs, standbyMs) VALUES ($twinId, 't', 'snes', 0, 1, 0, 'd', 'm', 'x', 1, 0)")
        sql("INSERT INTO play_record_deletions (gameId, ownerUserId, deletedBefore) VALUES ($twinId, $activeOwner, 5)")
        sql("INSERT INTO play_record_deletions (gameId, ownerUserId, deletedBefore) VALUES ($twinId, $secondOwner, 7)")
        sql("INSERT INTO play_record_deletions (gameId, ownerUserId, deletedBefore) VALUES ($localId, $activeOwner, 9)")
        sql("INSERT INTO music_game_contexts (ownerKey, gameId, sessionStartTime, gameKey, platformSlug, gameTitle, " +
            "emulatorPackage, isBuiltIn) VALUES ($activeOwner, $twinId, 0, 'k', 'snes', 't', 'e', 0)")
        sql("INSERT INTO pending_sync_queue (gameId, rommId, syncType, priority, payloadJson, status, retryCount, " +
            "maxRetries, createdAt, updatedAt) VALUES ($twinId, 5314, 'FAVORITE', 2, '{}', 'PENDING', 0, 3, 0, 0)")
        sql("INSERT INTO download_queue (gameId, rommId, fileName, gameTitle, platformSlug, bytesDownloaded, " +
            "totalBytes, state, createdAt, isMultiFileRom) VALUES ($twinId, 5314, 'f', 't', 'snes', 0, 1, 'FAILED', 0, 0)")

        assertFalse(gameDao.holdsUnmovedRows(twinId))
        gameDao.moveChildRows(twinId, localId)

        assertEquals(1L, count("SELECT COUNT(*) FROM play_sessions WHERE gameId = $localId"))
        assertEquals(9L, count("SELECT deletedBefore FROM play_record_deletions WHERE gameId = $localId AND ownerUserId = $activeOwner"))
        assertEquals(7L, count("SELECT deletedBefore FROM play_record_deletions WHERE gameId = $localId AND ownerUserId = $secondOwner"))
        assertEquals(1L, count("SELECT COUNT(*) FROM music_game_contexts WHERE gameId = $localId"))
        assertEquals(1L, count("SELECT COUNT(*) FROM pending_sync_queue WHERE gameId = $localId"))
        assertEquals(0L, count("SELECT COUNT(*) FROM download_queue"))
        for (table in listOf("play_sessions", "play_record_deletions", "music_game_contexts", "pending_sync_queue")) {
            assertEquals(table, 0L, count("SELECT COUNT(*) FROM $table WHERE gameId = $twinId"))
        }
    }

    @Test
    fun a_queued_save_sync_is_never_moved() = runBlocking {
        sql("INSERT INTO pending_sync_queue (gameId, rommId, syncType, priority, payloadJson, status, retryCount, " +
            "maxRetries, createdAt, updatedAt) VALUES ($twinId, 5314, 'SAVE_STATE', 2, '{}', 'PENDING', 0, 3, 0, 0)")

        gameDao.movePendingSyncRows(twinId, localId)

        assertEquals(1L, count("SELECT COUNT(*) FROM pending_sync_queue WHERE gameId = $twinId"))
    }
}
