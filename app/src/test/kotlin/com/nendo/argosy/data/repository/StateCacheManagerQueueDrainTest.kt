package com.nendo.argosy.data.repository

import android.content.Context
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.PendingSyncQueueDao
import com.nendo.argosy.data.local.dao.StateCacheDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.PendingSyncQueueEntity
import com.nendo.argosy.data.local.entity.StateCacheEntity
import com.nendo.argosy.data.local.entity.SyncPriority
import com.nendo.argosy.data.local.entity.SyncType
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.remote.romm.RomMApi
import com.nendo.argosy.data.sync.SaveStatePayload
import com.nendo.argosy.data.sync.SyncPayloadCodec
import com.squareup.moshi.Moshi
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.spyk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.time.Instant

class StateCacheManagerQueueDrainTest {

    private val gameDao: GameDao = mockk(relaxed = true)
    private val stateCacheDao: StateCacheDao = mockk(relaxed = true)
    private val pendingSyncQueueDao: PendingSyncQueueDao = mockk(relaxed = true)
    private val saveSyncApiClient: SaveSyncApiClient = mockk(relaxed = true)
    private val api: RomMApi = mockk(relaxed = true)
    private val codec = SyncPayloadCodec(Moshi.Builder().build())
    private lateinit var manager: StateCacheManager

    private val game = GameEntity(
        id = GAME_ID,
        title = "Blue",
        sortTitle = "blue",
        platformId = 1L,
        platformSlug = "gb",
        rommId = CURRENT_ROM,
        igdbId = null,
        localPath = "/storage/roms/blue.gb",
        source = GameSource.ROMM_SYNCED
    )

    private val state = StateCacheEntity(
        id = STATE_ID,
        gameId = GAME_ID,
        platformSlug = "gb",
        emulatorId = "retroarch",
        slotNumber = 1,
        cachedAt = Instant.EPOCH,
        stateSize = 8L,
        cachePath = "states/1.state"
    )

    @Before
    fun setup() {
        every { saveSyncApiClient.getApi() } returns api
        coEvery { gameDao.getById(GAME_ID) } returns game
        coEvery { stateCacheDao.getById(STATE_ID) } returns state
        manager = spyk(
            StateCacheManager(
                context = mockk<Context>(relaxed = true),
                gameDao = gameDao,
                versionFiles = com.nendo.argosy.data.sync.fixtures.mainVersionFiles(gameDao),
                stateCacheDao = stateCacheDao,
                stateTombstoneDao = mockk(relaxed = true),
                saveCacheDao = mockk(relaxed = true),
                saveSyncDao = mockk(relaxed = true),
                pendingSyncQueueDao = pendingSyncQueueDao,
                emulatorSaveConfigDao = mockk(relaxed = true),
                syncPreferencesRepository = mockk(relaxed = true) {
                    coEvery { getRommUserId() } returns null
                },
                coreVersionExtractor = mockk(relaxed = true),
                retroArchConfigParser = mockk(relaxed = true),
                retroArchPathResolver = mockk(relaxed = true),
                libretroStatePathResolver = mockk(relaxed = true),
                saveSyncApiClient = saveSyncApiClient,
                payloadCodec = codec,
                attributionRepository = mockk(relaxed = true),
                stateOwnershipTracker = mockk(relaxed = true)
            )
        )
        coEvery { manager.uploadStateToRomM(any(), any(), any(), any()) } returns
            StateCacheManager.StateCloudResult.Success
    }

    @Test
    fun `a queued state keyed to another rom stays local and is not uploaded`() = runTest {
        coEvery { pendingSyncQueueDao.getRetryableBySyncType(SyncType.SAVE_STATE) } returns listOf(row(STALE_ROM))

        val uploaded = manager.processPendingStateUploads()

        assertEquals(0, uploaded)
        coVerify(exactly = 0) { manager.uploadStateToRomM(any(), any(), any(), any()) }
        coVerify(exactly = 0) { stateCacheDao.deleteById(any()) }
        coVerify { pendingSyncQueueDao.deleteById(ROW_ID) }
    }

    @Test
    fun `a queued state keyed to the game's rom still uploads to that rom`() = runTest {
        coEvery { pendingSyncQueueDao.getRetryableBySyncType(SyncType.SAVE_STATE) } returns listOf(row(CURRENT_ROM))

        val uploaded = manager.processPendingStateUploads()

        assertEquals(1, uploaded)
        coVerify(exactly = 1) { manager.uploadStateToRomM(state, CURRENT_ROM, "blue", api) }
    }

    @Test
    fun `a queued state detached from its game stays local and is not uploaded`() = runTest {
        coEvery { stateCacheDao.getById(STATE_ID) } returns state.copy(gameId = -GAME_ID)
        coEvery { pendingSyncQueueDao.getRetryableBySyncType(SyncType.SAVE_STATE) } returns listOf(row(CURRENT_ROM))

        val uploaded = manager.processPendingStateUploads()

        assertEquals(0, uploaded)
        coVerify(exactly = 0) { manager.uploadStateToRomM(any(), any(), any(), any()) }
        coVerify(exactly = 0) { stateCacheDao.deleteById(any()) }
        coVerify { pendingSyncQueueDao.deleteById(ROW_ID) }
    }

    @Test
    fun `a state the server can't be asked about waits, and nothing is sent`() = runTest {
        val refused = retrofit2.Response.error<com.nendo.argosy.data.remote.romm.RomMState>(500, okhttp3.ResponseBody.create(null, ""))
        val answers = listOf<() -> retrofit2.Response<com.nendo.argosy.data.remote.romm.RomMState>>(
            { refused }, { throw java.io.IOException("timeout") }
        )
        for (answer in answers) {
            val result = uploadOver(serverUpdatedAt = "2026-12-02T10:00:00Z", answer = answer)

            org.junit.Assert.assertTrue(result is StateCacheManager.StateCloudResult.Error)
        }
        coVerify(exactly = 0) { api.updateState(any(), any(), any()) }
        coVerify(exactly = 0) { api.uploadState(any(), any(), any(), any()) }
    }

    @Test
    fun `a state deleted from the server is made again`() = runTest {
        val gone = retrofit2.Response.error<com.nendo.argosy.data.remote.romm.RomMState>(404, okhttp3.ResponseBody.create(null, ""))
        uploadOver(serverUpdatedAt = "2026-12-01T10:00:00Z", answer = { gone }, update = gone)

        coVerify(exactly = 1) { api.uploadState(CURRENT_ROM, any(), any(), any()) }
    }

    @Test
    fun `a state a sync channel holds is left as it is, this one goes up as its own`() = runTest {
        uploadOver(serverUpdatedAt = "2026-12-01T10:00:00Z", channelId = "c-default")

        coVerify(exactly = 0) { api.updateState(any(), any(), any()) }
        coVerify(exactly = 1) { api.uploadState(CURRENT_ROM, any(), any(), any()) }
        coVerify { stateCacheDao.updateSyncState(STATE_ID, 8L, StateCacheEntity.STATUS_SYNCED, any(), any()) }
    }

    @Test
    fun `a state the server refuses to replace goes up as its own, and is never unlinked before that`() = runTest {
        val held = retrofit2.Response.error<com.nendo.argosy.data.remote.romm.RomMState>(409, okhttp3.ResponseBody.create(null, ""))
        val result = uploadOver(serverUpdatedAt = "2026-12-01T10:00:00Z", update = held)

        assertEquals(StateCacheManager.StateCloudResult.Success, result)
        coVerify(exactly = 1) { api.uploadState(CURRENT_ROM, any(), any(), any()) }
        coVerify(exactly = 1) { stateCacheDao.updateSyncState(any(), any(), any(), any(), any()) }
        coVerify { stateCacheDao.updateSyncState(STATE_ID, 8L, StateCacheEntity.STATUS_SYNCED, any(), any()) }
    }

    @Test
    fun `a replacement that fails for another reason waits and makes no new state`() = runTest {
        val broken = retrofit2.Response.error<com.nendo.argosy.data.remote.romm.RomMState>(500, okhttp3.ResponseBody.create(null, ""))
        val result = uploadOver(serverUpdatedAt = "2026-12-01T10:00:00Z", update = broken)

        org.junit.Assert.assertTrue(result is StateCacheManager.StateCloudResult.Error)
        coVerify(exactly = 0) { api.uploadState(any(), any(), any(), any()) }
    }

    @Test
    fun `the server's channel is read from its answer`() {
        val json = """{"id":7,"rom_id":100,"user_id":1,"file_name":"blue.state1","updated_at":"2026-12-01T10:00:00Z","channel_id":"c-default"}"""
        val state = Moshi.Builder().build().adapter(com.nendo.argosy.data.remote.romm.RomMState::class.java).fromJson(json)

        assertEquals("c-default", state?.channelId)
    }

    private suspend fun uploadOver(
        serverUpdatedAt: String,
        channelId: String? = null,
        answer: (() -> retrofit2.Response<com.nendo.argosy.data.remote.romm.RomMState>)? = null,
        update: retrofit2.Response<com.nendo.argosy.data.remote.romm.RomMState>? = null
    ): StateCacheManager.StateCloudResult {
        val cached = kotlin.io.path.createTempFile().toFile().apply { writeText("new bytes"); deleteOnExit() }
        val linked = state.copy(rommSaveId = 7L, serverUpdatedAt = Instant.parse("2026-12-01T10:00:00.123Z"), lastUploadedHash = "old")
        every { manager.getCacheFile(linked) } returns cached
        coEvery { manager.uploadStateToRomM(any(), any(), any(), any()) } coAnswers { callOriginal() }
        val server = com.nendo.argosy.data.remote.romm.RomMState(
            id = 7L, romId = CURRENT_ROM, userId = 1L, fileName = "blue.state1", updatedAt = serverUpdatedAt,
            channelId = channelId
        )
        coEvery { api.getState(7L) } coAnswers { answer?.invoke() ?: retrofit2.Response.success(server) }
        coEvery { api.updateState(any(), any(), any()) } returns (update ?: retrofit2.Response.success(server))
        coEvery { api.uploadState(any(), any(), any(), any()) } returns retrofit2.Response.success(server.copy(id = 8L))

        return manager.uploadStateToRomM(linked, CURRENT_ROM, "blue", api)
    }

    @Test
    fun `a state another device changed on the server is not replaced, this one goes up as its own`() = runTest {
        uploadOver(serverUpdatedAt = "2026-12-02T10:00:00Z")

        coVerify(exactly = 0) { api.updateState(any(), any(), any()) }
        coVerify(exactly = 1) { api.uploadState(CURRENT_ROM, any(), any(), any()) }
        coVerify { stateCacheDao.updateSyncState(STATE_ID, 8L, StateCacheEntity.STATUS_SYNCED, any(), any()) }
    }

    @Test
    fun `a state the server still holds as this device left it is replaced`() = runTest {
        uploadOver(serverUpdatedAt = "2026-12-01T10:00:00.123456Z")

        coVerify(exactly = 1) { api.updateState(7L, any(), any()) }
        coVerify(exactly = 0) { api.uploadState(any(), any(), any(), any()) }
    }

    private fun unchangedUpload(rommSaveId: Long?) = runTest {
        val bytes = "same bytes".toByteArray()
        val cached = kotlin.io.path.createTempFile().toFile().apply { writeBytes(bytes); deleteOnExit() }
        val hash = java.security.MessageDigest.getInstance("MD5").digest(bytes).joinToString("") { "%02x".format(it) }
        val unchanged = state.copy(
            lastUploadedHash = hash,
            rommSaveId = rommSaveId,
            syncStatus = StateCacheEntity.STATUS_PENDING_UPLOAD
        )
        every { manager.getCacheFile(unchanged) } returns cached
        coEvery { manager.uploadStateToRomM(any(), any(), any(), any()) } coAnswers { callOriginal() }

        val result = manager.uploadStateToRomM(unchanged, CURRENT_ROM, "blue", api)

        assertEquals(StateCacheManager.StateCloudResult.AlreadySynced, result)
    }

    @Test
    fun `an unchanged state already on the server is marked synced instead of staying pending`() {
        unchangedUpload(rommSaveId = 463L)

        coVerify { stateCacheDao.updateSyncStatus(STATE_ID, StateCacheEntity.STATUS_SYNCED) }
    }

    @Test
    fun `an unchanged state with no server copy keeps its status`() {
        unchangedUpload(rommSaveId = null)

        coVerify(exactly = 0) { stateCacheDao.updateSyncStatus(any(), any()) }
    }

    private fun row(rommId: Long) = PendingSyncQueueEntity(
        id = ROW_ID,
        gameId = GAME_ID,
        rommId = rommId,
        syncType = SyncType.SAVE_STATE,
        priority = SyncPriority.SAVE_STATE,
        payloadJson = codec.encode(SaveStatePayload(STATE_ID, "retroarch"))
    )

    private companion object {
        const val GAME_ID = 1L
        const val ROW_ID = 50L
        const val STATE_ID = 60L
        const val CURRENT_ROM = 100L
        const val STALE_ROM = 200L
    }
}
