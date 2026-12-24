package com.nendo.argosy.data.sync

import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.SaveVersionDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.sync.fixtures.noSharedSaves
import com.nendo.argosy.data.sync.fixtures.sessionInPlay
import com.nendo.argosy.data.sync.fixtures.versionFilesWith
import com.nendo.argosy.data.sync.fixtures.versionWorkOver
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionWorkTest {

    private val gameDao = mockk<GameDao> {
        coEvery { getById(GAME) } returns GameEntity(
            id = GAME, platformId = 1L, platformSlug = "wii", title = "Lunar", sortTitle = "lunar",
            localPath = "/roms/Lunar (USA).iso", rommId = 8L, igdbId = null, source = GameSource.ROMM_SYNCED
        ).copy(mainRomFileId = US_FILE)
    }
    private val sharedSaves = noSharedSaves()
    private val files = versionFilesWith(gameDao, FRENCH, "/roms/Lunar (France).iso")
    private val work = versionWorkOver(
        files, sessions = sessionInPlay(GAME), sharedSaves = sharedSaves,
        saveVersionKeys = SaveVersionKeys(mockk<SaveVersionDao>(), mockk())
    )

    @Test
    fun `playing the main version holds back its own work under either name`() = runTest {
        assertTrue(work.isHeldByPlay(SaveVersionKeys.mainOf(GAME)))
        assertTrue(work.isHeldByPlay(SaveVersion(GAME, US_FILE)))
        assertFalse(work.isHeldByPlay(SaveVersion(GAME + 1, US_FILE)))
    }

    @Test
    fun `the other version is held back only when both write one save`() = runTest {
        assertFalse(work.isHeldByPlay(FRENCH))

        coEvery { sharedSaves.sharingWith(SaveVersionKeys.mainOf(GAME), any()) } returns listOf(FRENCH)
        assertTrue(work.isHeldByPlay(FRENCH))
    }

    private companion object {
        const val GAME = 7L
        const val US_FILE = 61L
        val FRENCH = SaveVersion(GAME, 62L)
    }
}
