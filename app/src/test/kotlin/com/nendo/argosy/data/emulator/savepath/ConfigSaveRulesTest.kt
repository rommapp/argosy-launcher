package com.nendo.argosy.data.emulator.savepath

import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.SavePathRegistry
import com.nendo.argosy.data.emulator.config.ConfigFileLocation
import com.nendo.argosy.data.emulator.definitions.BundledDefinitionsRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

class ConfigSaveRulesTest {

    @get:Rule
    val definitions = BundledDefinitionsRule()

    private fun saveRoot(configId: String, text: String, dataRoot: String = DATA_ROOT): String? =
        ConfigSaveRules.ruleFor(configId)!!.saveRoot(text, dataRoot)

    private fun prefs(vararg entries: Pair<String, String>): String =
        "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n" +
            entries.joinToString("\n") { (key, value) -> "    <string name=\"$key\">$value</string>" } +
            "\n</map>\n"

    @Test
    fun `every rule key is a save-config id the registry hands out`() {
        val asked = listOf(
            "azahar" to "3ds", "borked3ds" to "3ds",
            "eden" to "switch", "citron" to "switch",
            "dolphin" to "wii", "dolphin_mmjr" to "wii",
            "duckstation" to "psx",
            "aethersx2" to "ps2", "armsx2_refresh" to "ps2",
            "ppsspp" to "psp", "ppsspp_gold" to "psp",
            "vita3k" to "vita", "vita3k-zx" to "vita",
            "cemu" to "wiiu", "cemu_watermelonu" to "wiiu"
        )
        asked.forEach { (emulatorId, platform) ->
            val configId = SavePathRegistry.getConfigForPlatformIncludingUnsupported(emulatorId, platform)?.emulatorId
                ?: error("$emulatorId has no $platform save config")
            assertNotNull("$emulatorId on $platform -> $configId", ConfigSaveRules.ruleFor(configId))
            assertNotNull(configId, EmulatorRegistry.getById(ConfigSaveRules.emulatorIdOf(configId)))
        }
    }

    @Test
    fun `dolphin reports nothing for gamecube, whose folders are set only by hand`() {
        val configId = SavePathRegistry.getConfigForPlatform("dolphin", "gc")!!.emulatorId
        assertNull(ConfigSaveRules.ruleFor(configId))
    }

    @Test
    fun `azahar keeps its prefs key per fork`() {
        val rule = ConfigSaveRules.ruleFor("borked3ds")!!
        assertEquals(ConfigFileLocation.PACKAGE_DATA, rule.location)
        assertEquals(listOf("shared_prefs/io.github.borked3ds.android_preferences.xml"), rule.relativePaths("io.github.borked3ds.android"))
        assertNull(saveRoot("borked3ds", prefs("CITRA_DIRECTORY" to "/storage/emulated/0/Other")))
        assertEquals(
            "/storage/emulated/0/Emu/Borked/sdmc/Nintendo 3DS",
            saveRoot("borked3ds", prefs("BORKED3DS_DIRECTORY" to "/storage/emulated/0/Emu/Borked"))
        )
    }

    @Test
    fun `eden reads the nand folder it writes on the device`() {
        val ini = """
            [Data%20Storage]
            nand_directory\default=false
            nand_directory=/storage/emulated/0/Android/data/dev.eden.eden_emulator/files/nand
            save_directory\default=true
            save_directory=
            [UI]
            Paths\nand_directory\default=false
            Paths\nand_directory=/storage/emulated/0/Emu/EdenNand
            Paths\save_directory\default=true
            Paths\save_directory=
        """.trimIndent()

        assertEquals("/storage/emulated/0/Emu/EdenNand/user/save", saveRoot("eden", ini))
    }

    @Test
    fun `eden's own save folder wins over its nand`() {
        val ini = """
            [UI]
            Paths\nand_directory=/storage/emulated/0/Emu/EdenNand
            Paths\save_directory=/storage/546B-6466/EdenSaves/
        """.trimIndent()

        assertEquals("/storage/546B-6466/EdenSaves/user/save", saveRoot("eden", ini))
    }

    @Test
    fun `eden falls back to the shared data storage section, then its own nand`() {
        val shared = "[Data Storage]\nnand_directory=/storage/emulated/0/Nand\n"
        assertEquals("/storage/emulated/0/Nand/user/save", saveRoot("sudachi", shared))
        assertEquals("$DATA_ROOT/nand/user/save", saveRoot("eden", "[UI]\nPaths\\nand_directory=\n"))
    }

    @Test
    fun `dolphin's nand root replaces the wii folder`() {
        val configId = SavePathRegistry.getConfigForPlatform("dolphin", "wii")!!.emulatorId
        assertEquals(
            "/storage/emulated/0/WiiNand/title/00010000",
            saveRoot(configId, "[General]\nNANDRootPath = /storage/emulated/0/WiiNand/\n")
        )
        assertNull(saveRoot(configId, "[General]\nNANDRootPath = \n"))
        assertNull(saveRoot(configId, "[Core]\nGCIFolderAPathOverride = /x\n"))
    }

    @Test
    fun `duckstation's card folder resolves against its data root`() {
        assertEquals("$DATA_ROOT/cards", saveRoot("duckstation", "[MemoryCards]\nDirectory = cards\n"))
        assertEquals("/storage/emulated/0/PSX/cards", saveRoot("duckstation", "[MemoryCards]\nDirectory = /storage/emulated/0/PSX/cards/\n"))
        assertNull(saveRoot("duckstation", "[MemoryCards]\nCard1Type = PerGameTitle\n"))
    }

    @Test
    fun `armsx2 follows the data folder its setup chose`() {
        assertEquals(
            "/storage/546B-6466/Android/data/com.armsx2/files/memcards",
            saveRoot("armsx2_refresh", prefs("systemDir" to "/storage/546B-6466/Android/data/com.armsx2/files"))
        )
        assertEquals(
            "/storage/emulated/0/PS2/memcards",
            saveRoot("armsx2_refresh", prefs("systemDir" to "content://com.android.externalstorage.documents/tree/primary%3APS2"))
        )
        assertNull(saveRoot("armsx2_refresh", prefs("config.global" to "{}")))
    }

    @Test
    fun `pcsx2 builds name their card folder in the ini`() {
        assertEquals("$DATA_ROOT/cards", saveRoot("aethersx2", "[Folders]\nMemoryCards = cards\n"))
        assertNull(saveRoot("aethersx2", "[MemoryCards]\nSlot1_Filename = Mcd001.ps2\n"))
    }

    @Test
    fun `ppsspp reads the stick it was pointed at`() {
        assertEquals(
            "/storage/emulated/0/Games/PSP/SAVEDATA",
            saveRoot("ppsspp", "content://com.android.externalstorage.documents/tree/primary%3AGames")
        )
        assertEquals("/storage/emulated/0/Games/PSP/SAVEDATA", saveRoot("ppsspp_gold", "/storage/emulated/0/Games/PSP\n"))
        assertNull(saveRoot("ppsspp", ""))
    }

    @Test
    fun `vita3k appends the user save folder to its pref path`() {
        val yml = "---\nbackend-renderer: Vulkan\npref-path: /storage/emulated/0/Android/data/org.vita3k.emulator.ikhoeyZX/files/vita/\n...\n"
        assertEquals(
            "/storage/emulated/0/Android/data/org.vita3k.emulator.ikhoeyZX/files/vita/ux0/user/00/savedata",
            saveRoot("vita3k-zx", yml)
        )
        assertEquals("$DATA_ROOT/vita/ux0/user/00/savedata", saveRoot("vita3k", "pref-path: \"\"\n"))
    }

    @Test
    fun `cemu follows a chosen mlc folder and leaves the default alone`() {
        val chosen = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<content>\n<mlc_path>/storage/emulated/0/mlc</mlc_path>\n</content>\n"
        assertEquals("/storage/emulated/0/mlc/usr/save/00050000", saveRoot("cemu", chosen))
        assertNull(saveRoot("cemu", "<?xml version=\"1.0\"?>\n<content>\n<mlc_path></mlc_path>\n</content>\n"))
    }

    private companion object {
        const val DATA_ROOT = "/storage/emulated/0/Android/data/pkg/files"
    }
}
