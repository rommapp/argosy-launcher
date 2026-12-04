package com.nendo.argosy.data.scanner

import com.nendo.argosy.data.emulator.PeanutsBuilds
import com.nendo.argosy.data.emulator.SwitchContentReader
import com.nendo.argosy.data.emulator.TitleIdExtractor
import com.nendo.argosy.data.emulator.TitleIdResult
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.GameFileDao
import com.nendo.argosy.data.local.dao.PlatformDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.GameFileEntity
import com.nendo.argosy.data.local.entity.PlatformEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.platform.PlatformDefinitions
import com.nendo.argosy.data.platform.PlatformFolderResolver
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.atomic.AtomicLong

class RomScannerSwitchTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val gameDao: GameDao = mockk(relaxed = true)
    private val gameFileDao: GameFileDao = mockk(relaxed = true)
    private val platformDao: PlatformDao = mockk(relaxed = true)
    private val inside = mutableMapOf<String, TitleIdResult>()
    private val extractor = mockk<TitleIdExtractor> {
        every { extractTitleIdWithSource(any(), any(), any()) } answers { inside[firstArg<File>().name] }
    }
    private val nextId = AtomicLong(100)
    private val inserted = mutableListOf<GameEntity>()

    private val organizer = SwitchLibraryOrganizer(
        reader = SwitchContentReader(extractor),
        gameDao = gameDao,
        gameFileDao = gameFileDao,
        platformDao = platformDao,
        playSessionDao = mockk(relaxed = true),
        gameUserOverlayDao = mockk(relaxed = true),
        saveCacheDao = mockk(relaxed = true),
        stateCacheDao = mockk(relaxed = true),
        saveSyncDao = mockk(relaxed = true),
        localGameRemover = mockk(relaxed = true),
        peanutsBuilds = dagger.Lazy { mockk<PeanutsBuilds>(relaxed = true) }
    )

    private val folderResolver: PlatformFolderResolver = mockk(relaxed = true)

    private val scanner = RomScanner(gameDao, platformDao, folderResolver, mockk(relaxed = true), organizer)

    @Before
    fun setUp() {
        coEvery { folderResolver.storageBase() } returns null
        coEvery { platformDao.getAllPlatforms() } returns listOf(platform(1L, "switch"), platform(2L, "switch2"))
        coEvery { platformDao.getOrCreateLocalRomPlatform(any()) } answers {
            val def = firstArg<com.nendo.argosy.data.platform.PlatformDef>()
            PlatformDefinitions.toEntity(if (def.slug == "switch") 1L else 2L, def)
        }
        coEvery { gameDao.getByPath(any()) } returns null
        coEvery { gameDao.getAllBySortTitleAndPlatform(any(), any()) } returns emptyList()
        coEvery { gameDao.getFilelessBySortTitle(any(), any(), any()) } returns emptyList()
        coEvery { gameDao.getMissingLocalGamesNamed(any(), any(), any()) } returns emptyList()
        coEvery { gameDao.getWithTitleIdOnPlatforms(any()) } returns emptyList()
        coEvery { gameDao.getLocalWithoutTitleIdOnPlatforms(any()) } returns emptyList()
        coEvery { gameDao.isTitleIdLocked(any()) } returns false
        coEvery { gameDao.insert(any<GameEntity>()) } answers {
            inserted += firstArg<GameEntity>()
            nextId.incrementAndGet()
        }
        coEvery { gameFileDao.getByLocalPath(any()) } returns null
    }

    @Test
    fun `nsz and xcz dumps carry the title id read from inside them`() = runBlocking {
        file("switch/Zelda.nsz", application("01007EF00011E000"))
        file("switch/Mario Odyssey.xcz", application("0100000000010000"))

        scanner.scanDirectory(temp.root.absolutePath, adoptRomMMatches = false)

        assertEquals(2, inserted.size)
        coVerify { gameDao.setTitleAndSaveIdWithLock(any(), "01007EF00011E000", "01007EF00011E000", true) }
        coVerify { gameDao.setTitleAndSaveIdWithLock(any(), "0100000000010000", "0100000000010000", true) }
    }

    @Test
    fun `a nup beside the dump of its title is not a game`() = runBlocking {
        val dump = file("switch/Zelda/Zelda.nsp", application("01007EF00011E000"))
        file("switch/Zelda/Zelda/Zelda.nup", build("01007EF00011E000"))

        scanner.scanDirectory(temp.root.absolutePath, adoptRomMMatches = false)

        assertEquals(listOf(dump.absolutePath), inserted.map { it.localPath })
    }

    @Test
    fun `a nup whose dump is already in the library is not a game`() = runBlocking {
        file("switch2/Bananza.[040074A01BF12000].Switch.2.nup", build("040074A01BF12000"))
        coEvery { gameDao.getWithTitleIdOnPlatforms(any()) } returns listOf(
            libraryGame(id = 7L, platformId = 2L, slug = "switch2", titleId = "040074A01BF12000")
        )

        scanner.scanDirectory(temp.root.absolutePath, adoptRomMMatches = false)

        assertEquals(0, inserted.size)
    }

    @Test
    fun `a lone nup stays a game on the platform its title id names`() = runBlocking {
        file("switch/Bananza.nup", build("040074A01BF12000"))

        scanner.scanDirectory(temp.root.absolutePath, adoptRomMMatches = false)

        assertEquals(listOf("switch2"), inserted.map { it.platformSlug })
        coVerify { gameDao.setTitleAndSaveIdWithLock(any(), "040074A01BF12000", "040074A01BF12000", true) }
    }

    @Test
    fun `an update in an updates folder attaches to its base game`() = runBlocking {
        val base = file("switch/Dragon Quest Builders 2/Dragon Quest Builders 2.nsp", application("010050000705E000"))
        val update = file(
            "switch/Dragon Quest Builders 2/updates/Dragon Quest Builders 2 v1.nsp",
            TitleIdResult(
                "010050000705E000",
                fromBinary = true,
                rawSerial = "010050000705E800",
                switchContent = TitleIdResult.SwitchContent.PATCH
            )
        )
        val fileRow = slot<GameFileEntity>()
        coEvery { gameFileDao.insert(capture(fileRow)) } returns 1L

        scanner.scanDirectory(temp.root.absolutePath, adoptRomMMatches = false)

        assertEquals(listOf(base.absolutePath), inserted.map { it.localPath })
        assertEquals(nextId.get(), fileRow.captured.gameId)
        assertEquals(update.absolutePath, fileRow.captured.localPath)
        assertEquals("update", fileRow.captured.category)
    }

    private fun file(relative: String, result: TitleIdResult): File =
        File(temp.root, relative).apply {
            parentFile?.mkdirs()
            writeText(relative)
            inside[name] = result
        }

    private fun application(titleId: String) =
        TitleIdResult(titleId, fromBinary = true, switchContent = TitleIdResult.SwitchContent.APPLICATION)

    private fun build(titleId: String) = TitleIdResult(titleId, fromBinary = true)

    private fun platform(id: Long, slug: String) =
        PlatformEntity(id = id, slug = slug, name = slug, shortName = slug, romExtensions = "")

    private fun libraryGame(id: Long, platformId: Long, slug: String, titleId: String) = GameEntity(
        id = id,
        platformId = platformId,
        platformSlug = slug,
        title = "Donkey Kong Bananza",
        sortTitle = "donkey kong bananza",
        localPath = null,
        rommId = 70L,
        igdbId = null,
        source = GameSource.ROMM_REMOTE,
        titleId = titleId
    )
}
