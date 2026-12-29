package com.nendo.argosy.ui.components

import com.nendo.argosy.core.input.ControllerProfile
import com.nendo.argosy.data.model.GameOverlayLayout
import com.nendo.argosy.data.model.OverlayDetail
import com.nendo.argosy.data.model.OverlayGroup
import com.nendo.argosy.data.model.ResolvedOverlayLayout
import com.nendo.argosy.data.preferences.ActiveControllerProfile
import com.nendo.argosy.data.preferences.ActiveControllerProfiles
import com.nendo.argosy.data.preferences.ControlsPreferencesRepository
import com.nendo.argosy.data.preferences.DisplayPreferencesRepository
import com.nendo.argosy.data.preferences.MenuWrapMode
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.preferences.UserPreferences
import com.nendo.argosy.data.preferences.UserPreferencesRepository
import com.nendo.argosy.data.repository.GameOverlayLayoutRepository
import com.nendo.argosy.data.social.SocialConnectionState
import com.nendo.argosy.data.social.SocialRepository
import com.nendo.argosy.hardware.PerformanceTuningControls
import com.nendo.argosy.ui.common.OverlayPageRow
import com.nendo.argosy.ui.common.OverlayPlace
import com.nendo.argosy.ui.components.activity.QuickActivityController
import com.nendo.argosy.ui.components.activity.QuickActivityState
import com.nendo.argosy.ui.components.power.QuickPowerController
import com.nendo.argosy.ui.components.power.QuickPowerState
import com.nendo.argosy.ui.input.InputHandler
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class QuickSettingsOverlayTest {

    private val layouts = MutableStateFlow(ResolvedOverlayLayout(GameOverlayLayout()))
    private val universal = MutableStateFlow(GameOverlayLayout())
    private val repository = mockk<GameOverlayLayoutRepository>(relaxed = true) {
        every { resolved(any()) } returns layouts
        every { universal } returns this@QuickSettingsOverlayTest.universal
    }

    private fun showing(layout: GameOverlayLayout) {
        layouts.value = ResolvedOverlayLayout(layout)
        universal.value = layout
    }

    private fun TestScope.controller(): QuickSettingsController {
        val controller = QuickSettingsController(
            preferencesRepository = mockk<UserPreferencesRepository>(relaxed = true) {
                every { userPreferences } returns flowOf(UserPreferences())
            },
            displayPreferencesRepository = mockk<DisplayPreferencesRepository>(relaxed = true),
            controlsPreferencesRepository = mockk<ControlsPreferencesRepository>(relaxed = true),
            syncPreferencesRepository = mockk<SyncPreferencesRepository>(relaxed = true),
            activeControllerProfiles = mockk<ActiveControllerProfiles>(relaxed = true) {
                every { active } returns flowOf(
                    ActiveControllerProfile(controllerId = null, profile = ControllerProfile(), saved = false)
                )
            },
            brightnessController = mockk(relaxed = true),
            volumeController = mockk(relaxed = true),
            performanceResolver = mockk(relaxed = true),
            performanceStore = mockk(relaxed = true),
            tuningControls = PerformanceTuningControls.Unavailable,
            overlayLayouts = repository,
            overlayCanDrag = true,
            refreshController = mockk(relaxed = true),
            hardwareStatsReader = mockk(relaxed = true),
            ledController = mockk(relaxed = true),
            socialRepository = mockk<SocialRepository>(relaxed = true) {
                every { connectionState } returns MutableStateFlow(SocialConnectionState.Disconnected)
            },
            hapticManager = mockk(relaxed = true),
            soundManager = mockk(relaxed = true),
            quickFriends = mockk(relaxed = true),
            power = mockk<QuickPowerController>(relaxed = true) {
                every { state } returns MutableStateFlow(QuickPowerState())
            },
            activity = mockk<QuickActivityController>(relaxed = true) {
                every { state } returns MutableStateFlow(QuickActivityState())
            },
            wrapMode = { MenuWrapMode.OFF },
            scope = backgroundScope,
            deviceDispatcher = StandardTestDispatcher(testScheduler)
        )
        backgroundScope.launch { controller.state.collect {} }
        controller.setOpen(true)
        runCurrent()
        controller.selectPage(QuickSettingsPage.PERFORMANCE)
        return controller
    }

    private fun QuickSettingsController.input(): InputHandler =
        createInputHandler(onDismiss = {}, onOpenDeviceAccess = null, onOpenRoute = null)

    private fun QuickSettingsController.focusedPageRowKey(): String? {
        val page = state.value.overlay.page
        return page.rows.getOrNull(overlayPage.focus.value.row)?.key
    }

    private fun editedUniversal(): (GameOverlayLayout) -> GameOverlayLayout {
        val transform = slot<(GameOverlayLayout) -> GameOverlayLayout>()
        coVerify { repository.editUniversal(capture(transform)) }
        return transform.captured
    }

    @Test
    fun `Confirm on the overlay switch turns it on in the universal layout outside a game`() = runTest {
        val controller = controller()
        controller.focusItem(QuickSettingsItem.OverlayEnabled)

        controller.input().onConfirm()
        runCurrent()

        val transform = slot<(GameOverlayLayout) -> GameOverlayLayout>()
        coVerify { repository.edit(null, capture(transform)) }
        assertTrue(transform.captured(GameOverlayLayout()).enabled)
    }

    @Test
    fun `Confirm on Customize opens the overlay page`() = runTest {
        showing(GameOverlayLayout(enabled = true))
        val controller = controller()
        runCurrent()
        controller.focusItem(QuickSettingsItem.OverlayCustomize)

        controller.input().onConfirm()
        runCurrent()

        assertTrue(controller.state.value.overlay.pageOpen)
    }

    @Test
    fun `with the overlay off, Customize opens the page on the player list alone and Right moves it`() = runTest {
        showing(GameOverlayLayout(enabled = false))
        val controller = controller()
        runCurrent()
        controller.focusItem(QuickSettingsItem.OverlayCustomize)
        controller.input().onConfirm()
        runCurrent()

        val players = OverlayPageRow.Position(OverlayGroup.PLAYERS)
        assertEquals(listOf(players), controller.state.value.overlay.page.rows)
        assertEquals(players.key, controller.focusedPageRowKey())

        controller.input().onRight()
        runCurrent()

        assertEquals(OverlayPlace.TOP_RIGHT, OverlayPlace.of(editedUniversal()(GameOverlayLayout()).players))
    }

    @Test
    fun `Back on the overlay page closes it`() = runTest {
        showing(GameOverlayLayout(enabled = true))
        val controller = controller()
        runCurrent()
        controller.openOverlayPage()
        runCurrent()

        controller.input().onBack()
        runCurrent()

        assertFalse(controller.state.value.overlay.pageOpen)
    }

    @Test
    fun `Right on Detail outside a game edits the universal layout`() = runTest {
        showing(GameOverlayLayout(enabled = true))
        val controller = controller()
        runCurrent()
        controller.openOverlayPage()
        runCurrent()
        assertEquals(OverlayPageRow.Detail.key, controller.focusedPageRowKey())

        controller.input().onRight()
        runCurrent()

        assertEquals(OverlayDetail.EXPANDED, editedUniversal()(GameOverlayLayout()).detail)
    }

    @Test
    fun `page focus stays on its row when rows above it disappear`() = runTest {
        showing(GameOverlayLayout(enabled = true, detail = OverlayDetail.EXPANDED))
        val controller = controller()
        runCurrent()
        controller.openOverlayPage()
        runCurrent()
        controller.overlayPage.focusRow(OverlayPageRow.Drag)

        showing(GameOverlayLayout(enabled = true, detail = OverlayDetail.COMPACT))
        runCurrent()

        assertEquals(OverlayPageRow.Drag.key, controller.focusedPageRowKey())
    }
}
