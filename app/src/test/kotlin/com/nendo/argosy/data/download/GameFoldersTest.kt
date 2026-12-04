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
    fun `a later name on disk wins over an earlier one that is not`() {
        val byTitle = File(platformDir, "Zelda").apply { mkdirs() }

        assertEquals(byTitle, GameFolders.resolve(platformDir, listOf("Zelda: Tears", "Zelda")))
    }
}
