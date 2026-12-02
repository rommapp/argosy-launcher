package com.nendo.argosy.data.repository

import com.nendo.argosy.data.cache.ImageCacheManager
import com.nendo.argosy.data.local.dao.HomeGridPageDao
import com.nendo.argosy.data.local.entity.HomeGridPageEntity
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
    fun `removing a section deletes only its scroll row`() = runTest {
        val section = HomeGridPageEntity(id = 3L, ownerUserId = OWNER, sortOrder = 0, gridKind = SCROLL, startLine = 6)
        coEvery { dao.getAt(OWNER, SCROLL, 0, 6) } returns section

        repository.removeSection(OWNER, 6)

        coVerify(exactly = 1) { dao.delete(section) }
        coVerify(exactly = 0) { dao.closeGapAfter(any(), any(), any()) }
    }
}
