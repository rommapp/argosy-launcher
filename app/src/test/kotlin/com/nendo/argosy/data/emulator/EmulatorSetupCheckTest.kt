package com.nendo.argosy.data.emulator

import com.nendo.argosy.data.storage.FileAccessLayer
import com.nendo.argosy.data.storage.FileInfo
import com.nendo.argosy.domain.model.EmulatorSetupQuestion
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EmulatorSetupCheckTest {

    private val folder = "/storage/emulated/0/Games/snes"
    private val rom = "$folder/Zelda (USA).sfc"
    private val gameFolder = "$folder/Super Mario World"
    private val romInGameFolder = "$gameFolder/Super Mario World (USA).sfc"
    private val snesGrant = GrantedTree("primary:Games/snes", "primary", "Games/snes")

    private fun entry(name: String, directory: Boolean) =
        FileInfo("$folder/$name", name, directory, !directory, 0, 0)

    private fun fal(entries: List<FileInfo>?) = mockk<FileAccessLayer> {
        every { listFiles(folder) } returns entries
    }

    @Test
    fun `without root, Super ZSNES with no game data folder beside its games still needs the folder picked`() {
        val missing = EmulatorSetupCheck.missingFor(rom, null, emptyList(), fal(listOf(entry("Zelda (USA).sfc", false))))

        assertEquals(MissingEmulatorSetup(EmulatorSetupQuestion.PICK_GAME_FOLDER, folder), missing)
    }

    @Test
    fun `without root, a game data folder from any game shows Super ZSNES was given the folder`() {
        val entries = listOf(entry("Zelda (USA).sfc", false), entry("Mario (USA).data.szsnes", true))

        assertNull(EmulatorSetupCheck.missingFor(rom, null, emptyList(), fal(entries)))
    }

    @Test
    fun `without root, an unreadable folder asks nothing`() {
        assertNull(EmulatorSetupCheck.missingFor(rom, null, emptyList(), fal(null)))
    }

    @Test
    fun `with root, a granted platform folder covers a game in its own folder without listing it`() {
        val fal = mockk<FileAccessLayer>()

        assertNull(EmulatorSetupCheck.missingFor(romInGameFolder, listOf(snesGrant), listOf(folder), fal))
        verify(exactly = 0) { fal.listFiles(any()) }
    }

    @Test
    fun `with root and no granted folder above the game, the platform folder holding it is the one to pick`() {
        val grants = listOf(GrantedTree("primary:Games/nes", "primary", "Games/nes"))

        assertEquals(
            MissingEmulatorSetup(EmulatorSetupQuestion.PICK_GAME_FOLDER, folder),
            EmulatorSetupCheck.missingFor(romInGameFolder, grants, listOf("/storage/emulated/0/Games", folder), mockk())
        )
    }

    @Test
    fun `with root and no grants, a game outside every platform folder asks for its own folder`() {
        assertEquals(
            MissingEmulatorSetup(EmulatorSetupQuestion.PICK_GAME_FOLDER, gameFolder),
            EmulatorSetupCheck.missingFor(romInGameFolder, emptyList(), listOf("/storage/emulated/0/Games/nes"), mockk())
        )
    }

    @Test
    fun `another emulator or no rom asks nothing`() = runTest {
        val grantReader = mockk<DocumentTreeGrantReader>()
        val check = EmulatorSetupCheck(fal(emptyList()), grantReader, mockk())

        assertNull(check.missing("snes9x", "com.explusalpha.Snes9xPlus", rom, 1L, "snes"))
        assertNull(check.missing(EmulatorRegistry.SUPER_ZSNES_ID, "com.zsnes.superzsnes", null, 1L, "snes"))
        io.mockk.coVerify(exactly = 0) { grantReader.treesHeldBy(any()) }
    }

    @Test
    fun `the grants read are those of the package being launched`() = runTest {
        val grantReader = mockk<DocumentTreeGrantReader> {
            coEvery { treesHeldBy("com.zsnes.superzsnes") } returns listOf(snesGrant)
        }
        val check = EmulatorSetupCheck(mockk(), grantReader, mockk {
            coEvery { romRootsForPlatform(1L, "snes") } returns listOf(java.io.File(folder))
        })

        assertNull(check.missing(EmulatorRegistry.SUPER_ZSNES_ID, "com.zsnes.superzsnes", romInGameFolder, 1L, "snes"))
    }
}
