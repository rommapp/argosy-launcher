package com.nendo.argosy.data.emulator.savepath

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MelonDsSaveLocationTest {

    private val romName = "Castlevania - Portrait of Ruin (Europe) (En,Fr,De,Es,It).nds"
    private val romsTree = "content://com.android.externalstorage.documents/tree/primary%3AROMs%2Fnds"

    private fun romData(fileName: String = romName) = """
        [{"name":"CASTLEVANIA","developerName":"Konami","fileName":"$fileName",
          "uri":"$romsTree/document/primary%3AROMs%2Fnds%2FCastlevania.nds",
          "parentTreeUri":"$romsTree/document/primary%3AROMs%2Fnds",
          "config":{},"isDsiWareTitle":false,"retroAchievementsHash":""}]
    """.trimIndent()

    private fun prefs(useRomDir: Boolean?, sramDir: String? = null) = buildString {
        append("<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n")
        useRomDir?.let { append("    <boolean name=\"use_rom_dir\" value=\"$it\" />\n") }
        sramDir?.let { append("    <set name=\"sram_dir\">\n        <string>$it</string>\n    </set>\n") }
        append("    <string name=\"theme\">dark</string>\n</map>\n")
    }

    private fun decide(prefsXml: String?, romDataJson: String?, entrySize: Long? = null, romSize: Long? = null): String? {
        val parsed = MelonDsSaveLocation.parsePrefs(prefsXml)!!
        val library = MelonDsSaveLocation.libraryFolder(romDataJson, romName, romSize) { entrySize }
        return MelonDsSaveLocation.saveDir(parsed, library)
    }

    @Test
    fun `a ROM in the emulator library saves beside it by default`() {
        assertEquals("/storage/emulated/0/ROMs/nds", decide(prefs(useRomDir = null), romData()))
        assertEquals("/storage/emulated/0/ROMs/nds", decide(null, romData()))
    }

    @Test
    fun `a ROM the library does not list saves in the app folder`() {
        assertNull(decide(prefs(useRomDir = true), null))
        assertNull(decide(prefs(useRomDir = true), romData(fileName = "Other.nds")))
        assertNull(decide(prefs(useRomDir = true), "[]"))
    }

    @Test
    fun `a library entry of another size is a different ROM`() {
        assertNull(decide(prefs(useRomDir = true), romData(), entrySize = 100, romSize = 200))
        assertEquals("/storage/emulated/0/ROMs/nds", decide(prefs(useRomDir = true), romData(), entrySize = 200, romSize = 200))
    }

    @Test
    fun `a chosen save folder wins only with save next to ROM off`() {
        val chosen = "content://com.android.externalstorage.documents/tree/4A21-0000%3ASaves%2FDS"
        assertEquals("/storage/4A21-0000/Saves/DS", decide(prefs(useRomDir = false, sramDir = chosen), romData()))
        assertEquals("/storage/emulated/0/ROMs/nds", decide(prefs(useRomDir = true, sramDir = chosen), romData()))
        assertEquals("/storage/4A21-0000/Saves/DS", decide(prefs(useRomDir = false, sramDir = chosen), null))
    }

    @Test
    fun `save next to ROM off with no folder chosen still saves beside a library ROM`() {
        assertEquals("/storage/emulated/0/ROMs/nds", decide(prefs(useRomDir = false), romData()))
    }

    @Test
    fun `unreadable settings are not mistaken for defaults`() {
        assertNull(MelonDsSaveLocation.parsePrefs("<map><boolean"))
    }

    @Test
    fun `document and tree links name their folders`() {
        assertEquals(
            "/storage/emulated/0/ROMs/nds/Game.nds",
            MelonDsSaveLocation.pathOf("$romsTree/document/primary%3AROMs%2Fnds%2FGame.nds")
        )
        assertEquals("/storage/emulated/0", MelonDsSaveLocation.pathOf("content://com.android.externalstorage.documents/tree/primary%3A"))
        assertNull(MelonDsSaveLocation.pathOf("content://media/external/file/12"))
    }
}
