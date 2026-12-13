package com.nendo.argosy.data.emulator

import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.model.GameSource
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class TitleIdReaderTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val gameDao = mockk<GameDao>(relaxed = true)
    private val extractor = mockk<TitleIdExtractor>()
    private val baseRomFileResolver = mockk<BaseRomFileResolver>()
    private val reader = TitleIdReader(
        gameDao = gameDao,
        gameDiscDao = mockk(relaxed = true),
        titleIdExtractor = extractor,
        emulatorResolver = mockk(relaxed = true),
        baseRomFileResolver = baseRomFileResolver
    )
    private lateinit var rom: File

    @Before
    fun setUp() {
        rom = folder.newFile("game.rvz")
        coEvery { baseRomFileResolver.resolve(any(), any()) } answers { secondArg() }
        every { extractor.extractTitleIdWithSource(any(), any(), any()) } returns
            TitleIdResult(titleId = "RMCE01", fromBinary = true, saveId = SAVE_ID)
    }

    @Test
    fun `a game with neither id gets both from its file`() = runTest {
        val read = reader.withSaveId(game(titleId = null, saveId = null))

        assertEquals("RMCE01", read.titleId)
        assertEquals(SAVE_ID, read.saveId)
        coVerify(exactly = 1) { gameDao.setTitleAndSaveIdWithLock(GAME_ID, "RMCE01", SAVE_ID, true) }
    }

    @Test
    fun `a stored title id is kept and only the save id is filled in`() = runTest {
        val read = reader.withSaveId(game(titleId = "CHOSEN", saveId = ""))

        assertEquals("CHOSEN", read.titleId)
        assertEquals(SAVE_ID, read.saveId)
        coVerify(exactly = 1) { gameDao.setSaveId(GAME_ID, SAVE_ID) }
        coVerify(exactly = 0) { gameDao.setTitleAndSaveIdWithLock(any(), any(), any(), any()) }
    }

    @Test
    fun `a stored save id leaves the file unread`() = runTest {
        val stored = game(titleId = "RMCE01", saveId = "00010000/524d4345")

        assertSame(stored, reader.withSaveId(stored))
        verify(exactly = 0) { extractor.extractTitleIdWithSource(any(), any(), any()) }
    }

    @Test
    fun `a stored save id without its category is replaced by the full one from the file`() = runTest {
        val read = reader.withSaveId(game(titleId = "524D4345", saveId = "524D4345"))

        assertEquals("524D4345", read.titleId)
        assertEquals(SAVE_ID, read.saveId)
        coVerify(exactly = 1) { gameDao.setSaveId(GAME_ID, SAVE_ID) }
    }

    @Test
    fun `a 3DS save id stored as one number is replaced by the split one`() = runTest {
        every { extractor.extractTitleIdWithSource(any(), any(), any()) } returns
            TitleIdResult(titleId = "0004000000175E00", fromBinary = true, saveId = "00040000/00175e00")

        val read = reader.withSaveId(
            game(titleId = "0004000000175E00", saveId = "0004000000175E00").copy(platformSlug = "3ds")
        )

        assertEquals("00040000/00175e00", read.saveId)
    }

    @Test
    fun `a stored save id without its category is kept when the file names another title`() = runTest {
        val stored = game(titleId = "53423445", saveId = "53423445")

        assertSame(stored, reader.withSaveId(stored))
        assertSame(stored, reader.withSaveId(stored))
        coVerify(exactly = 0) { gameDao.setSaveId(any(), any()) }
        verify(exactly = 1) { extractor.extractTitleIdWithSource(any(), any(), any()) }
    }

    @Test
    fun `a stored save id without its category is kept when the file gives no fuller one`() = runTest {
        every { extractor.extractTitleIdWithSource(any(), any(), any()) } returns
            TitleIdResult(titleId = "1010EC00", fromBinary = false, saveId = "1010ec00")
        val stored = game(titleId = "1010EC00", saveId = "1010ec00").copy(platformSlug = "wiiu")

        assertSame(stored, reader.withSaveId(stored))
        coVerify(exactly = 0) { gameDao.setSaveId(any(), any()) }
    }

    @Test
    fun `a save id on a platform without categories leaves the file unread`() = runTest {
        val stored = game(titleId = "ULUS10041", saveId = "ULUS10041").copy(platformSlug = "psp")

        assertSame(stored, reader.withSaveId(stored))
        verify(exactly = 0) { extractor.extractTitleIdWithSource(any(), any(), any()) }
    }

    @Test
    fun `a file that gives no id is read once`() = runTest {
        every { extractor.extractTitleIdWithSource(any(), any(), any()) } returns null
        val stored = game(titleId = null, saveId = null)

        assertSame(stored, reader.withSaveId(stored))
        assertSame(stored, reader.withSaveId(stored))

        verify(exactly = 1) { extractor.extractTitleIdWithSource(any(), any(), any()) }
    }

    private fun game(titleId: String?, saveId: String?) = GameEntity(
        id = GAME_ID,
        title = "Game",
        sortTitle = "game",
        platformId = 1L,
        platformSlug = "wii",
        rommId = 7L,
        igdbId = null,
        localPath = rom.absolutePath,
        source = GameSource.ROMM_SYNCED,
        titleId = titleId,
        saveId = saveId
    )

    private companion object {
        const val GAME_ID = 5L
        const val SAVE_ID = "00010004/524d4345"
    }
}
