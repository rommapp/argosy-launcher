package com.nendo.argosy.data.metadata

import com.nendo.argosy.data.scanner.RomTitles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TitleMatchingTest {

    private fun game(id: Long, name: String, vararg alternativeNames: String) =
        IgdbGame(id = id, name = name, alternativeNames = alternativeNames.toList())

    private fun matchFile(fileName: String, platformSlug: String, vararg candidates: IgdbGame): IgdbGame? =
        TitleMatching.bestMatch(RomTitles.clean(fileName, platformSlug), candidates.toList())

    @Test
    fun `a moved article and a colon subtitle match exactly`() {
        val ocarina = game(1, "The Legend of Zelda: Ocarina of Time 3D")
        val majora = game(2, "The Legend of Zelda: Majora's Mask 3D")

        assertEquals(ocarina, matchFile("Legend of Zelda, The - Ocarina of Time 3D", "3ds", majora, ocarina))
    }

    @Test
    fun `a subtitle starting with an article matches exactly`() {
        val linkBetweenWorlds = game(1, "The Legend of Zelda: A Link Between Worlds")
        val windWaker = game(2, "The Legend of Zelda: The Wind Waker HD")

        assertEquals(linkBetweenWorlds, matchFile("Legend of Zelda, The - A Link Between Worlds", "3ds", linkBetweenWorlds))
        assertEquals(windWaker, matchFile("Legend of Zelda, The - The Wind Waker HD", "wiiu", windWaker))
    }

    @Test
    fun `the same words in another order match`() {
        val snakeEater3d = game(1, "Metal Gear Solid: Snake Eater 3D")
        val snakeEater = game(2, "Metal Gear Solid 3: Snake Eater")

        assertEquals(snakeEater3d, matchFile("Metal Gear Solid 3D - Snake Eater", "3ds", snakeEater, snakeEater3d))
    }

    @Test
    fun `a truncated title matches the one candidate it starts`() {
        val adventureTime = game(1, "Adventure Time: Explore the Dungeon Because I DON'T KNOW!")

        assertEquals(adventureTime, matchFile("Adventure Time Explore the Dungeon", "wiiu", adventureTime))
    }

    @Test
    fun `two candidates both extending the title give no match`() {
        val first = game(1, "Adventure Time: Explore the Dungeon Because I DON'T KNOW!")
        val second = game(2, "Adventure Time: Explore the Dungeon Deluxe Edition")

        assertNull(TitleMatching.bestMatch("Adventure Time Explore the Dungeon", listOf(first, second)))
    }

    @Test
    fun `a trailing version is ignored`() {
        val builders = game(1, "Dragon Quest Builders 2")

        assertEquals(builders, matchFile("DRAGON QUEST BUILDERS 2 1.7.3", "switch", builders))
    }

    @Test
    fun `a dot separated name with a platform tag matches`() {
        val bananza = game(1, "Donkey Kong Bananza")

        assertEquals(bananza, matchFile("Donkey.Kong.Bananza..Switch.2", "switch2", bananza))
    }

    @Test
    fun `an ampersand matches the word and`() {
        val ratchet = game(1, "Ratchet and Clank")

        assertEquals(ratchet, TitleMatching.bestMatch("Ratchet & Clank", listOf(ratchet)))
    }

    @Test
    fun `an alternative name is matched`() {
        val pad = game(1, "Puzzle & Dragons Z", "PazuDora Z - Puzzle & Dragons Z")

        assertEquals(pad, matchFile("PazuDora Z - Puzzle & Dragons Z", "3ds", pad))
    }

    @Test
    fun `a three word title does not match its deluxe edition`() {
        val deluxe = game(1, "Mario Kart 8 Deluxe")

        assertNull(TitleMatching.bestMatch("Mario Kart 8", listOf(deluxe)))
    }

    @Test
    fun `an exact title wins over its deluxe edition`() {
        val deluxe = game(1, "Mario Kart 8 Deluxe")
        val original = game(2, "Mario Kart 8")

        assertEquals(original, TitleMatching.bestMatch("Mario Kart 8", listOf(deluxe, original)))
    }

    @Test
    fun `a word found inside a longer title is not a match`() {
        val zelda = game(1, "The Legend of Zelda")

        assertNull(TitleMatching.bestMatch("Zelda", listOf(zelda)))
    }

    @Test
    fun `a longer query extending a candidate matches it`() {
        val bundle = game(1, "Adventure Time Explore the Dungeon")

        assertEquals(
            bundle,
            TitleMatching.bestMatch("Adventure Time: Explore the Dungeon Because I DON'T KNOW!", listOf(bundle))
        )
    }

    @Test
    fun `a title extended from a three word base is not a match`() {
        val sequel = game(1, "Final Fantasy VII Remake")

        assertNull(TitleMatching.bestMatch("Final Fantasy VII", listOf(sequel)))
    }
}
