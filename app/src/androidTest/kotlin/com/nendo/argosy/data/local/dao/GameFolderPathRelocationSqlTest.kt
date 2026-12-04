package com.nendo.argosy.data.local.dao

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nendo.argosy.data.local.ALauncherDatabase
import com.nendo.argosy.data.local.entity.DownloadQueueEntity
import com.nendo.argosy.data.local.entity.SaveOwnershipEntity
import com.nendo.argosy.data.local.entity.SaveSyncEntity
import com.nendo.argosy.data.local.entity.StateOwnershipEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

@RunWith(AndroidJUnit4::class)
class GameFolderPathRelocationSqlTest {
    private lateinit var db: ALauncherDatabase

    private val old = "/storage/roms/switch/Diablo III_ Eternal Collection"
    private val new = "/storage/roms/switch/Diablo III Eternal Collection"
    private val wildcardNeighbour = "/storage/roms/switch/Diablo IIIx Eternal Collection/save.sav"
    private val prefixNeighbour = "/storage/roms/switch/Diablo III_ Eternal Collection 2/save.sav"

    @Before
    fun setup() {
        db = Room.inMemoryDatabaseBuilder(
            InstrumentationRegistry.getInstrumentation().targetContext,
            ALauncherDatabase::class.java
        ).allowMainThreadQueries().build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun saveSyncPathsInsideTheFolderFollowItAndNeighboursStay() = runBlocking {
        val dao = db.saveSyncDao()
        listOf("$old/game.sav", wildcardNeighbour, prefixNeighbour).forEachIndexed { index, path ->
            dao.upsert(
                SaveSyncEntity(
                    gameId = index + 1L, rommId = 10L + index, emulatorId = "eden",
                    localSavePath = path, syncStatus = SaveSyncEntity.STATUS_SYNCED
                )
            )
        }

        dao.relocateLocalSavePaths(old, new)

        assertEquals(
            setOf("$new/game.sav", wildcardNeighbour, prefixNeighbour),
            dao.getAllWithLocalPath(null).mapNotNull { it.localSavePath }.toSet()
        )
    }

    @Test
    fun saveOwnershipPathsInsideTheFolderFollowIt() = runBlocking {
        val dao = db.saveOwnershipDao()
        dao.upsert(ownership("$old/game.sav"))
        dao.upsert(ownership(old))
        dao.upsert(ownership(prefixNeighbour))

        dao.relocateSavePaths(old, new)

        assertNotNull(dao.get("$new/game.sav", "eden"))
        assertNotNull(dao.get(new, "eden"))
        assertNotNull(dao.get(prefixNeighbour, "eden"))
    }

    @Test
    fun stateOwnershipPathsInsideTheFolderFollowIt() = runBlocking {
        val dao = db.stateOwnershipDao()
        dao.upsert(stateOwnership("$old/states/game.state"))
        dao.upsert(stateOwnership(wildcardNeighbour))

        dao.relocateStatePaths(old, new)

        assertNotNull(dao.get("$new/states/game.state", "eden"))
        assertNotNull(dao.get(wildcardNeighbour, "eden"))
    }

    @Test
    fun downloadQueuePartsInsideTheFolderFollowIt() = runBlocking {
        val dao = db.downloadQueueDao()
        val inside = dao.insert(queueRow("$old/update.nsp.tmp"))
        val outside = dao.insert(queueRow(prefixNeighbour))

        dao.relocateTempFilePaths(old, new)

        assertEquals("$new/update.nsp.tmp", dao.getById(inside)?.tempFilePath)
        assertEquals(prefixNeighbour, dao.getById(outside)?.tempFilePath)
    }

    private fun ownership(path: String) = SaveOwnershipEntity(
        savePath = path, emulatorId = "eden", ownerUserId = 1L, contentHash = null,
        updatedAt = Instant.ofEpochMilli(1000)
    )

    private fun stateOwnership(path: String) = StateOwnershipEntity(
        statePath = path, emulatorId = "eden", ownerUserId = 1L, contentHash = null,
        updatedAt = Instant.ofEpochMilli(1000)
    )

    private fun queueRow(tempPath: String) = DownloadQueueEntity(
        gameId = 1, rommId = 10, fileName = "update.nsp", gameTitle = "Synthetic fixture",
        platformSlug = "switch", coverPath = null, bytesDownloaded = 0, totalBytes = 10,
        state = "FAILED", errorReason = null, tempFilePath = tempPath,
        createdAt = Instant.ofEpochMilli(1000)
    )
}
