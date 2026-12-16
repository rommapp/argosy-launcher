package com.nendo.argosy.data.remote.romm

import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.PlatformDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.PlatformEntity
import com.nendo.argosy.data.model.FileOrigin
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.preferences.UserPreferences
import com.nendo.argosy.data.preferences.UserPreferencesRepository
import com.nendo.argosy.data.repository.GameUserOverlayWriter
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class RomMLibrarySyncLocalAdoptionTest {

    private val romId = 5314L
    private val localId = 98L
    private val twinId = 700L

    private lateinit var apiClient: RomMApiClient
    private lateinit var gameDao: GameDao
    private lateinit var service: RomMLibrarySyncService
    private val inserted = slot<GameEntity>()

    private fun rom() = RomMRom(
        id = romId,
        platformId = 10L,
        platformSlug = "snes",
        name = "Ogre Battle: The March of the Black Queen",
        fileName = "Ogre Battle (USA).sfc",
        fileSize = 2_097_152,
        sha1Hash = "9f3a"
    )

    private fun localGame(
        sha1: String? = "9f3a",
        path: String = "/storage/roms/snes/ogre.sfc",
        source: GameSource = GameSource.LOCAL_ONLY,
        title: String = "Ogre Battle"
    ) = GameEntity(
        id = localId,
        platformId = -1001L,
        platformSlug = "snes",
        title = title,
        sortTitle = title.lowercase(),
        localPath = path,
        fileOrigin = FileOrigin.ADOPTED,
        rommId = null,
        igdbId = null,
        source = source,
        sha1Hash = sha1,
        playCount = 4,
        playTimeMinutes = 310,
        isFavorite = true
    )

    private fun twin(playTimeMinutes: Int = 0) = GameEntity(
        id = twinId,
        platformId = 10L,
        platformSlug = "snes",
        title = "Ogre Battle: The March of the Black Queen",
        sortTitle = "ogre battle",
        localPath = null,
        rommId = romId,
        igdbId = null,
        source = GameSource.ROMM_REMOTE,
        playTimeMinutes = playTimeMinutes
    )

    private fun localLibrary(vararg games: GameEntity) {
        coEvery { gameDao.getBySource(GameSource.LOCAL_ONLY) } returns games.toList()
        games.forEach { game -> coEvery { gameDao.getById(game.id) } returns game }
    }

    @Before
    fun setup() {
        apiClient = mockk(relaxed = true)
        gameDao = mockk(relaxed = true)
        val platformDao = mockk<PlatformDao>(relaxed = true)
        val overlayWriter = mockk<GameUserOverlayWriter>(relaxed = true)
        val connectionManager = mockk<RomMConnectionManager>(relaxed = true)
        val preferencesRepository = mockk<UserPreferencesRepository>(relaxed = true)
        val preferences = mockk<UserPreferences>(relaxed = true)

        every { connectionManager.getApi() } returns mockk(relaxed = true)
        every { preferences.sync.boxArtCacheEnabled } returns false
        every { preferencesRepository.preferences } returns flowOf(preferences)
        coEvery { apiClient.getRom(romId) } returns RomMResult.Success(rom())
        every { apiClient.buildMediaUrl(any()) } returns null
        coEvery { platformDao.getById(10L) } returns mockk<PlatformEntity>(relaxed = true) {
            every { slug } returns "snes"
        }
        coEvery { overlayWriter.activeOwnerId() } returns null
        coEvery { gameDao.getByRommId(romId) } returns null
        coEvery { gameDao.insert(capture(inserted)) } returns 1L

        service = RomMLibrarySyncService(
            apiClient = apiClient,
            connectionManager = connectionManager,
            userPreferencesRepository = preferencesRepository,
            database = inlineTransactionDatabase(),
            gameDao = gameDao,
            homeTileDao = mockk(relaxed = true),
            gameDiscDao = mockk(relaxed = true),
            gameFileDao = mockk(relaxed = true),
            saveSyncDao = mockk(relaxed = true),
            saveCacheDao = mockk(relaxed = true),
            localRomFiles = mockk(relaxed = true),
            platformDao = platformDao,
            playSessionDao = mockk(relaxed = true),
            firmwareDao = mockk(relaxed = true),
            controllerMappingDao = mockk(relaxed = true),
            collectionDao = mockk(relaxed = true),
            imageCacheManager = mockk(relaxed = true),
            musicDirectoryManager = mockk(relaxed = true),
            gameFileSync = mockk(relaxed = true),
            biosRepository = mockk(relaxed = true),
            installedAppResolver = mockk(relaxed = true),
            gameRepository = mockk(relaxed = true),
            overlayWriter = overlayWriter,
            overlayDao = mockk(relaxed = true),
            visibilityService = mockk(relaxed = true),
            syncVirtualCollectionsUseCase = mockk(relaxed = true),
            fileAccessLayer = mockk(relaxed = true) { every { exists(any()) } returns true },
            androidGameScanner = mockk(relaxed = true),
            attributionRepository = mockk(relaxed = true),
            userRomsHiddenDao = mockk(relaxed = true),
            pendingSyncQueueDao = mockk(relaxed = true),
            siblingSplitRepair = mockk(relaxed = true),
            siblingConfigCarryOver = mockk(relaxed = true),
            siblingGroupRepository = mockk(relaxed = true),
            variantFileCleanup = mockk(relaxed = true),
            gameArtDao = mockk(relaxed = true),
            gameScreenshotDao = mockk(relaxed = true),
            steamLibrarySync = mockk(relaxed = true)
        )
    }

    @Test
    fun `a physical rom synced on its own is refused and writes no library row`() = runTest {
        coEvery { apiClient.getRom(romId) } returns RomMResult.Success(rom().copy(isPhysical = true))
        localLibrary(localGame())

        val result = service.syncSingleRom(romId)

        assertTrue("expected Error but got $result", result is RomMResult.Error)
        coVerify(exactly = 0) { gameDao.insert(any()) }
    }

    @Test
    fun `a rom matching a local game by hash becomes that game, keeping its id, file and history`() = runTest {
        localLibrary(localGame())

        service.syncSingleRom(romId)

        val game = inserted.captured
        assertEquals(localId, game.id)
        assertEquals(romId, game.rommId)
        assertEquals(GameSource.ROMM_SYNCED, game.source)
        assertEquals(10L, game.platformId)
        assertEquals("/storage/roms/snes/ogre.sfc", game.localPath)
        assertEquals(FileOrigin.ADOPTED, game.fileOrigin)
        assertEquals(310, game.playTimeMinutes)
        assertEquals(true, game.isFavorite)
        coVerify(exactly = 0) { gameDao.delete(any<Long>()) }
    }

    @Test
    fun `a bare remote listing of the same rom is removed before the local game takes the rom`() = runTest {
        localLibrary(localGame())
        coEvery { gameDao.getByRommId(romId) } returns twin()
        coEvery { gameDao.holdsUnmovedRows(twinId) } returns false

        service.syncSingleRom(romId)

        coVerifyOrder {
            gameDao.delete(twinId)
            gameDao.insert(match { it.id == localId && it.rommId == romId })
        }
    }

    @Test
    fun `the remote listing hands its collections, overlays and settings to the local game before it is removed`() = runTest {
        localLibrary(localGame())
        coEvery { gameDao.getByRommId(romId) } returns twin()
        coEvery { gameDao.holdsUnmovedRows(twinId) } returns false

        service.syncSingleRom(romId)

        coVerifyOrder {
            gameDao.moveChildRows(twinId, localId)
            gameDao.delete(twinId)
        }
    }

    @Test
    fun `a bare remote listing holding sessions, saves or queued work stays and the local game is left alone`() = runTest {
        localLibrary(localGame())
        coEvery { gameDao.getByRommId(romId) } returns twin()
        coEvery { gameDao.holdsUnmovedRows(twinId) } returns true

        service.syncSingleRom(romId)

        assertEquals(twinId, inserted.captured.id)
        coVerify(exactly = 0) { gameDao.delete(twinId) }
        coVerify(exactly = 0) { gameDao.moveChildRows(any(), any()) }
        coVerify(exactly = 0) { gameDao.insert(match { it.id == localId }) }
    }

    @Test
    fun `the linked local game is written with the user values merged in from the retired listing`() = runTest {
        localLibrary(localGame())
        coEvery { gameDao.getByRommId(romId) } returns twin()
        coEvery { gameDao.holdsUnmovedRows(twinId) } returns false
        var merged = false
        coEvery { gameDao.moveChildRows(twinId, localId) } answers { merged = true }
        coEvery { gameDao.getById(localId) } answers {
            if (merged) localGame().copy(userRating = 7, status = "PLAYING") else localGame()
        }

        service.syncSingleRom(romId)

        val game = inserted.captured
        assertEquals(localId, game.id)
        assertEquals(7, game.userRating)
        assertEquals("PLAYING", game.status)
        assertEquals(310, game.playTimeMinutes)
    }

    @Test
    fun `a remote listing with play history stays and the local game is left alone`() = runTest {
        localLibrary(localGame())
        coEvery { gameDao.getByRommId(romId) } returns twin(playTimeMinutes = 45)

        service.syncSingleRom(romId)

        assertEquals(twinId, inserted.captured.id)
        coVerify(exactly = 0) { gameDao.delete(any<Long>()) }
        coVerify(exactly = 0) { gameDao.moveChildRows(any(), any()) }
        coVerify(exactly = 0) { gameDao.insert(match { it.id == localId }) }
    }

    @Test
    fun `a local game already linked earlier in the pass is not linked twice`() = runTest {
        localLibrary(localGame())
        coEvery { gameDao.getById(localId) } returns localGame(source = GameSource.ROMM_SYNCED)

        service.syncSingleRom(romId)

        assertEquals(0L, inserted.captured.id)
    }

    @Test
    fun `a local game sharing only the title is not linked`() = runTest {
        localLibrary(localGame(sha1 = null, title = "Ogre Battle: The March of the Black Queen"))

        service.syncSingleRom(romId)

        assertEquals(0L, inserted.captured.id)
        coVerify(exactly = 0) { gameDao.insert(match { it.id == localId }) }
    }

    @Test
    fun `two local copies of the same rom with neither named like it link nothing`() = runTest {
        localLibrary(localGame(), localGame().copy(id = 99L, localPath = "/storage/roms/snes/backup/ogre.sfc"))

        service.syncSingleRom(romId)

        assertEquals(0L, inserted.captured.id)
    }
}
