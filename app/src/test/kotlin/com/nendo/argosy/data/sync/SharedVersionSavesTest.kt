package com.nendo.argosy.data.sync

import com.nendo.argosy.data.emulator.EmulatorResolver
import com.nendo.argosy.data.emulator.VersionFileIds
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.GameFileDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.GameFileEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.model.VariantCategory
import com.nendo.argosy.data.repository.SaveSyncApiClient
import com.nendo.argosy.data.sync.platform.PlatformSaveHandlerRegistry
import com.nendo.argosy.data.sync.platform.SaveWithinRoot
import com.nendo.argosy.data.sync.platform.SigilSaveHandler
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SharedVersionSavesTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val gameDao = mockk<GameDao>()
    private val gameFileDao = mockk<GameFileDao>()
    private val fileIds = mockk<VersionFileIds>()
    private val paths = mockk<SavePathResolver>()
    private val sigil = mockk<SigilSaveHandler>()
    private val registry = mockk<PlatformSaveHandlerRegistry>()
    private val emulatorResolver = mockk<EmulatorResolver>(relaxed = true)
    private val apiClient = mockk<SaveSyncApiClient>(relaxed = true)
    private val ownership = mockk<SaveOwnershipTracker>()
    private val shared = SharedVersionSaves(
        VersionFileResolver(gameDao, gameFileDao, fileIds), paths, registry, emulatorResolver, ownership
    ) { apiClient }

    private lateinit var usRom: File
    private lateinit var frenchRom: File

    @Before
    fun setUp() {
        usRom = temp.newFile("Lunar (USA).iso")
        frenchRom = temp.newFile("Lunar (France).iso")
        every { registry.sigil } returns sigil
        every { registry.getFolderHandler(any()) } returns null
        coEvery { sigil.saveWithin(any(), any(), any()) } returns null
        coEvery { paths.discoverSavePath(any(), any(), any(), any()) } returns null
        coEvery { gameFileDao.getByRommFileId(FRENCH_FILE) } answers { french() }
        coEvery { gameFileDao.getVariantsForGame(GAME) } answers { listOf(french()) }
        versionsOn("psp", usId = "ULUS10336", frenchId = "ULES00002")
    }

    private fun french() = GameFileEntity(
        id = 40L, gameId = GAME, rommFileId = FRENCH_FILE, fileName = frenchRom.name, filePath = "roms",
        category = VariantCategory.GAME.key, fileSize = 1L, localPath = frenchRom.absolutePath, isLaunchTarget = true
    )

    private fun versionsOn(platformSlug: String, usId: String?, frenchId: String?) {
        coEvery { gameDao.getById(GAME) } returns GameEntity(
            id = GAME, platformId = 1L, platformSlug = platformSlug, title = "Lunar", sortTitle = "lunar",
            localPath = usRom.absolutePath, rommId = 10L, igdbId = null, source = GameSource.ROMM_SYNCED, saveId = usId
        ).copy(rommFileName = usRom.name, mainRomFileId = 61L)
        coEvery { fileIds.of(any(), any()) } returns
            VersionFileIds.Ids(titleId = frenchId, saveId = frenchId, fromBinary = true, features = 0)
    }

    private fun savesAt(us: String?, french: String?) {
        coEvery { paths.discoverSavePath(match { it.isMain }, EMULATOR, any(), any()) } returns us
        coEvery { paths.constructSavePath(match { it.isMain }, EMULATOR, any(), any(), any()) } returns us
        coEvery { paths.constructSavePath(match { !it.isMain }, EMULATOR, any(), any(), any()) } returns french
    }

    private fun keyedIn(folder: String, us: String, french: String) {
        coEvery { sigil.saveWithin(SaveVersionKeys.mainOf(GAME), EMULATOR, folder) } returns SaveWithinRoot(us, emptyList())
        coEvery { sigil.saveWithin(FRENCH, EMULATOR, folder) } returns SaveWithinRoot(french, emptyList())
    }

    @Test
    fun `versions with one save ID write one save, found from either side`() = runTest {
        versionsOn("wii", usId = "RSBE", frenchId = "RSBE")
        savesAt(us = "/nand/title/52534245", french = "/nand/title/52534245")

        assertEquals(listOf(FRENCH), shared.sharingWith(SaveVersionKeys.mainOf(GAME), EMULATOR))
        assertEquals(listOf(SaveVersionKeys.mainOf(GAME)), shared.sharingWith(FRENCH, EMULATOR))
    }

    @Test
    fun `versions with their own serials in one save folder share nothing`() = runTest {
        savesAt(us = "/PSP/SAVEDATA", french = "/PSP/SAVEDATA")
        keyedIn("/PSP/SAVEDATA", us = "ulus10336data00", french = "ules00002data00")

        assertEquals(emptyList<SaveVersion>(), shared.sharingWith(SaveVersionKeys.mainOf(GAME), EMULATOR))
    }

    @Test
    fun `two file names in one folder are two saves, and one file name is one`() = runTest {
        versionsOn("snes", usId = null, frenchId = null)
        savesAt(us = "/RetroArch/saves/Lunar (USA).srm", french = "/RetroArch/saves/Lunar (France).srm")
        assertEquals(emptyList<SaveVersion>(), shared.sharingWith(SaveVersionKeys.mainOf(GAME), EMULATOR))

        savesAt(us = "/RetroArch/saves/Lunar.srm", french = "/RetroArch/saves/Lunar.srm")
        assertEquals(listOf(FRENCH), shared.sharingWith(SaveVersionKeys.mainOf(GAME), EMULATOR))
    }

    @Test
    fun `one memory card with an entry for each version is not a shared save`() = runTest {
        versionsOn("ps2", usId = "BASLUS-20642", frenchId = "BESLES-51234")
        every { registry.getFolderHandler("ps2") } returns mockk()
        savesAt(us = "/memcards/Mcd001.ps2", french = "/memcards/Mcd001.ps2")

        assertEquals(emptyList<SaveVersion>(), shared.sharingWith(SaveVersionKeys.mainOf(GAME), EMULATOR))
    }

    @Test
    fun `a version that isn't downloaded shares nothing`() = runTest {
        savesAt(us = "/RetroArch/saves/Lunar.srm", french = "/RetroArch/saves/Lunar.srm")
        frenchRom.delete()

        assertEquals(emptyList<SaveVersion>(), shared.sharingWith(SaveVersionKeys.mainOf(GAME), EMULATOR))
    }

    private fun sharedCardLastHeldBy(last: SaveVersion?) {
        versionsOn("wii", usId = "RSBE", frenchId = "RSBE")
        savesAt(us = SHARED, french = SHARED)
        coEvery { paths.discoverSavePath(any(), EMULATOR, any(), any()) } returns SHARED
        coEvery { ownership.lastVersionAt(SHARED, EMULATOR) } returns last
        coEvery { ownership.otherVersionAt(SHARED, EMULATOR, any()) } answers {
            last?.takeIf { it != thirdArg<SaveVersion>() }
        }
    }

    @Test
    fun `a shared save belongs to the version that last had it`() = runTest {
        sharedCardLastHeldBy(FRENCH)
        assertEquals(false, shared.ownsSave(SaveVersionKeys.mainOf(GAME), EMULATOR))
        assertEquals(true, shared.ownsSave(FRENCH, EMULATOR))
    }

    @Test
    fun `a shared save nobody is recorded for is the main file's`() = runTest {
        sharedCardLastHeldBy(null)
        assertEquals(true, shared.ownsSave(SaveVersionKeys.mainOf(GAME), EMULATOR))
        assertEquals(false, shared.ownsSave(FRENCH, EMULATOR))
    }

    private companion object {
        const val SHARED = "/nand/title/52534245"
        const val GAME = 7L
        const val FRENCH_FILE = 62L
        const val EMULATOR = "retroarch"
        val FRENCH = SaveVersion(GAME, FRENCH_FILE)
    }
}
