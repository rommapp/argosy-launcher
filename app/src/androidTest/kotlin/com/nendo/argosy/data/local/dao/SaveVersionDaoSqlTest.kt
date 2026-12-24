package com.nendo.argosy.data.local.dao

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nendo.argosy.data.local.ALauncherDatabase
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.GameFileEntity
import com.nendo.argosy.data.local.entity.PendingConflictEntity
import com.nendo.argosy.data.local.entity.PlatformEntity
import com.nendo.argosy.data.local.entity.SaveCacheEntity
import com.nendo.argosy.data.local.entity.SaveSyncEntity
import com.nendo.argosy.data.local.entity.SnapshotChannelEntity
import com.nendo.argosy.data.local.entity.StateCacheEntity
import com.nendo.argosy.data.model.GameSource
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

@RunWith(AndroidJUnit4::class)
class SaveVersionDaoSqlTest {

    private lateinit var db: ALauncherDatabase
    private lateinit var dao: SaveVersionDao

    @Before
    fun setup() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(
            InstrumentationRegistry.getInstrumentation().targetContext,
            ALauncherDatabase::class.java
        ).allowMainThreadQueries().build()
        dao = db.saveVersionDao()
        db.platformDao().insert(
            PlatformEntity(id = 1L, slug = "gba", name = "GBA", shortName = "GBA", romExtensions = "gba")
        )
        insertGame(GAME, PATH)
        insertGame(OTHER, "/roms/other.gba", mainRomFileId = 90L)
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun insertGame(id: Long, path: String, mainRomFileId: Long = 0, isMultiDisc: Boolean = false) {
        db.gameDao().insert(
            GameEntity(
                id = id, platformId = 1L, platformSlug = "gba", title = "g$id", sortTitle = "g$id", localPath = path,
                rommId = 700L + id, igdbId = null, source = GameSource.ROMM_SYNCED, mainRomFileId = mainRomFileId,
                isMultiDisc = isMultiDisc
            )
        )
    }

    private fun sync(romFileId: Long, channel: String? = "autosave", hash: String = "a", id: Long = 0) = SaveSyncEntity(
        id = id, gameId = GAME, rommId = 70L, emulatorId = "e", channelName = channel, localContentHash = hash,
        syncStatus = SaveSyncEntity.STATUS_SYNCED, ownerUserId = OWNER, romFileId = romFileId
    )

    private fun state(romFileId: Long, path: String = "a", gameId: Long = GAME, core: String? = "mgba") = StateCacheEntity(
        gameId = gameId, platformSlug = "gba", emulatorId = "e", slotNumber = 1, channelName = "Boss",
        cachedAt = Instant.EPOCH, stateSize = 1, cachePath = path, coreId = core, ownerUserId = OWNER, romFileId = romFileId
    )

    private fun held(romFileId: Long, snapshotId: Long) =
        SnapshotChannelEntity(OWNER, GAME, "default", "c", romFileId, snapshotId, "d", "h", "h", 0L)

    private fun conflict(romFileId: Long, slot: String) = PendingConflictEntity(
        gameId = GAME, rommSaveId = 50L, fileName = "f", slot = slot, localUpdatedAt = null, serverUpdatedAt = null,
        ownerUserId = OWNER, romFileId = romFileId
    )

    private fun longs(sql: String): List<Long> = db.openHelper.readableDatabase.query(sql).use { row ->
        buildList { while (row.moveToNext()) add(row.getLong(0)) }
    }

    private suspend fun cacheSave(gameId: Long, romFileId: Long): Long = db.saveCacheDao().insert(
        SaveCacheEntity(
            gameId = gameId, emulatorId = "e", cachedAt = Instant.EPOCH, saveSize = 1, cachePath = "c",
            channelName = "autosave", ownerUserId = OWNER, romFileId = romFileId
        )
    )

    @Test
    fun the_first_known_main_file_takes_over_the_waiting_records_of_its_game_only() = runBlocking {
        val save = cacheSave(GAME, romFileId = 0L)
        val version = cacheSave(GAME, romFileId = -5L)
        val other = cacheSave(OTHER, romFileId = 0L)
        db.saveSyncDao().upsert(sync(0L))
        db.saveSyncDao().upsert(sync(0L, channel = null))
        db.stateCacheDao().upsert(state(0L))

        dao.recordMainFile(GAME, PATH, 61L)

        assertEquals(61L, dao.mainFileOf(GAME))
        assertEquals(61L, db.saveCacheDao().getById(save)!!.romFileId)
        assertEquals(-5L, db.saveCacheDao().getById(version)!!.romFileId)
        assertEquals(0L, db.saveCacheDao().getById(other)!!.romFileId)
        assertEquals(listOf(61L, 61L), longs("SELECT romFileId FROM save_sync"))
        assertEquals(listOf(61L), longs("SELECT romFileId FROM state_cache"))
    }

    @Test
    fun a_waiting_record_whose_place_is_filled_stays_and_nothing_is_dropped() = runBlocking {
        db.saveSyncDao().replace(sync(0L, hash = "waiting"))
        db.saveSyncDao().replace(sync(61L, hash = "known"))
        db.stateCacheDao().replace(state(0L, path = "waiting"))
        db.stateCacheDao().replace(state(61L, path = "known"))

        dao.recordMainFile(GAME, PATH, 61L)

        assertEquals(listOf(0L, 61L), longs("SELECT romFileId FROM save_sync ORDER BY romFileId"))
        assertEquals(listOf(0L, 61L), longs("SELECT romFileId FROM state_cache ORDER BY romFileId"))
    }

    @Test
    fun another_main_file_leaves_the_old_records_and_another_path_changes_nothing() = runBlocking {
        dao.recordMainFile(GAME, PATH, 61L)
        val save = cacheSave(GAME, romFileId = 61L)

        dao.recordMainFile(GAME, "/roms/france.gba", 62L)
        assertEquals(61L, dao.mainFileOf(GAME))

        dao.recordMainFile(GAME, PATH, 63L)
        assertEquals(63L, dao.mainFileOf(GAME))
        assertEquals(61L, db.saveCacheDao().getById(save)!!.romFileId)
    }

    @Test
    fun one_file_record_at_the_game_s_path_names_its_main_file() = runBlocking {
        suspend fun addFile(rommFileId: Long?, path: String?) = db.gameFileDao().insert(
            GameFileEntity(
                gameId = GAME, rommFileId = rommFileId, fileName = "f", filePath = "p", category = "game",
                fileSize = 1L, localPath = path
            )
        )
        addFile(null, PATH)
        addFile(62L, "/roms/france.gba")
        assertNull(dao.recordedMainFile(GAME))

        addFile(61L, PATH)
        assertEquals(MainRomFile(PATH, 61L), dao.recordedMainFile(GAME))

        insertGame(GAME, PATH, isMultiDisc = true)
        assertNull(dao.recordedMainFile(GAME))

        insertGame(GAME, PATH)
        addFile(64L, PATH)
        assertNull(dao.recordedMainFile(GAME))
    }

    @Test
    fun a_sync_record_written_without_its_id_replaces_the_one_of_an_earlier_main_file() = runBlocking {
        db.saveSyncDao().upsert(sync(61L, hash = "old"))
        db.saveSyncDao().upsert(sync(63L, hash = "new"))

        val row = db.saveSyncDao().getByGame(GAME, OWNER).single()
        assertEquals("new", row.localContentHash)
        assertEquals(63L, row.romFileId)
    }

    @Test
    fun a_sync_record_rewritten_under_its_id_stays_one_row() = runBlocking {
        val id = db.saveSyncDao().upsert(sync(0L))
        dao.recordMainFile(GAME, PATH, 61L)

        db.saveSyncDao().upsert(sync(0L, hash = "read before the file was known", id = id))

        assertEquals(listOf(id), db.saveSyncDao().getByGame(GAME, OWNER).map { it.id })
    }

    @Test
    fun a_state_replaces_the_one_in_its_slot_whichever_file_that_named() = runBlocking {
        db.stateCacheDao().upsert(state(61L, path = "old"))
        db.stateCacheDao().upsert(state(63L, path = "new"))

        assertEquals(listOf("new"), db.stateCacheDao().getByGame(GAME, OWNER).map { it.cachePath })
    }

    @Test
    fun a_snapshot_channel_keeps_one_record_per_label() = runBlocking {
        db.snapshotChannelDao().upsert(held(61L, snapshotId = 41L))
        db.snapshotChannelDao().upsert(held(62L, snapshotId = 42L))

        assertEquals(42L, db.snapshotChannelDao().get(OWNER, GAME, "default")!!.heldSnapshotId)
        assertEquals(listOf(62L), longs("SELECT romFileId FROM snapshot_channels"))
    }

    @Test
    fun a_conflict_on_the_same_server_save_replaces_the_one_of_another_slot_or_file() = runBlocking {
        db.pendingConflictDao().upsert(conflict(61L, slot = "autosave"))
        db.pendingConflictDao().upsert(conflict(63L, slot = "Boss"))

        assertEquals(listOf("Boss"), db.pendingConflictDao().getOpenConflicts(listOf(OWNER)).map { it.slot })
    }

    @Test
    fun a_channel_is_registered_once_and_belongs_to_the_main_file() = runBlocking {
        val channels = db.saveChannelDao()
        dao.recordMainFile(GAME, PATH, 61L)
        channels.registerAndActivate(GAME, "Boss", OWNER)
        dao.recordMainFile(GAME, PATH, 63L)
        channels.registerAndActivate(GAME, "Boss", OWNER)

        val row = channels.getForGame(GAME, OWNER).single()
        assertEquals(61L, row.romFileId)
        assertEquals("Boss", channels.getActiveChannel(GAME, OWNER))
    }

    @Test
    fun a_moved_record_takes_the_new_game_s_main_file_and_never_a_held_slot() = runBlocking {
        val save = cacheSave(GAME, romFileId = 61L)
        db.stateCacheDao().upsert(state(80L, path = "theirs", gameId = OTHER))
        val mine = db.stateCacheDao().upsert(state(61L, path = "mine"))
        val syncRow = db.saveSyncDao().upsert(sync(61L))

        assertEquals(1, db.saveCacheDao().moveToGame(save, OTHER, "autosave"))
        assertEquals(1, db.saveSyncDao().moveToGame(syncRow, OTHER, "autosave"))
        assertEquals(0, db.stateCacheDao().moveToGame(mine, OTHER, "Boss"))
        assertEquals(1, db.stateCacheDao().moveToGame(mine, OTHER, "Second"))

        assertEquals(90L, db.saveCacheDao().getById(save)!!.romFileId)
        assertEquals(listOf(90L), longs("SELECT romFileId FROM save_sync"))
        assertEquals(90L, db.stateCacheDao().getById(mine)!!.romFileId)
    }

    @Test
    fun naming_a_core_or_an_emulator_never_doubles_a_slot_held_for_another_file() = runBlocking {
        db.stateCacheDao().replace(state(61L, path = "unnamed", core = "e"))
        db.stateCacheDao().replace(state(63L, path = "named", core = "mgba"))
        db.saveSyncDao().replace(sync(61L).copy(emulatorId = "old"))
        db.saveSyncDao().replace(sync(63L))
        db.stateCacheDao().replace(state(61L, path = "old").copy(emulatorId = "old"))

        db.stateCacheDao().nameCore(GAME, "e", "mgba")
        db.emulatorIdRekeyDao().rekey("old", "e")

        assertEquals(1L, longs("SELECT COUNT(*) FROM state_cache WHERE emulatorId = 'e' AND coreId = 'mgba'").single())
        assertEquals(1L, longs("SELECT COUNT(*) FROM save_sync WHERE emulatorId = 'e'").single())
        assertEquals(3L, longs("SELECT COUNT(*) FROM state_cache").single())
        assertEquals(2L, longs("SELECT COUNT(*) FROM save_sync").single())
    }

    private companion object {
        const val GAME = 1L
        const val OTHER = 2L
        const val OWNER = 3L
        const val PATH = "/roms/usa.gba"
    }
}
