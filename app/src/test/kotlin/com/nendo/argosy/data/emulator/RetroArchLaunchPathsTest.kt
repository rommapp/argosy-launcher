package com.nendo.argosy.data.emulator

import org.junit.Assert.assertEquals
import org.junit.Test

class RetroArchLaunchPathsTest {

    private val cores = "/data/data/com.retroarch.aarch64/cores"

    @Test
    fun `Azahar is launched by the file name RetroArch downloads it under`() {
        assertEquals("$cores/azahar_libretro.so", RetroArchLaunchPaths.coreFile("com.retroarch.aarch64", "azahar"))
    }

    @Test
    fun `every other core keeps the android file name`() {
        listOf("citra", "mgba", "gba_ds", "desmume2015").forEach { core ->
            assertEquals("$cores/${core}_libretro_android.so", RetroArchLaunchPaths.coreFile("com.retroarch.aarch64", core))
        }
    }
}
