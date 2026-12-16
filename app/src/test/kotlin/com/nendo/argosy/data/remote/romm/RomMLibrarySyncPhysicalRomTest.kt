package com.nendo.argosy.data.remote.romm

import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.HomeTileDao
import com.nendo.argosy.data.local.dao.PlatformDao
import com.nendo.argosy.data.local.dao.UserRomsHiddenDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.PlatformEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.preferences.SyncFilterPreferences
import com.nendo.argosy.data.preferences.UserPreferences
import com.nendo.argosy.data.preferences.UserPreferencesRepository
import com.nendo.argosy.data.repository.GameUserOverlayWriter
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import retrofit2.Response
import java.time.Instant

class RomMLibrarySyncPhysicalRomTest {

    private val since = Instant.parse("2026-09-20T12:00:00Z")
    private val romId = 42L
    private val remoteId = 7L
    private val steamId = 9L
    private val appId = 620L

    private lateinit var api: RomMApi
    private lateinit var gameDao: GameDao
    private lateinit var steamLibrarySync: RomMSteamLibrarySync
    private lateinit var userRomsHiddenDao: UserRomsHiddenDao
    private lateinit var homeTileDao: HomeTileDao
    private lateinit var service: RomMLibrarySyncService

    private fun physicalRom() = RomMRom(
        id = romId,
        platformId = 1L,
        platformSlug = "win",
        name = "Hades",
        steamId = appId,
        isPhysical = true
    )

    private fun remoteRow() = GameEntity(
        id = remoteId, platformId = 1L, platformSlug = "win", title = "Hades", sortTitle = "hades",
        localPath = null, rommId = romId, igdbId = null, source = GameSource.ROMM_REMOTE
    )

    private fun steamRow() = GameEntity(
        id = steamId, platformId = 2L, platformSlug = "steam", title = "Hades", sortTitle = "hades",
        localPath = null, rommId = null, igdbId = null, steamAppId = appId, source = GameSource.STEAM
    )

    private fun servesInPlatformPass() {
        coEvery { api.getRoms(any()) } returns
            Response.success(RomMRomPage(items = listOf(physicalRom()), total = 1))
    }

    @Before
    fun setup() {
        api = mockk(relaxed = true)
        gameDao = mockk(relaxed = true)
        steamLibrarySync = mockk(relaxed = true)
        userRomsHiddenDao = mockk(relaxed = true)
        homeTileDao = mockk(relaxed = true)
        val apiClient = mockk<RomMApiClient>(relaxed = true)
        val platformDao = mockk<PlatformDao>(relaxed = true)
        val connectionManager = mockk<RomMConnectionManager>(relaxed = true)
        val preferencesRepository = mockk<UserPreferencesRepository>(relaxed = true)
        val overlayWriter = mockk<GameUserOverlayWriter>(relaxed = true)
        val preferences = mockk<UserPreferences>(relaxed = true)

        every { connectionManager.getApi() } returns api
        every { preferences.sync.boxArtCacheEnabled } returns false
        every { preferences.sync.syncFilters } returns SyncFilterPreferences(deleteOrphans = false)
        every { preferencesRepository.preferences } returns flowOf(preferences)
        every {
            apiClient.buildRomsQueryParams(any(), any(), any(), any(), any(), any(), any(), any())
        } answers { callOriginal() }
        coEvery { api.getPlatforms() } returns
            Response.success(listOf(RomMPlatform(id = 1L, slug = "win", name = "PC", fsSlug = "win", romCount = 1)))
        coEvery { api.getRoms(any()) } returns Response.success(RomMRomPage(items = emptyList(), total = 0))
        coEvery { platformDao.getById(1L) } returns mockk<PlatformEntity>(relaxed = true) {
            every { slug } returns "win"
            every { syncEnabled } returns true
        }
        coEvery { overlayWriter.activeOwnerId() } returns OWNER
        coEvery { gameDao.getByRommId(romId) } returns remoteRow()
        coEvery { gameDao.getSteamGameByAppId(appId) } returns null
        coEvery { gameDao.ownsUserRows(remoteId) } returns false
        coEvery { gameDao.holdsUnmovedRows(remoteId) } returns false

        service = RomMLibrarySyncService(
            apiClient = apiClient,
            connectionManager = connectionManager,
            userPreferencesRepository = preferencesRepository,
            database = inlineTransactionDatabase(),
            gameDao = gameDao,
            homeTileDao = homeTileDao,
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
            gameRepository = dagger.Lazy { mockk(relaxed = true) },
            overlayWriter = overlayWriter,
            overlayDao = mockk(relaxed = true),
            visibilityService = mockk(relaxed = true),
            syncVirtualCollectionsUseCase = dagger.Lazy { mockk(relaxed = true) },
            fileAccessLayer = mockk(relaxed = true),
            androidGameScanner = dagger.Lazy { mockk(relaxed = true) },
            attributionRepository = mockk(relaxed = true),
            userRomsHiddenDao = userRomsHiddenDao,
            pendingSyncQueueDao = mockk(relaxed = true),
            siblingSplitRepair = mockk(relaxed = true),
            siblingConfigCarryOver = mockk(relaxed = true),
            siblingGroupRepository = mockk(relaxed = true),
            variantFileCleanup = mockk(relaxed = true),
            gameArtDao = mockk(relaxed = true),
            gameScreenshotDao = mockk(relaxed = true),
            steamLibrarySync = steamLibrarySync
        )
    }

    @Test
    fun `a physical rom's row hands its rows and hidden flag to the steam game before it is removed`() = runTest {
        servesInPlatformPass()
        coEvery { gameDao.getSteamGameByAppId(appId) } returns steamRow()

        service.syncLibraryChanges(since)

        coVerifyOrder {
            userRomsHiddenDao.inheritWhenAllHidden(steamId, listOf(remoteId), 1)
            gameDao.moveChildRows(remoteId, steamId)
            gameDao.delete(remoteId)
        }
        coVerify(exactly = 0) { gameDao.delete(steamId) }
    }

    @Test
    fun `the steam pass carries a physical rom's row to the steam game the same way`() = runTest {
        coEvery { steamLibrarySync.pull(api, OWNER) } returns listOf(physicalRom())
        coEvery { gameDao.getSteamGameByAppId(appId) } returns steamRow()

        service.syncLibraryChanges(since)

        coVerifyOrder {
            gameDao.moveChildRows(remoteId, steamId)
            gameDao.delete(remoteId)
        }
    }

    @Test
    fun `a physical rom's row with user data and no steam game is kept off the server`() = runTest {
        servesInPlatformPass()
        coEvery { gameDao.ownsUserRows(remoteId) } returns true

        service.syncLibraryChanges(since)

        coVerify(exactly = 0) { gameDao.delete(remoteId) }
        coVerify(exactly = 0) { gameDao.moveChildRows(any(), any()) }
        coVerify(exactly = 1) { gameDao.insert(match { it.id == remoteId && it.rommId == -remoteId }) }
    }

    @Test
    fun `a physical rom's row with sessions or saves stays even when a steam game exists`() = runTest {
        servesInPlatformPass()
        coEvery { gameDao.getSteamGameByAppId(appId) } returns steamRow()
        coEvery { gameDao.holdsUnmovedRows(remoteId) } returns true

        service.syncLibraryChanges(since)

        coVerify(exactly = 0) { gameDao.delete(remoteId) }
        coVerify(exactly = 0) { gameDao.moveChildRows(any(), any()) }
        coVerify(exactly = 1) { gameDao.insert(match { it.id == remoteId && it.rommId == -remoteId }) }
    }

    @Test
    fun `a bare physical rom's row with no steam game is removed`() = runTest {
        servesInPlatformPass()

        service.syncLibraryChanges(since)

        coVerify(exactly = 1) { gameDao.delete(remoteId) }
        coVerify(exactly = 0) { gameDao.moveChildRows(any(), any()) }
        coVerify(exactly = 0) { homeTileDao.deleteTilesForMissingGames() }
    }

    @Test
    fun `carrying a physical rom's row to its steam game leaves home tiles to the row move`() = runTest {
        coEvery { steamLibrarySync.pull(api, OWNER) } returns listOf(physicalRom())
        coEvery { gameDao.getSteamGameByAppId(appId) } returns steamRow()

        service.syncLibraryChanges(since)

        coVerify(exactly = 1) { gameDao.moveChildRows(remoteId, steamId) }
        coVerify(exactly = 0) { homeTileDao.deleteTilesForMissingGames() }
    }

    private companion object {
        const val OWNER = 5L
    }
}
