package com.nendo.argosy.domain.usecase

import com.nendo.argosy.data.local.ALauncherDatabase
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.RomPathOwnerRow
import com.nendo.argosy.data.model.FileOrigin
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.remote.romm.inlineTransactionDatabase
import com.nendo.argosy.data.repository.GameRepository
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PurgePlatformUseCaseTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val gameDao = mockk<GameDao>(relaxed = true)
    private val gameRepository = mockk<GameRepository>(relaxed = true)
    private val database: ALauncherDatabase = inlineTransactionDatabase()
    private lateinit var platformFolder: File
    private lateinit var useCase: PurgePlatformUseCase

    @Before
    fun setUp() {
        platformFolder = tempFolder.newFolder("roms", "nes")
        coEvery { gameDao.getAllRomPathOwners() } returns emptyList()
        useCase = PurgePlatformUseCase(
            gameDao = gameDao,
            platformDao = mockk(relaxed = true),
            gameRepository = gameRepository,
            saveCacheDao = mockk(relaxed = true),
            stateCacheDao = mockk(relaxed = true),
            stateOwnershipDao = mockk(relaxed = true),
            stateTombstoneDao = mockk(relaxed = true),
            saveSyncDao = mockk(relaxed = true),
            attributionRepository = mockk(relaxed = true),
            syncPreferencesRepository = mockk(relaxed = true),
            database = database
        )
    }

    @Test
    fun `purge keeps local library files and deletes RomM files whatever their recorded origin`() = runTest {
        val local = rom("Local.nes")
        val downloaded = rom("Downloaded.nes")
        val oldDownload = rom("Old Download.nes")
        coEvery { gameRepository.getGamesWithLocalPathsForPlatform(1L) } returns listOf(
            game(1L, local, FileOrigin.ADOPTED, GameSource.LOCAL_ONLY),
            game(2L, downloaded, FileOrigin.ROMM_DOWNLOAD),
            game(3L, oldDownload, FileOrigin.ADOPTED)
        )

        val result = useCase(1L)

        assertTrue(local.exists())
        assertFalse(downloaded.exists())
        assertFalse(oldDownload.exists())
        assertEquals(2, result.filesDeleted)
    }

    @Test
    fun `purge keeps a downloaded file a game it does not remove still uses`() = runTest {
        val shared = rom("Shared.nes")
        coEvery { gameRepository.getGamesWithLocalPathsForPlatform(1L) } returns listOf(
            game(1L, shared, FileOrigin.ROMM_DOWNLOAD)
        )
        coEvery { gameDao.getAllRomPathOwners() } returns listOf(
            RomPathOwnerRow(1L, shared.absolutePath),
            RomPathOwnerRow(42L, shared.absolutePath)
        )

        useCase(1L)

        assertTrue(shared.exists())
    }

    private fun rom(name: String): File = File(platformFolder, name).apply { writeText("rom") }

    private fun game(
        id: Long,
        file: File,
        origin: FileOrigin,
        source: GameSource = GameSource.ROMM_SYNCED
    ) = GameEntity(
        id = id,
        platformId = 1L,
        platformSlug = "nes",
        title = "Game $id",
        sortTitle = "game $id",
        localPath = file.absolutePath,
        fileOrigin = origin,
        rommId = 100L + id,
        igdbId = null,
        source = source
    )
}
