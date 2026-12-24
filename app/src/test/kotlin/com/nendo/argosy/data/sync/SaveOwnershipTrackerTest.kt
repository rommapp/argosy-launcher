package com.nendo.argosy.data.sync

import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.SaveOwnershipDao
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

    private companion object {
        const val GAME = 18L
        const val OTHER = 32L
        const val EMULATOR = "pokedaisy"
        const val FOLDER = "/storage/Saves/Pokedaisy"
    }
}
