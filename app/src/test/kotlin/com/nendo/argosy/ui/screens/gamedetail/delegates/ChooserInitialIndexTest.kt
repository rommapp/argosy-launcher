package com.nendo.argosy.ui.screens.gamedetail.delegates

import com.nendo.argosy.data.sync.platform.MemcardInfo
import org.junit.Assert.assertEquals
import org.junit.Test

class ChooserInitialIndexTest {

    private val packages = listOf("com.example.launcher", "app.gamenative", "com.droiddeck")

    @Test
    fun `a game following the automatic launcher opens on Automatic`() {
        assertEquals(0, steamLauncherInitialIndex(packages, "app.gamenative", isAutomatic = true))
    }

    @Test
    fun `a manually chosen launcher opens on its row below Automatic`() {
        assertEquals(2, steamLauncherInitialIndex(packages, "app.gamenative", isAutomatic = false))
        assertEquals(3, steamLauncherInitialIndex(packages, "com.droiddeck", isAutomatic = false))
    }

    @Test
    fun `a manually chosen launcher that is no longer installed opens on Automatic`() {
        assertEquals(0, steamLauncherInitialIndex(packages, "com.removed", isAutomatic = false))
        assertEquals(0, steamLauncherInitialIndex(packages, null, isAutomatic = false))
    }

    private fun card(name: String, path: String) =
        MemcardInfo(name = name, path = path, gameFolderCount = 0, lastModified = 0L, isDefault = false)

    private val cards = listOf(card("Mcd001", "/cards/Mcd001.ps2"), card("Mcd002", "/cards/Mcd002.ps2"))

    @Test
    fun `a game on the inherited card opens the memcard picker on the default row`() {
        val state = PerGameSettingsState(memcardCards = cards, selectedMemcardPath = null)

        assertEquals(0, state.memcardPickerInitialIndex)
    }

    @Test
    fun `a game with its own card opens the memcard picker on that card`() {
        val state = PerGameSettingsState(memcardCards = cards, selectedMemcardPath = "/cards/Mcd002.ps2")

        assertEquals(2, state.memcardPickerInitialIndex)
    }

    @Test
    fun `a game whose card is gone opens the memcard picker on the default row`() {
        val state = PerGameSettingsState(memcardCards = cards, selectedMemcardPath = "/cards/Gone.ps2")

        assertEquals(0, state.memcardPickerInitialIndex)
    }
}
