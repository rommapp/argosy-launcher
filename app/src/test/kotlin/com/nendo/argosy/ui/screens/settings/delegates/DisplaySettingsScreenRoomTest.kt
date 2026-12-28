package com.nendo.argosy.ui.screens.settings.delegates

import com.nendo.argosy.data.preferences.DisplayPreferencesRepository
import com.nendo.argosy.data.preferences.ScreenRoom
import com.nendo.argosy.data.preferences.UiScaleStep
import com.nendo.argosy.domain.model.HomeLayoutKind
import com.nendo.argosy.domain.model.HomeLayoutSettings
import com.nendo.argosy.ui.screens.settings.DisplayState
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DisplaySettingsScreenRoomTest {

    private val small = ScreenRoom(fitsEveryHomeLayout = false, largestUiScale = UiScaleStep.LARGE)

    private val reported = MutableStateFlow(ScreenRoom())

    private val preferences = mockk<DisplayPreferencesRepository>(relaxed = true) {
        every { room } returns reported
    }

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
    ).also {
        it.updateState(
            DisplayState(
                homeLayout = HomeLayoutSettings(selected = HomeLayoutKind.COLUMNS),
                uiScaleStep = UiScaleStep.EXTRA_LARGE
            )
        )
    }

    @Test
    fun `an open settings page follows the screen shrinking and growing back`() = runTest {
        delegate.observeScreenRoom(backgroundScope)
        reported.value = small
        runCurrent()
        assertEquals(HomeLayoutKind.AUTO_GRID, delegate.state.value.homeLayout.selected)
        assertEquals(UiScaleStep.LARGE, delegate.state.value.drawnUiScale)

        reported.value = ScreenRoom()
        runCurrent()
        assertEquals(HomeLayoutKind.COLUMNS, delegate.state.value.homeLayout.selected)
        assertEquals(UiScaleStep.EXTRA_LARGE, delegate.state.value.drawnUiScale)
    }

    @Test
    fun `picking the step already drawn keeps the larger stored one`() = runTest {
        delegate.observeScreenRoom(backgroundScope)
        reported.value = small
        runCurrent()

        delegate.setUiScaleStep(this, UiScaleStep.LARGE)
        runCurrent()

        assertEquals(UiScaleStep.EXTRA_LARGE, delegate.state.value.uiScaleStep)
        coVerify(exactly = 0) { preferences.setUiScaleStep(any()) }
    }
}
