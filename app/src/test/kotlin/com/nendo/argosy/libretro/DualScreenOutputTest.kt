package com.nendo.argosy.libretro

import com.nendo.argosy.data.emulator.definitions.BundledDefinitionsRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test

class DualScreenOutputTest {

    @get:Rule
    val definitions = BundledDefinitionsRule()

    @Test
    fun `melonDS DS splits across both displays held to a single Top-Bottom layout`() {
        val output = DualScreenOutput.forCore("melondsds")

        assertNotNull(output)
        assertEquals(
            mapOf(
                "melonds_number_of_screen_layouts" to "1",
                "melonds_screen_layout1" to "top-bottom",
                "melonds_screen_gap" to "0",
                "melonds_touch_mode" to "touch"
            ),
            output!!.coreOptions
        )
    }

    @Test
    fun `GBA DS sends its packed frame with the game on top, one half per display`() {
        val output = DualScreenOutput.forCore("gba_ds")!!

        assertEquals(mapOf("gbads_views" to "disabled", "gbads_screens" to "game_top"), output.coreOptions)
        assertEquals(480f / 320f, output.primaryAspect, 0f)
        assertEquals(480f / 320f, output.secondaryAspect, 0f)
    }

    @Test
    fun `GBA DS is a built-in choice for Game Boy and GBA and a RetroArch core with its own save folder`() {
        val core = LibretroCoreRegistry.getCoreById("gba_ds")!!
        assertEquals(setOf("gb", "gbc", "gba"), core.platforms)
        assertEquals("gba_ds_libretro_android.so", core.fileName)
        assertEquals("GBA DS", com.nendo.argosy.data.emulator.EmulatorRegistry.getRetroArchSaveDirName("gba_ds"))
    }

    @Test
    fun `both melonDS cores show the same halves of the frame`() {
        val legacy = DualScreenOutput.forCore("melonds")!!
        val ds = DualScreenOutput.forCore("melondsds")!!

        assertEquals(legacy.primaryAspect, ds.primaryAspect, 0f)
        assertEquals(legacy.secondaryAspect, ds.secondaryAspect, 0f)
        assertSame(legacy.primary, ds.primary)
        assertSame(legacy.secondary, ds.secondary)
    }

    @Test
    fun `match screen size applies to both melonDS cores and not to Azahar`() {
        assertEquals(true, DualScreenOutput.forCore("melonds")!!.matchesScreenSize)
        assertEquals(true, DualScreenOutput.forCore("melondsds")!!.matchesScreenSize)
        assertEquals(false, DualScreenOutput.forCore("azahar")!!.matchesScreenSize)
    }

    @Test
    fun `a single-screen core has no split`() {
        assertNull(DualScreenOutput.forCore("snes9x"))
    }
}
