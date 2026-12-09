package com.nendo.argosy.data.sync.steam

import com.nendo.argosy.data.local.entity.RommSteamGameEntity
import com.nendo.argosy.data.remote.romm.RomMApi
import com.nendo.argosy.data.remote.romm.RomMCapabilities
import com.nendo.argosy.data.remote.romm.RomMChannel
import com.nendo.argosy.data.remote.romm.RomMChannelCreate
import com.nendo.argosy.data.remote.romm.RomMConnectionManager
import com.nendo.argosy.data.remote.romm.RomMSave
import com.nendo.argosy.data.remote.romm.RomMSnapshot
import com.nendo.argosy.data.storage.AndroidDataAccessor
import com.nendo.argosy.data.sync.SaveArchiver
import com.nendo.argosy.data.sync.fixtures.realFsFal
import com.nendo.argosy.data.sync.snapshot.PushOutcome
import com.nendo.argosy.data.sync.snapshot.SnapshotFailure
import com.nendo.argosy.data.sync.snapshot.SnapshotPusher
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import okhttp3.MultipartBody
import okhttp3.ResponseBody.Companion.toResponseBody
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Response
import java.io.File
import java.time.Instant
import kotlin.io.path.createTempDirectory

class SteamSaveBackupUploaderTest {

    private lateinit var tempDir: File
    private lateinit var backup: File
    private val api = mockk<RomMApi>()
    private var snapshots = true
    private var rejected = false
    private val connectionManager = mockk<RomMConnectionManager>(relaxed = true).also { manager ->
        every { manager.getApi() } returns api
        every { manager.isConnected() } returns true
        every { manager.getDeviceId() } returns DEVICE_ID
        every { manager.getCapabilities() } answers { RomMCapabilities.NONE.copy(supportsSnapshots = snapshots) }
        coEvery { manager.physicalChannelsRejected() } answers { rejected }
        coEvery { manager.setPhysicalChannelsRejected(any()) } answers { rejected = firstArg() }
    }
    private val pusher = mockk<SnapshotPusher>()
    private val uploader = SteamSaveBackupUploader(
        connectionManager,
        pusher,
        SaveArchiver(mockk<AndroidDataAccessor>(relaxed = true), realFsFal())
    )
    private val record = RommSteamGameEntity(
        ownerUserId = 5L,
        rommId = ROM_ID,
        steamAppId = 400L,
        name = "Portal",
        rommPlatformId = 12L
    )
    private val cachedAt = Instant.parse("2026-12-05T10:15:30Z")
    private val manifest = slot<JSONObject>()
    private val legacyPart = slot<MultipartBody.Part>()

    @Before
    fun setUp() {
        tempDir = createTempDirectory("steam_upload").toFile()
        backup = File(tempDir, "steam-cloud-400.zip")
        java.util.zip.ZipOutputStream(backup.outputStream()).use { out ->
            out.putNextEntry(java.util.zip.ZipEntry("%GameInstall%save/slot1.sav"))
            out.write(byteArrayOf(1, 2, 3))
            out.closeEntry()
        }
        coEvery { pusher.push(api, DEVICE_ID, capture(manifest), any(), any(), any(), any()) } returns
            PushOutcome.Written(RomMSnapshot(id = 90L, digest = "d"))
        coEvery {
            api.uploadSave(ROM_ID, "steam-cloud", any(), any(), any(), capture(legacyPart), any())
        } returns Response.success(mockk<RomMSave>(relaxed = true))
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    private fun channelsListed(vararg channels: RomMChannel) {
        coEvery { api.listPhysicalGameChannels(listOf(ROM_ID)) } returns Response.success(channels.toList())
    }

    private fun legacyFileName(): String? = legacyPart.captured.headers?.get("Content-Disposition")
        ?.substringAfter("filename=\"")?.substringBefore("\"")

    @Test
    fun `a snapshot server gets a snapshot on the game's default channel keyed by rom id`() = runTest {
        channelsListed(RomMChannel(id = "c1", label = "default", romId = ROM_ID, currentSnapshotId = 5L))

        assertTrue(uploader.upload(record, backup, cachedAt))

        val sent = manifest.captured
        assertEquals(ROM_ID, sent.getLong("rom_id"))
        assertFalse(sent.has("rom_file_id"))
        assertEquals("c1", sent.getString("channel_id"))
        assertEquals(5L, sent.getLong("expected_current_id"))
        assertEquals("native", sent.getJSONObject("save").getString("format"))
        assertEquals("FOLDER", sent.getJSONObject("save").getString("shape"))
        assertTrue(sent.getJSONObject("save").getString("hash").isNotEmpty())
        assertEquals("steam-cloud", sent.getString("emulator"))
        assertFalse(sent.getBoolean("is_hardcore"))
        coVerify(exactly = 0) { api.postChannel(any()) }
        coVerify(exactly = 0) { api.uploadSave(any(), any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun `a game without a default channel gets one keyed by its rom id`() = runTest {
        channelsListed(RomMChannel(id = "other", label = "default", romId = 99L))
        val created = slot<RomMChannelCreate>()
        coEvery { api.postChannel(capture(created)) } returns
            Response.success(RomMChannel(id = "c2", label = "default", romId = ROM_ID))

        assertTrue(uploader.upload(record, backup, cachedAt))

        assertEquals(RomMChannelCreate.forPhysicalGame(ROM_ID, "default"), created.captured)
        assertEquals("c2", manifest.captured.getString("channel_id"))
        assertTrue(manifest.captured.isNull("expected_current_id"))
    }

    @Test
    fun `a cancelled channel listing cancels the upload instead of falling back`() = runTest {
        coEvery { api.listPhysicalGameChannels(listOf(ROM_ID)) } throws CancellationException("left")

        val thrown = runCatching { uploader.upload(record, backup, cachedAt) }.exceptionOrNull()

        assertTrue(thrown is CancellationException)
        coVerify(exactly = 0) { api.postChannel(any()) }
        coVerify(exactly = 0) { api.uploadSave(any(), any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun `a 422 naming rom_file_id is remembered and the backup goes out as a legacy save in the same run`() = runTest {
        channelsListed()
        coEvery { api.postChannel(any()) } returns Response.error(
            422,
            """{"detail":[{"loc":["body","rom_file_id"],"msg":"Field required"}]}""".toResponseBody()
        )

        assertTrue(uploader.upload(record, backup, cachedAt))

        coVerify(exactly = 1) { connectionManager.setPhysicalChannelsRejected(true) }
        coVerify(exactly = 0) { pusher.push(any(), any(), any(), any(), any(), any(), any()) }
        coVerify(exactly = 1) { api.uploadSave(ROM_ID, "steam-cloud", any(), false, any(), any(), any()) }
    }

    @Test
    fun `a push refused with a 422 naming rom_file_id falls back to a legacy save`() = runTest {
        channelsListed(RomMChannel(id = "c1", label = "default", romId = ROM_ID))
        coEvery { pusher.push(any(), any(), any(), any(), any(), any(), any()) } returns PushOutcome.Failed(
            "push refused: 422 rom_file_id required",
            SnapshotFailure.REFUSED
        )

        assertTrue(uploader.upload(record, backup, cachedAt))

        coVerify(exactly = 1) { connectionManager.setPhysicalChannelsRejected(true) }
        coVerify(exactly = 1) { api.uploadSave(ROM_ID, "steam-cloud", any(), any(), any(), any(), any()) }
    }

    @Test
    fun `a server that refused rom_id channels before goes straight to a legacy save`() = runTest {
        rejected = true

        assertTrue(uploader.upload(record, backup, cachedAt))

        coVerify(exactly = 0) { api.listPhysicalGameChannels(any()) }
        coVerify(exactly = 0) { pusher.push(any(), any(), any(), any(), any(), any(), any()) }
        coVerify(exactly = 1) { api.uploadSave(ROM_ID, "steam-cloud", null, false, null, any(), null) }
    }

    @Test
    fun `a legacy backup is its own save named by the backup time`() = runTest {
        snapshots = false

        assertTrue(uploader.upload(record, backup, cachedAt))

        assertEquals("steam-cloud-400-20261205_101530.zip", legacyFileName())
        coVerify(exactly = 1) { api.uploadSave(ROM_ID, "steam-cloud", null, false, null, any(), null) }
    }

    @Test
    fun `a refused legacy upload reports failure`() = runTest {
        snapshots = false
        coEvery { api.uploadSave(any(), any(), any(), any(), any(), any(), any()) } returns
            Response.error(500, "".toResponseBody())

        assertFalse(uploader.upload(record, backup, cachedAt))
    }

    @Test
    fun `a snapshot failure that is not a rom_id refusal fails without a legacy save`() = runTest {
        channelsListed(RomMChannel(id = "c1", label = "default", romId = ROM_ID))
        coEvery { pusher.push(any(), any(), any(), any(), any(), any(), any()) } returns
            PushOutcome.Failed("push failed: timeout", SnapshotFailure.OFFLINE)

        assertFalse(uploader.upload(record, backup, cachedAt))

        coVerify(exactly = 0) { connectionManager.setPhysicalChannelsRejected(any()) }
        coVerify(exactly = 0) { api.uploadSave(any(), any(), any(), any(), any(), any(), any()) }
    }

    private companion object {
        const val ROM_ID = 70L
        const val DEVICE_ID = "device-1"
    }
}
