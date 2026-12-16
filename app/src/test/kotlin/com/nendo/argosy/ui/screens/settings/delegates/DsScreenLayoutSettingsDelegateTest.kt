package com.nendo.argosy.ui.screens.settings.delegates

import com.nendo.argosy.data.preferences.DsScreenLayout
import com.nendo.argosy.data.preferences.DsScreenLayoutPreferencesRepository
import com.nendo.argosy.data.preferences.DsScreenLayouts
import com.nendo.argosy.data.preferences.DsScreenOrientation
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class DsScreenLayoutSettingsDelegateTest {

    private val stored = MutableStateFlow(DsScreenLayouts())
    private val preferences: DsScreenLayoutPreferencesRepository = mockk(relaxed = true) {
        every { layouts } returns stored
    }

    @Test
    fun `stepping the upright row moves only the upright layout and saves it`() = runTest {
        val delegate = DsScreenLayoutSettingsDelegate(preferences)

        delegate.cycle(this, DsScreenOrientation.UPRIGHT, 1)
        advanceUntilIdle()

        assertEquals(DsScreenLayout.BOTTOM_TOP, delegate.state.value.upright)
        assertEquals(DsScreenLayout.SIDE_BY_SIDE, delegate.state.value.sideways)
        coVerify(exactly = 1) { preferences.setLayout(DsScreenOrientation.UPRIGHT, DsScreenLayout.BOTTOM_TOP) }
    }

    @Test
    fun `stepping the sideways row back from the first layout wraps to the last`() = runTest {
        val delegate = DsScreenLayoutSettingsDelegate(preferences)
        delegate.select(this, DsScreenOrientation.SIDEWAYS, DsScreenLayout.TOP_BOTTOM)

        delegate.cycle(this, DsScreenOrientation.SIDEWAYS, -1)
        advanceUntilIdle()

        assertEquals(DsScreenLayout.HYBRID_BOTTOM, delegate.state.value.sideways)
        coVerify(exactly = 1) { preferences.setLayout(DsScreenOrientation.SIDEWAYS, DsScreenLayout.HYBRID_BOTTOM) }
    }

    @Test
    fun `stored layouts reach the rows`() = runTest {
        val delegate = DsScreenLayoutSettingsDelegate(preferences)
        stored.value = DsScreenLayouts(upright = DsScreenLayout.TOP_ONLY, sideways = DsScreenLayout.HYBRID_TOP)

        delegate.observe(backgroundScope)
        runCurrent()

        assertEquals(DsScreenLayout.TOP_ONLY, delegate.state.value.upright)
        assertEquals(DsScreenLayout.HYBRID_TOP, delegate.state.value.sideways)
    }
}
