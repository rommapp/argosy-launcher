package com.nendo.argosy.data.social.uploader

import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.PlayRecordDeletionDao
import com.nendo.argosy.data.local.dao.PlaySessionDao
import com.nendo.argosy.data.local.entity.PlayRecordDeletionEntity
import com.nendo.argosy.data.local.entity.PlaySessionEntity
import com.nendo.argosy.data.model.PlayRecordCutoffs
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.remote.romm.RomMApi
import com.nendo.argosy.data.remote.romm.RomMCapabilities
import com.nendo.argosy.data.remote.romm.RomMConnectionManager
import com.nendo.argosy.data.remote.romm.RomMDevice
import com.nendo.argosy.data.remote.romm.RomMPlaySession
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import retrofit2.Response
import java.time.Instant
import java.time.ZoneOffset

class PlaySessionPullTest {

    private val playSessionDao: PlaySessionDao = mockk {
        coEvery { insert(any()) } returns 1L
        coEvery { getLatestRommStartForDevice(any(), any()) } returns null
    }
    private val playRecordDeletionDao: PlayRecordDeletionDao = mockk {
        coEvery { getForOwner(any()) } returns emptyList()
    }
    private val gameDao: GameDao = mockk {
        coEvery { getByRommId(any()) } returns null
    }
    private val syncPreferencesRepository: SyncPreferencesRepository = mockk {
        coEvery { getRommUserId() } returns 7L
        coEvery { setRommPlaySessionLastPull(any()) } returns Unit
        coEvery { getRommPlaySessionLastPull() } returns null
    }
    private val api: RomMApi = mockk {
        coEvery { getPlaySessions(null, null, any(), any(), any(), any()) } returns Response.success(emptyList())
    }
    private val connectionManager: RomMConnectionManager = mockk {
        every { getCapabilities() } returns mockk<RomMCapabilities> {
            every { supportsPlaySessionIngest } returns true
            every { supportsStreaming } returns true
        }
        every { isConnected() } returns true
        every { getApi() } returns api
        every { getDeviceId() } returns "dev-this"
    }
    private val remotePlayTimeFolder: RemotePlayTimeFolder = mockk {
        coEvery { fold(any()) } returns 0
    }
    private val now = Instant.parse("2026-12-05T12:00:00Z")
    private val startupFloor = Instant.parse("2026-11-01T00:00:00Z")
    private val pull = PlaySessionPull(
        playSessionDao,
        playRecordDeletionDao,
        gameDao,
        syncPreferencesRepository,
        connectionManager,
        remotePlayTimeFolder,
        { now },
        { ZoneOffset.UTC }
    )

    private val otherDevice = RomMDevice(
        id = "dev-other",
        name = "Acme ZX-90",
        platform = "android",
        client = "argosy",
        clientVersion = "2.15.0"
    )

    private fun remote(id: Long, romId: Long = 99L) = RomMPlaySession(
        id = id,
        deviceId = "dev-other",
        romId = romId,
        startTime = "2026-05-15T12:00:00Z",
        endTime = "2026-05-15T12:30:00Z",
        durationMs = 1_500_000L
    )

    private val unresolved: suspend (Long) -> PulledGameRef = { PulledGameRef.unresolved(it) }

    @Test
    fun `sessions whose server id is already held are not inserted again`() = runTest {
        coEvery { playSessionDao.getHeldRommSessionIds(listOf(1L, 2L, 3L)) } returns listOf(2L)

        val added = pull.insertMissing(
            listOf(remote(1), remote(2), remote(3)),
            otherDevice,
            7L,
            PlayRecordCutoffs.NONE,
            unresolved
        )

        assertEquals(2, added)
        val inserted = mutableListOf<PlaySessionEntity>()
        coVerify(exactly = 2) { playSessionDao.insert(capture(inserted)) }
        assertEquals(listOf(1L, 3L), inserted.map { it.rommSessionId })
    }

    @Test
    fun `a pulled row is owned, stamped with the server id and never queued for either upload`() = runTest {
        coEvery { playSessionDao.getHeldRommSessionIds(any()) } returns emptyList()
        val captured = slot<PlaySessionEntity>()
        coEvery { playSessionDao.insert(capture(captured)) } returns 1L

        pull.insertMissing(listOf(remote(5)), otherDevice, 7L, PlayRecordCutoffs.NONE, unresolved)

        val row = captured.captured
        assertEquals(7L, row.ownerUserId)
        assertEquals(5L, row.rommSessionId)
        assertNull(row.userId)
        assertEquals("dev-other", row.deviceId)
        assertEquals("Acme ZX-90", row.deviceModel)
        assertEquals(1_500_000L, row.activePlayMs)
        assertEquals(300_000L, row.standbyMs)
        assertEquals(-99L, row.gameId)
    }

    @Test
    fun `a session without a rom is skipped`() = runTest {
        coEvery { playSessionDao.getHeldRommSessionIds(any()) } returns emptyList()

        val added = pull.insertMissing(
            listOf(remote(1).copy(romId = null)),
            otherDevice,
            7L,
            PlayRecordCutoffs.NONE,
            unresolved
        )

        assertEquals(0, added)
        coVerify(exactly = 0) { playSessionDao.insert(any()) }
    }

    @Test
    fun `a session of a deleted game that started before the cutoff is not stored again`() = runTest {
        coEvery { playSessionDao.getHeldRommSessionIds(any()) } returns emptyList()
        val cutoffs = PlayRecordCutoffs(mapOf(-99L to Instant.parse("2026-05-15T12:00:01Z")))

        val added = pull.insertMissing(listOf(remote(1)), otherDevice, 7L, cutoffs, unresolved)

        assertEquals(0, added)
        coVerify(exactly = 0) { playSessionDao.insert(any()) }
    }

    @Test
    fun `a session of a deleted game that started after the cutoff is stored`() = runTest {
        coEvery { playSessionDao.getHeldRommSessionIds(any()) } returns emptyList()
        val cutoffs = PlayRecordCutoffs(mapOf(-99L to Instant.parse("2026-05-15T11:59:59Z")))

        val added = pull.insertMissing(listOf(remote(1)), otherDevice, 7L, cutoffs, unresolved)

        assertEquals(1, added)
        coVerify(exactly = 1) { playSessionDao.insert(any()) }
    }

    @Test
    fun `a cutoff on another game does not hold back this game's sessions`() = runTest {
        coEvery { playSessionDao.getHeldRommSessionIds(any()) } returns emptyList()
        val cutoffs = PlayRecordCutoffs(mapOf(-98L to Instant.parse("2026-06-01T00:00:00Z")))

        val added = pull.insertMissing(listOf(remote(1)), otherDevice, 7L, cutoffs, unresolved)

        assertEquals(1, added)
    }

    @Test
    fun `run reads the account's cutoffs once and skips the deleted game's older sessions`() = runTest {
        listingReturns(remote(1), remote(2, romId = 98L))
        coEvery { playSessionDao.getLatestRommStartForDevice("dev-other", 7L) } returns Instant.parse("2026-12-04T20:00:00Z")
        coEvery { playSessionDao.getHeldRommSessionIds(any()) } returns emptyList()
        coEvery { api.getRom(any()) } returns Response.error(404, okhttp3.ResponseBody.create(null, ""))
        coEvery { playRecordDeletionDao.getForOwner(7L) } returns listOf(
            PlayRecordDeletionEntity(gameId = -99L, ownerUserId = 7L, deletedBefore = Instant.parse("2026-06-01T00:00:00Z"))
        )

        val summary = pull.run()

        assertEquals(1, summary.added)
        val inserted = mutableListOf<PlaySessionEntity>()
        coVerify(exactly = 1) { playSessionDao.insert(capture(inserted)) }
        assertEquals(-98L, inserted.single().gameId)
        coVerify(exactly = 1) { playRecordDeletionDao.getForOwner(7L) }
    }

    private val listing = "2026-11-01T00:00:00Z"

    private fun listingReturns(vararg sessions: RomMPlaySession) {
        coEvery { api.getPlaySessions(null, null, listing, null, 200, 0) } returns Response.success(sessions.toList())
    }

    private suspend fun afterStartupPull() {
        listingReturns(remote(1))
        coEvery { playSessionDao.getHeldRommSessionIds(any()) } returns listOf(1L)
        coEvery { playSessionDao.getLatestRommStartForDevice("dev-other", 7L) } returns Instant.parse("2026-12-04T20:00:00Z")
        coEvery { api.getPlaySessions(null, "dev-other", any(), null, 200, 0) } returns Response.success(emptyList())
        pull.run()
    }

    @Test
    fun `the full listing pages until a short page and never asks for this device's sessions`() = runTest {
        val firstPage = (1L..200L).map { remote(it) }
        coEvery { api.getPlaySessions(null, null, listing, null, 200, 0) } returns Response.success(firstPage)
        coEvery { api.getPlaySessions(null, null, listing, null, 200, 200) } returns Response.success(listOf(remote(201L)))
        coEvery { playSessionDao.getLatestRommStartForDevice("dev-other", 7L) } returns Instant.parse("2026-12-04T20:00:00Z")
        coEvery { playSessionDao.getHeldRommSessionIds(any()) } returns emptyList()
        coEvery { api.getRom(99L) } returns Response.error(404, okhttp3.ResponseBody.create(null, ""))

        val summary = pull.run()

        assertEquals(PlaySessionPull.Summary(added = 201, devices = 1), summary)
        coVerify(exactly = 0) { api.getPlaySessions(any(), "dev-this", any(), any(), any(), any()) }
        coVerify(exactly = 0) { api.getDevices() }
        coVerify(exactly = 1) { api.getRom(99L) }
        coVerify(exactly = 1) { syncPreferencesRepository.setRommPlaySessionLastPull(now) }
    }

    @Test
    fun `a device seen for the first time in the listing is read from its first session`() = runTest {
        listingReturns(remote(1))
        coEvery { playSessionDao.getHeldRommSessionIds(any()) } returns emptyList()
        coEvery { api.getRom(any()) } returns Response.error(404, okhttp3.ResponseBody.create(null, ""))
        coEvery { api.getPlaySessions(null, "dev-other", null, null, 200, 0) } returns
            Response.success(listOf(remote(5).copy(startTime = "2026-03-01T10:00:00Z", endTime = "2026-03-01T11:00:00Z")))

        val summary = pull.run()

        assertEquals(2, summary.added)
        coVerify(exactly = 1) { api.getPlaySessions(null, "dev-other", null, null, 200, 0) }
    }

    @Test
    fun `the full listing stores other devices' sessions and never this device's own`() = runTest {
        coEvery { playSessionDao.getLatestRommStartForDevice("dev-other", 7L) } returns Instant.parse("2026-12-04T20:00:00Z")
        coEvery { api.getPlaySessions(null, null, startupFloor.toString(), null, 200, 0) } returns
            Response.success(listOf(remote(1), remote(2).copy(deviceId = null), remote(3).copy(deviceId = "dev-this")))
        coEvery { playSessionDao.getHeldRommSessionIds(any()) } returns emptyList()
        coEvery { api.getRom(any()) } returns Response.error(404, okhttp3.ResponseBody.create(null, ""))

        pull.run()

        val inserted = mutableListOf<PlaySessionEntity>()
        coVerify(exactly = 2) { playSessionDao.insert(capture(inserted)) }
        assertEquals(setOf(1L, 2L), inserted.map { it.rommSessionId }.toSet())
        assertEquals(
            setOf("dev-other", PlaySessionPull.ROMM_STREAMING_DEVICE_ID),
            inserted.map { it.deviceId }.toSet()
        )
    }

    @Test
    fun `a later pull asks each device found by the listing from its newest held session`() = runTest {
        afterStartupPull()

        pull.run()

        coVerify(exactly = 1) {
            api.getPlaySessions(null, "dev-other", "2026-12-04T20:00:00Z", null, 200, 0)
        }
        coVerify(exactly = 1) { api.getPlaySessions(null, null, any(), any(), any(), any()) }
    }

    @Test
    fun `a later pull reads a device idle since before last month from the start of last month`() = runTest {
        afterStartupPull()
        coEvery { playSessionDao.getLatestRommStartForDevice("dev-other", 7L) } returns Instant.parse("2026-05-01T00:00:00Z")

        pull.run()

        coVerify(exactly = 1) { api.getPlaySessions(null, "dev-other", startupFloor.toString(), null, 200, 0) }
    }

    @Test
    fun `a startup pull that stops early leaves the next pull a full one`() = runTest {
        coEvery { playSessionDao.getLatestRommStartForDevice("dev-other", 7L) } returns Instant.parse("2026-12-04T20:00:00Z")
        coEvery { api.getPlaySessions(null, null, startupFloor.toString(), null, 200, 0) } returns
            Response.error(500, okhttp3.ResponseBody.create(null, ""))
        pull.run()
        coEvery { api.getPlaySessions(null, null, startupFloor.toString(), null, 200, 0) } returns Response.success(emptyList())

        val summary = pull.run()

        assertNull(summary.stoppedBy)
        coVerify(exactly = 2) { api.getPlaySessions(null, null, startupFloor.toString(), null, 200, 0) }
        assertEquals(now, pull.lastFullPullAt)
    }

    @Test
    fun `a full pull asked for later reads the full listing again`() = runTest {
        afterStartupPull()

        pull.run(full = true)

        coVerify(exactly = 2) { api.getPlaySessions(null, null, startupFloor.toString(), null, 200, 0) }
    }

    @Test
    fun `last month starts on its first day in the device's zone`() {
        assertEquals(
            Instant.parse("2026-11-01T00:00:00Z"),
            PlaySessionPull.startOfLastMonth(Instant.parse("2026-12-05T12:00:00Z"), ZoneOffset.UTC)
        )
        assertEquals(
            Instant.parse("2025-12-01T00:00:00Z"),
            PlaySessionPull.startOfLastMonth(Instant.parse("2026-01-10T12:00:00Z"), ZoneOffset.UTC)
        )
        assertEquals(
            Instant.parse("2026-10-31T15:00:00Z"),
            PlaySessionPull.startOfLastMonth(Instant.parse("2026-12-05T12:00:00Z"), java.time.ZoneId.of("Asia/Tokyo"))
        )
    }

    @Test
    fun `a page that fails stops the run and is reported`() = runTest {
        coEvery { api.getPlaySessions(null, null, listing, null, 200, 0) } returns
            Response.error(500, okhttp3.ResponseBody.create(null, ""))

        val summary = pull.run()

        assertEquals("Play sessions returned 500", summary.stoppedBy)
        coVerify(exactly = 0) { syncPreferencesRepository.setRommPlaySessionLastPull(any()) }
        coVerify(exactly = 1) { remotePlayTimeFolder.fold(7L) }
    }

    @Test
    fun `a run without a connection still adds sessions already pulled to the totals`() = runTest {
        every { connectionManager.isConnected() } returns false

        val summary = pull.run()

        assertEquals("Capability or connection unavailable", summary.stoppedBy)
        coVerify(exactly = 1) { remotePlayTimeFolder.fold(7L) }
    }

    @Test
    fun `sessions with no device are stored under the streaming token`() = runTest {
        coEvery { api.getDevices() } returns Response.success(emptyList())
        coEvery { api.getPlaySessions(null, null, startupFloor.toString(), null, 200, 0) } returns
            Response.success(listOf(remote(1).copy(deviceId = null)))
        coEvery { playSessionDao.getHeldRommSessionIds(any()) } returns emptyList()
        coEvery { api.getRom(any()) } returns Response.error(404, okhttp3.ResponseBody.create(null, ""))
        val captured = slot<PlaySessionEntity>()
        coEvery { playSessionDao.insert(capture(captured)) } returns 1L

        val summary = pull.run()

        assertEquals(PlaySessionPull.Summary(added = 1, devices = 0), summary)
        assertEquals(PlaySessionPull.ROMM_STREAMING_DEVICE_ID, captured.captured.deviceId)
        assertEquals(1L, captured.captured.rommSessionId)
        assertNull(captured.captured.userId)
    }

    @Test
    fun `a streaming session whose server id is already held is not inserted again`() = runTest {
        coEvery { api.getDevices() } returns Response.success(emptyList())
        coEvery { api.getPlaySessions(null, null, startupFloor.toString(), null, 200, 0) } returns
            Response.success(listOf(remote(3).copy(deviceId = null)))
        coEvery { playSessionDao.getHeldRommSessionIds(listOf(3L)) } returns listOf(3L)

        val summary = pull.run()

        assertEquals(PlaySessionPull.Summary(added = 0, devices = 0), summary)
        coVerify(exactly = 0) { playSessionDao.insert(any()) }
    }

    @Test
    fun `a server without streaming keeps no device-less sessions from the full listing`() = runTest {
        every { connectionManager.getCapabilities() } returns mockk<RomMCapabilities> {
            every { supportsPlaySessionIngest } returns true
            every { supportsStreaming } returns false
        }
        coEvery { api.getDevices() } returns Response.success(emptyList())
        coEvery { api.getPlaySessions(null, null, startupFloor.toString(), null, 200, 0) } returns
            Response.success(listOf(remote(4).copy(deviceId = null)))

        val summary = pull.run()

        assertNull(summary.stoppedBy)
        coVerify(exactly = 0) { playSessionDao.insert(any()) }
    }

    @Test
    fun `without the ingest capability nothing is pulled`() = runTest {
        every { connectionManager.getCapabilities() } returns mockk<RomMCapabilities> {
            every { supportsPlaySessionIngest } returns false
        }

        val summary = pull.run()

        assertEquals(0, summary.added)
        coVerify(exactly = 0) { api.getDevices() }
    }
}
