package com.nendo.argosy.data.sync.platform

import com.nendo.argosy.data.sync.SaveBytes
import com.nendo.sigil.PosixFileAccess
import com.nendo.sigil.SigilFileEntry
import com.nendo.sigil.SigilOtherId
import com.nendo.sigil.SigilSyncResult
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * Resident Evil 2 Dual Shock keeps its saves under the first release's id.
 */
class BorrowedSavesTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun `a card with only the first release's saves is collected again accepting its id`() {
        val accepted = mutableListOf<List<String>>()
        val firstUnit = temp.newFile("first")
        val unit = SaveBytes.InMemory(byteArrayOf(1))

        val collected = BorrowedSaves.collect { borrowed ->
            accepted.add(borrowed)
            if (borrowed.isEmpty()) {
                Collected(result(0, FIRST_RELEASE, state = 1), SaveBytes.Temporary(firstUnit))
            } else {
                Collected(result(131072, state = 2), unit)
            }
        }

        assertEquals(listOf(emptyList(), listOf(FIRST_RELEASE)), accepted)
        assertSame(unit, collected.bytes)
        assertEquals(131072L, collected.result.unitSize)
        assertArrayEquals("the state is the game's own", byteArrayOf(1), collected.state)
        assertTrue(collected.isBorrowed)
        assertFalse(firstUnit.exists())
    }

    @Test
    fun `a card with saves of the game's own id, or with none at all, is collected once`() {
        for (only in listOf(result(131072, FIRST_RELEASE), result(0))) {
            var collects = 0

            val collected = BorrowedSaves.collect {
                collects++
                Collected(only, null)
            }

            assertEquals(1, collects)
            assertSame(only, collected.result)
            assertFalse(collected.isBorrowed)
        }
    }

    @Test
    fun `a restore under another id is lost on a card whose other ids no collect names`() {
        val restored = result(0, FIRST_RELEASE)

        assertTrue(BorrowedSaves.isLostAfter(restored) { result(0) })
        assertFalse("the game's own card names the id", BorrowedSaves.isLostAfter(restored) { result(0, FIRST_RELEASE) })
        assertFalse("the save is found", BorrowedSaves.isLostAfter(restored) { result(131072) })
    }

    @Test
    fun `a restore of the game's own saves is never checked further`() {
        assertFalse(BorrowedSaves.isLostAfter(result(0)) { error("collected") })
    }

    @Test
    fun `a trial shows what a restore would leave and changes nothing`() {
        val root = temp.newFolder("root")
        val card = File(root, "cards/card1.mcd").apply { parentFile!!.mkdirs(); writeBytes(byteArrayOf(1)) }
        val old = File(root, "cards/old.gci").apply { writeBytes(byteArrayOf(2)) }
        val trial = TrialFileAccess(PosixFileAccess)

        assertTrue(trial.write(root.path, "cards/card1.mcd", byteArrayOf(9)))
        assertTrue(trial.write(root.path, "new/deep/card.mcd", byteArrayOf(8)))
        assertTrue(trial.remove(root.path, "cards/old.gci"))

        assertArrayEquals(byteArrayOf(9), trial.read(root.path, "cards/card1.mcd"))
        assertNull(trial.read(root.path, "cards/old.gci"))
        assertEquals(listOf(SigilFileEntry("card1.mcd", false)), trial.list(root.path, "cards"))
        assertEquals(setOf(SigilFileEntry("cards", true), SigilFileEntry("new", true)), trial.list(root.path, "")!!.toSet())
        assertEquals(listOf(SigilFileEntry("deep", true)), trial.list(root.path, "new"))
        assertNull(trial.list(root.path, "absent"))

        assertArrayEquals(byteArrayOf(1), card.readBytes())
        assertTrue(old.exists())
        assertFalse(File(root, "new").exists())
    }

    private fun result(unitSize: Long, vararg otherIds: String, state: Byte = 0) = SigilSyncResult(
        artifact = "", shapeCode = 0, data = null, contentHash = "", identityHash = "", changed = false,
        state = byteArrayOf(state), unowned = emptyList(), restoreAgain = false,
        otherIds = otherIds.map { SigilOtherId(it, 1) }, profiles = emptyList(), profile = "",
        alternates = emptyList(), hardcoreMarker = false, unownedChanged = 0, makerProfile = "", unitSize = unitSize
    )

    private companion object {
        const val FIRST_RELEASE = "SLUS-00421"
    }
}
