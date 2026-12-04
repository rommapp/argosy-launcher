package com.nendo.argosy.domain.usecase.game

import com.nendo.argosy.data.emulator.PeanutsBuilds
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.GameFileDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.GameFileEntity
import com.nendo.argosy.data.local.entity.RomPathOwnerRow
import com.nendo.argosy.data.model.GameSource
import io.mockk.coEvery
import io.mockk.coVerify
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

class RemoveOriginalDumpUseCaseTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val gameDao = mockk<GameDao>(relaxed = true)
    private val gameFileDao = mockk<GameFileDao>(relaxed = true)
    private val peanutsBuilds = mockk<PeanutsBuilds>(relaxed = true)
    private lateinit var dump: File
    private lateinit var build: File

    private val useCase by lazy {
        RemoveOriginalDumpUseCase(
            gameDao = gameDao,
            gameFileDao = gameFileDao,
            orphanedFileDao = mockk(relaxed = true),
            peanutsBuilds = peanutsBuilds,
            attributionRepository = mockk(relaxed = true)
        )
    }

    @Before
    fun setUp() {
        dump = File(temp.root, "switch/Zelda/Zelda.nsz").apply { parentFile?.mkdirs(); writeText("dump") }
        build = File(temp.root, "switch/Zelda/Zelda/Zelda.nup").apply { parentFile?.mkdirs(); writeText("build") }
        coEvery { gameDao.getAllRomPathOwners() } returns emptyList()
        coEvery { peanutsBuilds.buildFilesFor(any()) } returns listOf(build)
        coEvery { gameFileDao.getFilesForGame(any()) } returns emptyList()
    }

    @Test
    fun `a local game loses only its dump and points at its build`() = runTest {
        coEvery { gameDao.getById(1L) } returns game(GameSource.LOCAL_ONLY)

        assertEquals(RemoveOriginalResult.REMOVED, useCase(1L))

        assertFalse(dump.exists())
        assertTrue(build.exists())
        coVerify(exactly = 1) { gameDao.relocateLocalPath(1L, build.absolutePath) }
        coVerify(exactly = 0) { gameDao.clearLocalPath(any()) }
    }

    @Test
    fun `a RomM game drops its file pointer and keeps its build`() = runTest {
        coEvery { gameDao.getById(1L) } returns game(GameSource.ROMM_SYNCED)
        coEvery { gameFileDao.getFilesForGame(1L) } returns listOf(
            GameFileEntity(
                id = 9L,
                gameId = 1L,
                fileName = dump.name,
                filePath = dump.name,
                category = "game",
                fileSize = 4L,
                localPath = dump.absolutePath
            )
        )

        assertEquals(RemoveOriginalResult.REMOVED, useCase(1L))

        assertFalse(dump.exists())
        assertTrue(build.exists())
        coVerify(exactly = 1) { gameDao.clearLocalPath(1L) }
        coVerify(exactly = 1) { gameFileDao.clearLocalPath(9L) }
        coVerify(exactly = 0) { gameDao.relocateLocalPath(any(), any()) }
    }

    @Test
    fun `a dump another game points at is kept`() = runTest {
        coEvery { gameDao.getById(1L) } returns game(GameSource.LOCAL_ONLY)
        coEvery { gameDao.getAllRomPathOwners() } returns listOf(RomPathOwnerRow(2L, dump.absolutePath))

        assertEquals(RemoveOriginalResult.SHARED, useCase(1L))

        assertTrue(dump.exists())
        coVerify(exactly = 0) { gameDao.relocateLocalPath(any(), any()) }
    }

    @Test
    fun `a game with no build keeps its dump`() = runTest {
        coEvery { gameDao.getById(1L) } returns game(GameSource.LOCAL_ONLY)
        coEvery { peanutsBuilds.buildFilesFor(any()) } returns emptyList()

        assertEquals(RemoveOriginalResult.NOT_BUILT, useCase(1L))

        assertTrue(dump.exists())
    }

    @Test
    fun `a game whose file is already its build has nothing to remove`() = runTest {
        coEvery { gameDao.getById(1L) } returns game(GameSource.LOCAL_ONLY).copy(localPath = build.absolutePath)

        assertEquals(RemoveOriginalResult.NOT_BUILT, useCase(1L))

        assertTrue(build.exists())
    }

    private fun game(source: GameSource) = GameEntity(
        id = 1L,
        platformId = 1L,
        platformSlug = "switch",
        title = "Zelda",
        sortTitle = "zelda",
        localPath = dump.absolutePath,
        rommId = if (source == GameSource.LOCAL_ONLY) null else 10L,
        igdbId = null,
        source = source,
        titleId = "01007EF00011E000",
        playableInPeanuts = true
    )
}
