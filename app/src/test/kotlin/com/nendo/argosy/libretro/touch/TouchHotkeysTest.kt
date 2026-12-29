package com.nendo.argosy.libretro.touch

import com.nendo.argosy.data.local.entity.HotkeyAction
import com.nendo.argosy.libretro.DsScreenLayoutOptions
import com.nendo.argosy.libretro.LibretroCoreRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TouchHotkeysTest {

    private fun offered(slug: String, coreId: String, hwStates: Boolean = false) =
        touchHotkeysFor(slug, listOf(coreId), hwStates)

    @Test
    fun `a light system offers everything but the screen layout`() {
        assertEquals(
            listOf(
                HotkeyAction.FAST_FORWARD,
                HotkeyAction.REWIND,
                HotkeyAction.QUICK_SAVE,
                HotkeyAction.QUICK_LOAD,
                HotkeyAction.IN_GAME_MENU
            ),
            offered("gba", "mgba")
        )
    }

    @Test
    fun `a link match keeps only the menu of the hotkeys a layout may hold`() {
        val alone = TouchControlsSession("gbc", "gambatte", hwCoreSaveStatesEnabled = false, isGamepadConnected = false)
        assertTrue(alone.hotkeys.contains(HotkeyAction.REWIND))
        assertEquals(listOf(HotkeyAction.IN_GAME_MENU), alone.copy(isLinkMatch = true).hotkeys)
    }

    @Test
    fun `next screen layout is offered only on a DS core that has layouts`() {
        assertTrue(HotkeyAction.NEXT_SCREEN_LAYOUT in offered("nds", DsScreenLayoutOptions.MELONDS_DS_CORE_ID))
        assertTrue(HotkeyAction.NEXT_SCREEN_LAYOUT !in offered("nds", "desmume2015"))
    }

    @Test
    fun `a system too heavy to rewind does not offer rewind`() {
        val hotkeys = offered("psx", "mednafen_psx_hw")
        assertTrue(HotkeyAction.REWIND !in hotkeys)
        assertTrue(HotkeyAction.QUICK_SAVE in hotkeys)
    }

    @Test
    fun `a system without states offers only fast forward and the menu`() {
        assertEquals(
            listOf(HotkeyAction.FAST_FORWARD, HotkeyAction.IN_GAME_MENU),
            offered("psp", "ppsspp", hwStates = true)
        )
    }

    @Test
    fun `a core that crashes on states offers them only when they are allowed`() {
        assertTrue(HotkeyAction.QUICK_SAVE !in offered("dreamcast", "flycast", hwStates = false))
        assertTrue(HotkeyAction.QUICK_SAVE in offered("dreamcast", "flycast", hwStates = true))
    }

    @Test
    fun `every built-in system offers fast forward and the menu`() {
        LibretroCoreRegistry.getSupportedPlatforms().forEach { slug ->
            val cores = LibretroCoreRegistry.getCoresForPlatform(slug).map { it.coreId }
            val hotkeys = touchHotkeysFor(slug, cores, hwCoreSaveStatesEnabled = false)
            assertTrue(slug, hotkeys.containsAll(listOf(HotkeyAction.FAST_FORWARD, HotkeyAction.IN_GAME_MENU)))
        }
    }
}
