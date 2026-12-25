package com.nendo.argosy.data.emulator

import android.content.Intent
import com.nendo.argosy.data.emulator.definitions.BundledEmulatorDefinitions
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class CemuRegistryTest {

    private val packages = mapOf(
        "cemu" to "info.cemu.cemu",
        "cemu_watermelonu" to "info.cemu.cemu.watermelonu",
        "cemu_dualscreen" to "info.cemu.cemu"
    )
    private val cemuIds = packages.keys

    @Before
    fun setUp() {
        BundledEmulatorDefinitions.publish()
    }

    @After
    fun tearDown() {
        CustomEmulatorOverlays.clear()
    }

    @Test
    fun `every cemu entry launches EmulationActivity by explicit component`() {
        cemuIds.forEach { id ->
            val def = requireNotNull(EmulatorRegistry.getById(id))
            val config = def.launchConfig as LaunchConfig.Custom

            assertEquals(id, packages[id], def.packageName)
            assertEquals(id, Intent.ACTION_VIEW, def.launchAction)
            assertEquals(id, "info.cemu.cemu.emulation.EmulationActivity", config.activityClass)
        }
    }

    @Test
    fun `every cemu entry keeps the file uri launch defaults`() {
        cemuIds.forEach { id ->
            val def = requireNotNull(EmulatorRegistry.getById(id))
            val config = def.launchConfig

            assertEquals(id, LaunchConfig.FileUri.defaultIntentFlags(def), config.defaultIntentFlags(def))
            assertEquals(id, LaunchConfig.FileUri.defaultMimeType, config.defaultMimeType)
            assertEquals(id, LaunchConfig.FileUri.bindingDefaults(def), config.bindingDefaults(def))
            assertEquals(id, null, config.defaultDataBinding)
        }
    }
}
