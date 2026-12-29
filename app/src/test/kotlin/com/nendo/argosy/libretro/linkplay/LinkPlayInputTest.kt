package com.nendo.argosy.libretro.linkplay

import android.view.KeyEvent
import com.nendo.argosy.core.input.hardwareIdOf
import com.nendo.argosy.core.input.pads.FakePads
import com.nendo.argosy.core.input.pads.JoyConIds
import com.nendo.argosy.core.input.pads.JoyCons
import com.nendo.argosy.libretro.ControllerSeating
import com.swordfish.libretrodroid.GLRetroView
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.TestScope
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class LinkPlayInputTest {

    private val pads = FakePads()
    private val left = pads.left(deviceId = 11)
    private val right = pads.right(deviceId = 12)
    private val view = mockk<GLRetroView>(relaxed = true)
    private var menus = 0
    private lateinit var input: LinkPlayInput

    @Before
    fun setUp() {
        pads.install()
        pads.connect(left, right)
        val game = LinkPlayGame(1, null, "Game", "gba", "rom", "saves", null)
        input = LinkPlayInput(mockk(relaxed = true), game, "mgba", TestScope()) { menus++ }
        input.attach(view)
        JoyCons.onSavedOrder(listOf(JoyConIds.pairOf(hardwareIdOf(left), hardwareIdOf(right))))
        JoyCons.setInGame(true)
        pads.connect(right)
    }

    @After
    fun tearDown() = pads.uninstall()

    private fun send(keyCode: Int, action: Int) = input.onKey(pads.key(right, scanCode = 0, keyCode = keyCode, action = action))

    @Test
    fun `a half waiting for its other half presses nothing in the match`() {
        assertTrue(send(KeyEvent.KEYCODE_BUTTON_A, KeyEvent.ACTION_DOWN))

        verify(exactly = 0) { view.onKeyDown(any(), any()) }
        assertEquals(0, menus)
    }

    @Test
    fun `a waiting half's release still reaches the match`() {
        send(KeyEvent.KEYCODE_BUTTON_A, KeyEvent.ACTION_UP)

        verify { view.onKeyUp(KeyEvent.KEYCODE_BUTTON_A, any()) }
    }

    @Test
    fun `a waiting half opens the menu`() {
        send(KeyEvent.KEYCODE_BUTTON_START, KeyEvent.ACTION_DOWN)

        assertEquals(1, menus)
    }

    @Test
    fun `releasing held input covers every player's pad`() {
        input = LinkPlayInput(mockk(relaxed = true), LinkPlayGame(1, null, "Game", "gba", "rom", "saves", null), "mgba", TestScope()) {}
        input.attach(view)
        runCatching { input.releaseHeldButtons() }

        verify { view.sendMotionEvent(GLRetroView.MOTION_SOURCE_DPAD, 0f, 0f, ControllerSeating.PORT_COUNT - 1) }
        verify { view.sendKeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BUTTON_A, ControllerSeating.PORT_COUNT - 1) }
    }
}
