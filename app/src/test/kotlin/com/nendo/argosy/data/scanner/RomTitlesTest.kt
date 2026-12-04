package com.nendo.argosy.data.scanner

import org.junit.Assert.assertEquals
import org.junit.Test

class RomTitlesTest {

    @Test
    fun `region and revision tags in parentheses are stripped`() {
        assertEquals("Super Mario World", RomTitles.clean("Super Mario World (USA)"))
        assertEquals("Final Fantasy VII", RomTitles.clean("Final Fantasy VII (USA) (Disc 1) (Rev 1)"))
    }

    @Test
    fun `dump tags in brackets are stripped`() {
        assertEquals("Sonic the Hedgehog", RomTitles.clean("Sonic the Hedgehog (World) [!]"))
        assertEquals("Metroid", RomTitles.clean("Metroid [T+Eng1.0] [h1]"))
    }

    @Test
    fun `underscores read as spaces and runs of spaces collapse`() {
        assertEquals("Pokemon Red Version", RomTitles.clean("Pokemon_Red__Version_(USA)"))
    }

    @Test
    fun `a name that is only tags is kept as it was`() {
        assertEquals("(USA) [!]", RomTitles.clean("(USA) [!]"))
    }

    @Test
    fun `a title without tags is unchanged`() {
        assertEquals("Tetris", RomTitles.clean("Tetris"))
    }

    @Test
    fun `a trailing article before a subtitle moves to the front`() {
        assertEquals(
            "The Legend of Zelda - Ocarina of Time 3D",
            RomTitles.clean("Legend of Zelda, The - Ocarina of Time 3D", "3ds")
        )
        assertEquals(
            "The Legend of Zelda - A Link Between Worlds",
            RomTitles.clean("Legend of Zelda, The - A Link Between Worlds", "3ds")
        )
        assertEquals(
            "The Legend of Zelda - The Wind Waker HD",
            RomTitles.clean("Legend of Zelda, The - The Wind Waker HD", "wiiu")
        )
    }

    @Test
    fun `a trailing article at the end moves to the front`() {
        assertEquals("The Legend of Zelda", RomTitles.clean("Legend of Zelda, The (USA)"))
        assertEquals("A Boy and His Blob", RomTitles.clean("Boy and His Blob, A"))
        assertEquals("An American Tail", RomTitles.clean("American Tail, An"))
    }

    @Test
    fun `a comma inside the title is not an article`() {
        assertEquals("Hey, Arnold", RomTitles.clean("Hey, Arnold"))
    }

    @Test
    fun `a trailing version token is dropped`() {
        assertEquals("DRAGON QUEST BUILDERS 2", RomTitles.clean("DRAGON QUEST BUILDERS 2 1.7.3", "switch"))
        assertEquals("Hades", RomTitles.clean("Hades v1.2"))
        assertEquals("Hades", RomTitles.clean("Hades V1.0.0"))
    }

    @Test
    fun `a two part number without a v is kept as part of the title`() {
        assertEquals("Kingdom Hearts HD 2.8", RomTitles.clean("Kingdom Hearts HD 2.8"))
    }

    @Test
    fun `a dot separated name reads dots as spaces and loses its platform tag`() {
        assertEquals("Donkey Kong Bananza", RomTitles.clean("Donkey.Kong.Bananza..Switch.2", "switch2"))
    }

    @Test
    fun `a platform tag is kept without the platform or on a name with spaces`() {
        assertEquals("Donkey Kong Bananza Switch 2", RomTitles.clean("Donkey.Kong.Bananza..Switch.2"))
        assertEquals("Just Dance Wii", RomTitles.clean("Just Dance Wii", "wii"))
    }

    @Test
    fun `a name with spaces keeps its dots`() {
        assertEquals("Dr. Mario", RomTitles.clean("Dr. Mario (USA)"))
    }

    @Test
    fun `a hyphen or underscore separated name reads them as spaces`() {
        assertEquals("super mario world", RomTitles.clean("super-mario-world", "snes"))
        assertEquals("super mario world", RomTitles.clean("super_mario_world", "snes"))
        assertEquals("Mega Man X", RomTitles.clean("Mega-Man_X"))
    }

    @Test
    fun `a name with spaces keeps its hyphens`() {
        assertEquals("Spider-Man", RomTitles.clean("Spider-Man (USA)"))
        assertEquals("Metal Gear Solid 3D - Snake Eater", RomTitles.clean("Metal Gear Solid 3D - Snake Eater (USA)"))
    }

    @Test
    fun `region and language tags leave a gamecube title clean`() {
        assertEquals("Micro Machines", RomTitles.clean("Micro Machines (Europe) (En,Fr,De,Es,It)", "gc"))
    }
}
