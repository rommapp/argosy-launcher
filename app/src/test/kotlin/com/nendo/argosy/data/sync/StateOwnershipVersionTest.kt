package com.nendo.argosy.data.sync

import com.nendo.argosy.data.local.dao.StateOwnershipDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.StateOwnershipEntity
import com.nendo.argosy.data.model.GameSource
import io.mockk.coEvery
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class StateOwnershipVersionTest {

    private val dao = mockk<StateOwnershipDao>(relaxed = true)
    private val tracker = StateOwnershipTracker(dao, mockk(relaxed = true))
    private val game = GameEntity(
        id = GAME, title = "Lunar", sortTitle = "lunar", platformId = 1L, platformSlug = "psp", rommId = 10L,
        igdbId = null, localPath = "/roms/Lunar (USA).iso", source = GameSource.ROMM_SYNCED
    ).copy(mainRomFileId = US_FILE)
    private val main = VersionFile.ofMain(game)
    private val french = VersionFile(SaveVersion(GAME, FRENCH_FILE), game.copy(localPath = "/roms/Lunar (France).iso"), 40L)

    private fun lastHadBy(gameId: Long, file: Long) {
        coEvery { dao.get(PATH, EMULATOR) } returns StateOwnershipEntity(
            statePath = PATH, emulatorId = EMULATOR, ownerUserId = 3L, contentHash = "hash", updatedAt = Instant.EPOCH,
            gameId = gameId, romFileId = file
        )
    }

    @Test
    fun `a state another version of the game last had is told apart from the version's own`() = runTest {
        lastHadBy(GAME, FRENCH_FILE)
        assertEquals(french.version, tracker.otherVersionAt(PATH, EMULATOR, main))
        assertNull(tracker.otherVersionAt(PATH, EMULATOR, french))

        lastHadBy(GAME, SaveVersionKeys.MAIN_FILE)
        assertNull(tracker.otherVersionAt(PATH, EMULATOR, main))
        assertEquals(main.version, tracker.otherVersionAt(PATH, EMULATOR, french))

        lastHadBy(GAME + 1, FRENCH_FILE)
        assertNull(tracker.otherVersionAt(PATH, EMULATOR, main))
    }

    @Test
    fun `a write records the version that has the state now`() = runTest {
        val stored = slot<StateOwnershipEntity>()
        coEvery { dao.get(PATH, EMULATOR) } returns null
        coEvery { dao.upsert(capture(stored)) } returns Unit

        tracker.record(PATH, EMULATOR, "hash", LiveStateSlot(GAME, FRENCH_FILE, 1, null, null), ownerUserIdOverride = 3L)

        assertEquals(french.version, SaveVersion(stored.captured.gameId!!, stored.captured.romFileId))
    }

    private companion object {
        const val GAME = 7L
        const val US_FILE = 61L
        const val FRENCH_FILE = 62L
        const val PATH = "/states/Lunar_0.ppst"
        const val EMULATOR = "ppsspp"
    }
}
