package com.nendo.argosy.data.emulator

import com.nendo.argosy.libretro.LibretroCoreRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalBiosCatalogTest {

    private val catalog = LocalBiosCatalog(LibretroCoreRegistry.coresFor(is64BitProcess = true))

    private fun verdict(
        platform: String,
        name: String,
        md5: String?,
        placement: LocalBiosPlacement = LocalBiosPlacement.PLATFORM_BIOS_FOLDER
    ) = catalog.verdict(platform, name, placement) { md5 }

    @Test
    fun `a psx bios with its upstream hash is verified`() {
        assertEquals(LocalBiosVerdict.Verified("scph5501.bin"), verdict("psx", "scph5501.bin", SCPH5501))
    }

    @Test
    fun `a psx bios under its name with another hash is the wrong version`() {
        assertEquals(LocalBiosVerdict.WrongVersion("scph5501.bin", OTHER), verdict("psx", "scph5501.bin", OTHER))
    }

    @Test
    fun `an upper case name is matched and spelled the way the core reads it`() {
        assertEquals(LocalBiosVerdict.Verified("scph5501.bin"), verdict("ps1", "SCPH5501.BIN", SCPH5501))
    }

    @Test
    fun `a renamed dump in a bios folder is placed under the name its content is known by`() {
        assertEquals(LocalBiosVerdict.Verified("scph5502.bin"), verdict("psx", "PSX PAL.bin", SCPH5502))
        assertEquals(
            LocalBiosVerdict.Verified("scph5500.bin"),
            verdict("psx", "scph5501.bin", SCPH5500)
        )
    }

    @Test
    fun `a loose file needs both a known name and a known hash`() {
        var hashed = false
        val unnamed = catalog.verdict("psx", "Crash Bandicoot.bin", LocalBiosPlacement.LOOSE_IN_PLATFORM_FOLDER) {
            hashed = true
            SCPH5501
        }

        assertEquals(LocalBiosVerdict.NoMatch, unnamed)
        assertFalse(hashed)
        assertEquals(
            LocalBiosVerdict.Verified("scph5501.bin"),
            verdict("psx", "scph5501.bin", SCPH5501, LocalBiosPlacement.LOOSE_IN_PLATFORM_FOLDER)
        )
        assertEquals(
            LocalBiosVerdict.WrongVersion("scph5501.bin", OTHER),
            verdict("psx", "scph5501.bin", OTHER, LocalBiosPlacement.LOOSE_IN_PLATFORM_FOLDER)
        )
    }

    @Test
    fun `a name with no listed hash counts only from a bios folder`() {
        assertEquals(LocalBiosVerdict.Unverified("cdimono1.zip"), verdict("cdi", "cdimono1.zip", OTHER))
        assertEquals(
            LocalBiosVerdict.NoMatch,
            verdict("cdi", "cdimono1.zip", OTHER, LocalBiosPlacement.LOOSE_IN_PLATFORM_FOLDER)
        )
    }

    @Test
    fun `a zip romset is judged by name even when a hash is listed for it`() {
        assertTrue(BiosPathRegistry.knownMd5sFor("neogeo.zip").isNotEmpty())
        assertEquals(LocalBiosVerdict.Unverified("neogeo.zip"), verdict("neogeo", "neogeo.zip", OTHER))
    }

    @Test
    fun `a per-console nds firmware dump is never called the wrong version`() {
        assertEquals(LocalBiosVerdict.Unverified("firmware.bin"), verdict("nds", "firmware.bin", OTHER))
    }

    @Test
    fun `the ps2 platform bios folder takes a dump under any name`() {
        assertEquals(
            LocalBiosVerdict.Unverified("SCPH-70012_BIOS_V12_USA_200.BIN"),
            verdict("ps2", "SCPH-70012_BIOS_V12_USA_200.BIN", OTHER)
        )
        assertEquals(
            LocalBiosVerdict.NoMatch,
            verdict("ps2", "SCPH-70012_BIOS_V12_USA_200.BIN", OTHER, LocalBiosPlacement.LOOSE_IN_PLATFORM_FOLDER)
        )
        assertEquals(emptySet<String>(), catalog.candidatePlatforms("SCPH-70012_BIOS_V12_USA_200.BIN") { OTHER })
    }

    @Test
    fun `a platform without a built-in core has no firmware to match`() {
        assertEquals(LocalBiosVerdict.NoMatch, verdict("switch", "prod.keys", OTHER))
    }

    @Test
    fun `a file in the library bios folder finds its platform by name before reading its content`() {
        var hashed = false
        val byName = catalog.candidatePlatforms("scph5501.bin") {
            hashed = true
            null
        }

        assertEquals(setOf("psx"), byName)
        assertFalse(hashed)
        assertTrue("gba" in catalog.candidatePlatforms("my gba bios.rom") { GBA_BIOS })
        assertEquals(emptySet<String>(), catalog.candidatePlatforms("readme.txt") { OTHER })
    }

    @Test
    fun `a server hash counts as upstream only when listed for that name`() {
        assertTrue(BiosPathRegistry.isUpstreamMd5("scph5501.bin", SCPH5501.uppercase()))
        assertFalse(BiosPathRegistry.isUpstreamMd5("scph5501.bin", SCPH5502))
        assertFalse(BiosPathRegistry.isUpstreamMd5("scph5501.bin", null))
        assertTrue(BiosPathRegistry.isUpstreamMd5("bios_CD_U.bin", "854b9150240a198070150e4566ae1290"))
    }

    @Test
    fun `matched files land where each built-in core looks for them`() {
        fun path(platform: String, name: String, md5: String?) =
            BiosPathRegistry.exactSystemFileName(name, platform) { md5 }

        assertEquals("scph5501.bin", path("psx", "scph5501.bin", SCPH5501))
        assertEquals("dc/dc_boot.bin", path("dreamcast", "dc_boot.bin", DC_BOOT))
        assertEquals("same_cdi/bios/cdimono1.zip", path("cdi", "cdimono1.zip", null))
        assertEquals("pcsx2/bios/SCPH-70012.bin", path("ps2", "SCPH-70012.bin", null))
    }

    @Test
    fun `a dreamcast boot rom is checked against its listed hash`() {
        assertEquals(LocalBiosVerdict.Verified("dc_boot.bin"), verdict("dc", "dc_boot.bin", DC_BOOT))
        assertEquals(LocalBiosVerdict.WrongVersion("dc_boot.bin", OTHER), verdict("dreamcast", "dc_boot.bin", OTHER))
    }

    private companion object {
        const val SCPH5500 = "8dd7d5296a650fac7319bce665a6a53c"
        const val SCPH5501 = "490f666e1afb15b7362b406ed1cea246"
        const val SCPH5502 = "32736f17079d0b2b7024407c39bd3050"
        const val GBA_BIOS = "a860e8c0b6d573d191e4ec7db1b1e4f6"
        const val DC_BOOT = "e10c53c2f8b90bab96ead2d368858623"
        const val OTHER = "0123456789abcdef0123456789abcdef"
    }
}
