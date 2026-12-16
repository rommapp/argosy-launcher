package com.nendo.argosy.libretro

import android.graphics.Bitmap
import com.nendo.argosy.R
import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.data.local.entity.HotkeyAction
import com.nendo.argosy.libretro.ui.NetplayMenuRole
import com.nendo.argosy.ui.notification.InGameNotice
import com.nendo.argosy.ui.notification.NotificationSeverity
import com.swordfish.libretrodroid.GLRetroView
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class HotkeyDispatcherTest {

    private class QuickSaveRequest(val screenshot: Bitmap?, val onResult: (Boolean) -> Unit)

    private fun build(
        netplayInSession: Boolean,
        netplayRole: NetplayMenuRole?,
        hardcore: Boolean = false,
        serializable: Boolean = true,
        quickLoadSucceeds: Boolean = true,
        noticeSink: MutableList<InGameNotice> = mutableListOf(),
        retroView: GLRetroView = mockk(relaxed = true),
        sunSteps: MutableList<Int> = mutableListOf(),
        recenters: MutableList<Unit> = mutableListOf(),
        layoutSteps: MutableList<Unit> = mutableListOf(),
        quickSaves: MutableList<QuickSaveRequest> = mutableListOf(),
        quickSaveSucceeds: Boolean? = true,
        quickLoads: MutableList<Unit> = mutableListOf(),
        quickSuspends: MutableList<Unit> = mutableListOf()
    ): HotkeyDispatcher {
        every { retroView.captureRawFrame() } returns null
        return HotkeyDispatcher(
            videoSettings = mockk(relaxed = true),
            hotkeyManager = mockk(relaxed = true),
            getRetroView = { retroView },
            showNotice = { noticeSink.add(it) },
            isHardcoreMode = { hardcore },
            canSerialize = { serializable },
            isNetplayInSession = { netplayInSession },
            getNetplayRole = { netplayRole },
            onShowMenu = {},
            onFastForwardChanged = {},
            onRewindChanged = {},
            onResetGame = {},
            onQuickSuspend = { quickSuspends.add(Unit) },
            onCycleCoreOption = { _, _, _ -> },
            onSendCoreInput = { _, _ -> },
            onSpeedrunSplit = {},
            onSpeedrunUndoSplit = {},
            onSpeedrunSkipSplit = {},
            onSpeedrunToggleTimer = {},
            onSpeedrunResetTimer = {},
            onStepSunLevel = { sunSteps.add(it) },
            onRecenterGyroAim = { recenters.add(Unit) },
            onNextScreenLayout = { layoutSteps.add(Unit) },
            quickSave = { screenshot, onResult ->
                val request = QuickSaveRequest(screenshot, onResult)
                quickSaves.add(request)
                quickSaveSucceeds?.let { request.onResult(it) }
            },
            quickLoad = { onResult ->
                quickLoads.add(Unit)
                onResult(quickLoadSucceeds)
            }
        )
    }

    private fun notice(severity: NotificationSeverity, title: Int, body: Int? = null) = InGameNotice(
        severity = severity,
        title = NotificationText.Res(title),
        body = body?.let { NotificationText.Res(it) }
    )

    @Test
    fun sunHotkeysStepTheLevelUpAndDown() {
        val steps = mutableListOf<Int>()
        val dispatcher = build(false, null, sunSteps = steps)
        dispatcher.dispatch(config(HotkeyAction.SUN_BRIGHTER))
        dispatcher.dispatch(config(HotkeyAction.SUN_DIMMER))
        assertEquals(listOf(1, -1), steps)
    }

    @Test
    fun recenterHotkeyRecentersGyroAim() {
        val recenters = mutableListOf<Unit>()
        val dispatcher = build(false, null, recenters = recenters)
        dispatcher.dispatch(config(HotkeyAction.RECENTER_GYRO_AIM))
        assertEquals(1, recenters.size)
    }

    @Test
    fun nextScreenLayoutHotkeyStepsTheLayoutOnce() {
        val steps = mutableListOf<Unit>()
        val dispatcher = build(false, null, layoutSteps = steps)
        assertEquals(true, dispatcher.dispatch(config(HotkeyAction.NEXT_SCREEN_LAYOUT)))
        assertEquals(1, steps.size)
    }

    private fun config(action: HotkeyAction) = HotkeyManager.HotkeyConfig(
        action = action,
        keyCodes = setOf(1),
        controllerId = null,
        isEnabled = true,
        holdMs = 0
    )

    @Test
    fun quickSave_offline_performs_save() {
        val notices = mutableListOf<InGameNotice>()
        val saves = mutableListOf<QuickSaveRequest>()
        val dispatcher = build(false, null, noticeSink = notices, quickSaves = saves)
        dispatcher.dispatch(config(HotkeyAction.QUICK_SAVE))
        assertEquals(1, saves.size)
        assertEquals(
            listOf(notice(NotificationSeverity.SUCCESS, R.string.ingame_hotkey_quicksave_success_title)),
            notices
        )
    }

    @Test
    fun quickSave_hands_the_frame_to_the_injected_save_and_never_touches_the_core() {
        val notices = mutableListOf<InGameNotice>()
        val retroView: GLRetroView = mockk(relaxed = true)
        val frame: Bitmap = mockk(relaxed = true)
        val saves = mutableListOf<QuickSaveRequest>()
        val dispatcher = build(
            false,
            null,
            noticeSink = notices,
            retroView = retroView,
            quickSaves = saves,
            quickSaveSucceeds = null
        )
        every { retroView.captureRawFrame() } returns frame

        dispatcher.dispatch(config(HotkeyAction.QUICK_SAVE))

        assertSame(frame, saves.single().screenshot)
        verify(exactly = 0) { retroView.serializeState() }
        verify(exactly = 0) { retroView.serializeSRAM() }
        assertEquals(emptyList<InGameNotice>(), notices)

        saves.single().onResult(true)

        assertEquals(
            listOf(notice(NotificationSeverity.SUCCESS, R.string.ingame_hotkey_quicksave_success_title)),
            notices
        )
    }

    @Test
    fun quickSave_reports_failure_when_the_injected_save_refuses() {
        val notices = mutableListOf<InGameNotice>()
        val dispatcher = build(false, null, noticeSink = notices, quickSaveSucceeds = false)

        dispatcher.dispatch(config(HotkeyAction.QUICK_SAVE))

        assertEquals(
            listOf(notice(NotificationSeverity.ERROR, R.string.ingame_hotkey_quicksave_failure_title)),
            notices
        )
    }

    @Test
    fun quickSave_unsupported_core_never_calls_the_save() {
        val notices = mutableListOf<InGameNotice>()
        val saves = mutableListOf<QuickSaveRequest>()
        val dispatcher = build(false, null, serializable = false, noticeSink = notices, quickSaves = saves)

        dispatcher.dispatch(config(HotkeyAction.QUICK_SAVE))

        assertEquals(0, saves.size)
        assertEquals(
            listOf(
                notice(
                    NotificationSeverity.WARNING,
                    R.string.ingame_hotkey_quicksave_unsupported_title,
                    R.string.ingame_hotkey_quicksave_unsupported_body
                )
            ),
            notices
        )
    }

    @Test
    fun quickSuspend_hands_the_whole_suspend_to_the_activity_without_touching_the_core() {
        val retroView: GLRetroView = mockk(relaxed = true)
        val suspends = mutableListOf<Unit>()
        val saves = mutableListOf<QuickSaveRequest>()
        val dispatcher = build(
            false,
            null,
            retroView = retroView,
            quickSaves = saves,
            quickSuspends = suspends
        )

        dispatcher.dispatch(config(HotkeyAction.QUICK_SUSPEND))

        assertEquals(1, suspends.size)
        assertEquals(0, saves.size)
        verify(exactly = 0) { retroView.serializeSRAM() }
        verify(exactly = 0) { retroView.serializeState() }
    }

    @Test
    fun quickSave_host_in_session_performs_save() {
        val notices = mutableListOf<InGameNotice>()
        val saves = mutableListOf<QuickSaveRequest>()
        val dispatcher = build(true, NetplayMenuRole.Host, noticeSink = notices, quickSaves = saves)
        dispatcher.dispatch(config(HotkeyAction.QUICK_SAVE))
        assertEquals(1, saves.size)
        assertEquals(
            listOf(notice(NotificationSeverity.SUCCESS, R.string.ingame_hotkey_quicksave_success_title)),
            notices
        )
    }

    @Test
    fun quickSave_guest_in_session_blocked() {
        val notices = mutableListOf<InGameNotice>()
        val saves = mutableListOf<QuickSaveRequest>()
        val dispatcher = build(true, NetplayMenuRole.Guest, noticeSink = notices, quickSaves = saves)
        dispatcher.dispatch(config(HotkeyAction.QUICK_SAVE))
        assertEquals(0, saves.size)
        assertEquals(
            listOf(
                notice(
                    NotificationSeverity.WARNING,
                    R.string.ingame_hotkey_quicksave_netplay_title,
                    R.string.ingame_hotkey_quicksave_netplay_body
                )
            ),
            notices
        )
    }

    @Test
    fun quickLoad_offline_reports_success_from_the_injected_load() {
        val notices = mutableListOf<InGameNotice>()
        val loads = mutableListOf<Unit>()
        val dispatcher = build(false, null, noticeSink = notices, quickLoads = loads)

        dispatcher.dispatch(config(HotkeyAction.QUICK_LOAD))

        assertEquals(1, loads.size)
        assertEquals(
            listOf(notice(NotificationSeverity.SUCCESS, R.string.ingame_hotkey_quickload_success_title)),
            notices
        )
    }

    @Test
    fun quickLoad_host_in_session_blocked() {
        val notices = mutableListOf<InGameNotice>()
        val loads = mutableListOf<Unit>()
        val dispatcher = build(true, NetplayMenuRole.Host, noticeSink = notices, quickLoads = loads)
        dispatcher.dispatch(config(HotkeyAction.QUICK_LOAD))
        assertEquals(0, loads.size)
        assertEquals(
            listOf(
                notice(
                    NotificationSeverity.WARNING,
                    R.string.ingame_hotkey_quickload_netplay_title,
                    R.string.ingame_hotkey_quickload_netplay_body
                )
            ),
            notices
        )
    }

    @Test
    fun quickLoad_guest_in_session_blocked() {
        val notices = mutableListOf<InGameNotice>()
        val loads = mutableListOf<Unit>()
        val dispatcher = build(true, NetplayMenuRole.Guest, noticeSink = notices, quickLoads = loads)
        dispatcher.dispatch(config(HotkeyAction.QUICK_LOAD))
        assertEquals(0, loads.size)
        assertEquals(
            listOf(
                notice(
                    NotificationSeverity.WARNING,
                    R.string.ingame_hotkey_quickload_netplay_title,
                    R.string.ingame_hotkey_quickload_netplay_body
                )
            ),
            notices
        )
    }

    @Test
    fun quickLoad_core_rejection_reports_failure() {
        val notices = mutableListOf<InGameNotice>()
        val dispatcher = build(
            netplayInSession = false,
            netplayRole = null,
            quickLoadSucceeds = false,
            noticeSink = notices
        )

        dispatcher.dispatch(config(HotkeyAction.QUICK_LOAD))

        assertEquals(
            listOf(notice(NotificationSeverity.ERROR, R.string.ingame_hotkey_quickload_failure_title)),
            notices
        )
    }

    @Test
    fun quickLoad_hardcore_blocks_the_injected_load() {
        val notices = mutableListOf<InGameNotice>()
        val loads = mutableListOf<Unit>()
        val dispatcher = build(false, null, hardcore = true, noticeSink = notices, quickLoads = loads)

        dispatcher.dispatch(config(HotkeyAction.QUICK_LOAD))

        assertEquals(0, loads.size)
        assertEquals(
            listOf(
                notice(
                    NotificationSeverity.WARNING,
                    R.string.ingame_hotkey_quickload_hardcore_title,
                    R.string.ingame_hotkey_quickload_hardcore_body
                )
            ),
            notices
        )
    }

    @Test
    fun quickSave_hardcore_blocks_even_for_host() {
        val notices = mutableListOf<InGameNotice>()
        val saves = mutableListOf<QuickSaveRequest>()
        val dispatcher = build(
            true,
            NetplayMenuRole.Host,
            hardcore = true,
            noticeSink = notices,
            quickSaves = saves
        )
        dispatcher.dispatch(config(HotkeyAction.QUICK_SAVE))
        assertEquals(0, saves.size)
        assertEquals(
            listOf(
                notice(
                    NotificationSeverity.WARNING,
                    R.string.ingame_hotkey_quicksave_hardcore_title,
                    R.string.ingame_hotkey_quicksave_hardcore_body
                )
            ),
            notices
        )
    }
}
