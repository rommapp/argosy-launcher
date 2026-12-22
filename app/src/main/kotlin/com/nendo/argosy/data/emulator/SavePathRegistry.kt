package com.nendo.argosy.data.emulator

import android.os.Environment
import com.nendo.argosy.data.emulator.definitions.CustomSaveHandler
import com.nendo.argosy.data.platform.PlatformDefinitions
import com.nendo.argosy.util.AppPaths
import com.nendo.argosy.util.Logger
import com.nendo.argosy.util.RootShell

/**
 * Where one emulator keeps its saves and what shape they have. [handler] is the save type its
 * definition names, null for the RetroArch and built-in configs, which no definition file holds.
 */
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
    val requiresRoot: Boolean = false,
    val handler: CustomSaveHandler? = null
) {
    internal val savesSupported: Boolean get() = supported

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
        "retroarch_32_wii" to SavePathConfig(
            emulatorId = "retroarch_32_wii",
            defaultPaths = listOf(
                "{extStorage}/RetroArch/saves/dolphin-emu/User/Wii/title/00010000",
                "{extStorage}/Android/data/com.retroarch.ra32/files/saves/dolphin-emu/User/Wii/title/00010000",
                "{extStorage}/RetroArch/saves/User/Wii/title/00010000",
                "{extStorage}/Android/data/com.retroarch.ra32/files/saves/User/Wii/title/00010000"
            ),
            saveExtensions = listOf("*"),
            usesFolderBasedSaves = true,
            retroArchCoreSubpath = "User/Wii/title/00010000"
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

        "lime3ds" to SavePathConfig(
            emulatorId = "lime3ds",
            defaultPaths = listOf(
                "{extStorage}/Android/data/io.github.lime3ds.android/files/sdmc/Nintendo 3DS"
            ),
            saveExtensions = listOf("*"),
            usesFolderBasedSaves = true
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
        "com.retroarch" to "retroarch",
        "com.retroarch.aarch64" to "retroarch_64",
        "com.retroarch.ra32" to "retroarch_32"
    )

    fun isBuiltinConfigKey(key: String, trusted: EmulatorDefinitionLayer? = CustomEmulatorOverlays.trusted): Boolean =
        configs.containsKey(key) || trusted?.saveConfigs?.containsKey(key) == true

    fun builtinSavePackages(trusted: EmulatorDefinitionLayer? = CustomEmulatorOverlays.trusted): Set<String> =
        packageToConfigId.keys + trusted?.savePackages?.keys.orEmpty()

    private fun lookupConfig(key: String, current: CustomEmulatorOverlay?): SavePathConfig? =
        current?.trusted?.saveConfigs?.get(key) ?: configs[key] ?: current?.user?.saveConfigs?.get(key)

    /**
     * The save key [emulatorId] resolves to: the template or emulator a definition shares its saves
     * with, or [emulatorId] itself.
     */
    fun saveKeyFor(emulatorId: String, current: CustomEmulatorOverlay? = CustomEmulatorOverlays.current): String =
        current?.trusted?.saveKeysById?.get(emulatorId) ?: current?.user?.saveKeysById?.get(emulatorId) ?: emulatorId

    /**
     * The id [def]'s saves and states are kept under on this device: for a definition from a
     * definition file, its root's save key when it extends another emulator, else its own save
     * key; for a Kotlin def or family build, its root.
     */
    fun saveIdFor(def: EmulatorDef, current: CustomEmulatorOverlay? = CustomEmulatorOverlays.current): String {
        val fromFile = current?.trusted?.emulatorsById?.containsKey(def.id) == true ||
            current?.user?.emulatorsById?.containsKey(def.id) == true
        if (!fromFile) return def.saveRootId
        return current?.trusted?.saveIdsById?.get(def.id)
            ?: current?.user?.saveIdsById?.get(def.id)
            ?: saveKeyFor(def.id, current)
    }

    private fun configPackage(configId: String): String? {
        val current = CustomEmulatorOverlays.current
        return EmulatorRegistry.getById(configId)?.packageName
            ?: current?.trusted?.saveConfigPackages?.get(configId)
            ?: current?.user?.saveConfigPackages?.get(configId)
    }

    fun getConfig(rawEmulatorId: String): SavePathConfig? {
        val current = CustomEmulatorOverlays.current
        val emulatorId = saveKeyFor(rawEmulatorId, current)
        val config = lookupConfig(emulatorId, current) ?: familyFallbackConfig(emulatorId, current) ?: return null
        return if (config.isUsable) config else null
    }

    fun getConfigByPackage(packageName: String): SavePathConfig? {
        val configId = resolveConfigIdForPackage(packageName) ?: return null
        return getConfig(configId)
    }

    fun builtinConfigIdForPackage(
        packageName: String,
        trusted: EmulatorDefinitionLayer? = CustomEmulatorOverlays.trusted
    ): String? {
        trusted?.savePackages?.get(packageName)?.let { return it }
        packageToConfigId[packageName]?.let { return it }
        return trusted?.patternMatchForPackage(packageName)?.second
    }

    fun resolveConfigIdForPackage(packageName: String): String? {
        val current = CustomEmulatorOverlays.current
        return builtinConfigIdForPackage(packageName, current?.trusted)
            ?: current?.user?.configIdForPackage(packageName)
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

    fun getConfigIncludingUnsupported(rawEmulatorId: String): SavePathConfig? {
        val current = CustomEmulatorOverlays.current
        val emulatorId = saveKeyFor(rawEmulatorId, current)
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
    private fun familyBaseIdFor(emulatorId: String, current: CustomEmulatorOverlay?): String? =
        EmulatorRegistry.familiesFor(current)
            .filter { emulatorId.length > it.baseId.length + 1 && emulatorId.startsWith(it.baseId + "_") }
            .maxByOrNull { it.baseId.length }
            ?.baseId

    private fun familyFallbackConfig(emulatorId: String, current: CustomEmulatorOverlay?): SavePathConfig? =
        familyBaseIdFor(emulatorId, current)?.let { lookupConfig(it, current) }

    fun getConfigForPlatform(emulatorId: String, platformSlug: String): SavePathConfig? =
        lookupForPlatform(emulatorId, platformSlug)?.takeIf { it.isUsable }

    internal fun getConfigForPlatformIncludingUnsupported(emulatorId: String, platformSlug: String): SavePathConfig? =
        lookupForPlatform(emulatorId, platformSlug)

    private fun lookupForPlatform(rawEmulatorId: String, platformSlug: String): SavePathConfig? {
        val current = CustomEmulatorOverlays.current
        val emulatorId = saveKeyFor(rawEmulatorId, current)
        val canonicalSlug = PlatformDefinitions.getCanonicalSlug(platformSlug)
        return lookupConfig("${emulatorId}_$canonicalSlug", current)
            ?: lookupConfig("${emulatorId}_$platformSlug", current)
            ?: lookupConfig(emulatorId, current)
            ?: familyBaseIdFor(emulatorId, current)?.let { base ->
                lookupConfig("${base}_$canonicalSlug", current)
                    ?: lookupConfig("${base}_$platformSlug", current)
                    ?: lookupConfig(base, current)
            }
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
        val current = CustomEmulatorOverlays.current
        return (current?.user?.saveConfigs.orEmpty() + configs + current?.trusted?.saveConfigs.orEmpty())
            .filterValues { it.isUsable }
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

        val packageName = if (config.usesPackageTemplate) configPackage(config.emulatorId) else null

        val paths =config.defaultPaths.flatMap { path ->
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

    /**
     * [paths] with every path inside another package's Android/data folder moved after the rest,
     * each group in its original order. With no [emulatorPackage] the list is returned as it is.
     */
    fun preferInstalledPackage(paths: List<String>, emulatorPackage: String?): List<String> {
        if (emulatorPackage.isNullOrBlank()) return paths
        val (own, others) = paths.partition { !isUnderOtherPackage(it, emulatorPackage) }
        return own + others
    }

    private fun isUnderOtherPackage(path: String, emulatorPackage: String): Boolean {
        val marker = "/Android/data/"
        val at = path.indexOf(marker)
        if (at < 0) return false
        val owner = path.substring(at + marker.length).substringBefore('/')
        return owner != emulatorPackage
    }

    fun resolvePathWithPackage(
        config: SavePathConfig,
        emulatorPackage: String?,
        filesDir: String? = null,
        externalStorageRoots: List<String>? = null,
        builtinSavesDir: String? = null
    ): List<String> {
        val packageName = if (config.usesPackageTemplate) emulatorPackage ?: configPackage(config.emulatorId) else null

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
