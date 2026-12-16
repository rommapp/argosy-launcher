package com.nendo.argosy.data.repository

import android.content.Context
import android.os.Environment
import com.nendo.argosy.data.emulator.PeanutsBuilds
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.PlatformDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.PlatformEntity
import com.nendo.argosy.data.local.entity.RomPathOwnerRow
import com.nendo.argosy.data.model.FileOrigin
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.platform.PlatformFolderResolver
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class GameRepositoryOwnershipTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val gameDao = mockk<GameDao>(relaxed = true)
    private val platformDao = mockk<PlatformDao>(relaxed = true)
    private val folders = mockk<PlatformFolderResolver>(relaxed = true)
    private lateinit var platformFolder: File
    private lateinit var repository: GameRepository

    private val nes = PlatformEntity(
        id = 1L,
        slug = "nes",
        fsSlug = null,
        name = "NES",
        shortName = "NES",
        romExtensions = "nes"
    )

    @Before
    fun setUp() {
        mockkStatic(Environment::class)
        every { Environment.getExternalStorageState() } returns Environment.MEDIA_MOUNTED

        platformFolder = tempFolder.newFolder("roms", "nes")
        coEvery { platformDao.getById(nes.id) } returns nes
        coEvery { folders.storageBase() } returns platformFolder.parentFile
        coEvery { folders.romRootsForPlatform(nes.id, any()) } returns listOf(platformFolder)
        coEvery { folders.downloadDirForPlatform(nes.id, any()) } returns platformFolder
        coEvery { gameDao.getAllRomPathOwners() } returns emptyList()

        repository = GameRepository(
            context = mockk<Context>(relaxed = true),
            gameDao = gameDao,
            userRomsHiddenDao = mockk(relaxed = true),
            gameDiscDao = mockk(relaxed = true),
            gameFileDao = mockk(relaxed = true),
            platformDao = platformDao,
            romMRepository = mockk(relaxed = true),
            overlayWriter = mockk(relaxed = true),
            storagePreferencesRepository = mockk(relaxed = true),
            fileAccessLayer = mockk(relaxed = true),
            volumeHealth = mockk(relaxed = true),
            attributionRepository = mockk(relaxed = true),
            gameArtDao = mockk(relaxed = true),
            gameScreenshotDao = mockk(relaxed = true),
            platformFolderResolver = folders,
            gameChangeDao = mockk(relaxed = true),
            peanutsBuilds = dagger.Lazy { mockk<PeanutsBuilds>(relaxed = true) }
        )
    }

    @After
    fun tearDown() {
        unmockkStatic(Environment::class)
    }

    @Test
    fun `discovery refuses a file a game on another platform already owns`() = runTest {
        val file = File(platformFolder, "Game.nes").apply { writeText("rom") }
        coEvery { gameDao.getGamesWithRommIdButNoPathByPlatform(nes.id) } returns
            listOf(game(1L, localPath = null, origin = FileOrigin.ADOPTED))
        coEvery { gameDao.getAllRomPathOwners() } returns listOf(RomPathOwnerRow(99L, file.absolutePath))

        assertEquals(0, repository.discoverLocalFilesForPlatform(nes.id))

        coVerify(exactly = 0) { gameDao.updateLocalPath(1L, any(), any(), any(), any()) }
    }

    @Test
    fun `discovery claims a file nobody owns`() = runTest {
        val file = File(platformFolder, "Game.nes").apply { writeText("rom") }
        coEvery { gameDao.getGamesWithRommIdButNoPathByPlatform(nes.id) } returns
            listOf(game(1L, localPath = null, origin = FileOrigin.ADOPTED))

        assertEquals(1, repository.discoverLocalFilesForPlatform(nes.id))

        coVerify { gameDao.updateLocalPath(1L, file.absolutePath, GameSource.ROMM_SYNCED, FileOrigin.ADOPTED, any()) }
    }

    @Test
    fun `removing a platform's local files keeps local library files and deletes RomM ones`() = runTest {
        val local = File(platformFolder, "Local.nes").apply { writeText("rom") }
        val oldDownload = File(platformFolder, "Old Download.nes").apply { writeText("rom") }
        coEvery { gameDao.getDownloadedByPlatform(nes.id) } returns listOf(
            game(1L, local.absolutePath, FileOrigin.ADOPTED, GameSource.LOCAL_ONLY),
            game(2L, oldDownload.absolutePath, FileOrigin.ADOPTED)
        )

        assertEquals(1, repository.deleteLocalFilesForPlatform(nes.id))

        assertTrue(local.exists())
        assertFalse(oldDownload.exists())
        coVerify(exactly = 0) { gameDao.clearLocalPath(1L) }
    }

    private fun game(
        id: Long,
        localPath: String?,
        origin: FileOrigin,
        source: GameSource = GameSource.ROMM_SYNCED
    ) = GameEntity(
        id = id,
        platformId = nes.id,
        platformSlug = "nes",
        title = "Game",
        sortTitle = "game",
        localPath = localPath,
        fileOrigin = origin,
        rommId = 100L + id,
        rommFileName = "Game.nes",
        igdbId = null,
        source = source
    )
}
