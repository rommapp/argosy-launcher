package com.nendo.argosy.data.local.dao

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nendo.argosy.data.local.ALauncherDatabase
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.GameFileEntity
import com.nendo.argosy.data.local.entity.PendingConflictEntity
import com.nendo.argosy.data.local.entity.PendingSyncQueueEntity
import com.nendo.argosy.data.local.entity.PlatformEntity
import com.nendo.argosy.data.local.entity.SaveCacheEntity
import com.nendo.argosy.data.local.entity.SaveOwnershipEntity
import com.nendo.argosy.data.local.entity.SaveSyncEntity
import com.nendo.argosy.data.local.entity.SnapshotChannelEntity
import com.nendo.argosy.data.local.entity.StateCacheEntity
import com.nendo.argosy.data.local.entity.StateOwnershipEntity
import com.nendo.argosy.data.local.entity.SyncPriority
import com.nendo.argosy.data.local.entity.SyncType
import com.nendo.argosy.data.model.FileOrigin
import com.nendo.argosy.data.model.GameSource
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

    @Test
    fun writing_a_game_read_earlier_keeps_the_main_file_s_id() = runBlocking {
        val readEarlier = db.gameDao().getById(GAME)!!
        dao.recordMainFile(GAME, PATH, 61L)
        val cacheId = cacheSave(GAME, romFileId = 0)

        db.gameDao().update(readEarlier.copy(title = "updated"))
        db.gameDao().insert(readEarlier.copy(title = "synced"))

        val stored = db.gameDao().getById(GAME)!!
        assertEquals("synced" to 61L, stored.title to stored.mainRomFileId)
        assertEquals(listOf(61L), longs("SELECT romFileId FROM save_cache WHERE id = $cacheId"))
    }

    private suspend fun insertVersion(name: String, rommFileId: Long?, localPath: String?): Long = db.gameFileDao().insert(
        GameFileEntity(
            gameId = OTHER, rommFileId = rommFileId, romId = 700L + OTHER, fileName = name, filePath = "roms",
            category = "game", fileSize = 1L, localPath = localPath, isLaunchTarget = true
        )
    )

    private suspend fun mainFileAfterMovingTo(path: String?): Long {
        db.gameDao().updateLocalPath(OTHER, path, GameSource.ROMM_SYNCED, FileOrigin.ADOPTED)
        return dao.mainFileOf(OTHER)!!
    }

    @Test
    fun another_version_found_at_the_game_s_path_becomes_the_main_file_with_its_own_records() = runBlocking {
        insertVersion("Lunar (France).gba", 90L, "/roms/Lunar/Lunar (France).gba")
        insertVersion("Lunar (USA).gba", 91L, null)
        val french = cacheSave(OTHER, romFileId = 90L)
        val american = cacheSave(OTHER, romFileId = 91L)

        assertEquals(91L, mainFileAfterMovingTo("/roms/Lunar/Lunar (USA).gba"))

        assertEquals(listOf(90L, 91L), longs("SELECT romFileId FROM save_cache WHERE id IN ($french, $american) ORDER BY id"))
        assertEquals(american, db.saveCacheDao().getMostRecentNonRollback(OTHER, 0L, OWNER)?.id)
    }

    @Test
    fun a_version_romm_does_not_have_becomes_the_main_file_under_its_own_key() = runBlocking {
        val row = insertVersion("Lunar (Hack).gba", null, "/roms/Lunar/Lunar (Hack).gba")

        assertEquals(-row, mainFileAfterMovingTo("/roms/Lunar/Lunar (Hack).gba"))
    }

    @Test
    fun a_moved_an_unknown_and_a_cleared_path_keep_the_main_file() = runBlocking {
        insertVersion("other.gba", 90L, "/roms/other.gba")
        insertVersion("twice.gba", 91L, null)
        insertVersion("twice.gba", 92L, null)

        listOf("/moved/other.gba", "/roms/brother.gba", "/roms/twice.gba", "/roms/set.m3u", null).forEach {
            assertEquals("$it", 90L, mainFileAfterMovingTo(it))
        }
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
            channelName = "autosave", ownerUserId = OWNER, romFileId = romFileId, contentHash = "h", needsRemoteSync = true
        )
    )

    private fun queued(romFileId: Long, cacheId: Long? = null) = PendingSyncQueueEntity(
        gameId = GAME, rommId = 701L, syncType = SyncType.SAVE_FILE, priority = SyncPriority.SAVE_FILE,
        payloadJson = "{}", ownerUserId = OWNER, cacheId = cacheId, romFileId = romFileId
    )

    private fun ownership(romFileId: Long, path: String) = SaveOwnershipEntity(
        savePath = path, emulatorId = "e", ownerUserId = OWNER, contentHash = "h", updatedAt = Instant.EPOCH,
        gameId = GAME, romFileId = romFileId, channelName = "Boss"
    )

    private fun stateOwnership(romFileId: Long, path: String) = StateOwnershipEntity(
        statePath = path, emulatorId = "e", ownerUserId = OWNER, contentHash = "h", updatedAt = Instant.EPOCH,
        gameId = GAME, romFileId = romFileId, slotNumber = 1, channelName = "Boss", coreId = "mgba"
    )

    @Test
    fun the_first_known_main_file_takes_over_the_waiting_records_of_its_game_only() = runBlocking {
        insertGame(WAITING, "/roms/waiting.gba")
        val save = cacheSave(GAME, romFileId = 0L)
        val version = cacheSave(GAME, romFileId = -5L)
        val other = cacheSave(WAITING, romFileId = 0L)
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
    fun a_sync_record_read_before_its_file_was_known_updates_its_own_row() = runBlocking {
        val id = db.saveSyncDao().upsert(sync(0L))
        dao.recordMainFile(GAME, PATH, 61L)

        val written = db.saveSyncDao().upsert(sync(0L, hash = "read before the file was known", id = id))
        db.saveSyncDao().upsert(sync(0L, hash = "built from nothing"))

        val row = db.saveSyncDao().getByGame(GAME, 61L, OWNER).single()
        assertEquals(id, written)
        assertEquals(61L, row.romFileId)
        assertEquals("built from nothing", row.localContentHash)
        assertEquals(1L, longs("SELECT COUNT(*) FROM save_sync").single())
    }

    @Test
    fun no_table_keeps_a_new_record_waiting_once_the_main_file_is_known() = runBlocking {
        dao.recordMainFile(GAME, PATH, 61L)

        cacheSave(GAME, romFileId = 0L)
        db.stateCacheDao().upsert(state(0L))
        db.pendingConflictDao().upsert(conflict(0L, slot = "autosave"))
        db.saveChannelDao().registerAndActivate(GAME, 0L, "Boss", OWNER)
        db.pendingSyncQueueDao().insert(queued(0L))
        db.saveOwnershipDao().upsert(ownership(0L, "/saves/a.srm"))
        db.stateOwnershipDao().upsert(stateOwnership(0L, "/states/a.state"))

        for (table in TABLES) assertEquals(table, listOf(61L), longs("SELECT romFileId FROM $table"))
    }

    @Test
    fun the_main_file_is_found_by_its_id_and_by_none_before_and_after_the_id_is_known() = runBlocking {
        val save = cacheSave(GAME, romFileId = 0L)
        cacheSave(GAME, romFileId = 62L)
        assertEquals(save, db.saveCacheDao().getMostRecent(GAME, 0L, OWNER)!!.id)

        dao.recordMainFile(GAME, PATH, 61L)

        assertEquals(save, db.saveCacheDao().getByGame(GAME, 0L, OWNER).single().id)
        assertEquals(save, db.saveCacheDao().getByGame(GAME, 61L, OWNER).single().id)
    }

    @Test
    fun versions_keep_their_own_cached_saves_active_save_and_limits() = runBlocking {
        val saves = db.saveCacheDao()
        val us = cacheSave(GAME, romFileId = 61L)
        val french = cacheSave(GAME, romFileId = 62L)
        assertTrue(saves.setActiveRow(GAME, 61L, OWNER, us))
        assertTrue(saves.setActiveRow(GAME, 62L, OWNER, french))
        assertFalse("another version's save is refused", saves.setActiveRow(GAME, 61L, OWNER, french))

        assertEquals(us, saves.getActive(GAME, 61L, OWNER)!!.id)
        assertEquals(french, saves.getActive(GAME, 62L, OWNER)!!.id)
        assertEquals(us, saves.getByGameAndHash(GAME, 61L, OWNER, "h")!!.id)
        assertEquals(french, saves.getAllByGameChannelAndHash(GAME, 62L, OWNER, "autosave", "h").single().id)
        assertEquals(us, saves.getNewestIdInChannelForOwner(GAME, 61L, OWNER, "autosave"))
        assertEquals(listOf(us), saves.getOldestUnlockedForOwnerExcluding(GAME, 61L, OWNER, emptyList()).map { it.id })

        saves.clearAllDirtyFlags(GAME, 61L, OWNER)
        saves.clearActive(GAME, 61L, OWNER)
        saves.renameChannel(GAME, 61L, OWNER, "autosave", "Boss")

        assertFalse(saves.hasNeedingRemoteSync(GAME, 61L, OWNER, "Boss"))
        assertTrue(saves.hasNeedingRemoteSync(GAME, 62L, OWNER, "autosave"))
        assertEquals(french, saves.getActive(GAME, 62L, OWNER)!!.id)
        assertEquals("autosave", saves.getById(french)!!.channelName)
    }

    @Test
    fun a_version_s_saves_are_counted_for_one_account_and_no_account() = runBlocking {
        val saves = db.saveCacheDao()
        val mine = saves.getById(cacheSave(GAME, romFileId = 61L))!!
        cacheSave(GAME, romFileId = 62L)
        saves.insert(mine.copy(id = 0, ownerUserId = null))
        saves.insert(mine.copy(id = 0, ownerUserId = OWNER + 1))
        saves.insert(mine.copy(id = 0, ownerUserId = OWNER + 1))

        assertEquals(2, saves.countByVersion(GAME, 61L, OWNER))
        assertEquals(3, saves.countByVersion(GAME, 61L, OWNER + 1))
        assertEquals(1, saves.countByVersion(GAME, 61L, null))
    }

    @Test
    fun versions_keep_their_own_sync_records() = runBlocking {
        val records = db.saveSyncDao()
        records.upsert(sync(61L, hash = "us"))
        records.upsert(sync(62L, hash = "french"))

        assertEquals("us", records.getByGameEmulatorAndChannel(GAME, 61L, "e", "autosave", OWNER)!!.localContentHash)
        assertEquals("french", records.getByGame(GAME, 62L, OWNER).single().localContentHash)
        assertEquals(0, records.deleteDuplicateRows())

        records.markUploadPending(GAME, 61L, "e", "autosave", OWNER)
        assertEquals(SaveSyncEntity.STATUS_SYNCED, records.getByGame(GAME, 62L, OWNER).single().syncStatus)
        assertEquals(listOf(61L), records.getStuckUploads(OWNER).map { it.romFileId })

        db.pendingSyncQueueDao().insert(queued(62L))
        assertEquals("another version's upload does not send it", 1, records.getStuckUploads(OWNER).size)

        assertEquals(1, records.deleteByGameAndChannel(GAME, 61L, "autosave", OWNER))
        assertEquals(1, records.getByGame(GAME, 62L, OWNER).size)
    }

    @Test
    fun a_record_settles_only_against_a_snapshot_of_its_own_file() = runBlocking {
        val records = db.saveSyncDao()
        records.upsert(sync(61L).copy(syncStatus = SaveSyncEntity.STATUS_PENDING_UPLOAD, localUpdatedAt = Instant.EPOCH))
        val save = cacheSave(GAME, romFileId = 61L)
        db.saveCacheDao().clearRemoteSyncFlag(save)

        db.snapshotChannelDao().upsert(held(62L, snapshotId = 42L))
        assertEquals(0, records.settleRecordsHeldAsSnapshots())

        db.snapshotChannelDao().upsert(held(61L, snapshotId = 41L))
        assertEquals(1, records.settleRecordsHeldAsSnapshots())
    }

    @Test
    fun versions_keep_their_own_states_in_the_same_slot() = runBlocking {
        val states = db.stateCacheDao()
        states.upsert(state(61L, path = "us"))
        states.upsert(state(62L, path = "french"))
        states.upsert(state(61L, path = "us again"))

        assertEquals(listOf("us again"), states.getByGame(GAME, 61L, OWNER).map { it.cachePath })
        assertEquals("french", states.getBySlotAndCore(GAME, 62L, "e", 1, "Boss", "mgba", OWNER)!!.cachePath)
        assertEquals(1, states.countByGameAndOwner(GAME, 61L, OWNER))
        assertEquals(listOf("french"), states.getOldestUnlockedForOwner(GAME, 62L, OWNER, 5).map { it.cachePath })
    }

    @Test
    fun a_snapshot_channel_has_one_record_per_label_and_file() = runBlocking {
        val snapshots = db.snapshotChannelDao()
        snapshots.upsert(held(61L, snapshotId = 41L))
        snapshots.upsert(held(62L, snapshotId = 42L))
        snapshots.upsert(held(62L, snapshotId = 43L))

        assertEquals(41L, snapshots.get(OWNER, GAME, 61L, "default")!!.heldSnapshotId)
        assertEquals(43L, snapshots.get(OWNER, GAME, 62L, "default")!!.heldSnapshotId)
        assertNull(snapshots.get(OWNER, GAME, 0L, "default"))
        assertEquals(2, snapshots.getForEveryFile(OWNER, GAME, "default").size)
    }

    @Test
    fun versions_keep_their_own_conflicts() = runBlocking {
        val conflicts = db.pendingConflictDao()
        conflicts.upsert(conflict(61L, slot = "autosave"))
        conflicts.upsert(conflict(62L, slot = "autosave"))
        conflicts.upsert(conflict(61L, slot = "Boss"))

        assertEquals(listOf("Boss"), conflicts.getByGame(GAME, 61L, listOf(OWNER)).map { it.slot })
        assertNull(conflicts.findByGameSaveAndOwner(GAME, 61L, 50L, "autosave", OWNER))
        assertEquals(1, conflicts.deleteByGameAndSlot(GAME, 61L, "Boss", listOf(OWNER)))
        assertEquals(1, conflicts.getByGame(GAME, 62L, listOf(OWNER)).size)
    }

    @Test
    fun each_version_has_its_own_waiting_upload_and_pinned_saves() = runBlocking {
        val queue = db.pendingSyncQueueDao()
        queue.insert(queued(61L, cacheId = 5L))
        queue.insert(queued(62L, cacheId = 6L))
        assertEquals(listOf(5L), queue.getPinnedCacheIdsForGame(GAME, 61L))

        queue.deleteByGameAndType(GAME, 61L, SyncType.SAVE_FILE, OWNER)
        queue.insert(queued(61L, cacheId = 7L))
        assertEquals(listOf(7L), queue.getByGameIdForOwner(GAME, 61L, OWNER).map { it.cacheId })
        assertEquals(listOf(6L), queue.getByGameIdForOwner(GAME, 62L, OWNER).map { it.cacheId })

        queue.deleteActiveByGameAndType(GAME, 62L, SyncType.SAVE_FILE, OWNER)
        assertEquals(listOf(61L), longs("SELECT romFileId FROM pending_sync_queue"))
    }

    @Test
    fun uploads_of_a_cached_save_are_found_for_every_account_and_only_for_that_save() = runBlocking {
        val queue = db.pendingSyncQueueDao()
        queue.insert(queued(61L, cacheId = 5L))
        queue.insert(queued(61L, cacheId = 5L).copy(ownerUserId = OWNER + 1))
        queue.insert(queued(61L, cacheId = 6L))
        queue.insert(queued(61L))

        assertEquals(setOf(OWNER, OWNER + 1), queue.getPinnedTo(SyncType.SAVE_FILE, listOf(5L)).map { it.ownerUserId }.toSet())
        assertEquals(2, queue.getPinnedTo(SyncType.SAVE_FILE, listOf(5L)).size)
        assertTrue(queue.getPinnedTo(SyncType.SAVE_STATE, listOf(5L)).isEmpty())
        assertTrue(queue.getPinnedTo(SyncType.SAVE_FILE, emptyList()).isEmpty())
    }

    @Test
    fun detaching_a_channel_leaves_another_version_s_ownership() = runBlocking {
        db.saveOwnershipDao().upsert(ownership(61L, "/saves/us.srm"))
        db.saveOwnershipDao().upsert(ownership(62L, "/saves/fr.srm"))
        db.stateOwnershipDao().upsert(stateOwnership(61L, "/states/us.state"))
        db.stateOwnershipDao().upsert(stateOwnership(62L, "/states/fr.state"))

        assertEquals(1, db.saveOwnershipDao().detachChannel(GAME, 61L, "Boss", OWNER))

        assertEquals("Boss", db.saveOwnershipDao().get("/saves/fr.srm", "e")!!.channelName)
        assertEquals(listOf("/states/fr.state"), db.stateOwnershipDao().getByGame(GAME, 62L).map { it.statePath })
    }

    @Test
    fun each_version_has_its_own_channels_and_active_one() = runBlocking {
        val channels = db.saveChannelDao()
        channels.registerAndActivate(GAME, 61L, "Boss", OWNER)
        channels.registerAndActivate(GAME, 62L, "Boss", OWNER)
        channels.registerAndActivate(GAME, 62L, "Second", OWNER)
        channels.registerAndActivate(GAME, 61L, "Boss", OWNER)

        assertEquals("Boss", channels.getActiveChannel(GAME, 61L, OWNER))
        assertEquals("Second", channels.getActiveChannel(GAME, 62L, OWNER))
        assertEquals(1, channels.getForGame(GAME, 61L, OWNER).size)

        channels.delete(GAME, 61L, "Boss", OWNER)
        assertEquals(listOf("Boss", "Second"), channels.getForGame(GAME, 62L, OWNER).map { it.channelName }.sorted())
    }

    @Test
    fun a_renumbered_file_takes_its_records_and_leaves_one_whose_place_is_filled() = runBlocking {
        val row = db.gameFileDao().insert(
            GameFileEntity(
                gameId = GAME, rommFileId = 61L, romId = 701L, fileName = "US.gba", filePath = "p", category = "game",
                fileSize = 1L, localPath = PATH
            )
        )
        dao.recordMainFile(GAME, PATH, 61L)
        val save = cacheSave(GAME, romFileId = 61L)
        val french = cacheSave(GAME, romFileId = 62L)
        db.saveSyncDao().upsert(sync(61L, hash = "old"))
        db.saveSyncDao().upsert(sync(71L, hash = "new"))

        assertEquals(listOf(row), dao.filesWithoutListedId(GAME, 701L, listOf(71L), isComplete = true).map { it.id })
        assertTrue(dao.filesWithoutListedId(GAME, 701L, listOf(71L), isComplete = false).isEmpty())
        dao.renumberFile(GAME, row, from = 61L, rommFileId = 71L)

        assertEquals(71L, dao.mainFileOf(GAME))
        assertEquals(71L, db.gameFileDao().getById(row)!!.rommFileId)
        assertEquals(PATH, db.gameFileDao().getById(row)!!.localPath)
        assertEquals(71L, db.saveCacheDao().getById(save)!!.romFileId)
        assertEquals(62L, db.saveCacheDao().getById(french)!!.romFileId)
        assertEquals("new", db.saveSyncDao().getByGame(GAME, 71L, OWNER).single().localContentHash)
        assertEquals(2L, longs("SELECT COUNT(*) FROM save_sync").single())
    }

    @Test
    fun a_file_of_another_game_s_rom_never_counts_as_unlisted() = runBlocking {
        db.gameFileDao().insert(
            GameFileEntity(
                gameId = GAME, rommFileId = 61L, romId = 702L, fileName = "US.gba", filePath = "p", category = "game",
                fileSize = 1L
            )
        )

        assertTrue(dao.filesWithoutListedId(GAME, 701L, listOf(71L), isComplete = true).isEmpty())
    }

    @Test
    fun a_moved_record_takes_the_new_game_s_main_file_and_never_a_held_slot() = runBlocking {
        val save = cacheSave(GAME, romFileId = 61L)
        db.stateCacheDao().upsert(state(90L, path = "theirs", gameId = OTHER))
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
    fun naming_a_core_or_an_emulator_never_doubles_a_slot_and_ignores_another_version_s() = runBlocking {
        db.stateCacheDao().replace(state(61L, path = "unnamed", core = "e"))
        db.stateCacheDao().replace(state(61L, path = "named", core = "mgba"))
        db.stateCacheDao().replace(state(62L, path = "french", core = "e"))
        db.saveSyncDao().replace(sync(61L).copy(emulatorId = "old"))
        db.saveSyncDao().replace(sync(61L))
        db.saveSyncDao().replace(sync(62L).copy(emulatorId = "old"))

        db.stateCacheDao().nameCore(GAME, "e", "mgba")
        db.emulatorIdRekeyDao().rekey("old", "e")

        assertEquals(listOf(61L, 62L), longs("SELECT romFileId FROM state_cache WHERE coreId = 'mgba' ORDER BY romFileId"))
        assertEquals(listOf(61L, 62L), longs("SELECT romFileId FROM save_sync WHERE emulatorId = 'e' ORDER BY romFileId"))
        assertEquals(3L, longs("SELECT COUNT(*) FROM state_cache").single())
        assertEquals(3L, longs("SELECT COUNT(*) FROM save_sync").single())
    }

    private companion object {
        val TABLES = listOf(
            "save_cache", "save_channels", "save_ownership", "state_cache", "state_ownership", "pending_sync_queue",
            "pending_conflicts"
        )
        const val GAME = 1L
        const val OTHER = 2L
        const val WAITING = 4L
        const val OWNER = 3L
        const val PATH = "/roms/usa.gba"
    }
}
