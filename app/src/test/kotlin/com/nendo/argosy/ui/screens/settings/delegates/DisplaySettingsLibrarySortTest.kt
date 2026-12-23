package com.nendo.argosy.ui.screens.settings.delegates

import com.nendo.argosy.data.model.SortOption
import com.nendo.argosy.data.preferences.DisplayPreferencesRepository
import com.nendo.argosy.ui.screens.settings.librarySortDescending
import com.nendo.argosy.ui.screens.settings.librarySortOption
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Test

class DisplaySettingsLibrarySortTest {

    private val scope = TestScope(UnconfinedTestDispatcher())
    private val preferences = mockk<DisplayPreferencesRepository>(relaxed = true)

    private val delegate = DisplaySettingsDelegate(
        displayPreferences = preferences,
        controlsPreferences = mockk(relaxed = true),
        appPreferences = mockk(relaxed = true),
        builtinEmulatorPreferences = mockk(relaxed = true),
        gameRepository = mockk(relaxed = true),
        ledController = mockk(relaxed = true),
        screenCaptureManager = mockk(relaxed = true),
        homeLayoutWriter = mockk(relaxed = true),
        homeAppAvailability = mockk(relaxed = true),
        deviceAccess = mockk(relaxed = true)
    )

    private fun shown() = delegate.state.value.let { it.librarySortOption to it.librarySortDescending }

    @Test
    fun `a new sort starts in its usual direction`() {
        delegate.setLibraryDefaultSort(scope, SortOption.RATING)

        assertEquals(SortOption.RATING to true, shown())
        coVerify(exactly = 1) { preferences.setLibraryDefaultSort("RATING", true) }
    }

    @Test
    fun `the direction changes without touching the sort, and picking the same sort keeps it`() {
        delegate.setLibraryDefaultSort(scope, SortOption.RATING)
        delegate.setLibraryDefaultSortDescending(scope, false)
        delegate.setLibraryDefaultSort(scope, SortOption.RATING)

        assertEquals(SortOption.RATING to false, shown())
        coVerify(exactly = 1) { preferences.setLibraryDefaultSort("RATING", false) }
    }

    @Test
    fun `stepping goes through each sort once and wraps`() {
        val seen = SortOption.entries.map {
            delegate.cycleLibraryDefaultSort(scope, 1)
            delegate.state.value.librarySortOption
        }

        assertEquals(SortOption.entries.drop(1) + SortOption.TITLE, seen)
        delegate.cycleLibraryDefaultSort(scope, -1)
        assertEquals(SortOption.entries.last(), delegate.state.value.librarySortOption)
    }
}
