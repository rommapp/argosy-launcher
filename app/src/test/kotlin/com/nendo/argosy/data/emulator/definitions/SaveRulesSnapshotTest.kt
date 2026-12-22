package com.nendo.argosy.data.emulator.definitions

import android.os.Environment
import com.nendo.argosy.data.emulator.CustomEmulatorOverlays
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.SavePathConfig
import com.nendo.argosy.data.emulator.SavePathRegistry
import com.nendo.argosy.data.emulator.StatePathRegistry
import com.nendo.argosy.data.emulator.savepath.ConfigSaveRules
import com.nendo.argosy.data.platform.PlatformDefinitions
import com.nendo.argosy.data.sync.platform.DefaultSaveHandler
import com.nendo.argosy.data.sync.platform.DreamcastSaveHandler
import com.nendo.argosy.data.sync.platform.GciSaveHandler
import com.nendo.argosy.data.sync.platform.PlatformSaveHandler
import com.nendo.argosy.data.sync.platform.PlatformSaveHandlerRegistry
import com.nendo.argosy.data.sync.platform.SigilSaveHandler
import com.nendo.argosy.data.sync.platform.SwitchSaveHandler
import com.nendo.argosy.data.sync.platform.UnitSaveHandler
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.io.File

/**
 * Records where every emulator keeps its saves and states on every platform slug, which handler
 * reads them, and the layout Sigil is given, so a change to any save rule shows up as a diff.
 */
class SaveRulesSnapshotTest {

    private val switchHandler = mockk<SwitchSaveHandler>(relaxed = true)
    private val gciHandler = mockk<GciSaveHandler>(relaxed = true)
    private val dreamcastStandalone = mockk<PlatformSaveHandler>(relaxed = true)
    private val dreamcastHandler = mockk<DreamcastSaveHandler>(relaxed = true) {
        every { standalone } returns dreamcastStandalone
    }
    private val defaultHandler = mockk<DefaultSaveHandler>(relaxed = true)
    private val unitHandler = mockk<UnitSaveHandler>(relaxed = true)
    private val sigilHandler = mockk<SigilSaveHandler>(relaxed = true) {
        every { routes(any(), any()) } returns false
    }
    private val handlers = PlatformSaveHandlerRegistry(
        context = mockk(relaxed = true),
        fal = mockk(relaxed = true),
        saveArchiver = mockk(relaxed = true),
        switchSaveHandler = switchHandler,
        gciSaveHandler = gciHandler,
        retroArchSaveHandler = mockk(relaxed = true),
        dreamcastSaveHandler = dreamcastHandler,
        defaultSaveHandler = defaultHandler,
        unitSaveHandler = unitHandler,
        sigilSaveHandler = sigilHandler,
        emulatorSaveConfigRepository = mockk(relaxed = true)
    )

    @Before
    fun setUp() {
        mockkStatic(Environment::class)
        every { Environment.getExternalStorageDirectory() } returns File("/ext")
        BundledEmulatorDefinitions.publish()
    }

    @After
    fun tearDown() {
        CustomEmulatorOverlays.clear()
        unmockkStatic(Environment::class)
    }

    private fun handlerName(handler: PlatformSaveHandler): String = when {
        handler === switchHandler -> "switch"
        handler === gciHandler -> "gci"
        handler === dreamcastStandalone -> "dreamcast standalone"
        handler === dreamcastHandler -> "dreamcast"
        handler === defaultHandler -> "default"
        handler === unitHandler -> "unit"
        else -> handler.javaClass.simpleName
    }

    private fun savePaths(config: SavePathConfig, slug: String, emulatorPackage: String?): String {
        val byPlatform = SavePathRegistry.resolvePath(config, slug, FILES_DIR, STORAGE_ROOTS)
        val byPackage = SavePathRegistry.resolvePathWithPackage(config, emulatorPackage, FILES_DIR, STORAGE_ROOTS)
        return if (byPackage == byPlatform) "$byPlatform" else "$byPlatform with package $byPackage"
    }

    private fun StringBuilder.emulatorRules(id: String, emulatorPackage: String?, slugs: List<String>) {
        for (slug in slugs) {
            val config = SavePathRegistry.getConfigForPlatformIncludingUnsupported(id, slug)
            if (config != null) appendLine("paths $id@$slug = ${savePaths(config, slug, emulatorPackage)}")
            appendLine("handler $id@$slug = ${handlerName(handlers.getHandler(config, slug, id))}")
            SigilSaveHandler.layoutFor(id, slug)?.let { appendLine("layout $id@$slug = $it") }
            StatePathRegistry.getConfigIncludingUnsupported(id)?.let { states ->
                val paths = StatePathRegistry.resolvePath(states, slug, emulatorPackage, id)
                appendLine("states $id@$slug = $paths ${states.slotPattern} max=${states.maxSlots}")
            }
        }
        val configId = SavePathRegistry.canonicalConfigId(id, emulatorPackage)
        for (key in listOf(configId, "${configId}_wii")) {
            ConfigSaveRules.ruleFor(key)?.let { rule ->
                appendLine("configFile $key = ${rule.location} ${rule.relativePaths("pkg.probe")}")
            }
        }
        appendLine("folderHandler $id = ${handlers.getFolderHandlerForEmulator(id)?.javaClass?.simpleName}")
    }

    private fun StringBuilder.coreRules() {
        val patterns = EmulatorRegistry.getRetroArchCorePatterns().toSortedMap()
        val cores = patterns.values.flatten().toSortedSet()
        for (core in cores) {
            appendLine(
                "core $core = dir ${EmulatorRegistry.getRetroArchSaveDirName(core)}, " +
                    "syncs ${EmulatorRegistry.retroArchCoreSyncsSaves(core)}, " +
                    "layoutName ${SigilSaveHandler.libretroLayoutName(core)}"
            )
        }
        for (platform in PlatformDefinitions.getAll().map { it.slug }.sorted()) {
            for (core in cores) {
                val builtin = SigilSaveHandler.libretroLayoutFor(platform, core, retroArch = false)
                val retroArch = SigilSaveHandler.libretroLayoutFor(platform, core, retroArch = true)
                if (builtin != null || retroArch != null) {
                    appendLine("coreLayout $platform/$core = builtin $builtin, retroarch $retroArch")
                }
            }
        }
    }

    private fun snapshot(): String = buildString {
        for ((key, config) in SavePathRegistry.getAllConfigs().toSortedMap()) appendLine("config $key = $config")
        for (def in EmulatorRegistry.getAll().sortedBy { it.id }) {
            val slugs = def.supportedPlatforms.flatMap(PlatformDefinitions::getSlugsForCanonical).distinct().sorted()
            emulatorRules(def.id, def.packageName, slugs)
        }
        coreRules()
        for (platform in PlatformDefinitions.getAll().map { it.slug }.sorted()) {
            appendLine("template $platform = ${EmulatorTemplateGenerator.defaultSaveSpec(platform)}")
        }
    }

    @Test
    fun `every save rule matches the recorded baseline`() {
        val actual = snapshot()
        val golden = listOf(File("src/test/resources"), File("app/src/test/resources"))
            .first { it.isDirectory }
            .resolve(GOLDEN)
        if (System.getenv(RECORD) == "1") golden.writeText(actual)
        assertEquals(golden.takeIf { it.isFile }?.readText(), actual)
    }

    private companion object {
        const val GOLDEN = "save-rules-golden.txt"
        const val RECORD = "ARGOSY_RECORD_GOLDEN"
        const val FILES_DIR = "/files"
        val STORAGE_ROOTS = listOf("/ext", "/sd")
    }
}
