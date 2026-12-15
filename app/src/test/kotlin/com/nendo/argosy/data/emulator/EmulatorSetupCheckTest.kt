package com.nendo.argosy.data.emulator

import com.nendo.argosy.data.storage.FileAccessLayer
import com.nendo.argosy.data.storage.FileInfo
import com.nendo.argosy.domain.model.EmulatorSetupQuestion
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EmulatorSetupCheckTest {

    private val folder = "/storage/emulated/0/Games/snes"
    private val rom = "$folder/Zelda (USA).sfc"

    private fun entry(name: String, directory: Boolean) =
        FileInfo("$folder/$name", name, directory, !directory, 0, 0)

    private fun fal(entries: List<FileInfo>?) = mockk<FileAccessLayer> {
        every { listFiles(folder) } returns entries
    }

    @Test
    fun `Super ZSNES with no game data folder beside its games still needs the folder picked`() {
        val missing = EmulatorSetupCheck.missing(
            EmulatorRegistry.SUPER_ZSNES_ID, rom, fal(listOf(entry("Zelda (USA).sfc", false)))
        )

        assertEquals(MissingEmulatorSetup(EmulatorSetupQuestion.PICK_GAME_FOLDER, folder), missing)
    }

    @Test
    fun `a game data folder from any game shows Super ZSNES was given the folder`() {
        val entries = listOf(entry("Zelda (USA).sfc", false), entry("Mario (USA).data.szsnes", true))

        assertNull(EmulatorSetupCheck.missing(EmulatorRegistry.SUPER_ZSNES_ID, rom, fal(entries)))
    }

    @Test
    fun `an unreadable folder or another emulator asks nothing`() {
        assertNull(EmulatorSetupCheck.missing(EmulatorRegistry.SUPER_ZSNES_ID, rom, fal(null)))
        assertNull(EmulatorSetupCheck.missing("snes9x", rom, fal(emptyList())))
        assertNull(EmulatorSetupCheck.missing(EmulatorRegistry.SUPER_ZSNES_ID, null, fal(emptyList())))
    }
}
