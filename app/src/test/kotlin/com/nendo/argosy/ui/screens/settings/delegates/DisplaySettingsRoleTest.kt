package com.nendo.argosy.ui.screens.settings.delegates

import com.nendo.argosy.data.preferences.DisplayPreferences
import com.nendo.argosy.data.preferences.DisplayRoleOverride
import com.nendo.argosy.data.preferences.UserPreferences
import com.nendo.argosy.data.preferences.UserPreferencesRepository
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DisplaySettingsRoleTest {

    private val stored = MutableStateFlow(
        UserPreferences(display = DisplayPreferences(displayRoleOverride = DisplayRoleOverride.STANDARD))
    )

    private val preferences = mockk<UserPreferencesRepository>(relaxed = true) {
        every { preferences } returns stored
    }

    private val delegate = DisplaySettingsDelegate(
        preferencesRepository = preferences,
        gameRepository = mockk(relaxed = true),
        ledController = mockk(relaxed = true),
        screenCaptureManager = mockk(relaxed = true),
        homeLayoutWriter = mockk(relaxed = true),
        homeAppAvailability = mockk(relaxed = true)
    )

    @Test
    fun `a swap made outside Settings changes the Control Screen row`() = runTest {
        delegate.observeDisplayRole(backgroundScope)
        runCurrent()
        assertEquals(DisplayRoleOverride.STANDARD, delegate.state.value.displayRoleOverride)

        stored.value = stored.value.copy(
            display = stored.value.display.copy(displayRoleOverride = DisplayRoleOverride.SWAPPED)
        )
        runCurrent()

        assertEquals(DisplayRoleOverride.SWAPPED, delegate.state.value.displayRoleOverride)
    }
}
