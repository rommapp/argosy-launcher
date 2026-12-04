package com.nendo.argosy.data.download

import com.nendo.argosy.data.local.dao.DownloadQueueDao
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.GameFileDao
import com.nendo.argosy.data.local.entity.DownloadQueueEntity
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.RomPathOwnerRow
import com.nendo.argosy.data.model.FileOrigin
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.platform.PlatformFolderResolver
import com.nendo.argosy.data.storage.GamePathRewriter
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class GameFolderTriageTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val gameDao: GameDao = mockk()
    private val gameFileDao: GameFileDao = mockk()
    private val downloadQueueDao: DownloadQueueDao = mockk()
    private val platformFolderResolver: PlatformFolderResolver = mockk()
    private val pathRewriter: GamePathRewriter = mockk()
    private val triage = GameFolderTriage(gameDao, gameFileDao, downloadQueueDao, platformFolderResolver, pathRewriter)

    private lateinit var platformDir: File
    private val ownerRows = mutableListOf<RomPathOwnerRow>()

    @Before
    fun setUp() {
        platformDir = tempFolder.newFolder("switch")
        coEvery { gameFileDao.getFilesForGame(any()) } returns emptyList()
        coEvery { downloadQueueDao.getAllByGameId(any()) } returns emptyList()
        coEvery { gameDao.getAllRomPathOwners() } answers { ownerRows.toList() }
        coEvery { platformFolderResolver.isPlatformRoot(any(), any(), any()) } answers {
            firstArg<File>().canonicalFile == platformDir.canonicalFile
        }
        coEvery { pathRewriter.rewriteGameFolder(any(), any()) } just runs
    }

    @Test
    fun `a legacy folder is renamed to the peanuts name and its paths are rewritten`() = runTest {
        val legacy = folder(LEGACY_NAME)
        val rom = file(legacy, "Diablo III.nsp")
        stubGame(rom)

        assertEquals(FolderTriageOutcome.RENAMED, triage.conform(GAME_ID))

        val conformed = File(platformDir, PEANUTS_NAME)
        assertTrue(File(conformed, "Diablo III.nsp").isFile)
        assertFalse(legacy.exists())
        coVerify(exactly = 1) {
            pathRewriter.rewriteGameFolder(GAME_ID, listOf(legacy.absolutePath to conformed.absolutePath))
        }
    }

    @Test
    fun `a folder already named by the rule is left alone without touching the disk`() = runTest {
        val rom = file(folder(PEANUTS_NAME), "Diablo III.nsp")
        stubGame(rom)

        assertEquals(FolderTriageOutcome.UNCHANGED, triage.conform(GAME_ID))

        coVerify(exactly = 0) { platformFolderResolver.isPlatformRoot(any(), any(), any()) }
        coVerify(exactly = 0) { pathRewriter.rewriteGameFolder(any(), any()) }
    }

    @Test
    fun `a user library game is never moved`() = runTest {
        val legacy = folder(LEGACY_NAME)
        stubGame(file(legacy, "Diablo III.nsp"), source = GameSource.LOCAL_ONLY, origin = FileOrigin.ADOPTED)

        assertEquals(FolderTriageOutcome.UNCHANGED, triage.conform(GAME_ID))

        assertTrue(legacy.isDirectory)
    }

    @Test
    fun `an adopted file is never moved`() = runTest {
        val legacy = folder(LEGACY_NAME)
        stubGame(file(legacy, "Diablo III.nsp"), origin = FileOrigin.ADOPTED)

        assertEquals(FolderTriageOutcome.UNCHANGED, triage.conform(GAME_ID))

        assertTrue(legacy.isDirectory)
    }

    @Test
    fun `a taken target that is not a native build folder is left alone`() = runTest {
        val legacy = folder(LEGACY_NAME)
        val taken = file(folder(PEANUTS_NAME), "notes.txt")
        stubGame(file(legacy, "Diablo III.nsp"))

        assertEquals(FolderTriageOutcome.SKIPPED, triage.conform(GAME_ID))

        assertTrue(File(legacy, "Diablo III.nsp").isFile)
        assertTrue(taken.isFile)
        coVerify(exactly = 0) { pathRewriter.rewriteGameFolder(any(), any()) }
    }

    @Test
    fun `a folder holding another game's files is left alone`() = runTest {
        val legacy = folder(LEGACY_NAME)
        stubGame(file(legacy, "Diablo III.nsp"))
        ownerRows += RomPathOwnerRow(OTHER_GAME_ID, file(legacy, "Other.nsp").absolutePath)

        assertEquals(FolderTriageOutcome.SKIPPED, triage.conform(GAME_ID))

        assertTrue(legacy.isDirectory)
        assertFalse(File(platformDir, PEANUTS_NAME).exists())
    }

    @Test
    fun `a folder outside a platform folder is left alone`() = runTest {
        val elsewhere = tempFolder.newFolder("elsewhere", LEGACY_NAME)
        stubGame(file(elsewhere, "Diablo III.nsp"))

        assertEquals(FolderTriageOutcome.SKIPPED, triage.conform(GAME_ID))

        assertTrue(elsewhere.isDirectory)
    }

    @Test
    fun `a game with a download in flight is left alone`() = runTest {
        val legacy = folder(LEGACY_NAME)
        stubGame(file(legacy, "Diablo III.nsp"))
        coEvery { downloadQueueDao.getAllByGameId(GAME_ID) } returns listOf(queueRow(DownloadState.DOWNLOADING))

        assertEquals(FolderTriageOutcome.SKIPPED, triage.conform(GAME_ID))

        assertTrue(legacy.isDirectory)
    }

    @Test
    fun `a failed path rewrite renames the folder back`() = runTest {
        val legacy = folder(LEGACY_NAME)
        val rom = file(legacy, "Diablo III.nsp")
        stubGame(rom)
        coEvery { pathRewriter.rewriteGameFolder(any(), any()) } throws IOException("disk full")

        assertEquals(FolderTriageOutcome.SKIPPED, triage.conform(GAME_ID))

        assertTrue(rom.isFile)
        assertFalse(File(platformDir, PEANUTS_NAME).exists())
    }

    @Test
    fun `a playlist folder keeps its suffix and its playlist follows the new name`() = runTest {
        val legacy = folder("$LEGACY_NAME.m3u")
        file(legacy, "disc1.chd")
        val playlist = file(legacy, "$LEGACY_NAME.m3u")
        stubGame(playlist)

        assertEquals(FolderTriageOutcome.RENAMED, triage.conform(GAME_ID))

        val conformed = File(platformDir, "$PEANUTS_NAME.m3u")
        val renamedPlaylist = File(conformed, "$PEANUTS_NAME.m3u")
        assertTrue(renamedPlaylist.isFile)
        assertTrue(File(conformed, "disc1.chd").isFile)
        coVerify(exactly = 1) {
            pathRewriter.rewriteGameFolder(
                GAME_ID,
                listOf(
                    legacy.absolutePath to conformed.absolutePath,
                    File(conformed, "$LEGACY_NAME.m3u").absolutePath to renamedPlaylist.absolutePath
                )
            )
        }
    }

    @Test
    fun `a peanuts build folder under the new name absorbs the game's files`() = runTest {
        val legacy = folder(LEGACY_NAME)
        file(legacy, "Diablo III.nsp")
        file(File(legacy, "extcontent").apply { mkdirs() }, "update.nsp")
        val build = folder(PEANUTS_NAME)
        val nup = file(build, "$PEANUTS_NAME.nup", byteArrayOf(9))
        stubGame(File(legacy, "Diablo III.nsp"))

        assertEquals(FolderTriageOutcome.MERGED, triage.conform(GAME_ID))

        assertTrue(File(build, "Diablo III.nsp").isFile)
        assertTrue(File(build, "extcontent/update.nsp").isFile)
        assertTrue(nup.readBytes().contentEquals(byteArrayOf(9)))
        assertFalse(legacy.exists())
        coVerify(exactly = 1) {
            pathRewriter.rewriteGameFolder(GAME_ID, listOf(legacy.absolutePath to build.absolutePath))
        }
    }

    @Test
    fun `a merge that would overwrite a file in the build folder is refused`() = runTest {
        val legacy = folder(LEGACY_NAME)
        val rom = file(legacy, "Diablo III.nsp", byteArrayOf(1))
        val build = folder(PEANUTS_NAME)
        file(build, "$PEANUTS_NAME.nup")
        val existing = file(build, "Diablo III.nsp", byteArrayOf(2))
        stubGame(rom)

        assertEquals(FolderTriageOutcome.SKIPPED, triage.conform(GAME_ID))

        assertTrue(rom.readBytes().contentEquals(byteArrayOf(1)))
        assertTrue(existing.readBytes().contentEquals(byteArrayOf(2)))
        coVerify(exactly = 0) { pathRewriter.rewriteGameFolder(any(), any()) }
    }

    @Test
    fun `a failed path rewrite after a merge moves every file back`() = runTest {
        val legacy = folder(LEGACY_NAME)
        val rom = file(legacy, "Diablo III.nsp")
        val update = file(File(legacy, "extcontent").apply { mkdirs() }, "update.nsp")
        val build = folder(PEANUTS_NAME)
        val nup = file(build, "$PEANUTS_NAME.nup")
        stubGame(rom)
        coEvery { pathRewriter.rewriteGameFolder(any(), any()) } throws IOException("disk full")

        assertEquals(FolderTriageOutcome.SKIPPED, triage.conform(GAME_ID))

        assertTrue(rom.isFile)
        assertTrue(update.isFile)
        assertTrue(nup.isFile)
        assertFalse(File(build, "Diablo III.nsp").exists())
        assertFalse(File(build, "extcontent").exists())
    }

    @Test
    fun `a folder holding a native build is never moved`() = runTest {
        val legacy = folder(LEGACY_NAME)
        file(legacy, "Diablo III.nup")
        stubGame(file(legacy, "Diablo III.nsp"))

        assertEquals(FolderTriageOutcome.SKIPPED, triage.conform(GAME_ID))

        assertTrue(legacy.isDirectory)
    }

    private fun folder(name: String): File = File(platformDir, name).apply { mkdirs() }

    private fun file(dir: File, name: String, bytes: ByteArray = byteArrayOf(1)): File =
        File(dir, name).apply { writeBytes(bytes) }

    private fun stubGame(
        launch: File,
        source: GameSource = GameSource.ROMM_SYNCED,
        origin: FileOrigin = FileOrigin.ROMM_DOWNLOAD
    ) {
        val game = GameEntity(
            id = GAME_ID,
            platformId = PLATFORM_ID,
            platformSlug = "switch",
            title = TITLE,
            sortTitle = TITLE.lowercase(),
            localPath = launch.absolutePath,
            fileOrigin = origin,
            rommId = 99L,
            igdbId = null,
            source = source
        )
        coEvery { gameDao.getById(GAME_ID) } returns game
        ownerRows += RomPathOwnerRow(GAME_ID, launch.absolutePath)
    }

    private fun queueRow(state: DownloadState) = DownloadQueueEntity(
        gameId = GAME_ID, rommId = 99L, fileName = "update.nsp", gameTitle = TITLE,
        platformSlug = "switch", coverPath = null, bytesDownloaded = 0, totalBytes = 10,
        state = state.name, errorReason = null, tempFilePath = null
    )

    private companion object {
        const val GAME_ID = 1L
        const val OTHER_GAME_ID = 2L
        const val PLATFORM_ID = 10L
        const val TITLE = "Diablo III: Eternal Collection"
        const val LEGACY_NAME = "Diablo III_ Eternal Collection"
        const val PEANUTS_NAME = "Diablo III Eternal Collection"
    }
}
