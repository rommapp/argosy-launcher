package com.nendo.argosy.data.repository

import com.nendo.argosy.data.emulator.EmulatorResolver
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.model.GameSource
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class SaveSyncApiClientTest {

    private lateinit var emulatorResolver: EmulatorResolver
    private lateinit var client: SaveSyncApiClient

    private val game = GameEntity(
        id = 1L,
        platformId = 10L,
        platformSlug = "psx",
        title = "Game",
        sortTitle = "game",
        localPath = null,
        rommId = null,
        igdbId = null,
        source = GameSource.LOCAL_ONLY
    )

    @Before
    fun setup() {
        emulatorResolver = mockk(relaxed = true)
        client = clientWith(com.nendo.argosy.data.sync.fixtures.mainVersionFiles(mockk(relaxed = true)))
        coEvery { emulatorResolver.getPreferredEmulatorId("psx") } returns "retroarch"
    }

    private fun clientWith(versionFiles: com.nendo.argosy.data.sync.VersionFileResolver) = SaveSyncApiClient(
        saveSyncDao = mockk(relaxed = true),
        emulatorConfigDao = mockk(relaxed = true),
        emulatorResolver = emulatorResolver,
        builtinCoreResolver = mockk(relaxed = true),
        gameDao = mockk(relaxed = true),
        savePathResolver = mockk(relaxed = true),
        fal = mockk(relaxed = true),
        switchSaveHandler = mockk(relaxed = true),
        gciSaveHandler = mockk(relaxed = true),
        saveHandlerRegistry = mockk(relaxed = true),
        conflictDetector = mockk(relaxed = true),
        saveUploader = mockk(relaxed = true),
        saveDownloader = mockk(relaxed = true),
        syncPreferencesRepository = mockk(relaxed = true),
        snapshotRouter = mockk(relaxed = true),
        versionFiles = versionFiles
    )

    @Test
    fun `the game's server saves are listed for the main file and never for another version`() = runTest {
        val french = com.nendo.argosy.data.sync.SaveVersion(1L, 62L)
        val gameDao = mockk<com.nendo.argosy.data.local.dao.GameDao> { coEvery { getById(1L) } returns game }
        val api = mockk<com.nendo.argosy.data.remote.romm.RomMApi> {
            coEvery { getSavesByRomWithDevice(5L, "d-1") } returns retrofit2.Response.success(emptyList())
        }
        val account = com.nendo.argosy.data.remote.romm.AccountApi(1L, 3L, api, "d-1", "https://romm.example")
        val client = clientWith(
            com.nendo.argosy.data.sync.fixtures.versionFilesWith(gameDao, french, "/roms/Game (France).chd")
        )

        val refused = runCatching { client.checkSavesForGame(french, 5L, account) }.exceptionOrNull()
        assertEquals(SaveInventoryUnavailableException::class.java, refused?.javaClass)
        coVerify(exactly = 0) { api.getSavesByRomWithDevice(any(), any()) }

        client.checkSavesForGame(com.nendo.argosy.data.sync.SaveVersionKeys.mainOf(1L), 5L, account)
        coVerify(exactly = 1) { api.getSavesByRomWithDevice(5L, "d-1") }
    }

    @Test
    fun `a launch package that names a known emulator resolves to that emulator`() = runTest {
        coEvery { emulatorResolver.getEmulatorPackageForGame(1L, 10L, "psx") } returns "com.github.stenzek.duckstation"
        every { emulatorResolver.resolveEmulatorId("com.github.stenzek.duckstation") } returns "duckstation"

        assertEquals("duckstation", client.resolveEmulatorForGame(game))
    }

    @Test
    fun `an ad-hoc launch package resolves to no emulator and never borrows the preferred one`() = runTest {
        coEvery { emulatorResolver.getEmulatorPackageForGame(1L, 10L, "psx") } returns "com.custom.emulator"
        every { emulatorResolver.resolveEmulatorId("com.custom.emulator") } returns null

        assertNull(client.resolveEmulatorForGame(game))
        coVerify(exactly = 0) { emulatorResolver.getPreferredEmulatorId(any()) }
    }

    @Test
    fun `a game with no launch package falls back to the platform's preferred emulator`() = runTest {
        coEvery { emulatorResolver.getEmulatorPackageForGame(1L, 10L, "psx") } returns null

        assertEquals("retroarch", client.resolveEmulatorForGame(game))
    }
}
