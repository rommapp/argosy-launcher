package com.nendo.argosy.data.sync

import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.PendingConflictDao
import com.nendo.argosy.data.local.dao.PendingSyncQueueDao
import com.nendo.argosy.data.local.dao.SaveSyncDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.PendingConflictEntity
import com.nendo.argosy.data.local.entity.PendingSyncQueueEntity
import com.nendo.argosy.data.local.entity.SaveSyncEntity
import com.nendo.argosy.data.local.entity.SyncType
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.repository.SaveSyncRepository
import com.nendo.argosy.data.sync.fixtures.getActiveRow
import com.nendo.argosy.data.sync.fixtures.getCachesForGameOnce
import com.nendo.argosy.data.sync.strategy.ConflictAutoResolver
import com.nendo.argosy.data.sync.strategy.ReconcileAction
import com.nendo.argosy.data.sync.strategy.ReconcileOperation
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class ReconcileEffectApplierTest {

    private lateinit var pendingSyncQueueDao: PendingSyncQueueDao
    private lateinit var saveSyncDao: SaveSyncDao
    private lateinit var gameDao: GameDao
    private lateinit var pendingConflictDao: PendingConflictDao
    private lateinit var conflictAutoResolver: ConflictAutoResolver
    private lateinit var saveSyncRepository: SaveSyncRepository
    private lateinit var applier: ReconcileEffectApplier
    private val saveCacheManager = mockk<com.nendo.argosy.data.repository.SaveCacheManager>(relaxed = true)

    private val game = GameEntity(
        id = 11L,
        title = "Game",
        sortTitle = "game",
        platformId = 1L,
        platformSlug = "gba",
        localPath = "/storage/roms/g.gba",
        rommId = 100L,
        igdbId = null,
        source = GameSource.ROMM_SYNCED
    )

    @Before
    fun setup() {
        pendingSyncQueueDao = mockk(relaxed = true)
        saveSyncDao = mockk(relaxed = true)
        gameDao = mockk(relaxed = true)
        pendingConflictDao = mockk(relaxed = true)
        conflictAutoResolver = mockk(relaxed = true)
        saveSyncRepository = mockk(relaxed = true)
        coEvery { saveSyncRepository.resolveEmulatorForGame(any()) } returns "mgba"
        coEvery { gameDao.getByRommId(100L) } returns game

        applier = ReconcileEffectApplier(
            pendingSyncQueueDao = pendingSyncQueueDao,
            saveSyncDao = saveSyncDao,
            gameDao = gameDao,
            pendingConflictDao = pendingConflictDao,
            conflictAutoResolver = conflictAutoResolver,
            saveSyncRepository = dagger.Lazy { saveSyncRepository },
            saveCacheManager = dagger.Lazy { saveCacheManager },
            payloadCodec = SyncPayloadCodec(com.squareup.moshi.Moshi.Builder().build()),
            syncPreferencesRepository = mockk(relaxed = true),
            serverSaveGate = noHoldGate(),
            liveSavePath = LiveSavePath(mockk(relaxed = true), gameDao)
        )
    }

    private fun op(
        action: ReconcileAction,
        romId: Long = 100L,
        saveId: Long? = 42L,
        slot: String? = "autosave",
        emulator: String? = "mgba"
    ) = ReconcileOperation(
        action = action,
        romId = romId,
        saveId = saveId,
        fileName = "save.sav",
        slot = slot,
        emulator = emulator,
        reason = "test",
        serverUpdatedAt = "2026-05-17T12:00:00Z",
        serverContentHash = "srv-hash"
    )

    private fun gateWithActive(cachedAt: String): com.nendo.argosy.data.repository.ServerSaveGate {
        val activeSaves = mockk<com.nendo.argosy.data.repository.ActiveSaveRepository>()
        coEvery { activeSaves.getActiveRow(game.id) } returns com.nendo.argosy.data.local.entity.SaveCacheEntity(
            id = 7L, gameId = game.id, emulatorId = "mgba", cachedAt = java.time.Instant.parse(cachedAt),
            saveSize = 1, cachePath = "x/7", channelName = "autosave"
        )
        return com.nendo.argosy.data.repository.ServerSaveGate(activeSaves, unpinnedSaveSyncDao(), mockk(relaxed = true))
    }

    private fun applierWith(gate: com.nendo.argosy.data.repository.ServerSaveGate) = ReconcileEffectApplier(
        pendingSyncQueueDao = pendingSyncQueueDao,
        saveSyncDao = saveSyncDao,
        gameDao = gameDao,
        pendingConflictDao = pendingConflictDao,
        conflictAutoResolver = conflictAutoResolver,
        saveSyncRepository = dagger.Lazy { saveSyncRepository },
        saveCacheManager = dagger.Lazy { saveCacheManager },
        payloadCodec = SyncPayloadCodec(com.squareup.moshi.Moshi.Builder().build()),
        syncPreferencesRepository = mockk(relaxed = true),
        serverSaveGate = gate,
        liveSavePath = LiveSavePath(mockk(relaxed = true), gameDao)
    )

    @Test
    fun `DOWNLOAD of a ROM-named slot older than the active save settles the stale row`() = runTest {
        val stale = SaveSyncEntity(
            id = 3L, gameId = game.id, rommId = 100L, emulatorId = "mgba", channelName = "g",
            rommSaveId = 42L, syncStatus = SaveSyncEntity.STATUS_SERVER_NEWER
        )
        coEvery { saveSyncDao.getByGameEmulatorAndChannel(game.id, 0L, "mgba", "g", any()) } returns stale

        val outcome = applierWith(gateWithActive("2026-10-27T00:00:00Z"))
            .apply(op(ReconcileAction.DOWNLOAD, slot = "g"), sessionId = 1L)

        assertEquals(0, outcome.applied)
        coVerify(exactly = 1) { saveSyncDao.upsert(match { it.id == 3L && it.syncStatus == SaveSyncEntity.STATUS_SYNCED }) }
        coVerify(exactly = 0) { saveSyncDao.upsert(match { it.syncStatus == SaveSyncEntity.STATUS_SERVER_NEWER }) }
    }

    @Test
    fun `DOWNLOAD older than the active save writes nothing when no row exists`() = runTest {
        coEvery { saveSyncDao.getByGameEmulatorAndChannel(any(), any(), any(), any(), any()) } returns null

        val outcome = applierWith(gateWithActive("2026-10-27T00:00:00Z"))
            .apply(op(ReconcileAction.DOWNLOAD), sessionId = 1L)

        assertEquals(0, outcome.applied)
        coVerify(exactly = 0) { saveSyncDao.upsert(any()) }
    }

    @Test
    fun `DOWNLOAD newer than the active save is still marked server newer`() = runTest {
        coEvery { saveSyncDao.getByGameEmulatorAndChannel(any(), any(), any(), any(), any()) } returns null

        val outcome = applierWith(gateWithActive("2026-01-01T00:00:00Z"))
            .apply(op(ReconcileAction.DOWNLOAD), sessionId = 1L)

        assertEquals(1, outcome.applied)
        coVerify { saveSyncDao.upsert(match { it.syncStatus == SaveSyncEntity.STATUS_SERVER_NEWER }) }
    }

    @Test
    fun `NO_OP returns NONE without side effects`() = runTest {
        val outcome = applier.apply(op(ReconcileAction.NO_OP), sessionId = 1L)

        assertEquals(0, outcome.applied)
        assertEquals(0, outcome.conflicts)
        coVerify(exactly = 0) { pendingSyncQueueDao.insert(any()) }
        coVerify(exactly = 0) { saveSyncDao.upsert(any()) }
        coVerify(exactly = 0) { pendingConflictDao.upsert(any()) }
    }

    @Test
    fun `UPLOAD queues a SAVE_FILE row and returns applied=1`() = runTest {
        val captured = slot<PendingSyncQueueEntity>()
        coEvery { pendingSyncQueueDao.insert(capture(captured)) } returns 1L

        val outcome = applier.apply(op(ReconcileAction.UPLOAD), sessionId = 9L)

        assertEquals(1, outcome.applied)
        assertEquals(0, outcome.conflicts)
        coVerify { pendingSyncQueueDao.deleteByGameAndType(game.id, 0L, SyncType.SAVE_FILE, any()) }
        assertEquals(game.id, captured.captured.gameId)
        assertEquals(SyncType.SAVE_FILE, captured.captured.syncType)
        assertEquals(9L, captured.captured.sessionId)
    }

    @Test
    fun `UPLOAD for a named slot pins that slot's newest cached version`() = runTest {
        val captured = slot<PendingSyncQueueEntity>()
        coEvery { pendingSyncQueueDao.insert(capture(captured)) } returns 1L
        fun cache(id: Long, channel: String, at: Long, rollback: Boolean = false) =
            com.nendo.argosy.data.local.entity.SaveCacheEntity(
                id = id, gameId = game.id, emulatorId = "mgba", cachedAt = java.time.Instant.ofEpochSecond(at),
                saveSize = 1, cachePath = "x/$id", channelName = channel, isRollback = rollback
            )
        coEvery { saveCacheManager.getCachesForGameOnce(game.id, any()) } returns listOf(
            cache(1L, "main-save", 10), cache(2L, "main-save", 20), cache(3L, "main-save", 30, rollback = true), cache(4L, "autosave", 40)
        )

        val outcome = applier.apply(op(ReconcileAction.UPLOAD, slot = "main-save"), sessionId = 9L)

        assertEquals(1, outcome.applied)
        assertEquals(2L, captured.captured.cacheId)
    }

    @Test
    fun `UPLOAD for a named slot with no cached version is skipped instead of failing in the queue`() = runTest {
        coEvery { saveCacheManager.getCachesForGameOnce(game.id, any()) } returns emptyList()

        val outcome = applier.apply(op(ReconcileAction.UPLOAD, slot = "main-save"), sessionId = 9L)

        assertEquals(0, outcome.applied)
        coVerify(exactly = 0) { pendingSyncQueueDao.insert(any()) }
    }

    @Test
    fun `UPLOAD with no local game returns NONE`() = runTest {
        coEvery { gameDao.getByRommId(999L) } returns null

        val outcome = applier.apply(op(ReconcileAction.UPLOAD, romId = 999L), sessionId = null)

        assertEquals(0, outcome.applied)
        coVerify(exactly = 0) { pendingSyncQueueDao.insert(any()) }
    }

    @Test
    fun `DOWNLOAD marks save_sync STATUS_SERVER_NEWER with the server saveId`() = runTest {
        val captured = slot<SaveSyncEntity>()
        coEvery { saveSyncDao.upsert(capture(captured)) } returns 1L
        coEvery { saveSyncDao.getByGameEmulatorAndChannel(any(), any(), any(), any(), any()) } returns null

        val outcome = applier.apply(op(ReconcileAction.DOWNLOAD, saveId = 77L), sessionId = null)

        assertEquals(1, outcome.applied)
        assertEquals(SaveSyncEntity.STATUS_SERVER_NEWER, captured.captured.syncStatus)
        assertEquals(77L, captured.captured.rommSaveId)
    }

    @Test
    fun `DOWNLOAD leaves a slot awaiting the user's conflict decision untouched`() = runTest {
        coEvery { saveSyncDao.getByGameEmulatorAndChannel(any(), any(), any(), any(), any()) } returns SaveSyncEntity(
            id = 3L, gameId = 1L, rommId = 100L, emulatorId = "retroarch", channelName = "autosave",
            rommSaveId = 5L, syncStatus = SaveSyncEntity.STATUS_CONFLICT
        )

        val outcome = applier.apply(op(ReconcileAction.DOWNLOAD, saveId = 77L), sessionId = null)

        assertEquals(0, outcome.applied)
        coVerify(exactly = 0) { saveSyncDao.upsert(any()) }
    }

    @Test
    fun `DOWNLOAD with no local game returns NONE`() = runTest {
        coEvery { gameDao.getByRommId(999L) } returns null

        val outcome = applier.apply(op(ReconcileAction.DOWNLOAD, romId = 999L), sessionId = null)

        assertEquals(0, outcome.applied)
        coVerify(exactly = 0) { saveSyncDao.upsert(any()) }
    }

    @Test
    fun `DOWNLOAD with no local ROM is skipped`() = runTest {
        coEvery { gameDao.getByRommId(100L) } returns game.copy(localPath = null)

        val outcome = applier.apply(op(ReconcileAction.DOWNLOAD), sessionId = null)

        assertEquals(0, outcome.applied)
        coVerify(exactly = 0) { saveSyncDao.upsert(any()) }
    }

    @Test
    fun `DOWNLOAD for a game Peanuts runs without a ROM file is marked server newer`() = runTest {
        coEvery { gameDao.getByRommId(100L) } returns game.copy(localPath = null, playableInPeanuts = true)
        coEvery { saveSyncDao.getByGameEmulatorAndChannel(any(), any(), any(), any(), any()) } returns null

        val outcome = applier.apply(op(ReconcileAction.DOWNLOAD), sessionId = null)

        assertEquals(1, outcome.applied)
        coVerify { saveSyncDao.upsert(match { it.syncStatus == SaveSyncEntity.STATUS_SERVER_NEWER }) }
    }

    @Test
    fun `CONFLICT auto-resolved KeepLocal queues an upload`() = runTest {
        coEvery {
            conflictAutoResolver.classify(any(), any(), any())
        } returns ConflictAutoResolver.Resolution.KeepLocal("activeSaveApplied")

        val outcome = applier.apply(op(ReconcileAction.CONFLICT), sessionId = null)

        assertEquals(1, outcome.applied)
        assertEquals(0, outcome.conflicts)
        coVerify { pendingSyncQueueDao.insert(match { it.syncType == SyncType.SAVE_FILE }) }
        coVerify(exactly = 0) { pendingConflictDao.upsert(any()) }
    }

    @Test
    fun `CONFLICT auto-resolved KeepServer marks save_sync SERVER_NEWER`() = runTest {
        coEvery {
            conflictAutoResolver.classify(any(), any(), any())
        } returns ConflictAutoResolver.Resolution.KeepServer("local-unchanged")
        coEvery { saveSyncDao.getByGameEmulatorAndChannel(any(), any(), any(), any(), any()) } returns null

        val outcome = applier.apply(op(ReconcileAction.CONFLICT), sessionId = null)

        assertEquals(1, outcome.applied)
        coVerify { saveSyncDao.upsert(match { it.syncStatus == SaveSyncEntity.STATUS_SERVER_NEWER }) }
        coVerify(exactly = 0) { pendingConflictDao.upsert(any()) }
    }

    @Test
    fun `CONFLICT AsIs persists a PendingConflict row and returns conflicts=1`() = runTest {
        coEvery {
            conflictAutoResolver.classify(any(), any(), any())
        } returns ConflictAutoResolver.Resolution.AsIs
        val captured = slot<PendingConflictEntity>()
        coEvery { pendingConflictDao.upsert(capture(captured)) } returns 1L

        val outcome = applier.apply(op(ReconcileAction.CONFLICT, saveId = 555L), sessionId = null)

        assertEquals(0, outcome.applied)
        assertEquals(1, outcome.conflicts)
        assertEquals(555L, captured.captured.rommSaveId)
    }

    @Test
    fun `CONFLICT AsIs previously dismissed unchanged is suppressed`() = runTest {
        coEvery {
            conflictAutoResolver.classify(any(), any(), any())
        } returns ConflictAutoResolver.Resolution.AsIs
        val existing = PendingConflictEntity(
            gameId = game.id,
            rommSaveId = 555L,
            fileName = "save.sav",
            slot = "autosave",
            emulator = "mgba",
            localUpdatedAt = null,
            serverUpdatedAt = java.time.Instant.parse("2026-05-17T12:00:00Z"),
            localHash = null,
            serverHash = "srv-hash",
            reason = "test",
            dismissed = true
        )
        coEvery {
            pendingConflictDao.findByGameSaveAndOwner(game.id, 0L, 555L, any(), PendingConflictEntity.UNATTRIBUTED)
        } returns existing

        val outcome = applier.apply(op(ReconcileAction.CONFLICT, saveId = 555L), sessionId = null)

        assertEquals(0, outcome.conflicts)
        coVerify(exactly = 0) { pendingConflictDao.upsert(any()) }
    }

    @Test
    fun `CONFLICT dismissed while server times were unreadable stays dismissed`() = runTest {
        coEvery {
            conflictAutoResolver.classify(any(), any(), any())
        } returns ConflictAutoResolver.Resolution.AsIs
        val existing = PendingConflictEntity(
            gameId = game.id, rommSaveId = 555L, fileName = "save.sav", slot = "autosave", emulator = "mgba",
            localUpdatedAt = null, serverUpdatedAt = null, localHash = null, serverHash = "srv-hash",
            reason = "test", dismissed = true
        )
        coEvery {
            pendingConflictDao.findByGameSaveAndOwner(game.id, 0L, 555L, any(), PendingConflictEntity.UNATTRIBUTED)
        } returns existing

        val outcome = applier.apply(op(ReconcileAction.CONFLICT, saveId = 555L), sessionId = null)

        assertEquals(0, outcome.conflicts)
        coVerify(exactly = 0) { pendingConflictDao.upsert(any()) }
    }

    @Test
    fun `CONFLICT dismissed with no server time and no hash comes back when the server changes`() = runTest {
        coEvery {
            conflictAutoResolver.classify(any(), any(), any())
        } returns ConflictAutoResolver.Resolution.AsIs
        val existing = PendingConflictEntity(
            gameId = game.id, rommSaveId = 555L, fileName = "save.sav", slot = "autosave", emulator = "mgba",
            localUpdatedAt = null, serverUpdatedAt = null, localHash = null, serverHash = null,
            reason = "test", dismissed = true
        )
        coEvery {
            pendingConflictDao.findByGameSaveAndOwner(game.id, 0L, 555L, any(), PendingConflictEntity.UNATTRIBUTED)
        } returns existing
        val noHashOp = op(ReconcileAction.CONFLICT, saveId = 555L).copy(serverContentHash = null)

        val outcome = applier.apply(noHashOp, sessionId = null)

        assertEquals(1, outcome.conflicts)
    }

    @Test
    fun `DOWNLOAD with no server time anywhere is marked server newer, never settled`() = runTest {
        val stale = SaveSyncEntity(
            id = 3L, gameId = game.id, rommId = 100L, emulatorId = "mgba", channelName = "autosave",
            rommSaveId = 42L, syncStatus = SaveSyncEntity.STATUS_SERVER_NEWER,
            localUpdatedAt = java.time.Instant.parse("2026-01-01T00:00:00Z")
        )
        coEvery { saveSyncDao.getByGameEmulatorAndChannel(any(), any(), any(), any(), any()) } returns stale
        val noTimeOp = op(ReconcileAction.DOWNLOAD).copy(serverUpdatedAt = null)

        val outcome = applierWith(gateWithActive("2026-10-27T00:00:00Z")).apply(noTimeOp, sessionId = 1L)

        assertEquals(1, outcome.applied)
        coVerify(exactly = 0) { saveSyncDao.upsert(match { it.syncStatus == SaveSyncEntity.STATUS_SYNCED }) }
    }

    @Test
    fun `DOWNLOAD keeps the server time when RomM sends it with an offset`() = runTest {
        coEvery { saveSyncDao.getByGameEmulatorAndChannel(any(), any(), any(), any(), any()) } returns null
        val offsetOp = op(ReconcileAction.DOWNLOAD).copy(serverUpdatedAt = "2026-10-27T07:39:57+00:00")

        applier.apply(offsetOp, sessionId = 1L)

        coVerify {
            saveSyncDao.upsert(match { it.serverUpdatedAt == java.time.Instant.parse("2026-10-27T07:39:57Z") })
        }
    }

    @Test
    fun `CONFLICT on a slot already parked keeps the stored conflict's id`() = runTest {
        val existing = PendingConflictEntity(
            id = 31L, gameId = game.id, rommSaveId = 555L, fileName = "x", slot = null,
            localUpdatedAt = null, serverUpdatedAt = null, serverHash = "old"
        )
        coEvery { conflictAutoResolver.classify(any(), any(), any()) } returns ConflictAutoResolver.Resolution.AsIs
        coEvery { pendingConflictDao.findByGameSaveAndOwner(game.id, 0L, 555L, any(), any()) } returns existing
        val captured = slot<PendingConflictEntity>()
        coEvery { pendingConflictDao.upsert(capture(captured)) } returns 31L

        applier.apply(op(ReconcileAction.CONFLICT, saveId = 555L), sessionId = null)

        assertEquals(31L, captured.captured.id)
    }
}
