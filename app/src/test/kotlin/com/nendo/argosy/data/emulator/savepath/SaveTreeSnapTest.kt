package com.nendo.argosy.data.emulator.savepath

import com.nendo.argosy.data.emulator.SavePathRegistry
import com.nendo.argosy.data.emulator.definitions.BundledDefinitionsRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SaveTreeSnapTest {

    @get:Rule
    val definitions = BundledDefinitionsRule()

    private val builtin3ds = listOf(listOf("Azahar", "sdmc", "Nintendo 3DS"))
    private val saves = "/storage/emulated/0/Argosy/saves"

    @Test
    fun `a pick inside the appended layout climbs back above it`() {
        assertEquals(saves, SaveTreeSnap.baseAbove("$saves/Azahar", builtin3ds))
        assertEquals(saves, SaveTreeSnap.baseAbove("$saves/Azahar/sdmc", builtin3ds))
        assertEquals(saves, SaveTreeSnap.baseAbove("$saves/azahar/sdmc/Nintendo 3DS/", builtin3ds))
        assertEquals(saves, SaveTreeSnap.baseAbove("$saves/Azahar/sdmc/Nintendo 3DS/0000/title", builtin3ds))
    }

    @Test
    fun `a pick outside the layout stays as picked`() {
        assertEquals(saves, SaveTreeSnap.baseAbove("$saves/", builtin3ds))
        assertEquals("$saves/Azahar Old", SaveTreeSnap.baseAbove("$saves/Azahar Old", builtin3ds))
        assertEquals("$saves/Azahar/backup", SaveTreeSnap.baseAbove("$saves/Azahar/backup", builtin3ds))
    }

    @Test
    fun `packaged patterns give the chain below their root token`() {
        assertEquals(listOf("Azahar", "sdmc", "Nintendo 3DS"), SaveTreeSnap.chainOf("{builtinSaves}/Azahar/sdmc/Nintendo 3DS"))
        assertEquals(null, SaveTreeSnap.chainOf("{builtinSaves}/{gameId}"))
    }

    private fun snapFor(emulator: String, platform: String, path: String, dirs: Set<String>): String =
        SaveTreeSnap.snapOverride(path, SavePathRegistry.getConfigForPlatform(emulator, platform)!!) { it in dirs }

    @Test
    fun `a gamecube override inside a memory card folder climbs to the GC root`() {
        val gc = "/storage/emulated/0/dolphin-emu/GC"
        assertEquals(gc, snapFor("dolphin", "gc", "$gc/USA/Card A", emptySet()))
    }

    @Test
    fun `a switch override at nand walks down to the save root`() {
        val files = "/storage/emulated/0/Android/data/dev.eden.eden_emulator/files"
        assertEquals("$files/nand/user/save", snapFor("eden", "switch", "$files/nand", emptySet()))
        assertEquals("$files/nand/user/save", snapFor("eden", "switch", files, setOf("$files/nand")))
    }

    @Test
    fun `a ps3 folder holding savedata directly resolves to it`() {
        val custom = "/storage/emulated/0/ps3"
        assertEquals("$custom/savedata", snapFor("aps3e", "ps3", custom, setOf("$custom/savedata")))
    }

    @Test
    fun `an xbox 360 path inside a profile trims back to content`() {
        val content = "/storage/emulated/0/Android/data/xendroid.compose/files/compose/content"
        assertEquals(content, snapFor("xendroid", "xbox360", "$content/E0000123456789AB/4D5307E6", emptySet()))
    }
}
