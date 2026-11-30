package com.nendo.argosy.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class EpisodePickerSeasonTest {

    private fun entry(number: Int?, name: String?) =
        EpisodePickerEntry(itemId = "e", seasonNumber = number, seasonName = name, label = "e")

    @Test
    fun `a numbered season groups by its number whatever the server calls it`() {
        assertEquals(EpisodePickerSeason(number = 2, name = null), episodePickerSeasonOf(entry(2, "Season 2")))
    }

    @Test
    fun `an unnumbered season keeps the server's name`() {
        assertEquals(
            EpisodePickerSeason(number = null, name = "Season Unknown"),
            episodePickerSeasonOf(entry(null, "Season Unknown"))
        )
    }

    @Test
    fun `season zero and an unnamed unnumbered season are specials`() {
        val specials = EpisodePickerSeason(number = null, name = null)
        assertEquals(specials, episodePickerSeasonOf(entry(0, "Specials")))
        assertEquals(specials, episodePickerSeasonOf(entry(null, null)))
        assertEquals(specials, episodePickerSeasonOf(entry(null, " ")))
    }

    @Test
    fun `two differently named unnumbered seasons stay apart`() {
        assertNotEquals(
            episodePickerSeasonOf(entry(null, "Extras")).key,
            episodePickerSeasonOf(entry(null, "Season Unknown")).key
        )
    }

    @Test
    fun `numbered seasons come first, named ones next, specials last`() {
        val ordered = listOf(
            episodePickerSeasonOf(entry(0, null)),
            episodePickerSeasonOf(entry(null, "Season Unknown")),
            episodePickerSeasonOf(entry(3, null)),
            episodePickerSeasonOf(entry(1, null))
        ).sortedWith(episodePickerSeasonOrder)
        assertEquals(listOf("1", "3", "named:Season Unknown", "specials"), ordered.map { it.key })
    }
}
