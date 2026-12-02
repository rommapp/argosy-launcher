package com.nendo.argosy.ui.components

import com.nendo.argosy.data.local.entity.PageAudioKind
import com.nendo.argosy.data.local.entity.PageBackgroundKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GridPickerCurrentChoiceTest {

    private val musicRows = listOf(
        PageChooserEntry(label = "launcher", action = PageChooserAction.UseLauncherMusic),
        PageChooserEntry(label = "silent", action = PageChooserAction.UseSilence),
        PageChooserEntry(label = "tile", action = PageChooserAction.UseTileAudio),
        PageChooserEntry(label = "tracks", isHeader = true),
        PageChooserEntry(label = "a", action = PageChooserAction.UseTrack("/a.ogg")),
        PageChooserEntry(label = "b", action = PageChooserAction.UseTrack("/b.ogg"))
    )

    private fun current(chooser: PageChooserState, look: GridPageSettings): List<String> {
        val grid = CustomGridState(pageSettings = mapOf(0 to look), pageChooser = chooser)
        val ui = grid.pickerUi() ?: error("no picker")
        return ui.rows.filter { it.isCurrent }.map { it.title }
    }

    private val music = PageChooserState(kind = PageChooserKind.MUSIC, page = 0, entries = musicRows)

    @Test
    fun `the music chooser marks exactly the sound in effect`() {
        assertEquals(listOf("launcher"), current(music, GridPageSettings()))
        assertEquals(listOf("silent"), current(music, GridPageSettings(audioKind = PageAudioKind.SILENT)))
        assertEquals(listOf("tile"), current(music, GridPageSettings(audioKind = PageAudioKind.TILE)))
        assertEquals(
            listOf("b"),
            current(music, GridPageSettings(audioKind = PageAudioKind.THEME, audioPath = "/b.ogg"))
        )
    }

    @Test
    fun `a launcher page keeping an old track path marks launcher music, not the track`() {
        assertEquals(
            listOf("launcher"),
            current(music, GridPageSettings(audioKind = PageAudioKind.GLOBAL, audioPath = "/a.ogg"))
        )
    }

    @Test
    fun `the backdrop chooser marks the kind in effect at its root`() {
        val root = PageChooserState(
            kind = PageChooserKind.BACKDROP,
            page = 0,
            entries = listOf(
                PageChooserEntry(label = "art", action = PageChooserAction.BrowseGameArt),
                PageChooserEntry(label = "file", action = PageChooserAction.OpenFileBrowser),
                PageChooserEntry(label = "glow", action = PageChooserAction.UseCoverGlow),
                PageChooserEntry(label = "none", action = PageChooserAction.ClearBackdrop)
            )
        )

        assertEquals(listOf("none"), current(root, GridPageSettings()))
        assertEquals(listOf("glow"), current(root, GridPageSettings(backgroundKind = PageBackgroundKind.COVER_GLOW)))
        assertEquals(
            listOf("file"),
            current(root, GridPageSettings(backgroundKind = PageBackgroundKind.FILE, backgroundPath = "/f.png"))
        )
        assertEquals(
            listOf("art"),
            current(root, GridPageSettings(backgroundKind = PageBackgroundKind.GAME_ART, backgroundPath = "/c.png"))
        )
    }

    @Test
    fun `a game's artwork list marks the picture in use`() {
        val look = GridPageSettings(backgroundKind = PageBackgroundKind.GAME_ART, backgroundPath = "/c.png", backgroundGameId = 4L)

        assertTrue(isCurrentChoice(PageChooserAction.UseArt("/c.png"), look, openedGameId = 4L, focusGameId = null))
        assertFalse(isCurrentChoice(PageChooserAction.UseArt("/d.png"), look, openedGameId = 4L, focusGameId = null))
        assertTrue(isCurrentChoice(PageChooserAction.OpenGameArt(4L, "t"), look, openedGameId = null, focusGameId = null))
        assertFalse(isCurrentChoice(PageChooserAction.OpenGameArt(5L, "t"), look, openedGameId = null, focusGameId = null))
        assertFalse(isCurrentChoice(PageChooserAction.UseGameBackground, look, openedGameId = 4L, focusGameId = null))
        assertTrue(
            isCurrentChoice(
                PageChooserAction.UseGameBackground,
                look.copy(backgroundPath = null),
                openedGameId = 4L,
                focusGameId = null
            )
        )
    }

    @Test
    fun `a scrolling grid's chooser reads the section it was opened for`() {
        val chooser = music.copy(sectionStart = 6)
        val grid = CustomGridState(
            pageSettings = mapOf(0 to GridPageSettings(audioKind = PageAudioKind.TILE)),
            sectionSettings = mapOf(6 to GridPageSettings(audioKind = PageAudioKind.SILENT)),
            pageChooser = chooser
        )

        assertEquals(listOf("silent"), grid.pickerUi()?.rows?.filter { it.isCurrent }?.map { it.title })
    }

    @Test
    fun `the decor chooser marks nothing`() {
        val decor = PageChooserState(
            kind = PageChooserKind.DECOR,
            page = 0,
            entries = listOf(PageChooserEntry(label = "art", action = PageChooserAction.BrowseGameArt))
        )

        assertEquals(
            emptyList<String>(),
            current(decor, GridPageSettings(backgroundKind = PageBackgroundKind.GAME_ART, backgroundPath = "/c.png"))
        )
    }
}
