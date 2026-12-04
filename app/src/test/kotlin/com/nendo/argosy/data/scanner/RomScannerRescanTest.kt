package com.nendo.argosy.data.scanner

import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.PlatformDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.PlatformEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.platform.PlatformDefinitions
import com.nendo.argosy.data.platform.PlatformFolderResolver
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

class RomScannerRescanTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val gameDao: GameDao = mockk(relaxed = true)
    private val platformDao: PlatformDao = mockk(relaxed = true)
    private val folderResolver: PlatformFolderResolver = mockk(relaxed = true)
    private val syncPreferences: SyncPreferencesRepository = mockk(relaxed = true)
    private val snes: PlatformEntity = mockk(relaxed = true) {
        every { id } returns 5L
        every { slug } returns "snes"
    }

    private val scanner = RomScanner(gameDao, platformDao, folderResolver, syncPreferences, mockk(relaxed = true))

    private fun rom(name: String): File = File(temp.root, name).apply { writeText("rom") }

    private fun rommGame(localPath: String?) = GameEntity(
        id = 40,
        platformId = 5,
        platformSlug = "snes",
        title = "Chrono Trigger",
        sortTitle = "chrono trigger",
        localPath = localPath,
        rommId = 400,
        igdbId = null,
        source = if (localPath == null) GameSource.ROMM_REMOTE else GameSource.ROMM_SYNCED
    )

    private fun stubLibrary() {
        coEvery { folderResolver.storageBase() } returns null
        coEvery { platformDao.getAllPlatforms() } returns listOf(snes)
        coEvery { platformDao.getOrCreateLocalRomPlatform(any()) } answers {
            PlatformDefinitions.toEntity(-1001L, firstArg())
        }
        coEvery { gameDao.getByPath(any()) } returns null
        coEvery { gameDao.getAllBySortTitleAndPlatform(any(), any()) } returns emptyList()
        coEvery { gameDao.getFilelessBySortTitle(any(), any(), any()) } returns emptyList()
        coEvery { gameDao.getMissingLocalGamesNamed(any(), any(), any()) } returns emptyList()
    }

    private fun missingLocalGame(path: String, md5: String?) = GameEntity(
        id = 77,
        platformId = -1001,
        platformSlug = "snes",
        title = "Chrono Trigger",
        sortTitle = "chrono trigger",
        localPath = path,
        rommId = null,
        igdbId = null,
        source = GameSource.LOCAL_ONLY,
        md5Hash = md5,
        hasFileOnDisk = false
    )

    @Test
    fun `the setup scan never adopts a local game without a file as a RomM game`() = runBlocking {
        stubLibrary()
        rom("Chrono Trigger (USA).sfc")
        coEvery { gameDao.getAllBySortTitleAndPlatform(any(), 5L) } returns
            listOf(rommGame(null).copy(source = GameSource.LOCAL_ONLY, rommId = null))

        scanner.scanDirectory(temp.root.absolutePath)

        coVerify(exactly = 0) { gameDao.updateLocalPath(any(), any(), GameSource.ROMM_SYNCED, any(), any()) }
        coVerify(exactly = 1) { gameDao.insert(any<GameEntity>()) }
    }

    @Test
    fun `a moved file relinks the missing game with the same name and hash and keeps its id`() = runBlocking {
        stubLibrary()
        val file = rom("Chrono Trigger (USA).sfc")
        val md5 = com.nendo.argosy.data.metadata.RomFingerprint.hashFile(file).md5
        coEvery { gameDao.getMissingLocalGamesNamed("snes", file.name, "/" + file.name) } returns
            listOf(missingLocalGame("/old/Chrono Trigger (USA).sfc", md5))

        scanner.scanDirectory(temp.root.absolutePath, adoptRomMMatches = false)

        coVerify(exactly = 1) { gameDao.relinkMissingLocalFile(77, file.absolutePath) }
        coVerify(exactly = 0) { gameDao.insert(any<GameEntity>()) }
    }

    @Test
    fun `a file with the same name but different content is added as a new game`() = runBlocking {
        stubLibrary()
        val file = rom("Chrono Trigger (USA).sfc")
        coEvery { gameDao.getMissingLocalGamesNamed("snes", file.name, "/" + file.name) } returns
            listOf(missingLocalGame("/old/Chrono Trigger (USA).sfc", "0123456789abcdef0123456789abcdef"))

        scanner.scanDirectory(temp.root.absolutePath, adoptRomMMatches = false)

        coVerify(exactly = 0) { gameDao.relinkMissingLocalFile(any(), any()) }
        coVerify(exactly = 1) { gameDao.insert(any<GameEntity>()) }
    }

    @Test
    fun `a rescan adds a file no game points at as a new local game`() = runBlocking {
        stubLibrary()
        val file = rom("Super Metroid (USA).sfc")
        val inserted = slot<GameEntity>()
        coEvery { gameDao.insert(capture(inserted)) } returns 1L

        scanner.scanDirectory(temp.root.absolutePath, adoptRomMMatches = false)

        assertEquals(file.absolutePath, inserted.captured.localPath)
        assertEquals(GameSource.LOCAL_ONLY, inserted.captured.source)
    }

    @Test
    fun `a rescan leaves a file whose path a RomM game owns untouched`() = runBlocking {
        stubLibrary()
        val file = rom("Chrono Trigger (USA).sfc")
        coEvery { gameDao.getByPath(file.absolutePath) } returns rommGame(file.absolutePath)

        scanner.scanDirectory(temp.root.absolutePath, adoptRomMMatches = false)

        coVerify(exactly = 0) { gameDao.insert(any<GameEntity>()) }
        coVerify(exactly = 0) { gameDao.updateLocalPath(any(), any(), any(), any(), any()) }
    }

    @Test
    fun `a rescan never adopts a file into a RomM game with the same title`() = runBlocking {
        stubLibrary()
        rom("Chrono Trigger (USA).sfc")
        coEvery { gameDao.getAllBySortTitleAndPlatform(any(), 5L) } returns listOf(rommGame(null))

        scanner.scanDirectory(temp.root.absolutePath, adoptRomMMatches = false)

        coVerify(exactly = 0) { gameDao.updateLocalPath(any(), any(), any(), any(), any()) }
        coVerify(exactly = 0) { gameDao.insert(any<GameEntity>()) }
    }

    @Test
    fun `a rescan skips a file whose title a RomM game shares even when a local game is listed first`() = runBlocking {
        stubLibrary()
        rom("Chrono Trigger (USA).sfc")
        coEvery { gameDao.getAllBySortTitleAndPlatform(any(), 5L) } returns listOf(
            rommGame(null).copy(id = 41, source = GameSource.LOCAL_ONLY, rommId = null),
            rommGame(null)
        )

        scanner.scanDirectory(temp.root.absolutePath, adoptRomMMatches = false)

        coVerify(exactly = 0) { gameDao.insert(any<GameEntity>()) }
    }

    @Test
    fun `the setup scan counts a file as present when any RomM game of its title has a file`() = runBlocking {
        stubLibrary()
        rom("Chrono Trigger (USA).sfc")
        coEvery { gameDao.getAllBySortTitleAndPlatform(any(), 5L) } returns listOf(
            rommGame(null).copy(id = 41, rommId = 401),
            rommGame("/roms/snes/Chrono Trigger (Europe).sfc")
        )

        val result = scanner.scanDirectory(temp.root.absolutePath)

        coVerify(exactly = 0) { gameDao.insert(any<GameEntity>()) }
        assertEquals(1, result.gamesUpdated)
    }

    @Test
    fun `the setup scan adopts a file into the RomM game whose file name it carries`() = runBlocking {
        stubLibrary()
        val file = rom("Chrono Trigger (USA).sfc")
        coEvery { gameDao.getFilelessBySortTitle("chrono trigger", listOf(5L), any()) } returns
            listOf(rommGame(null).copy(rommFileName = file.name))

        scanner.scanDirectory(temp.root.absolutePath)

        coVerify(exactly = 1) {
            gameDao.updateLocalPath(40, file.absolutePath, GameSource.ROMM_SYNCED, any(), any())
        }
        coVerify(exactly = 0) { gameDao.insert(any<GameEntity>()) }
    }

    @Test
    fun `the setup scan adopts a renamed file into the RomM game whose stored hash it matches`() = runBlocking {
        stubLibrary()
        val file = rom("Chrono Trigger (Renamed).sfc")
        val md5 = com.nendo.argosy.data.metadata.RomFingerprint.hashFile(file).md5
        coEvery { gameDao.getFilelessBySortTitle(any(), listOf(5L), any()) } returns
            listOf(rommGame(null).copy(rommFileName = "Chrono Trigger (USA).sfc", md5Hash = md5))

        scanner.scanDirectory(temp.root.absolutePath)

        coVerify(exactly = 1) {
            gameDao.updateLocalPath(40, file.absolutePath, GameSource.ROMM_SYNCED, any(), any())
        }
    }

    @Test
    fun `the setup scan adds a file matching a RomM game by title alone as a local game`() = runBlocking {
        stubLibrary()
        rom("Chrono Trigger (Europe).sfc")
        val other = rommGame(null).copy(
            rommFileName = "Chrono Trigger (USA).sfc",
            md5Hash = "0123456789abcdef0123456789abcdef"
        )
        coEvery { gameDao.getFilelessBySortTitle(any(), listOf(5L), any()) } returns listOf(other)
        coEvery { gameDao.getAllBySortTitleAndPlatform(any(), 5L) } returns listOf(other)
        val inserted = slot<GameEntity>()
        coEvery { gameDao.insert(capture(inserted)) } returns 1L

        scanner.scanDirectory(temp.root.absolutePath)

        coVerify(exactly = 0) { gameDao.updateLocalPath(any(), any(), any(), any(), any()) }
        assertEquals(GameSource.LOCAL_ONLY, inserted.captured.source)
    }

    @Test
    fun `the setup scan adopts nothing when two RomM games carry the file name`() = runBlocking {
        stubLibrary()
        val file = rom("Chrono Trigger (USA).sfc")
        coEvery { gameDao.getFilelessBySortTitle(any(), listOf(5L), any()) } returns listOf(
            rommGame(null).copy(rommFileName = file.name),
            rommGame(null).copy(id = 41, rommId = 401, rommFileName = file.name)
        )

        scanner.scanDirectory(temp.root.absolutePath)

        coVerify(exactly = 0) { gameDao.updateLocalPath(any(), any(), any(), any(), any()) }
        coVerify(exactly = 1) { gameDao.insert(any<GameEntity>()) }
    }

    @Test
    fun `an android package is never added as a rom game`() = runBlocking {
        stubLibrary()
        rom("Some App.apk")
        rom("Other App.xapk")

        scanner.scanDirectory(temp.root.absolutePath)

        coVerify(exactly = 0) { gameDao.insert(any<GameEntity>()) }
        coVerify(exactly = 0) { platformDao.getOrCreateLocalRomPlatform(any()) }
        coVerify(exactly = 0) { platformDao.insert(any()) }
    }

    @Test
    fun `a windows executable is still added as a dos game`() = runBlocking {
        stubLibrary()
        rom("Commander Keen.exe")
        val inserted = slot<GameEntity>()
        coEvery { gameDao.insert(capture(inserted)) } returns 1L

        scanner.scanDirectory(temp.root.absolutePath)

        assertEquals("dos", inserted.captured.platformSlug)
    }

    @Test
    fun `a new local platform is created through the transactional allocation`() = runBlocking {
        stubLibrary()
        rom("Super Metroid (USA).sfc")
        val inserted = slot<GameEntity>()
        coEvery { gameDao.insert(capture(inserted)) } returns 1L

        scanner.scanDirectory(temp.root.absolutePath)

        coVerify(exactly = 1) { platformDao.getOrCreateLocalRomPlatform(match { it.slug == "snes" }) }
        coVerify(exactly = 0) { platformDao.insert(any()) }
        assertEquals(-1001L, inserted.captured.platformId)
    }

    @Test
    fun `two scans started together run one after the other`() = runBlocking {
        stubLibrary()
        rom("Super Metroid (USA).sfc")
        val inFlight = AtomicInteger(0)
        val peak = AtomicInteger(0)
        coEvery { platformDao.getAllPlatforms() } coAnswers {
            peak.accumulateAndGet(inFlight.incrementAndGet()) { a, b -> maxOf(a, b) }
            delay(100)
            inFlight.decrementAndGet()
            listOf(snes)
        }

        listOf(
            async(Dispatchers.Default) { scanner.scanDirectory(temp.root.absolutePath) },
            async(Dispatchers.Default) { scanner.scanDirectory(temp.root.absolutePath, adoptRomMMatches = false) }
        ).awaitAll()

        assertEquals(1, peak.get())
    }
}
