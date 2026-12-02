package com.nendo.argosy.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class RomTreeDeletionTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun `deleting a game folder keeps the Peanuts build inside it`() {
        val game = temp.newFolder("switch", "Zelda")
        val dump = File(game, "Zelda.nsp").apply { writeText("dump") }
        val update = File(game, "extcontent/Zelda Update.nsp").apply { parentFile?.mkdirs(); writeText("update") }
        val build = File(game, "Zelda/Zelda.nup").apply { parentFile?.mkdirs(); writeText("build") }

        assertTrue(game.deleteRomTree("switch"))

        assertFalse(dump.exists())
        assertFalse(update.exists())
        assertFalse(update.parentFile!!.exists())
        assertTrue(build.exists())
    }

    @Test
    fun `a folder with no build is removed entirely`() {
        val game = temp.newFolder("switch", "Mario")
        File(game, "Mario.xci").writeText("dump")

        assertTrue(game.deleteRomTree("switch"))
        assertFalse(game.exists())
    }

    @Test
    fun `a single dump goes and a build passed directly stays`() {
        val dump = temp.newFile("Zelda.nsp")
        val build = temp.newFile("Zelda.nup")

        assertTrue(dump.deleteRomTree("switch"))
        assertTrue(build.deleteRomTree("switch"))

        assertFalse(dump.exists())
        assertTrue(build.exists())
    }

    @Test
    fun `a Switch 2 nup is the dump and is deleted`() {
        val single = temp.newFile("Bananza.nup")
        val game = temp.newFolder("switch2", "Mario Kart World")
        val inFolder = File(game, "Mario Kart World.nup").apply { writeText("dump") }

        assertTrue(single.deleteRomTree("switch2"))
        assertTrue(game.deleteRomTree("switch2"))

        assertFalse(single.exists())
        assertFalse(inFolder.exists())
        assertFalse(game.exists())
    }
}
