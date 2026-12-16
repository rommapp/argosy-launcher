package com.nendo.argosy.ui.theme

import com.nendo.argosy.core.input.ConnectedControllerTracker
import com.nendo.argosy.data.preferences.DisplayPreferences
import com.nendo.argosy.data.preferences.ThemeMode
import com.nendo.argosy.data.preferences.UiScaleStep
import com.nendo.argosy.data.preferences.UserPreferences
import com.nendo.argosy.data.preferences.UserPreferencesRepository
import com.nendo.argosy.hardware.AmbientLedManager
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ThemeViewModelSeedTest {

    @Before
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel(latest: UserPreferences?) = ThemeViewModel(
        preferencesRepository = mockk<UserPreferencesRepository>(relaxed = true).also {
            every { it.latest } returns latest
            every { it.userPreferences } returns emptyFlow()
        },
        displayPreferences = mockk(relaxed = true),
        ambientLedManager = mockk<AmbientLedManager>(relaxed = true),
        connectedControllerTracker = mockk<ConnectedControllerTracker>().also {
            every { it.connectedControllerIds } returns MutableStateFlow(emptySet())
        }
    )

    @Test
    fun `the first theme state is the stored one when preferences are already read`() {
        val stored = UserPreferences(
            display = DisplayPreferences(themeMode = ThemeMode.DARK, uiScaleStep = UiScaleStep.LARGE)
        )

        assertEquals(stored.toThemeState(), viewModel(stored).themeState.value)
    }

    @Test
    fun `the first theme state falls back to defaults before preferences are read`() {
        assertEquals(ThemeState(), viewModel(latest = null).themeState.value)
    }

    @Test
    fun `stored preferences without custom fonts seed the default fonts`() {
        assertEquals(CustomFontFamilies(), viewModel(UserPreferences()).customFonts.value)
    }

    @Test
    fun `a custom font not loaded yet in this process is not seeded`() {
        val stored = UserPreferences(display = DisplayPreferences(displayFontPath = "/fonts/display-unloaded.ttf"))

        assertEquals(CustomFontFamilies(), viewModel(stored).customFonts.value)
        assertNull(CustomFontLoader.loadedFamilies("/fonts/display-unloaded.ttf", null))
    }
}
