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
        val cores = (patterns.values.flatten() + CORE_PROBES).toSortedSet()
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

    private fun StringBuilder.layoutRules() {
        appendLine("legacyLayout lime3ds@3ds = ${SigilSaveHandler.layoutFor("lime3ds", "3ds")}")
        for (layout in LAYOUT_PROBES) {
            val anchors = ANCHOR_PROBES.filter { SigilSaveHandler.rootFor("/r/$it/x", layout) != null }
            val above = ANCHOR_PROBES.filter { probe ->
                SigilSaveHandler.rootAbove("/r", layout) { it == "/r/${probe.substringBefore('/')}" } != null
            }
            appendLine("anchors $layout = $anchors, above $above, coreFolder ${SigilSaveHandler.libretroUserDir(layout)}")
        }
        for (owner in PACKAGE_PROBES) {
            val held = ANCHOR_PROBES.filter { SigilSaveHandler.isProtectedSavePath("/ext/Android/data/$owner/files/$it") }
            appendLine("protected $owner = $held")
        }
    }

    private fun snapshot(): String = buildString {
        for ((key, config) in SavePathRegistry.getAllConfigs().toSortedMap()) appendLine("config $key = $config")
        for ((key, config) in StatePathRegistry.getAllConfigs().toSortedMap()) appendLine("stateConfig $key = $config")
        layoutRules()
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
        val LAYOUT_PROBES = listOf(
            "aps3e", "armsx1", "armsx3", "azahar", "cemu", "citra", "citron", "dolphin", "dolphin_standalone",
            "duckstation", "eden", "flycast", "flycast_standalone", "kenjinx", "lemon", "libretro", "lime3ds",
            "mgba_standalone", "pcsx2", "pcsx2_standalone", "peanuts", "ppsspp", "ppsspp_standalone", "ryujinx",
            "skyline", "strato", "sudachi", "vita3k", "yuzu"
        )
        val ANCHOR_PROBES = listOf(
            "GC", "Wii", "PSP", "bis", "dev_hdd0", "memcards", "mlc01", "nand", "psxlab/cards", "saves", "sdmc",
            "switch", "ux0"
        )
        val PACKAGE_PROBES = listOf("dev.nxnative.android.peanuts", "dev.bananative.android", "org.example.other")
        val CORE_PROBES = listOf(
            "ardens", "armgba", "armsx2", "azahar", "bsnes2014_accuracy", "cannonball", "cap32", "citra", "citra2018",
            "desmume2015", "dolphin", "dosbox_core", "dosbox_pure", "dosbox_svn", "fbalpha2012", "fbalpha2012_cps1",
            "fbalpha2012_cps2", "fbalpha2012_cps3", "fbalpha2012_neogeo", "fbneo", "flycast", "gambatte", "gba_ds",
            "genesis_plus_gx", "gpsp", "kronos", "mame2003_plus", "mame2010", "mamearcade", "mednafen_lynx",
            "mednafen_ngp", "mednafen_pce", "mednafen_pce_fast", "mednafen_pcfx", "mednafen_psx", "mednafen_psx_hw",
            "mednafen_saturn", "mednafen_supergrafx", "mednafen_wswan", "melondsds", "mesen2", "mgba",
            "mupen64plus_next", "mupen64plus_next_gles2", "mupen64plus_next_gles3", "np2kai", "parallel_n64",
            "pcsx2", "pcsx_rearmed", "play", "ppsspp", "sameboy", "snes9x2010", "stella2014", "supermodel",
            "swanstation", "tgbdual", "vba_next", "vbam", "vice_x64", "vice_x64sc", "vice_xvic", "virtualjaguar",
            "xenia_edge", "yabasanshiro", "yabause", "ymir"
        )
    }
}
