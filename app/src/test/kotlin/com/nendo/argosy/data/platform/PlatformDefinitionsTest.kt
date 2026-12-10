package com.nendo.argosy.data.platform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlatformDefinitionsTest {

    @Test
    fun `aliased platforms keep their own short names instead of the parent's`() {
        assertEquals("Win 3.x", PlatformDefinitions.getAliasDisplayName("win3x")?.second)
        assertEquals("Win 9x", PlatformDefinitions.getAliasDisplayName("win9x")?.second)
        assertEquals("Famicom", PlatformDefinitions.getAliasDisplayName("famicom")?.second)
        assertEquals("SFC", PlatformDefinitions.getAliasDisplayName("sfam")?.second)
        assertEquals("snes", PlatformDefinitions.getCanonicalSlug("sfam"))
    }

    @Test
    fun `Windows 3x and 9x are DOSBox platforms of their own, not Windows`() {
        assertEquals("win3x", PlatformDefinitions.getCanonicalSlug("win3x"))
        assertEquals("win9x", PlatformDefinitions.getCanonicalSlug("win9x"))
        assertEquals("win9x", PlatformDefinitions.getCanonicalSlug("windows9x"))
        assertEquals("windows", PlatformDefinitions.getCanonicalSlug("win"))
        assertEquals(listOf("win9x"), PlatformDefinitions.getPlatformsForExtension("jsdos").map { it.slug })
    }

    @Test
    fun `every extension Azahar recognizes belongs to the 3DS`() {
        listOf("3ds", "cci", "cxi", "app", "3dsx", "cia", "zcci", "zcxi", "z3dsx", "zcia", "bcci", "bcxi", "bcia")
            .forEach { ext ->
                assertEquals(ext, listOf("3ds", "n3ds"), PlatformDefinitions.getPlatformsForExtension(ext).map { it.slug })
            }
    }

    @Test
    fun `resolveImportSlug remaps RomM pico folder to pico8 by name`() {
        assertEquals("pico8", PlatformDefinitions.resolveImportSlug("pico", "PICO-8"))
        assertEquals("pico8", PlatformDefinitions.resolveImportSlug("pico", "Pico-8"))
        assertEquals("pico8", PlatformDefinitions.resolveImportSlug("pico", "pico 8"))
        assertEquals("pico8", PlatformDefinitions.resolveImportSlug("PICO", "PICO-8"))
    }

    @Test
    fun `resolveImportSlug leaves Sega Pico alone`() {
        assertEquals("pico", PlatformDefinitions.resolveImportSlug("pico", "Pico"))
        assertEquals("pico", PlatformDefinitions.resolveImportSlug("pico", "Sega Pico"))
        assertEquals("pico", PlatformDefinitions.resolveImportSlug("pico", null))
    }

    @Test
    fun `resolveImportSlug only touches the ambiguous pico slug`() {
        assertEquals("pico-8", PlatformDefinitions.resolveImportSlug("pico-8", "PICO-8"))
        assertEquals("psx", PlatformDefinitions.resolveImportSlug("psx", "PlayStation"))
        assertEquals("snes", PlatformDefinitions.resolveImportSlug("snes", "Super Nintendo"))
    }

    @Test
    fun `pico8 resolves to its own emulators, sega pico stays distinct`() {
        assertEquals("pico8", PlatformDefinitions.getCanonicalSlug(PlatformDefinitions.resolveImportSlug("pico", "PICO-8")))
        assertEquals("pico8", PlatformDefinitions.getCanonicalSlug("pico-8"))
        assertEquals("pico8", PlatformDefinitions.getCanonicalSlug("pico8"))
        assertEquals("pico", PlatformDefinitions.getCanonicalSlug("pico"))
    }

    @Test
    fun `RomM's switch-2 platform is the Switch 2, not a Switch sub-platform`() {
        assertEquals("switch2", PlatformDefinitions.getCanonicalSlug("switch-2"))
        assertEquals("switch2", PlatformDefinitions.getCanonicalSlug("switch_2"))
        assertEquals("switch", PlatformDefinitions.getCanonicalSlug("switch"))
    }

    @Test
    fun `suffixed slug resolves to the longest known parent containing separators`() {
        assertEquals("neogeocd", PlatformDefinitions.getCanonicalSlug("neo-geo-cd-hacks"))
        assertEquals("wsc", PlatformDefinitions.getCanonicalSlug("wonderswan-color-hacks"))
        assertEquals("NGCD Hacks" to "NGCD Hacks", PlatformDefinitions.deriveDisplayName("neo-geo-cd-hacks"))
        assertEquals("WSC Hacks" to "WSC Hacks", PlatformDefinitions.deriveDisplayName("wonderswan-color-hacks"))
    }

    @Test
    fun `suffixed slug with a single-token parent keeps resolving to that parent`() {
        assertEquals("snes", PlatformDefinitions.getCanonicalSlug("snes-hacks"))
        assertEquals("3ds", PlatformDefinitions.getCanonicalSlug("3ds-staging"))
        assertEquals("SNES Hacks" to "SNES Hacks", PlatformDefinitions.deriveDisplayName("snes-hacks"))
        assertEquals("3DS Staging" to "3DS Staging", PlatformDefinitions.deriveDisplayName("3ds-staging"))
    }

    @Test
    fun `unsuffixed known slug is its own platform`() {
        assertEquals("wsc", PlatformDefinitions.getCanonicalSlug("wonderswan-color"))
        assertEquals("neogeocd", PlatformDefinitions.getCanonicalSlug("neo-geo-cd"))
        assertNull(PlatformDefinitions.deriveDisplayName("wonderswan-color"))
        assertNull(PlatformDefinitions.deriveDisplayName("snes"))
    }

    @Test
    fun `suffixed slug with an unknown parent is left unresolved`() {
        assertEquals("notaplatform-hacks", PlatformDefinitions.getCanonicalSlug("notaplatform-hacks"))
        assertNull(PlatformDefinitions.deriveDisplayName("notaplatform-hacks"))
    }

    @Test
    fun `a known RomM slug keeps its own name whatever its folder is called`() {
        assertNull(PlatformDefinitions.importDisplayNames("psvita", "PS Vita", "psvita"))
        assertNull(PlatformDefinitions.importDisplayNames("snes", "snes hacks", "snes"))
    }

    @Test
    fun `an unknown RomM slug still takes its name from a suffixed folder`() {
        assertEquals(
            "SNES Hacks" to "SNES Hacks",
            PlatformDefinitions.importDisplayNames("notaplatform", "snes-hacks", "notaplatform")
        )
    }

    @Test
    fun `a suffixed sub-platform follows its parent's rom rules`() {
        val neoGeoCd = requireNotNull(PlatformDefinitions.getBySlug("neogeocd"))
        assertEquals(neoGeoCd, PlatformDefinitions.definitionFor("neo-geo-cd-hacks"))
        assertEquals(PlatformDefinitions.getBySlug("snes"), PlatformDefinitions.definitionFor("snes-hacks"))
        assertEquals(neoGeoCd, PlatformDefinitions.definitionFor("neogeocd"))
        assertNull(PlatformDefinitions.getBySlug("neo-geo-cd-hacks"))
        assertNull(PlatformDefinitions.definitionFor("notaplatform"))
    }

    @Test
    fun `a sub-platform is named from its effective slug`() {
        assertEquals(
            "SNES Hacks" to "SNES Hacks",
            PlatformDefinitions.importDisplayNames("snes", "snes-hacks", "snes-hacks")
        )
    }
}
