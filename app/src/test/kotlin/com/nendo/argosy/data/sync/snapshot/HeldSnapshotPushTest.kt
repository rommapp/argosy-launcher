package com.nendo.argosy.data.sync.snapshot

import android.content.Context
import com.nendo.argosy.data.emulator.BuiltinCoreResolver
import com.nendo.argosy.data.emulator.LibretroStatePathResolver
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.SaveCacheDao
import com.nendo.argosy.data.local.dao.SnapshotChannelDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.SnapshotChannelEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.remote.romm.RomMApi
import com.nendo.argosy.data.remote.romm.RomMCapabilities
import com.nendo.argosy.data.remote.romm.RomMChannel
import com.nendo.argosy.data.remote.romm.RomMRom
import com.nendo.argosy.data.remote.romm.RomMRomFile
import com.nendo.argosy.data.remote.romm.RomMSnapshot
import com.nendo.argosy.data.remote.romm.RomMSnapshotChannel
import com.nendo.argosy.data.remote.romm.RomMSnapshotSave
import com.nendo.argosy.data.remote.romm.RomMSnapshotState
import com.nendo.argosy.data.repository.ActiveSaveRepository
import com.nendo.argosy.data.repository.SaveSyncApiClient
import com.nendo.argosy.data.sync.SaveArchiver
import com.nendo.argosy.data.sync.SaveVersionKeys
import com.nendo.argosy.data.sync.fixtures.FakeSaveVersionDao
import com.nendo.argosy.data.sync.fixtures.collect
import com.nendo.argosy.data.sync.fixtures.collectHashes
import com.nendo.argosy.data.sync.fixtures.collectHeld
import com.nendo.argosy.data.sync.fixtures.mainVersionFiles
import com.nendo.argosy.data.sync.fixtures.registerChannel
import com.nendo.argosy.data.sync.fixtures.sigilHashes
import com.nendo.argosy.data.sync.fixtures.sigilUnit
import com.nendo.argosy.data.sync.platform.SigilSaveHandler
import com.squareup.moshi.Moshi
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import okhttp3.MultipartBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import retrofit2.Response
import java.io.File
import java.io.IOException

class HeldSnapshotPushTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val api = mockk<RomMApi>()
    private val apiClient = mockk<SaveSyncApiClient>()
    private val gameDao = mockk<GameDao>()
    private val channelDao = mockk<SnapshotChannelDao>(relaxed = true)
    private val sigil = mockk<SigilSaveHandler> {
        coEvery { isOnAnotherCard(any(), any()) } returns false
        coEvery { rememberCard(any(), any()) } returns Unit
    }
    private val prefs = mockk<SyncPreferencesRepository>(relaxed = true)
    private val activeSaves = mockk<ActiveSaveRepository>(relaxed = true)
    private val archiver = mockk<SaveArchiver>()
    private val coreResolver = mockk<BuiltinCoreResolver>()
    private val statePaths = mockk<LibretroStatePathResolver>()
    private val moshi = Moshi.Builder().build()
    private val pushes = mutableListOf<List<MultipartBody.Part>>()
    private val stored = mutableListOf<SnapshotChannelEntity>()
    private val versions = FakeSaveVersionDao()
    private val saveCacheDao = mockk<SaveCacheDao>(relaxed = true)
    private lateinit var states: File
    private lateinit var store: HeldSnapshotStore
    private lateinit var engine: SnapshotSyncEngine

    private val game = GameEntity(
        id = GAME, title = "Zelda", sortTitle = "zelda", platformId = 1L, platformSlug = "snes", rommId = ROMM, igdbId = null,
        localPath = "/roms/snes/Zelda (USA).sfc", source = GameSource.ROMM_SYNCED
    )
    private val local = sigilUnit(byteArrayOf(1, 2, 3), "Zelda.srm", "content-a", "identity-a")

    @Before
    fun setUp() {
        states = temp.newFolder("states")
        val context = mockk<Context>(relaxed = true)
        every { context.filesDir } returns temp.newFolder("files")
        every { context.cacheDir } returns temp.newFolder("cache")
        store = HeldSnapshotStore(context)
        every { apiClient.getCapabilities() } returns RomMCapabilities.from("5.5.0", snapshotsEnabled = true)
        every { apiClient.getApi() } returns api
        every { apiClient.getDeviceId() } returns "device"
        coEvery { gameDao.getById(GAME) } returns game
        coEvery { prefs.getRommUserId() } returns OWNER
        coEvery { prefs.tooLargeSaveHash(SaveVersionKeys.mainOf(GAME)) } returns null
        coEvery { sigil.collect(GAME, EMULATOR, any()) } returns local
        coEvery { sigil.collectHashes(GAME, EMULATOR, any()) } returns sigilHashes(local)
        coEvery { coreResolver.resolveCoreId(any(), any(), any()) } returns "snes9x"
        coEvery { statePaths.liveStateBaseDir(GAME) } returns states
        every { archiver.calculateContentHash(any()) } answers { "md5-of-" + firstArg<File>().readBytes().size }
        val rom = mockk<RomMRom>()
        every { rom.files } returns listOf(RomMRomFile(FILE, ROMM, "Zelda (USA).sfc", "p", 1L, "p/Zelda (USA).sfc"))
        coEvery { api.getRom(ROMM) } returns Response.success(rom)
        coEvery { channelDao.upsert(capture(stored)) } returns Unit
        coEvery { api.pushSnapshot(any(), capture(pushes)) } answers { Response.success(201, json(snapshot(50, "content-a"))) }
        val stamper = mockk<SnapshotEmulatorStamper>()
        coEvery { stamper.stampFor(any(), any()) } returns SnapshotEmulatorStamp("libretro", null, "snes9x", null)
        val screenshots = mockk<com.nendo.argosy.hardware.SaveScreenshotCapture>(relaxed = true)
        every { screenshots.recentFor(any(), any()) } returns null
        engine = SnapshotSyncEngine(
            context = context,
            gameDao = gameDao,
            channelDao = channelDao,
            saveCacheDao = saveCacheDao,
            saveSyncDao = mockk(relaxed = true),
            sigilSaveHandler = sigil,
            saveCacheManager = dagger.Lazy { mockk(relaxed = true) },
            saveDownloader = dagger.Lazy { mockk() },
            apiClient = dagger.Lazy { apiClient },
            saveArchiver = archiver,
            syncPreferencesRepository = prefs,
            pusher = SnapshotPusher(moshi),
            fileResolver = SnapshotFileResolver(
                mockk { coEvery { getFilesForGame(any()) } returns emptyList() }, SaveVersionKeys(versions, mockk())
            ),
            saveScreenshots = screenshots,
            snapshotStates = SnapshotStates(
                coreResolver, statePaths, archiver,
                mockk { coEvery { recordOf(any(), any()) } returns null },
                mockk { coEvery { notProvenOwn(any(), any(), any(), any(), any()) } returns emptySet() }
            ) { mockk() },
            emulatorStamper = stamper,
            activeSaveRepository = activeSaves,
            notificationManager = mockk(relaxed = true),
            noticeCopy = mockk(relaxed = true),
            versionFiles = mainVersionFiles(gameDao),
            deviceSaves = mockk()
        )
    }

    @Test
    fun `an auto state that changed alone reaches the server after the game is deleted`() = runBlocking {
        deviceHolds(41, "content-a")
        serverHas(snapshot(41, "content-a", "auto" to "days-ago"))
        val held = deleteWith("auto" to 7)

        assertNull("the save is already synced", held.save)
        assertTrue(engine.pushHeld(held))

        val manifest = manifestOf(pushes.single())
        assertEquals(41L, manifest.getLong("expected_current_id"))
        assertEquals(41L, manifest.getLong("parent_snapshot_id"))
        assertEquals("md5-of-7", manifest.getJSONObject("states").getJSONObject("snes9x").getString("auto"))
        assertFalse(manifest.has("save"))
    }

    @Test
    fun `pushing a held snapshot of another file leaves the game's main file as it is`() = runBlocking {
        versions.localPath = "/roms/snes/Zelda (France).sfc"
        versions.mainFile = 98L
        deviceHolds(41, "older")
        serverHas(snapshot(41, "older"))

        assertTrue(engine.pushHeld(deleteWith("1" to 7)))

        assertEquals(98L, versions.mainFile)
        assertTrue(versions.filled.isEmpty())
    }

    @Test
    fun `a changed save goes up with its states`() = runBlocking {
        deviceHolds(41, "older")
        serverHas(snapshot(41, "older"))

        assertTrue(engine.pushHeld(deleteWith("1" to 7)))

        val manifest = manifestOf(pushes.single())
        assertEquals("content-a", manifest.getJSONObject("save").getString("hash"))
        assertEquals("md5-of-7", manifest.getJSONObject("states").getJSONObject("snes9x").getString("1"))
    }

    @Test
    fun `progress the server already has is not sent again`() = runBlocking {
        deviceHolds(41, "content-a")
        serverHas(snapshot(41, "content-a", "auto" to "md5-of-7"))

        assertTrue(engine.pushHeld(deleteWith("auto" to 7)))

        assertTrue(pushes.isEmpty())
    }

    @Test
    fun `progress goes into its own channel when another device moved on`() = runBlocking {
        deviceHolds(41, "older")
        serverHas(snapshot(43, "elsewhere"))
        coEvery { api.getSnapshot(41, any(), any()) } returns Response.success(snapshot(41, "older"))

        assertTrue(engine.pushHeld(deleteWith("auto" to 7)))

        val manifest = manifestOf(pushes.single())
        assertTrue(manifest.isNull("expected_current_id"))
        assertEquals(41L, manifest.getLong("parent_snapshot_id"))
        assertTrue(manifest.getString("label") != "default")
        assertTrue("the channel in use is left alone", stored.none { it.label == "default" })
        coVerify { activeSaves.registerChannel(GAME, manifest.getString("label")) }
        coVerify(exactly = 0) { activeSaves.activateChannel(any(), any()) }
    }

    @Test
    fun `states sent into their own channel leave an unsent save waiting for its upload`() = runBlocking {
        deviceHolds(41, "content-a")
        serverHas(snapshot(43, "elsewhere"))
        coEvery { api.getSnapshot(41, any(), any()) } returns Response.success(snapshot(41, "content-a"))
        val held = deleteWith("auto" to 7)
        assertNull(held.save)

        assertTrue(engine.pushHeld(held))

        assertTrue(manifestOf(pushes.single()).getString("label") != "default")
        coVerify(exactly = 0) { saveCacheDao.clearDirtyFlagForNoChannel(any(), any(), any()) }
        coVerify(exactly = 0) { saveCacheDao.clearDirtyFlagForChannel(any(), any(), any(), any(), any()) }
        coVerify(exactly = 0) { saveCacheDao.markSynced(any(), any()) }
    }

    @Test
    fun `a held save sent into its own channel no longer waits for its upload`() = runBlocking {
        deviceHolds(41, "older")
        serverHas(snapshot(43, "elsewhere"))
        coEvery { api.getSnapshot(41, any(), any()) } returns Response.success(snapshot(41, "older"))

        assertTrue(engine.pushHeld(deleteWith("auto" to 7)))

        coVerify { saveCacheDao.clearDirtyFlagForNoChannel(GAME, any(), OWNER) }
    }

    @Test
    fun `progress goes into its own channel when this device took another snapshot since`() = runBlocking {
        deviceHolds(41, "older")
        val held = deleteWith("auto" to 7)
        deviceHolds(43, "elsewhere")
        serverHas(snapshot(43, "elsewhere"))
        coEvery { api.getSnapshot(41, any(), any()) } returns Response.success(snapshot(41, "older"))

        assertTrue(engine.pushHeld(held))

        assertTrue(manifestOf(pushes.single()).getString("label") != "default")
    }

    @Test
    fun `states join a save that went up without them`() = runBlocking {
        deviceHolds(41, "older")
        val held = deleteWith("auto" to 7)
        deviceHolds(42, "content-a")
        serverHas(snapshot(42, "content-a", "auto" to "days-ago"))
        coEvery { api.getSnapshot(41, any(), any()) } returns Response.success(snapshot(41, "older", "auto" to "days-ago"))

        assertTrue(engine.pushHeld(held))

        assertEquals(42L, manifestOf(pushes.single()).getLong("expected_current_id"))
    }

    @Test
    fun `a failed upload or another account keeps the snapshot`() = runBlocking {
        deviceHolds(41, "older")
        serverHas(snapshot(41, "older"))
        val held = deleteWith("auto" to 7)
        coEvery { api.pushSnapshot(any(), any()) } throws IOException("offline")
        assertFalse(engine.pushHeld(held))

        coEvery { prefs.getRommUserId() } returns OWNER + 1
        assertFalse(engine.pushHeld(held))
    }

    @Test
    fun `a synced game with no states holds nothing`(): Unit = runBlocking {
        deviceHolds(41, "content-a")

        assertNull(engine.collectHeld(game, EMULATOR, null, isHardcore = false))
    }

    @Test
    fun `offline the main file's record answers, and none of several does while the main file is not known`() = runBlocking {
        coEvery { channelDao.getForEveryFile(OWNER, GAME, "default") } returns
            listOf(channelRow(FILE + 1, 44, "theirs"), channelRow(FILE, 41, "older"))

        val known = engine.collectHeld(game.copy(mainRomFileId = FILE), EMULATOR, null, isHardcore = false)
        val unknown = engine.collectHeld(game, EMULATOR, null, isHardcore = false)

        assertEquals(41L, known!!.parentSnapshotId)
        assertNull(unknown!!.parentSnapshotId)
    }

    private suspend fun deleteWith(vararg live: Pair<String, Int>): HeldSnapshot {
        live.forEach { (slot, size) ->
            File(states, "Zelda (USA).state${if (slot == "auto") ".auto" else slot}").writeBytes(ByteArray(size))
        }
        assertTrue(store.keep(engine.collectHeld(game, EMULATOR, null, isHardcore = false)!!))
        states.listFiles()!!.forEach { it.delete() }
        coEvery { gameDao.getById(GAME) } returns game.copy(localPath = null)
        return store.heldOf(OWNER, GAME).single()
    }

    private fun deviceHolds(id: Long, save: String) {
        val row = channelRow(FILE, id, save)
        coEvery { channelDao.get(OWNER, GAME, FILE, "default") } returns row
        coEvery { channelDao.get(OWNER, GAME, FILE, neq("default")) } returns null
        coEvery { channelDao.getForEveryFile(OWNER, GAME, "default") } returns listOf(row)
    }

    private fun channelRow(file: Long, id: Long, save: String) =
        SnapshotChannelEntity(OWNER, GAME, "default", CHANNEL, file, id, "d", save, save, 0)

    private fun serverHas(current: RomMSnapshot) {
        coEvery { api.listChannels(listOf(FILE)) } returns Response.success(
            listOf(RomMChannel(id = CHANNEL, label = "default", currentSnapshotId = current.id, romFileId = FILE, current = current))
        )
    }

    private fun snapshot(id: Long, save: String, vararg slots: Pair<String, String>) = RomMSnapshot(
        id = id,
        digest = "sha256:$id",
        createdAt = "2026-12-20T10:00:00Z",
        channel = RomMSnapshotChannel(CHANNEL, "default", romFileId = FILE),
        save = RomMSnapshotSave(id * 10, save, save),
        states = if (slots.isEmpty()) emptyMap() else mapOf(
            "snes9x" to slots.associate { (slot, hash) ->
                slot to mockk<RomMSnapshotState>(relaxed = true) { every { contentHash } returns hash }
            }
        )
    )

    private fun json(snapshot: RomMSnapshot) = moshi.adapter(RomMSnapshot::class.java).toJson(snapshot).toResponseBody()

    private fun manifestOf(parts: List<MultipartBody.Part>): JSONObject =
        JSONObject(Buffer().also { parts.first().body.writeTo(it) }.readUtf8())

    private companion object {
        const val GAME = 5L
        const val ROMM = 70L
        const val FILE = 99L
        const val OWNER = 3L
        const val EMULATOR = "argosy"
        const val CHANNEL = "0192f1c4-0000-7000-8000-000000000000"
    }
}
