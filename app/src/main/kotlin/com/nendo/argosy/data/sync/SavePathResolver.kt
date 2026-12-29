package com.nendo.argosy.data.sync

import android.content.Context
import com.nendo.argosy.data.emulator.ArchiveRomNaming
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.RetroArchConfigParser
import com.nendo.argosy.data.emulator.RetroArchPathResolver
import com.nendo.argosy.data.emulator.SavePathConfig
import com.nendo.argosy.data.emulator.SavePathRegistry
import com.nendo.argosy.data.emulator.SwitchTitleIds
import com.nendo.argosy.data.emulator.TitleIdExtractor
import com.nendo.argosy.data.emulator.VersionFolders
import com.nendo.argosy.data.emulator.forVersion
import com.nendo.argosy.data.local.dao.EmulatorConfigDao
import com.nendo.argosy.data.local.dao.EmulatorSaveConfigDao
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.platform.PlatformDefinitions
import com.nendo.argosy.data.storage.FileAccessLayer
import com.nendo.argosy.data.sync.platform.EmulatorSaveRoots
import com.nendo.argosy.data.sync.platform.GciSaveHandler
import com.nendo.argosy.data.sync.platform.PlatformSaveHandlerRegistry
import com.nendo.argosy.data.sync.platform.SaveWithinRoot
import com.nendo.argosy.data.sync.platform.SigilCollect
import com.nendo.argosy.data.sync.platform.SwitchSaveHandler
import com.nendo.argosy.data.titledb.TitleDbRepository
import com.nendo.argosy.util.Logger
import com.nendo.argosy.util.SaveDebugLogger
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "SavePathResolver"

/**
 * PSX memory cards are named `{rom}_1.mcd` only by standalone DuckStation. libretro and
 * RetroArch keep the card as the game's `.srm`, so a PC-authored `.mcd` pulled from the server
 * lands there instead.
 */
private const val DUCKSTATION_EMULATOR_ID = "duckstation"
private const val DUCKSTATION_CARD_SUFFIX = "_1.mcd"
private const val BUILTIN_ID = EmulatorRegistry.BUILTIN_ID
private const val BUILTIN_GC_SUBDIR = "User/GC"

sealed interface SaveLookup {
    data class Found(val path: String) : SaveLookup
    data object Absent : SaveLookup

    /**
     * A save that may be there but could not be read under [dirPath]: [damagedFile] is corrupt,
     * the game has no save id to look it up by, or the folder itself is closed to Argosy.
     */
    data class Unreadable(
        val dirPath: String,
        val damagedFile: String? = null,
        val missingSaveId: Boolean = false
    ) : SaveLookup {
        val isAccessProblem: Boolean get() = damagedFile == null && !missingSaveId
    }
}

@Singleton
class SavePathResolver @Inject constructor(
    @ApplicationContext private val context: Context,
    private val fal: FileAccessLayer,
    private val emulatorSaveConfigDao: EmulatorSaveConfigDao,
    private val emulatorSaveConfigRepository: com.nendo.argosy.data.repository.EmulatorSaveConfigRepository,
    private val emulatorConfigDao: EmulatorConfigDao,
    private val gameDao: GameDao,
    private val retroArchConfigParser: RetroArchConfigParser,
    private val retroArchPathResolver: com.nendo.argosy.data.emulator.RetroArchPathResolver,
    private val titleIdExtractor: TitleIdExtractor,
    private val titleDbRepository: TitleDbRepository,
    private val saveArchiver: SaveArchiver,
    private val switchSaveHandler: SwitchSaveHandler,
    private val gciSaveHandler: GciSaveHandler,
    private val saveHandlerRegistry: PlatformSaveHandlerRegistry,
    private val saveUnitResolver: SaveUnitResolver,
    private val builtinSaveBase: com.nendo.argosy.data.emulator.BuiltinSaveBase,
    private val duckStationCardFinder: DuckStationCardFinder,
    private val melonDsSaveFolder: com.nendo.argosy.data.emulator.savepath.MelonDsSaveFolder,
    private val versionFiles: VersionFileResolver
) {
    private val pcsx2Cards = Pcsx2LegacyCards(
        fal,
        emulatorSaveConfigRepository,
        EmulatorSaveRoots(context, fal, emulatorSaveConfigRepository)
    )

    /**
     * Where [emulatorId] keeps the save of [file] on this device, or null when it has none.
     */
    suspend fun discoverSavePath(
        file: VersionFile,
        emulatorId: String,
        coreName: String? = null,
        emulatorPackage: String? = null
    ): String? = (discover(file, emulatorId, coreName, emulatorPackage) as? SaveLookup.Found)?.path

    private suspend fun discover(
        file: VersionFile,
        emulatorId: String,
        coreName: String?,
        emulatorPackage: String?
    ): SaveLookup {
        if (!file.isMain && file.romPath == null) return SaveLookup.Absent
        var decision = "unknown"
        var selectedMemcardForLog: String? = null
        var savePathOverrideForLog: String? = null
        var unreadable: SaveLookup.Unreadable? = null
        val sharedRoot = if (emulatorId in PlatformSaveHandlerRegistry.UNIT_EMULATOR_IDS) {
            saveHandlerRegistry.sigil.sharedLibretroRoot(file.version, emulatorId)
        } else {
            null
        }
        if (sharedRoot != null) decision = "sigil-shared"
        val result = sharedRoot ?: discoverSavePathInternal(
            file, emulatorId, coreName, emulatorPackage,
            onDecision = { d, selectedCard, override ->
                decision = d
                selectedMemcardForLog = selectedCard
                savePathOverrideForLog = override
            },
            onSigilUnreadable = { unreadable = it }
        ) ?: libretroSigilRoot(file, emulatorId)?.also { decision = "sigil-volume" }
        SaveDebugLogger.logDiscoverPath(
            gameId = file.game.id,
            emulatorId = emulatorId,
            emulatorPackage = emulatorPackage,
            platformSlug = file.game.platformSlug,
            romPath = file.romPath,
            cachedSaveId = file.lookupId,
            selectedMemcardPath = selectedMemcardForLog,
            savePathOverride = savePathOverrideForLog,
            resultPath = result,
            decision = decision
        )
        return if (result != null) SaveLookup.Found(result) else unreadable ?: SaveLookup.Absent
    }

    private suspend fun libretroSigilRoot(file: VersionFile, emulatorId: String): String? {
        val route = saveHandlerRegistry.sigil.route(file.version, emulatorId)?.takeIf { it.libretro } ?: return null
        return route.root.takeIf { fal.isDirectory(it) }
    }

    /**
     * Three-state variant of [discoverSavePath]: distinguishes a genuinely absent save from a
     * candidate save directory that exists but cannot be listed (e.g. an emulator-locked dir).
     */
    suspend fun discoverSavePathChecked(
        file: VersionFile,
        emulatorId: String,
        coreName: String? = null,
        emulatorPackage: String? = null
    ): SaveLookup {
        val lookup = discover(file, emulatorId, coreName, emulatorPackage)
        if (lookup !is SaveLookup.Absent) return lookup
        val unreadable = findUnreadableCandidateDir(file, emulatorId, coreName, emulatorPackage)
        return if (unreadable != null) SaveLookup.Unreadable(unreadable) else SaveLookup.Absent
    }

    private suspend fun findUnreadableCandidateDir(
        file: VersionFile,
        emulatorId: String,
        coreName: String?,
        emulatorPackage: String?
    ): String? = withContext(Dispatchers.IO) {
        val platformSlug = file.game.platformSlug
        val romPath = file.romPath
        val config = emulatorPackage?.let { SavePathRegistry.getConfigForPlatformByPackage(it, platformSlug) }
            ?: SavePathRegistry.getConfigForPlatform(emulatorId, platformSlug)
            ?: return@withContext null
        val effectiveEmulatorId = config.emulatorId
        val userConfig = emulatorSaveConfigDao.getByEmulator(effectiveEmulatorId)
        val isRetroArch =
            com.nendo.argosy.data.emulator.RetroArchPathResolver.isRetroArch(effectiveEmulatorId)
        val candidates = buildList {
            perGameSaveDir(file, config)?.let { add(it) }
            besideRomDir(config, file, emulatorPackage)?.let { add(it) }
            pcsx2Cards.baseFor(config, platformSlug, emulatorPackage)?.let { add(it.cardsDir) }
            userBaseOverride(effectiveEmulatorId, platformSlug, emulatorPackage)?.let { add(it) }
            emulatorConfigDao.getSelectedMemcardForGame(file.game.id)?.let { add(it) }
            userConfig?.selectedMemcardPath?.let { add(it) }
            if (isRetroArch) {
                val req = com.nendo.argosy.data.emulator.RetroArchPathResolver.Request(
                    emulatorId = effectiveEmulatorId,
                    coreName = coreName,
                    romPath = romPath,
                )
                addAll(
                    if (coreName != null) retroArchPathResolver.resolveSaveDirectories(req)
                    else retroArchPathResolver.resolveSaveDirectoriesForPlatform(req, platformSlug)
                )
            } else if (config.usesFolderBasedSaves) {
                addAll(resolveFolderBasePaths(config, file, emulatorPackage))
            } else {
                addAll(resolveSavePaths(config, file, emulatorPackage))
            }
        }
        val unreadable = candidates.distinct().firstOrNull { isUnreadableDir(it) }
        if (unreadable != null) {
            Logger.debug(TAG, "[SaveSync] DISCOVER | Candidate save dir exists but cannot be listed | path=$unreadable, emulatorId=$effectiveEmulatorId")
        }
        unreadable
    }

    private suspend fun besideRomDir(config: SavePathConfig, file: VersionFile, emulatorPackage: String?): String? {
        val platformSlug = file.game.platformSlug
        val folder = emulatorSaveConfigRepository.besideRomDir(config, platformSlug, file.romPath)
            ?: melonDsSaveFolder.saveDirFor(config, file.romPath, emulatorPackage)
            ?: melonDsSaveFolder.appFolderOfOtherBuild(config, emulatorPackage)
                ?.takeUnless { emulatorSaveConfigRepository.hasUserSavePath(config.emulatorId, platformSlug) }
        return folder?.let { folderOfVersion(it, config, file) }
    }

    private fun folderOfVersion(folder: String, config: SavePathConfig, file: VersionFile): String =
        if (file.isMain || config.emulatorId != BUILTIN_ID) folder else VersionFolders.of(File(folder), file.variantFileId).path

    private fun isUnreadableDir(path: String): Boolean =
        fal.exists(path) && fal.isDirectory(path) && fal.listFiles(path) == null

    private suspend fun unitPrimaryIn(
        baseDir: String,
        layout: String?,
        file: VersionFile,
        romPath: String,
        emulatorId: String
    ): String? {
        if (layout == null) return null
        val game = file.game
        val contentName = ArchiveRomNaming.contentName(File(romPath), game.platformSlug, emulatorId, game.isMultiDisc)
        val resolved = saveUnitResolver.resolve(baseDir, layout, game.platformSlug, contentName, game, hash = false)
            ?: return null
        val primary = resolved.primaryPath ?: return null
        Logger.debug(TAG, "discoverSavePath: unit primary | path=$primary, members=${resolved.members.size}, shape=${resolved.unit.shape}")
        return primary
    }

    private suspend fun discoverSavePathInternal(
        file: VersionFile,
        emulatorId: String,
        coreName: String?,
        emulatorPackage: String?,
        onDecision: (String, String?, String?) -> Unit,
        onSigilUnreadable: (SaveLookup.Unreadable) -> Unit
    ): String? = withContext(Dispatchers.IO) {
        val gameTitle = file.game.title
        val platformSlug = file.game.platformSlug
        val romPath = file.romPath
        val cachedSaveId = file.lookupId
        if (emulatorId == "default" || emulatorId.isBlank()) {
            Logger.warn(TAG, "[SaveSync] DISCOVER | Invalid emulatorId='$emulatorId' | game=$gameTitle, platform=$platformSlug")
            onDecision("invalidEmulatorId", null, null)
            return@withContext null
        }

        val config = emulatorPackage?.let { SavePathRegistry.getConfigForPlatformByPackage(it, platformSlug) }
            ?: SavePathRegistry.getConfigForPlatform(emulatorId, platformSlug)
        if (config == null) {
            Logger.warn(TAG, "[SaveSync] DISCOVER | No save path config | emulatorId=$emulatorId, emulatorPackage=$emulatorPackage")
            onDecision("noConfig", null, null)
            return@withContext null
        }

        if (saveHandlerRegistry.isSigilRoutedFor(file.version, config, platformSlug, emulatorId)) {
            val sigil = saveHandlerRegistry.sigil
            val root = sigil.route(file.version, config.emulatorId)?.root
            val collected = if (root != null) sigil.collectHashes(file.version, config.emulatorId) else SigilCollect.NotRouted
            if (root != null && collected is SigilCollect.Unreadable) {
                Logger.warn(TAG, "[SaveSync] DISCOVER | Sigil could not read the save root | root=$root, reason=${collected.reason}")
                onSigilUnreadable(SaveLookup.Unreadable(root, collected.damagedFile, collected.missingSaveId))
            }
            val decision = when (collected) {
                is SigilCollect.Found -> "sigil"
                is SigilCollect.Unreadable -> "sigil+unreadable"
                else -> "sigil+none"
            }
            onDecision(decision, null, root)
            return@withContext root.takeIf { collected is SigilCollect.Found }
        }

        val saveIdNames = saveIdFileNames(config, file, emulatorPackage)
        val unitLayout = coreName?.takeIf {
            config.emulatorId in PlatformSaveHandlerRegistry.UNIT_EMULATOR_IDS &&
                !config.usesFolderBasedSaves && !config.usesGciFormat && romPath != null
        }

        val perGameDir = perGameSaveDir(file, config)
        if (perGameDir != null) {
            if (romPath != null) {
                unitPrimaryIn(perGameDir, unitLayout, file, romPath, config.emulatorId)?.let {
                    onDecision("perGame+unit", null, perGameDir)
                    return@withContext it
                }
                val savePath = findSaveByRomName(
                    perGameDir, romPath, config.saveExtensions,
                    saveIdNames + romBaseNames(romPath, file, config.emulatorId)
                )
                if (savePath != null) {
                    onDecision("perGame+romName", null, perGameDir)
                    return@withContext savePath
                }
            }
            if (!allowsTitleMatch(perGameDir, file)) {
                onDecision("perGame+sharedNoMatch", null, perGameDir)
                return@withContext null
            }
            onDecision("perGame+title", null, perGameDir)
            return@withContext findSaveByTitle(perGameDir, file, config.saveExtensions, allowsFuzzyTitle(platformSlug, emulatorId))
        }

        val effectiveEmulatorId = config.emulatorId
        val userConfig = emulatorSaveConfigDao.getByEmulator(effectiveEmulatorId)
        val isRetroArch =
            com.nendo.argosy.data.emulator.RetroArchPathResolver.isRetroArch(effectiveEmulatorId)
        val besideRomBaseDir = besideRomDir(config, file, emulatorPackage)
        val pcsx2Base = if (besideRomBaseDir == null) {
            pcsx2Cards.baseFor(config, platformSlug, emulatorPackage, cachedSaveId)
        } else {
            null
        }
        val overrideBaseDir = besideRomBaseDir
            ?: pcsx2Base?.cardsDir
            ?: userBaseOverride(effectiveEmulatorId, platformSlug, emulatorPackage)
        val savePathOverrideForLog = overrideBaseDir
        val effectiveMemcard =
            emulatorConfigDao.getSelectedMemcardForGame(file.game.id) ?: userConfig?.selectedMemcardPath
        val selectedMemcardForLog = effectiveMemcard

        if (overrideBaseDir != null && !isRetroArch) {
            if (config.usesFolderBasedSaves && (romPath != null || cachedSaveId != null)) {
                onDecision("override+folder", selectedMemcardForLog, savePathOverrideForLog)
                return@withContext discoverFolderSavePath(
                    config = config,
                    file = file,
                    emulatorPackage = emulatorPackage,
                    basePathOverride = overrideBaseDir,
                    selectedMemcardPath = effectiveMemcard,
                    activeCard = pcsx2Base?.activeCard
                )
            }
            if (config.usesGciFormat && romPath != null) {
                val gciSave = discoverGciSavePath(config, romPath, overrideBaseDir)
                if (gciSave != null) {
                    Logger.debug(TAG, "discoverSavePath: GCI save found (override) at $gciSave")
                    onDecision("override+gci", selectedMemcardForLog, savePathOverrideForLog)
                    return@withContext gciSave
                }
            }
            if (romPath != null) {
                unitPrimaryIn(overrideBaseDir, unitLayout, file, romPath, config.emulatorId)?.let {
                    onDecision("override+unit", selectedMemcardForLog, savePathOverrideForLog)
                    return@withContext it
                }
                val savePath = findSaveByRomName(
                    overrideBaseDir, romPath, config.saveExtensions,
                    saveIdNames + romBaseNames(romPath, file, config.emulatorId)
                )
                if (savePath != null) {
                    onDecision("override+romName", selectedMemcardForLog, savePathOverrideForLog)
                    return@withContext savePath
                }
            }
            if (besideRomBaseDir != null) {
                onDecision("besideRom+noMatch", selectedMemcardForLog, savePathOverrideForLog)
                return@withContext null
            }
            onDecision("override+title", selectedMemcardForLog, savePathOverrideForLog)
            return@withContext findSaveByTitle(overrideBaseDir, file, config.saveExtensions, fuzzyTitleMatch = romPath == null && allowsFuzzyTitle(platformSlug, emulatorId))
        }

        if (config.usesFolderBasedSaves && (romPath != null || cachedSaveId != null)) {
            onDecision("registry+folder", selectedMemcardForLog, savePathOverrideForLog)
            return@withContext discoverFolderSavePath(
                config = config,
                file = file,
                emulatorPackage = emulatorPackage,
                selectedMemcardPath = effectiveMemcard
            )
        }

        if (config.usesGciFormat && romPath != null) {
            val gciSave = discoverGciSavePath(config, romPath, gciBaseOverride(config, file, emulatorPackage))
            if (gciSave != null) {
                Logger.debug(TAG, "discoverSavePath: GCI save found at $gciSave")
                onDecision("gci", selectedMemcardForLog, savePathOverrideForLog)
                return@withContext gciSave
            }
        }

        if (platformSlug == "psx" && romPath != null && emulatorId == DUCKSTATION_EMULATOR_ID) {
            val psxSave = discoverPSXSavePath(config, file, romPath, emulatorPackage)
            if (psxSave != null) {
                Logger.debug(TAG, "discoverSavePath: PSX save found at $psxSave")
                onDecision("psx", selectedMemcardForLog, savePathOverrideForLog)
                return@withContext psxSave
            }
        }

        val paths = if (isRetroArch) {
            val req = com.nendo.argosy.data.emulator.RetroArchPathResolver.Request(
                emulatorId = effectiveEmulatorId,
                coreName = coreName,
                romPath = romPath,
            )
            if (coreName != null) {
                retroArchPathResolver.resolveSaveDirectories(req)
            } else {
                retroArchPathResolver.resolveSaveDirectoriesForPlatform(req, platformSlug)
            }
        } else {
            resolveSavePaths(config, file, emulatorPackage)
        }

        Logger.debug(TAG, "discoverSavePath: searching ${paths.size} paths for '$gameTitle' (romPath=$romPath)")

        if (romPath != null) {
            val unitRoots = (listOfNotNull(builtinUnitRoot(config, unitLayout, file)) + paths).distinct()
            for (basePath in unitRoots) {
                unitPrimaryIn(basePath, unitLayout, file, romPath, config.emulatorId)?.let {
                    onDecision("unit", selectedMemcardForLog, savePathOverrideForLog)
                    return@withContext it
                }
            }
            val baseNames = saveIdNames + romBaseNames(romPath, file, config.emulatorId)
            for (basePath in paths) {
                val savePath = findSaveByRomName(basePath, romPath, config.saveExtensions, baseNames)
                if (savePath != null) {
                    Logger.debug(TAG, "discoverSavePath: ROM-based match found at $savePath")
                    onDecision("byRomName", selectedMemcardForLog, savePathOverrideForLog)
                    return@withContext savePath
                }
            }
            Logger.debug(TAG, "discoverSavePath: ROM-based lookup found nothing, trying title match")
        }

        for (basePath in paths) {
            val saveFile = findSaveByTitle(basePath, file, config.saveExtensions, fuzzyTitleMatch = romPath == null && allowsFuzzyTitle(platformSlug, emulatorId))
            if (saveFile != null) {
                Logger.debug(TAG, "discoverSavePath: found save at $saveFile")
                onDecision("byTitle", selectedMemcardForLog, savePathOverrideForLog)
                return@withContext saveFile
            }
        }

        Logger.debug(TAG, "discoverSavePath: FAILED - no save found for '$gameTitle' | emulatorId=$effectiveEmulatorId, package=$emulatorPackage, core=$coreName, platformSlug=$platformSlug, romPath=$romPath, candidatePaths=${paths.size}")
        onDecision("noMatch", selectedMemcardForLog, savePathOverrideForLog)
        null
    }

    private suspend fun discoverFolderSavePath(
        config: SavePathConfig,
        file: VersionFile,
        emulatorPackage: String?,
        basePathOverride: String? = null,
        selectedMemcardPath: String? = null,
        activeCard: String? = null
    ): String? {
        val gameId = file.game.id
        val gameTitle = file.game.title
        val platformSlug = file.game.platformSlug
        val cachedSaveId = file.lookupId
        val romFile = file.romPath?.let { File(it) }
        val baseList = if (basePathOverride != null) {
            val effectivePath = if (platformSlug == "switch") {
                switchSaveHandler.resolveBasePath(
                    SavePathRegistry.getConfig(config.emulatorId)!!,
                    basePathOverride,
                    emulatorPackage
                ) ?: basePathOverride
            } else {
                saveHandlerRegistry.getFolderHandler(platformSlug)
                    ?.resolveBasePath(config, basePathOverride)
                    ?: basePathOverride
            }
            listOf(effectivePath)
        } else {
            resolveFolderBasePaths(config, file, emulatorPackage)
        }
        val leadingCards = if (platformSlug == "ps2") {
            listOfNotNull(selectedMemcardPath, activeCard?.takeIf { directoryExists(it) }).distinct()
        } else {
            emptyList()
        }
        val resolvedPaths = leadingCards + baseList.filterNot { it in leadingCards }
        val triedTitleIds = mutableSetOf<String>()
        val isSwitchPlatform = platformSlug == "switch"

        val validatedCachedSaveId = if (cachedSaveId != null && isSwitchPlatform) {
            val baseCachedSaveId = SwitchTitleIds.baseApplicationId(cachedSaveId)
            if (switchSaveHandler.isValidTitleId(baseCachedSaveId)) {
                if (file.isMain && baseCachedSaveId != cachedSaveId) {
                    rebaseStoredSwitchIds(gameId)
                }
                baseCachedSaveId
            } else {
                Logger.warn(TAG, "[SaveSync] DISCOVER | Invalid cached titleId=$cachedSaveId (doesn't start with 01), clearing")
                if (file.isMain) {
                    gameDao.updateTitleId(gameId, null)
                }
                null
            }
        } else {
            cachedSaveId
        }

        val storedGame = if (file.isMain) gameDao.getById(gameId) else file.game
        val storedSaveIdMissing = storedGame?.saveId.isNullOrBlank()
        val storedTitleIdPresent = !storedGame?.titleId.isNullOrBlank()

        if (validatedCachedSaveId != null) {
            triedTitleIds.add(validatedCachedSaveId.uppercase())
            Logger.debug(TAG, "[SaveSync] DISCOVER | Trying cached titleId=$validatedCachedSaveId")
            for (basePath in resolvedPaths) {
                val saveFolder = findSaveFolderBySaveId(basePath, validatedCachedSaveId, platformSlug, emulatorPackage, storedGame?.saveFeatures)
                if (saveFolder != null) return saveFolder
            }
            Logger.debug(TAG, "[SaveSync] DISCOVER | Cached titleId=$validatedCachedSaveId found no save")
        }

        val extractionResult = romFile?.let {
            titleIdExtractor.extractTitleIdWithSource(it, platformSlug, emulatorPackage)
        }
        if (extractionResult != null && extractionResult.saveId.uppercase() !in triedTitleIds) {
            val extractedTitleId = extractionResult.titleId
            val extractedSaveId = extractionResult.saveId
            triedTitleIds.add(extractedSaveId.uppercase())
            Logger.debug(TAG, "[SaveSync] DISCOVER | Trying extracted titleId=$extractedTitleId saveId=$extractedSaveId (fromBinary=${extractionResult.fromBinary})")

            val shouldCacheExtracted = file.isMain &&
                (validatedCachedSaveId == null || storedSaveIdMissing) &&
                (!isSwitchPlatform || switchSaveHandler.isValidTitleId(extractedTitleId))
            if (shouldCacheExtracted && storedTitleIdPresent) {
                Logger.debug(
                    TAG,
                    "[SaveSync] DISCOVER | Filling in missing saveId=$extractedSaveId for gameId=$gameId, " +
                        "leaving the established titleId and its lock alone"
                )
                gameDao.setSaveId(gameId, extractedSaveId)
            } else if (shouldCacheExtracted) {
                Logger.debug(TAG, "[SaveSync] DISCOVER | Caching extracted titleId=$extractedTitleId saveId=$extractedSaveId for gameId=$gameId, locked=${extractionResult.fromBinary}")
                gameDao.setTitleAndSaveIdWithLock(gameId, extractedTitleId, extractedSaveId, extractionResult.fromBinary)
            } else if (isSwitchPlatform && !switchSaveHandler.isValidTitleId(extractedTitleId)) {
                Logger.warn(TAG, "[SaveSync] DISCOVER | Skipping cache of invalid extracted titleId=$extractedTitleId (doesn't start with 01)")
            }

            for (basePath in resolvedPaths) {
                val saveFolder = findSaveFolderBySaveId(basePath, extractedSaveId, platformSlug, emulatorPackage, storedGame?.saveFeatures)
                if (saveFolder != null) {
                    val replacesStaleSaveId = file.isMain && !shouldCacheExtracted &&
                        extractionResult.fromBinary &&
                        !storedGame?.saveId.equals(extractedSaveId, ignoreCase = true) &&
                        (!isSwitchPlatform || switchSaveHandler.isValidTitleId(extractedSaveId))
                    if (replacesStaleSaveId) {
                        Logger.info(
                            TAG,
                            "[SaveSync] DISCOVER | Stored saveId=${storedGame?.saveId} found no save, " +
                                "extracted saveId=$extractedSaveId did; storing it for gameId=$gameId"
                        )
                        gameDao.setSaveId(gameId, extractedSaveId)
                    }
                    return saveFolder
                }
            }
        }

        val allCandidates = mutableListOf<String>()
        if (file.isMain) {
            allCandidates.addAll(
                titleDbRepository.getCachedCandidates(gameId)
                    .map { if (isSwitchPlatform) SwitchTitleIds.baseApplicationId(it) else it }
                    .distinct()
            )
            val remoteCandidates = titleDbRepository.resolveTitleIdCandidates(gameId, gameTitle, platformSlug)
            allCandidates.addAll(remoteCandidates.filter { it !in allCandidates })
        }

        data class SaveMatch(val path: String, val titleId: String, val modTime: Long)
        val matches = mutableListOf<SaveMatch>()

        for (candidate in allCandidates) {
            if (candidate.uppercase() in triedTitleIds) continue
            triedTitleIds.add(candidate.uppercase())
            Logger.debug(TAG, "[SaveSync] DISCOVER | Trying candidate titleId=$candidate")
            for (basePath in resolvedPaths) {
                val saveFolder = findSaveFolderBySaveId(basePath, candidate, platformSlug, emulatorPackage, storedGame?.saveFeatures)
                if (saveFolder != null) {
                    val modTime = findNewestFileTime(saveFolder)
                    Logger.debug(TAG, "[SaveSync] DISCOVER | Found match | titleId=$candidate, path=$saveFolder, modTime=$modTime")
                    matches.add(SaveMatch(saveFolder, candidate, modTime))
                }
            }
        }

        if (matches.isNotEmpty()) {
            val best = matches.maxByOrNull { it.modTime }!!
            Logger.debug(TAG, "[SaveSync] DISCOVER | Selected best match | titleId=${best.titleId}, path=${best.path}, modTime=${best.modTime}")
            if (!isSwitchPlatform || switchSaveHandler.isValidTitleId(best.titleId)) {
                gameDao.updateTitleId(gameId, best.titleId)
            } else {
                Logger.warn(TAG, "[SaveSync] DISCOVER | Skipping cache of invalid best match titleId=${best.titleId} (doesn't start with 01)")
            }
            return best.path
        }

        if (basePathOverride != null && PlatformDefinitions.getCanonicalSlug(platformSlug) == "psp") {
            val fallback = resolvedPaths.firstOrNull { directoryExists(it) }
            if (fallback != null) {
                Logger.debug(TAG, "[SaveSync] DISCOVER | PSP fallback to the settled parent for first-save watch | path=$fallback")
                return fallback
            }
        }

        Logger.debug(TAG, "[SaveSync] DISCOVER | No save found | title=$gameTitle, tried=${triedTitleIds.size} titleIds")
        return null
    }

    private suspend fun discoverPSXSavePath(
        config: SavePathConfig,
        file: VersionFile,
        romPath: String,
        emulatorPackage: String?
    ): String? {
        val romNameNoExt = File(romPath).nameWithoutExtension
        val resolvedPaths = SavePathRegistry.resolvePathWithPackage(config, emulatorPackage, context.filesDir.absolutePath, fal.externalStorageRoots())
        val existingFolders = resolvedPaths.filter { fal.exists(it) && fal.isDirectory(it) }

        for (basePath in existingFolders) {
            val mcdPath = "$basePath/${romNameNoExt}_1.mcd"
            if (fal.exists(mcdPath) && fal.isFile(mcdPath)) {
                Logger.debug(TAG, "[SaveSync] DISCOVER | PSX memcard found | path=$mcdPath")
                return mcdPath
            }
        }

        val owned = duckStationCardFinder.ownedCard(file, existingFolders)
        if (owned != null) {
            Logger.debug(TAG, "[SaveSync] DISCOVER | PSX memcard found by the serial its saves carry | path=$owned")
            return owned
        }

        Logger.debug(TAG, "[SaveSync] DISCOVER | PSX memcard not found | rom=$romNameNoExt")
        return null
    }

    private suspend fun constructGciSavePath(
        config: SavePathConfig,
        file: VersionFile,
        romPath: String,
        emulatorPackage: String?
    ): String? {
        val romInfo = gciSaveHandler.parseRomHeader(romPath) ?: run {
            Logger.debug(TAG, "constructSavePath: FAILED - unreadable GameCube disc header | romPath=$romPath")
            return null
        }
        val basePaths = gciBaseOverride(config, file, emulatorPackage)?.let { listOf(it) }
            ?: SavePathRegistry.preferInstalledPackage(
                SavePathRegistry.resolvePath(config, file.game.platformSlug, context.filesDir.absolutePath), emulatorPackage
            )
        val baseDir = basePaths.firstOrNull { directoryExists(it) } ?: basePaths.firstOrNull() ?: return null
        val target = com.nendo.argosy.data.emulator.GameCubeHeaderParser.buildGciPath(baseDir, romInfo.region, "${romInfo.makerCode}-${romInfo.gameId}.gci")
        File(target).parent?.let { saveArchiver.getFileForPath(it).mkdirs() }
        return target
    }

    private fun discoverGciSavePath(
        config: SavePathConfig,
        romPath: String,
        basePathOverride: String? = null
    ): String? {
        val gciPaths = gciSaveHandler.discoverAllSavePaths(config, romPath, basePathOverride)
        return gciPaths.firstOrNull()
    }

    private suspend fun rebaseStoredSwitchIds(gameId: Long) {
        val game = gameDao.getById(gameId) ?: return
        val titleId = game.titleId?.let(SwitchTitleIds::baseApplicationId)
        val saveId = game.saveId?.let(SwitchTitleIds::baseApplicationId)
        if (titleId == game.titleId && saveId == game.saveId) return
        Logger.info(
            TAG,
            "[SaveSync] DISCOVER | Rebasing stored Switch ids onto the application | gameId=$gameId, " +
                "titleId=${game.titleId}->$titleId, saveId=${game.saveId}->$saveId"
        )
        gameDao.setTitleAndSaveIdWithLock(gameId, titleId, saveId, game.titleIdLocked)
    }

    private fun findSaveFolderBySaveId(
        basePath: String,
        titleId: String,
        platformSlug: String,
        emulatorPackage: String?,
        saveFeatures: Int?
    ): String? {
        Logger.debug(TAG, "[SaveSync] DISCOVER | Scanning base path | path=$basePath, titleId=$titleId, platform=$platformSlug")

        if (platformSlug == "switch") {
            if (!directoryExists(basePath)) {
                Logger.debug(TAG, "[SaveSync] DISCOVER | Base path does not exist | path=$basePath")
                return null
            }
            return switchSaveHandler.findSaveFolderBySaveId(basePath, titleId, emulatorPackage, saveFeatures)
        }
        return saveHandlerRegistry.getFolderHandler(platformSlug)
            ?.findSaveFolderBySaveId(basePath, titleId)
    }

    /**
     * The newest write among the files of [save], looking inside any that is a folder. Null when
     * no file is named or none has a readable time.
     */
    fun newestWriteTime(save: SaveWithinRoot): Long? = save.files.maxOfOrNull { file ->
        if (fal.isDirectory(file.path)) findNewestFileTime(file.path) else fal.lastModified(file.path)
    }?.takeIf { it > 0L }

    fun findNewestFileTime(folderPath: String): Long {
        var newest = 0L
        fal.listFiles(folderPath)?.forEach { child ->
            if (child.isFile) {
                if (child.lastModified > newest) {
                    newest = child.lastModified
                }
            } else if (child.isDirectory) {
                val childNewest = findNewestFileTime(child.path)
                if (childNewest > newest) {
                    newest = childNewest
                }
            }
        }
        return newest
    }

    /**
     * The file names this platform derives from the disc's save id, empty for the platforms that
     * name a save after the rom. Resolving the id is what costs something, so the handler is asked
     * whether it needs one before any ROM is read.
     */
    private suspend fun saveIdFileNames(
        config: SavePathConfig,
        file: VersionFile,
        emulatorPackage: String?
    ): List<String> {
        val platformSlug = file.game.platformSlug
        val handler = saveHandlerRegistry.getHandler(config, platformSlug, config.emulatorId)
        if (!handler.namesSavesBySaveId) return emptyList()
        val saveId = resolveFileSaveId(file, emulatorPackage)
            ?: return emptyList()
        val names = handler.saveFileBaseNames(saveId)
        Logger.debug(TAG, "[SaveSync] DISCOVER | Save-id file names | platform=$platformSlug, saveId=$saveId, names=$names")
        return names
    }

    private suspend fun resolveFileSaveId(file: VersionFile, emulatorPackage: String?): String? {
        file.lookupId?.takeIf { it.isNotBlank() }?.let { return it }
        val romFile = file.romPath?.let { File(it) } ?: return null
        val extracted = titleIdExtractor.extractTitleIdWithSource(romFile, file.game.platformSlug, emulatorPackage)
            ?: return null

        val gameId = file.game.id
        val stored = if (file.isMain) gameDao.getById(gameId) else null
        if (file.isMain && stored?.saveId.isNullOrBlank()) {
            if (!stored?.titleId.isNullOrBlank()) {
                gameDao.setSaveId(gameId, extracted.saveId)
            } else {
                gameDao.setTitleAndSaveIdWithLock(gameId, extracted.titleId, extracted.saveId, extracted.fromBinary)
            }
        }
        return extracted.saveId
    }

    private fun romBaseNames(romPath: String, file: VersionFile, emulatorId: String): List<String> {
        val rom = File(romPath)
        if (emulatorId == BUILTIN_ID) {
            return listOf(ArchiveRomNaming.liveBaseName(rom, file.game.platformSlug, file.game.isMultiDisc))
        }
        return listOfNotNull(rom.nameWithoutExtension, ArchiveRomNaming.launchBaseName(rom))
    }

    private fun findSaveByRomName(
        basePath: String,
        romPath: String,
        extensions: List<String>,
        baseNames: List<String>
    ): String? {
        if (!fal.exists(basePath) || !fal.isDirectory(basePath)) {
            Logger.verbose(TAG) { "findSaveByRomName: dir does not exist: $basePath" }
            return null
        }

        val candidateNames = baseNames.distinct()

        Logger.verbose(TAG) {
            "findSaveByRomName: romPath=${File(romPath).name}, candidates=$candidateNames, extensions=$extensions, searchDir=$basePath"
        }

        for (candidate in candidateNames) {
            for (ext in extensions) {
                if (ext == "*") continue
                val savePath = "$basePath/$candidate.$ext"
                Logger.verbose(TAG) { "findSaveByRomName: checking $candidate.$ext -> exists=${fal.exists(savePath)}" }
                if (fal.exists(savePath) && fal.isFile(savePath)) {
                    Logger.debug(TAG, "findSaveByRomName: found $savePath")
                    return savePath
                }
            }
        }

        if (Logger.isVerbose) {
            val existingFiles = fal.listFiles(basePath)?.filter { it.isFile }?.map { it.name } ?: emptyList()
            Logger.verbose(TAG) {
                "findSaveByRomName: no match for $candidateNames in $basePath, existing files (${existingFiles.size}): ${existingFiles.take(10).joinToString()}" +
                    if (existingFiles.size > 10) "..." else ""
            }
        }

        return null
    }

    private suspend fun userBaseOverride(configId: String, platformSlug: String?, emulatorPackage: String?): String? {
        if (configId == BUILTIN_ID) return null
        return emulatorSaveConfigRepository.resolveEffectiveSavePath(configId, platformSlug, emulatorPackage)
    }

    private suspend fun builtinUnitRoot(config: SavePathConfig, unitLayout: String?, file: VersionFile): String? {
        if (unitLayout == null || config.emulatorId != BUILTIN_ID) return null
        return saveHandlerRegistry.sigil.localRoute(file.version, BUILTIN_ID)?.root
    }

    private suspend fun builtinSavesDir(config: SavePathConfig, file: VersionFile): String? =
        if (config.emulatorId == BUILTIN_ID) builtinSaveBase.forVersion(file) else null

    /**
     * The folder GameCube saves for [file] live under: the built-in emulator's launch save folder,
     * or the folder the user pointed an external emulator at; null for the emulator's packaged
     * defaults.
     */
    suspend fun gciBaseOverride(
        config: SavePathConfig,
        file: VersionFile,
        emulatorPackage: String?
    ): String? =
        builtinSavesDir(config, file)?.let { "$it/$BUILTIN_GC_SUBDIR" }
            ?: userBaseOverride(config.emulatorId, file.game.platformSlug, emulatorPackage)?.takeIf { it.isNotBlank() }

    private suspend fun resolveFolderBasePaths(
        config: SavePathConfig,
        file: VersionFile,
        emulatorPackage: String?
    ): List<String> = (
        retroArchFolderBases(config, file) +
            SavePathRegistry.resolvePathWithPackage(
                config,
                emulatorPackage,
                context.filesDir.absolutePath,
                fal.externalStorageRoots(),
                builtinSavesDir(config, file)
            )
        ).distinct()

    private suspend fun retroArchFolderBases(config: SavePathConfig, file: VersionFile): List<String> {
        val subpath = config.retroArchCoreSubpath ?: return emptyList()
        val retroArchId = RetroArchPathResolver.emulatorIdOfConfig(config.emulatorId) ?: return emptyList()
        val request = RetroArchPathResolver.Request(emulatorId = retroArchId, coreName = null, romPath = file.romPath)
        return retroArchPathResolver.resolveSaveDirectoriesForPlatform(request, file.game.platformSlug)
            .map { "${it.trimEnd('/')}/$subpath" }
    }

    private fun allowsFuzzyTitle(platformSlug: String, emulatorId: String): Boolean =
        !(platformSlug == "psx" && emulatorId == DUCKSTATION_EMULATOR_ID)

    private suspend fun findSaveByTitle(
        basePath: String,
        file: VersionFile,
        extensions: List<String>,
        fuzzyTitleMatch: Boolean
    ): String? {
        if (!file.isMain) return null
        return findSaveInPath(basePath, file.game.title, extensions, fuzzyTitleMatch, versionFiles.namesOfOtherVersions(file.game))
    }

    private fun findSaveInPath(
        basePath: String,
        gameTitle: String,
        extensions: List<String>,
        fuzzyTitleMatch: Boolean,
        namesOfOtherVersions: Set<String>
    ): String? {
        if (!fal.exists(basePath) || !fal.isDirectory(basePath)) {
            Logger.verbose(TAG) { "findSaveInPath: dir does not exist: $basePath" }
            return null
        }

        val sanitizedGameTitle = sanitizeFileName(gameTitle)
        val normalizedGameTitle = gameTitle.lowercase()

        for (ext in extensions) {
            if (ext == "*" || sanitizedGameTitle.lowercase() in namesOfOtherVersions) continue

            val directPath = "$basePath/$sanitizedGameTitle.$ext"
            Logger.verbose(TAG) { "findSaveInPath: checking exact match $directPath -> exists=${fal.exists(directPath)}" }
            if (fal.exists(directPath) && fal.isFile(directPath)) {
                Logger.debug(TAG, "findSaveInPath: exact match $directPath")
                return directPath
            }
        }

        val files = fal.listFiles(basePath) ?: return null
        for (file in files) {
            if (!file.isFile) continue
            val fileName = file.name
            val fileExt = fileName.substringAfterLast('.', "").lowercase()
            if (fileExt !in extensions && "*" !in extensions) continue

            val fileBaseName = fileName.substringBeforeLast('.').lowercase()
            if (fileBaseName in namesOfOtherVersions) continue
            if (fileBaseName == normalizedGameTitle) {
                Logger.debug(TAG, "findSaveInPath: case-insensitive match ${file.path}")
                return file.path
            }

            if (fuzzyTitleMatch &&
                (normalizedGameTitle.contains(fileBaseName) || fileBaseName.contains(normalizedGameTitle))
            ) {
                Logger.debug(TAG, "findSaveInPath: fuzzy match ${file.path}")
                return file.path
            }
        }

        Logger.verbose(TAG) { "findSaveInPath: no match for '$gameTitle' in $basePath" }
        return null
    }

    /**
     * Build the path a save should be written to, for callers that could not discover one.
     *
     * [folderShaped] says whether this particular save is a folder, defaulting to the shape the
     * platform usually produces. A platform can hold both at once - PS2 keeps folder memcards
     * beside file saves such as `.resume.p2s` - and the folder branch creates a directory at the
     * path it returns, so a file save resolved through the platform default has a directory
     * written over its target and the download that follows cannot write there.
     *
     * The override is read under `config.emulatorId`, the key discovery uses, so a multi-platform
     * emulator does not pick up the other platform's path.
     *
     * An unusable override still falls back to the packaged default. That is knowingly wrong -
     * discovery searches only the override once one exists, so the written save is invisible to
     * the next pass - but the alternative of returning null is worse today: the download path maps
     * null to `NoSaveFound`, which `SyncCoordinator` and `SaveSyncOrchestrator` drop silently, so
     * an override on an ejected card would turn every download into a permanent no-op with nothing
     * on screen. Making the refusal safe needs a result meaning "target unwritable" that the
     * coordinator surfaces; until then the visible-but-wrong path is the lesser failure.
     */
    suspend fun constructSavePath(
        file: VersionFile,
        emulatorId: String,
        coreName: String? = null,
        folderShaped: Boolean? = null,
        emulatorPackage: String? = null
    ): String? {
        val gameTitle = file.game.title
        val platformSlug = file.game.platformSlug
        val romPath = file.romPath
        val cachedSaveId = file.lookupId
        if (!file.isMain && romPath == null) return null
        val config = SavePathRegistry.getConfigForPlatform(emulatorId, platformSlug)
            ?: SavePathRegistry.getConfig(emulatorId)
            ?: run {
                Logger.debug(TAG, "constructSavePath: FAILED - no SavePathConfig | emulatorId=$emulatorId, platformSlug=$platformSlug")
                return null
            }

        if (saveHandlerRegistry.isSigilRoutedFor(file.version, config, platformSlug, emulatorId)) {
            return saveHandlerRegistry.sigil.route(file.version, config.emulatorId)?.root
        }

        if (platformSlug == "switch" && (folderShaped ?: config.usesFolderBasedSaves)) {
            return constructFolderSavePathWithOverride(file, emulatorId, emulatorPackage)
        }

        val saveIdNames = saveIdFileNames(config, file, emulatorPackage = null)

        if (config.usesGciFormat && romPath != null) {
            return constructGciSavePath(config, file, romPath, emulatorPackage)
        }

        val perGameDir = perGameSaveDir(file, config)
        if (perGameDir != null && (directoryExists(perGameDir) || saveArchiver.getFileForPath(perGameDir).mkdirs())) {
            val extension = config.saveExtensions.firstOrNull { it != "*" } ?: "sav"
            val baseName = saveIdNames.firstOrNull()
                ?: romPath?.let { romBaseNames(it, file, config.emulatorId).first() }
                ?: sanitizeFileName(gameTitle)
            return "$perGameDir/$baseName.$extension"
        }

        if (com.nendo.argosy.data.emulator.RetroArchPathResolver.isRetroArch(emulatorId)) {
            return constructRetroArchSavePath(emulatorId, gameTitle, platformSlug, romPath, coreName)
        }

        val besideRomDir = besideRomDir(config, file, emulatorPackage)
        val pcsx2Base = if (besideRomDir == null && (folderShaped ?: config.usesFolderBasedSaves) && cachedSaveId != null) {
            pcsx2Cards.baseFor(config, platformSlug, emulatorPackage, cachedSaveId)
        } else {
            null
        }
        if (pcsx2Base != null && cachedSaveId != null) {
            val selected = selectedMemcard(file.game.id, config.emulatorId)
            return pcsx2Cards.targetCard(pcsx2Base, selected, cachedSaveId, saveHandlerRegistry.getFolderHandler(platformSlug))
                ?.also { saveArchiver.getFileForPath(it).mkdirs() }
        }
        val overridePath = besideRomDir ?: userBaseOverride(config.emulatorId, platformSlug, emulatorPackage)
        val baseDir = if (overridePath != null) {
            if (directoryExists(overridePath) || saveArchiver.getFileForPath(overridePath).mkdirs()) {
                overridePath
            } else {
                Logger.warn(
                    TAG,
                    "constructSavePath: override unusable, falling back to the packaged default | " +
                        "path=$overridePath"
                )
                null
            }
        } else {
            null
        } ?: run {
            val resolvedPaths = SavePathRegistry.preferInstalledPackage(
                resolveSavePaths(config, file, emulatorPackage), emulatorPackage
            )
            if (resolvedPaths.isEmpty()) {
                Logger.debug(TAG, "constructSavePath: FAILED - no candidate paths | emulatorId=$emulatorId, platformSlug=$platformSlug, configEmulatorId=${config.emulatorId}")
            }
            resolvedPaths.firstOrNull { directoryExists(it) }
                ?: resolvedPaths.firstOrNull()
        } ?: return null

        if (besideRomDir != null && romPath != null && !config.usesFolderBasedSaves) {
            val extension = config.saveExtensions.firstOrNull { it != "*" } ?: "sav"
            val baseName = saveIdNames.firstOrNull() ?: romBaseNames(romPath, file, config.emulatorId).first()
            return "$baseDir/$baseName.$extension"
        }

        if ((folderShaped ?: config.usesFolderBasedSaves) && cachedSaveId != null) {
            saveHandlerRegistry.getFolderHandler(platformSlug)?.constructSavePath(baseDir, cachedSaveId)?.let {
                saveArchiver.getFileForPath(it).mkdirs()
                return it
            }
        }

        if (platformSlug == "psx" && romPath != null && emulatorId == DUCKSTATION_EMULATOR_ID) {
            val romNameNoExt = File(romPath).nameWithoutExtension
            return "$baseDir/${romNameNoExt}_1.mcd"
        }

        val extension = config.saveExtensions.firstOrNull { it != "*" } ?: "sav"
        val baseName = saveIdNames.firstOrNull()
            ?: romPath?.let { romBaseNames(it, file, config.emulatorId).first() }
            ?: sanitizeFileName(gameTitle)
        val fileName = "$baseName.$extension"

        return "$baseDir/$fileName"
    }

    private suspend fun constructRetroArchSavePath(
        emulatorId: String,
        gameTitle: String,
        platformSlug: String,
        romPath: String?,
        preferredCore: String? = null
    ): String? {
        val raConfig = retroArchConfigParser.parse(
            com.nendo.argosy.data.emulator.RetroArchPathResolver.packageForEmulatorId(emulatorId)
        )
        val resolvedCore = preferredCore
            ?: SavePathRegistry.getRetroArchCore(platformSlug, raConfig?.lastLoadedCore)
            ?: run {
                Logger.debug(TAG, "constructRetroArchSavePath: FAILED - no core for platform | emulatorId=$emulatorId, platformSlug=$platformSlug, raLastLoaded=${raConfig?.lastLoadedCore}")
                return null
            }
        val saveConfig = SavePathRegistry.getConfig(emulatorId) ?: run {
            Logger.debug(TAG, "constructRetroArchSavePath: FAILED - no SavePathConfig for emulatorId=$emulatorId")
            return null
        }
        val extension = saveConfig.saveExtensions.firstOrNull() ?: "srm"

        val req = com.nendo.argosy.data.emulator.RetroArchPathResolver.Request(
            emulatorId = emulatorId,
            coreName = resolvedCore,
            romPath = romPath,
        )
        val dirs = retroArchPathResolver.resolveSaveDirectories(req)
        val baseDir = dirs.firstOrNull { directoryExists(it) } ?: dirs.firstOrNull() ?: run {
            Logger.debug(TAG, "constructRetroArchSavePath: FAILED - no save directories | emulatorId=$emulatorId, core=$resolvedCore, platformSlug=$platformSlug, romPath=$romPath")
            return null
        }

        val fileName = buildRetroArchFileName(gameTitle, romPath, extension)
        return "$baseDir/$fileName"
    }

    private fun buildRetroArchFileName(gameTitle: String, romPath: String?, extension: String): String {
        if (romPath != null) {
            val romFile = File(romPath)
            val romName = romFile.nameWithoutExtension
            val isZipContainer = romFile.extension.equals("zip", ignoreCase = true)
            val result = "$romName.$extension"

            Logger.verbose(TAG) {
                "buildRetroArchFileName: romPath=${romFile.name}, derived=$result, isZip=$isZipContainer"
            }

            if (isZipContainer) {
                Logger.verbose(TAG) {
                    "buildRetroArchFileName: WARNING - using ZIP container name '$romName', but RetroArch may use inner ROM filename for saves"
                }
            }

            return result
        }

        val sanitized = gameTitle
            .replace(Regex("[^a-zA-Z0-9\\s]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
        val result = "$sanitized.$extension"
        Logger.verbose(TAG) { "buildRetroArchFileName: no romPath, using sanitized title -> $result" }
        return result
    }

    suspend fun constructFolderSavePathWithOverride(
        file: VersionFile,
        emulatorId: String,
        emulatorPackage: String? = null
    ): String? {
        val gameId = file.game.id
        val platformSlug = file.game.platformSlug
        val config = SavePathRegistry.getConfigForPlatform(emulatorId, platformSlug) ?: return null
        if (!config.usesFolderBasedSaves) return null

        val userConfig = emulatorSaveConfigDao.getByEmulator(config.emulatorId)
        val basePathOverride = userBaseOverride(config.emulatorId, platformSlug, emulatorPackage)
        val selectedMemcard =
            (emulatorConfigDao.getSelectedMemcardForGame(gameId) ?: userConfig?.selectedMemcardPath)
                ?.takeIf { directoryExists(it) }

        val pcsx2Base = if (platformSlug == "switch") null else pcsx2Cards.baseFor(config, platformSlug, emulatorPackage)
        val baseDir = (if (platformSlug == "switch") {
            switchSaveHandler.resolveBasePath(config, basePathOverride, emulatorPackage)
        } else if (pcsx2Base != null) {
            selectedMemcard ?: pcsx2Base.cardsDir
        } else {
            val folderHandler = saveHandlerRegistry.getFolderHandler(platformSlug)
            val packaged = SavePathRegistry.preferInstalledPackage(
                resolveFolderBasePaths(config, file, emulatorPackage), emulatorPackage
            )
            selectedMemcard
                ?: basePathOverride?.let { folderHandler?.resolveBasePath(config, it) ?: it }
                ?: retroArchFolderBases(config, file).firstOrNull { directoryExists(it) }
                ?: folderHandler?.resolveBasePath(config, null)
                ?: packaged.firstOrNull { directoryExists(it) }
                ?: packaged.firstOrNull()
        }) ?: return null

        if (!directoryExists(baseDir)) {
            Logger.debug(TAG, "[SaveSync] CONSTRUCT | Base dir does not exist | path=$baseDir")
            return null
        }

        val titleId = file.lookupId
            ?: file.romPath?.let { titleIdExtractor.extractTitleId(File(it), platformSlug, emulatorPackage) }
            ?: if (file.isMain) titleDbRepository.resolveTitleId(gameId, file.game.title, platformSlug) else null

        if (titleId == null) {
            Logger.debug(TAG, "[SaveSync] CONSTRUCT | Cannot determine titleId | gameId=$gameId")
            return null
        }

        Logger.debug(TAG, "[SaveSync] CONSTRUCT | Building path | baseDir=$baseDir, titleId=$titleId, platform=$platformSlug")

        if (platformSlug == "switch") {
            return switchSaveHandler.constructSavePath(baseDir, titleId, emulatorPackage, storedFeaturesOf(file))
        }
        val folderHandler = saveHandlerRegistry.getFolderHandler(platformSlug)
        if (pcsx2Base != null) {
            val gameBase = pcsx2Cards.baseFor(config, platformSlug, emulatorPackage, titleId) ?: pcsx2Base
            return pcsx2Cards.targetCard(gameBase, selectedMemcard, titleId, folderHandler)
        }
        return folderHandler?.constructSavePath(baseDir, titleId)
    }

    private suspend fun storedFeaturesOf(file: VersionFile): Int? =
        if (file.isMain) gameDao.getById(file.game.id)?.saveFeatures else file.game.saveFeatures

    /**
     * Whether [path], a save path stored for [file], lies outside the folder memory cards a
     * standalone PCSX2-family emulator uses now. False for every other emulator and for a game
     * whose saves travel as Sigil units.
     */
    suspend fun isOffLegacyPcsx2Cards(
        file: VersionFile,
        emulatorId: String,
        emulatorPackage: String?,
        path: String
    ): Boolean {
        val platformSlug = file.game.platformSlug
        val config = emulatorPackage?.let { SavePathRegistry.getConfigForPlatformByPackage(it, platformSlug) }
            ?: SavePathRegistry.getConfigForPlatform(emulatorId, platformSlug)
            ?: return false
        if (saveHandlerRegistry.isSigilRoutedFor(file.version, config, platformSlug, emulatorId)) return false
        val base = pcsx2Cards.baseFor(config, platformSlug, emulatorPackage) ?: return false
        val off = !pcsx2Cards.holds(base, selectedMemcard(file.game.id, config.emulatorId), path)
        if (off) {
            Logger.info(TAG, "[SaveSync] PS2 | stored save path is not on the emulator's cards, re-resolving | path=$path, cards=${base.cardsDir}")
        }
        return off
    }

    private suspend fun selectedMemcard(gameId: Long, configId: String): String? =
        (emulatorConfigDao.getSelectedMemcardForGame(gameId)
            ?: emulatorSaveConfigDao.getByEmulator(configId)?.selectedMemcardPath)
            ?.takeIf { it.isNotBlank() }

    /**
     * The folders to watch while [file], of a Switch game, runs: its account and device save
     * folders, those it keeps, found from [savePath] when that is one of them, else from where
     * its save would be placed. Empty when neither can be worked out.
     */
    suspend fun switchWatchFolders(
        file: VersionFile,
        savePath: String?,
        emulatorId: String,
        emulatorPackage: String?
    ): List<String> {
        val saveFolder = savePath?.takeIf { switchSaveHandler.foldersOf(it, emulatorPackage) != null }
            ?: constructFolderSavePathWithOverride(file, emulatorId, emulatorPackage)
            ?: return emptyList()
        return switchSaveHandler.watchFolders(saveFolder, emulatorPackage, storedFeaturesOf(file))
    }

    /**
     * The folders to watch while [file] runs when its platform's folder layout names narrower
     * ones than [savePath], found from where its save would be placed when [savePath] is null.
     * Empty when the layout names none or no save id is known.
     */
    suspend fun folderWatchFolders(
        file: VersionFile,
        savePath: String?,
        emulatorId: String,
        emulatorPackage: String?
    ): List<String> {
        val platformSlug = file.game.platformSlug
        val saveId = file.lookupId ?: return emptyList()
        val handler = saveHandlerRegistry.getFolderHandler(platformSlug) ?: return emptyList()
        val config = SavePathRegistry.getConfigForPlatform(emulatorId, platformSlug) ?: return emptyList()
        val path = savePath
            ?: constructFolderSavePathWithOverride(file, emulatorId, emulatorPackage)
            ?: return emptyList()
        return handler.watchFolders(path, saveId, config)
    }

    suspend fun resolveSwitchSaveTargetPath(
        zipFile: File,
        config: SavePathConfig,
        emulatorPackage: String?
    ): String? {
        val basePathOverride = emulatorSaveConfigRepository.resolveEffectiveSavePath(config.emulatorId, "switch", emulatorPackage)
        return switchSaveHandler.resolveSaveTargetPath(zipFile, config, emulatorPackage, basePathOverride)
    }

    private suspend fun allowsTitleMatch(perGameDir: String, file: VersionFile): Boolean {
        val romPath = file.romPath
        if (romPath != null && File(romPath).parent == File(perGameDir).path) return false
        return emulatorConfigDao.countOtherGamesWithSavePath(file.game.id, perGameDir) == 0
    }

    private suspend fun perGameSaveDir(file: VersionFile, config: SavePathConfig): String? {
        if (!SavePathRegistry.supportsPerGameSavePath(config, file.game.platformSlug)) return null
        return emulatorConfigDao.getSavePathForGame(file.game.id)?.takeIf { it.isNotBlank() }
            ?.let { folderOfVersion(it, config, file) }
    }

    private suspend fun resolveSavePaths(
        config: SavePathConfig,
        file: VersionFile,
        emulatorPackage: String?
    ): List<String> {
        val filesDir = if (config.usesInternalStorage) context.filesDir.absolutePath else null
        if (config.usesPackageTemplate) {
            return SavePathRegistry.resolvePathWithPackage(
                config,
                emulatorPackage,
                filesDir,
                fal.externalStorageRoots(),
                builtinSavesDir(config, file)
            )
        }
        return SavePathRegistry.resolvePath(
            config,
            file.game.platformSlug,
            filesDir,
            fal.externalStorageRoots(),
            builtinSavesDir(config, file)
        )
    }

    private fun directoryExists(path: String): Boolean = fal.exists(path) && fal.isDirectory(path)

    private fun sanitizeFileName(name: String): String = name
        .replace(Regex("[/\\\\:*?\"<>|]"), "_")
        .replace(Regex("\\s+"), " ")
        .trim()
}
