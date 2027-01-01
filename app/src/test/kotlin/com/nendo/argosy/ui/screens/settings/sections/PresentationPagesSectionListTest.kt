package com.nendo.argosy.ui.screens.settings.sections

import com.nendo.argosy.domain.model.HomeLayoutKind
import com.nendo.argosy.domain.model.HomeLayoutSettings
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.settings.DisplayState
import com.nendo.argosy.ui.screens.settings.SettingsSection
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.routeNavigateToBoxArt
import com.nendo.argosy.ui.screens.settings.routeNavigateToHomeScreen
import com.nendo.argosy.ui.screens.settings.routeNavigateToLibraryView
import com.nendo.argosy.ui.screens.settings.routeNavigateToScreensaver
import com.nendo.argosy.ui.screens.settings.routePopSection
import io.mockk.every
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class PresentationPagesSectionListTest {

    @get:Rule
    val viewModelScopeRule = ViewModelScopeRule()

    private class Page(
        val key: String,
        val section: SettingsSection,
        val open: (SettingsViewModel) -> Unit,
        val route: (SettingsViewModel) -> Unit
    )

    private val pages = listOf(
        Page("homeScreen", SettingsSection.HOME_SCREEN, { it.navigateToHomeScreen() }, ::routeNavigateToHomeScreen),
        Page("libraryView", SettingsSection.LIBRARY_VIEW, { it.navigateToLibraryView() }, ::routeNavigateToLibraryView),
        Page("boxArt", SettingsSection.BOX_ART, { it.navigateToBoxArt() }, ::routeNavigateToBoxArt),
        Page("screensaver", SettingsSection.SCREENSAVER, { it.navigateToScreensaver() }, ::routeNavigateToScreensaver)
    )

    private fun row(key: String, parent: SettingsSection? = null) = SectionListHarness(
        SettingsSection.PRESENTATION_PAGES,
        presentationPagesSettings,
        key,
        SettingsUiState(),
        parent
    )

    @Test
    fun `the page is four links without a heading on every device`() {
        val dualScreen = SettingsUiState(display = DisplayState(dualScreenEnabled = true, hasSecondaryDisplay = true))

        listOf(SettingsUiState(), dualScreen).forEach { state ->
            assertEquals(pages.map { it.key }, presentationPagesSettings.visibleKeys(state))
            assertEquals(pages.map { it.key }, presentationPagesSettings.focusableKeys(state))
        }
    }

    @Test
    fun `the patterns come after the box art in the 16-bit look alone`() {
        val classic = SettingsUiState(
            display = DisplayState(homeLayout = HomeLayoutSettings(selected = HomeLayoutKind.RETRO))
        )

        assertEquals(
            listOf("homeScreen", "libraryView", "boxArt", "backdropPatterns", "screensaver"),
            presentationPagesSettings.focusableKeys(classic)
        )
    }

    @Test
    fun `links open their pages on A and ignore Right`() {
        pages.forEach { page ->
            row(page.key).confirms(InputResult.HANDLED) { verify(exactly = 1) { page.open(vm) } }
            assertEquals(page.key, InputResult.UNHANDLED, row(page.key).handler.onRight())
        }
    }

    @Test
    fun `back from each page returns to the row that opened it`() {
        pages.forEachIndexed { index, page ->
            val harness = row(page.key)
            every { page.open(harness.vm) } answers { page.route(harness.vm) }

            harness.handler.onConfirm()
            assertEquals(page.section, harness.state.value.currentSection)

            assertTrue(routePopSection(harness.vm))
            assertEquals(SettingsSection.PRESENTATION_PAGES, harness.state.value.currentSection)
            assertEquals(index, harness.state.value.focusedIndex)
        }
    }

    @Test
    fun `a group jump past either end is swallowed`() {
        row("homeScreen", parent = SettingsSection.THEME).swallowsGroupJumpsPastTheEnds()
    }
}
