package com.nendo.argosy.data.repository

import com.nendo.argosy.data.preferences.DisplayPreferences
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.preferences.UserPreferences
import com.nendo.argosy.data.preferences.UserPreferencesRepository
import com.nendo.argosy.domain.model.CustomGridConfig
import com.nendo.argosy.domain.model.GridAxis
import com.nendo.argosy.domain.model.HomeLayoutSettings
import com.nendo.argosy.domain.model.HomeScrollAxis
import com.nendo.argosy.domain.model.HomeTileAutoAdd
import com.nendo.argosy.domain.model.ScrollArrangement
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

private const val OWNER = 4L

class HomeLayoutWriterTest {

    private val preferences = mockk<UserPreferencesRepository>(relaxed = true)
    private val homeTileRepository = mockk<HomeTileRepository>(relaxed = true)
    private val syncPreferences = mockk<SyncPreferencesRepository>(relaxed = true).also {
        coEvery { it.getRommUserId() } returns OWNER
    }

    private val writer = HomeLayoutWriter(
        preferencesRepository = preferences,
        customGridShapeStore = CustomGridShapeStore(),
        homeTileRepository = homeTileRepository,
        syncPreferencesRepository = syncPreferences
    )

    private fun stored(grid: CustomGridConfig) {
        every { preferences.userPreferences } returns flowOf(
            UserPreferences(display = DisplayPreferences(homeLayout = HomeLayoutSettings(customGrid = grid)))
        )
    }

    @Test
    fun `an edited grid keeps the stored page count and scroll arrangement`() = runTest {
        val arrangement = ScrollArrangement(HomeScrollAxis.VERTICAL, 3)
        stored(CustomGridConfig(pageCount = 4, scrollArrangement = arrangement, autoAdd = HomeTileAutoAdd.OFF))
        val written = slot<HomeLayoutSettings>()
        coEvery { preferences.setHomeLayout(capture(written)) } returns Unit

        writer.writeCustomGrid(CustomGridConfig(pageCount = 0, autoAdd = HomeTileAutoAdd.PROMPT))

        assertEquals(4, written.captured.customGrid.pageCount)
        assertEquals(arrangement, written.captured.customGrid.scrollArrangement)
        assertEquals(HomeTileAutoAdd.PROMPT, written.captured.customGrid.autoAdd)
    }

    @Test
    fun `an edit that changes nothing writes nothing`() = runTest {
        val grid = CustomGridConfig(columns = GridAxis.Fixed(4), rows = GridAxis.Fixed(3))
        stored(grid)

        writer.writeCustomGrid(grid.copy(pageCount = 9))

        coVerify(exactly = 0) { preferences.setHomeLayout(any()) }
    }

    @Test
    fun `fewer columns on a scrolling grid edited on Home reflow its tiles`() = runTest {
        val scrolling = CustomGridConfig(columns = GridAxis.Fixed(4), rows = GridAxis.Scroll)
        stored(scrolling)

        writer.writeCustomGrid(scrolling.copy(columns = GridAxis.Fixed(3)))

        coVerify(exactly = 1) { homeTileRepository.reflowScroll(OWNER, any(), any()) }
    }
}
