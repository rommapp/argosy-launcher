package com.nendo.argosy.data.local.dao

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nendo.argosy.data.local.ALauncherDatabase
import com.nendo.argosy.data.local.entity.CollectionEntity
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.PlatformEntity
import com.nendo.argosy.data.local.entity.PlaySessionEntity
import com.nendo.argosy.data.local.entity.SaveCacheEntity
import com.nendo.argosy.data.local.entity.SaveOwnershipEntity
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
class LocalHistoryDaoSqlTest {

    private lateinit var db: ALauncherDatabase
    private val serverGame = 1L
    private val localGame = 2L
    private val goneGame = 99L
    private val owner = 3L
    private val cachedAt = Instant.parse("2026-12-01T00:00:00Z")

    @Before
    fun setup() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(
            InstrumentationRegistry.getInstrumentation().targetContext,
            ALauncherDatabase::class.java
        ).allowMainThreadQueries().build()
        db.platformDao().insert(
            PlatformEntity(id = 1L, slug = "snes", name = "SNES", shortName = "SNES", romExtensions = "sfc")
        )
        insertGame(serverGame, rommId = 101L, source = GameSource.ROMM_SYNCED)
        insertGame(localGame, rommId = null, source = GameSource.LOCAL_ONLY)
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun insertGame(id: Long, rommId: Long?, source: GameSource) {
        db.gameDao().insert(
            GameEntity(
                id = id, platformId = 1L, platformSlug = "snes", title = "Game $id", sortTitle = "game $id",
                localPath = "/roms/$id.sfc", rommId = rommId, igdbId = null, source = source
            )
        )
    }

    private suspend fun save(gameId: Long, ownerUserId: Long?, dirty: Boolean = false, rommSaveId: Long? = null): Long =
        db.saveCacheDao().insert(
            SaveCacheEntity(
                gameId = gameId, emulatorId = "retroarch", cachedAt = cachedAt, saveSize = 1,
                cachePath = "${if (ownerUserId != null) "u$ownerUserId/" else ""}$gameId/v/save.srm",
                needsRemoteSync = dirty, ownerUserId = ownerUserId, rommSaveId = rommSaveId
            )
        )

    private suspend fun state(gameId: Long, ownerUserId: Long?, pending: Boolean = false): Long =
        db.stateCacheDao().insert(
            StateCacheEntity(
                gameId = gameId, platformSlug = "snes", emulatorId = "retroarch", slotNumber = 1,
                cachedAt = cachedAt, stateSize = 1, cachePath = "snes/$gameId/default/x/s.state1",
                syncStatus = if (pending) StateCacheEntity.STATUS_PENDING_UPLOAD else null,
                ownerUserId = ownerUserId
            )
        )

    @Test
    fun pendingUploadCountsOnlyServerBackedGames() = runBlocking {
        save(serverGame, owner, dirty = true)
        save(localGame, owner, dirty = true)
        save(goneGame, owner, dirty = true)

        val dao = db.saveCacheDao()
        assertEquals(1, dao.countNeedingRemoteSync())
        assertEquals(1, dao.countNeedingRemoteSyncForOwner(owner))
        assertEquals(1, dao.countNeedingRemoteSyncForGame(serverGame))
        assertEquals(0, dao.countNeedingRemoteSyncForGame(localGame))
        assertEquals(1, dao.countNeedingRemoteSyncOnPlatform(1L))
        assertEquals(listOf(1), dao.countNeedingRemoteSyncByOwner().map { it.pendingCount })
    }

    @Test
    fun bootRepairClearsFlagsOfLocalAndVanishedGamesOnly() = runBlocking {
        val server = save(serverGame, owner, dirty = true)
        val local = save(localGame, null, dirty = true)
        val gone = save(goneGame, owner, dirty = true)
        state(serverGame, owner, pending = true)
        state(localGame, null, pending = true)

        assertEquals(2, db.saveCacheDao().clearDirtyFlagsOffServer())
        assertEquals(1, db.stateCacheDao().clearPendingOffServer())

        val dao = db.saveCacheDao()
        assertEquals(true, dao.getById(server)!!.needsRemoteSync)
        assertEquals(false, dao.getById(local)!!.needsRemoteSync)
        assertEquals(false, dao.getById(gone)!!.needsRemoteSync)
        assertEquals(1, db.stateCacheDao().getPendingUploads(owner).size)
    }

    @Test
    fun adoptionLeavesLocalHistoryUnowned() = runBlocking {
        val server = save(serverGame, null)
        val local = save(localGame, null)
        val serverState = state(serverGame, null)
        val localState = state(localGame, null)

        db.saveCacheDao().adoptUnowned(owner)
        db.stateCacheDao().adoptUnowned(owner)

        assertEquals(owner, db.saveCacheDao().getById(server)!!.ownerUserId)
        assertNull(db.saveCacheDao().getById(local)!!.ownerUserId)
        assertEquals(owner, db.stateCacheDao().getById(serverState)!!.ownerUserId)
        assertNull(db.stateCacheDao().getById(localState)!!.ownerUserId)
    }

    @Test
    fun accountRemovalDeletesServerBackedRowsAndKeepsLocalHistory() = runBlocking {
        val server = save(serverGame, owner)
        val local = save(localGame, owner)
        val gone = save(goneGame, owner)
        val serverState = state(serverGame, owner)
        val localState = state(localGame, owner)
        db.playSessionDao().insert(session(serverGame))
        db.playSessionDao().insert(session(localGame))
        db.saveOwnershipDao().upsert(ownership("/saves/a.srm", serverGame))
        db.saveOwnershipDao().upsert(ownership("/saves/b.srm", localGame))

        db.saveCacheDao().deleteByOwner(owner)
        db.stateCacheDao().deleteByOwner(owner)
        db.playSessionDao().deleteByOwner(owner)
        db.saveOwnershipDao().deleteByOwner(owner)

        assertNull(db.saveCacheDao().getById(server))
        assertEquals(local, db.saveCacheDao().getById(local)!!.id)
        assertNull(db.saveCacheDao().getById(gone))
        assertNull(db.stateCacheDao().getById(serverState))
        assertEquals(localState, db.stateCacheDao().getById(localState)!!.id)
        assertEquals(0, db.playSessionDao().getSessionsForGameAndOwner(serverGame, owner).size)
        assertEquals(1, db.playSessionDao().getSessionsForGameAndOwner(localGame, owner).size)
        assertNull(db.saveOwnershipDao().get("/saves/a.srm", "retroarch"))
        assertEquals(localGame, db.saveOwnershipDao().get("/saves/b.srm", "retroarch")!!.gameId)
    }

    @Test
    fun platformPurgeKeepsLocalHistory() = runBlocking {
        val server = save(serverGame, owner)
        val local = save(localGame, null)

        db.saveCacheDao().deleteByPlatform(1L)
        db.stateCacheDao().deleteByPlatform(1L)

        assertNull(db.saveCacheDao().getById(server))
        assertEquals(local, db.saveCacheDao().getById(local)!!.id)
    }

    @Test
    fun localHistoryCountsCoverLocalAndVanishedGamesNeverOnAServer() = runBlocking {
        save(serverGame, owner)
        save(localGame, null)
        save(goneGame, owner)
        save(goneGame, owner, rommSaveId = 70L)
        state(localGame, null)

        assertEquals(2, db.saveCacheDao().countLocalHistory())
        assertEquals(1, db.stateCacheDao().countLocalHistory())
    }

    @Test
    fun ownedLocalRowsMoveToTheDeviceAndOwnershipIsReleased() = runBlocking {
        save(serverGame, owner)
        val local = save(localGame, owner)
        db.saveOwnershipDao().upsert(ownership("/saves/b.srm", localGame))

        assertEquals(listOf(local), db.saveCacheDao().getOwnedLocalRows().map { it.id })
        db.saveCacheDao().moveToDeviceScope(local, "$localGame/v/save.srm")
        assertEquals(1, db.saveOwnershipDao().releaseLocalToDevice())

        val moved = db.saveCacheDao().getById(local)!!
        assertNull(moved.ownerUserId)
        assertEquals("$localGame/v/save.srm", moved.cachePath)
        assertNull(db.saveOwnershipDao().get("/saves/b.srm", "retroarch")!!.ownerUserId)
        assertEquals(0, db.saveCacheDao().countReferencingPathPrefix("u$owner/$localGame/%"))
    }

    @Test
    fun lastAccountRemovalDetachesRegularCollectionsFromTheServer() = runBlocking {
        val id = db.collectionDao().insertCollection(CollectionEntity(name = "Mine", rommId = 900L))

        assertEquals(1, db.collectionDao().detachRegularFromServer())

        val kept = db.collectionDao().getCollectionById(id)!!
        assertEquals("Mine", kept.name)
        assertNull(kept.rommId)
    }

    private fun session(gameId: Long) = PlaySessionEntity(
        userId = "social-user",
        gameId = gameId,
        igdbId = null,
        gameTitle = "Game",
        platformSlug = "snes",
        startTime = cachedAt.plusSeconds(gameId),
        endTime = cachedAt.plusSeconds(gameId + 1800),
        deviceId = "device-x",
        deviceManufacturer = "Acme",
        deviceModel = "ZX-90",
        activePlayMs = 1_800_000L,
        ownerUserId = owner
    )

    private fun ownership(path: String, gameId: Long) = SaveOwnershipEntity(
        savePath = path,
        emulatorId = "retroarch",
        ownerUserId = owner,
        contentHash = "h",
        updatedAt = cachedAt,
        gameId = gameId
    )
}
