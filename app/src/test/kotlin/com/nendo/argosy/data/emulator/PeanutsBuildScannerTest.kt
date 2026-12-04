package com.nendo.argosy.data.emulator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PeanutsBuildScannerTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val titleIdInside = mutableMapOf<String, String>()

    private val scanner = PeanutsBuildScanner { nup -> titleIdInside[nup.absolutePath] }

    private fun nup(root: File, relative: String, titleId: String): File =
        File(root, relative).apply {
            parentFile?.mkdirs()
            writeText("nup")
            titleIdInside[absolutePath] = titleId
        }

    private fun ids(roots: List<File>): Set<String> = scanner.scan(roots).keys

    @Test
    fun `the title id comes from inside the nup, not its name`() {
        val switch = temp.newFolder("switch")
        nup(switch, "Zelda/0100000000000000.nup", "01007EF00011E000")

        assertEquals(setOf("01007EF00011E000"), ids(listOf(switch)))
    }

    @Test
    fun `Switch and Switch 2 builds are both found, each under its own id`() {
        val switch = temp.newFolder("switch")
        val mario = nup(switch, "Mario/Mario.nup", "01007EF00011E000")
        val kart = nup(switch, "Kart/Kart.nup", "0400000000000000")

        assertEquals(
            mapOf("01007EF00011E000" to listOf(mario), "0400000000000000" to listOf(kart)),
            scanner.scan(listOf(switch))
        )
    }

    @Test
    fun `an id no native app plays is ignored`() {
        val switch = temp.newFolder("switch")
        nup(switch, "Odd/Odd.nup", "0500000000000000")

        assertTrue(ids(listOf(switch)).isEmpty())
    }

    @Test
    fun `an update id inside a nup counts as its base game`() {
        val switch = temp.newFolder("switch")
        nup(switch, "Zelda/Zelda.nup", "01007ef00011e800")

        assertEquals(setOf("01007EF00011E000"), ids(listOf(switch)))
    }

    @Test
    fun `files that are not nup builds and unreadable nups add nothing`() {
        val switch = temp.newFolder("switch")
        File(switch, "Zelda.nsp").writeText("dump")
        titleIdInside[File(switch, "Zelda.nsp").absolutePath] = "01007EF00011E000"
        File(switch, "Broken/Broken.nup").apply { parentFile?.mkdirs(); writeText("nup") }

        assertTrue(ids(listOf(switch)).isEmpty())
    }

    @Test
    fun `the build folder is scanned only when one is set`() {
        val switch = temp.newFolder("switch")
        val builds = temp.newFolder("builds")
        nup(switch, "Zelda/Zelda.nup", "01007EF00011E000")
        nup(builds, "0100F2C0115B6000/Game.nup", "0100F2C0115B6000")

        val unset = PeanutsBuildScanner.roots(listOf(switch), null)
        val blank = PeanutsBuildScanner.roots(listOf(switch), " ")
        val set = PeanutsBuildScanner.roots(listOf(switch), builds.absolutePath)

        assertEquals(listOf(switch), unset)
        assertEquals(listOf(switch), blank)
        assertEquals(setOf("01007EF00011E000"), ids(unset))
        assertEquals(setOf("01007EF00011E000", "0100F2C0115B6000"), ids(set))
    }
}
