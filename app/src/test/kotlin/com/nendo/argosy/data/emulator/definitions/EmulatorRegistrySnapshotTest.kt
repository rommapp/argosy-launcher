package com.nendo.argosy.data.emulator.definitions

import com.nendo.argosy.data.emulator.BiosPathRegistry
import com.nendo.argosy.data.emulator.CustomEmulatorOverlays
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.SavePathRegistry
import com.nendo.argosy.data.emulator.StatePathRegistry
import com.nendo.argosy.data.sync.platform.SigilSaveHandler
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.io.File

class EmulatorRegistrySnapshotTest {

    @Before
    fun setUp() {
        BundledEmulatorDefinitions.publish()
    }

    @After
    fun tearDown() {
        CustomEmulatorOverlays.clear()
    }

    private fun goldenFile(): File =
        listOf(File("src/test/resources"), File("app/src/test/resources"))
            .first { it.isDirectory }
            .resolve(GOLDEN)

    private fun snapshot(): String = buildString {
        val defs = EmulatorRegistry.getAll().sortedBy { it.id }
        for (def in defs) {
            val id = def.id
            appendLine("def $id = $def")
            appendLine("  save $id = ${SavePathRegistry.getConfigIncludingUnsupported(id)}")
            for (platform in def.supportedPlatforms.sorted()) {
                appendLine("  save $id@$platform = ${SavePathRegistry.getConfigForPlatformIncludingUnsupported(id, platform)}")
                appendLine("  layout $id@$platform = ${SigilSaveHandler.layoutFor(id, platform)}")
                appendLine("  layout ${id}_$platform@$platform = ${SigilSaveHandler.layoutFor("${id}_$platform", platform)}")
            }
            appendLine("  state $id = ${StatePathRegistry.getConfigIncludingUnsupported(id)}")
            appendLine("  bios $id = ${BiosPathRegistry.getEmulatorBiosPaths(id)}")
            appendLine("  configId $id = ${SavePathRegistry.canonicalConfigId(id, def.packageName)}")
        }
        val packages = (defs.map { it.packageName } + SavePathRegistry.builtinSavePackages()).toSortedSet()
        for (pkg in packages) {
            appendLine("package $pkg = ${SavePathRegistry.resolveConfigIdForPackage(pkg)}")
        }
        for (prefix in BASELINE_PREFIXES.toSortedSet()) {
            appendLine("prefix $prefix = ${SavePathRegistry.resolveConfigIdForPackage("$prefix.probe")}")
        }
        for ((platform, order) in EmulatorRegistry.getRecommendedEmulators().toSortedMap()) {
            appendLine("recommend $platform = $order")
        }
        for (family in EmulatorRegistry.getEmulatorFamilies().sortedBy { it.baseId }) {
            appendLine("family ${family.baseId} = $family")
        }
        for ((id, bios) in BiosPathRegistry.getAllBiosConfigs().toSortedMap()) {
            appendLine("biosConfig $id = $bios")
        }
    }

    @Test
    fun `every registry answer matches the recorded baseline`() {
        val actual = snapshot()
        val golden = goldenFile()
        if (System.getenv(RECORD) == "1") golden.writeText(actual)
        assertEquals(golden.takeIf { it.isFile }?.readText(), actual)
    }

    private companion object {
        const val GOLDEN = "emulator-registry-golden.txt"
        const val RECORD = "ARGOSY_RECORD_GOLDEN"
        val BASELINE_PREFIXES = setOf(
            "dev.eden", "dev.legacy.eden", "org.eden", "dev.lemon",
            "xyz.aethersx2", "com.armsx2", "come.nanodata.armsx2"
        )
    }
}
