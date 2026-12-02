package com.nendo.argosy.ui.components

import com.nendo.argosy.data.local.entity.PageBackgroundKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PendingBackgroundFileTest {

    private val file = GridPageSettings(backgroundKind = PageBackgroundKind.FILE, backgroundPath = "/sdcard/a.png")
    private val art = GridPageSettings(backgroundKind = PageBackgroundKind.GAME_ART, backgroundPath = "/sdcard/art.png")

    @Test
    fun `the page waiting on a backdrop file hands over the file it shows`() {
        val state = CustomGridState(pageSettings = mapOf(2 to file), pendingBackgroundPage = 2)

        assertEquals("/sdcard/a.png", state.pendingBackgroundFile)
    }

    @Test
    fun `a section waiting on a backdrop file reads the section, not its page`() {
        val state = CustomGridState(
            pageSettings = mapOf(0 to file),
            sectionSettings = mapOf(4 to file.copy(backgroundPath = "/sdcard/section.png")),
            pendingBackgroundPage = 0,
            pendingBackgroundSection = 4
        )

        assertEquals("/sdcard/section.png", state.pendingBackgroundFile)
    }

    @Test
    fun `a section with no backdrop of its own hands over nothing even when its page has one`() {
        val state = CustomGridState(
            pageSettings = mapOf(0 to file),
            pendingBackgroundPage = 0,
            pendingBackgroundSection = 4
        )

        assertNull(state.pendingBackgroundFile)
    }

    @Test
    fun `game art and an idle chooser hand over nothing`() {
        assertNull(CustomGridState(pageSettings = mapOf(1 to art), pendingBackgroundPage = 1).pendingBackgroundFile)
        assertNull(CustomGridState(pageSettings = mapOf(1 to file)).pendingBackgroundFile)
    }
}
