package com.nendo.argosy.data.sync

import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.SaveOwnershipDao
import com.nendo.argosy.data.sync.fixtures.otherGameAt
import com.nendo.argosy.data.sync.fixtures.saveWithin
import com.nendo.argosy.data.sync.platform.SaveWithinRoot
import com.nendo.argosy.data.sync.platform.SigilSaveHandler
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class SaveOwnershipTrackerTest {

    private val ownershipDao = mockk<SaveOwnershipDao>(relaxed = true)
    private val gameDao = mockk<GameDao>(relaxed = true)
    private val sigil = mockk<SigilSaveHandler>()
    private val tracker = SaveOwnershipTracker(ownershipDao, gameDao, mockk(relaxed = true), { sigil })

    @Before
    fun setUp() {
        coEvery { ownershipDao.get(FOLDER, EMULATOR) } returns mockk(relaxed = true) {
            io.mockk.every { gameId } returns OTHER
        }
        coEvery { gameDao.getById(OTHER) } returns mockk(relaxed = true)
    }

    private fun saves(own: String?, other: String?) {
        coEvery { sigil.saveWithin(GAME, EMULATOR, FOLDER) } returns own?.let { SaveWithinRoot(it, emptyList()) }
        coEvery { sigil.saveWithin(OTHER, EMULATOR, FOLDER) } returns other?.let { SaveWithinRoot(it, emptyList()) }
    }

    @Test
    fun `another game's save in the same folder does not claim this game's`() = runTest {
        saves(own = "heart and soul.sav", other = "emerald.sav")

        assertNull(tracker.otherGameAt(FOLDER, EMULATOR, GAME))
    }

    @Test
    fun `another game that writes the same save in the folder still owns it`() = runTest {
        saves(own = "emerald.sav", other = "emerald.sav")

        assertEquals(OTHER, tracker.otherGameAt(FOLDER, EMULATOR, GAME))
    }

    @Test
    fun `a path that is the save itself belongs to the game that last wrote it`() = runTest {
        saves(own = null, other = null)

        assertEquals(OTHER, tracker.otherGameAt(FOLDER, EMULATOR, GAME))
    }

    @Test
    fun `the game that last wrote the folder sees no other game there`() = runTest {
        saves(own = "heart and soul.sav", other = "emerald.sav")

        assertNull(tracker.otherGameAt(FOLDER, EMULATOR, OTHER))
    }

    private fun lastHadBy(game: Long, file: Long) {
        coEvery { ownershipDao.get(FOLDER, EMULATOR) } returns mockk(relaxed = true) {
            io.mockk.every { gameId } returns game
            io.mockk.every { romFileId } returns file
        }
    }

    private fun mainFileIs(file: Long) {
        coEvery { gameDao.getById(GAME) } returns mockk(relaxed = true) { io.mockk.every { mainRomFileId } returns file }
    }

    @Test
    fun `a save another version of the game last had is told apart from the version's own`() = runTest {
        coEvery { sigil.saveWithin(any(), any(), any()) } returns null
        mainFileIs(US_FILE)
        lastHadBy(GAME, FRENCH_FILE)
        val french = SaveVersion(GAME, FRENCH_FILE)

        assertEquals(french, tracker.otherVersionAt(FOLDER, EMULATOR, SaveVersionKeys.mainOf(GAME)))
        assertNull(tracker.otherVersionAt(FOLDER, EMULATOR, french))
        assertNull(tracker.otherGameAt(FOLDER, EMULATOR, GAME))

        lastHadBy(GAME, US_FILE)
        assertNull(tracker.otherVersionAt(FOLDER, EMULATOR, SaveVersionKeys.mainOf(GAME)))
        assertEquals(SaveVersion(GAME, US_FILE), tracker.otherVersionAt(FOLDER, EMULATOR, french))
    }

    @Test
    fun `a save written before the main file's ID was known belongs to the main file`() = runTest {
        coEvery { sigil.saveWithin(any(), any(), any()) } returns null
        mainFileIs(US_FILE)
        lastHadBy(GAME, SaveVersionKeys.MAIN_FILE)

        assertNull(tracker.otherVersionAt(FOLDER, EMULATOR, SaveVersionKeys.mainOf(GAME)))
    }

    @Test
    fun `a write records the version that has the save now`() = runTest {
        coEvery { ownershipDao.get(FOLDER, EMULATOR) } returns null
        mainFileIs(US_FILE)

        tracker.record(FOLDER, EMULATOR, "hash", SaveVersion(GAME, FRENCH_FILE), deviceScoped = true)
        tracker.record(FOLDER, EMULATOR, "hash", SaveVersionKeys.mainOf(GAME), deviceScoped = true)

        io.mockk.coVerifyOrder {
            ownershipDao.upsert(match { it.gameId == GAME && it.romFileId == FRENCH_FILE })
            ownershipDao.upsert(match { it.gameId == GAME && it.romFileId == US_FILE })
        }
    }

    private companion object {
        const val US_FILE = 61L
        const val FRENCH_FILE = 62L
        const val GAME = 18L
        const val OTHER = 32L
        const val EMULATOR = "pokedaisy"
        const val FOLDER = "/storage/Saves/Pokedaisy"
    }
}
