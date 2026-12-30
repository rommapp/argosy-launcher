package com.nendo.argosy.data.sync.snapshot

import android.content.Context
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.SnapshotChannelDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.SaveCacheEntity
import com.nendo.argosy.data.local.entity.SnapshotChannelEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.remote.romm.RomMApi
import com.nendo.argosy.data.remote.romm.RomMCapabilities
import com.nendo.argosy.data.remote.romm.RomMRom
import com.nendo.argosy.data.remote.romm.RomMRomFile
import com.nendo.argosy.data.remote.romm.RomMChannel
import com.nendo.argosy.data.remote.romm.RomMSnapshot
import com.nendo.argosy.data.remote.romm.RomMSnapshotChannel
import com.nendo.argosy.data.remote.romm.RomMSnapshotSave
import com.nendo.argosy.data.repository.SaveCacheManager
import com.nendo.argosy.data.repository.SaveSyncApiClient
import com.nendo.argosy.data.sync.fixtures.activateCache
import com.nendo.argosy.data.sync.fixtures.branch
import com.nendo.argosy.data.sync.fixtures.calculateLocalSaveHash
import com.nendo.argosy.data.sync.fixtures.collect
import com.nendo.argosy.data.sync.fixtures.collectHashes
import com.nendo.argosy.data.sync.fixtures.downloadSave
import com.nendo.argosy.data.sync.fixtures.isUnchangedServerPlacement
import com.nendo.argosy.data.sync.fixtures.keepLocal
import com.nendo.argosy.data.sync.fixtures.keepServer
import com.nendo.argosy.data.sync.fixtures.pushCached
import com.nendo.argosy.data.sync.fixtures.restoreLocally
import com.nendo.argosy.data.sync.fixtures.revert
import com.nendo.argosy.data.sync.fixtures.route
import com.nendo.argosy.data.sync.fixtures.sigilHashes
import com.nendo.argosy.data.sync.fixtures.sigilUnit
import com.nendo.argosy.data.sync.fixtures.sync
import com.nendo.argosy.data.sync.fixtures.syncStates
import com.nendo.argosy.data.sync.platform.SigilCollect
import com.nendo.argosy.data.sync.platform.SigilRoute
import com.nendo.argosy.data.sync.platform.SigilSaveHandler
import com.squareup.moshi.Moshi
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.runBlocking
import okhttp3.MultipartBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Response

class SnapshotSyncEngineTest {

    private val api = mockk<RomMApi>()
    private val apiClient = mockk<SaveSyncApiClient>()
    private val gameDao = mockk<GameDao>()
    private val gameFileDao = mockk<com.nendo.argosy.data.local.dao.GameFileDao> {
        coEvery { getFilesForGame(any()) } returns emptyList()
        coEvery { getByRommFileId(any()) } returns null
    }
    private val channelDao = mockk<SnapshotChannelDao>(relaxed = true)
    private val sigil = mockk<SigilSaveHandler> {
        coEvery { isOnAnotherCard(any(), any()) } returns false
        coEvery { rememberCard(any(), any()) } returns Unit
    }
    private val prefs = mockk<SyncPreferencesRepository>()
    private val moshi = Moshi.Builder().build()
    private val snapshotJson = moshi.adapter(RomMSnapshot::class.java)

    private val game = GameEntity(
        id = GAME_ID,
        title = "Lunar",
        sortTitle = "lunar",
        platformId = 1L,
        platformSlug = "scd",
        rommId = ROMM_ID,
        igdbId = null,
        localPath = "/roms/scd/Lunar (USA).cue",
        source = GameSource.ROMM_SYNCED
    )
    private val local = sigilUnit(byteArrayOf(1, 2, 3), "backup.ram", "content-a", "identity-a")
    private val stored = slot<SnapshotChannelEntity>()
    private val activeSaves = mockk<com.nendo.argosy.data.repository.ActiveSaveRepository>(relaxed = true)
    private val notifications = mockk<com.nendo.argosy.core.notification.NotificationManager>(relaxed = true)
    private val noticeCopy = object : SnapshotNoticeCopy {
        override val saveTooLargeTitle = TOO_LARGE_TITLE
        override val saveTooLargeSubtitle = TOO_LARGE_SUBTITLE
    }
    private var tooLargeHash: String? = null

    private lateinit var engine: SnapshotSyncEngine

    @Before
    fun setUp() {
        every { apiClient.getCapabilities() } returns RomMCapabilities.from("5.5.0", snapshotsEnabled = true)
        every { apiClient.getApi() } returns api
        every { apiClient.getDeviceId() } returns DEVICE
        coEvery { apiClient.resolveCoreForGame(any(), any()) } returns null
        coEvery { apiClient.discoverSavePath(any(), any(), any(), any()) } returns null
        coEvery { gameDao.getById(GAME_ID) } returns game
        coEvery { prefs.getRommUserId() } returns 3L
        coEvery { sigil.route(GAME_ID, EMULATOR) } returns SigilRoute("genesis_plus_gx", "/saves", null, null)
        coEvery { sigil.collect(GAME_ID, EMULATOR, any()) } returns local
        coEvery { sigil.collectHashes(GAME_ID, EMULATOR, any()) } returns sigilHashes(local)
        val rom = mockk<RomMRom>()
        every { rom.files } returns listOf(
            RomMRomFile(FILE_ID, ROMM_ID, "Lunar (USA).cue", "p", 1L, "p/Lunar (USA).cue"),
            RomMRomFile(FILE_ID + 1, ROMM_ID, "Lunar (USA) (Track 1).bin", "p", 1L, "p/t1")
        )
        coEvery { api.getRom(ROMM_ID) } returns Response.success(rom)
        coEvery { channelDao.upsert(capture(stored)) } returns Unit
        every { context.cacheDir } returns tempDir.root
        every { archiver.hasHardcoreTrailer(any()) } returns false
        every { archiver.readBytesWithoutTrailer(any()) } returns null
        every { archiver.calculateContentHash(any()) } answers { "md5-of-" + firstArg<java.io.File>().readBytes().size }
        engine = SnapshotSyncEngine(
            context = context,
            gameDao = gameDao,
            channelDao = channelDao,
            saveCacheDao = saveCacheDao,
            saveSyncDao = saveSyncDao,
            sigilSaveHandler = sigil,
            saveCacheManager = dagger.Lazy { cacheManager },
            saveDownloader = dagger.Lazy { downloader },
            apiClient = dagger.Lazy { apiClient },
            saveArchiver = archiver,
            syncPreferencesRepository = prefs,
            pusher = SnapshotPusher(moshi),
            fileResolver = SnapshotFileResolver(gameFileDao, mockk(relaxed = true)),
            saveScreenshots = screenshots,
            snapshotStates = SnapshotStates(
                coreResolver, statePaths, archiver, tracker,
                com.nendo.argosy.data.sync.LiveStateOwners(gameDao, tracker) { stateCache }
            ) { stateCache },
            emulatorStamper = stamper,
            activeSaveRepository = activeSaves,
            notificationManager = notifications,
            noticeCopy = noticeCopy,
            versionFiles = com.nendo.argosy.data.sync.VersionFileResolver(
                gameDao, gameFileDao,
                mockk { coEvery { of(any(), any()) } returns com.nendo.argosy.data.emulator.VersionFileIds.NONE }
            ),
            deviceSaves = DeviceSaves(
                sigil, { cacheManager }, { apiClient }, saveSyncDao, activeSaves, mockk(relaxed = true), prefs
            )
        )
        coEvery { apiClient.isSigilRoutedFor(any(), any(), any(), any()) } returns false
        coEvery { cacheManager.keepBeforeOverwrite(any(), any(), any()) } returns SaveCacheManager.CacheResult.Absent
        coEvery { activeSaves.pointOf(any()) } returns com.nendo.argosy.data.repository.ActiveSaveRepository.Point("before", 11L)
        coEvery { gameDao.getAllRomPathOwners() } returns emptyList()
        coEvery { tracker.recordOf(any(), any()) } returns null
        every { stateCache.copyLiveStateAside(any(), any()) } returns true
        coEvery { prefs.tooLargeSaveHash(MAIN) } returns null
        coEvery { prefs.setTooLargeSaveHash(MAIN, any()) } returns Unit
        coEvery { prefs.tooLargeSaveHash(MAIN_FILE_VERSION) } answers { tooLargeHash }
        coEvery { prefs.setTooLargeSaveHash(MAIN_FILE_VERSION, any()) } answers { tooLargeHash = secondArg() }
        coEvery { stamper.stampFor(any(), any()) } returns SnapshotEmulatorStamp("libretro", null, "genesis_plus_gx", "2026-09-30")
        coEvery { coreResolver.resolveCoreId(any(), any(), any()) } returns null
        every { screenshots.recentFor(any(), any()) } returns null
        every { screenshots.keepForSnapshot(any(), any()) } returns true
    }

    @get:org.junit.Rule
    val tempDir = org.junit.rules.TemporaryFolder()
    private val context = mockk<Context>(relaxed = true)
    private val archiver = mockk<com.nendo.argosy.data.sync.SaveArchiver>()
    private val cacheManager = mockk<com.nendo.argosy.data.repository.SaveCacheManager>(relaxed = true)
    private val downloader = mockk<com.nendo.argosy.data.repository.SaveDownloader>()
    private val screenshots = mockk<com.nendo.argosy.hardware.SaveScreenshotCapture>()
    private val coreResolver = mockk<com.nendo.argosy.data.emulator.BuiltinCoreResolver>()
    private val statePaths = mockk<com.nendo.argosy.data.emulator.LibretroStatePathResolver>()
    private val stamper = mockk<SnapshotEmulatorStamper>()
    private val tracker = mockk<com.nendo.argosy.data.sync.StateOwnershipTracker>(relaxed = true)
    private val stateCache = mockk<com.nendo.argosy.data.repository.StateCacheManager>(relaxed = true)

    @Test
    fun `a push reports the emulator, core and core build that wrote the save`() = runBlocking {
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns null
        coEvery { api.listChannels(listOf(FILE_ID)) } returns Response.success(emptyList())
        val parts = slot<List<MultipartBody.Part>>()
        coEvery { api.pushSnapshot(DEVICE, capture(parts)) } returns
            Response.success(201, snapshotJson.toJson(snapshot(41, "content-a")).toResponseBody())

        engine.sync(GAME_ID, EMULATOR, null)

        val manifest = manifestOf(parts.captured)
        assertEquals("libretro", manifest.getString("emulator"))
        assertEquals("genesis_plus_gx", manifest.getString("core"))
        assertEquals("2026-09-30", manifest.getString("core_version"))
        assertTrue(!manifest.has("emulator_version"))
    }
    private val saveCacheDao = mockk<com.nendo.argosy.data.local.dao.SaveCacheDao>(relaxed = true)
    private val saveSyncDao = mockk<com.nendo.argosy.data.local.dao.SaveSyncDao>(relaxed = true)

    @Test
    fun `a built-in push carries the auto state and its screenshot in the bank`() = runBlocking {
        val dir = tempDir.newFolder("states")
        val auto = java.io.File(dir, "Lunar (USA).state.auto").apply { writeBytes(ByteArray(64)) }
        val autoShot = java.io.File(dir, "Lunar (USA).state.auto.png").apply { writeBytes(byteArrayOf(7)) }
        coEvery { coreResolver.resolveCoreId(GAME_ID, any(), any()) } returns "genesis_plus_gx"
        coEvery { statePaths.liveStateBaseDir(GAME_ID) } returns dir
        every { statePaths.liveStateFile(dir, "Lunar (USA)", -1) } returns auto
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns null
        coEvery { api.listChannels(listOf(FILE_ID)) } returns Response.success(emptyList())
        val parts = slot<List<MultipartBody.Part>>()
        coEvery { api.pushSnapshot(DEVICE, capture(parts)) } returns
            Response.success(201, snapshotJson.toJson(snapshot(41, "content-a")).toResponseBody())

        engine.sync(GAME_ID, EMULATOR, null)

        val names = parts.captured.map { it.headers?.get("Content-Disposition")?.substringAfter("name=\"")?.substringBefore('"') }
        assertTrue(names.containsAll(listOf("state:genesis_plus_gx:auto", "state:genesis_plus_gx:auto:screenshot")))
        assertEquals("md5-of-64", manifestOf(parts.captured).getJSONObject("states").getJSONObject("genesis_plus_gx").getString("auto"))
        verify { screenshots.keepForSnapshot(41, autoShot) }
    }

    @Test
    fun `a hardcore push carries no states`() = runBlocking {
        coEvery { coreResolver.resolveCoreId(GAME_ID, any(), any()) } returns "genesis_plus_gx"
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns null
        coEvery { api.listChannels(listOf(FILE_ID)) } returns Response.success(emptyList())
        val parts = slot<List<MultipartBody.Part>>()
        coEvery { api.pushSnapshot(DEVICE, capture(parts)) } returns
            Response.success(201, snapshotJson.toJson(snapshot(41, "content-a")).toResponseBody())

        engine.sync(GAME_ID, EMULATOR, null, isHardcore = true)

        assertTrue(!manifestOf(parts.captured).has("states"))
    }

    @Test
    fun `the screen captured at the save travels with the push and is dropped once it landed`() = runBlocking {
        val shot = tempDir.newFile("5.jpg").apply { writeBytes(byteArrayOf(1, 2)) }
        every { screenshots.recentFor(MAIN, any()) } returns shot
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns null
        coEvery { api.listChannels(listOf(FILE_ID)) } returns Response.success(emptyList())
        val parts = slot<List<MultipartBody.Part>>()
        coEvery { api.pushSnapshot(DEVICE, capture(parts)) } returns
            Response.success(201, snapshotJson.toJson(snapshot(41, "content-a")).toResponseBody())

        engine.sync(GAME_ID, EMULATOR, null)

        val names = parts.captured.map { it.headers?.get("Content-Disposition")?.substringAfter("name=\"")?.substringBefore('"') }
        assertEquals(listOf("manifest", "save", "save_screenshot"), names)
        verify { screenshots.keepForSnapshot(41, shot) }
        assertTrue(!shot.exists())
    }

    private fun snapshot(id: Long, save: String?) = RomMSnapshot(
        id = id,
        digest = "sha256:$id",
        createdAt = "2026-10-05T10:00:00Z",
        channel = RomMSnapshotChannel(CHANNEL, "default", romFileId = FILE_ID),
        save = save?.let { RomMSnapshotSave(id * 10, it, it) }
    )

    private fun manifestOf(parts: List<MultipartBody.Part>): JSONObject {
        val buffer = Buffer()
        parts.first().body.writeTo(buffer)
        return JSONObject(buffer.readUtf8())
    }

    @Test
    fun `a first save on a file with no channel pushes a new default channel expecting null`() = runBlocking {
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns null
        coEvery { api.listChannels(listOf(FILE_ID)) } returns Response.success(emptyList())
        coEvery { api.getSavesByRom(ROMM_ID) } returns Response.success(emptyList())
        val parts = slot<List<MultipartBody.Part>>()
        coEvery { api.pushSnapshot(DEVICE, capture(parts)) } returns
            Response.success(201, snapshotJson.toJson(snapshot(41, "content-a")).toResponseBody())

        val result = engine.sync(GAME_ID, EMULATOR, null)

        assertEquals(SnapshotSyncResult.Pushed(41), result)
        val manifest = manifestOf(parts.captured)
        assertEquals(FILE_ID, manifest.getLong("rom_file_id"))
        assertEquals("default", manifest.getString("label"))
        assertTrue(manifest.isNull("expected_current_id"))
        assertEquals("content-a", manifest.getJSONObject("save").getString("hash"))
        assertEquals("neutral", manifest.getJSONObject("save").getString("format"))
        assertTrue("states carry from the parent", !manifest.has("states"))
        assertEquals(41L, stored.captured.heldSnapshotId)
        assertEquals("identity-a", stored.captured.heldSaveIdentityHash)
        assertEquals(manifest.getString("channel_id"), stored.captured.channelId)
    }

    private fun channelsOf(snapshots: List<RomMSnapshot>): Response<List<RomMChannel>> =
        Response.success(snapshots.map { snap ->
            RomMChannel(id = snap.channel!!.id, label = snap.channel!!.label, currentSnapshotId = snap.id, romFileId = FILE_ID, current = snap)
        })

    @Test
    fun `a save still as another client's server save placed it is not pushed into an empty channel`(): Unit = runBlocking {
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns null
        coEvery { api.listChannels(listOf(FILE_ID)) } returns Response.success(emptyList())
        coEvery { apiClient.discoverSavePath(any(), any(), any(), any()) } returns "/saves/Crystal.srm"
        coEvery { cacheManager.isUnchangedServerPlacement(GAME_ID, EMULATOR, null, "/saves/Crystal.srm") } returns true

        assertEquals(SnapshotSyncResult.UpToDate, engine.sync(GAME_ID, EMULATOR, null))
        coVerify(exactly = 0) { api.pushSnapshot(any(), any()) }
    }

    @Test
    fun `a main version RomM no longer lists sends, places and settles nothing`() = runBlocking {
        val rom = mockk<RomMRom>()
        every { rom.fileName } returns "Lunar"
        every { rom.files } returns listOf(
            RomMRomFile(FILE_ID, ROMM_ID, "Lunar (France).chd", "p", 1L, "p/Lunar (France).chd"),
            RomMRomFile(FILE_ID + 1, ROMM_ID, "Lunar (Japan).chd", "p", 1L, "p/Lunar (Japan).chd")
        )
        coEvery { api.getRom(ROMM_ID) } returns Response.success(rom)

        assertEquals(SnapshotSyncResult.NotMatched, engine.sync(GAME_ID, EMULATOR, null))
        assertEquals(SnapshotSyncResult.NotMatched, engine.keepLocal(GAME_ID, EMULATOR, null))
        assertEquals(SnapshotSyncResult.NotMatched, engine.keepServer(GAME_ID, EMULATOR, null))

        coVerify(exactly = 0) { api.listChannels(any()) }
        coVerify(exactly = 0) { api.pushSnapshot(any(), any()) }
        coVerify(exactly = 0) { channelDao.upsert(any()) }
        coVerify(exactly = 0) { saveCacheDao.markSynced(any(), any()) }
        coVerify(exactly = 0) { saveSyncDao.markInStep(any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun `a server that doesn't answer reads as no connection, not as an unknown file`(): Unit = runBlocking {
        coEvery { api.getRom(ROMM_ID) } throws java.io.IOException("reset")

        assertEquals(SnapshotSyncResult.NoConnection, engine.sync(GAME_ID, EMULATOR, null))
    }

    @Test
    fun `no local save, nothing held and an empty channel reads as empty, not up to date`() = runBlocking {
        coEvery { sigil.collect(GAME_ID, EMULATOR, any()) } returns SigilCollect.Absent
        coEvery { sigil.collectHashes(GAME_ID, EMULATOR, any()) } returns SigilCollect.Absent
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns null
        coEvery { api.listChannels(listOf(FILE_ID)) } returns Response.success(emptyList())

        assertEquals(SnapshotSyncResult.Empty, engine.sync(GAME_ID, EMULATOR, null))
    }

    @Test
    fun `a first push joins the file's empty default channel instead of creating one`() = runBlocking {
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns null
        coEvery { api.listChannels(listOf(FILE_ID)) } returns Response.success(listOf(
            RomMChannel(id = "migrated", label = "default", romFileId = FILE_ID),
            RomMChannel(id = "speedrun", label = "Speedrun", romFileId = FILE_ID),
            RomMChannel(id = "someone-else", label = "default", isOwn = false, isPublic = true, romFileId = FILE_ID)
        ))
        val parts = slot<List<MultipartBody.Part>>()
        coEvery { api.pushSnapshot(DEVICE, capture(parts)) } returns
            Response.success(201, snapshotJson.toJson(snapshot(41, "content-a")).toResponseBody())

        assertEquals(SnapshotSyncResult.Pushed(41), engine.sync(GAME_ID, EMULATOR, null))
        val manifest = manifestOf(parts.captured)
        assertEquals("migrated", manifest.getString("channel_id"))
        assertTrue("an existing channel takes no label", !manifest.has("label"))
        assertTrue(manifest.isNull("expected_current_id"))
    }

    @Test
    fun `a dirty save on top of the held current pushes expecting it`() = runBlocking {
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns SnapshotChannelEntity(3L, GAME_ID, "default", CHANNEL, FILE_ID, 41, "d", "old", "old-identity", 0)
        coEvery { api.listChannels(listOf(FILE_ID)) } returns channelsOf(listOf(snapshot(41, "old")))
        val parts = slot<List<MultipartBody.Part>>()
        coEvery { api.pushSnapshot(DEVICE, capture(parts)) } returns
            Response.success(201, snapshotJson.toJson(snapshot(42, "content-a")).toResponseBody())

        assertEquals(SnapshotSyncResult.Pushed(42), engine.sync(GAME_ID, EMULATOR, null))
        val manifest = manifestOf(parts.captured)
        assertEquals(41L, manifest.getLong("expected_current_id"))
        assertEquals(CHANNEL, manifest.getString("channel_id"))
        assertTrue(!manifest.has("label"))
    }

    @Test
    fun `a save another app uploaded as its emulator wrote it is not pushed back once placed`() = runBlocking {
        val card = RomMSnapshotSave(420, "whole-card", "whole-card", format = "native")
        val theirs = snapshot(42, null).copy(save = card)
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns null
        coEvery { api.listChannels(listOf(FILE_ID)) } returns channelsOf(listOf(theirs))
        coEvery { api.getSnapshot(42, any(), any()) } returns Response.success(theirs)
        coEvery { sigil.collectHashes(GAME_ID, EMULATOR, any()) } returnsMany
            listOf(com.nendo.argosy.data.sync.platform.SigilCollect.Absent, sigilHashes(local))
        coEvery {
            downloader.downloadSave(GAME_ID, EMULATOR, null, false, 420L, true)
        } returns com.nendo.argosy.data.repository.SaveSyncResult.Success()

        assertEquals(SnapshotSyncResult.Applied(42), engine.sync(GAME_ID, EMULATOR, null))
        assertEquals("whole-card", stored.captured.heldSaveHash)
        assertEquals("identity-a", stored.captured.heldSaveIdentityHash)

        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns stored.captured
        assertEquals(SnapshotSyncResult.UpToDate, engine.sync(GAME_ID, EMULATOR, null))
        coVerify(exactly = 0) { api.pushSnapshot(any(), any()) }
    }

    @Test
    fun `a save placed before its own identity was recorded is recognised through the save cache`() = runBlocking {
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns SnapshotChannelEntity(3L, GAME_ID, "default", CHANNEL, FILE_ID, 41, "d", "whole-card", "whole-card", 0)
        coEvery { api.listChannels(listOf(FILE_ID)) } returns channelsOf(listOf(snapshot(41, "whole-card")))
        coEvery { saveCacheDao.getAllByGameChannelAndHash(GAME_ID, any(), any(), any(), "whole-card") } returns
            listOf(mockk { every { identityHash } returns "identity-a" })

        assertEquals(SnapshotSyncResult.UpToDate, engine.sync(GAME_ID, EMULATOR, null))
        coVerify(exactly = 0) { api.pushSnapshot(any(), any()) }
    }

    @Test
    fun `a different save on another memory card is asked about, never pushed as progress`() = runBlocking {
        coEvery { sigil.isOnAnotherCard(any(), any()) } returns true
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns SnapshotChannelEntity(3L, GAME_ID, "default", CHANNEL, FILE_ID, 41, "d", "old", "old-identity", 0)
        coEvery { api.listChannels(listOf(FILE_ID)) } returns channelsOf(listOf(snapshot(41, "old")))

        assertTrue(engine.sync(GAME_ID, EMULATOR, null) is SnapshotSyncResult.Conflict)
        coVerify(exactly = 0) { api.pushSnapshot(any(), any()) }
    }

    @Test
    fun `another device moving the channel first comes back as a conflict`() = runBlocking {
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns SnapshotChannelEntity(3L, GAME_ID, "default", CHANNEL, FILE_ID, 41, "d", "old", "old-identity", 0)
        coEvery { api.listChannels(listOf(FILE_ID)) } returns channelsOf(listOf(snapshot(41, "old")))
        coEvery { api.pushSnapshot(DEVICE, any()) } returns
            Response.error(409, """{"current":{"id":43,"digest":"sha256:43"}}""".toResponseBody())

        val result = engine.sync(GAME_ID, EMULATOR, null) as SnapshotSyncResult.Conflict
        assertEquals(43L, result.currentId)
        coVerify(exactly = 0) { channelDao.upsert(any()) }
    }

    @Test
    fun `holding current with the same save does nothing`() = runBlocking {
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns SnapshotChannelEntity(3L, GAME_ID, "default", CHANNEL, FILE_ID, 41, "d", "content-a", "identity-a", 0)
        coEvery { api.listChannels(listOf(FILE_ID)) } returns channelsOf(listOf(snapshot(41, "content-a")))

        assertEquals(SnapshotSyncResult.UpToDate, engine.sync(GAME_ID, EMULATOR, null))
        coVerify(exactly = 0) { api.pushSnapshot(any(), any()) }
        coVerify(exactly = 0) { sigil.collect(any(), any(), any()) }
    }

    @Test
    fun `a unit collected to a file is sent from it and deleted once the push is done`() = runBlocking {
        val unitFile = tempDir.newFile("unit_1").apply { writeBytes(ByteArray(4096) { 3 }) }
        coEvery { sigil.collect(GAME_ID, EMULATOR, any()) } returns SigilCollect.Found(
            com.nendo.argosy.data.sync.SaveBytes.Temporary(unitFile), 4096L, "backup.ram", "content-a", "identity-a"
        )
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns SnapshotChannelEntity(3L, GAME_ID, "default", CHANNEL, FILE_ID, 41, "d", "old", "old-identity", 0)
        coEvery { api.listChannels(listOf(FILE_ID)) } returns channelsOf(listOf(snapshot(41, "old")))
        var sentBytes = -1L
        coEvery { api.pushSnapshot(DEVICE, any()) } answers {
            val savePart = secondArg<List<MultipartBody.Part>>()
                .single { it.headers?.get("Content-Disposition")?.contains("name=\"save\"") == true }
            sentBytes = okio.Buffer().also { savePart.body.writeTo(it) }.size
            Response.success(201, snapshotJson.toJson(snapshot(42, "content-a")).toResponseBody())
        }

        assertEquals(SnapshotSyncResult.Pushed(42), engine.sync(GAME_ID, EMULATOR, null))

        assertEquals(4096L, sentBytes)
        assertFalse(unitFile.exists())
    }

    private val tooLargeBody = "<html><head><title>413 Payload Too Large</title></head></html>"

    @Test
    fun `a save the server refuses as too large is not sent again until it changes, and the user is told once`() = runBlocking {
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns SnapshotChannelEntity(3L, GAME_ID, "default", CHANNEL, FILE_ID, 41, "d", "old", "old-identity", 0)
        coEvery { api.listChannels(listOf(FILE_ID)) } returns channelsOf(listOf(snapshot(41, "old")))
        coEvery { api.pushSnapshot(DEVICE, any()) } returns Response.error(413, tooLargeBody.toResponseBody())

        val first = engine.sync(GAME_ID, EMULATOR, null) as SnapshotSyncResult.Failed
        val second = engine.sync(GAME_ID, EMULATOR, null) as SnapshotSyncResult.Failed

        assertEquals(SnapshotFailure.TOO_LARGE, first.failure)
        assertEquals(SnapshotFailure.TOO_LARGE, second.failure)
        assertEquals("content-a", tooLargeHash)
        coVerify(exactly = 1) { api.pushSnapshot(DEVICE, any()) }
        coVerify(exactly = 1) { sigil.collect(GAME_ID, EMULATOR, any()) }
        io.mockk.verify(exactly = 1) {
            notifications.show(
                com.nendo.argosy.core.notification.NotificationText.Res(TOO_LARGE_TITLE, listOf("Lunar")),
                com.nendo.argosy.core.notification.NotificationText.Res(TOO_LARGE_SUBTITLE),
                any(), any(), any(), any(), "save-too-large-$GAME_ID", any(), any(), any()
            )
        }
    }

    @Test
    fun `a changed save is sent after an earlier one was refused as too large, and lands`() = runBlocking {
        tooLargeHash = "an-older-save"
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns SnapshotChannelEntity(3L, GAME_ID, "default", CHANNEL, FILE_ID, 41, "d", "old", "old-identity", 0)
        coEvery { api.listChannels(listOf(FILE_ID)) } returns channelsOf(listOf(snapshot(41, "old")))
        coEvery { api.pushSnapshot(DEVICE, any()) } returns
            Response.success(201, snapshotJson.toJson(snapshot(42, "content-a")).toResponseBody())

        assertEquals(SnapshotSyncResult.Pushed(42), engine.sync(GAME_ID, EMULATOR, null))
        assertEquals(null, tooLargeHash)
    }

    @Test
    fun `a hardcore current refuses a softcore push until approved`() = runBlocking {
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns SnapshotChannelEntity(3L, GAME_ID, "default", CHANNEL, FILE_ID, 41, "d", "old", "old-identity", 0)
        coEvery { api.listChannels(listOf(FILE_ID)) } returns channelsOf(listOf(snapshot(41, "old")))
        coEvery { api.pushSnapshot(DEVICE, any()) } returns
            Response.error(409, """{"hardcore_downgrade":true}""".toResponseBody())

        assertEquals(SnapshotSyncResult.HardcoreDowngrade(41), engine.sync(GAME_ID, EMULATOR, null))
    }

    @Test
    fun `an offline chain pushes each cached save on top of the one before`(): Unit = runBlocking {
        val heldAfterFirst = SnapshotChannelEntity(3L, GAME_ID, "default", CHANNEL, FILE_ID, 44, "d", "c1", "c1", 0)
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returnsMany listOf(
            SnapshotChannelEntity(3L, GAME_ID, "default", CHANNEL, FILE_ID, 41, "d", "old", "old", 0),
            heldAfterFirst
        )
        coEvery { api.listChannels(listOf(FILE_ID)) } returnsMany listOf(
            channelsOf(listOf(snapshot(43, "theirs"))),
            channelsOf(listOf(snapshot(44, "c1")))
        )
        val pushes = mutableListOf<List<MultipartBody.Part>>()
        coEvery { api.pushSnapshot(DEVICE, capture(pushes)) } returnsMany listOf(
            Response.success(201, snapshotJson.toJson(snapshot(44, "c1")).toResponseBody()),
            Response.success(201, snapshotJson.toJson(snapshot(45, "c2")).toResponseBody())
        )
        val unit = kotlin.io.path.createTempFile(suffix = ".ram").toFile().apply { writeBytes(byteArrayOf(9)) }

        engine.pushCached(GAME_ID, EMULATOR, null, unit, onTopOfCurrent = true, cacheId = null)
        engine.pushCached(GAME_ID, EMULATOR, null, unit, onTopOfCurrent = false, cacheId = null)

        assertEquals(43L, manifestOf(pushes[0]).getLong("expected_current_id"))
        assertEquals(44L, manifestOf(pushes[1]).getLong("expected_current_id"))
        unit.delete()
    }

    private fun cachedRow(id: Long, format: String?, hash: String = "content-a", channel: String? = "autosave") = SaveCacheEntity(
        id = id,
        gameId = GAME_ID,
        emulatorId = EMULATOR,
        cachedAt = java.time.Instant.parse("2026-10-05T09:00:00Z"),
        saveSize = 3,
        cachePath = "3/$GAME_ID/20261005_090000/backup.ram",
        contentHash = hash,
        identityHash = hash,
        channelName = channel,
        needsRemoteSync = true,
        ownerUserId = 3L,
        saveFormat = format
    )

    private fun stubDirtyDefaultChannel(): MutableList<List<MultipartBody.Part>> {
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns
            SnapshotChannelEntity(3L, GAME_ID, "default", CHANNEL, FILE_ID, 41, "d", "old", "old", 0)
        coEvery { api.listChannels(listOf(FILE_ID)) } returns channelsOf(listOf(snapshot(41, "old")))
        val pushes = mutableListOf<List<MultipartBody.Part>>()
        coEvery { api.pushSnapshot(DEVICE, capture(pushes)) } returns
            Response.success(201, snapshotJson.toJson(snapshot(42, "c1")).toResponseBody())
        return pushes
    }

    @Test
    fun `a cached save pushes in the format recorded on its row, not the live route`(): Unit = runBlocking {
        val pushes = stubDirtyDefaultChannel()
        coEvery { saveCacheDao.getById(60L) } returns cachedRow(60L, SaveCacheEntity.FORMAT_NATIVE)
        val file = tempDir.newFile("Lunar.srm").apply { writeBytes(byteArrayOf(9)) }

        engine.pushCached(GAME_ID, EMULATOR, null, file, onTopOfCurrent = false, cacheId = 60L)

        assertEquals("native", manifestOf(pushes.single()).getJSONObject("save").getString("format"))
    }

    @Test
    fun `a cached Sigil unit pushes as neutral even once the route is gone`(): Unit = runBlocking {
        coEvery { sigil.route(GAME_ID, EMULATOR) } returns null
        val pushes = stubDirtyDefaultChannel()
        coEvery { saveCacheDao.getById(61L) } returns cachedRow(61L, SaveCacheEntity.FORMAT_NEUTRAL)
        val file = tempDir.newFile("backup.ram").apply { writeBytes(byteArrayOf(9)) }

        engine.pushCached(GAME_ID, EMULATOR, null, file, onTopOfCurrent = false, cacheId = 61L)

        assertEquals("neutral", manifestOf(pushes.single()).getJSONObject("save").getString("format"))
    }

    @Test
    fun `a cached row written before formats were recorded pushes as native`(): Unit = runBlocking {
        val pushes = stubDirtyDefaultChannel()
        coEvery { saveCacheDao.getById(62L) } returns cachedRow(62L, format = null)
        val file = tempDir.newFile("old.srm").apply { writeBytes(byteArrayOf(9)) }

        engine.pushCached(GAME_ID, EMULATOR, null, file, onTopOfCurrent = false, cacheId = 62L)

        assertEquals("native", manifestOf(pushes.single()).getJSONObject("save").getString("format"))
    }

    @Test
    fun `a cached save already current on the server is not pushed again`(): Unit = runBlocking {
        val pushes = stubDirtyDefaultChannel()
        coEvery { api.listChannels(listOf(FILE_ID)) } returns channelsOf(listOf(snapshot(41, "md5-of-1")))
        coEvery { saveCacheDao.getById(60L) } returns cachedRow(60L, SaveCacheEntity.FORMAT_NATIVE)
        val file = tempDir.newFile("save_precache_46.srm").apply { writeBytes(byteArrayOf(9)) }

        val result = engine.pushCached(GAME_ID, EMULATOR, null, file, onTopOfCurrent = true, cacheId = 60L)

        assertEquals(SnapshotSyncResult.UpToDate, result)
        assertTrue(pushes.isEmpty())
    }

    private fun verifyMarkedInStep(times: Int = 1, channel: String = "autosave") =
        coVerify(exactly = times) { saveSyncDao.markInStep(GAME_ID, 0L, EMULATOR, channel, 3L, any()) }

    private fun verifyMarkedPending(times: Int = 1, channel: String = "autosave") =
        coVerify(exactly = times) { saveSyncDao.markUploadPending(GAME_ID, 0L, EMULATOR, channel, 3L) }

    @Test
    fun `a pushed save leaves the game's save record in step with a sync time`(): Unit = runBlocking {
        stubDirtyDefaultChannel()

        engine.sync(GAME_ID, EMULATOR, null)

        coVerify(exactly = 1) { saveSyncDao.markInStep(GAME_ID, 0L, EMULATOR, "autosave", 3L, isNull(inverse = true)) }
        verifyMarkedPending(times = 0)
    }

    @Test
    fun `a push on a named channel marks that channel's record`(): Unit = runBlocking {
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "Speedrun") } returns null
        coEvery { api.listChannels(listOf(FILE_ID)) } returns Response.success(emptyList())
        coEvery { api.pushSnapshot(DEVICE, any()) } returns
            Response.success(201, snapshotJson.toJson(snapshot(41, "content-a")).toResponseBody())

        engine.sync(GAME_ID, EMULATOR, "Speedrun")

        verifyMarkedInStep(channel = "Speedrun")
    }

    @Test
    fun `a save the server already holds is marked in step without a push`(): Unit = runBlocking {
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns
            SnapshotChannelEntity(3L, GAME_ID, "default", CHANNEL, FILE_ID, 41, "d", "content-a", "identity-a", 0)
        coEvery { api.listChannels(listOf(FILE_ID)) } returns channelsOf(listOf(snapshot(41, "content-a")))

        engine.sync(GAME_ID, EMULATOR, null)

        verifyMarkedInStep()
        verifyMarkedPending(times = 0)
    }

    @Test
    fun `adopting the server's identical save marks the record in step`(): Unit = runBlocking {
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns null
        coEvery { api.listChannels(listOf(FILE_ID)) } returns channelsOf(listOf(snapshot(41, "content-a")))
        coEvery { api.getSnapshot(41, DEVICE, hold = true) } returns Response.success(snapshot(41, "content-a"))

        assertEquals(SnapshotSyncResult.Applied(41), engine.sync(GAME_ID, EMULATOR, null))

        verifyMarkedInStep()
    }

    @Test
    fun `a push the server refuses or drops leaves the record waiting to upload`(): Unit = runBlocking {
        stubDirtyDefaultChannel()
        coEvery { api.pushSnapshot(DEVICE, any()) } returns
            Response.error(409, """{"current":{"id":43,"digest":"sha256:43"}}""".toResponseBody())
        engine.sync(GAME_ID, EMULATOR, null)
        coEvery { api.pushSnapshot(DEVICE, any()) } throws java.io.IOException("dropped")
        assertTrue(engine.sync(GAME_ID, EMULATOR, null) is SnapshotSyncResult.Failed)

        verifyMarkedInStep(times = 0)
        verifyMarkedPending(times = 2)
    }

    @Test
    fun `a conflict found before any push leaves the record waiting to upload`(): Unit = runBlocking {
        stubDirtyDefaultChannel()
        coEvery { api.listChannels(listOf(FILE_ID)) } returns channelsOf(listOf(snapshot(43, "theirs")))

        assertTrue(engine.sync(GAME_ID, EMULATOR, null) is SnapshotSyncResult.Conflict)

        verifyMarkedInStep(times = 0)
        verifyMarkedPending()
    }

    @Test
    fun `a game with no save on disk keeps its record as it is`(): Unit = runBlocking {
        coEvery { sigil.collect(GAME_ID, EMULATOR, any()) } returns SigilCollect.Absent
        coEvery { sigil.collectHashes(GAME_ID, EMULATOR, any()) } returns SigilCollect.Absent
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns null
        coEvery { api.listChannels(listOf(FILE_ID)) } returns Response.success(emptyList())

        engine.sync(GAME_ID, EMULATOR, null)

        verifyMarkedInStep(times = 0)
        verifyMarkedPending(times = 0)
    }

    @Test
    fun `the newest cached save landing marks the record in step and keeps its sync time`(): Unit = runBlocking {
        stubDirtyDefaultChannel()
        coEvery { saveCacheDao.getById(60L) } returns cachedRow(60L, SaveCacheEntity.FORMAT_NATIVE)
        coEvery { saveCacheDao.getNewestIdInChannelForOwner(GAME_ID, 0L, 3L, null) } returns 60L
        val file = tempDir.newFile("newest.srm").apply { writeBytes(byteArrayOf(9)) }

        engine.pushCached(GAME_ID, EMULATOR, null, file, onTopOfCurrent = false, cacheId = 60L)

        coVerify(exactly = 1) { saveSyncDao.markInStep(GAME_ID, 0L, EMULATOR, "autosave", 3L, null) }
    }

    @Test
    fun `an older cached save landing does not claim the newer one was sent`(): Unit = runBlocking {
        stubDirtyDefaultChannel()
        coEvery { saveCacheDao.getById(60L) } returns cachedRow(60L, SaveCacheEntity.FORMAT_NATIVE)
        coEvery { saveCacheDao.getNewestIdInChannelForOwner(GAME_ID, 0L, 3L, null) } returns 61L
        val file = tempDir.newFile("older.srm").apply { writeBytes(byteArrayOf(9)) }

        engine.pushCached(GAME_ID, EMULATOR, null, file, onTopOfCurrent = false, cacheId = 60L)

        verifyMarkedInStep(times = 0)
        verifyMarkedPending(times = 0)
    }

    @Test
    fun `branching settles the channel it left`(): Unit = runBlocking {
        stubDirtyDefaultChannel()

        engine.branch(GAME_ID, EMULATOR, null)

        verifyMarkedInStep()
    }

    @Test
    fun `a cached save that lands marks its row synced`(): Unit = runBlocking {
        stubDirtyDefaultChannel()
        coEvery { saveCacheDao.getById(60L) } returns cachedRow(60L, SaveCacheEntity.FORMAT_NATIVE)
        val file = tempDir.newFile("landed.srm").apply { writeBytes(byteArrayOf(9)) }

        engine.pushCached(GAME_ID, EMULATOR, null, file, onTopOfCurrent = false, cacheId = 60L)

        coVerify { saveCacheDao.markSynced(60L, any()) }
    }

    @Test
    fun `a cached save the server refuses stays unsynced`(): Unit = runBlocking {
        stubDirtyDefaultChannel()
        coEvery { api.pushSnapshot(DEVICE, any()) } returns
            Response.error(409, """{"current":{"id":43,"digest":"sha256:43"}}""".toResponseBody())
        coEvery { saveCacheDao.getById(60L) } returns cachedRow(60L, SaveCacheEntity.FORMAT_NATIVE)
        val file = tempDir.newFile("refused.srm").apply { writeBytes(byteArrayOf(9)) }

        engine.pushCached(GAME_ID, EMULATOR, null, file, onTopOfCurrent = false, cacheId = 60L)

        coVerify(exactly = 0) { saveCacheDao.markSynced(any(), any()) }
    }

    @Test
    fun `a Sigil push marks the cached row holding the pushed unit synced`(): Unit = runBlocking {
        stubDirtyDefaultChannel()
        coEvery { saveCacheDao.getAllByGameChannelAndHash(GAME_ID, 0L, 3L, "autosave", "content-a") } returns
            listOf(cachedRow(40L, SaveCacheEntity.FORMAT_NEUTRAL))

        assertEquals(SnapshotSyncResult.Pushed(42), engine.keepLocal(GAME_ID, EMULATOR, null))

        coVerify { saveCacheDao.markSynced(40L, any()) }
    }

    @Test
    fun `a native push marks the row it packed synced`(): Unit = runBlocking {
        stubNativeSave(ByteArray(64))
        stubDirtyDefaultChannel()

        engine.keepLocal(GAME_ID, EMULATOR, null)

        coVerify { saveCacheDao.markSynced(7L, any()) }
    }

    @Test
    fun `a native push of the save on disk makes its row the active save`(): Unit = runBlocking {
        stubNativeSave(ByteArray(64))
        stubDirtyDefaultChannel()

        engine.keepLocal(GAME_ID, EMULATOR, null)

        coVerify { activeSaves.activateCache(GAME_ID, 7L) }
    }

    @Test
    fun `a save the server already holds marks its cached row synced`(): Unit = runBlocking {
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns
            SnapshotChannelEntity(3L, GAME_ID, "default", CHANNEL, FILE_ID, 41, "d", "content-a", "identity-a", 0)
        coEvery { api.listChannels(listOf(FILE_ID)) } returns channelsOf(listOf(snapshot(41, "content-a")))
        coEvery { saveCacheDao.getAllByGameChannelAndHash(GAME_ID, 0L, 3L, "autosave", "content-a") } returns
            listOf(cachedRow(40L, SaveCacheEntity.FORMAT_NEUTRAL))

        assertEquals(SnapshotSyncResult.UpToDate, engine.sync(GAME_ID, EMULATOR, null))

        coVerify { saveCacheDao.markSynced(40L, any()) }
    }

    @Test
    fun `a cached unit's shape is read from its file`() {
        fun zip(vararg names: String): java.io.File = tempDir.newFile().apply {
            java.util.zip.ZipOutputStream(outputStream()).use { zip ->
                names.forEach { zip.putNextEntry(java.util.zip.ZipEntry(it)); zip.write(1); zip.closeEntry() }
            }
        }
        assertEquals("SINGLE", SigilSaveHandler.unitShape(tempDir.newFile().apply { writeBytes(byteArrayOf(1, 2, 3)) }))
        assertEquals("MULTI", SigilSaveHandler.unitShape(zip("backup.ram", "cart.ram")))
        assertEquals("FOLDER", SigilSaveHandler.unitShape(zip("0100A/a.bin", "0100A/b.bin")))
        assertEquals("FOLDER", SigilSaveHandler.unitShape(zip("0100A/a.bin", "device/0100A/b.bin")))
    }

    private fun stubNativeSave(bytes: ByteArray) {
        coEvery { sigil.collect(GAME_ID, EMULATOR, any()) } returns SigilCollect.NotRouted
        coEvery { sigil.collectHashes(GAME_ID, EMULATOR, any()) } returns SigilCollect.NotRouted
        coEvery { sigil.route(GAME_ID, EMULATOR) } returns null
        coEvery { apiClient.discoverSavePath(any(), any(), any(), any()) } returns "/saves/Emerald.srm"
        coEvery { apiClient.resolveCoreForGame(any<GameEntity>(), any()) } returns "mgba"
        coEvery { cacheManager.calculateLocalSaveHash("/saves/Emerald.srm", GAME_ID, EMULATOR) } returns "disk-hash"
        coEvery {
            cacheManager.cacheCurrentSave(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        } returns com.nendo.argosy.data.repository.SaveCacheManager.CacheResult.Created(1L, 7L)
        val entity = mockk<com.nendo.argosy.data.local.entity.SaveCacheEntity>()
        coEvery { cacheManager.getCacheById(7L) } returns entity
        val cached = tempDir.newFile("Emerald.srm").apply { writeBytes(bytes) }
        every { cacheManager.getCacheFile(entity) } returns cached
    }

    @Test
    fun `a save Sigil doesn't route pushes as the emulator wrote it, labelled native`() = runBlocking {
        stubNativeSave(ByteArray(131072))
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns null
        coEvery { api.listChannels(listOf(FILE_ID)) } returns Response.success(emptyList())
        coEvery { api.getSavesByRom(ROMM_ID) } returns Response.success(emptyList())
        val parts = slot<List<MultipartBody.Part>>()
        coEvery { api.pushSnapshot(DEVICE, capture(parts)) } returns
            Response.success(201, snapshotJson.toJson(snapshot(41, "md5-of-131072")).toResponseBody())

        assertEquals(SnapshotSyncResult.Pushed(41), engine.sync(GAME_ID, EMULATOR, null))
        val save = manifestOf(parts.captured).getJSONObject("save")
        assertEquals("native", save.getString("format"))
        assertEquals("SINGLE", save.getString("shape"))
        assertEquals("md5-of-131072", save.getString("hash"))
        assertEquals("Emerald.srm", parts.captured[1].headers?.get("Content-Disposition")?.substringAfter("filename=\"")?.substringBefore('"'))
    }

    @Test
    fun `a single-file game boy unit is pushed under the neutral name`() = runBlocking {
        coEvery { gameDao.getById(GAME_ID) } returns game.copy(platformSlug = "gb")
        val gbUnit = sigilUnit(byteArrayOf(1, 2, 3), "Pokemon Red.srm", "content-a", "identity-a")
        coEvery { sigil.collect(GAME_ID, EMULATOR, any()) } returns gbUnit
        coEvery { sigil.collectHashes(GAME_ID, EMULATOR, any()) } returns sigilHashes(gbUnit)
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns null
        coEvery { api.listChannels(listOf(FILE_ID)) } returns Response.success(emptyList())
        val parts = slot<List<MultipartBody.Part>>()
        coEvery { api.pushSnapshot(DEVICE, capture(parts)) } returns
            Response.success(201, snapshotJson.toJson(snapshot(41, "content-a")).toResponseBody())

        engine.sync(GAME_ID, EMULATOR, null)

        val save = manifestOf(parts.captured).getJSONObject("save")
        assertEquals("neutral", save.getString("format"))
        assertEquals("SINGLE", save.getString("shape"))
        assertEquals("save.sram", parts.captured[1].headers?.get("Content-Disposition")?.substringAfter("filename=\"")?.substringBefore('"'))
    }

    @Test
    fun `a native save with nothing to cache pushes nothing and is not a failure`() = runBlocking {
        stubNativeSave(ByteArray(64))
        coEvery {
            cacheManager.cacheCurrentSave(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        } returns com.nendo.argosy.data.repository.SaveCacheManager.CacheResult.Absent
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns null
        coEvery { api.listChannels(listOf(FILE_ID)) } returns Response.success(emptyList())

        assertEquals(SnapshotSyncResult.UpToDate, engine.keepLocal(GAME_ID, EMULATOR, null))
        coVerify(exactly = 0) { api.pushSnapshot(any(), any()) }
        coVerify(exactly = 0) { activeSaves.activateCache(any(), any()) }
    }

    @Test
    fun `a native save matching current by content is adopted, whatever the server's identity hash`() = runBlocking {
        stubNativeSave(ByteArray(8))
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns null
        val current = snapshot(41, null).copy(
            save = RomMSnapshotSave(410, contentHash = "disk-hash", identityHash = "single-entry-hash", format = "native")
        )
        coEvery { api.listChannels(listOf(FILE_ID)) } returns channelsOf(listOf(current))
        coEvery { api.getSnapshot(41, DEVICE, true) } returns Response.success(current)

        val result = engine.sync(GAME_ID, EMULATOR, null)

        assertTrue("adopted, not a conflict: $result", result !is SnapshotSyncResult.Conflict)
        assertEquals("disk-hash", stored.captured.heldSaveIdentityHash)
        coVerify(exactly = 1) { api.getSnapshot(41, DEVICE, true) }
    }

    @Test
    fun `progress on a restored older snapshot pushes over current naming it as parent`() = runBlocking {
        stubNativeSave(ByteArray(8))
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns SnapshotChannelEntity(
            3L, GAME_ID, "default", CHANNEL, FILE_ID, 39, "d", "content-a", "content-a", 0, heldByChoice = true
        )
        coEvery { api.listChannels(listOf(FILE_ID)) } returns channelsOf(listOf(snapshot(42, "theirs")))
        val parts = slot<List<MultipartBody.Part>>()
        coEvery { api.pushSnapshot(DEVICE, capture(parts)) } returns
            Response.success(201, snapshotJson.toJson(snapshot(43, "disk-hash")).toResponseBody())

        assertEquals(SnapshotSyncResult.Pushed(43), engine.sync(GAME_ID, EMULATOR, null))
        val manifest = manifestOf(parts.captured)
        assertEquals(42L, manifest.getLong("expected_current_id"))
        assertEquals(39L, manifest.getLong("parent_snapshot_id"))
        assertTrue("the new tip is held normally", !stored.captured.heldByChoice)
    }

    @Test
    fun `a named Argosy channel syncs as the spec channel with its label`() = runBlocking {
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "Speedrun") } returns null
        coEvery { api.listChannels(listOf(FILE_ID)) } returns channelsOf(listOf(snapshot(41, "other")))
        coEvery { api.getSavesByRom(ROMM_ID) } returns Response.success(emptyList())
        val parts = slot<List<MultipartBody.Part>>()
        coEvery { api.pushSnapshot(DEVICE, capture(parts)) } returns
            Response.success(201, snapshotJson.toJson(snapshot(50, "content-a")).toResponseBody())

        assertEquals(SnapshotSyncResult.Pushed(50), engine.sync(GAME_ID, EMULATOR, "Speedrun"))
        val manifest = manifestOf(parts.captured)
        assertEquals("Speedrun", manifest.getString("label"))
        assertTrue("the default channel's current is not this channel's", manifest.isNull("expected_current_id"))
        assertEquals("Speedrun", stored.captured.label)
    }

    @Test
    fun `a newer current on a clean device is placed by the legacy downloader and held in the same fetch`() = runBlocking {
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns SnapshotChannelEntity(3L, GAME_ID, "default", CHANNEL, FILE_ID, 41, "d", "content-a", "identity-a", 0)
        coEvery { api.listChannels(listOf(FILE_ID)) } returns channelsOf(listOf(snapshot(42, "theirs")))
        coEvery { api.getSnapshot(42, any(), any()) } returns Response.success(snapshot(42, "theirs"))
        coEvery {
            downloader.downloadSave(GAME_ID, EMULATOR, null, false, 420L, true)
        } returns com.nendo.argosy.data.repository.SaveSyncResult.Success()

        assertEquals(SnapshotSyncResult.Applied(42), engine.sync(GAME_ID, EMULATOR, null))
        assertEquals(42L, stored.captured.heldSnapshotId)
        coVerify(exactly = 1) { api.getSnapshot(42, DEVICE, true) }
    }

    @Test
    fun `an upload that finds no save on disk fails instead of placing the server's save`() = runBlocking {
        coEvery { sigil.collect(GAME_ID, EMULATOR, any()) } returns SigilCollect.Absent
        coEvery { sigil.collectHashes(GAME_ID, EMULATOR, any()) } returns SigilCollect.Absent
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns SnapshotChannelEntity(3L, GAME_ID, "default", CHANNEL, FILE_ID, 42, "d", "theirs", "theirs", 0)
        coEvery { api.listChannels(listOf(FILE_ID)) } returns channelsOf(listOf(snapshot(42, "theirs")))
        coEvery { api.getSnapshot(42, any(), any()) } returns Response.success(snapshot(42, "theirs"))
        coEvery { downloader.downloadSave(any(), any(), any(), any(), any(), any()) } returns
            com.nendo.argosy.data.repository.SaveSyncResult.Success()

        val result = engine.sync(GAME_ID, EMULATOR, null, placesServerSave = false)

        assertTrue(result is SnapshotSyncResult.Failed)
        coVerify(exactly = 0) { downloader.downloadSave(any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun `an upload never places a newer current over the device's save`() = runBlocking {
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns SnapshotChannelEntity(3L, GAME_ID, "default", CHANNEL, FILE_ID, 41, "d", "content-a", "identity-a", 0)
        coEvery { api.listChannels(listOf(FILE_ID)) } returns channelsOf(listOf(snapshot(42, "theirs")))
        coEvery { api.getSnapshot(42, any(), any()) } returns Response.success(snapshot(42, "theirs"))
        coEvery { downloader.downloadSave(any(), any(), any(), any(), any(), any()) } returns
            com.nendo.argosy.data.repository.SaveSyncResult.Success()

        assertEquals(SnapshotSyncResult.UpToDate, engine.sync(GAME_ID, EMULATOR, null, placesServerSave = false))
        coVerify(exactly = 0) { downloader.downloadSave(any(), any(), any(), any(), any(), any()) }
        coVerify(exactly = 0) { api.getSnapshot(any(), any(), any()) }
    }

    @Test
    fun `keep both forks a new channel from the held snapshot, numbered past a label the server already has`() = runBlocking {
        val base = SnapshotChannels.branchLabel("${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}", java.time.LocalDate.now(), emptyList())
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns SnapshotChannelEntity(3L, GAME_ID, "default", CHANNEL, FILE_ID, 41, "d", "old", "old-identity", 0)
        coEvery { api.listChannels(listOf(FILE_ID)) } returns Response.success(listOf(
            RomMChannel(id = CHANNEL, label = "default", currentSnapshotId = 42, romFileId = FILE_ID, current = snapshot(42, "theirs")),
            RomMChannel(id = "other-device", label = base, romFileId = FILE_ID)
        ))
        val parts = slot<List<MultipartBody.Part>>()
        coEvery { api.pushSnapshot(DEVICE, capture(parts)) } returns
            Response.success(201, snapshotJson.toJson(snapshot(50, "content-a")).toResponseBody())

        val result = engine.branch(GAME_ID, EMULATOR, null)

        assertEquals(SnapshotSyncResult.Branched(50, "$base (2)"), result)
        val manifest = manifestOf(parts.captured)
        assertEquals("$base (2)", manifest.getString("label"))
        assertTrue(manifest.isNull("expected_current_id"))
        assertEquals(41L, manifest.getLong("parent_snapshot_id"))
    }

    @Test
    fun `revert places the held snapshot over a newer current and keeps it by choice`() = runBlocking {
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns SnapshotChannelEntity(3L, GAME_ID, "default", CHANNEL, FILE_ID, 39, "d", "old", "old-identity", 0)
        coEvery { api.listChannels(listOf(FILE_ID)) } returns channelsOf(listOf(snapshot(42, "theirs")))
        coEvery { api.getSnapshot(39, any(), any()) } returns Response.success(snapshot(39, "old"))
        coEvery { downloader.downloadSave(GAME_ID, EMULATOR, null, false, 390L, true) } returns
            com.nendo.argosy.data.repository.SaveSyncResult.Success()

        assertEquals(SnapshotSyncResult.Applied(39), engine.revert(GAME_ID, EMULATOR, null))
        assertEquals(39L, stored.captured.heldSnapshotId)
        assertTrue(stored.captured.heldByChoice)
    }

    @Test
    fun `revert with nothing held places current without holding it by choice`() = runBlocking {
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns null
        coEvery { api.listChannels(listOf(FILE_ID)) } returns channelsOf(listOf(snapshot(42, "theirs")))
        coEvery { api.getSnapshot(42, any(), any()) } returns Response.success(snapshot(42, "theirs"))
        coEvery { downloader.downloadSave(GAME_ID, EMULATOR, null, false, 420L, true) } returns
            com.nendo.argosy.data.repository.SaveSyncResult.Success()

        assertEquals(SnapshotSyncResult.Applied(42), engine.revert(GAME_ID, EMULATOR, null))
        assertEquals(42L, stored.captured.heldSnapshotId)
        assertTrue(!stored.captured.heldByChoice)
    }

    @Test
    fun `restoring an older snapshot on this device holds it by choice`() = runBlocking {
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns SnapshotChannelEntity(3L, GAME_ID, "default", CHANNEL, FILE_ID, 42, "d", "theirs", "theirs", 0)
        coEvery { api.listChannels(listOf(FILE_ID)) } returns channelsOf(listOf(snapshot(42, "theirs")))
        coEvery { api.getSnapshot(37, any(), any()) } returns Response.success(snapshot(37, "older"))
        coEvery { downloader.downloadSave(GAME_ID, EMULATOR, null, false, 370L, true) } returns
            com.nendo.argosy.data.repository.SaveSyncResult.Success()
        coEvery { saveCacheDao.getByGameAndOwner(GAME_ID, 0L, 3L) } returns listOf(cachedRow(37L, null, "older"))
        coEvery { activeSaves.activateCache(MAIN, 37L) } returns true

        assertEquals(SnapshotSyncResult.Applied(37), engine.restoreLocally(GAME_ID, EMULATOR, null, 37))
        assertEquals(37L, stored.captured.heldSnapshotId)
        assertTrue(stored.captured.heldByChoice)
    }

    @Test
    fun `an offline chain push leaves the active save alone`() = runBlocking {
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns SnapshotChannelEntity(3L, GAME_ID, "default", CHANNEL, FILE_ID, 41, "d", "old", "old-identity", 0)
        coEvery { api.listChannels(listOf(FILE_ID)) } returns channelsOf(listOf(snapshot(41, "old")))
        coEvery { api.pushSnapshot(DEVICE, any()) } returns
            Response.success(201, snapshotJson.toJson(snapshot(42, "content-a")).toResponseBody())
        val cacheFile = tempDir.newFile("chain-1.srm").apply { writeBytes(byteArrayOf(4, 5, 6)) }

        engine.pushCached(GAME_ID, EMULATOR, null, cacheFile, onTopOfCurrent = true, cacheId = 77L)

        coVerify(exactly = 0) { activeSaves.activateCache(any(), any()) }
    }

    @Test
    fun `the cache row holding an applied snapshot's save becomes the active save`() = runBlocking {
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns SnapshotChannelEntity(3L, GAME_ID, "default", CHANNEL, FILE_ID, 41, "d", "content-a", "identity-a", 0)
        coEvery { api.listChannels(listOf(FILE_ID)) } returns channelsOf(listOf(snapshot(42, "theirs")))
        coEvery { api.getSnapshot(42, any(), any()) } returns Response.success(snapshot(42, "theirs"))
        coEvery {
            downloader.downloadSave(GAME_ID, EMULATOR, null, false, 420L, true)
        } returns com.nendo.argosy.data.repository.SaveSyncResult.Success()
        val older =mockk<SaveCacheEntity>(relaxed = true) { every { id } returns 326L; every { rommSaveId } returns null }
        val placed = mockk<SaveCacheEntity>(relaxed = true) { every { id } returns 328L; every { rommSaveId } returns 420L }
        coEvery { saveCacheDao.getByGameAndOwner(GAME_ID, 0L, 3L) } returns listOf(older, placed)

        engine.sync(GAME_ID, EMULATOR, null)

        coVerify { activeSaves.activateCache(GAME_ID, 328L) }
    }

    @Test
    fun `applying a snapshot clears the emulator's held states and places its bank`() = runBlocking {
        val dir = tempDir.newFolder("applied")
        val auto = java.io.File(dir, "Lunar (USA).state.auto").apply { writeBytes(byteArrayOf(1)) }
        val stray = java.io.File(dir, "Lunar (USA).state3").apply { writeBytes(byteArrayOf(2)) }
        val strayShot = java.io.File(dir, "Lunar (USA).state3.png").apply { writeBytes(byteArrayOf(3)) }
        every { archiver.calculateContentHash(stray) } returns "stray"
        coEvery { coreResolver.resolveCoreId(GAME_ID, any(), any()) } returns "genesis_plus_gx"
        coEvery { statePaths.liveStateBaseDir(GAME_ID) } returns dir
        every { statePaths.liveStateFile(dir, "Lunar (USA)", -1) } returns auto
        every { archiver.calculateContentHash(auto) } returns "old-state"
        val banked = snapshot(42, "theirs").copy(
            states = mapOf(
                "genesis_plus_gx" to mapOf(
                    "auto" to com.nendo.argosy.data.remote.romm.RomMSnapshotState(
                        id = 7,
                        contentHash = "new-state",
                        downloadPath = "/api/states/7/content",
                        screenshot = com.nendo.argosy.data.remote.romm.RomMScreenshotRef(9, "/api/screenshots/9/content")
                    )
                )
            )
        )
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns SnapshotChannelEntity(3L, GAME_ID, "default", CHANNEL, FILE_ID, 41, "d", "content-a", "identity-a", 0)
        coEvery { api.listChannels(listOf(FILE_ID)) } returns channelsOf(listOf(banked))
        coEvery { api.getSnapshot(42, any(), any()) } returns Response.success(banked)
        coEvery {
            downloader.downloadSave(GAME_ID, EMULATOR, null, false, 420L, true)
        } returns com.nendo.argosy.data.repository.SaveSyncResult.Success()
        coEvery { api.downloadRaw("api/states/7/content") } returns Response.success(byteArrayOf(5, 5, 5).toResponseBody())
        coEvery { api.downloadRaw("api/screenshots/9/content") } returns Response.success(byteArrayOf(8).toResponseBody())

        assertEquals(SnapshotSyncResult.Applied(42), engine.sync(GAME_ID, EMULATOR, null))
        assertTrue(byteArrayOf(5, 5, 5).contentEquals(auto.readBytes()))
        assertTrue(byteArrayOf(8).contentEquals(java.io.File(dir, "Lunar (USA).state.auto.png").readBytes()))
        assertTrue("a slot the bank lacks is removed", !stray.exists() && !strayShot.exists())
    }

    private class LiveStates(val dir: java.io.File, val auto: java.io.File, val stray: java.io.File, val strayShot: java.io.File)

    private fun stubBankedApply(): LiveStates {
        val dir = tempDir.newFolder("bank")
        val live = LiveStates(
            dir,
            java.io.File(dir, "Lunar (USA).state.auto").apply { writeBytes(byteArrayOf(1)) },
            java.io.File(dir, "Lunar (USA).state3").apply { writeBytes(byteArrayOf(2)) },
            java.io.File(dir, "Lunar (USA).state3.png").apply { writeBytes(byteArrayOf(3)) }
        )
        every { archiver.calculateContentHash(live.stray) } returns "stray"
        every { archiver.calculateContentHash(live.auto) } returns "old-state"
        coEvery { coreResolver.resolveCoreId(GAME_ID, any(), any()) } returns "genesis_plus_gx"
        coEvery { statePaths.liveStateBaseDir(GAME_ID) } returns dir
        every { statePaths.liveStateFile(dir, "Lunar (USA)", -1) } returns live.auto
        val banked = snapshot(42, "theirs").copy(
            states = mapOf(
                "genesis_plus_gx" to mapOf(
                    "auto" to com.nendo.argosy.data.remote.romm.RomMSnapshotState(
                        id = 7,
                        contentHash = "new-state",
                        downloadPath = "/api/states/7/content",
                        screenshot = com.nendo.argosy.data.remote.romm.RomMScreenshotRef(9, "/api/screenshots/9/content")
                    )
                )
            )
        )
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns SnapshotChannelEntity(3L, GAME_ID, "default", CHANNEL, FILE_ID, 41, "d", "content-a", "identity-a", 0)
        coEvery { api.listChannels(listOf(FILE_ID)) } returns channelsOf(listOf(banked))
        coEvery { api.getSnapshot(42, any(), any()) } returns Response.success(banked)
        coEvery {
            downloader.downloadSave(GAME_ID, EMULATOR, null, false, 420L, true)
        } returns com.nendo.argosy.data.repository.SaveSyncResult.Success()
        coEvery { api.downloadRaw("api/screenshots/9/content") } returns Response.success(byteArrayOf(8).toResponseBody())
        return live
    }

    @Test
    fun `a state that fails to download leaves the live states and the held snapshot alone`() = runBlocking {
        val live = stubBankedApply()
        coEvery { api.downloadRaw("api/states/7/content") } returns Response.error(500, "down".toResponseBody())

        val result = engine.sync(GAME_ID, EMULATOR, null)

        assertTrue("apply fails: $result", result is SnapshotSyncResult.Failed)
        assertTrue(byteArrayOf(1).contentEquals(live.auto.readBytes()))
        assertTrue(live.stray.exists() && live.strayShot.exists())
        coVerify(exactly = 0) { channelDao.upsert(any()) }
        coVerify(exactly = 0) { downloader.downloadSave(any(), any(), any(), any(), any(), any()) }
        assertEquals(listOf("Lunar (USA).state.auto", "Lunar (USA).state3", "Lunar (USA).state3.png"), live.dir.list()!!.sorted())
    }

    @Test
    fun `a bank screenshot that fails to download also leaves the live states alone`() = runBlocking {
        val live = stubBankedApply()
        coEvery { api.downloadRaw("api/states/7/content") } returns Response.success(byteArrayOf(5, 5, 5).toResponseBody())
        coEvery { api.downloadRaw("api/screenshots/9/content") } throws java.io.IOException("reset")

        assertTrue(engine.sync(GAME_ID, EMULATOR, null) is SnapshotSyncResult.Failed)
        assertTrue(byteArrayOf(1).contentEquals(live.auto.readBytes()))
        assertTrue(live.stray.exists())
        coVerify(exactly = 0) { channelDao.upsert(any()) }
    }

    @Test
    fun `a bank applied in full replaces the held states, clears untapped slots and leaves no staging behind`() = runBlocking {
        val live = stubBankedApply()
        coEvery { api.downloadRaw("api/states/7/content") } returns Response.success(byteArrayOf(5, 5, 5).toResponseBody())

        assertEquals(SnapshotSyncResult.Applied(42), engine.sync(GAME_ID, EMULATOR, null))
        assertTrue(byteArrayOf(5, 5, 5).contentEquals(live.auto.readBytes()))
        assertTrue(!live.stray.exists() && !live.strayShot.exists())
        assertEquals(listOf("Lunar (USA).state.auto", "Lunar (USA).state.auto.png"), live.dir.list()!!.sorted())
        assertEquals(42L, stored.captured.heldSnapshotId)
        verify { stateCache.copyLiveStateAside(live.auto, EMULATOR) }
        verify { stateCache.copyLiveStateAside(live.stray, EMULATOR) }
    }

    @Test
    fun `live states that can't be copied aside are not replaced`() = runBlocking {
        val live = stubBankedApply()
        coEvery { api.downloadRaw("api/states/7/content") } returns Response.success(byteArrayOf(5, 5, 5).toResponseBody())
        every { stateCache.copyLiveStateAside(live.stray, any()) } returns false

        assertTrue(engine.sync(GAME_ID, EMULATOR, null) is SnapshotSyncResult.Failed)
        assertTrue(byteArrayOf(1).contentEquals(live.auto.readBytes()))
        assertTrue(live.stray.exists() && live.strayShot.exists())
    }

    @Test
    fun `a bank that cannot be placed leaves every live state where it was`() = runBlocking {
        val live = stubBankedApply()
        coEvery { api.downloadRaw("api/states/7/content") } returns Response.success(byteArrayOf(5, 5, 5).toResponseBody())
        live.auto.delete()
        live.auto.mkdirs()
        java.io.File(live.auto, "blocks the placement").writeBytes(byteArrayOf(1))

        engine.sync(GAME_ID, EMULATOR, null)

        assertTrue("an unplaced bank must not cost the states it was replacing", live.stray.exists() && live.strayShot.exists())
    }

    private val moved = mutableListOf<String?>()

    private fun stubSaveBefore() {
        coEvery { apiClient.discoverSavePath(any(), any(), any(), any()) } returns "/saves/Lunar.srm"
        coEvery { cacheManager.keepBeforeOverwrite(MAIN, EMULATOR, "/saves/Lunar.srm") } returns
            SaveCacheManager.CacheResult.Created(1L, 70L)
        coEvery { saveCacheDao.getByGameAndOwner(GAME_ID, 0L, 3L) } returns
            listOf(cachedRow(90L, null, "newest here"), cachedRow(35L, null, "theirs", "speedrun"), cachedRow(34L, null, "theirs"))
        coEvery { activeSaves.activateCache(MAIN, any()) } returns true
        var onDisk = "before"
        coEvery { cacheManager.calculateLocalSaveHash("/saves/Lunar.srm", MAIN, EMULATOR) } answers { onDisk }
        coEvery { downloader.downloadSave(GAME_ID, EMULATOR, null, false, 420L, true) } answers {
            onDisk = "theirs"
            com.nendo.argosy.data.repository.SaveSyncResult.Success()
        }
        coEvery { cacheManager.restoreSave(70L, "/saves/Lunar.srm", EMULATOR) } answers {
            onDisk = "before"
            true
        }
    }

    private suspend fun apply42(moves: Boolean = true): SnapshotSyncResult =
        engine.switchTo(MAIN, EMULATOR, SnapshotTarget(null, null, 42L)) { channel ->
            moved += channel
            moves
        }

    private fun verifyNothingChanged(live: LiveStates) {
        assertTrue(byteArrayOf(1).contentEquals(live.auto.readBytes()))
        assertTrue(live.stray.exists() && live.strayShot.exists())
        assertEquals(listOf("Lunar (USA).state.auto", "Lunar (USA).state3", "Lunar (USA).state3.png"), live.dir.list()!!.sorted())
        coVerify(exactly = 0) { channelDao.upsert(any()) }
        coVerify { activeSaves.returnToSaveOf(MAIN, com.nendo.argosy.data.repository.ActiveSaveRepository.Point("before", 11L)) }
        assertEquals("before", moved.last())
    }

    @Test
    fun `states that can't be placed bring the save, the channel and the held snapshot back`(): Unit = runBlocking {
        val live = stubBankedApply()
        stubSaveBefore()
        coEvery { api.downloadRaw("api/states/7/content") } returns Response.success(byteArrayOf(5, 5, 5).toResponseBody())
        coEvery { api.getSnapshot(41, any(), any()) } returns Response.success(snapshot(41, "content-a"))
        every { stateCache.copyLiveStateAside(live.stray, any()) } returns false

        assertTrue(apply42() is SnapshotSyncResult.Failed)

        verifyNothingChanged(live)
        coVerify(exactly = 1) { cacheManager.restoreSave(70L, "/saves/Lunar.srm", EMULATOR) }
        coVerify(exactly = 1) { api.getSnapshot(41, DEVICE, true) }
    }

    @Test
    fun `a save that can't be placed changes nothing else and is put back`(): Unit = runBlocking {
        val live = stubBankedApply()
        stubSaveBefore()
        coEvery { api.downloadRaw("api/states/7/content") } returns Response.success(byteArrayOf(5, 5, 5).toResponseBody())
        coEvery { cacheManager.calculateLocalSaveHash("/saves/Lunar.srm", MAIN, EMULATOR) } returnsMany listOf("before", "half", "before")
        coEvery { downloader.downloadSave(GAME_ID, EMULATOR, null, false, 420L, true) } returns
            com.nendo.argosy.data.repository.SaveSyncResult.Error("disk full")

        assertEquals(SnapshotSyncResult.Failed("disk full", SnapshotFailure.NOT_PLACED), apply42())

        verifyNothingChanged(live)
        assertEquals("the channel never moved on", listOf<String?>("before"), moved)
        coVerify(exactly = 1) { cacheManager.restoreSave(70L, "/saves/Lunar.srm", EMULATOR) }
    }

    @Test
    fun `a channel that can't be moved to brings the save and the states back`(): Unit = runBlocking {
        val live = stubBankedApply()
        stubSaveBefore()
        coEvery { api.downloadRaw("api/states/7/content") } returns Response.success(byteArrayOf(5, 5, 5).toResponseBody())

        assertTrue(apply42(moves = false) is SnapshotSyncResult.Failed)

        verifyNothingChanged(live)
        assertEquals(listOf(null, "before"), moved)
        coVerify(exactly = 0) { tracker.record(any(), any(), any(), any()) }
    }

    @Test
    fun `a save that can't be kept in history is not replaced`(): Unit = runBlocking {
        val live = stubBankedApply()
        stubSaveBefore()
        coEvery { api.downloadRaw("api/states/7/content") } returns Response.success(byteArrayOf(5, 5, 5).toResponseBody())
        coEvery { cacheManager.keepBeforeOverwrite(any(), any(), any()) } returns SaveCacheManager.CacheResult.Failed

        assertTrue(apply42() is SnapshotSyncResult.Failed)

        coVerify(exactly = 0) { downloader.downloadSave(any(), any(), any(), any(), any(), any()) }
        assertTrue(byteArrayOf(1).contentEquals(live.auto.readBytes()))
        assertTrue(moved.isEmpty())
    }

    @Test
    fun `an apply moves the save, the states and the channel together`(): Unit = runBlocking {
        val live = stubBankedApply()
        stubSaveBefore()
        coEvery { api.downloadRaw("api/states/7/content") } returns Response.success(byteArrayOf(5, 5, 5).toResponseBody())

        assertEquals(SnapshotSyncResult.Applied(42), apply42())

        assertTrue(byteArrayOf(5, 5, 5).contentEquals(live.auto.readBytes()))
        assertEquals(listOf<String?>(null), moved)
        assertEquals(42L, stored.captured.heldSnapshotId)
        coVerify(exactly = 0) { cacheManager.restoreSave(any(), any(), any()) }
        coVerify(exactly = 0) { activeSaves.returnToSaveOf(any(), any()) }
        coVerify(exactly = 1) { activeSaves.activateCache(MAIN, 34L) }
    }

    @Test
    fun `an applied save that can't be made the active one is undone`(): Unit = runBlocking {
        val live = stubBankedApply()
        stubSaveBefore()
        coEvery { api.downloadRaw("api/states/7/content") } returns Response.success(byteArrayOf(5, 5, 5).toResponseBody())
        coEvery { saveCacheDao.getByGameAndOwner(GAME_ID, 0L, 3L) } returns listOf(cachedRow(90L, null, "newest here"))

        assertTrue(apply42() is SnapshotSyncResult.Failed)

        verifyNothingChanged(live)
    }

    @Test
    fun `applying a snapshot leaves unsynced cached saves flagged`() = runBlocking {
        stubBankedApply()
        coEvery { api.downloadRaw("api/states/7/content") } returns Response.success(byteArrayOf(5).toResponseBody())

        engine.sync(GAME_ID, EMULATOR, null)

        coVerify(exactly = 0) { saveCacheDao.clearDirtyFlagForNoChannel(any(), any(), any()) }
        coVerify(exactly = 0) { saveCacheDao.clearDirtyFlagForChannel(any(), any(), any(), any(), any()) }
        coVerify(exactly = 0) { saveCacheDao.clearAllDirtyFlags(any(), any(), any()) }
    }

    @Test
    fun `a push to the default channel clears only the default channel's dirty flags`() = runBlocking {
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns null
        coEvery { api.listChannels(listOf(FILE_ID)) } returns Response.success(emptyList())
        coEvery { api.pushSnapshot(DEVICE, any()) } returns
            Response.success(201, snapshotJson.toJson(snapshot(41, "content-a")).toResponseBody())

        engine.sync(GAME_ID, EMULATOR, null)

        coVerify { saveCacheDao.clearDirtyFlagForNoChannel(GAME_ID, 0L, 3L) }
        coVerify { saveCacheDao.clearDirtyFlagForChannel(GAME_ID, 0L, 3L, "autosave", any()) }
        coVerify(exactly = 0) { saveCacheDao.clearAllDirtyFlags(any(), any(), any()) }
    }

    @Test
    fun `a push to a named channel clears only that channel's dirty flags`() = runBlocking {
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "Speedrun") } returns null
        coEvery { api.listChannels(listOf(FILE_ID)) } returns Response.success(emptyList())
        coEvery { api.pushSnapshot(DEVICE, any()) } returns
            Response.success(201, snapshotJson.toJson(snapshot(50, "content-a")).toResponseBody())

        engine.sync(GAME_ID, EMULATOR, "Speedrun")

        coVerify { saveCacheDao.clearDirtyFlagForChannel(GAME_ID, 0L, 3L, "Speedrun", any()) }
        coVerify(exactly = 0) { saveCacheDao.clearDirtyFlagForNoChannel(any(), any(), any()) }
        coVerify(exactly = 0) { saveCacheDao.clearAllDirtyFlags(any(), any(), any()) }
    }

    @Test
    fun `a conflict carries the save's path so keep-local can cache it`() = runBlocking {
        stubNativeSave(ByteArray(131072))
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns null
        coEvery { api.listChannels(listOf(FILE_ID)) } returns channelsOf(listOf(snapshot(41, "theirs")))

        val result = engine.sync(GAME_ID, EMULATOR, null)

        assertEquals("/saves/Emerald.srm", (result as SnapshotSyncResult.Conflict).localSavePath)
    }

    @Test
    fun `a Sigil unit's state is stored only once the push landed`() = runBlocking {
        val pending = com.nendo.argosy.data.sync.platform.SigilPendingState(
            com.nendo.argosy.data.local.entity.SigilSyncStateEntity(3L, "scd", "genesis_plus_gx", "/saves", byteArrayOf(4), "", 0L)
        )
        coEvery { sigil.collect(GAME_ID, EMULATOR, any()) } returns local.copy(root = "/saves", pending = pending)
        coEvery { sigil.collectHashes(GAME_ID, EMULATOR, any()) } returns
            sigilHashes(local).copy(root = "/saves", pending = pending)
        coEvery { sigil.commit(pending) } returns Unit
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns SnapshotChannelEntity(3L, GAME_ID, "default", CHANNEL, FILE_ID, 41, "d", "old", "old-identity", 0)
        coEvery { api.listChannels(listOf(FILE_ID)) } returns channelsOf(listOf(snapshot(41, "old")))
        coEvery { api.pushSnapshot(DEVICE, any()) } returns Response.error(500, "down".toResponseBody())

        engine.sync(GAME_ID, EMULATOR, null)
        coVerify(exactly = 0) { sigil.commit(any()) }

        coEvery { api.pushSnapshot(DEVICE, any()) } returns
            Response.success(201, snapshotJson.toJson(snapshot(42, "content-a")).toResponseBody())
        engine.sync(GAME_ID, EMULATOR, null)
        coVerify(exactly = 1) { sigil.commit(pending) }
    }

    @Test
    fun `a server without the snapshot flag gets nothing through the snapshot API`() = runBlocking {
        every { apiClient.getCapabilities() } returns RomMCapabilities.from("5.5.0", snapshotsEnabled = false)

        assertEquals(SnapshotSyncResult.NotEligible, engine.sync(GAME_ID, EMULATOR, null))
        coVerify(exactly = 0) { api.listChannels(any()) }
    }

    private fun stubLiveStates(vararg slots: Pair<String, Int>): java.io.File {
        val dir = tempDir.newFolder("live")
        slots.forEach { (suffix, size) -> java.io.File(dir, "Lunar (USA).state$suffix").writeBytes(ByteArray(size)) }
        coEvery { coreResolver.resolveCoreId(GAME_ID, any(), any()) } returns "genesis_plus_gx"
        coEvery { statePaths.liveStateBaseDir(GAME_ID) } returns dir
        every { statePaths.liveStateFile(dir, "Lunar (USA)", any()) } answers {
            java.io.File(dir, com.nendo.argosy.libretro.LibretroStateSlots.fileName("Lunar (USA)", thirdArg()))
        }
        return dir
    }

    private fun bankOf(vararg slots: Pair<String, String>) = mapOf(
        "genesis_plus_gx" to slots.associate { (slot, hash) ->
            slot to com.nendo.argosy.data.remote.romm.RomMSnapshotState(id = 7, contentHash = hash, downloadPath = "/api/states/$slot/content")
        }
    )

    private fun heldRow(id: Long, save: String?) =
        SnapshotChannelEntity(3L, GAME_ID, "default", CHANNEL, FILE_ID, id, "d", save, save?.let { "identity-a" }, 0)

    private fun heldOlderSave(id: Long) =
        SnapshotChannelEntity(3L, GAME_ID, "default", CHANNEL, FILE_ID, id, "d", "old", "old-identity", 0)

    private fun capturePushes(answerId: Long, save: String?): MutableList<List<MultipartBody.Part>> {
        val pushes = mutableListOf<List<MultipartBody.Part>>()
        coEvery { api.pushSnapshot(DEVICE, capture(pushes)) } returns
            Response.success(201, snapshotJson.toJson(snapshot(answerId, save)).toResponseBody())
        return pushes
    }

    private fun partNames(parts: List<MultipartBody.Part>): List<String?> =
        parts.map { it.headers?.get("Content-Disposition")?.substringAfter("name=\"")?.substringBefore('"') }

    @Test
    fun `a game with states and no save gets a channel holding only its states`() = runBlocking {
        stubLiveStates(".auto" to 64, "2" to 32)
        coEvery { sigil.collect(GAME_ID, EMULATOR, any()) } returns SigilCollect.Absent
        coEvery { sigil.collectHashes(GAME_ID, EMULATOR, any()) } returns SigilCollect.Absent
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns null
        coEvery { api.listChannels(listOf(FILE_ID)) } returns Response.success(emptyList())
        val pushes = capturePushes(41, save = null)

        assertEquals(SnapshotSyncResult.Pushed(41), engine.syncStates(GAME_ID, EMULATOR, null))

        val manifest = manifestOf(pushes.single())
        assertTrue(!manifest.has("save"))
        assertEquals("default", manifest.getString("label"))
        val bank = manifest.getJSONObject("states").getJSONObject("genesis_plus_gx")
        assertEquals("md5-of-64", bank.getString("auto"))
        assertEquals("md5-of-32", bank.getString("2"))
        assertEquals(listOf("manifest", "state:genesis_plus_gx:auto", "state:genesis_plus_gx:2"), partNames(pushes.single()))
        assertEquals(41L, stored.captured.heldSnapshotId)
        assertEquals(null, stored.captured.heldSaveHash)
    }

    @Test
    fun `a launch leaves states to upload after the session`() = runBlocking {
        stubLiveStates("1" to 32)
        coEvery { sigil.collect(GAME_ID, EMULATOR, any()) } returns SigilCollect.Absent
        coEvery { sigil.collectHashes(GAME_ID, EMULATOR, any()) } returns SigilCollect.Absent
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns null
        coEvery { api.listChannels(listOf(FILE_ID)) } returns Response.success(emptyList())

        assertEquals(SnapshotSyncResult.Empty, engine.sync(GAME_ID, EMULATOR, null, pushesStates = false))
        coVerify(exactly = 0) { api.pushSnapshot(any(), any()) }
    }

    @Test
    fun `a hardcore session with no save leaves states where they are`() = runBlocking {
        stubLiveStates("1" to 32)
        coEvery { sigil.collect(GAME_ID, EMULATOR, any()) } returns SigilCollect.Absent
        coEvery { sigil.collectHashes(GAME_ID, EMULATOR, any()) } returns SigilCollect.Absent
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns null
        coEvery { api.listChannels(listOf(FILE_ID)) } returns
            channelsOf(listOf(snapshot(42, null).copy(states = bankOf("1" to "theirs"))))

        assertEquals(SnapshotSyncResult.UpToDate, engine.syncStates(GAME_ID, EMULATOR, null, isHardcore = true))
        coVerify(exactly = 0) { api.pushSnapshot(any(), any()) }
        coVerify(exactly = 0) { api.getSnapshot(any(), any(), any()) }
    }

    @Test
    fun `states changed on both devices with no save are a conflict`() = runBlocking {
        val dir = stubLiveStates("1" to 32)
        coEvery { sigil.collect(GAME_ID, EMULATOR, any()) } returns SigilCollect.Absent
        coEvery { sigil.collectHashes(GAME_ID, EMULATOR, any()) } returns SigilCollect.Absent
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns heldRow(41, null)
        val current = snapshot(42, null).copy(states = bankOf("1" to "theirs"))
        coEvery { api.listChannels(listOf(FILE_ID)) } returns channelsOf(listOf(current))
        coEvery { api.getSnapshot(41, any(), any()) } returns
            Response.success(snapshot(41, null).copy(states = bankOf("1" to "before")))

        assertEquals(SnapshotSyncResult.Conflict(current, 42), engine.sync(GAME_ID, EMULATOR, null, pushesStates = false))
        assertEquals(listOf("Lunar (USA).state1"), dir.list()!!.toList())
    }

    @Test
    fun `keeping this device's states in a conflict pushes them over current`() = runBlocking {
        stubLiveStates("1" to 32)
        coEvery { sigil.collect(GAME_ID, EMULATOR, any()) } returns SigilCollect.Absent
        coEvery { sigil.collectHashes(GAME_ID, EMULATOR, any()) } returns SigilCollect.Absent
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns heldRow(41, null)
        coEvery { api.listChannels(listOf(FILE_ID)) } returns
            channelsOf(listOf(snapshot(42, null).copy(states = bankOf("1" to "theirs"))))
        val pushes = capturePushes(43, save = null)

        assertEquals(SnapshotSyncResult.Pushed(43), engine.keepLocal(GAME_ID, EMULATOR, null))
        assertEquals(42L, manifestOf(pushes.single()).getLong("expected_current_id"))
    }

    @Test
    fun `keeping states over a current with a save keeps that save in the channel`() = runBlocking {
        stubLiveStates("1" to 32)
        coEvery { sigil.collect(GAME_ID, EMULATOR, any()) } returns SigilCollect.Absent
        coEvery { sigil.collectHashes(GAME_ID, EMULATOR, any()) } returns SigilCollect.Absent
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns heldRow(41, null)
        coEvery { api.listChannels(listOf(FILE_ID)) } returns channelsOf(listOf(snapshot(42, "theirs")))
        val pushes = capturePushes(43, save = "theirs")

        engine.keepLocal(GAME_ID, EMULATOR, null)

        assertEquals(42L, manifestOf(pushes.single()).getLong("parent_snapshot_id"))
        assertTrue(!manifestOf(pushes.single()).has("save"))
        assertEquals("theirs", stored.captured.heldSaveHash)
    }

    @Test
    fun `a new numbered state under an unchanged save makes a snapshot that keeps the save`() = runBlocking {
        stubLiveStates(".auto" to 64, "3" to 32)
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns heldRow(41, "content-a")
        coEvery { api.listChannels(listOf(FILE_ID)) } returns
            channelsOf(listOf(snapshot(41, "content-a").copy(states = bankOf("auto" to "md5-of-64"))))
        val pushes = capturePushes(42, save = "content-a")

        assertEquals(SnapshotSyncResult.Pushed(42), engine.sync(GAME_ID, EMULATOR, null))

        val manifest = manifestOf(pushes.single())
        assertTrue(!manifest.has("save"))
        assertEquals(41L, manifest.getLong("parent_snapshot_id"))
        assertEquals("a state current holds is named, not sent", listOf("manifest", "state:genesis_plus_gx:3"), partNames(pushes.single()))
        assertEquals("content-a", stored.captured.heldSaveHash)
        assertEquals("identity-a", stored.captured.heldSaveIdentityHash)
    }

    @Test
    fun `an N64 push goes under the web player's core name and keeps an older bank in step`() = runBlocking {
        stubLiveStates("1" to 32, "3" to 64)
        coEvery { coreResolver.resolveCoreId(GAME_ID, any(), any()) } returns "mupen64plus_next_gles3"
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns heldRow(41, "content-a")
        val olderBank = mapOf("mupen64plus_next_gles3" to bankOf("1" to "md5-of-32").getValue("genesis_plus_gx"))
        coEvery { api.listChannels(listOf(FILE_ID)) } returns
            channelsOf(listOf(snapshot(41, "content-a").copy(states = olderBank)))
        val pushes = capturePushes(42, save = "content-a")

        assertEquals(SnapshotSyncResult.Pushed(42), engine.sync(GAME_ID, EMULATOR, null))

        val banks = manifestOf(pushes.single()).getJSONObject("states")
        assertEquals(setOf("mupen64plus_next", "mupen64plus_next_gles3"), banks.keys().asSequence().toSet())
        assertEquals("md5-of-64", banks.getJSONObject("mupen64plus_next").getString("3"))
        assertEquals("md5-of-64", banks.getJSONObject("mupen64plus_next_gles3").getString("3"))
        assertEquals(listOf("manifest", "state:mupen64plus_next:3"), partNames(pushes.single()))
    }

    @Test
    fun `N64 states the server has under the older core id make no new snapshot`() = runBlocking {
        stubLiveStates("1" to 32)
        coEvery { coreResolver.resolveCoreId(GAME_ID, any(), any()) } returns "mupen64plus_next_gles3"
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns heldRow(41, "content-a")
        val olderBank = mapOf("mupen64plus_next_gles3" to bankOf("1" to "md5-of-32").getValue("genesis_plus_gx"))
        coEvery { api.listChannels(listOf(FILE_ID)) } returns
            channelsOf(listOf(snapshot(41, "content-a").copy(states = olderBank)))

        assertEquals(SnapshotSyncResult.UpToDate, engine.sync(GAME_ID, EMULATOR, null))
        coVerify(exactly = 0) { api.pushSnapshot(any(), any()) }
    }

    @Test
    fun `the auto state alone makes no snapshot under an unchanged save`() = runBlocking {
        stubLiveStates(".auto" to 64)
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns heldRow(41, "content-a")
        coEvery { api.listChannels(listOf(FILE_ID)) } returns
            channelsOf(listOf(snapshot(41, "content-a").copy(states = bankOf("auto" to "last-session"))))

        assertEquals(SnapshotSyncResult.UpToDate, engine.sync(GAME_ID, EMULATOR, null))
        coVerify(exactly = 0) { api.pushSnapshot(any(), any()) }
    }

    @Test
    fun `sending states alone never places a newer save`() = runBlocking {
        stubLiveStates("1" to 32)
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns heldRow(41, "content-a")
        coEvery { api.listChannels(listOf(FILE_ID)) } returns channelsOf(listOf(snapshot(42, "theirs")))

        assertEquals(SnapshotSyncResult.UpToDate, engine.syncStates(GAME_ID, EMULATOR, null))
        coVerify(exactly = 0) { api.getSnapshot(any(), any(), any()) }
        coVerify(exactly = 0) { api.pushSnapshot(any(), any()) }
    }

    @Test
    fun `a push refused with its states still sends the save`() = runBlocking {
        stubLiveStates("1" to 32)
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns heldRow(41, "old")
        coEvery { api.listChannels(listOf(FILE_ID)) } returns channelsOf(listOf(snapshot(41, "old")))
        val pushes = mutableListOf<List<MultipartBody.Part>>()
        coEvery { api.pushSnapshot(DEVICE, capture(pushes)) } returnsMany listOf(
            Response.error(413, "too large".toResponseBody()),
            Response.success(201, snapshotJson.toJson(snapshot(42, "content-a")).toResponseBody())
        )

        assertEquals(SnapshotSyncResult.Pushed(42), engine.keepLocal(GAME_ID, EMULATOR, null))
        assertTrue(manifestOf(pushes[0]).has("states"))
        assertEquals(listOf("manifest", "save"), partNames(pushes[1]))
        assertTrue(!manifestOf(pushes[1]).has("states"))
    }

    @Test
    fun `a save refused as too large still sends the session's states on top of the held save`() = runBlocking {
        tooLargeHash = "content-a"
        stubLiveStates(".auto" to 64, "1" to 32)
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns heldOlderSave(41)
        coEvery { api.listChannels(listOf(FILE_ID)) } returns channelsOf(listOf(snapshot(41, "old")))
        val pushes = capturePushes(42, save = "old")

        val result = engine.sync(GAME_ID, EMULATOR, null, placesServerSave = false) as SnapshotSyncResult.Failed

        assertEquals(SnapshotFailure.TOO_LARGE, result.failure)
        val manifest = manifestOf(pushes.single())
        assertTrue(!manifest.has("save"))
        assertEquals(41L, manifest.getLong("expected_current_id"))
        assertEquals(41L, manifest.getLong("parent_snapshot_id"))
        assertEquals(listOf("manifest", "state:genesis_plus_gx:auto", "state:genesis_plus_gx:1"), partNames(pushes.single()))
        assertEquals(42L, stored.captured.heldSnapshotId)
        assertEquals("old", stored.captured.heldSaveHash)
        coVerify(exactly = 0) { sigil.collect(GAME_ID, EMULATOR, any()) }
    }

    @Test
    fun `a save the server refuses as too large mid-push still sends the states alone`() = runBlocking {
        stubLiveStates("1" to 32)
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns heldOlderSave(41)
        coEvery { api.listChannels(listOf(FILE_ID)) } returns channelsOf(listOf(snapshot(41, "old")))
        val pushes = mutableListOf<List<MultipartBody.Part>>()
        coEvery { api.pushSnapshot(DEVICE, capture(pushes)) } returnsMany listOf(
            Response.error(413, tooLargeBody.toResponseBody()),
            Response.error(413, tooLargeBody.toResponseBody()),
            Response.success(201, snapshotJson.toJson(snapshot(42, "old")).toResponseBody())
        )

        val result = engine.sync(GAME_ID, EMULATOR, null, placesServerSave = false) as SnapshotSyncResult.Failed

        assertEquals(SnapshotFailure.TOO_LARGE, result.failure)
        assertEquals("content-a", tooLargeHash)
        assertEquals(3, pushes.size)
        assertEquals(listOf("manifest", "save"), partNames(pushes[1]))
        assertEquals(listOf("manifest", "state:genesis_plus_gx:1"), partNames(pushes[2]))
        assertEquals(42L, stored.captured.heldSnapshotId)
        assertEquals("old", stored.captured.heldSaveHash)
    }

    @Test
    fun `states under a save refused as too large go alone when only states are synced`() = runBlocking {
        tooLargeHash = "content-a"
        stubLiveStates(".auto" to 64)
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns heldOlderSave(41)
        coEvery { api.listChannels(listOf(FILE_ID)) } returns
            channelsOf(listOf(snapshot(41, "old").copy(states = bankOf("auto" to "last-session"))))
        val pushes = capturePushes(42, save = "old")

        assertEquals(SnapshotSyncResult.Pushed(42), engine.syncStates(GAME_ID, EMULATOR, null))

        assertTrue(!manifestOf(pushes.single()).has("save"))
        assertEquals(listOf("manifest", "state:genesis_plus_gx:auto"), partNames(pushes.single()))
    }

    @Test
    fun `a changed save the server never refused leaves its states for the save push`() = runBlocking {
        stubLiveStates(".auto" to 64)
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns heldOlderSave(41)
        coEvery { api.listChannels(listOf(FILE_ID)) } returns
            channelsOf(listOf(snapshot(41, "old").copy(states = bankOf("auto" to "last-session"))))

        assertEquals(SnapshotSyncResult.UpToDate, engine.syncStates(GAME_ID, EMULATOR, null))
        coVerify(exactly = 0) { api.pushSnapshot(any(), any()) }
    }

    @Test
    fun `an unreadable save still sends its states on top of the held save`() = runBlocking {
        stubLiveStates("1" to 32)
        coEvery { sigil.collectHashes(GAME_ID, EMULATOR, any()) } returns SigilCollect.Unreadable("the save folder is locked")
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns heldRow(41, "content-a")
        coEvery { api.listChannels(listOf(FILE_ID)) } returns channelsOf(listOf(snapshot(41, "content-a")))
        val pushes = capturePushes(42, save = "content-a")

        assertEquals(SnapshotSyncResult.Failed("the save folder is locked"), engine.sync(GAME_ID, EMULATOR, null))

        assertTrue(!manifestOf(pushes.single()).has("save"))
        assertEquals(listOf("manifest", "state:genesis_plus_gx:1"), partNames(pushes.single()))
        assertEquals("content-a", stored.captured.heldSaveHash)
    }

    @Test
    fun `a launch or a hardcore session with a save refused as too large sends no states`() = runBlocking {
        tooLargeHash = "content-a"
        stubLiveStates("1" to 32)
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns heldOlderSave(41)
        coEvery { api.listChannels(listOf(FILE_ID)) } returns channelsOf(listOf(snapshot(41, "old")))

        engine.sync(GAME_ID, EMULATOR, null, pushesStates = false)
        engine.sync(GAME_ID, EMULATOR, null, isHardcore = true)

        coVerify(exactly = 0) { api.pushSnapshot(any(), any()) }
    }

    private fun stubJapan(): MutableList<List<MultipartBody.Part>> {
        val row = com.nendo.argosy.data.local.entity.GameFileEntity(
            id = 12L, gameId = GAME_ID, rommFileId = JAPAN.romFileId, fileName = "Lunar (Japan).cue", filePath = "p",
            category = "game", fileSize = 1L, localPath = "/roms/scd/Lunar (Japan).cue", isLaunchTarget = true
        )
        coEvery { gameFileDao.getByRommFileId(JAPAN.romFileId) } returns row
        coEvery { gameFileDao.getById(12L) } returns row
        val rom = mockk<RomMRom>()
        every { rom.files } returns listOf(
            RomMRomFile(FILE_ID, ROMM_ID, "Lunar (USA).cue", "p", 1L, "p/Lunar (USA).cue"),
            RomMRomFile(JAPAN.romFileId, ROMM_ID, "Lunar (Japan).cue", "p", 1L, "p/Lunar (Japan).cue")
        )
        coEvery { api.getRom(ROMM_ID) } returns Response.success(rom)
        val unit = sigilUnit(byteArrayOf(7, 7), "backup.ram", "content-jp", "identity-jp")
        coEvery { sigil.collect(JAPAN, EMULATOR, any()) } returns unit
        coEvery { sigil.collectHashes(JAPAN, EMULATOR, any()) } returns sigilHashes(unit)
        coEvery { prefs.tooLargeSaveHash(JAPAN) } returns null
        coEvery { prefs.setTooLargeSaveHash(JAPAN, any()) } returns Unit
        val pushes = mutableListOf<List<MultipartBody.Part>>()
        coEvery { api.pushSnapshot(DEVICE, capture(pushes)) } returns
            Response.success(201, snapshotJson.toJson(snapshot(52, "content-jp")).toResponseBody())
        return pushes
    }

    @Test
    fun `each version pushes to its own channel and keeps its own held snapshot`(): Unit = runBlocking {
        val pushes = stubJapan()
        coEvery { channelDao.get(3L, GAME_ID, FILE_ID, "default") } returns
            SnapshotChannelEntity(3L, GAME_ID, "default", CHANNEL, FILE_ID, 41, "d", "content-a", "identity-a", 0)
        coEvery { channelDao.get(3L, GAME_ID, JAPAN.romFileId, "default") } returns
            SnapshotChannelEntity(3L, GAME_ID, "default", JAPAN_CHANNEL, JAPAN.romFileId, 51, "d", "older-jp", "older-jp", 0)
        coEvery { api.listChannels(listOf(FILE_ID)) } returns channelsOf(listOf(snapshot(41, "content-a")))
        coEvery { api.listChannels(listOf(JAPAN.romFileId)) } returns Response.success(
            listOf(RomMChannel(JAPAN_CHANNEL, "default", currentSnapshotId = 51, romFileId = JAPAN.romFileId, current = snapshot(51, "older-jp")))
        )

        assertEquals(SnapshotSyncResult.UpToDate, engine.sync(GAME_ID, EMULATOR, null))
        assertEquals(SnapshotSyncResult.Pushed(52), engine.sync(JAPAN, EMULATOR, null))

        val manifest = manifestOf(pushes.single())
        assertEquals(JAPAN.romFileId, manifest.getLong("rom_file_id"))
        assertEquals(JAPAN_CHANNEL, manifest.getString("channel_id"))
        assertEquals(51L, manifest.getLong("expected_current_id"))
        assertEquals("content-jp", manifest.getJSONObject("save").getString("hash"))
        assertEquals(JAPAN.romFileId, stored.captured.romFileId)
        assertEquals(52L, stored.captured.heldSnapshotId)
        coVerify(exactly = 1) { channelDao.upsert(any()) }
        coVerify(exactly = 1) { saveSyncDao.markInStep(GAME_ID, JAPAN.romFileId, EMULATOR, "autosave", 3L, any()) }
        coVerify(exactly = 1) { saveSyncDao.markInStep(GAME_ID, 0L, EMULATOR, "autosave", 3L, any()) }
    }

    @Test
    fun `a version's first save starts its empty channel`(): Unit = runBlocking {
        val pushes = stubJapan()
        coEvery { channelDao.get(3L, GAME_ID, JAPAN.romFileId, "default") } returns null
        coEvery { api.listChannels(listOf(JAPAN.romFileId)) } returns Response.success(emptyList())

        assertEquals(SnapshotSyncResult.Pushed(52), engine.sync(JAPAN, EMULATOR, null, pushesStates = false))

        val manifest = manifestOf(pushes.single())
        assertEquals(JAPAN.romFileId, manifest.getLong("rom_file_id"))
        assertEquals("default", manifest.getString("label"))
        assertTrue(manifest.isNull("expected_current_id"))
    }

    @Test
    fun `a version's save that never met the server's asks which to keep`(): Unit = runBlocking {
        val pushes = stubJapan()
        coEvery { channelDao.get(3L, GAME_ID, JAPAN.romFileId, "default") } returns null
        coEvery { api.listChannels(listOf(JAPAN.romFileId)) } returns Response.success(
            listOf(RomMChannel(JAPAN_CHANNEL, "default", currentSnapshotId = 51, romFileId = JAPAN.romFileId, current = snapshot(51, "older-jp")))
        )

        val result = engine.sync(JAPAN, EMULATOR, null, pushesStates = false)

        assertEquals(51L, (result as SnapshotSyncResult.Conflict).currentId)
        assertTrue(pushes.isEmpty())
    }

    @Test
    fun `a version whose file left RomM syncs nowhere instead of reading as no connection`(): Unit = runBlocking {
        stubJapan()
        val rom = mockk<RomMRom>()
        every { rom.files } returns listOf(RomMRomFile(FILE_ID, ROMM_ID, "Lunar (USA).cue", "p", 1L, "p/Lunar (USA).cue"))
        coEvery { api.getRom(ROMM_ID) } returns Response.success(rom)

        assertEquals(SnapshotSyncResult.NotEligible, engine.sync(JAPAN, EMULATOR, null, pushesStates = false))
    }

    @Test
    fun `a version RomM doesn't have asks the server for nothing`(): Unit = runBlocking {
        val unlisted = com.nendo.argosy.data.sync.SaveVersion(GAME_ID, -12L)

        assertFalse(engine.isEligible(unlisted))
        assertEquals(SnapshotSyncResult.NotEligible, engine.sync(unlisted, EMULATOR, null))

        coVerify(exactly = 0) { api.getRom(any()) }
        coVerify(exactly = 0) { api.pushSnapshot(any(), any()) }
    }

    @Test
    fun `a save refused as too large under the old main file is still sent for the new one`(): Unit = runBlocking {
        stubDirtyDefaultChannel()
        coEvery { gameDao.getById(GAME_ID) } returns game.copy(mainRomFileId = FILE_ID)
        coEvery { prefs.tooLargeSaveHash(JAPAN) } returns "content-a"

        assertEquals(SnapshotSyncResult.Pushed(42), engine.sync(GAME_ID, EMULATOR, null))
    }

    @Test
    fun `a picture taken before the main file was known never travels with a known main file's save`(): Unit = runBlocking {
        val pushes = stubDirtyDefaultChannel()
        val old = tempDir.newFile("old.jpg").apply { writeBytes(byteArrayOf(1)) }
        coEvery { gameDao.getById(GAME_ID) } returns game.copy(mainRomFileId = FILE_ID)
        every { screenshots.recentFor(MAIN, any()) } returns old

        engine.sync(GAME_ID, EMULATOR, null)

        assertEquals(listOf("manifest", "save"), partNames(pushes.single()))
        assertTrue(old.exists())
    }

    private companion object {
        const val GAME_ID = 5L
        val MAIN = com.nendo.argosy.data.sync.SaveVersionKeys.mainOf(GAME_ID)
        val MAIN_FILE_VERSION = com.nendo.argosy.data.sync.SaveVersion(GAME_ID, 99L)
        val JAPAN = com.nendo.argosy.data.sync.SaveVersion(GAME_ID, 150L)
        const val JAPAN_CHANNEL = "0192f1c4-0000-7000-8000-00000000000a"
        const val TOO_LARGE_TITLE = 0x7f0e0001
        const val TOO_LARGE_SUBTITLE = 0x7f0e0002
        const val ROMM_ID = 70L
        const val FILE_ID = 99L
        const val DEVICE = "d-7f3a"
        const val EMULATOR = "argosy"
        const val CHANNEL = "0192f1c4-0000-7000-8000-000000000000"
    }
}
