package com.nendo.argosy.data.local.dao

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nendo.argosy.data.local.ALauncherDatabase
import com.nendo.argosy.data.local.entity.PendingSyncQueueEntity
import com.nendo.argosy.data.local.entity.SaveCacheEntity
import com.nendo.argosy.data.local.entity.SaveSyncEntity
import com.nendo.argosy.data.local.entity.SnapshotChannelEntity
import com.nendo.argosy.data.local.entity.SyncPriority
import com.nendo.argosy.data.local.entity.SyncStatus
import com.nendo.argosy.data.local.entity.SyncType
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

@RunWith(AndroidJUnit4::class)
class SaveSyncDaoStatusSqlTest {

    private lateinit var db: ALauncherDatabase
    private lateinit var dao: SaveSyncDao

    @Before
    fun setup() {
        db = Room.inMemoryDatabaseBuilder(
            InstrumentationRegistry.getInstrumentation().targetContext,
            ALauncherDatabase::class.java
        ).allowMainThreadQueries().build()
        dao = db.saveSyncDao()
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun givenRecord(
        status: String = SaveSyncEntity.STATUS_PENDING_UPLOAD,
        channel: String = "autosave",
        lastSyncedAt: Instant? = null
    ) = dao.upsert(
        SaveSyncEntity(
            gameId = GAME,
            rommId = 70L,
            emulatorId = EMULATOR,
            channelName = channel,
            localUpdatedAt = Instant.ofEpochMilli(SAVED_AT),
            lastSyncedAt = lastSyncedAt,
            syncStatus = status,
            ownerUserId = OWNER
        )
    )

    private suspend fun givenHeld(hash: String, label: String = "default", updatedAt: Long = SAVED_AT + 10) =
        db.snapshotChannelDao().upsert(
            SnapshotChannelEntity(OWNER, GAME, label, "channel-$label", 1L, 61L, "digest", hash, hash, updatedAt)
        )

    private suspend fun givenCached(
        hash: String,
        channel: String? = "autosave",
        at: Long = SAVED_AT,
        unsent: Boolean = false,
        rollback: Boolean = false
    ) = db.saveCacheDao().insert(
            SaveCacheEntity(
                gameId = GAME,
                emulatorId = EMULATOR,
                cachedAt = Instant.ofEpochMilli(at),
                saveSize = 1L,
                cachePath = "7/$at/save.srm",
                contentHash = hash,
                isRollback = rollback,
                channelName = channel,
                needsRemoteSync = unsent,
                ownerUserId = OWNER
            )
        )

    private suspend fun record(channel: String = "autosave") =
        dao.getByGameEmulatorAndChannel(GAME, 0L, EMULATOR, channel, OWNER)!!

    @Test
    fun aPendingRecordWhoseNewestSaveIsTheHeldSnapshotSettles() = runBlocking {
        givenRecord()
        givenCached("old", at = SAVED_AT - 100)
        givenCached("sent")
        givenHeld("sent")

        assertEquals(1, dao.settleRecordsHeldAsSnapshots())
        assertEquals(SaveSyncEntity.STATUS_SYNCED, record().syncStatus)
        assertEquals(0, dao.settleRecordsHeldAsSnapshots())
    }

    @Test
    fun aNamedChannelSettlesAgainstItsOwnLabel() = runBlocking {
        givenRecord(channel = "Speedrun")
        givenCached("sent", channel = "Speedrun")
        givenHeld("sent", label = "default")
        assertEquals(0, dao.settleRecordsHeldAsSnapshots())

        givenHeld("sent", label = "Speedrun")
        assertEquals(1, dao.settleRecordsHeldAsSnapshots())
    }

    @Test
    fun aNewerSaveThanTheHeldSnapshotKeepsThePendingRecord() = runBlocking {
        givenRecord()
        givenCached("sent")
        givenCached("newer", at = SAVED_AT + 5)
        givenHeld("sent")

        assertEquals(0, dao.settleRecordsHeldAsSnapshots())
    }

    @Test
    fun aSaveWrittenAfterTheSnapshotKeepsThePendingRecord() = runBlocking {
        givenRecord()
        givenCached("sent")
        givenHeld("sent", updatedAt = SAVED_AT - 1)

        assertEquals(0, dao.settleRecordsHeldAsSnapshots())
    }

    @Test
    fun aMatchConfirmedAfterTheLastWriteSettlesPastNewerRollbackCopies() = runBlocking {
        givenRecord()
        val sent = givenCached("sent")
        db.saveCacheDao().markSynced(sent, Instant.ofEpochMilli(SAVED_AT + 1))
        givenCached("before restore", channel = null, at = SAVED_AT + 5, rollback = true)
        givenHeld("sent", updatedAt = SAVED_AT - 1)

        assertEquals(1, dao.settleRecordsHeldAsSnapshots())
    }

    @Test
    fun anUnsentSaveInTheChannelKeepsThePendingRecord() = runBlocking {
        givenRecord()
        givenCached("sent", unsent = true)
        givenHeld("sent")

        assertEquals(0, dao.settleRecordsHeldAsSnapshots())
    }

    @Test
    fun aConflictIsNeverSettledBySnapshots() = runBlocking {
        givenRecord(status = SaveSyncEntity.STATUS_CONFLICT)
        givenCached("sent")
        givenHeld("sent")

        assertEquals(0, dao.settleRecordsHeldAsSnapshots())
        assertEquals(SaveSyncEntity.STATUS_CONFLICT, record().syncStatus)
    }

    @Test
    fun markingInStepWithoutATimeKeepsTheRecordedOne() = runBlocking {
        givenRecord(lastSyncedAt = Instant.ofEpochMilli(5))

        dao.markInStep(GAME, 0L, EMULATOR, "autosave", OWNER, null)
        assertEquals(SaveSyncEntity.STATUS_SYNCED, record().syncStatus)
        assertEquals(Instant.ofEpochMilli(5), record().lastSyncedAt)

        dao.markInStep(GAME, 0L, EMULATOR, "autosave", OWNER, Instant.ofEpochMilli(9))
        assertEquals(Instant.ofEpochMilli(9), record().lastSyncedAt)
    }

    @Test
    fun onlyASyncedRecordTurnsPending() = runBlocking {
        givenRecord(status = SaveSyncEntity.STATUS_SYNCED)
        givenRecord(status = SaveSyncEntity.STATUS_CONFLICT, channel = "Speedrun")

        dao.markUploadPending(GAME, 0L, EMULATOR, "autosave", OWNER)
        dao.markUploadPending(GAME, 0L, EMULATOR, "Speedrun", OWNER)

        assertEquals(SaveSyncEntity.STATUS_PENDING_UPLOAD, record().syncStatus)
        assertEquals(SaveSyncEntity.STATUS_CONFLICT, record("Speedrun").syncStatus)
    }

    private suspend fun givenQueuedSave(status: SyncStatus) = db.pendingSyncQueueDao().insert(
        PendingSyncQueueEntity(
            gameId = GAME,
            rommId = 70L,
            syncType = SyncType.SAVE_FILE,
            priority = SyncPriority.SAVE_FILE,
            payloadJson = "{}",
            status = status,
            ownerUserId = OWNER
        )
    )

    @Test
    fun aPendingRecordWithNothingToSendIsStuck() = runBlocking {
        givenRecord()
        givenCached("sent", channel = null)
        givenCached("other slot", channel = "Speedrun", unsent = true)
        givenQueuedSave(SyncStatus.FAILED)

        assertEquals(listOf("autosave"), dao.getStuckUploads(OWNER).map { it.channelName })
        assertEquals(emptyList<SaveSyncEntity>(), dao.getStuckUploads(OWNER + 1))
    }

    @Test
    fun aRecordWithAnUnsentSaveIsNotStuck() = runBlocking {
        givenRecord()
        givenCached("unsent", channel = null, unsent = true)

        assertEquals(emptyList<SaveSyncEntity>(), dao.getStuckUploads(OWNER))
    }

    @Test
    fun aRecordWithAQueuedUploadIsNotStuck() = runBlocking {
        givenRecord()
        givenQueuedSave(SyncStatus.PENDING)

        assertEquals(emptyList<SaveSyncEntity>(), dao.getStuckUploads(OWNER))
    }

    @Test
    fun onlyRecordsWaitingToUploadAreStuck() = runBlocking {
        givenRecord(status = SaveSyncEntity.STATUS_SYNCED)
        givenRecord(status = SaveSyncEntity.STATUS_CONFLICT, channel = "A")
        givenRecord(status = SaveSyncEntity.STATUS_SERVER_NEWER, channel = "B")
        givenRecord(status = SaveSyncEntity.STATUS_LOCAL_NEWER, channel = "C")

        assertEquals(listOf("C"), dao.getStuckUploads(OWNER).map { it.channelName })
    }

    private companion object {
        const val GAME = 7L
        const val OWNER = 3L
        const val EMULATOR = "builtin"
        const val SAVED_AT = 1_000_000L
    }
}
