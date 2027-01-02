package com.nendo.argosy.libretro

import com.nendo.argosy.data.emulator.ApkAssetMatcher
import com.nendo.argosy.data.platform.PlatformDefinitions
import com.nendo.argosy.data.remote.github.GitHubAsset

enum class NetplaySupportLevel {
    SUPPORTED,
    UNSUPPORTED
}

/**
 * Where a built-in core is downloaded from. [Buildbot] is libretro's nightly Android build;
 * [GitHubRelease] is a core libretro does not build, taken from its author's latest release,
 * whose zip for the device ABI ends in [assetSuffix] followed by the ABI and `.zip`. A non-null
 * [archiveEntry] is the library's name inside that zip when it differs from the core's file name.
 */
sealed interface CoreSource {
    data object Buildbot : CoreSource

    data class GitHubRelease(
        val owner: String,
        val repo: String,
        val assetSuffix: String,
        val archiveEntry: String? = null
    ) : CoreSource {
        /**
         * The zip for [abi], or the only Android core zip that names it another way.
         */
        fun assetFor(assets: List<GitHubAsset>, abi: String): GitHubAsset? =
            assets.firstOrNull { it.name.endsWith("$assetSuffix$abi.zip") }
                ?: assets.singleOrNull { isAndroidCore(it.name) && ApkAssetMatcher.extractVariantFromAssetName(it.name) == abi }

        private fun isAndroidCore(name: String): Boolean =
            name.endsWith(".zip", ignoreCase = true) && CORE_NAME_PARTS.all { name.contains(it, ignoreCase = true) }

        private companion object {
            val CORE_NAME_PARTS = listOf("libretro", "android")
        }
    }
}

object LibretroCoreRegistry {

    const val GBA_DS_CORE_ID = "gba_ds"

    data class CoreInfo(
        val coreId: String,
        val fileName: String,
        val displayName: String,
        val platforms: Set<String>,
        // 0 means "unknown" -- synthesized CoreInfos for buildbot cores we
        // don't have metadata for; downloadCore skips the size-floor sanity
        // check in that case.
        val estimatedSizeBytes: Long = 0L,
        val requiresBios: List<String> = emptyList(),
        val isDefault: Boolean = false,
        /**
         * Platforms in [platforms] where the core is offered as a choice but never picked by
         * default, even when [isDefault] is set.
         */
        val nonDefaultPlatforms: Set<String> = emptySet(),
        /**
         * The core a default launch uses instead when none of [requiresBios] is in the libretro
         * system folder. An explicit core choice is never swapped.
         */
        val biosFallbackCoreId: String? = null,
        val netplaySupport: NetplaySupportLevel = NetplaySupportLevel.UNSUPPORTED,
        /**
         * How many controllers the core reads with its default settings, up to four.
         */
        val controllers: Int = 2,
        /**
         * How long the core must keep running after a battery write before that write reaches
         * its own save file. Non-zero only for cores that flush from inside retro_run on a
         * timer and never at unload, so pausing or quitting inside the window loses the save.
         */
        val saveFlushWindowMs: Long = 0L,
        val requires64BitProcess: Boolean = false,
        val source: CoreSource = CoreSource.Buildbot
    ) {
        val archiveEntryName: String
            get() = (source as? CoreSource.GitHubRelease)?.archiveEntry ?: fileName
    }

    private val cores: List<CoreInfo> by lazy { coresFor(LibretroBuildbot.processIs64Bit) }

    fun coresFor(is64BitProcess: Boolean): List<CoreInfo> =
        catalog.filter { is64BitProcess || !it.requires64BitProcess }

    private val catalog = listOf(
        // Nintendo 8-bit
        CoreInfo(
            coreId = "fceumm",
            fileName = "fceumm_libretro_android.so",
            displayName = "FCEUmm",
            platforms = setOf("nes", "fds"),
            estimatedSizeBytes = 3_000_000L,
            isDefault = true,
            netplaySupport = NetplaySupportLevel.SUPPORTED
        ),
        CoreInfo(
            coreId = "nestopia",
            fileName = "nestopia_libretro_android.so",
            displayName = "Nestopia",
            platforms = setOf("nes", "fds"),
            estimatedSizeBytes = 5_100_000L,
            netplaySupport = NetplaySupportLevel.SUPPORTED
        ),

        // Nintendo 16-bit
        CoreInfo(
            coreId = "snes9x",
            fileName = "snes9x_libretro_android.so",
            displayName = "Snes9x",
            platforms = setOf("snes"),
            estimatedSizeBytes = 2_500_000L,
            isDefault = true,
            netplaySupport = NetplaySupportLevel.SUPPORTED
        ),
        CoreInfo(
            coreId = "bsnes",
            fileName = "bsnes_libretro_android.so",
            displayName = "bsnes",
            platforms = setOf("snes"),
            estimatedSizeBytes = 4_000_000L
        ),

        // Nintendo Handheld
        // NOTE: mgba/gambatte are netplay-compliant in libretro but GB/GBC/GBA
        // multiplayer requires Link Cable emulation (two emulated machines with
        // a synchronized serial buffer). Our rollback architecture runs a single
        // emulated machine with two controller inputs, so Link-Cable titles
        // won't desync gracefully. Re-enable once we add dual-instance link sync.
        CoreInfo(
            coreId = "mgba",
            fileName = "mgba_libretro_android.so",
            displayName = "mGBA",
            platforms = setOf("gb", "gbc", "gba"),
            estimatedSizeBytes = 3_000_000L,
            requiresBios = listOf("gba_bios.bin"),
            isDefault = true
        ),
        CoreInfo(
            coreId = "gambatte",
            fileName = "gambatte_libretro_android.so",
            displayName = "Gambatte",
            platforms = setOf("gb", "gbc"),
            estimatedSizeBytes = 3_400_000L
        ),
        CoreInfo(
            coreId = "vbam",
            fileName = "vbam_libretro_android.so",
            displayName = "VBA-M",
            platforms = setOf("gb", "gbc", "gba"),
            estimatedSizeBytes = 2_000_000L,
            requiresBios = listOf("gba_bios.bin")
        ),
        CoreInfo(
            coreId = GBA_DS_CORE_ID,
            fileName = "gba_ds_libretro_android.so",
            displayName = "GBA DS",
            platforms = setOf("gb", "gbc", "gba"),
            estimatedSizeBytes = 14_700_000L,
            nonDefaultPlatforms = setOf("gb", "gbc", "gba")
        ),
        CoreInfo(
            coreId = "vba_next",
            fileName = "vba_next_libretro_android.so",
            displayName = "VBA Next",
            platforms = setOf("gba"),
            estimatedSizeBytes = 800_000L
        ),
        CoreInfo(
            coreId = "gpsp",
            fileName = "gpsp_libretro_android.so",
            displayName = "gpSP",
            platforms = setOf("gba"),
            estimatedSizeBytes = 600_000L,
            requiresBios = listOf("gba_bios.bin")
        ),
        CoreInfo(
            coreId = "armgba",
            fileName = "armgba_libretro_android.so",
            displayName = "arqGBA",
            platforms = setOf("gb", "gbc", "gba"),
            estimatedSizeBytes = 1_800_000L,
            source = CoreSource.GitHubRelease(
                owner = "Arqulation",
                repo = "arqGBA",
                assetSuffix = "-android-",
                archiveEntry = "arq_gba_libretro_android.so"
            )
        ),

        // Nintendo 64
        CoreInfo(
            coreId = "mupen64plus_next_gles3",
            fileName = "mupen64plus_next_gles3_libretro_android.so",
            displayName = "Mupen64+ GLES3",
            platforms = setOf("n64"),
            estimatedSizeBytes = 8_000_000L,
            isDefault = true
        ),
        CoreInfo(
            coreId = "mupen64plus_next_gles2",
            fileName = "mupen64plus_next_gles2_libretro_android.so",
            displayName = "Mupen64+ GLES2",
            platforms = setOf("n64"),
            estimatedSizeBytes = 7_000_000L
        ),
        CoreInfo(
            coreId = "parallel_n64",
            fileName = "parallel_n64_libretro_android.so",
            displayName = "ParaLLEl N64",
            platforms = setOf("n64", "n64dd"),
            estimatedSizeBytes = 9_000_000L
        ),

        // Nintendo GameCube/Wii
        CoreInfo(
            coreId = "dolphin",
            fileName = "dolphin_libretro_android.so",
            displayName = "Dolphin",
            platforms = setOf("gc", "ngc", "gamecube", "wii"),
            estimatedSizeBytes = 15_000_000L,
            isDefault = true
        ),

        // Sega 8/16-bit
        CoreInfo(
            coreId = "genesis_plus_gx",
            fileName = "genesis_plus_gx_libretro_android.so",
            displayName = "Genesis Plus GX",
            platforms = setOf("genesis", "megadrive", "sms", "gg", "scd", "segacd", "sg1000", "pico", "nomad"),
            estimatedSizeBytes = 11_000_000L,
            isDefault = true,
            netplaySupport = NetplaySupportLevel.SUPPORTED
        ),
        CoreInfo(
            coreId = "picodrive",
            fileName = "picodrive_libretro_android.so",
            displayName = "PicoDrive",
            platforms = setOf("genesis", "megadrive", "sms", "gg", "scd", "segacd", "32x", "pico", "nomad"),
            estimatedSizeBytes = 1_500_000L,
            netplaySupport = NetplaySupportLevel.SUPPORTED
        ),

        // Sony PlayStation
        CoreInfo(
            coreId = "mednafen_psx_hw",
            fileName = "mednafen_psx_hw_libretro_android.so",
            displayName = "Beetle PSX HW",
            platforms = setOf("psx", "ps1", "playstation"),
            estimatedSizeBytes = 8_000_000L,
            requiresBios = listOf("scph5500.bin", "scph5501.bin", "scph5502.bin"),
            isDefault = true,
            biosFallbackCoreId = "pcsx_rearmed"
        ),
        CoreInfo(
            coreId = "pcsx_rearmed",
            fileName = "pcsx_rearmed_libretro_android.so",
            displayName = "PCSX ReARMed",
            platforms = setOf("psx", "ps1", "playstation"),
            estimatedSizeBytes = 1_600_000L,
            requiresBios = listOf("scph5501.bin")
        ),
        CoreInfo(
            coreId = "swanstation",
            fileName = "swanstation_libretro_android.so",
            displayName = "SwanStation",
            platforms = setOf("psx", "ps1", "playstation"),
            estimatedSizeBytes = 4_000_000L,
            requiresBios = listOf("scph5500.bin", "scph5501.bin", "scph5502.bin", "psxonpsp660.bin", "ps1_rom.bin")
        ),

        CoreInfo(
            coreId = "armsx2",
            fileName = "armsx2_libretro_android.so",
            displayName = "ARMSX2",
            platforms = setOf("ps2"),
            estimatedSizeBytes = 31_000_000L,
            isDefault = true,
            requires64BitProcess = true
        ),

        // Sega Saturn
        CoreInfo(
            coreId = "mednafen_saturn",
            fileName = "mednafen_saturn_libretro_android.so",
            displayName = "Beetle Saturn",
            platforms = setOf("saturn"),
            estimatedSizeBytes = 9_900_000L,
            requiresBios = listOf("sega_101.bin", "mpr-17933.bin"),
            isDefault = true
        ),

        // Sega Dreamcast
        CoreInfo(
            coreId = "flycast",
            fileName = "flycast_libretro_android.so",
            displayName = "Flycast",
            platforms = setOf("dreamcast", "dc", "naomi", "atomiswave"),
            estimatedSizeBytes = 19_400_000L,
            isDefault = true
        ),

        // Atari
        CoreInfo(
            coreId = "stella",
            fileName = "stella_libretro_android.so",
            displayName = "Stella",
            platforms = setOf("atari2600", "2600"),
            estimatedSizeBytes = 6_900_000L,
            isDefault = true,
            netplaySupport = NetplaySupportLevel.SUPPORTED
        ),
        CoreInfo(
            coreId = "virtualjaguar",
            fileName = "virtualjaguar_libretro_android.so",
            displayName = "Virtual Jaguar",
            platforms = setOf("jaguar"),
            estimatedSizeBytes = 2_800_000L,
            isDefault = true
        ),

        // NEC
        CoreInfo(
            coreId = "mednafen_pce",
            fileName = "mednafen_pce_libretro_android.so",
            displayName = "Beetle PCE",
            platforms = setOf("tg16", "pce", "turbografx16", "pcengine", "tgcd", "supergrafx"),
            estimatedSizeBytes = 4_200_000L,
            isDefault = true,
            netplaySupport = NetplaySupportLevel.SUPPORTED,
            controllers = 4
        ),
        CoreInfo(
            coreId = "mednafen_pcfx",
            fileName = "mednafen_pcfx_libretro_android.so",
            displayName = "Beetle PC-FX",
            platforms = setOf("pcfx"),
            estimatedSizeBytes = 1_700_000L,
            requiresBios = listOf("pcfx.rom"),
            isDefault = true
        ),

        // Nintendo DS
        CoreInfo(
            coreId = "melonds",
            fileName = "melonds_libretro_android.so",
            displayName = "melonDS",
            platforms = setOf("nds", "ds", "dsi"),
            estimatedSizeBytes = 2_100_000L,
            requiresBios = listOf("bios7.bin", "bios9.bin", "firmware.bin"),
            isDefault = true,
            saveFlushWindowMs = 2_500L
        ),
        CoreInfo(
            coreId = "melondsds",
            fileName = "melondsds_libretro_android.so",
            displayName = "melonDS DS",
            platforms = setOf("nds", "ds", "dsi"),
            estimatedSizeBytes = 6_100_000L,
            requiresBios = listOf("bios7.bin", "bios9.bin", "firmware.bin")
        ),

        CoreInfo(
            coreId = "azahar",
            fileName = "azahar_libretro.so",
            displayName = "Azahar",
            platforms = setOf("3ds", "n3ds"),
            estimatedSizeBytes = 37_800_000L,
            isDefault = true
        ),

        // Sony PSP
        CoreInfo(
            coreId = "ppsspp",
            fileName = "ppsspp_libretro_android.so",
            displayName = "PPSSPP",
            platforms = setOf("psp"),
            estimatedSizeBytes = 21_000_000L,
            isDefault = true
        ),

        // NOTE: Virtual Boy is single-player by design (stereoscopic handheld).
        // Core is netplay-compliant but no meaningful multiplayer content exists.
        CoreInfo(
            coreId = "mednafen_vb",
            fileName = "mednafen_vb_libretro_android.so",
            displayName = "Beetle VB",
            platforms = setOf("vb", "virtualboy"),
            estimatedSizeBytes = 400_000L,
            isDefault = true
        ),

        // Atari 5200
        CoreInfo(
            coreId = "a5200",
            fileName = "a5200_libretro_android.so",
            displayName = "a5200",
            platforms = setOf("atari5200"),
            estimatedSizeBytes = 260_000L,
            requiresBios = listOf("5200.rom"),
            isDefault = true
        ),

        // Atari 7800
        CoreInfo(
            coreId = "prosystem",
            fileName = "prosystem_libretro_android.so",
            displayName = "ProSystem",
            platforms = setOf("atari7800"),
            estimatedSizeBytes = 180_000L,
            requiresBios = listOf("7800 BIOS (U).rom"),
            isDefault = true
        ),

        // Atari Lynx
        CoreInfo(
            coreId = "handy",
            fileName = "handy_libretro_android.so",
            displayName = "Handy",
            platforms = setOf("lynx"),
            estimatedSizeBytes = 740_000L,
            requiresBios = listOf("lynxboot.img"),
            isDefault = true
        ),
        CoreInfo(
            coreId = "mednafen_lynx",
            fileName = "mednafen_lynx_libretro_android.so",
            displayName = "Beetle Lynx",
            platforms = setOf("lynx"),
            estimatedSizeBytes = 340_000L,
            requiresBios = listOf("lynxboot.img")
        ),

        // NOTE: WonderSwan and NGP multiplayer both rely on handheld link cables.
        // Cores are netplay-compliant but require dual-instance link sync we don't
        // implement; rollback-over-single-instance can't route link data.
        CoreInfo(
            coreId = "mednafen_wswan",
            fileName = "mednafen_wswan_libretro_android.so",
            displayName = "Beetle WS",
            platforms = setOf("wonderswan", "wsc"),
            estimatedSizeBytes = 1_000_000L,
            isDefault = true
        ),

        CoreInfo(
            coreId = "mednafen_ngp",
            fileName = "mednafen_ngp_libretro_android.so",
            displayName = "Beetle NGP",
            platforms = setOf("ngp", "ngpc"),
            estimatedSizeBytes = 520_000L,
            isDefault = true
        ),

        // ColecoVision
        CoreInfo(
            coreId = "bluemsx",
            fileName = "bluemsx_libretro_android.so",
            displayName = "blueMSX",
            platforms = setOf("coleco", "msx", "msx2", "sg1000"),
            estimatedSizeBytes = 2_000_000L,
            isDefault = true
        ),
        CoreInfo(
            coreId = "gearcoleco",
            fileName = "gearcoleco_libretro_android.so",
            displayName = "Gearcoleco",
            platforms = setOf("coleco"),
            estimatedSizeBytes = 960_000L
        ),

        // Intellivision
        CoreInfo(
            coreId = "freeintv",
            fileName = "freeintv_libretro_android.so",
            displayName = "FreeIntv",
            platforms = setOf("intellivision"),
            estimatedSizeBytes = 500_000L,
            requiresBios = listOf("exec.bin", "grom.bin"),
            isDefault = true
        ),

        // 3DO
        CoreInfo(
            coreId = "opera",
            fileName = "opera_libretro_android.so",
            displayName = "Opera",
            platforms = setOf("3do"),
            estimatedSizeBytes = 400_000L,
            requiresBios = listOf("panafz10.bin"),
            isDefault = true
        ),

        CoreInfo(
            coreId = "same_cdi",
            fileName = "same_cdi_libretro_android.so",
            displayName = "SAME CDi",
            platforms = setOf("cdi"),
            estimatedSizeBytes = 11_500_000L,
            requiresBios = listOf("cdimono1.zip"),
            isDefault = true
        ),

        // Arcade / Neo Geo
        CoreInfo(
            coreId = "fbneo",
            fileName = "fbneo_libretro_android.so",
            displayName = "FBNeo",
            platforms = setOf("arcade", "fbneo", "mame", "neogeo", "neogeocd", "cps1", "cps2", "cps3"),
            estimatedSizeBytes = 82_000_000L,
            isDefault = true,
            nonDefaultPlatforms = setOf("mame", "neogeocd"),
            netplaySupport = NetplaySupportLevel.SUPPORTED,
            controllers = 4
        ),
        CoreInfo(
            coreId = "neocd",
            fileName = "neocd_libretro_android.so",
            displayName = "NeoCD",
            platforms = setOf("neogeocd"),
            estimatedSizeBytes = 1_500_000L,
            requiresBios = listOf(
                "neocd_f.rom", "neocd_sf.rom", "front-sp1.bin", "neocd_t.rom", "neocd_st.rom", "top-sp1.bin",
                "neocd_z.rom", "neocd_sz.rom", "neocd.bin", "ng-lo.rom", "000-lo.lo", "uni-bioscd.rom"
            ),
            isDefault = true,
            biosFallbackCoreId = "fbneo"
        ),
        CoreInfo(
            coreId = "mame2003_plus",
            fileName = "mame2003_plus_libretro_android.so",
            displayName = "MAME 2003+",
            platforms = setOf("arcade", "mame"),
            estimatedSizeBytes = 43_000_000L
        ),

        // PC Engine SuperGrafx
        CoreInfo(
            coreId = "mednafen_supergrafx",
            fileName = "mednafen_supergrafx_libretro_android.so",
            displayName = "Beetle SuperGrafx",
            platforms = setOf("supergrafx", "tg16", "tgcd"),
            estimatedSizeBytes = 3_000_000L
        ),

        // NOTE: Vectrex is predominantly single-player; core is netplay-compliant
        // but lacks meaningful 2P content for launch-target testing.
        CoreInfo(
            coreId = "vecx",
            fileName = "vecx_libretro_android.so",
            displayName = "vecx",
            platforms = setOf("vectrex"),
            estimatedSizeBytes = 150_000L,
            isDefault = true
        ),

        // Odyssey 2
        CoreInfo(
            coreId = "o2em",
            fileName = "o2em_libretro_android.so",
            displayName = "O2EM",
            platforms = setOf("odyssey2"),
            estimatedSizeBytes = 310_000L,
            requiresBios = listOf("o2rom.bin"),
            isDefault = true
        ),

        // Commodore 64
        CoreInfo(
            coreId = "vice_x64",
            fileName = "vice_x64_libretro_android.so",
            displayName = "VICE x64",
            platforms = setOf("c64"),
            estimatedSizeBytes = 3_800_000L,
            isDefault = true
        ),

        // Amiga
        CoreInfo(
            coreId = "puae",
            fileName = "puae_libretro_android.so",
            displayName = "PUAE",
            platforms = setOf("amiga", "amigacd32", "cdtv"),
            estimatedSizeBytes = 19_400_000L,
            requiresBios = listOf("kick34005.A500"),
            isDefault = true
        ),

        // DOS
        CoreInfo(
            coreId = "dosbox_pure",
            fileName = "dosbox_pure_libretro_android.so",
            displayName = "DOSBox Pure",
            platforms = setOf("dos", "win3x", "win9x"),
            estimatedSizeBytes = 4_000_000L,
            isDefault = true
        ),

        CoreInfo(
            coreId = "scummvm",
            fileName = "scummvm_libretro_android.so",
            displayName = "ScummVM",
            platforms = setOf("scummvm"),
            estimatedSizeBytes = 100_000_000L,
            isDefault = true
        ),

        // ZX Spectrum
        CoreInfo(
            coreId = "fuse",
            fileName = "fuse_libretro_android.so",
            displayName = "Fuse",
            platforms = setOf("zx"),
            estimatedSizeBytes = 1_400_000L,
            isDefault = true
        ),

        // Amstrad CPC
        CoreInfo(
            coreId = "cap32",
            fileName = "cap32_libretro_android.so",
            displayName = "Caprice32",
            platforms = setOf("amstradcpc"),
            estimatedSizeBytes = 1_600_000L,
            isDefault = true
        ),

        // Channel F
        CoreInfo(
            coreId = "freechaf",
            fileName = "freechaf_libretro_android.so",
            displayName = "FreeChaF",
            platforms = setOf("channelf"),
            estimatedSizeBytes = 70_000L,
            requiresBios = listOf("sl31253.bin", "sl31254.bin"),
            isDefault = true
        ),

        // NOTE: Pokemon Mini is a single-player handheld. Core is netplay-compliant
        // but there is no multiplayer content to run; excluded from launch targets.
        CoreInfo(
            coreId = "pokemini",
            fileName = "pokemini_libretro_android.so",
            displayName = "PokeMini",
            platforms = setOf("pokemini"),
            estimatedSizeBytes = 300_000L,
            requiresBios = listOf("bios.min"),
            isDefault = true
        ),

        // Game & Watch
        CoreInfo(
            coreId = "gw",
            fileName = "gw_libretro_android.so",
            displayName = "GW",
            platforms = setOf("gameandwatch"),
            estimatedSizeBytes = 490_000L,
            isDefault = true
        ),

        // NEC PC-9800
        CoreInfo(
            coreId = "np2kai",
            fileName = "np2kai_libretro_android.so",
            displayName = "Neko Project II Kai",
            platforms = setOf("pc9800", "pc98", "nec-pc-9801"),
            estimatedSizeBytes = 2_000_000L,
            isDefault = true
        ),

        // PICO-8 (fantasy console)
        CoreInfo(
            coreId = "retro8",
            fileName = "retro8_libretro_android.so",
            displayName = "Retro-8",
            platforms = setOf("pico8"),
            estimatedSizeBytes = 680_000L,
            isDefault = true
        ),
    )

    fun getCoreById(coreId: String): CoreInfo? = cores.find { it.coreId == coreId }

    /** Human-readable name for a core id, falling back to the raw id when the core is unknown. */
    fun displayNameFor(coreId: String): String = getCoreById(coreId)?.displayName ?: coreId

    /**
     * Cores that cannot rebuild their GPU state after Android takes the EGL context away, so the
     * session is torn down and reloaded on resume rather than resumed. Membership means an
     * observed resume crash, not merely a hardware renderer; the teardown costs the session, so
     * a core belongs here only once it is known to need it. mednafen_psx_hw renders in software
     * on Android despite the name. The other four were removed on the maintainer's call and their
     * resume paths have not been re-verified on device since.
     */
    private val hardwareRenderedCores = setOf("dolphin", "flycast")

    fun isHardwareRendered(coreId: String?): Boolean = coreId in hardwareRenderedCores

    /**
     * Cores that can take the process down when asked to serialize instead of returning an error.
     * Kept separate from [hardwareRenderedCores] even while the two hold the same ids: they answer
     * different questions, and folding them together is what disabled save states on every
     * hardware-rendered core. Cores that abort only for particular content are caught by the
     * runtime probe instead, not listed here.
     */
    private val unsafeSerializeCores = setOf("dolphin", "flycast", "armsx2")

    /**
     * Platforms whose only built-in core cannot produce a state at all. `cdi` is here because
     * SAME CDi declares `savestate = "false"` upstream, not because of an observed crash.
     */
    val PLATFORMS_WITHOUT_STATE_SUPPORT = setOf("psp", "cdi", "3ds")

    fun serializeMayCrash(coreId: String?): Boolean = coreId in unsafeSerializeCores

    /**
     * Whether this core may be asked for a state at all, before any per-content probe. The
     * experimental preference lifts the crash-prone core block; it does not lift a platform
     * block, which is absolute.
     */
    fun coreStatesAllowed(coreId: String?, hwCoreSaveStatesEnabled: Boolean): Boolean {
        val core = coreId?.let { getCoreById(it) }
        if (core != null && core.platforms.all { it in PLATFORMS_WITHOUT_STATE_SUPPORT }) return false
        return hwCoreSaveStatesEnabled || !serializeMayCrash(coreId)
    }

    fun getCoreByFileName(fileName: String): CoreInfo? = cores.find { it.fileName == fileName }

    fun getCoresForPlatform(platformSlug: String): List<CoreInfo> {
        val canonical = PlatformDefinitions.getCanonicalSlug(platformSlug)
        return cores.filter { canonical in it.platforms }
    }

    fun getDefaultCoreForPlatform(platformSlug: String): CoreInfo? {
        val canonical = PlatformDefinitions.getCanonicalSlug(platformSlug)
        val candidates = getCoresForPlatform(platformSlug).filterNot { canonical in it.nonDefaultPlatforms }
        return candidates.find { it.isDefault } ?: candidates.firstOrNull()
    }

    fun getCoresForPlatforms(platformSlugs: Set<String>): List<CoreInfo> =
        cores.filter { core -> core.platforms.any { it in platformSlugs } }
            .distinctBy { it.coreId }

    fun getAllCores(): List<CoreInfo> = cores

    fun getSupportedPlatforms(): Set<String> = cores.flatMap { it.platforms }.toSet()

    fun isPlatformSupported(platformSlug: String): Boolean {
        val canonical = PlatformDefinitions.getCanonicalSlug(platformSlug)
        return cores.any { canonical in it.platforms }
    }
}
