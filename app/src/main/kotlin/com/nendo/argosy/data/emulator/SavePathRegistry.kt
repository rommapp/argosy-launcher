package com.nendo.argosy.data.emulator

import android.os.Environment
import com.nendo.argosy.data.platform.PlatformDefinitions
import com.nendo.argosy.util.AppPaths
import com.nendo.argosy.util.Logger
import com.nendo.argosy.util.RootShell

data class SavePathConfig(
    val emulatorId: String,
    val defaultPaths: List<String>,
    val saveExtensions: List<String>,
    val usesCore: Boolean = false,
    val usesFolderBasedSaves: Boolean = false,
    val usesGameIdSubfolder: Boolean = false,
    val usesSharedMemoryCard: Boolean = false,
    val usesPackageTemplate: Boolean = false,
    val usesInternalStorage: Boolean = false,
    val usesGciFormat: Boolean = false,
    val savesBesideRom: Boolean = false,
    val retroArchCoreSubpath: String? = null,
    private val supported: Boolean = true,
    val requiresRoot: Boolean = false
) {
    val isUsable: Boolean
        get() = supported && (!requiresRoot || RootShell.isAvailable)
}

private const val BUILTIN_EMULATOR_ID = EmulatorRegistry.BUILTIN_ID

/**
 * Placeholder for the built-in core's live save base directory. Resolved by
 * [com.nendo.argosy.data.emulator.LibretroSavePathResolver], which owns the user's overrides;
 * a caller that has no resolved base gets the packaged default under `{filesDir}`.
 */
const val BUILTIN_SAVES_TOKEN = "{builtinSaves}"
internal val UNRESOLVED_TOKEN = Regex("""\{[A-Za-z]+\}""")

object SavePathRegistry {

    private val configs = mapOf(
        "retroarch" to SavePathConfig(
            emulatorId = "retroarch",
            defaultPaths = listOf(
                "{extStorage}/RetroArch/saves/{core}",
                "{extStorage}/Android/data/com.retroarch/files/saves/{core}",
                "/data/data/com.retroarch/saves/{core}"
            ),
            saveExtensions = listOf("srm", "sav"),
            usesCore = true
        ),
        "retroarch_64" to SavePathConfig(
            emulatorId = "retroarch_64",
            defaultPaths = listOf(
                "{extStorage}/RetroArch/saves/{core}",
                "{extStorage}/Android/data/com.retroarch.aarch64/files/saves/{core}",
                "/data/data/com.retroarch.aarch64/saves/{core}"
            ),
            saveExtensions = listOf("srm", "sav"),
            usesCore = true
        ),
        "retroarch_32" to SavePathConfig(
            emulatorId = "retroarch_32",
            defaultPaths = listOf(
                "{extStorage}/RetroArch/saves/{core}",
                "{extStorage}/Android/data/com.retroarch.ra32/files/saves/{core}",
                "/data/data/com.retroarch.ra32/saves/{core}"
            ),
            saveExtensions = listOf("srm", "sav"),
            usesCore = true
        ),

        "mupen64plus_fz" to SavePathConfig(
            emulatorId = "mupen64plus_fz",
            defaultPaths = listOf(
                "{extStorage}/Android/data/org.mupen64plusae.v3.fzurita/files/GameData"
            ),
            saveExtensions = listOf("sra", "eep", "fla", "mpk"),
            usesGameIdSubfolder = true
        ),
        "mupen64plus_fz_pro" to SavePathConfig(
            emulatorId = "mupen64plus_fz_pro",
            defaultPaths = listOf(
                "{extStorage}/Android/data/org.mupen64plusae.v3.fzurita.pro/files/GameData"
            ),
            saveExtensions = listOf("sra", "eep", "fla", "mpk"),
            usesGameIdSubfolder = true
        ),
        EmulatorRegistry.JOEY64_ID to SavePathConfig(
            emulatorId = EmulatorRegistry.JOEY64_ID,
            defaultPaths = listOf("{anyStorage}/Joey64/saves"),
            saveExtensions = listOf("srm")
        ),
        "m64pro_fzx_plus" to SavePathConfig(
            emulatorId = "m64pro_fzx_plus",
            defaultPaths = listOf(
                "{extStorage}/Android/data/com.m64.fx.plus.emulate/files/GameData"
            ),
            saveExtensions = listOf("sra", "eep", "fla", "mpk"),
            usesGameIdSubfolder = true
        ),

        // GameCube - GCI folder mode (per-game saves)
        "dolphin" to SavePathConfig(
            emulatorId = "dolphin",
            defaultPaths = listOf(
                "{extStorage}/Android/data/org.dolphinemu.dolphinemu/files/GC",
                "{extStorage}/Android/data/org.dolphinemu.handheld/files/GC",
                "{extStorage}/Android/data/com.joeyos.dolphinemu/files/GC",
                "{extStorage}/dolphin-emu/GC"
            ),
            saveExtensions = listOf("gci"),
            usesGciFormat = true,
            supported = true
        ),
        "dolphin_mmjr" to SavePathConfig(
            emulatorId = "dolphin_mmjr",
            defaultPaths = listOf(
                "{extStorage}/Android/data/org.dolphinemu.mmjr/files/GC",
                "{extStorage}/mmjr/GC",
                "{extStorage}/mmjr2-vbi/GC"
            ),
            saveExtensions = listOf("gci"),
            usesGciFormat = true,
            supported = true
        ),
        "retroarch_ngc" to SavePathConfig(
            emulatorId = "retroarch_ngc",
            defaultPaths = listOf(
                "{extStorage}/RetroArch/saves/dolphin-emu/User/GC",
                "{extStorage}/Android/data/com.retroarch/files/saves/dolphin-emu/User/GC"
            ),
            saveExtensions = listOf("gci"),
            usesGciFormat = true,
        ),
        "retroarch_64_ngc" to SavePathConfig(
            emulatorId = "retroarch_64_ngc",
            defaultPaths = listOf(
                "{extStorage}/RetroArch/saves/dolphin-emu/User/GC",
                "{extStorage}/Android/data/com.retroarch.aarch64/files/saves/dolphin-emu/User/GC"
            ),
            saveExtensions = listOf("gci"),
            usesGciFormat = true,
        ),
        "retroarch_wii" to SavePathConfig(
            emulatorId = "retroarch_wii",
            defaultPaths = listOf(
                "{extStorage}/RetroArch/saves/dolphin-emu/User/Wii/title/00010000",
                "{extStorage}/Android/data/com.retroarch/files/saves/dolphin-emu/User/Wii/title/00010000",
                "{extStorage}/RetroArch/saves/User/Wii/title/00010000",
                "{extStorage}/Android/data/com.retroarch/files/saves/User/Wii/title/00010000"
            ),
            saveExtensions = listOf("*"),
            usesFolderBasedSaves = true,
            retroArchCoreSubpath = "User/Wii/title/00010000"
        ),
        "retroarch_64_wii" to SavePathConfig(
            emulatorId = "retroarch_64_wii",
            defaultPaths = listOf(
                "{extStorage}/RetroArch/saves/dolphin-emu/User/Wii/title/00010000",
                "{extStorage}/Android/data/com.retroarch.aarch64/files/saves/dolphin-emu/User/Wii/title/00010000",
                "{extStorage}/RetroArch/saves/User/Wii/title/00010000",
                "{extStorage}/Android/data/com.retroarch.aarch64/files/saves/User/Wii/title/00010000"
            ),
            saveExtensions = listOf("*"),
            usesFolderBasedSaves = true,
            retroArchCoreSubpath = "User/Wii/title/00010000"
        ),
        "retroarch_32_ngc" to SavePathConfig(
            emulatorId = "retroarch_32_ngc",
            defaultPaths = listOf(
                "{extStorage}/RetroArch/saves/dolphin-emu/User/GC",
                "{extStorage}/Android/data/com.retroarch.ra32/files/saves/dolphin-emu/User/GC"
            ),
            saveExtensions = listOf("gci"),
            usesGciFormat = true,
        ),

        "retroarch_psp" to SavePathConfig(
            emulatorId = "retroarch_psp",
            defaultPaths = listOf(
                "{extStorage}/RetroArch/saves/PPSSPP/PSP/SAVEDATA",
                "{extStorage}/Android/data/com.retroarch/files/saves/PPSSPP/PSP/SAVEDATA"
            ),
            saveExtensions = listOf("*"),
            usesFolderBasedSaves = true,
        ),
        "retroarch_64_psp" to SavePathConfig(
            emulatorId = "retroarch_64_psp",
            defaultPaths = listOf(
                "{extStorage}/RetroArch/saves/PPSSPP/PSP/SAVEDATA",
                "{extStorage}/Android/data/com.retroarch.aarch64/files/saves/PPSSPP/PSP/SAVEDATA"
            ),
            saveExtensions = listOf("*"),
            usesFolderBasedSaves = true,
        ),
        "retroarch_32_psp" to SavePathConfig(
            emulatorId = "retroarch_32_psp",
            defaultPaths = listOf(
                "{extStorage}/RetroArch/saves/PPSSPP/PSP/SAVEDATA",
                "{extStorage}/Android/data/com.retroarch.ra32/files/saves/PPSSPP/PSP/SAVEDATA"
            ),
            saveExtensions = listOf("*"),
            usesFolderBasedSaves = true,
        ),

        "retroarch_3ds" to SavePathConfig(
            emulatorId = "retroarch_3ds",
            defaultPaths = listOf(
                "{extStorage}/RetroArch/saves/Citra/sdmc/Nintendo 3DS",
                "{extStorage}/Android/data/com.retroarch/files/saves/Citra/sdmc/Nintendo 3DS"
            ),
            saveExtensions = listOf("*"),
            usesFolderBasedSaves = true,
        ),
        "retroarch_64_3ds" to SavePathConfig(
            emulatorId = "retroarch_64_3ds",
            defaultPaths = listOf(
                "{extStorage}/RetroArch/saves/Citra/sdmc/Nintendo 3DS",
                "{extStorage}/Android/data/com.retroarch.aarch64/files/saves/Citra/sdmc/Nintendo 3DS"
            ),
            saveExtensions = listOf("*"),
            usesFolderBasedSaves = true,
        ),
        "retroarch_32_3ds" to SavePathConfig(
            emulatorId = "retroarch_32_3ds",
            defaultPaths = listOf(
                "{extStorage}/RetroArch/saves/Citra/sdmc/Nintendo 3DS",
                "{extStorage}/Android/data/com.retroarch.ra32/files/saves/Citra/sdmc/Nintendo 3DS"
            ),
            saveExtensions = listOf("*"),
            usesFolderBasedSaves = true,
        ),

        // Wii - NAND folder-based saves (game ID as hex)
        "dolphin_wii" to SavePathConfig(
            emulatorId = "dolphin_wii",
            defaultPaths = listOf(
                "{extStorage}/Android/data/org.dolphinemu.dolphinemu/files/Wii/title/00010000",
                "{extStorage}/Android/data/org.dolphinemu.handheld/files/Wii/title/00010000",
                "{extStorage}/Android/data/com.joeyos.dolphinemu/files/Wii/title/00010000",
                "{extStorage}/dolphin-emu/Wii/title/00010000"
            ),
            saveExtensions = listOf("*"),
            usesFolderBasedSaves = true,
            supported = true
        ),
        "dolphin_mmjr_wii" to SavePathConfig(
            emulatorId = "dolphin_mmjr_wii",
            defaultPaths = listOf(
                "{extStorage}/Android/data/org.dolphinemu.mmjr/files/Wii/title/00010000",
                "{extStorage}/mmjr/Wii/title/00010000",
                "{extStorage}/mmjr2-vbi/Wii/title/00010000"
            ),
            saveExtensions = listOf("*"),
            usesFolderBasedSaves = true,
            supported = true
        ),

        // 3DS - folder-based saves
        "citra" to SavePathConfig(
            emulatorId = "citra",
            defaultPaths = listOf(
                "{extStorage}/Android/data/org.citra.citra_emu/files/sdmc/Nintendo 3DS"
            ),
            saveExtensions = listOf("*"),
            usesFolderBasedSaves = true
        ),
        "citra_mmj" to SavePathConfig(
            emulatorId = "citra_mmj",
            defaultPaths = listOf(
                "{extStorage}/citra-emu/sdmc/Nintendo 3DS",
                "{extStorage}/Android/data/org.citra.emu/files/citra-emu/sdmc/Nintendo 3DS"
            ),
            saveExtensions = listOf("*"),
            usesFolderBasedSaves = true
        ),
        "lime3ds" to SavePathConfig(
            emulatorId = "lime3ds",
            defaultPaths = listOf(
                "{extStorage}/Android/data/io.github.lime3ds.android/files/sdmc/Nintendo 3DS"
            ),
            saveExtensions = listOf("*"),
            usesFolderBasedSaves = true
        ),
        "azahar" to SavePathConfig(
            emulatorId = "azahar",
            defaultPaths = listOf(
                "{anyStorage}/Azahar/sdmc/Nintendo 3DS",
                "{extStorage}/Android/data/org.azahar_emu.azahar/files/sdmc/Nintendo 3DS",
                "{extStorage}/Android/data/io.github.lime3ds.android/files/sdmc/Nintendo 3DS",
                "{extStorage}/Android/data/io.github.azahar_emu.azahar/files/sdmc/Nintendo 3DS",
                "{extStorage}/Android/data/io.github.rfandango.azahar/files/sdmc/Nintendo 3DS"
            ),
            saveExtensions = listOf("*"),
            usesFolderBasedSaves = true
        ),
        "borked3ds" to SavePathConfig(
            emulatorId = "borked3ds",
            defaultPaths = listOf(
                "{extStorage}/Android/data/io.github.borked3ds.android/files/sdmc/Nintendo 3DS"
            ),
            saveExtensions = listOf("*"),
            usesFolderBasedSaves = true
        ),

        // Switch - folder-based saves (using {package} for dynamic path resolution)
        "yuzu" to SavePathConfig(
            emulatorId = "yuzu",
            defaultPaths = listOf(
                "{extStorage}/Android/data/{package}/files/nand/user/save"
            ),
            saveExtensions = listOf("*"),
            usesFolderBasedSaves = true,
            usesPackageTemplate = true
        ),
        "ryujinx" to SavePathConfig(
            emulatorId = "ryujinx",
            defaultPaths = listOf(
                "{extStorage}/Android/data/{package}/files/bis/user/save"
            ),
            saveExtensions = listOf("*"),
            usesFolderBasedSaves = true,
            usesPackageTemplate = true
        ),
        "citron" to SavePathConfig(
            emulatorId = "citron",
            defaultPaths = listOf(
                "{extStorage}/Android/data/{package}/files/nand/user/save"
            ),
            saveExtensions = listOf("*"),
            usesFolderBasedSaves = true,
            usesPackageTemplate = true
        ),
        "strato" to SavePathConfig(
            emulatorId = "strato",
            defaultPaths = listOf(
                "{extStorage}/Android/data/{package}/files/switch/nand/user/save"
            ),
            saveExtensions = listOf("*"),
            usesFolderBasedSaves = true,
            usesPackageTemplate = true
        ),
        "eden" to SavePathConfig(
            emulatorId = "eden",
            defaultPaths = listOf(
                "{extStorage}/Android/data/{package}/files/nand/user/save"
            ),
            saveExtensions = listOf("*"),
            usesFolderBasedSaves = true,
            usesPackageTemplate = true
        ),
        "eden_nx2" to SavePathConfig(
            emulatorId = "eden_nx2",
            defaultPaths = listOf(
                "{extStorage}/Android/data/{package}/files/nand/user/save"
            ),
            saveExtensions = listOf("*"),
            usesFolderBasedSaves = true,
            usesPackageTemplate = true,
            supported = false
        ),
        "eden_duo" to SavePathConfig(
            emulatorId = "eden_duo",
            defaultPaths = listOf(
                "{extStorage}/Android/data/{package}/files/nand/user/save"
            ),
            saveExtensions = listOf("*"),
            usesFolderBasedSaves = true,
            usesPackageTemplate = true
        ),
        "peanuts" to SavePathConfig(
            emulatorId = "peanuts",
            defaultPaths = listOf(
                "{extStorage}/Android/data/{package}/files/saves"
            ),
            saveExtensions = listOf("*"),
            usesFolderBasedSaves = true,
            usesPackageTemplate = true
        ),
        BananaNative.EMULATOR_ID to SavePathConfig(
            emulatorId = BananaNative.EMULATOR_ID,
            defaultPaths = listOf(
                "{extStorage}/Android/data/{package}/files/saves"
            ),
            saveExtensions = listOf("*"),
            usesFolderBasedSaves = true,
            usesPackageTemplate = true
        ),
        "lemon" to SavePathConfig(
            emulatorId = "lemon",
            defaultPaths = listOf(
                "{extStorage}/Android/data/{package}/files/nand/user/save"
            ),
            saveExtensions = listOf("*"),
            usesFolderBasedSaves = true,
            usesPackageTemplate = true
        ),
        "skyline" to SavePathConfig(
            emulatorId = "skyline",
            defaultPaths = listOf(
                "{extStorage}/Android/data/{package}/files/switch/nand/user/save"
            ),
            saveExtensions = listOf("*"),
            usesFolderBasedSaves = true,
            usesPackageTemplate = true
        ),
        "sudachi" to SavePathConfig(
            emulatorId = "sudachi",
            defaultPaths = listOf(
                "{extStorage}/Android/data/{package}/files/nand/user/save"
            ),
            saveExtensions = listOf("*"),
            usesFolderBasedSaves = true,
            usesPackageTemplate = true
        ),
        "kenjinx" to SavePathConfig(
            emulatorId = "kenjinx",
            defaultPaths = listOf(
                "{extStorage}/Android/data/{package}/files/bis/user/save"
            ),
            saveExtensions = listOf("*"),
            usesFolderBasedSaves = true,
            usesPackageTemplate = true
        ),

        "drastic" to SavePathConfig(
            emulatorId = "drastic",
            defaultPaths = listOf(
                "{extStorage}/DraStic/backup",
                "{extStorage}/Android/data/com.dsemu.drastic/files/backup"
            ),
            saveExtensions = listOf("dsv", "sav")
        ),
        "seedlessds" to SavePathConfig(
            emulatorId = "seedlessds",
            defaultPaths = emptyList(),
            saveExtensions = listOf("dsv", "sav"),
            savesBesideRom = true
        ),
        "pokedaisy" to SavePathConfig(
            emulatorId = "pokedaisy",
            defaultPaths = listOf(
                "{extStorage}/Android/data/com.pokedaisy.app/files/saves"
            ),
            saveExtensions = listOf("sav", "srm")
        ),
        "pokedaisy_nds" to SavePathConfig(
            emulatorId = "pokedaisy",
            defaultPaths = listOf(
                "{extStorage}/Android/data/com.pokedaisy.app/files/saves"
            ),
            saveExtensions = listOf("sav", "srm"),
            savesBesideRom = true
        ),
        "pokedaisy_3ds" to SavePathConfig(
            emulatorId = "pokedaisy",
            defaultPaths = listOf(
                "{extStorage}/Android/data/com.pokedaisy.app/files/n3ds/sdmc/Nintendo 3DS"
            ),
            saveExtensions = listOf("*"),
            usesFolderBasedSaves = true
        ),
        "melonds" to SavePathConfig(
            emulatorId = "melonds",
            defaultPaths = listOf(
                "{extStorage}/Android/data/me.magnum.melonds/files/saves",
                "{extStorage}/melonDS/saves"
            ),
            saveExtensions = listOf("sav")
        ),
        "melondualds" to SavePathConfig(
            emulatorId = "melondualds",
            defaultPaths = listOf(
                "{extStorage}/Android/data/me.magnum.melondualds/files/saves",
                "{extStorage}/melonDS/saves"
            ),
            saveExtensions = listOf("sav")
        ),

        "pizza_boy_gba" to SavePathConfig(
            emulatorId = "pizza_boy_gba",
            defaultPaths = listOf(
                "{extStorage}/PizzaBoyGBA/saves",
                "{extStorage}/Android/data/it.dbtecno.pizzaboygba/files/saves"
            ),
            saveExtensions = listOf("sav")
        ),
        "pizza_boy_ds" to SavePathConfig(
            emulatorId = "pizza_boy_ds",
            defaultPaths = listOf(
                "{extStorage}/Android/data/com.pizzaemulators.pbds/files/save"
            ),
            saveExtensions = listOf("sav")
        ),
        "pizza_boy_gb" to SavePathConfig(
            emulatorId = "pizza_boy_gb",
            defaultPaths = listOf(
                "{extStorage}/PizzaBoy/saves",
                "{extStorage}/Android/data/it.dbtecno.pizzaboy/files/saves"
            ),
            saveExtensions = listOf("sav")
        ),
        "pizza_boy_gba_pro" to SavePathConfig(
            emulatorId = "pizza_boy_gba_pro",
            defaultPaths = listOf(
                "{extStorage}/PizzaBoyGBA/saves",
                "{extStorage}/Android/data/it.dbtecno.pizzaboygbapro/files/saves"
            ),
            saveExtensions = listOf("sav")
        ),
        "pizza_boy_gb_pro" to SavePathConfig(
            emulatorId = "pizza_boy_gb_pro",
            defaultPaths = listOf(
                "{extStorage}/PizzaBoy/saves",
                "{extStorage}/Android/data/it.dbtecno.pizzaboypro/files/saves"
            ),
            saveExtensions = listOf("sav")
        ),

        "duckstation" to SavePathConfig(
            emulatorId = "duckstation",
            defaultPaths = listOf(
                "{extStorage}/Android/data/com.github.stenzek.duckstation/files/memcards",
                "{extStorage}/duckstation/memcards"
            ),
            saveExtensions = listOf("mcd"),
            requiresRoot = true
        ),
        "armsx1" to SavePathConfig(
            emulatorId = "armsx1",
            defaultPaths = listOf(
                "{extStorage}/Android/data/com.nanodata.armsx/files/psxlab/cards"
            ),
            saveExtensions = listOf("mcd")
        ),

        // PS2 - folder memory card mode (per-game directories)
        "nethersx2" to SavePathConfig(
            emulatorId = "nethersx2",
            defaultPaths = listOf(
                "{extStorage}/Android/data/{package}/files/memcards"
            ),
            saveExtensions = listOf("*"),
            usesFolderBasedSaves = true,
            usesPackageTemplate = true,
            supported = true
        ),
        "aethersx2" to SavePathConfig(
            emulatorId = "aethersx2",
            defaultPaths = listOf(
                "{extStorage}/Android/data/xyz.aethersx2.android/files/memcards"
            ),
            saveExtensions = listOf("*"),
            usesFolderBasedSaves = true,
            supported = true
        ),
        "psx2" to SavePathConfig(
            emulatorId = "psx2",
            defaultPaths = listOf(
                "{extStorage}/Android/data/com.izzy2lost.psx2/files/memcards"
            ),
            saveExtensions = listOf("ps2"),
            usesSharedMemoryCard = true,
            supported = false
        ),
        "pcsx2" to SavePathConfig(
            emulatorId = "pcsx2",
            defaultPaths = listOf(
                "{extStorage}/Android/data/net.pcsx2.emulator/files/memcards"
            ),
            saveExtensions = listOf("*"),
            usesFolderBasedSaves = true,
            supported = true
        ),
        "armsx2_refresh" to SavePathConfig(
            emulatorId = "armsx2_refresh",
            defaultPaths = listOf(
                "{extStorage}/Android/data/com.armsx2/files/memcards"
            ),
            saveExtensions = listOf("*"),
            usesFolderBasedSaves = true,
            supported = true
        ),
        "armsx2" to SavePathConfig(
            emulatorId = "armsx2",
            defaultPaths = listOf(
                "{extStorage}/Android/data/come.nanodata.armsx2/files/memcards"
            ),
            saveExtensions = listOf("*"),
            usesFolderBasedSaves = true,
            supported = true
        ),

        "ppsspp" to SavePathConfig(
            emulatorId = "ppsspp",
            defaultPaths = listOf(
                "{anyStorage}/PSP/SAVEDATA",
                "{extStorage}/Android/data/org.ppsspp.ppsspp/files/PSP/SAVEDATA"
            ),
            saveExtensions = listOf("*"),
            usesFolderBasedSaves = true
        ),
        "ppsspp_gold" to SavePathConfig(
            emulatorId = "ppsspp_gold",
            defaultPaths = listOf(
                "{anyStorage}/PSP/SAVEDATA",
                "{extStorage}/Android/data/org.ppsspp.ppssppgold/files/PSP/SAVEDATA"
            ),
            saveExtensions = listOf("*"),
            usesFolderBasedSaves = true
        ),

        // PS Vita - folder-based saves
        "vita3k" to SavePathConfig(
            emulatorId = "vita3k",
            defaultPaths = listOf(
                "{extStorage}/Android/data/org.vita3k.emulator/files/VITA/ux0/user/00/savedata"
            ),
            saveExtensions = listOf("*"),
            usesFolderBasedSaves = true
        ),
        "vita3k-zx" to SavePathConfig(
            emulatorId = "vita3k-zx",
            defaultPaths = listOf(
                "{extStorage}/Android/data/org.vita3k.emulator.ikhoeyZX/files/VITA/ux0/user/00/savedata"
            ),
            saveExtensions = listOf("*"),
            usesFolderBasedSaves = true
        ),
        "vita3k-plus" to SavePathConfig(
            emulatorId = "vita3k-plus",
            defaultPaths = listOf(
                "{extStorage}/Android/data/org.vita3kplus.emulator/files/VITA/ux0/user/00/savedata"
            ),
            saveExtensions = listOf("*"),
            usesFolderBasedSaves = true
        ),

        /**
         * PS3 - folder-based saves, one directory per artifact under a single hardcoded user.
         * aPS3e pins the user to `00000001`; desktop RPCS3 can hold several, so a desktop layout
         * added later must discover that level rather than inherit this constant.
         */
        "aps3e" to SavePathConfig(
            emulatorId = "aps3e",
            defaultPaths = listOf(
                "{extStorage}/Android/data/aenu.aps3e/files/aps3e/config/dev_hdd0/home/00000001/savedata"
            ),
            saveExtensions = listOf("*"),
            usesFolderBasedSaves = true
        ),
        "armsx3" to SavePathConfig(
            emulatorId = "armsx3",
            defaultPaths = listOf(
                "{extStorage}/Android/data/com.armsx3/files/config/dev_hdd0/home/00000001/savedata"
            ),
            saveExtensions = listOf("*"),
            usesFolderBasedSaves = true
        ),
        "armsx3_play" to SavePathConfig(
            emulatorId = "armsx3_play",
            defaultPaths = listOf(
                "{extStorage}/Android/data/com.armsx3.play/files/config/dev_hdd0/home/00000001/savedata"
            ),
            saveExtensions = listOf("*"),
            usesFolderBasedSaves = true
        ),

        /**
         * Xbox 360 - content is keyed by profile before title, so the base stops at `content` and
         * the XUID level below it is discovered per install.
         */
        "xendroid" to SavePathConfig(
            emulatorId = "xendroid",
            defaultPaths = listOf(
                "{extStorage}/Android/data/xendroid.compose/files/compose/content"
            ),
            saveExtensions = listOf("*"),
            usesFolderBasedSaves = true
        ),
        "xendroid-plus" to SavePathConfig(
            emulatorId = "xendroid-plus",
            defaultPaths = listOf(
                "{extStorage}/Android/data/xendroid.compose.fork/files/compose/content"
            ),
            saveExtensions = listOf("*"),
            usesFolderBasedSaves = true
        ),
        "ax360e" to SavePathConfig(
            emulatorId = "ax360e",
            defaultPaths = listOf(
                "{extStorage}/Android/data/aenu.ax360e/files/ax360e/content"
            ),
            saveExtensions = listOf("*"),
            usesFolderBasedSaves = true,
            supported = false
        ),
        "ax360e_free" to SavePathConfig(
            emulatorId = "ax360e_free",
            defaultPaths = listOf(
                "{extStorage}/Android/data/aenu.ax360e.free/files/ax360e/content"
            ),
            saveExtensions = listOf("*"),
            usesFolderBasedSaves = true,
            supported = false
        ),

        "hakux" to SavePathConfig(
            emulatorId = "hakux",
            defaultPaths = listOf(
                "/data/data/com.rfandango.haku_x/files/native/hdd/Partition1/UDATA"
            ),
            saveExtensions = listOf("*"),
            usesFolderBasedSaves = true,
            requiresRoot = true
        ),

        // Wii U - folder-based saves by title ID
        "cemu" to SavePathConfig(
            emulatorId = "cemu",
            defaultPaths = listOf(
                "{extStorage}/Android/data/info.cemu.cemu/files/mlc01/usr/save/00050000"
            ),
            saveExtensions = listOf("*"),
            usesFolderBasedSaves = true
        ),
        "cemu_dualscreen" to SavePathConfig(
            emulatorId = "cemu_dualscreen",
            defaultPaths = listOf(
                "{extStorage}/Android/data/info.cemu.cemu/files/mlc01/usr/save/00050000"
            ),
            saveExtensions = listOf("*"),
            usesFolderBasedSaves = true
        ),

        "redream" to SavePathConfig(
            emulatorId = "redream",
            defaultPaths = listOf(
                "{extStorage}/Android/data/io.recompiled.redream/files"
            ),
            saveExtensions = listOf("bin"),
            usesSharedMemoryCard = true,
            supported = false
        ),
        "flycast" to SavePathConfig(
            emulatorId = "flycast",
            defaultPaths = listOf(
                "{extStorage}/Android/data/com.flycast.emulator/files/data",
                "{extStorage}/Flycast/data"
            ),
            saveExtensions = listOf("bin"),
            usesSharedMemoryCard = true
        ),

        // Saturn - not yet supported
        "saturn_emu" to SavePathConfig(
            emulatorId = "saturn_emu",
            defaultPaths = listOf(
                "{extStorage}/Android/data/com.explusalpha.SaturnEmu/files"
            ),
            saveExtensions = listOf("srm", "sav"),
            supported = false
        ),
        "yabasanshiro" to SavePathConfig(
            emulatorId = "yabasanshiro",
            defaultPaths = listOf(
                "{extStorage}/Android/data/org.devmiyax.yabasanshioro2/files/yabause/memory",
                "{extStorage}/yabause/memory"
            ),
            saveExtensions = listOf("ram"),
            usesSharedMemoryCard = true,
            supported = false
        ),
        "yabasanshiro_pro" to SavePathConfig(
            emulatorId = "yabasanshiro_pro",
            defaultPaths = listOf(
                "{extStorage}/Android/data/org.devmiyax.yabasanshioro2.pro/files/yabause/memory",
                "{extStorage}/yabause/memory"
            ),
            saveExtensions = listOf("ram"),
            usesSharedMemoryCard = true,
            supported = false
        ),

        // Genesis/Mega Drive - simple file-based, supported
        "md_emu" to SavePathConfig(
            emulatorId = "md_emu",
            defaultPaths = listOf(
                "{extStorage}/Android/data/com.explusalpha.MdEmu/files"
            ),
            saveExtensions = listOf("srm", "sav")
        ),

        // Arcade - not yet supported
        "mame4droid" to SavePathConfig(
            emulatorId = "mame4droid",
            defaultPaths = listOf(
                "{extStorage}/Android/data/com.seleuco.mame4droid/files/nvram"
            ),
            saveExtensions = listOf("nv"),
            supported = false
        ),

        // PC - not yet supported
        "scummvm" to SavePathConfig(
            emulatorId = "scummvm",
            defaultPaths = listOf(
                "{extStorage}/Android/data/org.scummvm.scummvm/files/saves"
            ),
            saveExtensions = listOf("*"),
            supported = false
        ),
        "linkboy" to SavePathConfig(
            emulatorId = "linkboy",
            defaultPaths = listOf(
                "{extStorage}/Android/data/com.pixelrespawn.linkboy/files/saves"
            ),
            saveExtensions = listOf("sav"),
            supported = false
        ),
        "phobos" to SavePathConfig(
            emulatorId = "phobos",
            defaultPaths = listOf(
                "/data/data/com.phobos.emulator/files/saves"
            ),
            saveExtensions = listOf("ram", "srm", "eeprom", "card", "sav", "fla", "flash", "rtc", "pak"),
            usesFolderBasedSaves = true,
            requiresRoot = true,
            supported = false
        ),
        "pico8_android" to SavePathConfig(
            emulatorId = "pico8_android",
            defaultPaths = listOf(
                "{extStorage}/Documents/pico8/data/cdata"
            ),
            saveExtensions = listOf("p8d.txt"),
            supported = false
        ),
        "picpic" to SavePathConfig(
            emulatorId = "picpic",
            defaultPaths = listOf(
                "/data/data/com.sa_moo_rai.picpic/files/saves"
            ),
            saveExtensions = listOf("p8d.txt"),
            usesFolderBasedSaves = true,
            requiresRoot = true,
            supported = false
        ),
        "dosbox_turbo" to SavePathConfig(
            emulatorId = "dosbox_turbo",
            defaultPaths = listOf(
                "{extStorage}/Android/data/com.fishstix.dosbox/files"
            ),
            saveExtensions = listOf("*"),
            supported = false
        ),
        "magic_dosbox" to SavePathConfig(
            emulatorId = "magic_dosbox",
            defaultPaths = listOf(
                "{extStorage}/Android/data/bruenor.magicbox/files"
            ),
            saveExtensions = listOf("*"),
            supported = false
        ),

        BUILTIN_EMULATOR_ID to SavePathConfig(
            emulatorId = BUILTIN_EMULATOR_ID,
            defaultPaths = listOf(BUILTIN_SAVES_TOKEN),
            saveExtensions = listOf("srm"),
            usesInternalStorage = true
        ),

        "${BUILTIN_EMULATOR_ID}_psp" to SavePathConfig(
            emulatorId = BUILTIN_EMULATOR_ID,
            defaultPaths = listOf("$BUILTIN_SAVES_TOKEN/PSP/SAVEDATA"),
            saveExtensions = listOf("*"),
            usesFolderBasedSaves = true,
            usesInternalStorage = true,
            supported = true
        ),

        /**
         * Azahar puts its user directory at `<save dir>/Azahar/` when the core's save-path option
         * is left at its default, so the sdmc tree hangs off that rather than off the saves root.
         */
        "${BUILTIN_EMULATOR_ID}_3ds" to SavePathConfig(
            emulatorId = BUILTIN_EMULATOR_ID,
            defaultPaths = listOf("$BUILTIN_SAVES_TOKEN/Azahar/sdmc/Nintendo 3DS"),
            saveExtensions = listOf("*"),
            usesFolderBasedSaves = true,
            usesInternalStorage = true,
            supported = true
        ),

        "${BUILTIN_EMULATOR_ID}_gc" to SavePathConfig(
            emulatorId = BUILTIN_EMULATOR_ID,
            defaultPaths = listOf("$BUILTIN_SAVES_TOKEN/User/GC"),
            saveExtensions = listOf("gci"),
            usesGciFormat = true,
            usesInternalStorage = true,
            supported = true
        ),

        "${BUILTIN_EMULATOR_ID}_wii" to SavePathConfig(
            emulatorId = BUILTIN_EMULATOR_ID,
            defaultPaths = listOf("$BUILTIN_SAVES_TOKEN/User/Wii/title/00010000"),
            saveExtensions = listOf("*"),
            usesFolderBasedSaves = true,
            usesInternalStorage = true,
            supported = true
        ),

        /**
         * The two built-in DS cores disagree on the extension: melonds writes a .sav cartridge
         * battery save, melondsds writes .srm and its own migration guide tells users to rename
         * .sav to .srm. Both are listed because either core can own the same game.
         */
        "${BUILTIN_EMULATOR_ID}_nds" to SavePathConfig(
            emulatorId = BUILTIN_EMULATOR_ID,
            defaultPaths = listOf(BUILTIN_SAVES_TOKEN),
            saveExtensions = listOf("sav", "srm"),
            usesInternalStorage = true,
            supported = true
        ),

        /**
         * Flycast never implements RETRO_MEMORY_SAVE_RAM, so a Dreamcast save is a VMU image and
         * never a `.srm`. With per-content VMUs on, the core writes port A1 as
         * `<product number>.A1.bin` into the libretro save directory; the shared card under the
         * system directory holds every game at once and is deliberately not a sync target.
         */
        "${BUILTIN_EMULATOR_ID}_dreamcast" to SavePathConfig(
            emulatorId = BUILTIN_EMULATOR_ID,
            defaultPaths = listOf(BUILTIN_SAVES_TOKEN),
            saveExtensions = listOf("bin"),
            usesInternalStorage = true,
            supported = true
        ),

        "${BUILTIN_EMULATOR_ID}_dsi" to SavePathConfig(
            emulatorId = BUILTIN_EMULATOR_ID,
            defaultPaths = listOf(BUILTIN_SAVES_TOKEN),
            saveExtensions = listOf("sav", "srm"),
            usesInternalStorage = true,
            supported = true
        )
    )

    private val packageToConfigId = mapOf(
        "org.dolphinemu.dolphinemu" to "dolphin",
        "org.dolphinemu.mmjr" to "dolphin_mmjr",
        "org.dolphinemu.handheld" to "dolphin",
        "com.joeyos.dolphinemu" to "dolphin",
        "dev.igawa6.edenduo" to "eden_duo",
        PeanutsNative.PACKAGE to "peanuts",
        BananaNative.PACKAGE to BananaNative.EMULATOR_ID,
        "com.retroarch" to "retroarch",
        "com.retroarch.aarch64" to "retroarch_64",
        "com.retroarch.ra32" to "retroarch_32",
        "org.ppsspp.ppsspp" to "ppsspp",
        "org.ppsspp.ppssppgold" to "ppsspp_gold",
        "org.mupen64plusae.v3.fzurita" to "mupen64plus_fz",
        "org.mupen64plusae.v3.fzurita.pro" to "mupen64plus_fz_pro",
        "com.m64.fx.plus.emulate" to "m64pro_fzx_plus",
        "com.joeysretro.joey64" to EmulatorRegistry.JOEY64_ID,
        "me.magnum.melonds" to "melonds",
        "me.magnum.melondualds" to "melondualds",
        "com.dsemu.drastic" to "drastic",
        "com.seedlessds.app" to "seedlessds",
        "com.pokedaisy.app" to "pokedaisy",
        "it.dbtecno.pizzaboygba" to "pizza_boy_gba",
        "com.pizzaemulators.pbds" to "pizza_boy_ds",
        "it.dbtecno.pizzaboy" to "pizza_boy_gb",
        "it.dbtecno.pizzaboygbapro" to "pizza_boy_gba_pro",
        "it.dbtecno.pizzaboypro" to "pizza_boy_gb_pro",
        "info.cemu.cemu" to "cemu",
        "org.vita3k.emulator" to "vita3k",
        "org.vita3k.emulator.ikhoeyZX" to "vita3k-zx",
        "org.vita3kplus.emulator" to "vita3k-plus",
        "com.github.stenzek.duckstation" to "duckstation",
        "aenu.aps3e" to "aps3e",
        "com.armsx3" to "armsx3",
        "com.armsx3.play" to "armsx3_play",
        "xendroid.compose" to "xendroid",
        "xendroid.compose.fork" to "xendroid-plus",
        "com.rfandango.haku_x" to "hakux",
        "com.nanodata.armsx" to "armsx1",
        "com.izzy2lost.psx2" to "psx2",
        "aenu.ax360e" to "ax360e",
        "aenu.ax360e.free" to "ax360e_free",
        "org.devmiyax.yabasanshioro2" to "yabasanshiro",
        "org.devmiyax.yabasanshioro2.pro" to "yabasanshiro_pro",
        "io.wip.pico8" to "pico8_android",
        "com.sa_moo_rai.picpic" to "picpic",
        "com.pixelrespawn.linkboy" to "linkboy",
        "com.phobos.emulator" to "phobos",
        "dev.eden.nx2" to "eden_nx2"
    )

    private val packagePrefixToConfigId = mapOf(
        "org.dolphinemu.mmjr" to "dolphin_mmjr",
        "org.dolphinemu" to "dolphin",
        "dev.eden" to "eden",
        "dev.legacy.eden" to "eden",
        "org.eden" to "eden",
        "dev.lemon" to "lemon",
        "xyz.aethersx2" to "nethersx2",
        "com.armsx2" to "armsx2_refresh",
        "come.nanodata.armsx2" to "armsx2"
    )

    private data class UserOverlay(
        val configs: Map<String, SavePathConfig>,
        val packageToConfigId: Map<String, String>,
        val packagePatterns: List<Pair<Regex, String>>,
        val configIdToPackage: Map<String, String>,
        val overriddenIds: Set<String>
    )

    @Volatile
    private var overlay: UserOverlay? = null

    fun setUserOverlay(
        configs: Map<String, SavePathConfig>,
        packageToConfigId: Map<String, String>,
        packagePatterns: List<Pair<String, String>> = emptyList(),
        configIdToPackage: Map<String, String> = emptyMap(),
        overriddenIds: Set<String> = emptySet()
    ) {
        if (configs.isEmpty() && packageToConfigId.isEmpty() && packagePatterns.isEmpty() && overriddenIds.isEmpty()) {
            overlay = null
            return
        }
        overlay = UserOverlay(
            configs = configs,
            packageToConfigId = packageToConfigId,
            packagePatterns = packagePatterns.map { (pattern, configId) ->
                val regex = pattern.split("*").joinToString(".*") { Regex.escape(it) }
                Regex(regex) to configId
            },
            configIdToPackage = configIdToPackage,
            overriddenIds = overriddenIds
        )
    }

    fun clearUserOverlay() {
        overlay = null
    }

    private fun isIdOverridden(emulatorId: String, current: UserOverlay): Boolean {
        if (emulatorId in current.overriddenIds) return true
        if (EmulatorRegistry.isBuiltinId(emulatorId)) return false
        val base = familyBaseIdFor(emulatorId)
        if (base != null && base in current.overriddenIds) return true
        return isPlatformQualifiedOverridden(emulatorId, current)
    }

    private fun isPlatformQualifiedOverridden(key: String, current: UserOverlay): Boolean {
        val idx = key.lastIndexOf('_')
        if (idx <= 0 || idx >= key.length - 1) return false
        val prefix = key.substring(0, idx)
        if (prefix !in current.overriddenIds) return false
        val suffix = key.substring(idx + 1)
        return PlatformDefinitions.getBySlug(PlatformDefinitions.getCanonicalSlug(suffix)) != null
    }

    private fun lookupConfig(key: String, current: UserOverlay?): SavePathConfig? {
        if (current != null && isIdOverridden(key, current)) {
            return current.configs[key]
        }
        return current?.configs?.get(key) ?: configs[key]
    }

    fun getConfig(emulatorId: String): SavePathConfig? {
        val current = overlay
        val config = lookupConfig(emulatorId, current) ?: familyFallbackConfig(emulatorId, current) ?: return null
        return if (config.isUsable) config else null
    }

    fun getConfigByPackage(packageName: String): SavePathConfig? {
        val configId = resolveConfigIdForPackage(packageName) ?: return null
        return getConfig(configId)
    }

    fun resolveConfigIdForPackage(packageName: String): String? {
        val current = overlay
        return current?.packageToConfigId?.get(packageName)
            ?: packageToConfigId[packageName]?.takeUnless { current != null && it in current.overriddenIds }
            ?: current?.packagePatterns?.firstOrNull { (regex, _) -> regex.matches(packageName) }?.second
            ?: packagePrefixToConfigId.entries.firstOrNull { packageName.startsWith(it.key) }?.value
                ?.takeUnless { current != null && it in current.overriddenIds }
    }

    /**
     * [path] as seen by the build [emulatorPackage]: a path inside the `Android/data` folder of a
     * build sharing [emulatorPackage]'s save layout, such as Eden stable for Eden nightly, moved to
     * [emulatorPackage]'s folder. Any other path, or a null package, comes back unchanged.
     */
    fun pathForPackage(path: String, emulatorPackage: String?): String {
        val target = emulatorPackage?.takeIf { it.isNotBlank() } ?: return path
        val packageGroup = ANDROID_DATA_PACKAGE.find(path)?.groups?.get(1) ?: return path
        val stored = packageGroup.value
        if (stored == target) return path
        val configId = resolveConfigIdForPackage(stored) ?: return path
        if (configId != resolveConfigIdForPackage(target)) return path
        return path.replaceRange(packageGroup.range, target)
    }

    private val ANDROID_DATA_PACKAGE = Regex("/Android/data/([^/]+)")

    fun getConfigIncludingUnsupported(emulatorId: String): SavePathConfig? {
        val current = overlay
        return lookupConfig(emulatorId, current) ?: familyFallbackConfig(emulatorId, current)
    }

    fun getConfigIncludingUnsupportedByPackage(packageName: String): SavePathConfig? {
        val configId = resolveConfigIdForPackage(packageName) ?: return null
        return getConfigIncludingUnsupported(configId)
    }

    /** Stable config id for save-config persistence; collapses family-variant ids to their canonical config. */
    fun canonicalConfigId(emulatorId: String, packageName: String? = null): String =
        (packageName?.let { getConfigIncludingUnsupportedByPackage(it) }
            ?: getConfigIncludingUnsupported(emulatorId))?.emulatorId ?: emulatorId

    /** Family-variant ids are `<baseId>_<package>` (EmulatorRegistry.createDefFromFamily); recover the base config. */
    private fun familyBaseIdFor(emulatorId: String): String? =
        EmulatorRegistry.getEmulatorFamilies()
            .filter { emulatorId.length > it.baseId.length + 1 && emulatorId.startsWith(it.baseId + "_") }
            .maxByOrNull { it.baseId.length }
            ?.baseId

    private fun familyFallbackConfig(emulatorId: String, current: UserOverlay?): SavePathConfig? =
        familyBaseIdFor(emulatorId)?.let { lookupConfig(it, current) }

    fun getConfigForPlatform(emulatorId: String, platformSlug: String): SavePathConfig? {
        val current = overlay
        val canonicalSlug = PlatformDefinitions.getCanonicalSlug(platformSlug)
        val config = if (current != null && isIdOverridden(emulatorId, current)) {
            current.configs["${emulatorId}_$canonicalSlug"]
                ?: current.configs["${emulatorId}_$platformSlug"]
                ?: current.configs[emulatorId]
                ?: familyBaseIdFor(emulatorId)?.let { base ->
                    current.configs["${base}_$canonicalSlug"]
                        ?: current.configs["${base}_$platformSlug"]
                        ?: current.configs[base]
                }
        } else {
            lookupConfig("${emulatorId}_$canonicalSlug", current)
                ?: lookupConfig("${emulatorId}_$platformSlug", current)
                ?: lookupConfig(emulatorId, current)
                ?: familyBaseIdFor(emulatorId)?.let { base ->
                    lookupConfig("${base}_$canonicalSlug", current)
                        ?: lookupConfig("${base}_$platformSlug", current)
                        ?: lookupConfig(base, current)
                }
        }
        return config?.takeIf { it.isUsable }
    }

    fun getConfigForPlatformByPackage(packageName: String, platformSlug: String): SavePathConfig? {
        val configId = resolveConfigIdForPackage(packageName) ?: return null
        return getConfigForPlatform(configId, platformSlug)
    }

    /** Whether a per-game save path override applies: file-based saves only, psx memcards excluded. */
    fun supportsPerGameSavePath(config: SavePathConfig?, platformSlug: String): Boolean =
        config != null &&
            config.isUsable &&
            !config.usesFolderBasedSaves &&
            !config.usesGciFormat &&
            !config.usesSharedMemoryCard &&
            PlatformDefinitions.getCanonicalSlug(platformSlug) != "psx"

    fun getAllConfigs(): Map<String, SavePathConfig> {
        val current = overlay
        val base = if (current == null || current.overriddenIds.isEmpty()) {
            configs
        } else {
            configs.filterKeys { !isIdOverridden(it, current) }
        }
        return (base + current?.configs.orEmpty()).filterValues { it.isUsable }
    }

    fun canSyncWithSettings(
        emulatorId: String,
        saveSyncEnabled: Boolean,
        platformSlug: String? = null
    ): Boolean {
        if (!saveSyncEnabled) return false
        return if (platformSlug != null) {
            getConfigForPlatform(emulatorId, platformSlug) != null
        } else {
            getConfig(emulatorId) != null
        }
    }

    fun getRetroArchCore(platformId: String): String? {
        val canonical = PlatformDefinitions.getCanonicalSlug(platformId)
        return EmulatorRegistry.getRetroArchCorePatterns()[canonical]?.firstOrNull()
    }

    fun getRetroArchCore(platformId: String, preferredCore: String?): String? {
        val canonical = PlatformDefinitions.getCanonicalSlug(platformId)
        val cores = EmulatorRegistry.getRetroArchCorePatterns()[canonical] ?: return null
        return preferredCore?.takeIf { it in cores } ?: cores.firstOrNull()
    }

    @Suppress("DEPRECATION")
    private fun getExternalStoragePath(): String {
        return Environment.getExternalStorageDirectory().absolutePath
    }

    private fun expandPath(
        path: String,
        packageName: String? = null,
        core: String? = null,
        filesDir: String? = null,
        externalStorageRoots: List<String>? = null,
        builtinSavesDir: String? = null
    ): List<String> {
        val results = when {
            path.contains("{anyStorage}") -> {
                val roots = externalStorageRoots?.takeIf { it.isNotEmpty() } ?: listOf(getExternalStoragePath())
                roots.map { path.replace("{anyStorage}", it) }.distinct()
            }
            path.contains("{extStorage}") -> listOf(path.replace("{extStorage}", getExternalStoragePath()))
            else -> listOf(path)
        }
        val builtinBase = builtinSavesDir ?: filesDir?.let { "$it/${AppPaths.LIBRETRO_SAVES_SUBDIR}" }
        return results.mapNotNull { p ->
            var r = p
            if (packageName != null) r = r.replace("{package}", packageName)
            if (core != null) r = r.replace("{core}", core)
            if (filesDir != null) r = r.replace("{filesDir}", filesDir)
            if (builtinBase != null) r = r.replace(BUILTIN_SAVES_TOKEN, builtinBase)
            if (UNRESOLVED_TOKEN.containsMatchIn(r)) {
                Logger.warn("SavePathRegistry", "Dropping save path with an unresolved template: $r")
                null
            } else {
                r
            }
        }
    }

    fun resolvePath(
        config: SavePathConfig,
        platformId: String,
        filesDir: String? = null,
        externalStorageRoots: List<String>? = null,
        builtinSavesDir: String? = null
    ): List<String> {
        val canonical = PlatformDefinitions.getCanonicalSlug(platformId)
        val core = if (config.usesCore) {
            getRetroArchCore(canonical)?.let { EmulatorRegistry.getRetroArchSaveDirName(it) }
        } else {
            null
        }

        val packageName = if (config.usesPackageTemplate) {
            EmulatorRegistry.getById(config.emulatorId)?.packageName
                ?: overlay?.configIdToPackage?.get(config.emulatorId)
        } else null

        val paths = config.defaultPaths.flatMap { path ->
            expandPath(
                path,
                packageName = packageName,
                core = core,
                filesDir = filesDir,
                externalStorageRoots = externalStorageRoots,
                builtinSavesDir = builtinSavesDir
            )
        }

        if (core != null) {
            val withoutCore = config.defaultPaths.flatMap { path ->
                expandPath(
                    path.replace("/{core}", "").replace("{core}", ""),
                    packageName = packageName,
                    filesDir = filesDir,
                    externalStorageRoots = externalStorageRoots,
                    builtinSavesDir = builtinSavesDir
                )
            }
            return paths + withoutCore
        }

        return paths
    }

    fun resolvePathWithPackage(
        config: SavePathConfig,
        emulatorPackage: String?,
        filesDir: String? = null,
        externalStorageRoots: List<String>? = null,
        builtinSavesDir: String? = null
    ): List<String> {
        val packageName = if (config.usesPackageTemplate) {
            emulatorPackage
                ?: EmulatorRegistry.getById(config.emulatorId)?.packageName
                ?: overlay?.configIdToPackage?.get(config.emulatorId)
        } else null

        return config.defaultPaths.flatMap { path ->
            expandPath(
                path,
                packageName = packageName,
                filesDir = filesDir,
                externalStorageRoots = externalStorageRoots,
                builtinSavesDir = builtinSavesDir
            )
        }
    }
}
