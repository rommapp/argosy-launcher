package com.nendo.argosy.data.wallpaper

import org.junit.Assert.assertEquals
import org.junit.Test

class LockScreenTextTest {

    private val perLetter: (String) -> Float = { it.length.toFloat() }

    @Test
    fun `a title splits at its last separator`() {
        assertEquals(
            SplitTitle("Phoenix Wright: Ace Attorney", "Trials and Tribulations"),
            LockScreenText.splitTitle("Phoenix Wright: Ace Attorney - Trials and Tribulations")
        )
        assertEquals(SplitTitle("Monster Hunter", "World"), LockScreenText.splitTitle("Monster Hunter: World"))
    }

    @Test
    fun `a title without a separator stays whole`() {
        assertEquals(SplitTitle(null, "Spider-Man"), LockScreenText.splitTitle("Spider-Man"))
        assertEquals(SplitTitle(null, "Chapter: "), LockScreenText.splitTitle("Chapter: "))
    }

    @Test
    fun `words wrap at the width`() {
        assertEquals(listOf("Trials and", "Tribulations"), LockScreenText.wrap("Trials and Tribulations", 12f, perLetter))
    }

    @Test
    fun `text is cut at a whole word`() {
        assertEquals("Ancient Forest…", LockScreenText.clip("Ancient Forest Camp Seventeen", 17f, perLetter))
        assertEquals("Ancient", LockScreenText.clip("Ancient", 7f, perLetter))
    }

    @Test
    fun `one long word is cut inside`() {
        assertEquals("Super…", LockScreenText.clip("Supercalifragilistic", 6f, perLetter))
    }
}
