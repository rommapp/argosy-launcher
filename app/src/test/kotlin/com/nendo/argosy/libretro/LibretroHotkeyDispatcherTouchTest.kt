package com.nendo.argosy.libretro

import android.view.KeyEvent
import com.nendo.argosy.R
import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.data.local.entity.FastForwardMode
import com.nendo.argosy.data.local.entity.HotkeyAction
import com.nendo.argosy.libretro.ui.NetplayMenuRole
import com.nendo.argosy.ui.notification.InGameNotice
import com.swordfish.libretrodroid.GLRetroView
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import io.mockk.verifyOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibretroHotkeyDispatcherTouchTest {

    private val calls = mutableListOf<String>()
    private val notices = mutableListOf<InGameNotice>()
    private var hardcore = false
    private var netplay = false
    private var fastForwardMode = FastForwardMode.HOLD

    private val dispatcher = LibretroHotkeyDispatcher(
        hotkeyManager = HotkeyManager(mockk(relaxed = true)),
        videoSettings = mockk(relaxed = true) {
            every { rewindEnabled } returns true
            every { fastForwardEnabled } returns true
            every { fastForwardSpeed } returns 4
            every { fastForwardMode } answers { this@LibretroHotkeyDispatcherTouchTest.fastForwardMode }
        },
        getRetroView = { retroView },
        showNotice = { notices += it },
        isHardcoreMode = { hardcore },
        canSerialize = { true },
        isNetplayInSession = { netplay },
        getNetplayRole = { NetplayMenuRole.Guest.takeIf { netplay } },
        onShowMenu = { calls += "menu" },
        onQuickSuspend = {},
        onCycleCoreOption = { _, _, _ -> },
        onSendCoreInput = { _, _ -> },
        onGameReset = {},
        onSpeedrunSplit = {},
        onSpeedrunUndoSplit = {},
        onSpeedrunSkipSplit = {},
        onSpeedrunToggleTimer = {},
        onSpeedrunResetTimer = {},
        onStepSunLevel = {},
        onRecenterGyroAim = {},
        onNextScreenLayout = { calls += "layout" },
        quickSave = { _, _ -> calls += "save" },
        quickLoad = { calls += "load" }
    )
    private val retroView = mockk<GLRetroView>(relaxed = true)

    private fun tap(action: HotkeyAction) {
        dispatcher.onTouchHotkeyDown(action)
        dispatcher.onTouchHotkeyUp(action)
    }

    private fun noticeTitles() = notices.map { (it.title as NotificationText.Res).id }

    @Test
    fun `buttons run the same actions as the controller hotkeys`() {
        listOf(
            HotkeyAction.QUICK_SAVE,
            HotkeyAction.QUICK_LOAD,
            HotkeyAction.IN_GAME_MENU,
            HotkeyAction.NEXT_SCREEN_LAYOUT
        ).forEach(::tap)
        assertEquals(listOf("save", "load", "menu", "layout"), calls)
    }

    @Test
    fun `hardcore blocks the state and rewind buttons and says so`() {
        hardcore = true
        dispatcher.onTouchHotkeyDown(HotkeyAction.QUICK_SAVE)
        dispatcher.onTouchHotkeyDown(HotkeyAction.QUICK_LOAD)
        dispatcher.onTouchHotkeyDown(HotkeyAction.REWIND)
        assertTrue(calls.isEmpty())
        assertFalse(dispatcher.isRewinding)
        assertEquals(
            listOf(
                R.string.ingame_hotkey_quicksave_hardcore_title,
                R.string.ingame_hotkey_quickload_hardcore_title,
                R.string.ingame_hotkey_rewind_hardcore_title
            ),
            noticeTitles()
        )
    }

    @Test
    fun `hardcore leaves fast forward alone`() {
        hardcore = true
        dispatcher.onTouchHotkeyDown(HotkeyAction.FAST_FORWARD)
        assertTrue(dispatcher.isFastForwarding)
    }

    @Test
    fun `a netplay guest gets no state, speed or rewind from the buttons`() {
        netplay = true
        listOf(
            HotkeyAction.QUICK_SAVE,
            HotkeyAction.QUICK_LOAD,
            HotkeyAction.FAST_FORWARD,
            HotkeyAction.REWIND
        ).forEach(dispatcher::onTouchHotkeyDown)
        assertTrue(calls.isEmpty())
        assertFalse(dispatcher.isFastForwarding)
        assertFalse(dispatcher.isRewinding)
        assertEquals(
            listOf(R.string.ingame_hotkey_quicksave_netplay_title, R.string.ingame_hotkey_quickload_netplay_title),
            noticeTitles()
        )
    }

    @Test
    fun `in hold mode fast forward lasts as long as the finger, whatever else is released`() {
        dispatcher.onTouchHotkeyDown(HotkeyAction.FAST_FORWARD)
        dispatcher.onKeyUp(KeyEvent.KEYCODE_BUTTON_A)
        assertTrue(dispatcher.isFastForwarding)
        dispatcher.onTouchHotkeyUp(HotkeyAction.FAST_FORWARD)
        assertFalse(dispatcher.isFastForwarding)
    }

    @Test
    fun `in toggle mode each press switches fast forward`() {
        fastForwardMode = FastForwardMode.TOGGLE
        tap(HotkeyAction.FAST_FORWARD)
        assertTrue(dispatcher.isFastForwarding)
        tap(HotkeyAction.FAST_FORWARD)
        assertFalse(dispatcher.isFastForwarding)
    }

    @Test
    fun `rewind lasts as long as the finger`() {
        dispatcher.onTouchHotkeyDown(HotkeyAction.REWIND)
        dispatcher.onKeyUp(KeyEvent.KEYCODE_BUTTON_A)
        assertTrue(dispatcher.isRewinding)
        dispatcher.onTouchHotkeyUp(HotkeyAction.REWIND)
        assertFalse(dispatcher.isRewinding)
    }

    @Test
    fun `fast forward picks up again after a rewind, and the next tap ends it`() {
        fastForwardMode = FastForwardMode.TOGGLE
        tap(HotkeyAction.FAST_FORWARD)
        tap(HotkeyAction.REWIND)
        verifyOrder {
            retroView.frameSpeed = 4
            retroView.frameSpeed = 1
            retroView.isRewinding = false
            retroView.frameSpeed = 4
        }
        tap(HotkeyAction.FAST_FORWARD)
        assertFalse(dispatcher.isFastForwarding)
        verify(exactly = 2) { retroView.frameSpeed = 1 }
    }

    @Test
    fun `a rewind without fast forward ends at normal speed`() {
        tap(HotkeyAction.REWIND)
        verify(exactly = 0) { retroView.frameSpeed = 4 }
    }

    @Test
    fun `opening a menu ends what a finger was holding`() {
        dispatcher.onTouchHotkeyDown(HotkeyAction.FAST_FORWARD)
        dispatcher.releaseHeldInput()
        assertFalse(dispatcher.isFastForwarding)
        dispatcher.onTouchHotkeyUp(HotkeyAction.FAST_FORWARD)
        assertFalse(dispatcher.isFastForwarding)
    }
}
