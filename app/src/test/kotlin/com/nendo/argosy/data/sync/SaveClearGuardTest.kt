package com.nendo.argosy.data.sync

import com.nendo.argosy.data.emulator.definitions.BundledDefinitionsRule
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SaveClearGuardTest {

    @get:Rule
    val definitions = BundledDefinitionsRule()

    private val eden = "/storage/emulated/0/Android/data/dev.eden.eden_emulator/files"
    private val totk = "$eden/nand/user/save/0000000000000000/0123456789ABCDEF0123456789ABCDEF/0100F2C0115B6000"
    private val edenDirs = setOf(eden, "$eden/nand", "$eden/nand/user", "$eden/keys")

    private fun refuses(path: String, sigilRoot: String? = null, dirs: Set<String> = edenDirs) =
        SaveClearGuard.refuses(path, sigilRoot) { it in dirs }

    @Test
    fun `an emulator files folder that holds its nand is refused with or without the game's route`() {
        assertTrue(refuses(eden, sigilRoot = eden))
        assertTrue(refuses(eden, sigilRoot = null))
        assertTrue(refuses("$eden/", sigilRoot = null))
    }

    @Test
    fun `a save root without its anchor folder yet is refused by the game's route`() {
        val custom = "/storage/emulated/0/Emulation/azahar"
        assertTrue(refuses(custom, sigilRoot = custom, dirs = emptySet()))
        assertTrue(refuses("/storage/emulated/0/Emulation", sigilRoot = custom, dirs = emptySet()))
        assertFalse(refuses(custom, sigilRoot = null, dirs = emptySet()))
    }

    @Test
    fun `a custom save root holding its anchor is refused without the route`() {
        val custom = "/storage/emulated/0/Emulation/azahar"
        assertTrue(refuses(custom, sigilRoot = null, dirs = setOf("$custom/sdmc")))
    }

    @Test
    fun `storage volumes and package folders are refused`() {
        listOf(
            "/storage/emulated/0",
            "/storage/emulated/0/Android",
            "/storage/emulated/0/Android/data",
            "/storage/emulated/0/Android/data/dev.eden.eden_emulator",
            "/storage/emulated/0/Android/data/com.example.empty/files",
            "/storage/1234-ABCD",
            "/storage/1234-ABCD/Android/data/org.ppsspp.ppsspp/files",
            "/sdcard",
            "/storage/emulated",
            "/storage",
            ""
        ).forEach { assertTrue(it, refuses(it, dirs = emptySet())) }
    }

    @Test
    fun `one game's save folder below the root can be cleared`() {
        assertFalse(refuses(totk, sigilRoot = eden))
        assertFalse(refuses("/storage/emulated/0/RetroArch/saves/Game.srm", sigilRoot = null, dirs = emptySet()))
        assertFalse(refuses("/storage/emulated/0/Android/data/com.example.empty/files/saves/game.sav", dirs = emptySet()))
    }

    @Test
    fun `a sibling of the root that only shares a name prefix can be cleared`() {
        val root = "/storage/emulated/0/Emulation/azahar"
        assertFalse(refuses("/storage/emulated/0/Emulation/azahar-old/save.bin", sigilRoot = root, dirs = emptySet()))
    }
}
