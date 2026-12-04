package com.nendo.argosy.ui.home.grid

import android.content.Context
import com.nendo.argosy.data.local.entity.HomeGridPageEntity
import com.nendo.argosy.data.local.entity.PageBackgroundKind
import com.nendo.argosy.data.repository.HomeGridPageRepository
import com.nendo.argosy.data.repository.HomeTileRepository
import com.nendo.argosy.domain.model.GridCell
import com.nendo.argosy.domain.model.HomeScrollAxis
import com.nendo.argosy.ui.components.CustomGridState
import com.nendo.argosy.ui.components.GridBackdrop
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
import org.junit.Assert.assertNull
import org.junit.Test

class CustomGridDefaultBackdropTest {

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

    private val shared = GridBackdrop(kind = PageBackgroundKind.COVER_GLOW, dimPercent = 30)

    private val ownFile = GridPageSettings(
        backgroundKind = PageBackgroundKind.FILE,
        backgroundPath = "/own.png",
        blurPercent = 10,
        dimPercent = 20
    )

    private fun choose(action: PageChooserAction, sectionStart: Int? = null) {
        state = state.copy(
            pageChooser = PageChooserState(
                kind = PageChooserKind.BACKDROP,
                page = state.page,
                sectionStart = sectionStart,
                entries = listOf(PageChooserEntry(label = "", action = action))
            )
        )
        coordinator.confirmPageChooser()
    }

    @Test
    fun `the stored shared backdrop is read beside the pages without becoming one`() {
        every { pageRepository.observePages(any()) } returns flowOf(
            listOf(
                HomeGridPageEntity(ownerUserId = null, sortOrder = 0, backgroundKind = "FILE", backgroundPath = "/p.png"),
                HomeGridPageEntity(
                    ownerUserId = null,
                    sortOrder = 0,
                    gridKind = HomeGridPageRepository.DEFAULT_BACKDROP_KIND,
                    backgroundKind = "GAME_ART",
                    backgroundPath = "/s.png",
                    backgroundGameId = 4L,
                    blurPercent = 25,
                    dimPercent = 35
                )
            )
        )

        coordinator.observePageSettings()

        assertEquals(setOf(0), state.pageSettings.keys)
        assertEquals("/p.png", state.pageSettings.getValue(0).backgroundPath)
        assertEquals(GridBackdrop(PageBackgroundKind.GAME_ART, "/s.png", 4L, 25, 35), state.defaultBackdrop)
    }

    @Test
    fun `no stored shared backdrop reads as none`() {
        every { pageRepository.observePages(any()) } returns flowOf(emptyList())
        state = state.copy(defaultBackdrop = shared)

        coordinator.observePageSettings()

        assertNull(state.defaultBackdrop)
    }

    @Test
    fun `using a page's backdrop for all pages shares it with its blur and dim`() {
        state = state.copy(pageSettings = mapOf(0 to ownFile))

        choose(PageChooserAction.UseBackdropForAllPages)

        assertEquals(GridBackdrop(PageBackgroundKind.FILE, "/own.png", null, 10, 20), state.defaultBackdrop)
        assertNull(state.pageChooser)
        coVerify(exactly = 1) { pageRepository.copyPageBackdropToDefault(null, 0) }
        coVerify(exactly = 0) { pageRepository.copySectionBackdropToDefault(any(), any()) }
    }

    @Test
    fun `using a section's backdrop for all pages shares the section's`() {
        state = state.copy(
            scrollAxis = HomeScrollAxis.VERTICAL,
            cell = GridCell(0, 5),
            sectionSettings = mapOf(4 to ownFile)
        )

        choose(PageChooserAction.UseBackdropForAllPages, sectionStart = 4)

        assertEquals("/own.png", state.defaultBackdrop?.path)
        coVerify(exactly = 1) { pageRepository.copySectionBackdropToDefault(null, 4) }
        coVerify(exactly = 0) { pageRepository.copyPageBackdropToDefault(any(), any()) }
    }

    @Test
    fun `returning a page to the shared backdrop clears its own`() {
        state = state.copy(pageSettings = mapOf(0 to ownFile), defaultBackdrop = shared)

        choose(PageChooserAction.UseDefaultBackdrop)

        assertEquals(PageBackgroundKind.NONE, state.pageSettings.getValue(0).backgroundKind)
        assertEquals(PageBackgroundKind.COVER_GLOW, state.currentPageSettings.backgroundKind)
        assertEquals(shared, state.defaultBackdrop)
        coVerify(exactly = 1) { pageRepository.setBackground(null, 0, PageBackgroundKind.NONE, null, null) }
    }

    @Test
    fun `removing the shared backdrop leaves pages with their own`() {
        state = state.copy(pageSettings = mapOf(0 to ownFile), defaultBackdrop = shared)

        choose(PageChooserAction.ClearDefaultBackdrop)

        assertNull(state.defaultBackdrop)
        assertEquals(ownFile, state.pageSettings.getValue(0))
        coVerify(exactly = 1) { pageRepository.clearDefaultBackdrop(null) }
    }

    @Test
    fun `dimming a page showing the shared backdrop dims the shared backdrop`() {
        state = state.copy(pageSettings = mapOf(0 to GridPageSettings(dimPercent = 5)), defaultBackdrop = shared)

        coordinator.setPageDim(70)

        assertEquals(70, state.defaultBackdrop?.dimPercent)
        assertEquals(5, state.pageSettings.getValue(0).dimPercent)
        coVerify(exactly = 1) { pageRepository.setDefaultBackdropLook(null, null, 70) }
        coVerify(exactly = 0) { pageRepository.setLook(any(), any(), any(), any()) }
    }

    @Test
    fun `dimming a page with its own backdrop dims only that page`() {
        state = state.copy(pageSettings = mapOf(0 to ownFile), defaultBackdrop = shared)

        coordinator.setPageDim(70)

        assertEquals(shared, state.defaultBackdrop)
        coVerify(exactly = 1) { pageRepository.setLook(null, 0, 10, 70) }
        coVerify(exactly = 0) { pageRepository.setDefaultBackdropLook(any(), any(), any()) }
    }
}
