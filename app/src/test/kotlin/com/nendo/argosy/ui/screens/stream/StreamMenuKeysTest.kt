package com.nendo.argosy.ui.screens.stream

import android.view.KeyEvent
import com.nendo.argosy.data.local.entity.HotkeyAction
import com.nendo.argosy.data.local.entity.HotkeyEntity
import com.nendo.argosy.data.repository.InputConfigRepository
import com.nendo.argosy.hardware.SystemHotkeyConfig
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StreamMenuKeysTest {

    private val start = KeyEvent.KEYCODE_BUTTON_START
    private val select = KeyEvent.KEYCODE_BUTTON_SELECT
    private val l1 = KeyEvent.KEYCODE_BUTTON_L1
    private val r1 = KeyEvent.KEYCODE_BUTTON_R1
    private val r3 = KeyEvent.KEYCODE_BUTTON_THUMBR

    private val opened = mutableListOf<String>()
    private var system = SystemHotkeyConfig.DISABLED

    private suspend fun TestScope.keys(vararg menu: Int): StreamMenuKeys {
        val inputConfig = mockk<InputConfigRepository>(relaxed = true) {
            coEvery { getHotkeys() } returns listOf(
                HotkeyEntity(action = HotkeyAction.IN_GAME_MENU, buttonComboJson = menu.toList().toString()),
                HotkeyEntity(action = HotkeyAction.FAST_FORWARD, buttonComboJson = "[$r1]")
            )
            every { parseHotkeyCombo(any()) } answers {
                firstArg<HotkeyEntity>().buttonComboJson.trim('[', ']').split(',').map { it.trim().toInt() }
            }
        }
        return StreamMenuKeys(
            scope = this,
            inputConfig = inputConfig,
            systemCombosFor = { system },
            onMenu = { opened += "menu" },
            onQuickPanel = { opened += "panel" },
            onGameSwitcher = { opened += "switcher" }
        ).also { it.load("ps2") }
    }

    private fun StreamMenuKeys.down(keyCode: Int) = onKey(StreamKey(keyCode, KeyEvent.ACTION_DOWN, 0, 7, "pad"))

    private fun StreamMenuKeys.up(keyCode: Int) = onKey(StreamKey(keyCode, KeyEvent.ACTION_UP, 0, 7, "pad"))

    @Test
    fun `start and select open the menu in either order and only the last press is kept from the game`() = runTest {
        listOf(start to select, select to start).forEach { (first, last) ->
            opened.clear()
            val keys = keys(start, select)

            assertFalse(keys.down(first))
            assertTrue(keys.down(last))
            assertEquals(listOf("menu"), opened)
        }
    }

    @Test
    fun `the menu opens again after it was closed with the releases missed`() = runTest {
        val keys = keys(start, select)
        keys.down(start)
        keys.down(select)
        keys.clear()

        assertFalse(keys.down(start))
        assertTrue(keys.down(select))
        assertEquals(listOf("menu", "menu"), opened)
    }

    @Test
    fun `other hotkeys and a menu hotkey the game needs stay with the game`() = runTest {
        val keys = keys(r3)

        assertFalse(keys.down(r1))
        assertFalse(keys.down(r3))
        assertTrue(opened.isEmpty())
    }

    @Test
    fun `the quick panel and game switcher combos open theirs`() = runTest {
        system = SystemHotkeyConfig.DISABLED.copy(
            enabled = true,
            quickPanelCombo = listOf(select, l1),
            resumeCombo = listOf(select, r1)
        )
        val keys = keys(start, select)

        assertFalse(keys.down(select))
        assertTrue(keys.down(l1))
        assertTrue(keys.up(l1))
        assertTrue(keys.down(r1))
        assertEquals(listOf("panel", "switcher"), opened)
    }

    @Test
    fun `a back tap opens the menu and a hold the quick panel`() = runTest {
        val keys = keys(start, select)

        assertTrue(keys.down(KeyEvent.KEYCODE_BACK))
        assertTrue(keys.up(KeyEvent.KEYCODE_BACK))
        assertEquals(listOf("menu"), opened)

        keys.down(KeyEvent.KEYCODE_BACK)
        advanceTimeBy(600)
        keys.up(KeyEvent.KEYCODE_BACK)
        assertEquals(listOf("menu", "panel"), opened)
    }
}
