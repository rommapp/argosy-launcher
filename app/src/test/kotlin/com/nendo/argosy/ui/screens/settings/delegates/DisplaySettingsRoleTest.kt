package com.nendo.argosy.ui.screens.settings.delegates

import com.nendo.argosy.data.model.DeviceAccessState
import com.nendo.argosy.data.preferences.DisplayPreferences
import com.nendo.argosy.data.preferences.DisplayPreferencesRepository
import com.nendo.argosy.data.preferences.DisplayRoleOverride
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
        DisplayPreferences(displayRoleOverride = DisplayRoleOverride.STANDARD)
    )

    private val preferences = mockk<DisplayPreferencesRepository>(relaxed = true) {
        every { preferences } returns stored
    }

    private val access = MutableStateFlow(DeviceAccessState())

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
        deviceAccess = mockk { every { state } returns access }
    )

    @Test
    fun `the home app row follows a change made in Android's settings`() = runTest {
        delegate.observeDefaultHome(backgroundScope)
        runCurrent()
        assertEquals(false, delegate.state.value.isDefaultHome)

        access.value = DeviceAccessState(isHomeApp = true)
        runCurrent()

        assertEquals(true, delegate.state.value.isDefaultHome)
        assertEquals(true, delegate.isDefaultHome)
    }

    @Test
    fun `a swap made outside Settings changes the Control Screen row`() = runTest {
        delegate.observeDisplayRole(backgroundScope)
        runCurrent()
        assertEquals(DisplayRoleOverride.STANDARD, delegate.state.value.displayRoleOverride)

        stored.value = stored.value.copy(displayRoleOverride = DisplayRoleOverride.SWAPPED)
        runCurrent()

        assertEquals(DisplayRoleOverride.SWAPPED, delegate.state.value.displayRoleOverride)
    }
}
