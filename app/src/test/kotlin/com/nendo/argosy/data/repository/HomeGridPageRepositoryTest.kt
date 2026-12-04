package com.nendo.argosy.data.repository

import com.nendo.argosy.data.cache.ImageCacheManager
import com.nendo.argosy.data.local.dao.HomeGridPageDao
import com.nendo.argosy.data.local.entity.HomeGridPageEntity
import com.nendo.argosy.data.local.entity.PageAudioKind
import com.nendo.argosy.data.local.entity.PageBackgroundKind
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

private const val OWNER = 1L
private const val PAGED = "PAGED"
private const val SCROLL = "SCROLL"
private const val DEFAULT = HomeGridPageRepository.DEFAULT_BACKDROP_KIND

class HomeGridPageRepositoryTest {

    private val dao = mockk<HomeGridPageDao>(relaxed = true)
    private val repository = HomeGridPageRepository(dao, mockk<ImageCacheManager>(relaxed = true))

    @Test
    fun `a page's look is written to its paged row`() = runTest {
        val stored = HomeGridPageEntity(id = 4L, ownerUserId = OWNER, sortOrder = 2, backgroundPath = "/bg.png")
        coEvery { dao.getAt(OWNER, PAGED, 2, 0) } returns stored
        val written = slot<HomeGridPageEntity>()
        coEvery { dao.update(capture(written)) } returns Unit

        repository.setLook(OWNER, 2, blurPercent = 15, dimPercent = 40)

        assertEquals(stored.copy(blurPercent = 15, dimPercent = 40), written.captured)
    }

    @Test
    fun `a section's look creates a scroll row at its start line`() = runTest {
        coEvery { dao.getAt(OWNER, SCROLL, 0, 6) } returns null
        val inserted = slot<HomeGridPageEntity>()
        coEvery { dao.insert(capture(inserted)) } returns 9L
        val written = slot<HomeGridPageEntity>()
        coEvery { dao.update(capture(written)) } returns Unit

        repository.setSectionLook(OWNER, 6, blurPercent = null, dimPercent = 25)

        assertEquals(SCROLL to 6, inserted.captured.gridKind to inserted.captured.startLine)
        assertEquals(0, inserted.captured.sortOrder)
        assertEquals(9L, written.captured.id)
        assertEquals(null to 25, written.captured.blurPercent to written.captured.dimPercent)
    }

    @Test
    fun `removing a page closes the gap among pages only`() = runTest {
        repository.removePage(OWNER, 1)

        coVerify(exactly = 1) { dao.getAt(OWNER, PAGED, 1, 0) }
        coVerify(exactly = 1) { dao.closeGapAfter(OWNER, PAGED, 1) }
    }

    @Test
    fun `a new section carries the look and sound of the section it splits`() = runTest {
        val source = HomeGridPageEntity(
            id = 2L,
            ownerUserId = OWNER,
            sortOrder = 0,
            gridKind = SCROLL,
            startLine = 0,
            backgroundKind = "FILE",
            backgroundPath = "/bg.png",
            audioKind = "THEME",
            audioPath = "/t.ogg",
            blurPercent = 20,
            dimPercent = 35
        )
        coEvery { dao.getAt(OWNER, SCROLL, 0, 4) } returns null
        coEvery { dao.getAt(OWNER, SCROLL, 0, 0) } returns source
        coEvery { dao.insert(any()) } returns 7L
        val written = slot<HomeGridPageEntity>()
        coEvery { dao.update(capture(written)) } returns Unit

        repository.createSection(OWNER, 4, copyFrom = 0)

        assertEquals(7L, written.captured.id)
        assertEquals(4, written.captured.startLine)
        assertEquals(source.copy(id = 7L, startLine = 4, createdAt = written.captured.createdAt), written.captured)
    }

    @Test
    fun `a new section split from an unstored section keeps the defaults`() = runTest {
        coEvery { dao.getAt(OWNER, SCROLL, 0, any()) } returns null
        coEvery { dao.insert(any()) } returns 7L

        repository.createSection(OWNER, 4, copyFrom = 0)

        coVerify(exactly = 1) { dao.insert(match { it.gridKind == SCROLL && it.startLine == 4 }) }
        coVerify(exactly = 0) { dao.update(any()) }
    }

    @Test
    fun `a section's backdrop and music are written to its scroll row`() = runTest {
        val section = HomeGridPageEntity(id = 3L, ownerUserId = OWNER, sortOrder = 0, gridKind = SCROLL, startLine = 6)
        coEvery { dao.getAt(OWNER, SCROLL, 0, 6) } returns section
        val written = mutableListOf<HomeGridPageEntity>()
        coEvery { dao.update(capture(written)) } returns Unit

        repository.setSectionBackground(OWNER, 6, PageBackgroundKind.COVER_GLOW)
        repository.setSectionAudio(OWNER, 6, PageAudioKind.THEME, "/t.ogg")

        assertEquals(PageBackgroundKind.COVER_GLOW.name, written[0].backgroundKind)
        assertEquals(PageAudioKind.THEME.name to "/t.ogg", written[1].audioKind to written[1].audioPath)
        coVerify(exactly = 0) { dao.getAt(any(), PAGED, any(), any()) }
    }

    @Test
    fun `sharing a page's backdrop writes its backdrop and look to the default row and no sound`() = runTest {
        val page = HomeGridPageEntity(
            id = 2L,
            ownerUserId = OWNER,
            sortOrder = 1,
            backgroundKind = "GAME_ART",
            backgroundPath = null,
            backgroundGameId = 8L,
            audioKind = "THEME",
            audioPath = "/t.ogg",
            blurPercent = 15,
            dimPercent = 45
        )
        coEvery { dao.getAt(OWNER, PAGED, 1, 0) } returns page
        coEvery { dao.getAt(OWNER, DEFAULT, 0, 0) } returns null
        val inserted = slot<HomeGridPageEntity>()
        coEvery { dao.insert(capture(inserted)) } returns 11L
        val written = slot<HomeGridPageEntity>()
        coEvery { dao.update(capture(written)) } returns Unit

        repository.copyPageBackdropToDefault(OWNER, 1)

        assertEquals(DEFAULT, inserted.captured.gridKind)
        assertEquals(0 to 0, inserted.captured.sortOrder to inserted.captured.startLine)
        assertEquals(11L, written.captured.id)
        assertEquals(DEFAULT, written.captured.gridKind)
        assertEquals("GAME_ART", written.captured.backgroundKind)
        assertEquals(null to 8L, written.captured.backgroundPath to written.captured.backgroundGameId)
        assertEquals(15 to 45, written.captured.blurPercent to written.captured.dimPercent)
        assertEquals(PageAudioKind.GLOBAL.name to null, written.captured.audioKind to written.captured.audioPath)
    }

    @Test
    fun `sharing a section's backdrop reads its scroll row`() = runTest {
        val section = HomeGridPageEntity(
            id = 3L,
            ownerUserId = OWNER,
            sortOrder = 0,
            gridKind = SCROLL,
            startLine = 6,
            backgroundKind = "COVER_GLOW"
        )
        val existing = HomeGridPageEntity(id = 12L, ownerUserId = OWNER, sortOrder = 0, gridKind = DEFAULT)
        coEvery { dao.getAt(OWNER, SCROLL, 0, 6) } returns section
        coEvery { dao.getAt(OWNER, DEFAULT, 0, 0) } returns existing
        val written = slot<HomeGridPageEntity>()
        coEvery { dao.update(capture(written)) } returns Unit

        repository.copySectionBackdropToDefault(OWNER, 6)

        assertEquals(12L to "COVER_GLOW", written.captured.id to written.captured.backgroundKind)
        coVerify(exactly = 0) { dao.insert(any()) }
    }

    @Test
    fun `a page with no backdrop shares nothing`() = runTest {
        coEvery { dao.getAt(OWNER, PAGED, 0, 0) } returns HomeGridPageEntity(ownerUserId = OWNER, sortOrder = 0)

        repository.copyPageBackdropToDefault(OWNER, 0)

        coVerify(exactly = 0) { dao.insert(any()) }
        coVerify(exactly = 0) { dao.update(any()) }
    }

    @Test
    fun `the shared backdrop's look and removal touch only the default row`() = runTest {
        val row = HomeGridPageEntity(id = 12L, ownerUserId = OWNER, sortOrder = 0, gridKind = DEFAULT, dimPercent = 5)
        coEvery { dao.getAt(OWNER, DEFAULT, 0, 0) } returns row
        val written = slot<HomeGridPageEntity>()
        coEvery { dao.update(capture(written)) } returns Unit

        repository.setDefaultBackdropLook(OWNER, 20, 50)
        repository.clearDefaultBackdrop(OWNER)

        assertEquals(row.copy(blurPercent = 20, dimPercent = 50), written.captured)
        coVerify(exactly = 1) { dao.delete(row) }
        coVerify(exactly = 0) { dao.getAt(any(), PAGED, any(), any()) }
        coVerify(exactly = 0) { dao.closeGapAfter(any(), any(), any()) }
    }

    @Test
    fun `the shared backdrop's look is not stored while nothing is shared`() = runTest {
        coEvery { dao.getAt(OWNER, DEFAULT, 0, 0) } returns null

        repository.setDefaultBackdropLook(OWNER, 20, 50)

        coVerify(exactly = 0) { dao.insert(any()) }
        coVerify(exactly = 0) { dao.update(any()) }
    }

    @Test
    fun `removing a section deletes only its scroll row`() = runTest {
        val section = HomeGridPageEntity(id = 3L, ownerUserId = OWNER, sortOrder = 0, gridKind = SCROLL, startLine = 6)
        coEvery { dao.getAt(OWNER, SCROLL, 0, 6) } returns section

        repository.removeSection(OWNER, 6)

        coVerify(exactly = 1) { dao.delete(section) }
        coVerify(exactly = 0) { dao.closeGapAfter(any(), any(), any()) }
    }
}
