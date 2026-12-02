package com.nendo.argosy.ui.home.grid

import android.content.Context
import com.nendo.argosy.data.local.entity.HomeGridPageEntity
import com.nendo.argosy.data.local.entity.PageAudioKind
import com.nendo.argosy.data.local.entity.PageBackgroundKind
import com.nendo.argosy.data.repository.HomeGridPageRepository
import com.nendo.argosy.data.repository.HomeTileRepository
import com.nendo.argosy.domain.model.GridCell
import com.nendo.argosy.domain.model.HomeScrollAxis
import com.nendo.argosy.ui.components.CustomGridState
import com.nendo.argosy.ui.components.GridPageSettings
import com.nendo.argosy.ui.components.PageChooserAction
import com.nendo.argosy.ui.components.PageChooserEntry
import com.nendo.argosy.ui.components.PageChooserKind
import com.nendo.argosy.ui.components.PageChooserState
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Test

private const val PAGED = "PAGED"
private const val SCROLL = "SCROLL"

class CustomGridSectionSettingsTest {

    private val pageRepository = mockk<HomeGridPageRepository>(relaxed = true)

    private var state = CustomGridState(columns = 4, rows = 3)

    private val coordinator = CustomGridCoordinator(
        context = mockk<Context>(relaxed = true),
        scope = CoroutineScope(Dispatchers.Unconfined),
        repository = mockk<HomeTileRepository>(relaxed = true),
        pageRepository = pageRepository,
        ownerUserId = { null },
        pickerEntries = { _, _, _ -> emptyList() },
        read = { state },
        write = { transform -> state = transform(state) }
    )

    private fun row(kind: String, sortOrder: Int = 0, startLine: Int = 0, dim: Int? = null, blur: Int? = null) =
        HomeGridPageEntity(
            ownerUserId = null,
            sortOrder = sortOrder,
            gridKind = kind,
            startLine = startLine,
            dimPercent = dim,
            blurPercent = blur
        )

    private fun observe(vararg rows: HomeGridPageEntity) {
        every { pageRepository.observePages(any()) } returns flowOf(rows.toList())
        coordinator.observePageSettings()
    }

    private fun scrollingAt(row: Int) {
        state = state.copy(scrollAxis = HomeScrollAxis.VERTICAL, cell = GridCell(0, row))
    }

    @Test
    fun `a paged grid reads its page and ignores sections`() {
        observe(row(PAGED, sortOrder = 0, blur = 20, dim = 5), row(SCROLL, startLine = 0, blur = 80, dim = 60))

        assertEquals(20, state.currentPageSettings.blurPercent)
        assertEquals(5, state.currentPageSettings.dimPercent)
    }

    @Test
    fun `a paged grid keys settings by page`() {
        observe(row(PAGED, sortOrder = 0, dim = 5), row(PAGED, sortOrder = 1, dim = 40))
        state = state.copy(page = 1)

        assertEquals(40, state.currentPageSettings.dimPercent)
    }

    @Test
    fun `a scrolling grid reads the section holding the cursor and ignores pages`() {
        observe(
            row(PAGED, sortOrder = 0, dim = 99),
            row(SCROLL, startLine = 0, dim = 10),
            row(SCROLL, startLine = 4, dim = 30)
        )

        scrollingAt(2)
        assertEquals(10, state.currentPageSettings.dimPercent)
        scrollingAt(4)
        assertEquals(30, state.currentPageSettings.dimPercent)
        scrollingAt(40)
        assertEquals(30, state.currentPageSettings.dimPercent)
    }

    @Test
    fun `a scrolling grid before its first section reads defaults`() {
        observe(row(SCROLL, startLine = 4, dim = 30))

        scrollingAt(1)
        assertEquals(GridPageSettings(), state.currentPageSettings)
    }

    @Test
    fun `a scrolling grid with no sections reads defaults even beside stored pages`() {
        observe(row(PAGED, sortOrder = 0, dim = 99, blur = 10))

        scrollingAt(0)
        assertEquals(GridPageSettings(), state.currentPageSettings)
    }

    @Test
    fun `setting a dim on a paged grid writes the page`() {
        observe(row(PAGED, sortOrder = 0, blur = 20))

        coordinator.setPageDim(35)

        assertEquals(35, state.currentPageSettings.dimPercent)
        coVerify(exactly = 1) { pageRepository.setLook(null, 0, 20, 35) }
        coVerify(exactly = 0) { pageRepository.setSectionLook(any(), any(), any(), any()) }
    }

    @Test
    fun `setting a blur on a scrolling grid writes the section holding the cursor`() {
        observe(row(SCROLL, startLine = 0), row(SCROLL, startLine = 4, dim = 30))
        scrollingAt(6)

        coordinator.setPageBlur(150)

        assertEquals(100, state.sectionSettings.getValue(4).blurPercent)
        coVerify(exactly = 1) { pageRepository.setSectionLook(null, 4, 100, 30) }
        coVerify(exactly = 0) { pageRepository.setLook(any(), any(), any(), any()) }
    }

    @Test
    fun `setting a blur before the first stored section creates the first section at line 0`() {
        observe(row(SCROLL, startLine = 4))
        scrollingAt(1)

        coordinator.setPageBlur(20)

        assertEquals(20, state.sectionSettings.getValue(0).blurPercent)
        coVerify(exactly = 1) { pageRepository.setSectionLook(null, 0, 20, null) }
    }

    @Test
    fun `a backdrop chosen on a scrolling grid lands on the section holding the cursor`() {
        state = state.copy(sectionSettings = mapOf(4 to GridPageSettings()))
        scrollingAt(6)
        coordinator.openPageChooser(PageChooserKind.BACKDROP)
        state = state.copy(
            pageChooser = state.pageChooser?.copy(
                entries = listOf(PageChooserEntry(label = "", action = PageChooserAction.UseCoverGlow))
            )
        )

        coordinator.confirmPageChooser()

        assertEquals(PageBackgroundKind.COVER_GLOW, state.sectionSettings.getValue(4).backgroundKind)
        coVerify(exactly = 1) {
            pageRepository.setSectionBackground(null, 4, PageBackgroundKind.COVER_GLOW, null, null)
        }
        coVerify(exactly = 0) { pageRepository.setBackground(any(), any(), any(), any(), any()) }
    }

    @Test
    fun `music chosen on a scrolling grid lands on the section holding the cursor`() {
        scrollingAt(2)
        state = state.copy(
            pageChooser = PageChooserState(
                kind = PageChooserKind.MUSIC,
                page = 0,
                sectionStart = 0,
                entries = listOf(PageChooserEntry(label = "", action = PageChooserAction.UseTrack("/t.ogg")))
            )
        )

        coordinator.confirmPageChooser()

        assertEquals("/t.ogg", state.sectionSettings.getValue(0).audioPath)
        coVerify(exactly = 1) { pageRepository.setSectionAudio(null, 0, PageAudioKind.THEME, "/t.ogg") }
        coVerify(exactly = 0) { pageRepository.setAudio(any(), any(), any(), any()) }
    }

    @Test
    fun `the page chooser opened on a scrolling grid names the cursor's section`() {
        state = state.copy(sectionSettings = mapOf(3 to GridPageSettings()))
        scrollingAt(5)

        coordinator.openPageChooser(PageChooserKind.BACKDROP)

        assertEquals(3, state.pageChooser?.sectionStart)
    }

    @Test
    fun `a new section copies the look of the section it splits`() {
        state = state.copy(sectionSettings = mapOf(0 to GridPageSettings(dimPercent = 40)))
        scrollingAt(2)

        coordinator.createSectionAtCursor()

        assertEquals(40, state.sectionSettings.getValue(2).dimPercent)
        coVerify(exactly = 1) { pageRepository.createSection(null, 2, copyFrom = 0) }
    }

    @Test
    fun `deleting a section merges its lines into the section before it`() {
        state = state.copy(
            sectionSettings = mapOf(0 to GridPageSettings(dimPercent = 10), 3 to GridPageSettings(dimPercent = 70))
        )
        scrollingAt(4)

        coordinator.deleteCurrentSection()

        assertEquals(0, state.currentSectionStart)
        assertEquals(10, state.currentPageSettings.dimPercent)
        coVerify(exactly = 1) { pageRepository.removeSection(null, 3) }
    }

    @Test
    fun `the first section cannot be deleted`() {
        state = state.copy(sectionSettings = mapOf(0 to GridPageSettings()))
        scrollingAt(1)

        coordinator.deleteCurrentSection()

        assertEquals(setOf(0), state.sectionSettings.keys)
        coVerify(exactly = 0) { pageRepository.removeSection(any(), any()) }
    }
}
