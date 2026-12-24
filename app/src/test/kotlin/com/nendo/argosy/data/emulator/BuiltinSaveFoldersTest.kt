package com.nendo.argosy.data.emulator

import android.content.Context
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.GameFileDao
import com.nendo.argosy.data.local.dao.GameLocalPathInfo
import com.nendo.argosy.data.local.dao.PlatformDao
import com.nendo.argosy.data.local.dao.SaveOwnershipDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.GameFileEntity
import com.nendo.argosy.data.local.entity.PlatformEntity
import com.nendo.argosy.data.local.entity.RomPathOwnerRow
import com.nendo.argosy.data.local.entity.SaveOwnershipEntity
import com.nendo.argosy.util.AppPaths
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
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

class BuiltinSaveFoldersTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val platformDao = mockk<PlatformDao>()
    private val gameDao = mockk<GameDao>()
    private val gameFileDao = mockk<GameFileDao>()
    private val ownershipDao = mockk<SaveOwnershipDao>(relaxed = true)
    private val rows = mockk<BuiltinSavePathRows>(relaxed = true)
    private val platforms = listOf("gb", "nes", "psp-minis", "gc", "wii", "dreamcast", "snes").mapIndexed { i, slug -> platform(i + 1L, slug) }
    private lateinit var root: File
    private lateinit var folders: BuiltinSaveFolders

    @Before
    fun setUp() {
        val context = mockk<Context> { every { filesDir } returns temp.root }
        root = AppPaths.libretroSavesDir(temp.root).apply { mkdirs() }
        platforms.forEach { platform ->
            val id = platform.id
            coEvery { platformDao.getById(id) } returns platform
        }
        coEvery { platformDao.getAllPlatforms() } returns platforms
        coEvery { ownershipDao.getLatestByPath(any()) } returns null
        coEvery { gameFileDao.getById(any()) } returns null
        coEvery { gameDao.getById(any()) } returns null
        coEvery { gameDao.getPlatformsWithRomNamed(any()) } returns emptyList()
        library("gb" to "Tetris.gb", "nes" to "Tetris.nes", "gb" to "Zelda.gb", "nes" to "Zelda II.nes", "psp-minis" to "Lumines.iso", "gc" to "Melee.iso", "wii" to "Sports.wbfs", "dreamcast" to "Sonic.gdi", "snes" to "Mario.sfc")
        folders = BuiltinSaveFolders(context, platformDao, gameDao, gameFileDao, ownershipDao, rows)
    }

    @Test
    fun `a save only one platform can own moves with every file named after it`() = runTest {
        save("Zelda.srm", "gb zelda").setLastModified(1_600_000_000_000)
        save("Zelda.rtc", "clock")
        save("Zelda II.srm", "nes zelda")

        val gb = folder("gb")

        assertEquals(File(root, "gb"), gb)
        assertEquals(mapOf("Zelda.srm" to "gb zelda", "Zelda.rtc" to "clock"), contents(gb))
        assertEquals(1_600_000_000_000, File(gb, "Zelda.srm").lastModified())
        assertEquals(mapOf("Zelda II.srm" to "nes zelda"), contents(root))
        val gameBoy = platforms.first { it.slug == "gb" }
        coVerify { rows.repoint(gameBoy, root, gb) }
        assertEquals(mapOf("Zelda II.srm" to "nes zelda"), contents(folder("nes")))
    }

    @Test
    fun `a save two platforms share by name is copied to both, unless its record names one`() = runTest {
        save("Tetris.srm", "shared")
        assertEquals("shared", File(folder("gb"), "Tetris.srm").readText())
        assertEquals("shared", File(folder("nes"), "Tetris.srm").readText())
        assertEquals("shared", File(root, "Tetris.srm").readText())
    }

    @Test
    fun `a recorded save goes only to its game's platform`() = runTest {
        val shared = save("Tetris.srm", "nes wrote this")
        recordedAs(shared, "nes")

        assertFalse(File(folder("gb"), "Tetris.srm").exists())
        assertEquals("nes wrote this", File(folder("nes"), "Tetris.srm").readText())
        assertFalse(shared.exists())
    }

    @Test
    fun `a save of a game that isn't downloaded goes to the platform RomM lists it under`() = runTest {
        val save = save("Final Fantasy VII (USA).srm", "ff7")
        coEvery { gameDao.getPlatformsWithRomNamed("Final Fantasy VII (USA)") } returns listOf(platforms.first { it.slug == "snes" }.id)

        assertFalse(File(folder("gb"), save.name).exists())
        assertEquals("ff7", File(folder("snes"), save.name).readText())
        assertFalse(save.exists())
    }

    @Test
    fun `files that name no game are copied and never lost`() = runTest {
        save("T1212N.A1.bin", "vmu")
        save("fbneo/nvram/game.nv", "nvram")
        save("Beetle PSX HW/vulkan_pipeline_cache_1.bin", "cache")

        val dreamcast = folder("dreamcast")

        assertEquals("vmu", File(dreamcast, "T1212N.A1.bin").readText())
        assertEquals("nvram", File(dreamcast, "fbneo/nvram/game.nv").readText())
        assertFalse(File(dreamcast, "Beetle PSX HW").exists())
        assertEquals("vmu", File(root, "T1212N.A1.bin").readText())
    }

    @Test
    fun `a core's own folder goes to the platforms that use it`() = runTest {
        save("PSP/SAVEDATA/ULUS1/DATA.BIN", "psp")
        save("User/GC/USA/Card A/melee.gci", "gc")
        save("User/Wii/title/save.bin", "wii")
        save("User/Config/Dolphin.ini", "settings")

        assertFalse(File(folder("gb"), "PSP").exists())
        assertEquals("psp", File(folder("psp-minis"), "PSP/SAVEDATA/ULUS1/DATA.BIN").readText())
        assertFalse(File(root, "PSP").exists())

        val gc = folder("gc")
        assertEquals("gc", File(gc, "User/GC/USA/Card A/melee.gci").readText())
        assertEquals("settings", File(gc, "User/Config/Dolphin.ini").readText())
        assertFalse(File(gc, "User/Wii").exists())
        assertEquals("wii", File(folder("wii"), "User/Wii/title/save.bin").readText())
    }

    @Test
    fun `a variant's folder follows its game`() = runTest {
        save("variants/40/Mario.srm", "hack")
        save("variants/41/Other.srm", "other")
        val variant = mockk<GameFileEntity> {
            every { id } returns 40L
            every { gameId } returns 900L
        }
        coEvery { gameFileDao.getById(40L) } returns variant
        gameOn(900L, "snes")

        val snes = folder("snes")

        assertEquals("hack", File(snes, "variants/40/Mario.srm").readText())
        assertEquals("other", File(root, "variants/41/Other.srm").readText())
        assertFalse(File(snes, "variants/41").exists())
    }

    @Test
    fun `it runs once, and again after the folders are reset`() = runTest {
        folder("snes")
        val late = save("Mario.srm", "late")

        folder("snes")
        assertTrue(late.exists())

        folders.forgetSettled()
        assertEquals("late", File(folder("snes"), "Mario.srm").readText())
    }

    @Test
    fun `a save already in the platform folder is never replaced`() = runTest {
        save("snes/Mario.srm", "new")
        val loose = save("Mario.srm", "old")

        assertEquals("new", File(folder("snes"), "Mario.srm").readText())
        assertEquals("old", loose.readText())
    }

    @Test
    fun `a platform with no games on the device waits`() = runTest {
        coEvery { gameDao.countDownloadedByPlatform(any()) } returns 0
        save("T1212N.A1.bin", "vmu")

        assertFalse(folder("snes").exists())
        coVerify(exactly = 0) { rows.repoint(any(), any(), any()) }
    }

    @Test
    fun `moving into a chosen folder drops the platform folders and never mixes two games`() = runTest {
        val chosen = temp.newFolder("chosen")
        save("gb/Tetris.srm", "gb").setLastModified(2_000_000)
        save("nes/Tetris.srm", "nes").setLastModified(1_000_000)
        save("nes/Tetris.rtc", "nes clock").setLastModified(3_000)
        save("psp-minis/PSP/SAVEDATA/A/DATA.BIN", "psp")
        save("Loose.srm", "loose")

        folders.moveAllInto(chosen)

        assertEquals("gb", File(chosen, "Tetris.srm").readText())
        assertFalse(File(chosen, "Tetris.rtc").exists())
        assertEquals("psp", File(chosen, "PSP/SAVEDATA/A/DATA.BIN").readText())
        assertEquals("loose", File(chosen, "Loose.srm").readText())
        assertEquals("nes", File(root, "nes/Tetris.srm").readText())
        val gameBoy = platforms.first { it.slug == "gb" }
        coVerify { rows.repoint(gameBoy, File(root, "gb"), chosen) }
    }

    @Test
    fun `moving into a chosen folder takes the newest copy of a card, not the original left behind`() = runTest {
        val chosen = temp.newFolder("chosen")
        save("T1212N.A1.bin", "old").setLastModified(1_000_000)
        save("snes/T1212N.A1.bin", "old").setLastModified(1_000_000)
        save("dreamcast/T1212N.A1.bin", "played").setLastModified(2_000_000)

        folders.moveAllInto(chosen)

        assertEquals("played", File(chosen, "T1212N.A1.bin").readText())
        assertEquals("old", File(root, "T1212N.A1.bin").readText())
    }

    @Test
    fun `untouched copies of one card leave nothing behind to shadow it later`() = runTest {
        val chosen = temp.newFolder("chosen")
        listOf("card.mcd", "snes/card.mcd", "dreamcast/card.mcd").forEach { save(it, "card").setLastModified(1_000_000) }

        folders.moveAllInto(chosen)

        assertEquals("card", File(chosen, "card.mcd").readText())
        assertEquals(emptyList<File>(), root.walkTopDown().filter { it.isFile }.toList())
    }

    @Test
    fun `an arcade core's folder isn't taken for the platform folder of the same name`() = runTest {
        val fbneo = platform(50L, "fbneo")
        coEvery { platformDao.getAllPlatforms() } returns platforms + fbneo
        coEvery { platformDao.getById(50L) } returns fbneo
        save("fbneo/game.nv", "nvram")

        val folder = folders.folderFor(50L)

        assertEquals("nvram", File(folder, "fbneo/game.nv").readText())
        assertFalse(File(folder, "game.nv").exists())
        assertEquals("nvram", File(folder("snes"), "fbneo/game.nv").readText())
        assertFalse(File(folder("snes"), "fbneo/fbneo").exists())

        val chosen = temp.newFolder("chosen")
        folders.moveAllInto(chosen)
        assertEquals("nvram", File(chosen, "fbneo/game.nv").readText())
        assertFalse(File(chosen, "fbneo.loose").exists())
    }

    private suspend fun folder(slug: String): File = folders.folderFor(platforms.first { it.slug == slug }.id)

    private fun save(path: String, content: String): File =
        File(root, path).apply { parentFile?.mkdirs(); writeText(content) }

    private fun contents(dir: File): Map<String, String> =
        dir.listFiles().orEmpty().filter { it.isFile }.associate { it.name to it.readText() }

    private fun library(vararg games: Pair<String, String>) {
        val paths = games.mapIndexed { i, (slug, file) -> Triple(i + 1L, platforms.first { it.slug == slug }.id, "/roms/$slug/$file") }
        val infos = paths.map { (gameId, onPlatform, path) ->
            mockk<GameLocalPathInfo> {
                every { id } returns gameId
                every { platformId } returns onPlatform
                every { localPath } returns path
            }
        }
        coEvery { gameDao.getGamesWithLocalPathInfo() } returns infos
        coEvery { gameDao.getAllRomPathOwners() } returns paths.map { (id, _, path) -> RomPathOwnerRow(id, path) }
        coEvery { gameDao.countDownloadedByPlatform(any()) } returns 1
    }

    private fun gameOn(gameId: Long, slug: String) {
        val onPlatform = platforms.first { it.slug == slug }.id
        val game = mockk<GameEntity> { every { platformId } returns onPlatform }
        coEvery { gameDao.getById(gameId) } returns game
    }

    private fun recordedAs(file: File, slug: String) {
        gameOn(901L, slug)
        val path = file.absolutePath
        val record = mockk<SaveOwnershipEntity> { every { gameId } returns 901L }
        coEvery { ownershipDao.getLatestByPath(path) } returns record
    }

    private fun platform(platformId: Long, platformSlug: String): PlatformEntity = mockk {
        every { id } returns platformId
        every { slug } returns platformSlug
    }
}
