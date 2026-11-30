package com.nendo.argosy.data.emulator

import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.repository.DownloadFileStatusRepository
import com.nendo.argosy.data.storage.FileAccessLayer
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PeanutsInstalledTest {

    private val built = setOf("0100F2C0115B6000")

    @Test
    fun `a built game launched with Peanuts counts as installed`() {
        assertTrue(PeanutsBuilds.isPlayableInPeanuts(built, "0100F2C0115B6000", "peanuts"))
    }

    @Test
    fun `a built game launched with Eden still needs its dump`() {
        assertFalse(PeanutsBuilds.isPlayableInPeanuts(built, "0100F2C0115B6000", "eden"))
        assertFalse(PeanutsBuilds.isPlayableInPeanuts(built, "0100F2C0115B6000", null))
    }

    @Test
    fun `an unbuilt game launched with Peanuts is not installed`() {
        assertFalse(PeanutsBuilds.isPlayableInPeanuts(built, "01007EF00011E000", "peanuts"))
        assertFalse(PeanutsBuilds.isPlayableInPeanuts(built, null, "peanuts"))
    }

    @Test
    fun `a game whose stored id is its update matches the base build`() {
        assertTrue(PeanutsBuilds.isPlayableInPeanuts(built, "0100f2c0115b6800", "peanuts"))
    }

    @Test
    fun `content is available for a Peanuts-playable game with no local file`() = runTest {
        val peanutsBuilds = mockk<PeanutsBuilds> { every { isPlayable(any()) } answers { firstArg<Long>() == 7L } }
        val fileAccessLayer = mockk<FileAccessLayer> { every { exists(any()) } returns false }
        val repository = DownloadFileStatusRepository(fileAccessLayer, peanutsBuilds)

        assertTrue(repository.isContentAvailable(switchGame(id = 7L)))
        assertFalse(repository.isContentAvailable(switchGame(id = 8L)))
    }

    private fun switchGame(id: Long) = GameEntity(
        id = id,
        platformId = 1L,
        platformSlug = "switch",
        title = "Game",
        sortTitle = "game",
        localPath = null,
        rommId = 40L,
        igdbId = null,
        source = GameSource.ROMM_REMOTE,
        titleId = "0100F2C0115B6000"
    )
}
