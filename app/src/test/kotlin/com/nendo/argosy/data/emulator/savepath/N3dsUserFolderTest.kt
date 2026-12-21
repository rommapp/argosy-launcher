package com.nendo.argosy.data.emulator.savepath

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class N3dsUserFolderTest {

    private fun prefs(vararg entries: Pair<String, String>): String =
        "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n" +
            entries.joinToString("\n") { (key, value) -> "    <string name=\"$key\">$value</string>" } +
            "\n    <boolean name=\"FirstApplicationLaunch\" value=\"false\" />\n</map>\n"

    @Test
    fun `azahar's chosen folder gives its sd tree`() {
        val xml = prefs("CITRA_DIRECTORY" to "content://com.android.externalstorage.documents/tree/primary%3ADocuments%2Fazaharrf")

        assertEquals(
            "/storage/emulated/0/Documents/azaharrf/sdmc/Nintendo 3DS",
            N3dsUserFolder.saveRoot(xml, "CITRA_DIRECTORY")
        )
    }

    @Test
    fun `a folder on the sd card keeps its volume`() {
        val xml = prefs("BORKED3DS_DIRECTORY" to "content://com.android.externalstorage.documents/tree/546B-6466%3AEmu%2FBorked")

        assertEquals("/storage/546B-6466/Emu/Borked/sdmc/Nintendo 3DS", N3dsUserFolder.saveRoot(xml, "BORKED3DS_DIRECTORY"))
    }

    @Test
    fun `no chosen folder reports nothing`() {
        assertNull(N3dsUserFolder.saveRoot(prefs("theme" to "dark"), "CITRA_DIRECTORY"))
        assertNull(N3dsUserFolder.saveRoot(prefs("CITRA_DIRECTORY" to ""), "CITRA_DIRECTORY"))
        assertNull(N3dsUserFolder.saveRoot("<map><string", "CITRA_DIRECTORY"))
    }

    @Test
    fun `only the azahar and borked3ds lines have a key`() {
        assertEquals("CITRA_DIRECTORY", N3dsUserFolder.keyFor("azahar"))
        assertEquals("CITRA_DIRECTORY", N3dsUserFolder.keyFor("azaharplus"))
        assertEquals("BORKED3DS_DIRECTORY", N3dsUserFolder.keyFor("borked3ds"))
        assertNull(N3dsUserFolder.keyFor("citra_mmj"))
    }
}
