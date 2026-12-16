package com.nendo.argosy.ui.components

import com.nendo.argosy.data.local.entity.PageAudioKind
import com.nendo.argosy.data.local.entity.PageBackgroundKind
import com.nendo.argosy.domain.model.GridCell
import com.nendo.argosy.domain.model.HomeScrollAxis
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GridDefaultBackdropTest {

    private val shared = GridBackdrop(
        kind = PageBackgroundKind.GAME_ART,
        path = "/shared.png",
        gameId = 7L,
        blurPercent = 40,
        dimPercent = 60
    )

    private val ownFile = GridPageSettings(
        backgroundKind = PageBackgroundKind.FILE,
        backgroundPath = "/own.png",
        blurPercent = 10,
        dimPercent = 20
    )

    @Test
    fun `a page with its own backdrop keeps it and its own blur and dim`() {
        assertEquals(ownFile, ownFile.withDefaultBackdrop(shared))
    }

    @Test
    fun `a page with no backdrop shows the shared one with the shared blur and dim`() {
        val bare = GridPageSettings(blurPercent = 90, dimPercent = 95)

        val resolved = bare.withDefaultBackdrop(shared)

        assertEquals(PageBackgroundKind.GAME_ART, resolved.backgroundKind)
        assertEquals("/shared.png", resolved.backgroundPath)
        assertEquals(7L, resolved.backgroundGameId)
        assertEquals(40 to 60, resolved.blurPercent to resolved.dimPercent)
    }

    @Test
    fun `blur and dim follow whichever source supplies the image`() {
        val sharedUnset = shared.copy(blurPercent = null, dimPercent = null)

        assertEquals(10 to 20, ownFile.withDefaultBackdrop(sharedUnset).let { it.blurPercent to it.dimPercent })
        val bareWithLook = GridPageSettings(blurPercent = 10, dimPercent = 20)
        assertEquals(null to null, bareWithLook.withDefaultBackdrop(sharedUnset).let { it.blurPercent to it.dimPercent })
    }

    @Test
    fun `a backdrop with no blur of its own draws the default page blur of forty`() {
        val unset = ownFile.copy(blurPercent = null)

        assertEquals(40, unset.backdropBlurPercent)
        assertEquals(40, unset.withDefaultBackdrop(shared.copy(blurPercent = null)).backdropBlurPercent)
    }

    @Test
    fun `a backdrop's own blur wins over the default page blur`() {
        assertEquals(10, ownFile.backdropBlurPercent)
        assertEquals(0, ownFile.copy(blurPercent = 0).backdropBlurPercent)
        assertEquals(25, GridPageSettings().withDefaultBackdrop(shared.copy(blurPercent = 25)).backdropBlurPercent)
    }

    @Test
    fun `a page with no backdrop and nothing shared stays bare`() {
        val bare = GridPageSettings(dimPercent = 30)

        assertEquals(bare, bare.withDefaultBackdrop(null))
    }

    @Test
    fun `the shared backdrop never replaces the page's sound`() {
        val playing = GridPageSettings(audioKind = PageAudioKind.THEME, audioPath = "/t.ogg")

        val resolved = playing.withDefaultBackdrop(shared)

        assertEquals(PageAudioKind.THEME to "/t.ogg", resolved.audioKind to resolved.audioPath)
    }

    @Test
    fun `the chooser offers no backdrop and nothing else while nothing is shared and the page has none`() {
        assertEquals(listOf(PageChooserAction.ClearBackdrop), sharedBackdropActions(GridPageSettings(), null))
    }

    @Test
    fun `the chooser offers sharing a page's own backdrop while nothing is shared`() {
        assertEquals(
            listOf(PageChooserAction.ClearBackdrop, PageChooserAction.UseBackdropForAllPages),
            sharedBackdropActions(ownFile, null)
        )
    }

    @Test
    fun `a page with its own backdrop beside a shared one can share it, return to the shared one, or remove it`() {
        assertEquals(
            listOf(
                PageChooserAction.UseBackdropForAllPages,
                PageChooserAction.UseDefaultBackdrop,
                PageChooserAction.ClearDefaultBackdrop
            ),
            sharedBackdropActions(ownFile, shared)
        )
    }

    @Test
    fun `a page whose own backdrop is already the shared one is not offered sharing it again`() {
        assertEquals(
            listOf(PageChooserAction.UseDefaultBackdrop, PageChooserAction.ClearDefaultBackdrop),
            sharedBackdropActions(ownFile, ownFile.toBackdrop())
        )
    }

    @Test
    fun `a page showing the shared backdrop is offered only removing it`() {
        assertEquals(listOf(PageChooserAction.ClearDefaultBackdrop), sharedBackdropActions(GridPageSettings(), shared))
    }

    @Test
    fun `the grid's current look resolves through the shared backdrop`() {
        val grid = CustomGridState(pageSettings = mapOf(1 to ownFile), defaultBackdrop = shared)

        assertTrue(grid.followsDefaultBackdrop)
        assertEquals("/shared.png", grid.currentPageSettings.backgroundPath)
        assertEquals("/shared.png", grid.shownPageSettings.backgroundPath)
        val onOwnPage = grid.copy(page = 1)
        assertFalse(onOwnPage.followsDefaultBackdrop)
        assertEquals("/own.png", onOwnPage.shownPageSettings.backgroundPath)
    }

    @Test
    fun `a scrolling grid's section with no backdrop shows the shared one`() {
        val grid = CustomGridState(
            columns = 4,
            rows = 3,
            scrollAxis = HomeScrollAxis.VERTICAL,
            cell = GridCell(0, 5),
            sectionSettings = mapOf(0 to ownFile, 4 to GridPageSettings(dimPercent = 5)),
            defaultBackdrop = shared
        )

        assertEquals("/shared.png", grid.shownPageSettings.backgroundPath)
        assertEquals(60, grid.shownPageSettings.dimPercent)
        assertEquals("/own.png", grid.copy(cell = GridCell(0, 1)).shownPageSettings.backgroundPath)
    }

    private fun previewing(action: PageChooserAction, look: GridPageSettings, default: GridBackdrop?): GridPageSettings =
        CustomGridState(
            pageSettings = mapOf(0 to look),
            defaultBackdrop = default,
            pageChooser = PageChooserState(
                kind = PageChooserKind.BACKDROP,
                page = 0,
                entries = listOf(PageChooserEntry(label = "", action = action))
            )
        ).shownPageSettings

    @Test
    fun `focusing a return to the shared backdrop previews the shared backdrop`() {
        val shown = previewing(PageChooserAction.UseDefaultBackdrop, ownFile, shared)

        assertEquals("/shared.png" to 60, shown.backgroundPath to shown.dimPercent)
    }

    @Test
    fun `focusing removal of the shared backdrop previews a page with none bare and leaves an owned one`() {
        assertEquals(PageBackgroundKind.NONE, previewing(PageChooserAction.ClearDefaultBackdrop, GridPageSettings(), shared).backgroundKind)
        assertEquals("/own.png", previewing(PageChooserAction.ClearDefaultBackdrop, ownFile, shared).backgroundPath)
    }

    @Test
    fun `focusing sharing a page's backdrop previews the page unchanged`() {
        assertEquals(ownFile, previewing(PageChooserAction.UseBackdropForAllPages, ownFile, null))
    }

    @Test
    fun `focusing new art on a page showing the shared backdrop previews it with the page's own blur and dim`() {
        val bare = GridPageSettings(blurPercent = 15, dimPercent = 25)

        val shown = previewing(PageChooserAction.UseArt("/art.png"), bare, shared)

        assertEquals("/art.png", shown.backgroundPath)
        assertEquals(15 to 25, shown.blurPercent to shown.dimPercent)
    }
}
