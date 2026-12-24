package com.nendo.argosy.domain.usecase.game

import com.nendo.argosy.data.download.DownloadManager
import com.nendo.argosy.data.emulator.PeanutsBuilds
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.GameFileDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.GameFileEntity
import com.nendo.argosy.data.local.entity.RomPathOwnerRow
import com.nendo.argosy.data.model.FileOrigin
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.music.MusicDirectoryManager
import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.data.repository.LocalGameRemover
import com.nendo.argosy.data.repository.SaveCacheManager
import com.nendo.argosy.data.repository.StateCacheManager
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DeleteGameUseCaseTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val gameDao = mockk<GameDao>(relaxed = true)
    private val gameFileDao = mockk<GameFileDao>(relaxed = true)
    private val gameRepository = mockk<GameRepository>(relaxed = true)
    private val musicDirectoryManager = mockk<MusicDirectoryManager>(relaxed = true)
    private val saveCacheManager = mockk<SaveCacheManager>(relaxed = true)
    private val stateCacheManager = mockk<StateCacheManager>(relaxed = true)
    private val localGameRemover = mockk<LocalGameRemover>(relaxed = true)
    private val peanutsBuilds = mockk<PeanutsBuilds>(relaxed = true)
    private val heldSnapshots = mockk<com.nendo.argosy.data.sync.snapshot.HeldSnapshots>(relaxed = true)
    private lateinit var platformFolder: File
    private lateinit var useCase: DeleteGameUseCase

    @Before
    fun setUp() {
        platformFolder = tempFolder.newFolder("roms", "nes")
        coEvery { gameRepository.getDownloadDirForPlatformId(any()) } returns platformFolder
        coEvery { musicDirectoryManager.resolveMusicDir() } returns tempFolder.newFolder("music")
        coEvery { gameDao.getAllRomPathOwners() } returns emptyList()
        useCase = DeleteGameUseCase(
            gameDao = gameDao,
            gameRepository = gameRepository,
            downloadManager = dagger.Lazy { mockk<DownloadManager>(relaxed = true) },
            gameFileDao = gameFileDao,
            gameDiscDao = mockk(relaxed = true),
            saveCacheManager = saveCacheManager,
            stateCacheManager = stateCacheManager,
            saveSyncDao = mockk(relaxed = true),
            pendingSyncQueueDao = mockk(relaxed = true),
            orphanedFileDao = mockk(relaxed = true),
            steamRepository = mockk(relaxed = true),
            payloadCodec = mockk(relaxed = true),
            musicDirectoryManager = musicDirectoryManager,
            attributionRepository = mockk(relaxed = true),
            localGameRemover = localGameRemover,
            peanutsBuilds = peanutsBuilds,
            heldSnapshots = heldSnapshots
        )
        coEvery { localGameRemover.removeLocalOnly(any()) } returns true
        coEvery { peanutsBuilds.keepsBuildsOnDelete(any()) } returns false
        coEvery { peanutsBuilds.buildFilesFor(any()) } returns emptyList()
    }

    @Test
    fun `progress is held while the game still has its path, and sent once the files are gone`() = runTest {
        val file = rom("Zelda.nes")
        val held = game(1L, file, FileOrigin.ROMM_DOWNLOAD)
        coEvery { gameDao.getById(1L) } returns held
        io.mockk.every { heldSnapshots.pushInBackground(1L) } answers { assertFalse(file.exists()) }

        assertTrue(useCase(1L))

        io.mockk.coVerifyOrder {
            heldSnapshots.hold(held)
            gameRepository.clearLocalPath(1L)
            heldSnapshots.pushInBackground(1L)
        }
    }

    @Test
    fun `deleting a built local Switch game deletes its own nup builds too`() = runTest {
        val dump = rom("Zelda/Zelda.nsz")
        val besideDump = rom("Zelda/Zelda/Zelda.nup")
        val inBuildFolder = File(tempFolder.newFolder("builds", "0100F2C0115B6000"), "Zelda.nup").apply { writeText("build") }
        coEvery { gameDao.getById(1L) } returns
            game(1L, dump, FileOrigin.ADOPTED, source = GameSource.LOCAL_ONLY, platformSlug = "switch")
                .copy(titleId = "0100F2C0115B6000", playableInPeanuts = true)
        coEvery { peanutsBuilds.buildFilesFor(any()) } returns listOf(besideDump, inBuildFolder)

        assertTrue(useCase(1L))

        assertFalse(dump.exists())
        assertFalse(besideDump.exists())
        assertFalse(inBuildFolder.exists())
        coVerify(exactly = 1) { localGameRemover.removeLocalOnly(1L) }
    }

    @Test
    fun `deleting a local game whose file is its nup deletes the nup`() = runTest {
        val build = rom("Zelda/Zelda.nup")
        coEvery { gameDao.getById(1L) } returns
            game(1L, build, FileOrigin.ADOPTED, source = GameSource.LOCAL_ONLY, platformSlug = "switch")
                .copy(titleId = "0100F2C0115B6000", playableInPeanuts = true)
        coEvery { peanutsBuilds.buildFilesFor(any()) } returns listOf(build)

        assertTrue(useCase(1L))

        assertFalse(build.exists())
    }

    @Test
    fun `deleting the download of a built RomM Switch game keeps its nup`() = runTest {
        val dump = rom("Zelda/Zelda.nsp")
        val build = rom("Zelda/Zelda/Zelda.nup")
        coEvery { gameDao.getById(1L) } returns
            game(1L, dump, FileOrigin.ROMM_DOWNLOAD, platformSlug = "switch")
                .copy(titleId = "0100F2C0115B6000", playableInPeanuts = true)
        coEvery { peanutsBuilds.keepsBuildsOnDelete(any()) } returns true

        assertTrue(useCase(1L))

        assertFalse(dump.exists())
        assertTrue(build.exists())
        coVerify(exactly = 0) { peanutsBuilds.buildFilesFor(any()) }
    }

    @Test
    fun `deleting a game in a shared subfolder leaves the other games in it`() = runTest {
        val mine = rom("Hacks/Mine.nes")
        val sibling = rom("Hacks/Sibling.nes")
        coEvery { gameDao.getById(1L) } returns game(1L, mine, FileOrigin.ROMM_DOWNLOAD)
        coEvery { gameDao.getAllRomPathOwners() } returns listOf(RomPathOwnerRow(2L, sibling.absolutePath))

        assertTrue(useCase(1L))

        assertFalse(mine.exists())
        assertTrue(sibling.exists())
    }

    @Test
    fun `deleting a local game deletes its own file and removes its row`() = runTest {
        val local = rom("Local.nes")
        coEvery { gameDao.getById(1L) } returns
            game(1L, local, FileOrigin.ADOPTED, source = GameSource.LOCAL_ONLY)

        assertTrue(useCase(1L))

        assertFalse(local.exists())
        coVerify(exactly = 1) { localGameRemover.removeLocalOnly(1L) }
    }

    @Test
    fun `deleting a local game keeps the other files in its subfolder`() = runTest {
        val local = rom("Hacks/Local.nes")
        val sibling = rom("Hacks/Sibling.nes")
        val unlisted = rom("Hacks/readme.txt")
        coEvery { gameDao.getById(1L) } returns
            game(1L, local, FileOrigin.ADOPTED, source = GameSource.LOCAL_ONLY)
        coEvery { gameDao.getAllRomPathOwners() } returns listOf(RomPathOwnerRow(2L, sibling.absolutePath))

        assertTrue(useCase(1L))

        assertFalse(local.exists())
        assertTrue(sibling.exists())
        assertTrue(unlisted.exists())
    }

    @Test
    fun `deleting a local game keeps a file another game references`() = runTest {
        val shared = File(tempFolder.newFolder("elsewhere"), "Shared.nes").apply { writeText("rom") }
        coEvery { gameDao.getById(1L) } returns
            game(1L, shared, FileOrigin.ADOPTED, source = GameSource.LOCAL_ONLY)
        coEvery { gameDao.getAllRomPathOwners() } returns listOf(RomPathOwnerRow(4L, shared.absolutePath))

        assertTrue(useCase(1L))

        assertTrue(shared.exists())
        coVerify(exactly = 1) { localGameRemover.removeLocalOnly(1L) }
    }

    @Test
    fun `deleting a local game leaves its cached saves and states alone`() = runTest {
        val local = rom("Local.nes")
        coEvery { gameDao.getById(1L) } returns
            game(1L, local, FileOrigin.ADOPTED, source = GameSource.LOCAL_ONLY)

        assertTrue(useCase(1L))

        coVerify(exactly = 0) { saveCacheManager.deleteServerHeldCachesForGame(any()) }
        coVerify(exactly = 0) { stateCacheManager.deleteServerHeldStatesForGame(any()) }
    }

    @Test
    fun `deleting a RomM game never removes its row`() = runTest {
        val downloaded = rom("Downloaded.nes")
        coEvery { gameDao.getById(1L) } returns game(1L, downloaded, FileOrigin.ROMM_DOWNLOAD)

        assertTrue(useCase(1L))

        assertFalse(downloaded.exists())
        coVerify(exactly = 0) { localGameRemover.removeLocalOnly(any()) }
        coVerify(exactly = 1) { saveCacheManager.deleteServerHeldCachesForGame(1L) }
    }

    @Test
    fun `a RomM game from before download origins were recorded is still deleted`() = runTest {
        val oldDownload = rom("Old Download/Old Download.nes")
        coEvery { gameDao.getById(1L) } returns game(1L, oldDownload, FileOrigin.ADOPTED)

        assertTrue(useCase(1L))

        assertFalse(oldDownload.exists())
        assertFalse(oldDownload.parentFile!!.exists())
    }

    @Test
    fun `a downloaded game in its own folder is deleted with the folder`() = runTest {
        val downloaded = rom("Downloaded/Downloaded.nes")
        coEvery { gameDao.getById(1L) } returns game(1L, downloaded, FileOrigin.ROMM_DOWNLOAD)

        assertTrue(useCase(1L))

        assertFalse(downloaded.exists())
        assertFalse(downloaded.parentFile!!.exists())
    }

    @Test
    fun `a folder holding a file no game lists is not deleted whole`() = runTest {
        val downloaded = rom("Mixed/Downloaded.nes")
        val userFile = rom("Mixed/notes.txt")
        coEvery { gameDao.getById(1L) } returns game(1L, downloaded, FileOrigin.ROMM_DOWNLOAD)

        assertTrue(useCase(1L))

        assertFalse(downloaded.exists())
        assertTrue(userFile.exists())
    }

    @Test
    fun `a downloaded file another game also points at is kept`() = runTest {
        val shared = rom("Shared.nes")
        coEvery { gameDao.getById(1L) } returns game(1L, shared, FileOrigin.ROMM_DOWNLOAD)
        coEvery { gameDao.getAllRomPathOwners() } returns listOf(
            RomPathOwnerRow(1L, shared.absolutePath),
            RomPathOwnerRow(3L, shared.absolutePath)
        )

        assertTrue(useCase(1L))

        assertTrue(shared.exists())
    }

    @Test
    fun `a game with only other versions on the device deletes every one of them`() = runTest {
        val japan = rom("Zelda (Japan).nes")
        val europe = rom("Zelda (Europe).nes")
        val someoneElses = rom("Metroid.nes")
        coEvery { gameDao.getById(1L) } returns game(1L, rom("gone.nes"), FileOrigin.ROMM_DOWNLOAD).copy(localPath = null)
        coEvery { gameFileDao.getFilesForGame(1L) } returns listOf(versionRow(11L, japan), versionRow(12L, europe))

        assertTrue(useCase(1L))

        assertFalse(japan.exists())
        assertFalse(europe.exists())
        assertTrue(someoneElses.exists())
        coVerify { gameFileDao.clearLocalPathsByGameIdExcludingPrefix(1L, any()) }
    }

    @Test
    fun `a game with nothing on the device has nothing to delete`() = runTest {
        coEvery { gameDao.getById(1L) } returns game(1L, rom("gone.nes"), FileOrigin.ROMM_DOWNLOAD).copy(localPath = null)
        coEvery { gameFileDao.getFilesForGame(1L) } returns listOf(versionRow(11L, rom("a.nes")).copy(localPath = null))

        assertFalse(useCase(1L))
    }

    private fun versionRow(id: Long, file: File) = GameFileEntity(
        id = id, gameId = 1L, rommFileId = id, fileName = file.name, filePath = "p",
        category = "game", fileSize = 1L, localPath = file.absolutePath, isLaunchTarget = true
    )

    private fun rom(relative: String): File =
        File(platformFolder, relative).apply {
            parentFile?.mkdirs()
            writeText("rom")
        }

    private fun game(
        id: Long,
        file: File,
        origin: FileOrigin,
        source: GameSource = GameSource.ROMM_SYNCED,
        platformSlug: String = "nes"
    ) = GameEntity(
        id = id,
        platformId = 1L,
        platformSlug = platformSlug,
        title = "Game $id",
        sortTitle = "game $id",
        localPath = file.absolutePath,
        fileOrigin = origin,
        rommId = 100L + id,
        igdbId = null,
        source = source
    )
}
