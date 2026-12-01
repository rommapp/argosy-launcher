package com.nendo.argosy.data.emulator

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PeanutsBiosInstallerTest {

    private val script = PeanutsBiosInstaller.keysScript("/storage/emulated/0/Download/bios/switch/prod.keys", 10234)
    private val lines = script.lines()

    @Test
    fun `the keys land where Peanuts reads them`() {
        assertTrue(
            lines.contains(
                "cp '/storage/emulated/0/Download/bios/switch/prod.keys' " +
                    "'/data/user/0/dev.nxnative.android.peanuts/files/keys/prod.keys'"
            )
        )
    }

    @Test
    fun `the copy belongs to Peanuts and carries its SELinux label`() {
        assertTrue(lines.any { it.startsWith("chown 10234:10234 ") && it.endsWith("/files/keys/prod.keys'") })
        assertTrue(lines.contains("chmod 600 '/data/user/0/dev.nxnative.android.peanuts/files/keys/prod.keys'"))
        assertTrue(lines.contains("restorecon -R '/data/user/0/dev.nxnative.android.peanuts/files/keys'"))
    }

    @Test
    fun `a failed step stops the script`() {
        assertEquals("set -e", lines.first())
    }

    @Test
    fun `fonts already extracted by Peanuts make the install ready`() {
        assertEquals(
            PeanutsBiosResult.READY,
            PeanutsBiosInstaller.outcomeOf(0, listOf(PeanutsBiosInstaller.FONTS_PRESENT))
        )
    }

    @Test
    fun `keys in place without fonts still need the firmware picked`() {
        assertEquals(PeanutsBiosResult.PICK_FIRMWARE, PeanutsBiosInstaller.outcomeOf(0, emptyList()))
    }

    @Test
    fun `a refused or failed root run is a failure`() {
        assertEquals(PeanutsBiosResult.FAILED, PeanutsBiosInstaller.outcomeOf(1, emptyList()))
        assertEquals(PeanutsBiosResult.FAILED, PeanutsBiosInstaller.outcomeOf(null, emptyList()))
    }
}
