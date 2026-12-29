package com.nendo.argosy.data.download

import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class GameFoldersTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var platformDir: File

    @Before
    fun setUp() {
        platformDir = tempFolder.newFolder("switch")
    }

    @Test
    fun `a new game gets the peanuts name`() {
        val folder = GameFolders.resolve(platformDir, listOf("Diablo III: Eternal Collection"))

        assertEquals(File(platformDir, "Diablo III Eternal Collection"), folder)
    }

    @Test
    fun `a game already on disk under the legacy name keeps its folder`() {
        val legacy = File(platformDir, "Diablo III_ Eternal Collection").apply { mkdirs() }

        assertEquals(legacy, GameFolders.resolve(platformDir, listOf("Diablo III: Eternal Collection")))
    }

    @Test
    fun `a conformed playlist folder is reused`() {
        val playlist = File(platformDir, "Final Fantasy VII.m3u").apply { mkdirs() }
        File(platformDir, "Final Fantasy VII").mkdirs()

        assertEquals(playlist, GameFolders.resolve(platformDir, listOf("Final Fantasy VII")))
    }

    @Test
    fun `an earlier name wins over a later one that is also on disk`() {
        val fromFile = File(platformDir, "Zelda Tears").apply { mkdirs() }
        File(platformDir, "Zelda").mkdirs()

        assertEquals(fromFile, GameFolders.resolve(platformDir, listOf("Zelda: Tears", "Zelda")))
    }

    @Test
    fun `discs named after the game's first disc share a folder that no disc file blocks`() {
        val names = listOf("Game (USA) (Disc 1).chd", "Game")
        val discs = listOf("Game (USA) (Disc 2).chd", "Game (USA) (Disc 1).chd").map { name ->
            File(platformDir, name).apply { writeText("disc") }
        }

        val folders = discs.map { disc -> GameFolders.resolveForDisc(platformDir, names, disc).also { it.mkdirs() } }

        assertEquals(List(2) { File(platformDir, "Game (USA) (Disc 1)") }, folders)
        assertEquals(true, folders.first().isDirectory)
    }

    @Test
    fun `a disc joins the folder its game already has, whatever it is called`() {
        val made = File(platformDir, "Game (Disc 1).chd").apply { mkdirs() }

        val folder = GameFolders.resolveForDisc(
            platformDir, listOf("Game (Disc 1).chd"), File(platformDir, "Game (Disc 2).chd")
        )

        assertEquals(made, folder)
    }

    @Test
    fun `a dot in a disc game's title is not taken for an extension`() {
        val folder = GameFolders.resolveForDisc(platformDir, listOf("Dr. Slump"), File(platformDir, "slump1.chd"))

        assertEquals(File(platformDir, "Dr. Slump"), folder)
    }

    @Test
    fun `a later name on disk wins over an earlier one that is not`() {
        val byTitle = File(platformDir, "Zelda").apply { mkdirs() }

        assertEquals(byTitle, GameFolders.resolve(platformDir, listOf("Zelda: Tears", "Zelda")))
    }
}
