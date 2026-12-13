package com.nendo.argosy.data.storage

import android.os.Process
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nendo.argosy.util.RootShell
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Runs the Android/data copy against the device's own root route, inside one scratch folder of an
 * installed emulator. Skipped on a device with no root route or without that emulator.
 */
@RunWith(AndroidJUnit4::class)
class AndroidDataMirrorDeviceTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val mirror = AndroidDataMirror(context)
    private val lower = "/data/media/0/Android/data/$PACKAGE/files/$SCRATCH"
    private val upper = "/storage/emulated/0/Android/data/$PACKAGE/files/$SCRATCH"

    @Before
    fun setUp() {
        assumeTrue(mirror.canClaim)
        assumeTrue(root("[ -d /data/media/0/Android/data/$PACKAGE/files ] && echo yes") == "yes")
        root("rm -rf $lower; mkdir -p $lower/cards/Folder.ps2")
        write("cards/Game_1.mcd", "first")
        write("cards/Folder.ps2/icon.sys", "icon")
        root("touch -d 2026-01-01T00:00:00Z $lower/cards/Game_1.mcd $lower/cards/Folder.ps2/icon.sys")
    }

    @After
    fun tearDown() {
        root("rm -rf $lower")
    }

    private fun root(script: String): String = RootShell.run(context, script)?.output.orEmpty().joinToString("\n")

    private fun write(path: String, text: String) {
        root("printf %s '$text' > '$lower/$path'")
    }

    private fun real(path: String): String = root("cat '$lower/$path' 2>/dev/null")

    private fun realExists(path: String): Boolean = root("[ -e '$lower/$path' ] && echo yes") == "yes"

    private fun copy(path: String): File = File(requireNotNull(mirror.claimedPathFor("$upper/$path")))

    @Test
    fun anUnclaimedPathHasNoCopy() {
        assertNull(mirror.claimedPathFor("$upper/cards/Game_1.mcd"))
    }

    @Test
    fun aClaimedFolderHoldsWhatTheEmulatorWrote() {
        mirror.claim(listOf("$upper/cards"))

        assertEquals("first", copy("cards/Game_1.mcd").readText())
        assertEquals("icon", copy("cards/Folder.ps2/icon.sys").readText())

        write("cards/Game_1.mcd", "other")
        assertTrue(mirror.refreshClaimed(listOf("$upper/cards")))
        assertEquals("other", copy("cards/Game_1.mcd").readText())
    }

    @Test
    fun aSecondWriteInTheSameSecondIsNotMissed() {
        val now = root("date +%s").trim()
        write("cards/Game_1.mcd", "aaaaa")
        root("touch -d @$now '$lower/cards/Game_1.mcd'")
        mirror.claim(listOf("$upper/cards"))
        write("cards/Game_1.mcd", "bbbbb")
        root("touch -d @$now '$lower/cards/Game_1.mcd'")

        assertTrue(mirror.refreshClaimed(listOf("$upper/cards")))
        assertEquals("bbbbb", copy("cards/Game_1.mcd").readText())
    }

    @Test
    fun aRestoreReachesTheRealFileAndKeepsItsOwner() {
        val owner = root("stat -c '%u:%g %a' '$lower/cards/Game_1.mcd'")
        mirror.claim(listOf("$upper/cards/Game_1.mcd"))
        copy("cards/Game_1.mcd").writeText("restored")

        assertEquals(true, mirror.syncClaims(listOf("$upper/cards/Game_1.mcd")))
        assertEquals("restored", real("cards/Game_1.mcd"))
        assertEquals(owner, root("stat -c '%u:%g %a' '$lower/cards/Game_1.mcd'"))
    }

    @Test
    fun aRestoreIntoFoldersThatDoNotExistCreatesThem() {
        mirror.claim(listOf("$upper/nand/user/save"))
        copy("nand/user/save").mkdirs()
        File(copy("nand/user/save"), "main").writeText("save")

        assertEquals(true, mirror.syncClaims(listOf("$upper/nand/user/save")))
        assertEquals("save", real("nand/user/save/main"))
        assertNotEquals("${Process.myUid()}", root("stat -c %u '$lower/nand/user/save/main'"))
    }

    @Test
    fun aReplacedFolderKeepsNothingOfTheOldOne() {
        mirror.claim(listOf("$upper/cards/Folder.ps2"))
        val folder = copy("cards/Folder.ps2")
        assertTrue(folder.deleteRecursively())
        assertEquals(true, mirror.syncClaims(listOf("$upper/cards/Folder.ps2")))
        assertFalse(realExists("cards/Folder.ps2"))

        folder.mkdirs()
        File(folder, "data").writeText("new")
        assertEquals(true, mirror.syncClaims(listOf("$upper/cards/Folder.ps2")))
        assertEquals("data", root("ls '$lower/cards/Folder.ps2'"))
        assertEquals("first", real("cards/Game_1.mcd"))
    }

    @Test
    fun aDeletedFolderWithANewFileFromTheEmulatorSurvives() {
        mirror.claim(listOf("$upper/cards/Folder.ps2"))
        val folder = copy("cards/Folder.ps2")
        write("cards/Folder.ps2/progress", "new")
        folder.deleteRecursively()

        mirror.syncClaims(listOf("$upper/cards/Folder.ps2"))
        assertEquals("new", real("cards/Folder.ps2/progress"))
        assertEquals("new", copy("cards/Folder.ps2/progress").readText())
    }

    @Test
    fun aFolderBesideAClaimedFileIsNotServedFromTheCopy() {
        mirror.claim(listOf("$upper/cards/Game_1.mcd"))

        assertNull(mirror.claimedPathFor("$upper/cards/Folder.ps2"))
        assertNull(mirror.claimedPathFor("$upper/cards"))
        assertEquals("first", copy("cards/Game_1.mcd").readText())
    }

    @Test
    fun anUnsentChangeElsewhereIsCarriedOutWithTheNextCommit() {
        root("mkdir -p $lower/other")
        mirror.claim(listOf("$upper/cards", "$upper/other"))
        copy("cards/Game_1.mcd").writeText("pending")

        assertEquals(true, mirror.syncClaims(listOf("$upper/other")))
        assertEquals("pending", real("cards/Game_1.mcd"))
    }

    private companion object {
        const val PACKAGE = "com.github.stenzek.duckstation"
        const val SCRATCH = "argosy-mirror-test"
    }
}
