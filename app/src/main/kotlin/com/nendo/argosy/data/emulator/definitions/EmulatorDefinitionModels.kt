package com.nendo.argosy.data.emulator.definitions

import android.content.Intent
import com.nendo.argosy.data.emulator.EmulatorDef
import com.nendo.argosy.data.emulator.EmulatorFamily
import com.nendo.argosy.data.emulator.ExtraValue
import com.nendo.argosy.data.emulator.LaunchConfig
import com.nendo.argosy.data.emulator.LaunchMethod
import com.nendo.argosy.data.emulator.ReleaseSource
import com.nendo.argosy.data.emulator.RomBindingFormat
import com.nendo.argosy.data.emulator.SavePathConfig
import com.nendo.argosy.data.emulator.StatePathConfig
import com.nendo.argosy.data.emulator.StateSlotPattern
import com.nendo.argosy.data.platform.PlatformDefinitions

enum class CustomLaunchType(val token: String) {
    FILE_URI("file_uri"),
    CUSTOM("custom"),
    CUSTOM_SCHEME("custom_scheme"),
    RETROARCH("retroarch"),
    VITA3K("vita3k"),
    PEANUTS("peanuts"),
    SCUMMVM("scummvm");

    companion object {
        fun fromToken(token: String): CustomLaunchType? =
            entries.firstOrNull { it.token.equals(token, ignoreCase = true) }
    }
}

enum class CustomUriType(val token: String) {
    FILE_PROVIDER("file_provider"),
    DOCUMENT_URI("document_uri"),
    FILE_PATH("file_path");

    companion object {
        fun fromToken(token: String): CustomUriType? =
            entries.firstOrNull { it.token.equals(token, ignoreCase = true) }
    }
}

enum class CustomSaveHandler(
    val token: String,
    val sigilLayout: String? = null,
    val defaultTemplatePaths: List<String> = emptyList()
) {
    NONE("none"),
    SRAM_FILE(
        "sram_file",
        defaultTemplatePaths = listOf("{extStorage}/Android/data/{package}/files/saves")
    ),
    WIIU_MLC(
        "wiiu_mlc",
        sigilLayout = "cemu",
        defaultTemplatePaths = listOf("{extStorage}/Android/data/{package}/files/mlc01/usr/save/00050000")
    ),
    GC_GCI(
        "gc_gci",
        sigilLayout = "dolphin_standalone",
        defaultTemplatePaths = listOf("{extStorage}/Android/data/{package}/files/GC")
    ),
    WII_NAND(
        "wii_nand",
        sigilLayout = "dolphin_standalone",
        defaultTemplatePaths = listOf("{extStorage}/Android/data/{package}/files/Wii/title/00010000")
    ),
    SWITCH_YUZU(
        "switch_yuzu",
        sigilLayout = "yuzu",
        defaultTemplatePaths = listOf("{extStorage}/Android/data/{package}/files/nand/user/save")
    ),
    SWITCH_RYUJINX(
        "switch_ryujinx",
        sigilLayout = "ryujinx",
        defaultTemplatePaths = listOf("{extStorage}/Android/data/{package}/files/bis/user/save")
    ),
    SWITCH_PEANUTS(
        "switch_peanuts",
        sigilLayout = "peanuts",
        defaultTemplatePaths = listOf("{extStorage}/Android/data/{package}/files/saves")
    ),
    N3DS_SDMC(
        "3ds_sdmc",
        sigilLayout = "citra",
        defaultTemplatePaths = listOf("{extStorage}/Android/data/{package}/files/sdmc/Nintendo 3DS")
    ),
    PS2_MEMCARD(
        "ps2_memcard",
        sigilLayout = "pcsx2_standalone",
        defaultTemplatePaths = listOf("{extStorage}/Android/data/{package}/files/memcards")
    ),
    PSP_SAVEDATA(
        "psp_savedata",
        sigilLayout = "ppsspp_standalone",
        defaultTemplatePaths = listOf(
            "{extStorage}/PSP/SAVEDATA",
            "{extStorage}/Android/data/{package}/files/PSP/SAVEDATA"
        )
    ),
    PS3_SAVEDATA(
        "ps3_savedata",
        sigilLayout = "aps3e",
        defaultTemplatePaths = listOf("{extStorage}/Android/data/{package}/files/config/dev_hdd0/home/00000001/savedata")
    ),
    VITA_FOLDER(
        "vita_folder",
        sigilLayout = "vita3k",
        defaultTemplatePaths = listOf("{extStorage}/Android/data/{package}/files/vita/ux0/user/00/savedata")
    ),
    XBOX360_CONTENT(
        "xbox360_content",
        defaultTemplatePaths = listOf("{extStorage}/Android/data/{package}/files/content")
    ),
    N64_GAMEDATA(
        "n64_gamedata",
        defaultTemplatePaths = listOf("{extStorage}/Android/data/{package}/files/GameData")
    ),
    DREAMCAST_VMU(
        "dreamcast_vmu",
        sigilLayout = "flycast_standalone",
        defaultTemplatePaths = listOf("{extStorage}/Android/data/{package}/files/data")
    );

    companion object {
        fun fromToken(token: String): CustomSaveHandler? =
            entries.firstOrNull { it.token.equals(token, ignoreCase = true) }

        fun defaultForPlatform(platformSlug: String): CustomSaveHandler =
            when (PlatformDefinitions.getCanonicalSlug(platformSlug)) {
                "wiiu" -> WIIU_MLC
                "gc" -> GC_GCI
                "wii" -> WII_NAND
                "switch", "switch2" -> SWITCH_YUZU
                "3ds" -> N3DS_SDMC
                "ps2" -> PS2_MEMCARD
                "psp" -> PSP_SAVEDATA
                "ps3" -> PS3_SAVEDATA
                "vita" -> VITA_FOLDER
                "xbox360" -> XBOX360_CONTENT
                "n64" -> N64_GAMEDATA
                "dreamcast" -> DREAMCAST_VMU
                else -> SRAM_FILE
            }
    }
}

enum class CustomStateHandler(val token: String, val defaultMaxSlots: Int = 10) {
    NONE("none"),
    RETROARCH_STATE("retroarch_state", defaultMaxSlots = 10),
    DRASTIC_DSS("drastic_dss", defaultMaxSlots = -1),
    MELONDS_MLN("melonds_mln", defaultMaxSlots = 8),
    PIZZABOY_STATE("pizzaboy_state", defaultMaxSlots = 10),
    PPSSPP_PPST("ppsspp_ppst", defaultMaxSlots = 5),
    DUCKSTATION_SAV("duckstation_sav", defaultMaxSlots = 10),
    AZAHAR_CST("azahar_cst", defaultMaxSlots = 10),
    CUSTOM("custom", defaultMaxSlots = 10);

    companion object {
        fun fromToken(token: String): CustomStateHandler? =
            entries.firstOrNull { it.token.equals(token, ignoreCase = true) }
    }
}

enum class CustomStatePattern(val token: String) {
    SUFFIX_NUMBER("suffix_number"),
    NAME_AND_SLOT("name_and_slot"),
    SERIAL_AND_SLOT("serial_and_slot");

    companion object {
        fun fromToken(token: String): CustomStatePattern? =
            entries.firstOrNull { it.token.equals(token, ignoreCase = true) }
    }
}

data class LaunchDefinition(
    val type: CustomLaunchType = CustomLaunchType.CUSTOM,
    val action: String = Intent.ACTION_VIEW,
    val activity: String? = null,
    val uriType: CustomUriType = CustomUriType.FILE_PROVIDER,
    val mimeType: String? = null,
    val extraRomKey: String? = null,
    val extraRomAsString: Boolean = false,
    val launchMethod: LaunchMethod = LaunchMethod.INTENT,
    val extras: Map<String, Any> = emptyMap(),
    val scheme: String? = null,
    val authority: String? = null,
    val pathPrefix: String = ""
) {
    fun toLaunchConfig(): LaunchConfig = when (type) {
        CustomLaunchType.FILE_URI -> LaunchConfig.FileUri
        CustomLaunchType.CUSTOM_SCHEME -> LaunchConfig.CustomScheme(
            scheme = scheme.orEmpty(),
            authority = authority.orEmpty(),
            pathPrefix = pathPrefix
        )
        CustomLaunchType.RETROARCH -> LaunchConfig.RetroArch(
            activityClass = activity ?: "com.retroarch.browser.retroactivity.RetroActivityFuture"
        )
        CustomLaunchType.VITA3K -> LaunchConfig.Vita3K(
            activityClass = activity ?: "org.vita3k.emulator.Emulator"
        )
        CustomLaunchType.PEANUTS -> LaunchConfig.Peanuts(
            activityClass = activity ?: LaunchConfig.Peanuts().activityClass
        )
        CustomLaunchType.SCUMMVM -> LaunchConfig.ScummVM
        CustomLaunchType.CUSTOM -> toCustomLaunchConfig()
    }

    private fun toCustomLaunchConfig(): LaunchConfig {
        val isPlainFileUri = action == Intent.ACTION_VIEW &&
            activity == null &&
            uriType == CustomUriType.FILE_PROVIDER &&
            mimeType == null &&
            extraRomKey == null &&
            extras.isEmpty()
        if (isPlainFileUri) return LaunchConfig.FileUri

        val resolvedExtras = buildMap<String, ExtraValue> {
            extraRomKey?.let { key ->
                val value = when (uriType) {
                    CustomUriType.FILE_PATH -> ExtraValue.FilePath
                    CustomUriType.DOCUMENT_URI -> ExtraValue.DocumentUri
                    CustomUriType.FILE_PROVIDER ->
                        if (extraRomAsString) ExtraValue.FileUriString else ExtraValue.FileUri
                }
                put(key, value)
            }
            extras.forEach { (key, value) ->
                when (value) {
                    is Boolean -> put(key, ExtraValue.BooleanLiteral(value))
                    is String -> put(key, ExtraValue.Literal(value))
                }
            }
        }

        val dataBinding = if (extraRomKey == null) {
            when (uriType) {
                CustomUriType.FILE_PATH -> RomBindingFormat.ABSOLUTE_PATH
                CustomUriType.DOCUMENT_URI -> RomBindingFormat.DOCUMENT_URI
                CustomUriType.FILE_PROVIDER -> null
            }
        } else {
            null
        }

        return LaunchConfig.Custom(
            activityClass = activity,
            intentExtras = resolvedExtras,
            mimeTypeOverride = mimeType,
            defaultDataBinding = dataBinding
        )
    }
}

data class SaveSpecDefinition(
    val handler: CustomSaveHandler = CustomSaveHandler.NONE,
    val defaultPaths: List<String> = emptyList(),
    val extensions: List<String>? = null,
    val savesBesideRom: Boolean = false
) {
    fun toSavePathConfig(configId: String): SavePathConfig? {
        if (handler == CustomSaveHandler.NONE) return null
        val normalizedPaths = defaultPaths.map(::normalizeDefinitionPath)
        val usesPackageTemplate = normalizedPaths.any { "{package}" in it }
        return when (handler) {
            CustomSaveHandler.NONE -> null
            CustomSaveHandler.SRAM_FILE -> SavePathConfig(
                emulatorId = configId,
                defaultPaths = normalizedPaths,
                saveExtensions = extensions?.takeIf { it.isNotEmpty() } ?: listOf("sav", "srm"),
                usesPackageTemplate = usesPackageTemplate,
                savesBesideRom = savesBesideRom
            )
            CustomSaveHandler.GC_GCI -> SavePathConfig(
                emulatorId = configId,
                defaultPaths = normalizedPaths,
                saveExtensions = listOf("gci"),
                usesGciFormat = true,
                usesPackageTemplate = usesPackageTemplate
            )
            CustomSaveHandler.N64_GAMEDATA -> SavePathConfig(
                emulatorId = configId,
                defaultPaths = normalizedPaths,
                saveExtensions = extensions?.takeIf { it.isNotEmpty() } ?: listOf("sra", "eep", "fla", "mpk"),
                usesGameIdSubfolder = true,
                usesPackageTemplate = usesPackageTemplate
            )
            CustomSaveHandler.DREAMCAST_VMU -> SavePathConfig(
                emulatorId = configId,
                defaultPaths = normalizedPaths,
                saveExtensions = listOf("bin"),
                usesSharedMemoryCard = true,
                usesPackageTemplate = usesPackageTemplate
            )
            CustomSaveHandler.WIIU_MLC,
            CustomSaveHandler.WII_NAND,
            CustomSaveHandler.SWITCH_YUZU,
            CustomSaveHandler.SWITCH_RYUJINX,
            CustomSaveHandler.SWITCH_PEANUTS,
            CustomSaveHandler.N3DS_SDMC,
            CustomSaveHandler.PS2_MEMCARD,
            CustomSaveHandler.PSP_SAVEDATA,
            CustomSaveHandler.PS3_SAVEDATA,
            CustomSaveHandler.VITA_FOLDER,
            CustomSaveHandler.XBOX360_CONTENT -> SavePathConfig(
                emulatorId = configId,
                defaultPaths = normalizedPaths,
                saveExtensions = listOf("*"),
                usesFolderBasedSaves = true,
                usesPackageTemplate = usesPackageTemplate
            )
        }
    }
}

data class StateSpecDefinition(
    val handler: CustomStateHandler = CustomStateHandler.NONE,
    val pattern: CustomStatePattern? = null,
    val extension: String? = null,
    val separator: String? = null,
    val autoSlotSuffix: String? = null,
    val defaultPaths: List<String> = emptyList(),
    val maxSlots: Int? = null
) {
    fun toStatePathConfig(emulatorId: String): StatePathConfig? {
        val slotPattern = resolveSlotPattern() ?: return null
        return StatePathConfig(
            emulatorId = emulatorId,
            defaultPaths = defaultPaths.map(::normalizeDefinitionPath),
            slotPattern = slotPattern,
            maxSlots = maxSlots ?: handler.defaultMaxSlots
        )
    }

    private fun resolveSlotPattern(): StateSlotPattern? = when (handler) {
        CustomStateHandler.NONE -> null
        CustomStateHandler.RETROARCH_STATE -> StateSlotPattern.SuffixNumber("state", autoSlotSuffix = "auto")
        CustomStateHandler.DRASTIC_DSS -> StateSlotPattern.NameAndSlot("_", "dss")
        CustomStateHandler.MELONDS_MLN -> StateSlotPattern.NameAndSlot(".", "mln")
        CustomStateHandler.PIZZABOY_STATE -> StateSlotPattern.NameAndSlot("_", "state")
        CustomStateHandler.PPSSPP_PPST -> StateSlotPattern.PpssppSerial
        CustomStateHandler.DUCKSTATION_SAV -> StateSlotPattern.DuckStationSerial
        CustomStateHandler.AZAHAR_CST -> StateSlotPattern.SerialAndSlot(".", "cst", slotMinDigits = 2)
        CustomStateHandler.CUSTOM -> {
            val ext = extension?.trimStart('.')?.takeIf { it.isNotEmpty() } ?: return null
            when (pattern) {
                CustomStatePattern.SUFFIX_NUMBER -> StateSlotPattern.SuffixNumber(ext, autoSlotSuffix)
                CustomStatePattern.NAME_AND_SLOT ->
                    separator?.takeIf { it.isNotEmpty() }?.let { StateSlotPattern.NameAndSlot(it, ext) }
                CustomStatePattern.SERIAL_AND_SLOT ->
                    separator?.takeIf { it.isNotEmpty() }?.let { StateSlotPattern.SerialAndSlot(it, ext) }
                null -> null
            }
        }
    }
}

data class ResolvedSaveMapping(
    val configKey: String,
    val config: SavePathConfig,
    val platformSlugs: Set<String>,
    val sigilLayout: String?
)

data class EmulatorDefinition(
    val id: String,
    val displayName: String,
    val platforms: Set<String>,
    val packageName: String,
    val packagePatterns: List<String> = emptyList(),
    val drawsBothScreens: Boolean = false,
    val downloadUrl: String? = null,
    val releaseSource: ReleaseSource? = null,
    val launch: LaunchDefinition = LaunchDefinition(),
    val saves: SaveSpecDefinition = SaveSpecDefinition(),
    val platformSaves: Map<String, SaveSpecDefinition> = emptyMap(),
    val states: StateSpecDefinition? = null
) {
    fun toEmulatorDef(): EmulatorDef = EmulatorDef(
        id = id,
        packageName = packageName,
        displayName = displayName,
        supportedPlatforms = platforms,
        launchAction = launch.action,
        launchConfig = launch.toLaunchConfig(),
        defaultLaunchMethod = launch.launchMethod,
        downloadUrl = downloadUrl,
        releaseSource = releaseSource,
        packagePatterns = packagePatterns,
        drawsBothScreens = drawsBothScreens
    )

    fun toEmulatorFamilyOrNull(): EmulatorFamily? {
        if (packagePatterns.isEmpty()) return null
        return EmulatorFamily(
            baseId = id,
            displayNamePrefix = displayName,
            packagePatterns = packagePatterns,
            supportedPlatforms = platforms,
            launchAction = launch.action,
            launchConfig = launch.toLaunchConfig(),
            defaultLaunchMethod = launch.launchMethod,
            downloadUrl = downloadUrl,
            drawsBothScreens = drawsBothScreens
        )
    }

    fun toSaveMappings(): List<ResolvedSaveMapping> = buildList {
        val overriddenPlatforms = platformSaves.keys
        val basePlatforms = platforms - overriddenPlatforms
        if (basePlatforms.isNotEmpty()) {
            saves.toSavePathConfig(id)?.let { config ->
                add(
                    ResolvedSaveMapping(
                        configKey = id,
                        config = config,
                        platformSlugs = basePlatforms,
                        sigilLayout = saves.handler.sigilLayout
                    )
                )
            }
        }
        platformSaves.forEach { (platformSlug, spec) ->
            val key = "${id}_$platformSlug"
            val config = spec.toSavePathConfig(key) ?: SavePathConfig(
                emulatorId = key,
                defaultPaths = emptyList(),
                saveExtensions = emptyList(),
                supported = false
            )
            add(
                ResolvedSaveMapping(
                    configKey = key,
                    config = config,
                    platformSlugs = setOf(platformSlug),
                    sigilLayout = spec.handler.sigilLayout
                )
            )
        }
    }

    fun toStatePathConfig(): StatePathConfig? = states?.toStatePathConfig(id)
}

data class EmulatorFamilyDefinition(
    val baseId: String,
    val displayNamePrefix: String,
    val packagePatterns: List<String>,
    val platforms: Set<String>,
    val drawsBothScreens: Boolean = false,
    val downloadUrl: String? = null,
    val launch: LaunchDefinition = LaunchDefinition()
) {
    fun toEmulatorFamily(): EmulatorFamily = EmulatorFamily(
        baseId = baseId,
        displayNamePrefix = displayNamePrefix,
        packagePatterns = packagePatterns,
        supportedPlatforms = platforms,
        launchAction = launch.action,
        launchConfig = launch.toLaunchConfig(),
        defaultLaunchMethod = launch.launchMethod,
        downloadUrl = downloadUrl,
        drawsBothScreens = drawsBothScreens
    )
}

enum class DefinitionErrorCode {
    UNREADABLE_DIRECTORY,
    UNREADABLE_FILE,
    INVALID_JSON,
    UNSUPPORTED_SCHEMA_VERSION,
    INVALID_STRUCTURE,
    INVALID_ID,
    INVALID_DISPLAY_NAME,
    INVALID_PLATFORMS,
    UNKNOWN_PLATFORM,
    INVALID_PACKAGE_NAME,
    BUILTIN_PACKAGE_CONFLICT,
    INVALID_LAUNCH,
    INVALID_SAVES,
    INVALID_STATES,
    INVALID_RELEASE_SOURCE
}

data class DefinitionLoadError(
    val fileName: String,
    val code: DefinitionErrorCode,
    val detail: String? = null,
    val platformSlugs: Set<String> = emptySet()
)

data class ParsedDefinitionFile(
    val emulators: List<EmulatorDefinition>,
    val families: List<EmulatorFamilyDefinition>,
    val errors: List<DefinitionLoadError>,
    val isBundle: Boolean = false
)

internal fun normalizeDefinitionPath(raw: String): String {
    val trimmed = raw.trim().trimEnd('/')
    if (trimmed.startsWith("/") || trimmed.startsWith("{")) return trimmed
    return "{extStorage}/$trimmed"
}
