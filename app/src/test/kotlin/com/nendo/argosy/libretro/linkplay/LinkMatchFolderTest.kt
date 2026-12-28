package com.nendo.argosy.libretro.linkplay

import com.nendo.argosy.data.netplay.SaveAgreement
import com.nendo.argosy.data.netplay.SaveMoment
import com.nendo.argosy.libretro.linkplay.LinkMatchFolder.Settled
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class LinkMatchFolderTest {

    @get:Rule val temporary = TemporaryFolder()

    private lateinit var live: File
    private lateinit var folder: LinkMatchFolder
    private val history = ArrayList<String>()
    private var canKeep = true

    private class Died : RuntimeException()

    @Before
    fun setUp() {
        live = File(temporary.newFolder("saves"), "Game.srm")
        folder = LinkMatchFolder(File(temporary.root, "match"))
    }

    private fun begin(isHost: Boolean = true, save: String? = BEFORE) {
        save?.let(live::writeText)
        folder.begin(match(isHost), save?.toByteArray())
    }

    private fun match(isHost: Boolean) =
        LinkMatch(LinkMatchPartner("room", 2, isHost, "ana-id", "Ana"), 7, variantFileId = null, coreName = "mgba", live.path, startedAtMs = 5)

    private suspend fun keep(): Boolean {
        if (canKeep && live.exists()) history += live.readText()
        return canKeep
    }

    private val uncertain = mutableListOf<String>()

    private suspend fun keepUncertain(): Boolean = keep().also { if (it) uncertain += live.readText() }

    private fun settle(): Settled = runBlocking { LinkMatchFolder(folder.folder).settle({ keep() }, { keepUncertain() }) }

    private fun moment(frame: Long, save: String = AFTER) = SaveMoment(frame, checksum = 1, save = save.toByteArray())

    @Test
    fun `the agreed save replaces the player's own after that one is backed up`() {
        begin()
        folder.saves.decide(moment(9))
        assertEquals(Settled.IN_PLACE, settle())
        assertEquals(AFTER, live.readText())
        assertEquals(listOf(BEFORE), history)
        assertTrue(folder.isApplied)
    }

    @Test
    fun `a match without a save leaves the player's own alone`() {
        begin()
        assertEquals(Settled.IN_PLACE, settle())
        assertEquals(BEFORE, live.readText())
        assertTrue(history.isEmpty())
    }

    @Test
    fun `a save that can't be backed up is never written over`() {
        begin()
        folder.saves.decide(moment(9))
        canKeep = false
        assertEquals(Settled.NOT_KEPT, settle())
        assertEquals(BEFORE, live.readText())
        canKeep = true
        assertEquals(Settled.IN_PLACE, settle())
        assertEquals(AFTER, live.readText())
    }

    @Test
    fun `a guest in doubt keeps the save from before until the host's word comes`() {
        for ((word, expected) in listOf(9L to AFTER, null to BEFORE)) {
            setUpAgain()
            begin(isHost = false)
            folder.saves.prepare(moment(9))
            assertEquals(Settled.IN_DOUBT, settle())
            assertEquals(BEFORE, live.readText())
            assertEquals("the player can already choose either", listOf(BEFORE, AFTER), history)
            SaveAgreement.settle(folder.saves, word)
            assertEquals(Settled.IN_PLACE, settle())
            assertEquals(expected, live.readText())
        }
    }

    @Test
    fun `asking again and again files the uncertain save once and never touches the player's own`() {
        begin(isHost = false)
        folder.saves.prepare(moment(9))
        settle()
        live.writeText(LATER)
        repeat(5) { assertEquals(Settled.IN_DOUBT, settle()) }
        assertEquals(LATER, live.readText())
        assertEquals(listOf(BEFORE, AFTER), history)
        assertEquals("only the match's save is uncertain", listOf(AFTER), uncertain)
    }

    @Test
    fun `saves that surely count are placed while a later one is in doubt`() {
        begin(isHost = false)
        folder.saves.prepare(moment(4, save = LATER))
        folder.saves.decidePrepared(4)
        folder.saves.prepare(moment(9))
        assertEquals(Settled.IN_DOUBT, settle())
        assertEquals(LATER, live.readText())
        SaveAgreement.settle(folder.saves, hostDecided = 9)
        assertEquals(Settled.IN_PLACE, settle())
        assertEquals(AFTER, live.readText())
    }

    @Test
    fun `a player who chose the uncertain save keeps it whatever the host's word is`() {
        for (word in listOf(9L, null)) {
            setUpAgain()
            begin(isHost = false)
            folder.saves.prepare(moment(9))
            settle()
            live.writeText(AFTER)
            SaveAgreement.settle(folder.saves, word)
            assertEquals(Settled.IN_PLACE, settle())
            assertEquals(AFTER, live.readText())
        }
    }

    @Test
    fun `an app that dies while filing an uncertain first save doesn't leave it as the player's own`() {
        begin(isHost = false, save = null)
        folder.saves.prepare(moment(9))
        File(folder.folder, "live.sav").writeText("")
        live.writeText(AFTER)
        assertEquals(Settled.IN_DOUBT, settle())
        assertFalse(live.exists())
    }

    @Test
    fun `playing on while in doubt keeps the newer save and puts the match's in the history`() {
        begin(isHost = false)
        folder.saves.prepare(moment(9))
        settle()
        live.writeText(LATER)
        SaveAgreement.settle(folder.saves, hostDecided = 9)
        assertEquals(Settled.IN_HISTORY, settle())
        assertEquals(LATER, live.readText())
        assertEquals(listOf(BEFORE, AFTER, LATER, AFTER), history)
    }

    @Test
    fun `an app that dies while filing the match's save puts the newer one back`() {
        begin()
        folder.saves.decide(moment(9))
        live.writeText(LATER)
        File(folder.folder, "live.sav").writeText(LATER)
        live.writeText(AFTER)
        assertEquals(Settled.IN_HISTORY, settle())
        assertEquals(LATER, live.readText())
        assertTrue(AFTER in history)
    }

    @Test
    fun `an app that dies while backing up has changed nothing and can try again`() {
        begin()
        folder.saves.decide(moment(9))
        runCatching { runBlocking { folder.settle({ throw Died() }, { keepUncertain() }) } }
        assertEquals(BEFORE, live.readText())
        assertEquals(Settled.IN_PLACE, settle())
        assertEquals(AFTER, live.readText())
    }

    @Test
    fun `settling again after it is applied doesn't touch a newer save`() {
        begin()
        folder.saves.decide(moment(9))
        settle()
        live.writeText(LATER)
        assertEquals(Settled.IN_PLACE, settle())
        assertEquals(LATER, live.readText())
    }

    @Test
    fun `a first save is placed, and cut to nothing smaller than the core's`() {
        begin(save = null)
        assertFalse(live.exists())
        folder.saves.decide(moment(9))
        assertEquals(Settled.IN_PLACE, settle())
        assertArrayEquals(AFTER.toByteArray(), live.readBytes())
    }

    @Test
    fun `a game without a save never gets an empty one`() {
        begin(save = null)
        folder.saves.decide(SaveMoment(9, checksum = 1, save = ByteArray(0)))
        assertEquals(Settled.IN_PLACE, settle())
        assertFalse(live.exists())
    }

    @Test
    fun `the record survives the disk`() {
        begin(isHost = false)
        val read = LinkMatchFolder(folder.folder).match!!
        assertEquals(match(isHost = false).copy(saveHash = read.saveHash, saveSize = BEFORE.length), read)
        assertEquals("room-2", read.key)
    }

    private fun setUpAgain() {
        folder.delete()
        history.clear()
    }

    private companion object {
        const val BEFORE = "before the trade"
        const val AFTER = "after the trade!"
        const val LATER = "played on longer"
    }
}
