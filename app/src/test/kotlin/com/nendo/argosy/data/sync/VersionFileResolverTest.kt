package com.nendo.argosy.data.sync

import com.nendo.argosy.data.emulator.CartFeatureScanner
import com.nendo.argosy.data.emulator.EmulatorResolver
import com.nendo.argosy.data.emulator.TitleIdExtractor
import com.nendo.argosy.data.emulator.TitleIdResult
import com.nendo.argosy.data.emulator.VersionFileIds
import com.nendo.argosy.data.emulator.VersionFolders
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.GameFileDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.GameFileEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.model.VariantCategory
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.confirmVerified
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class VersionFileResolverTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val gameDao = mockk<GameDao>()
    private val gameFileDao = mockk<GameFileDao>()
    private val extractor = mockk<TitleIdExtractor>()
    private val features = mockk<CartFeatureScanner> { every { appliesTo(any()) } returns false }
    private val resolver = VersionFileResolver(
        gameDao, gameFileDao, VersionFileIds(extractor, features, mockk<EmulatorResolver>(relaxed = true))
    )

    private lateinit var usRom: File
    private lateinit var frRom: File
    private lateinit var game: GameEntity

    @Before
    fun setUp() {
        usRom = temp.newFile("Lunar (USA).iso").apply { writeBytes(byteArrayOf(1)) }
        frRom = temp.newFile("Lunar (France).iso").apply { writeBytes(byteArrayOf(2)) }
        game = GameEntity(
            id = GAME_ID, platformId = 1L, platformSlug = "psp", title = "Lunar", sortTitle = "lunar",
            localPath = usRom.absolutePath, rommId = 10L, igdbId = null, source = GameSource.ROMM_SYNCED,
            titleId = "ULUS00001", saveId = "ULUS00001"
        ).copy(rommFileName = usRom.name, mainRomFileId = US_FILE)
        coEvery { gameDao.getById(GAME_ID) } returns game
        french(frRom.absolutePath)
        every { extractor.extractTitleIdWithSource(frRom, "psp", any()) } returns
            TitleIdResult(titleId = "ULES00002", fromBinary = true)
    }

    private fun french(localPath: String?) {
        val row = GameFileEntity(
            id = FR_ROW, gameId = GAME_ID, rommFileId = FR_FILE, fileName = frRom.name, filePath = "psp",
            category = VariantCategory.GAME.key, fileSize = 1L, localPath = localPath, isLaunchTarget = true
        )
        coEvery { gameFileDao.getByRommFileId(FR_FILE) } returns row
        coEvery { gameFileDao.getById(FR_ROW) } returns row
        coEvery { gameFileDao.getVariantsForGame(GAME_ID) } returns listOf(row)
    }

    @Test
    fun `the main file is the game itself, by zero or by its own RomM file id`() = runTest {
        for (version in listOf(SaveVersionKeys.mainOf(GAME_ID), SaveVersion(GAME_ID, US_FILE))) {
            val file = resolver.resolve(version)!!

            assertSame(game, file.game)
            assertTrue(file.isMain)
        }
        verify(exactly = 0) { extractor.extractTitleIdWithSource(any(), any(), any()) }
    }

    @Test
    fun `another version carries its own path and ids and the game row is never written`() = runTest {
        val file = resolver.resolve(SaveVersion(GAME_ID, FR_FILE))!!

        assertFalse(file.isMain)
        assertEquals(FR_ROW, file.variantFileId)
        assertEquals(frRom.absolutePath, file.romPath)
        assertEquals("ULES00002", file.game.titleId)
        assertEquals("ULES00002", file.lookupId)
        assertEquals("ULUS00001", game.titleId)
        coVerify(exactly = 1) { gameDao.getById(GAME_ID) }
        confirmVerified(gameDao)
    }

    @Test
    fun `a version with no RomM file id is found by its row`() = runTest {
        assertEquals(frRom.absolutePath, resolver.resolve(SaveVersion(GAME_ID, -FR_ROW))?.romPath)
    }

    @Test
    fun `an unchanged file is read once and a replaced one again`() = runTest {
        repeat(3) { resolver.resolve(SaveVersion(GAME_ID, FR_FILE)) }
        verify(exactly = 1) { extractor.extractTitleIdWithSource(frRom, "psp", any()) }

        frRom.writeBytes(byteArrayOf(2, 3, 4))
        every { extractor.extractTitleIdWithSource(frRom, "psp", any()) } returns
            TitleIdResult(titleId = "ULES00003", fromBinary = true)

        assertEquals("ULES00003", resolver.resolve(SaveVersion(GAME_ID, FR_FILE))?.lookupId)
    }

    @Test
    fun `a version whose file gives no id has none, never the main file's`() = runTest {
        every { extractor.extractTitleIdWithSource(frRom, "psp", any()) } returns null

        assertNull(resolver.resolve(SaveVersion(GAME_ID, FR_FILE))?.lookupId)
    }

    @Test
    fun `a version that isn't downloaded has no path and no ids`() = runTest {
        french(localPath = null)

        val file = resolver.resolve(SaveVersion(GAME_ID, FR_FILE))!!

        assertNull(file.romPath)
        assertNull(file.lookupId)
    }

    @Test
    fun `an unknown file, or one of another game, is no version`() = runTest {
        coEvery { gameFileDao.getByRommFileId(99L) } returns null
        coEvery { gameDao.getById(8L) } returns game.copy(id = 8L)

        assertNull(resolver.resolve(SaveVersion(GAME_ID, 99L)))
        assertNull(resolver.resolve(SaveVersion(8L, FR_FILE)))
    }

    @Test
    fun `the names of other versions leave out the main file's`() = runTest {
        assertEquals(setOf("lunar (france)"), resolver.namesOfOtherVersions(game))
    }

    @Test
    fun `the downloaded versions are the files on the device, the main one first`() = runTest {
        assertEquals(
            listOf(SaveVersionKeys.mainOf(GAME_ID), SaveVersion(GAME_ID, FR_FILE)),
            resolver.downloadedVersions(GAME_ID).map { it.version }
        )

        usRom.delete()
        assertEquals(listOf(SaveVersion(GAME_ID, FR_FILE)), resolver.downloadedVersions(GAME_ID).map { it.version })
    }

    @Test
    fun `only the main file goes through RomM's older save endpoints`() = runTest {
        assertTrue(resolver.olderEndpointsCarry(SaveVersionKeys.mainOf(GAME_ID)))
        assertTrue(resolver.olderEndpointsCarry(SaveVersion(GAME_ID, US_FILE)))
        assertFalse(resolver.olderEndpointsCarry(SaveVersion(GAME_ID, FR_FILE)))
        assertFalse(resolver.olderEndpointsCarry(SaveVersion(GAME_ID, -FR_ROW)))
    }

    @Test
    fun `cached saves and states of the main file keep their folder and other versions get one below it`() = runTest {
        assertEquals("$GAME_ID", resolver.cacheFolderOf(SaveVersionKeys.mainOf(GAME_ID)))
        assertEquals("$GAME_ID", resolver.cacheFolderOf(SaveVersion(GAME_ID, US_FILE)))
        assertEquals("$GAME_ID/variants/$FR_FILE", resolver.cacheFolderOf(SaveVersion(GAME_ID, FR_FILE)))
    }

    @Test
    fun `only another version gets a folder of its own`() {
        val saves = File("/libretro/saves")

        assertEquals(saves, VersionFolders.of(saves, null))
        assertEquals(File(saves, "variants/$FR_ROW"), VersionFolders.of(saves, FR_ROW))
    }

    private companion object {
        const val GAME_ID = 7L
        const val US_FILE = 61L
        const val FR_FILE = 62L
        const val FR_ROW = 40L
    }
}
