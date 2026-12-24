package com.nendo.argosy.data.emulator

import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.repository.DownloadFileStatusRepository
import com.nendo.argosy.data.storage.FileAccessLayer
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PeanutsInstalledTest {

    private val built = setOf("0100F2C0115B6000", "040074A01BF12000")

    @Test
    fun `a built game launched with Peanuts counts as installed`() {
        assertTrue(PeanutsBuilds.isPlayableInNativeApp(built, "switch", "0100F2C0115B6000", "peanuts"))
    }

    @Test
    fun `a built game launched with Eden still needs its dump`() {
        assertFalse(PeanutsBuilds.isPlayableInNativeApp(built, "switch", "0100F2C0115B6000", "eden"))
        assertFalse(PeanutsBuilds.isPlayableInNativeApp(built, "switch", "0100F2C0115B6000", null))
    }

    @Test
    fun `an unbuilt game launched with Peanuts is not installed`() {
        assertFalse(PeanutsBuilds.isPlayableInNativeApp(built, "switch", "01007EF00011E000", "peanuts"))
        assertFalse(PeanutsBuilds.isPlayableInNativeApp(built, "switch", null, "peanuts"))
    }

    @Test
    fun `a game whose stored id is its update matches the base build`() {
        assertTrue(PeanutsBuilds.isPlayableInNativeApp(built, "switch", "0100f2c0115b6800", "peanuts"))
    }

    @Test
    fun `a built Switch 2 game launched with Banana counts as installed`() {
        assertTrue(PeanutsBuilds.isPlayableInNativeApp(built, "switch2", "040074A01BF12000", "banana_native"))
    }

    @Test
    fun `a built Switch 2 game launched with Eden NX2 still needs its dump`() {
        assertFalse(PeanutsBuilds.isPlayableInNativeApp(built, "switch2", "040074A01BF12000", "eden_nx2"))
    }

    @Test
    fun `each platform only counts builds of its own native app`() {
        assertFalse(PeanutsBuilds.isPlayableInNativeApp(built, "switch", "040074A01BF12000", "peanuts"))
        assertFalse(PeanutsBuilds.isPlayableInNativeApp(built, "switch2", "0100F2C0115B6000", "banana_native"))
        assertFalse(PeanutsBuilds.isPlayableInNativeApp(built, "switch2", "040074A01BF12000", "peanuts"))
    }

    @Test
    fun `content is available for a row flagged playable in Peanuts with no local file`() = runTest {
        val fileAccessLayer = mockk<FileAccessLayer> { every { exists(any()) } returns false }
        val gameDao = mockk<GameDao> { every { observeOtherVersionGameIds() } returns flowOf(emptyList()) }
        val repository = DownloadFileStatusRepository(fileAccessLayer, gameDao)

        assertTrue(repository.isContentAvailable(switchGame(playableInPeanuts = true)))
        assertFalse(repository.isContentAvailable(switchGame(playableInPeanuts = false)))
    }

    @Test
    fun `content is available for a game with only another version on the device`() = runTest {
        val fileAccessLayer = mockk<FileAccessLayer> { every { exists(any()) } returns false }
        val gameDao = mockk<GameDao> { every { observeOtherVersionGameIds() } returns flowOf(listOf(7L)) }
        val repository = DownloadFileStatusRepository(fileAccessLayer, gameDao)
        val game = switchGame(playableInPeanuts = false).copy(platformSlug = "snes")

        assertTrue(repository.isContentAvailable(game))
        assertFalse(repository.isContentAvailable(game.copy(id = 8L)))
    }

    private fun switchGame(playableInPeanuts: Boolean) = GameEntity(
        id = 7L,
        platformId = 1L,
        platformSlug = "switch",
        title = "Game",
        sortTitle = "game",
        localPath = null,
        rommId = 40L,
        igdbId = null,
        source = GameSource.ROMM_REMOTE,
        titleId = "0100F2C0115B6000",
        playableInPeanuts = playableInPeanuts
    )
}
