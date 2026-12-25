package com.nendo.argosy.data.emulator

import com.nendo.argosy.data.emulator.definitions.BundledEmulatorDefinitions
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class EmulatorDownloadOfferTest {

    @Before
    fun setUp() {
        BundledEmulatorDefinitions.publish()
    }

    @After
    fun tearDown() {
        CustomEmulatorOverlays.clear()
    }

    private fun offered(id: String) = EmulatorRegistry.offersDownload(EmulatorRegistry.getById(id)!!)

    @Test
    fun `paid and abandoned emulators are not offered as downloads`() {
        val hidden = listOf(
            "drastic", "pizza_boy_gb_pro", "pizza_boy_gba_pro", "ppsspp_gold", "mupen64plus_fz_pro",
            "md_emu", "saturn_emu", "ax360e", "magic_dosbox", "dolphin_mmjr", "citra_mmj", "fbalpha",
            "m64pro_fzx_plus", "dosbox_turbo", "pizza_boy_sc", "pizza_boy_sc_pro"
        )
        assertEquals(emptyList<String>(), hidden.filter(::offered))
    }

    @Test
    fun `free emulators and SUPER ZSNES are offered as downloads`() {
        val shown = listOf("melonds", "ppsspp", "super_zsnes", "pizza_boy_ds", "redream", "aps3e")
        assertEquals(emptyList<String>(), shown.filterNot(::offered))
    }

    @Test
    fun `a hidden download keeps its place in the order that picks an installed emulator`() {
        assertEquals(true, "drastic" in EmulatorRegistry.getRecommendedEmulators().getValue("nds"))
    }
}
