package com.nendo.argosy.data.emulator

import android.content.Context
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.GameFileDao
import com.nendo.argosy.data.local.dao.StateOwnershipDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.GameFileEntity
import com.nendo.argosy.data.local.entity.RomPathOwnerRow
import com.nendo.argosy.data.local.entity.StateOwnershipEntity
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

class BuiltinStateFoldersTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val gameDao = mockk<GameDao>()
    private val gameFileDao = mockk<GameFileDao>()
    private val ownershipDao = mockk<StateOwnershipDao>(relaxed = true)
    private lateinit var root: File
    private lateinit var folders: BuiltinStateFolders

    private val gameBoyTetris = game(id = 1L, slug = "gb", path = "/roms/gb/Tetris.gb")
    private val nesTetris = game(id = 2L, slug = "nes", path = "/roms/nes/Tetris.nes")

    @Before
    fun setUp() {
        val context = mockk<Context> { every { filesDir } returns temp.root }
        root = AppPaths.libretroStatesDir(temp.root).apply { mkdirs() }
        coEvery { ownershipDao.get(any(), any()) } returns null
        coEvery { gameFileDao.getFilesForGame(any()) } returns emptyList()
        library(gameBoyTetris)
        folders = BuiltinStateFolders(context, gameDao, gameFileDao, ownershipDao)
    }

    @Test
    fun `a game's loose states move to its platform's folder with their side files and records`() = runTest {
        val auto = loose("Tetris.state.auto", "auto").apply { setLastModified(1_600_000_000_000) }
        loose("Tetris.state.auto.png", "picture")
        loose("Tetris.state.auto.sram", "record")
        loose("Tetris.state3", "three")
        loose("Tetris.state.q1", "quick")

        val folder = folders.folderFor(gameBoyTetris)

        assertEquals(File(root, "gb"), folder)
        assertEquals("auto", File(folder, "Tetris.state.auto").readText())
        assertEquals(1_600_000_000_000, File(folder, "Tetris.state.auto").lastModified())
        assertEquals("picture", File(folder, "Tetris.state.auto.png").readText())
        assertEquals("record", File(folder, "Tetris.state.auto.sram").readText())
        assertEquals("three", File(folder, "Tetris.state3").readText())
        assertEquals("quick", File(folder, "Tetris.state.q1").readText())
        assertTrue(root.listFiles().orEmpty().none { it.isFile })
        coVerify { ownershipDao.relocateStatePaths(auto.absolutePath, File(folder, "Tetris.state.auto").absolutePath) }
    }

    @Test
    fun `states named after the first disc of a CD 1 set move with its playlist`() = runTest {
        val dir = temp.newFolder("psx")
        listOf("Chrono_CD1.chd", "Chrono_CD2.chd").forEach { File(dir, it).writeText("disc") }
        val playlist = File(dir, "Chrono Cross.m3u").apply { writeText("Chrono_CD1.chd\nChrono_CD2.chd") }
        val chrono = game(id = 3L, slug = "psx", path = playlist.absolutePath)
        library(chrono)
        loose("Chrono_CD1.state.auto", "auto")
        val second = loose("Chrono_CD2.state", "second disc")

        val folder = folders.folderFor(chrono)

        assertEquals("auto", File(folder, "Chrono_CD1.state.auto").readText())
        assertTrue(second.exists())
    }

    @Test
    fun `a longer name that starts the same is another game's`() = runTest {
        val other = loose("Tetris 2.state", "other")

        folders.folderFor(gameBoyTetris)

        assertEquals("other", other.readText())
    }

    @Test
    fun `a name shared with another platform moves only by its record`() = runTest {
        library(gameBoyTetris, nesTetris)
        val nesState = loose("Tetris.state", "nes")
        val gameBoyState = loose("Tetris.state1", "gb")
        val unknown = loose("Tetris.state2", "unknown")
        recordedAs(nesState, nesTetris)
        recordedAs(gameBoyState, gameBoyTetris)

        val gameBoy = folders.folderFor(gameBoyTetris)
        assertEquals(listOf("Tetris.state1"), gameBoy.list().orEmpty().toList())
        assertEquals("nes", nesState.readText())

        val nes = folders.folderFor(nesTetris)
        assertEquals(listOf("Tetris.state"), nes.list().orEmpty().toList())
        assertEquals("unknown", unknown.readText())
    }

    @Test
    fun `a slot the platform folder already has is kept and so is the loose one`() = runTest {
        val loose = loose("Tetris.state", "old")
        val placed = File(root, "gb/Tetris.state").apply { parentFile?.mkdirs(); writeText("new") }

        folders.folderFor(gameBoyTetris)

        assertEquals("new", placed.readText())
        assertEquals("old", loose.readText())
    }

    @Test
    fun `a variant's folder follows its game`() = runTest {
        val variant = mockk<GameFileEntity> { every { id } returns 40L }
        coEvery { gameFileDao.getFilesForGame(1L) } returns listOf(variant)
        File(root, "variants/40/Tetris.state").apply { parentFile?.mkdirs(); writeText("hack") }
        val other = File(root, "variants/41/Tetris.state").apply { parentFile?.mkdirs(); writeText("other") }

        val folder = folders.folderFor(gameBoyTetris)

        assertEquals("hack", File(folder, "variants/40/Tetris.state").readText())
        assertEquals("other", other.readText())
    }

    @Test
    fun `states from before the flat layout keep their channel folder`() = runTest {
        File(root, "default/Tetris.state").apply { parentFile?.mkdirs(); writeText("legacy") }

        val folder = folders.folderFor(gameBoyTetris)

        assertEquals("legacy", File(folder, "default/Tetris.state").readText())
    }

    @Test
    fun `moving into a chosen folder drops the platform folders and never mixes two games`() = runTest {
        val chosen = temp.newFolder("chosen")
        File(chosen, "Tetris.state").writeText("already there")
        File(root, "gb/Tetris.state").apply { parentFile?.mkdirs(); writeText("gb") }
        File(root, "gb/variants/40/Tetris.state").apply { parentFile?.mkdirs(); writeText("hack") }
        val nes = File(root, "nes/Tetris.state1").apply { parentFile?.mkdirs(); writeText("nes") }
        File(root, "nes/Zelda.state").writeText("zelda")

        folders.moveAllInto(chosen)

        assertEquals("gb", File(chosen, "Tetris.state").readText())
        assertEquals("hack", File(chosen, "variants/40/Tetris.state").readText())
        assertEquals("zelda", File(chosen, "Zelda.state").readText())
        assertEquals("nes", nes.readText())
        assertFalse(File(chosen, "Tetris.state1").exists())
    }

    @Test
    fun `states put back in the root are picked up after a reset`() = runTest {
        folders.folderFor(gameBoyTetris)
        val returned = loose("Tetris.state", "returned")
        folders.folderFor(gameBoyTetris)
        assertTrue(returned.exists())

        folders.forgetSettled()
        val folder = folders.folderFor(gameBoyTetris)

        assertEquals("returned", File(folder, "Tetris.state").readText())
    }

    private fun loose(name: String, content: String): File = File(root, name).apply { writeText(content) }

    private fun library(vararg games: GameEntity) {
        coEvery { gameDao.getAllRomPathOwners() } returns games.map { RomPathOwnerRow(it.id, it.localPath!!) }
        games.associateBy { it.id }.forEach { (id, game) -> coEvery { gameDao.getById(id) } returns game }
    }

    private fun recordedAs(state: File, game: GameEntity) {
        val ownerId = game.id
        val path = state.absolutePath
        val row = mockk<StateOwnershipEntity> { every { gameId } returns ownerId }
        coEvery { ownershipDao.get(path, EmulatorRegistry.BUILTIN_ID) } returns row
    }

    private fun game(id: Long, slug: String, path: String): GameEntity = mockk {
        every { this@mockk.id } returns id
        every { platformSlug } returns slug
        every { localPath } returns path
        every { isMultiDisc } returns false
    }
}
