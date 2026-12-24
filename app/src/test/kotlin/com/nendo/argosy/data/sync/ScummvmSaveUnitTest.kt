package com.nendo.argosy.data.sync

import android.content.Context
import com.nendo.argosy.data.emulator.SavePathConfig
import com.nendo.argosy.data.local.dao.EmulatorConfigDao
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.storage.FileInfo
import com.nendo.argosy.data.sync.fixtures.mainVersionFiles
import com.nendo.argosy.data.sync.fixtures.realFsFal
import com.nendo.argosy.data.sync.platform.SaveContext
import com.nendo.argosy.data.sync.platform.UnitSaveHandler
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ScummvmSaveUnitTest {

    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var rom: File
    private lateinit var saves: File
    private lateinit var archiver: SaveArchiver
    private lateinit var resolver: SaveUnitResolver
    private lateinit var handler: UnitSaveHandler

    private val gameDao = mockk<GameDao>(relaxed = true)
    private val emulatorConfigDao = mockk<EmulatorConfigDao>(relaxed = true)
    private lateinit var game: GameEntity

    @Before
    fun setUp() {
        rom = File(temp.newFolder("roms", "tentacle"), "Day Of The Tentacle.scummvm").apply { writeText("scumm:tentacle") }
        saves = temp.newFolder("saves")
        val fal = realFsFal()
        every { fal.listFiles(any()) } answers {
            File(firstArg<String>()).listFiles()?.map {
                FileInfo(it.absolutePath, it.name, it.isDirectory, it.isFile, it.length(), it.lastModified())
            }
        }
        archiver = SaveArchiver(mockk(relaxed = true), fal)
        resolver = SaveUnitResolver(fal, mockk(relaxed = true), mockk(relaxed = true), mockk(relaxed = true), emulatorConfigDao, archiver)
        val context = mockk<Context>(relaxed = true)
        every { context.cacheDir } returns temp.newFolder("cache")
        handler = UnitSaveHandler(context, fal, archiver, resolver, mainVersionFiles(gameDao), mockk(relaxed = true), mockk(relaxed = true))
        game = mockk(relaxed = true) {
            every { id } returns 1L
            every { localPath } returns rom.absolutePath
            every { platformSlug } returns "scummvm"
        }
        coEvery { gameDao.getById(1L) } returns game
        coEvery { emulatorConfigDao.getByGameId(any()) } returns null
        coEvery { emulatorConfigDao.getDefaultForPlatform(any()) } returns null
    }

    private fun slot(name: String, text: String, dir: File = saves) = File(dir, name).apply { writeText(text) }

    private suspend fun unit(path: String) = resolver.resolveForSavePath(path, game, "retroarch_64", null, hash = true)

    private fun context(path: String) = SaveContext(
        config = SavePathConfig(emulatorId = "retroarch_64", defaultPaths = emptyList(), saveExtensions = listOf("srm")),
        romPath = rom.absolutePath,
        saveId = null,
        emulatorPackage = null,
        version = SaveVersionKeys.mainOf(1L),
        gameTitle = "Day of the Tentacle",
        platformSlug = "scummvm",
        emulatorId = "retroarch_64",
        localSavePath = path,
        coreName = "scummvm"
    )

    @Test
    fun `a single slot is still a bundle and hashes like the uploaded zip`() = runTest {
        val only = slot("tentacle.s01", "one")
        slot("monkey.s01", "another game")

        val unit = unit(only.absolutePath) ?: error("no unit")
        val prepared = handler.prepareForUpload(only.absolutePath, context(only.absolutePath)) ?: error("not prepared")

        assertTrue(unit.isMulti)
        assertEquals("tentacle", unit.unit.key)
        assertEquals(listOf(only.absolutePath), unit.memberPaths)
        assertEquals(listOf("tentacle.s01"), archiver.listFileEntries(prepared.file))
        assertEquals(archiver.calculateZipHash(prepared.file), unit.unit.contentHash)
    }

    @Test
    fun `the set resolves after its first slot is deleted in the game`() = runTest {
        val first = slot("tentacle.s01", "one")
        val second = slot("tentacle.s02", "two")
        val before = unit(first.absolutePath)
        first.delete()

        val after = unit(first.absolutePath)

        assertEquals(listOf(second.absolutePath), after?.memberPaths)
        assertNotEquals(before?.unit?.contentHash, after?.unit?.contentHash)
    }

    @Test
    fun `a restored save replaces the slots on disk and leaves other games alone`() = runTest {
        val source = temp.newFolder("source")
        val bundle = File(temp.root, "bundle.zip")
        archiver.zipFiles(listOf(slot("tentacle.s00", "server auto", source), slot("tentacle.s05", "server five", source)), bundle)
        slot("tentacle.s00", "local auto")
        val stale = slot("tentacle.s01", "local one")
        val other = slot("monkey.s01", "another game")

        val result = handler.extractDownload(bundle, context(stale.absolutePath))

        assertTrue(result.success)
        assertFalse(stale.exists())
        assertEquals("server auto", File(saves, "tentacle.s00").readText())
        assertEquals("server five", File(saves, "tentacle.s05").readText())
        assertEquals("another game", other.readText())
        assertEquals(archiver.calculateZipHash(bundle), unit(result.targetPath!!)?.unit?.contentHash)
    }

    @Test
    fun `a bundle holding another game's slot is refused and nothing is deleted`() = runTest {
        val source = temp.newFolder("source")
        val bundle = File(temp.root, "bundle.zip")
        archiver.zipFiles(listOf(slot("tentacle.s00", "x", source), slot("monkey.s01", "x", source)), bundle)
        val local = slot("tentacle.s03", "mine")

        val result = handler.extractDownload(bundle, context(local.absolutePath))

        assertFalse(result.success)
        assertEquals(listOf("tentacle.s03"), saves.list()?.toList())
    }

    @Test
    fun `the first save lands where a fresh device has none`() = runTest {
        val anchor = File(saves, "Day Of The Tentacle.srm").absolutePath

        val primary = resolver.expectedPrimaryPath(anchor, "scummvm", "scummvm", rom.name, game)

        assertEquals(File(saves, "tentacle.s00").absolutePath, primary)
        assertFalse(unit(anchor)!!.isMulti)
    }

    @Test
    fun `the first save lands in the save folder when the anchor is that folder`() = runTest {
        val primary = resolver.expectedPrimaryPath(saves.absolutePath, "scummvm", "scummvm", rom.name, game)

        assertEquals(File(saves, "tentacle.s00").absolutePath, primary)
    }

    @Test
    fun `game data files in the ROM folder are never treated as saves`() = runTest {
        val data = slot("tentacle.000", "game data", rom.parentFile!!)

        assertNull(unit(data.absolutePath))
        assertEquals(emptyMap<String, String>(), resolver.placeBundle(listOf("tentacle.s01"), data.absolutePath, "scummvm", "scummvm", rom.name, game))
    }
}
