package com.nendo.argosy.ui.retro

import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.DrawerItem
import com.nendo.argosy.ui.input.InputDispatcher
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.navigation.AppPages
import com.nendo.argosy.ui.navigation.Screen
import com.nendo.argosy.ui.theme.PixelLook
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class RetroPageInputTest {

    private val boundary = InputResult.handled(SoundType.BOUNDARY)
    private val ownPress = InputResult.handled(SoundType.TOGGLE)
    private val opened = mutableListOf<String>()
    private val bar = RetroBarFocus()
    private var upAnswer = InputResult.UNHANDLED
    private var canLeave = true

    private val page = object : InputHandler {
        override fun onUp() = upAnswer
        override fun onDown() = ownPress
        override fun onLeft() = ownPress
        override fun onConfirm() = ownPress
        override fun onBack() = ownPress
        override fun onContextMenu() = ownPress
        override fun onNextTrigger() = ownPress
    }

    private val pages = AppPages(
        items = listOf(Screen.Home.route, Screen.Library.route, Screen.Music.route).map { DrawerItem(it, 0) },
        open = { opened += it },
        openQuickPanel = { opened += "panel" }
    )

    private var atTop = false
    private val input = RetroPageInput(page, RetroBarControls(bar, Screen.Library.route) { pages }, { atTop }) { canLeave }

    @Before
    fun wear() {
        PixelLook.isOn = true
    }

    @After
    fun takeOff() {
        PixelLook.isOn = false
        InputDispatcher.currentIsRepeat = false
    }

    @Test
    fun `up past the top of a page reaches its own icon, however the page says it is at the top`() {
        listOf(InputResult.UNHANDLED, boundary).forEach { answer ->
            bar.release()
            upAnswer = answer

            input.onUp()

            assertEquals(1, bar.slot.value)
        }
    }

    @Test
    fun `up leaves a page that says it is at the top, whatever it would answer`() {
        upAnswer = InputResult.HANDLED
        atTop = true

        input.onUp()

        assertEquals(1, bar.slot.value)
    }

    @Test
    fun `up stays on the page while it can move, is held down, has something open or is in the normal look`() {
        fun staysOnPage(answer: InputResult) {
            upAnswer = answer
            assertEquals(answer, input.onUp())
            assertNull(bar.slot.value)
        }
        staysOnPage(InputResult.HANDLED)
        InputDispatcher.currentIsRepeat = true
        staysOnPage(boundary)
        InputDispatcher.currentIsRepeat = false
        canLeave = false
        staysOnPage(boundary)
        canLeave = true
        PixelLook.isOn = false
        staysOnPage(InputResult.UNHANDLED)
    }

    @Test
    fun `the bar opens pages and the quick panel, and its own icon goes back to the page`() {
        listOf(0 to listOf(Screen.Home.route), 1 to emptyList(), 3 to listOf("panel")).forEach { (slot, expected) ->
            opened.clear()
            bar.focus(slot)

            input.onConfirm()

            assertEquals(expected, opened)
            assertNull(bar.slot.value)
        }
    }

    @Test
    fun `a page inside another can go back to it from its icon`() {
        var left = 0
        val inside = RetroPageInput(page, RetroBarControls(bar, Screen.Library.route, { left++ }) { pages }) { canLeave }
        bar.focus(1)

        inside.onConfirm()

        assertEquals(1, left)
        assertEquals(null, bar.slot.value)
    }

    @Test
    fun `the page's buttons rest while the bar has focus`() {
        bar.focus(0)

        assertEquals(boundary, input.onContextMenu())
        assertEquals(boundary, input.onLeft())
        input.onBack()
        assertNull(bar.slot.value)
        assertEquals(ownPress, input.onContextMenu())
        assertEquals(ownPress, input.onLeft())
    }

    @Test
    fun `changing the section goes back to the page`() {
        bar.focus(0)

        assertEquals(ownPress, input.onNextTrigger())
        assertNull(bar.slot.value)
    }
}
