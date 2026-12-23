package com.nendo.argosy.data.emulator.definitions

import android.content.Intent
import com.nendo.argosy.data.emulator.BiosPathConfig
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

private val SRAM_FILE_PLATFORMS = setOf(
    "nes", "snes", "satellaview", "n64", "gb", "gbc", "vb", "gba", "pokemini", "nds", "dsi",
    "sg1000", "sms", "genesis", "32x", "gg", "lynx", "tg16", "supergrafx", "ngp", "ngpc",
    "wonderswan", "wsc"
)
private val SWITCH_PLATFORMS = setOf("switch", "switch2")

/**
 * A save layout a custom definition can name. [platforms] are the canonical platform slugs the
 * layout is valid for, empty for [NONE]. [requiresBuiltin] layouts are refused in user files.
 */
enum class CustomSaveHandler(
    val token: String,
    val platforms: Set<String>,
    val sigilLayout: String? = null,
    val requiresBuiltin: Boolean = false
) {
    NONE("none", emptySet()),
    SRAM_FILE("sram_file", SRAM_FILE_PLATFORMS),
    WIIU_MLC("wiiu_mlc", setOf("wiiu"), sigilLayout = "cemu"),
    GC_GCI("gc_gci", setOf("gc"), sigilLayout = "dolphin_standalone"),
    WII_NAND("wii_nand", setOf("wii"), sigilLayout = "dolphin_standalone"),
    SWITCH_YUZU("switch_yuzu", SWITCH_PLATFORMS, sigilLayout = "yuzu"),
    SWITCH_RYUJINX("switch_ryujinx", SWITCH_PLATFORMS, sigilLayout = "ryujinx"),
    SWITCH_PEANUTS("switch_peanuts", SWITCH_PLATFORMS, sigilLayout = "peanuts"),
    N3DS_SDMC("3ds_sdmc", setOf("3ds"), sigilLayout = "azahar"),
    PS2_MEMCARD("ps2_memcard", setOf("ps2"), sigilLayout = "pcsx2_standalone"),
    PSP_SAVEDATA("psp_savedata", setOf("psp"), sigilLayout = "ppsspp_standalone"),
    PS3_SAVEDATA("ps3_savedata", setOf("ps3"), sigilLayout = "armsx3"),
    VITA_FOLDER("vita_folder", setOf("vita"), sigilLayout = "vita3k"),
    XBOX360_CONTENT("xbox360_content", setOf("xbox360")),
    XBOX_UDATA("xbox_udata", setOf("xbox"), requiresBuiltin = true),
    N64_GAMEDATA("n64_gamedata", setOf("n64")),
    DREAMCAST_VMU("dreamcast_vmu", setOf("dreamcast"), sigilLayout = "flycast_standalone"),
    FOLDER("folder", emptySet(), requiresBuiltin = true);

    fun isValidFor(platformSlug: String): Boolean = this == NONE || this == FOLDER || platformSlug in platforms

    companion object {
        fun fromToken(token: String): CustomSaveHandler? =
            entries.firstOrNull { it.token.equals(token, ignoreCase = true) }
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
    val pathPrefix: String = "",
    val useAbsolutePath: Boolean = false,
    val useFileUri: Boolean = false,
    val useShellLaunch: Boolean = false,
    val dataBinding: RomBindingFormat? = null,
    val documentInRomFolderTree: Boolean = false
) {
    private val hasCustomFlags: Boolean
        get() = useAbsolutePath || useFileUri || useShellLaunch || dataBinding != null || documentInRomFolderTree

    fun toLaunchConfig(): LaunchConfig = when (type) {
        CustomLaunchType.FILE_URI -> LaunchConfig.FileUri
        CustomLaunchType.CUSTOM_SCHEME -> LaunchConfig.CustomScheme(
            scheme = scheme.orEmpty(),
            authority = authority.orEmpty(),
            pathPrefix = pathPrefix
        )
        CustomLaunchType.RETROARCH -> activity?.let { LaunchConfig.RetroArch(activityClass = it) }
            ?: LaunchConfig.RetroArch()
        CustomLaunchType.VITA3K -> activity?.let { LaunchConfig.Vita3K(activityClass = it) }
            ?: LaunchConfig.Vita3K()
        CustomLaunchType.PEANUTS -> activity?.let { LaunchConfig.Peanuts(activityClass = it) }
            ?: LaunchConfig.Peanuts()
        CustomLaunchType.SCUMMVM -> LaunchConfig.ScummVM
        CustomLaunchType.CUSTOM -> toCustomLaunchConfig()
    }

    private fun toCustomLaunchConfig(): LaunchConfig {
        val isPlainFileUri = action == Intent.ACTION_VIEW &&
            activity == null &&
            uriType == CustomUriType.FILE_PROVIDER &&
            mimeType == null &&
            extraRomKey == null &&
            extras.isEmpty() &&
            !hasCustomFlags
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
                    is ExtraValue -> put(key, value)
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
            useAbsolutePath = useAbsolutePath,
            useFileUri = useFileUri,
            useShellLaunch = useShellLaunch,
            defaultDataBinding = this.dataBinding ?: dataBinding,
            documentInRomFolderTree = documentInRomFolderTree
        )
    }
}

data class SaveSpecDefinition(
    val handler: CustomSaveHandler = CustomSaveHandler.NONE,
    val defaultPaths: List<String> = emptyList(),
    val extensions: List<String>? = null,
    val savesBesideRom: Boolean = false,
    val sync: Boolean = true,
    val requiresRoot: Boolean = false,
    val layout: String? = null,
    val settingsKey: String? = null,
    val sharedMemoryCard: Boolean = false,
    val coreSubpath: String? = null
) {
    fun toSavePathConfig(configId: String): SavePathConfig? {
        val built = handlerConfig(settingsKey ?: configId) ?: return null
        val config = built.copy(
            handler = handler,
            retroArchCoreSubpath = coreSubpath,
            requiresRoot = built.requiresRoot || requiresRoot,
            usesSharedMemoryCard = built.usesSharedMemoryCard || sharedMemoryCard
        )
        return if (sync) config else config.copy(supported = false)
    }

    val sigilLayout: String? get() = layout ?: handler.sigilLayout

    private fun handlerConfig(configId: String): SavePathConfig? {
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
            CustomSaveHandler.XBOX_UDATA -> SavePathConfig(
                emulatorId = configId,
                defaultPaths = normalizedPaths,
                saveExtensions = listOf("*"),
                usesFolderBasedSaves = true,
                usesPackageTemplate = usesPackageTemplate,
                requiresRoot = true
            )
            CustomSaveHandler.FOLDER -> SavePathConfig(
                emulatorId = configId,
                defaultPaths = normalizedPaths,
                saveExtensions = extensions?.takeIf { it.isNotEmpty() } ?: listOf("*"),
                usesFolderBasedSaves = true,
                usesPackageTemplate = usesPackageTemplate,
                requiresRoot = requiresRoot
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
    val maxSlots: Int? = null,
    val sync: Boolean = true
) {
    fun toStatePathConfig(emulatorId: String): StatePathConfig? {
        val slotPattern = resolveSlotPattern() ?: return null
        return StatePathConfig(
            emulatorId = emulatorId,
            defaultPaths = defaultPaths.map(::normalizeDefinitionPath),
            slotPattern = slotPattern,
            maxSlots = maxSlots ?: handler.defaultMaxSlots,
            supported = sync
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
            val ext = extension?.trimStart('.')?.takeIf { it.isNotEmpty() } ?: if (sync) return null else ""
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
    val sigilLayout: String?,
    val layoutByEmulator: Boolean = false
)

data class BiosSpecDefinition(
    val defaultPaths: List<String>,
    val platforms: Set<String>,
    val fileNameOverrides: Map<String, String> = emptyMap()
) {
    fun toBiosPathConfig(emulatorId: String): BiosPathConfig = BiosPathConfig(
        emulatorId = emulatorId,
        defaultPaths = defaultPaths.map(::normalizeDefinitionPath).map {
            it.replace(EXT_STORAGE_TOKEN, com.nendo.argosy.data.storage.StoragePathUtils.primaryExternalRoot)
        },
        supportedPlatforms = platforms,
        fileNameOverrides = fileNameOverrides
    )
}

/**
 * One emulator. [saveKey] names the save config its saves resolve to: its own [id], or the
 * template it took its saves from unchanged, which every emulator extending that template shares.
 * [preferredFor] lists the platforms it heads the recommendation order on.
 */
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
    val states: StateSpecDefinition? = null,
    val bios: BiosSpecDefinition? = null,
    val preferredFor: Set<String> = emptySet(),
    val lastFor: Set<String> = emptySet(),
    val recommended: Boolean = true,
    val offerDownload: Boolean = true,
    val saveKey: String = id,
    val patternFamily: Boolean = true,
    val savePackagePatterns: List<String> = emptyList(),
    val matchActivity: String? = null,
    val matchVersion: String? = null,
    val rootId: String? = null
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
        drawsBothScreens = drawsBothScreens,
        matchActivity = matchActivity,
        matchVersion = matchVersion,
        rootId = rootId
    )

    fun toEmulatorFamilyOrNull(): EmulatorFamily? {
        if (packagePatterns.isEmpty() || !patternFamily) return null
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
            saves.toSavePathConfig(saveKey)?.let { config ->
                add(
                    ResolvedSaveMapping(
                        configKey = saveKey,
                        config = config,
                        platformSlugs = basePlatforms,
                        sigilLayout = saves.sigilLayout,
                        layoutByEmulator = saves.layout != null
                    )
                )
            }
        }
        platformSaves.forEach { (platformSlug, spec) ->
            val key = "${saveKey}_$platformSlug"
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
                    sigilLayout = spec.sigilLayout,
                    layoutByEmulator = spec.layout != null
                )
            )
        }
    }

    fun toStatePathConfig(): StatePathConfig? = states?.toStatePathConfig(id)

    fun toBiosPathConfig(): BiosPathConfig? = bios?.toBiosPathConfig(id)
}

/**
 * A family of builds matched by [packagePatterns]. [saveKey] is the save config of the template it
 * extends, which every matching package resolves its saves to; null when the template has none.
 */
data class EmulatorFamilyDefinition(
    val baseId: String,
    val displayNamePrefix: String,
    val packagePatterns: List<String>,
    val platforms: Set<String>,
    val drawsBothScreens: Boolean = false,
    val downloadUrl: String? = null,
    val launch: LaunchDefinition = LaunchDefinition(),
    val saveKey: String? = null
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
    FILE_TOO_LARGE,
    INVALID_JSON,
    UNSUPPORTED_SCHEMA_VERSION,
    INVALID_STRUCTURE,
    INVALID_ID,
    RESERVED_ID,
    DUPLICATE_ID,
    INVALID_DISPLAY_NAME,
    INVALID_PLATFORMS,
    UNKNOWN_PLATFORM,
    INVALID_PACKAGE_NAME,
    BUILTIN_PACKAGE_CONFLICT,
    INVALID_PACKAGE_PATTERN,
    BUILTIN_PATTERN_CONFLICT,
    INVALID_LAUNCH,
    INVALID_SAVES,
    INVALID_PATH,
    HANDLER_NEEDS_BUILTIN,
    INVALID_STATES,
    INVALID_RELEASE_SOURCE,
    INVALID_TEMPLATE,
    INVALID_BIOS,
    BUILTIN_ONLY_FIELD
}

/**
 * [detail] is the JSON field path or offending value the message names. [otherFileName] is the
 * file that already defines the id of a [DefinitionErrorCode.DUPLICATE_ID]. Empty
 * [platformSlugs] means the error names no platform and shows only in the validator.
 */
data class DefinitionLoadError(
    val fileName: String,
    val code: DefinitionErrorCode,
    val detail: String? = null,
    val platformSlugs: Set<String> = emptySet(),
    val otherFileName: String? = null
)

data class ParsedDefinitionFile(
    val emulators: List<EmulatorDefinition>,
    val families: List<EmulatorFamilyDefinition>,
    val errors: List<DefinitionLoadError>
)

/**
 * One file in the custom emulator folder: the ids it added and every error it raised.
 */
data class DefinitionFileReport(
    val fileName: String,
    val loadedIds: List<String>,
    val errors: List<DefinitionLoadError>
)

data class DefinitionLoadResult(
    val definitions: List<EmulatorDefinition>,
    val families: List<EmulatorFamilyDefinition>,
    val files: List<DefinitionFileReport>,
    val folderErrors: List<DefinitionLoadError> = emptyList(),
    val saveRules: LoadedSaveRules = LoadedSaveRules.EMPTY
) {
    val errors: List<DefinitionLoadError>
        get() = folderErrors + files.flatMap { it.errors }

    companion object {
        val EMPTY = DefinitionLoadResult(emptyList(), emptyList(), emptyList())
    }
}

private const val EXT_STORAGE_TOKEN = "{extStorage}"

internal fun normalizeDefinitionPath(raw: String): String {
    val trimmed = raw.trim().trimEnd('/')
    if (trimmed.startsWith("/") || trimmed.startsWith("{")) return trimmed
    return "{extStorage}/$trimmed"
}
