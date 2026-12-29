package com.nendo.argosy.ui.common

import com.nendo.argosy.core.input.ControllerDetector
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ControllerArtTest {

    private val table = File("src/main/assets/controllers/sdl_controller_list.h")
        .useLines { ControllerArt.parseSdlTable(it) }

    private fun kind(vendorId: Int, productId: Int, name: String? = null) =
        ControllerArt.externalKind(vendorId, productId, name, table)

    @Test
    fun `the vendored SDL table parses and skips commented rows`() {
        assertTrue(table.size > 500)
        assertEquals(null, table[(0x057e shl 16) or 0x2017])
    }

    @Test
    fun `every playstation generation shares the playstation pad`() {
        assertEquals(ControllerKind.PLAYSTATION, kind(0x054c, 0x0268))
        assertEquals(ControllerKind.PLAYSTATION, kind(0x054c, 0x09cc))
        assertEquals(ControllerKind.PLAYSTATION, kind(0x054c, 0x0ce6))
    }

    @Test
    fun `xbox and switch pro pads resolve by product id`() {
        assertEquals(ControllerKind.XBOX, kind(0x045e, 0x028e))
        assertEquals(ControllerKind.XBOX, kind(0x045e, 0x0b12))
        assertEquals(ControllerKind.SWITCH_PRO, kind(0x057e, 0x2009, "Pro Controller"))
    }

    @Test
    fun `joy-cons and nintendo online pads resolve by product id`() {
        assertEquals(ControllerKind.JOYCON_LEFT, kind(0x057e, 0x2006))
        assertEquals(ControllerKind.JOYCON_RIGHT, kind(0x057e, 0x2007))
        assertEquals(ControllerKind.JOYCON_RIGHT, kind(0x057e, 0x2066))
        assertEquals(ControllerKind.JOYCON_LEFT, kind(0x057e, 0x2067))
        assertEquals(ControllerKind.SNES, kind(0x057e, 0x2017))
        assertEquals(ControllerKind.N64, kind(0x057e, 0x2019))
        assertEquals(ControllerKind.RETRO, kind(0x057e, 0x201e))
    }

    @Test
    fun `an unknown pad resolves by whole words in its name, then falls back`() {
        assertEquals(ControllerKind.SNES, kind(0x2dc8, 0x9999, "8BitDo SN30 Pro"))
        assertEquals(ControllerKind.NES, kind(0x2dc8, 0x9997, "Retro NES Controller"))
        assertEquals(ControllerKind.SNES, kind(0x2dc8, 0x9996, "Retro SNES Controller"))
        assertEquals(ControllerKind.GAMECUBE, kind(0x2dc8, 0x9995, "Wired GameCube Style Controller"))
        assertEquals(ControllerKind.RETRO, kind(0x2dc8, 0x9998, "8BitDo M30 gamepad"))
        assertEquals(ControllerKind.MODERN, kind(0x1234, 0x5678, "Generic Gamepad Wireless"))
        assertEquals(ControllerKind.MODERN, kind(0x1234, 0x5678, null))
    }

    @Test
    fun `a HORI taiko drum resolves by product id`() {
        listOf(0x00c9, 0x00f0, 0x01b0, 0x01b1, 0x01b2).forEach { productId ->
            assertEquals(ControllerKind.TAIKO, kind(0x0f0d, productId))
        }
        assertEquals(ControllerKind.TAIKO, kind(0x0f0d, 0x00f0, "HORI CO.,LTD. Taiko Controller"))
    }

    @Test
    fun `a taiko drum resolves by name under any ids`() {
        assertEquals(ControllerKind.TAIKO, kind(0x1234, 0x5678, "TaTaCon"))
        assertEquals(ControllerKind.TAIKO, kind(0x054c, 0x09cc, "Taiko Drum"))
    }

    @Test
    fun `the Retroid copy of a taiko drum is an external drum`() {
        val copyName = "HORI CO.,LTD. Taiko Controller"
        assertFalse(ControllerDetector.isOwnPad(0x2022, 0x3001, copyName, false, "Retroid Pocket 6", "Moorechip"))
        assertEquals(ControllerKind.TAIKO, kind(0x2022, 0x3001, copyName))
    }

    @Test
    fun `the Retroid's own pad stays the handheld and its ids never mean a drum`() {
        val ownName = "Retroid Pocket Controller"
        assertTrue(ControllerDetector.isOwnPad(0x2022, 0x3001, ownName, false, "Retroid Pocket 6", "Moorechip"))
        assertEquals(ControllerKind.HANDHELD, ControllerArt.handheldKind(1, "Moorechip Retroid Pocket 6"))
        assertEquals(ControllerKind.MODERN, kind(0x2022, 0x3001, ownName))
        assertEquals(ControllerKind.MODERN, kind(0x2022, 0x3001, null))
    }

    @Test
    fun `other HORI pads and generic pads are not drums`() {
        assertEquals(ControllerKind.MODERN, kind(0x0f0d, 0x00c1, "HORIPAD S"))
        assertEquals(ControllerKind.MODERN, kind(0x1234, 0x00f0, "USB Gamepad"))
        assertEquals(ControllerKind.MODERN, kind(0x1234, 0x5678, "Taikonaut Gamepad"))
    }

    @Test
    fun `a built-in pad shows the handheld matching the device's form factor`() {
        assertEquals(ControllerKind.HANDHELD, ControllerArt.handheldKind(1, "AYANEO Pocket FIT"))
        assertEquals(ControllerKind.HANDHELD_PORTRAIT, ControllerArt.handheldKind(1, "Moorechip Retroid Pocket Classic"))
        assertEquals(ControllerKind.HANDHELD_PORTRAIT, ControllerArt.handheldKind(1, "Anbernic RG-Rotate"))
        assertEquals(ControllerKind.DUAL_SCREEN, ControllerArt.handheldKind(1, "AYN AYN Thor"))
        assertEquals(ControllerKind.DUAL_SCREEN, ControllerArt.handheldKind(2, "Moorechip Retroid Pocket Classic"))
        assertEquals(ControllerKind.DUAL_SCREEN, ControllerArt.handheldKind(2, "Unlisted Handheld"))
    }
}
