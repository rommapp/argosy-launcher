package com.nendo.argosy.data.emulator

import android.app.ActivityManager
import android.content.ClipData
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.content.FileProvider
import com.nendo.argosy.data.download.ZipExtractor
import com.nendo.argosy.data.emulator.savepath.SavePathRequest
import com.nendo.argosy.data.local.dao.GameFileDao
import com.nendo.argosy.data.storage.RomPathOwners
import com.nendo.argosy.data.storage.StorageAttributionRepository
import com.nendo.argosy.data.storage.StorageCategory
import com.nendo.argosy.data.storage.StoragePathUtils
import com.nendo.argosy.data.storage.StorageVolumeHealth
import com.nendo.argosy.data.launcher.GameNativeLauncher
import com.nendo.argosy.data.launcher.SteamInstallReports
import com.nendo.argosy.data.launcher.SteamLaunchers
import com.nendo.argosy.data.launcher.StoreInstallReport
import com.nendo.argosy.data.launcher.StoreLauncher
import com.nendo.argosy.data.launcher.StorePlatform
import com.nendo.argosy.data.local.dao.EmulatorConfigDao
import com.nendo.argosy.data.local.dao.EmulatorLaunchArgsDao
import com.nendo.argosy.data.local.entity.EmulatorLaunchArgsEntity
import com.nendo.argosy.data.repository.BiosRepository
import com.nendo.argosy.libretro.LibretroActivity
import com.nendo.argosy.libretro.LibretroCoreManager
import com.nendo.argosy.libretro.LibretroCoreRegistry
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.PlatformDao
import com.nendo.argosy.data.local.dao.GameDiscDao
import com.nendo.argosy.data.preferences.UserPreferencesRepository
import com.nendo.argosy.libretro.coreoptions.CoreOptionResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import com.nendo.argosy.data.local.entity.GameDiscEntity
import com.nendo.argosy.data.platform.PlatformDefinitions
import com.nendo.argosy.data.platform.PlatformFolderResolver
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.model.VariantCategory
import com.nendo.argosy.util.LogSanitizer
import com.nendo.argosy.util.Logger
import com.nendo.argosy.domain.model.LaunchStep
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "GameLauncher"
private val PACKAGE_NAME = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+$")
internal const val EXTRA_ALREADY_LAUNCHED = "argosy.already_launched"
private val DISC_TAG_REGEX = Regex("\\(Disc \\d+\\)", RegexOption.IGNORE_CASE)
private val DISC_NUMBER_REGEX = Regex("\\d+")

data class DiscOption(
    val fileName: String,
    val filePath: String,
    val discNumber: Int
)

sealed class LaunchResult {
    /**
     * @property variantFileId the `game_files` row that launched in place of the primary rom; null
     * when the primary rom launched, whichever variant the caller requested.
     * @property session the external play session the caller starts once the game's window has
     * been requested; null when no session is owed to the caller.
     */
    data class Success(
        val intent: Intent,
        val discId: Long? = null,
        val alreadyLaunched: Boolean = false,
        val inProcess: Boolean = false,
        val variantFileId: Long? = null,
        val session: ExternalSessionStart? = null
    ) : LaunchResult()
    data class SelectDisc(val gameId: Long, val discs: List<DiscOption>) : LaunchResult()
    data class SelectVariant(val gameId: Long, val variants: List<VariantOption>) : LaunchResult()
    data class SelectMemcard(
        val gameId: Long,
        val emulatorId: String,
        val platformName: String,
        val cards: List<com.nendo.argosy.data.sync.platform.MemcardInfo>
    ) : LaunchResult()
    data class NoEmulator(val platformSlug: String) : LaunchResult()
    /**
     * @property needsOriginal the game has only its native build, which the resolved emulator
     * cannot play; its original dump is needed.
     */
    data class NoRomFile(val gamePath: String?, val needsOriginal: Boolean = false) : LaunchResult()
    data class NoSteamLauncher(
        val launcherPackage: String,
        val reason: Reason = Reason.CONFIGURED_MISSING
    ) : LaunchResult() {
        enum class Reason { CONFIGURED_MISSING, NONE_INSTALLED, NO_REPORTED_REPLACEMENT, UPDATING }
    }
    data class NoAndroidApp(val packageName: String) : LaunchResult()
    data class NoCore(val platformSlug: String, val reason: String? = null) : LaunchResult()
    data class MissingDiscs(val missingDiscNumbers: List<Int>) : LaunchResult()
    /**
     * The built-in core cannot start without firmware the system directory lacks. [missingFileGroups]
     * lists each unmet requirement as the file names that would satisfy it, any one of a group
     * being enough; [missingFolder] names a folder under the system directory that holds no file
     * when the core accepts any file name there.
     */
    data class MissingBios(
        val platformSlug: String,
        val platformName: String,
        val missingFileGroups: List<List<String>>,
        val missingFolder: String?
    ) : LaunchResult()
    data class NoScummVMGameId(val gameName: String) : LaunchResult()
    data class Error(val message: String) : LaunchResult()
    data object Cancelled : LaunchResult()
}

@Singleton
class GameLauncher @Inject constructor(
    @ApplicationContext private val context: Context,
    private val gameDao: GameDao,
    private val overlayWriter: com.nendo.argosy.data.repository.GameUserOverlayWriter,
    private val platformDao: PlatformDao,
    private val gameDiscDao: GameDiscDao,
    private val emulatorConfigDao: EmulatorConfigDao,
    private val emulatorLaunchArgsDao: EmulatorLaunchArgsDao,
    private val variantResolver: VariantResolver,
    private val platformLibretroSettingsDao: com.nendo.argosy.data.local.dao.PlatformLibretroSettingsDao,
    private val emulatorDetector: EmulatorDetector,
    private val builtinCoreResolver: BuiltinCoreResolver,
    private val m3uManager: M3uManager,
    private val libretroCoreMgr: LibretroCoreManager,
    private val biosRepository: BiosRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val coreOptionResolver: CoreOptionResolver,
    private val builtinGraphicsResolver: BuiltinGraphicsResolver,
    private val coreSystemDataManager: CoreSystemDataManager,
    private val gameFileDao: GameFileDao,
    private val emulatorSaveConfigRepository: com.nendo.argosy.data.repository.EmulatorSaveConfigRepository,
    private val savePathAuthority: com.nendo.argosy.data.emulator.savepath.SavePathAuthority,
    private val saveHandlerRegistry: com.nendo.argosy.data.sync.platform.PlatformSaveHandlerRegistry,
    private val libretroStatePathResolver: LibretroStatePathResolver,
    private val builtinSaveBase: BuiltinSaveBase,
    private val notificationManager: com.nendo.argosy.core.notification.NotificationManager,
    private val attributionRepository: StorageAttributionRepository,
    private val accountSwitchMarkerStore: com.nendo.argosy.data.preferences.AccountSwitchMarkerStore,
    private val extContentOrganizer: com.nendo.argosy.data.download.ExtContentOrganizer,
    private val baseRomFileResolver: BaseRomFileResolver,
    private val platformFolderResolver: PlatformFolderResolver,
    private val dreamcastVmuMigrator: DreamcastVmuMigrator,
    private val volumeHealth: StorageVolumeHealth,
    private val launchProgressTracker: LaunchProgressTracker,
    private val steamInstallReports: SteamInstallReports,
    private val appsRepository: com.nendo.argosy.data.repository.AppsRepository,
    private val emulatorResolver: EmulatorResolver,
    private val keepAlivePolicy: com.nendo.argosy.data.emulator.background.KeepAlivePolicy,
    private val emulatorEditLocks: com.nendo.argosy.data.emulator.config.EmulatorEditLocks,
    private val peanutsBuilds: dagger.Lazy<PeanutsBuilds>,
    private val steamSaveBackups: dagger.Lazy<com.nendo.argosy.data.sync.steam.SteamSaveBackupTriggers>,
    private val retroArchConfigParser: RetroArchConfigParser
) {
    private val shellAmAvailable: Boolean by lazy {
        try {
            val p = ProcessBuilder("sh", "-c", "/system/bin/am").redirectErrorStream(true).start()
            p.inputStream.readBytes()
            p.waitFor() != 255
        } catch (_: Exception) {
            false
        }
    }

    @Volatile
    private var shellLaunchRejected: Boolean = false

    @Volatile
    private var lastCoreDownloadError: String? = null

    /**
     * Resolving a launch reads and rewrites the disk - it walks rom folders, extracts archives,
     * reorganises add-on content and shells out - so it owns the move off the main thread rather
     * than trusting whichever scope called it. Every caller is a ViewModel coroutine, and those run
     * on the main dispatcher: left here, the work freezes the UI for as long as it takes and the
     * launch overlay drawn over it cannot paint.
     */
    suspend fun launch(
        gameId: Long,
        discId: Long? = null,
        forResume: Boolean = false,
        selectedDiscPath: String? = null,
        variantFileId: Long? = null,
        skipVariantPrompt: Boolean = false,
        allowVariantPrompt: Boolean = true,
        prefetchedGame: GameEntity? = null
    ): LaunchResult = withContext(Dispatchers.IO) {
        launchInternal(
            gameId = gameId,
            discId = discId,
            forResume = forResume,
            selectedDiscPath = selectedDiscPath,
            variantFileId = variantFileId,
            skipVariantPrompt = skipVariantPrompt,
            allowVariantPrompt = allowVariantPrompt,
            prefetchedGame = prefetchedGame
        )
    }

    private suspend fun launchInternal(
        gameId: Long,
        discId: Long?,
        forResume: Boolean,
        selectedDiscPath: String?,
        variantFileId: Long?,
        skipVariantPrompt: Boolean,
        allowVariantPrompt: Boolean,
        prefetchedGame: GameEntity?
    ): LaunchResult {
        Logger.debug(TAG, "launch() called: gameId=$gameId, discId=$discId, forResume=$forResume, variantFileId=$variantFileId, skipVariantPrompt=$skipVariantPrompt")

        if (accountSwitchMarkerStore.isSwitching()) {
            Logger.warn(TAG, "launch() refused: an account switch is in progress")
            return LaunchResult.Error("Finishing the account switch - try again in a moment")
        }

        val game = prefetchedGame ?: gameDao.getById(gameId)
            ?: return LaunchResult.Error("Game not found").also {
                Logger.warn(TAG, "launch() failed: game not found for id=$gameId")
            }

        Logger.debug(TAG, "Launching: platform=${game.platformId}, source=${game.source}, multiDisc=${game.isMultiDisc}")

        if (game.source == GameSource.STEAM) {
            return launchSteamGame(game)
        }

        StoreLauncher.forSource(game.source)?.let { owner ->
            return launchStoreGame(game, owner)
        }

        if (game.source == GameSource.ANDROID_APP || game.platformSlug == "android") {
            return launchAndroidApp(game)
        }

        peanutsEmulatorFor(game)?.let { return launchPeanuts(game, it, forResume) }

        nativeBuildToLaunch(game)?.let { build ->
            return launchResolvedRom(
                game = game,
                initialRomFile = build,
                forResume = forResume,
                selectedDiscPath = null,
                variantFileId = null,
            )
        }

        if (variantFileId == null && !skipVariantPrompt && allowVariantPrompt) {
            val options = variantResolver.getVariantOptions(game)
            if (options != null) {
                return LaunchResult.SelectVariant(gameId, options)
            }
        }

        if (variantFileId == null && skipVariantPrompt &&
            (game.activeVariantFileId != null || game.lastPlayedFileId != null)) {
            gameDao.updateActiveVariantFileId(game.id, null)
            gameDao.updateLastPlayedFileId(game.id, null)
        }

        if (variantFileId != null) {
            val variantFile = gameFileDao.getById(variantFileId)?.takeIf { it.isLaunchableVariantOf(game) }
            if (variantFile != null) {
                val result = launchVariantFile(game, variantFile, forResume)
                if (result is LaunchResult.Success) {
                    gameDao.updateLastPlayedFileId(game.id, variantFileId)
                }
                return result
            }
            Logger.info(TAG, "launch: file $variantFileId is not a launchable variant of gameId=$gameId; launching the primary rom")
        }

        val multiDiscGame = backfillDiscModel(game)
        if (multiDiscGame.isMultiDisc) {
            return launchMultiDiscGame(multiDiscGame, discId, forResume)
        }

        val romPath = game.localPath
            ?: return LaunchResult.NoRomFile(null).also {
                Logger.warn(TAG, "launch() failed: no local path for game")
            }

        Logger.debug(TAG, "launch: gameId=$gameId, localPath=$romPath")

        var romFile = File(romPath)
        if (!romFile.exists()) {
            if (volumeHealth.newProbe().isGenuinelyAbsent(romPath)) {
                if (game.source == GameSource.LOCAL_ONLY) {
                    gameDao.setLocalFilePresent(listOf(game.id), present = false)
                } else {
                    gameDao.clearLocalPath(game.id)
                }
                return LaunchResult.NoRomFile(romPath).also {
                    Logger.warn(TAG, "launch() failed: ROM file missing for ${romFile.name}, fullPath=$romPath")
                }
            }
            return LaunchResult.NoRomFile(romPath).also {
                Logger.warn(TAG, "launch() failed: ROM unreachable on an unreadable volume; kept localPath for ${romFile.name}, fullPath=$romPath")
            }
        }

        romFile = baseRomFileResolver.resolve(game, romFile)

        return launchResolvedRom(
            game = game,
            initialRomFile = romFile,
            forResume = forResume,
            selectedDiscPath = selectedDiscPath,
            variantFileId = null,
        )
    }

    private suspend fun launchResolvedRom(
        game: GameEntity,
        initialRomFile: File,
        forResume: Boolean,
        selectedDiscPath: String?,
        variantFileId: Long?,
    ): LaunchResult {
        val gameId = game.id
        val cacheKey = variantFileId?.let { variantCacheKey(it) } ?: PRIMARY_CACHE_KEY
        val isPrimary = variantFileId == null
        var romFile = initialRomFile

        val emulator = resolveEmulator(game)
            ?: return LaunchResult.NoEmulator(game.platformSlug).also {
                Logger.warn(TAG, "launch() failed: no emulator found for platform=${game.platformSlug}")
            }

        Logger.debug(TAG, "Emulator resolved: ${emulator.displayName} (${emulator.packageName})")

        if (needsOriginalFor(game, romFile, emulator)) {
            Logger.warn(TAG, "launch() refused: ${romFile.name} is a native build ${emulator.displayName} cannot play")
            return LaunchResult.NoRomFile(romFile.absolutePath, needsOriginal = true)
        }

        if (emulator.id == "gamenative" && game.platformSlug != "steam") {
            return launchGameNativeCustomGame(game, romFile, forResume)
        }

        ps2MemcardGate(gameId, game, emulator)?.let { return it }

        biosGate(game, emulator)?.let { return it }
        if (!emulator.launchConfig.isInProcess) placeMissingBios(game, emulator)

        consolidateExtContent(game, emulator)?.let { romFile = it }

        if (emulator.launchConfig.isInProcess) {
            romFile = extractArchiveIfNeeded(romFile, game, cacheKey)
        }

        var builtInDiscM3u: String? = null
        if (emulator.launchConfig.isInProcess && romFile.extension.equals("m3u", ignoreCase = true)) {
            romFile = repairedPlaylistOr(game, romFile)
            val firstDisc = if (selectedDiscPath != null) File(selectedDiscPath) else M3uManager.parseFirstDisc(romFile)
            if (firstDisc != null && firstDisc.exists()) {
                Logger.info(TAG, "Built-in: loading disc ${firstDisc.name} directly instead of m3u ${romFile.name}")
                builtInDiscM3u = romFile.absolutePath
                romFile = firstDisc
            } else {
                romFile = validateAndResolveLaunchFile(game, romFile)
            }
        } else if (romFile.extension.lowercase() == "m3u" && !M3uManager.supportsM3u(game.platformSlug)) {
            val discFiles = M3uManager.parseAllDiscs(romFile)
            if (discFiles.size > 1 && selectedDiscPath == null) {
                val discOptions = discFiles.mapIndexed { index, file ->
                    DiscOption(
                        fileName = file.name,
                        filePath = file.absolutePath,
                        discNumber = index + 1
                    )
                }
                Logger.info(TAG, "${game.platformSlug} has ${discFiles.size} discs in m3u - prompting for selection")
                return LaunchResult.SelectDisc(gameId, discOptions)
            }
            romFile = if (selectedDiscPath != null) {
                File(selectedDiscPath).also {
                    Logger.info(TAG, "Using selected disc: ${it.name}")
                }
            } else {
                val onlyEntry = discFiles.singleOrNull()
                if (onlyEntry != null && isPrimary && repointUnlessOwned(game, onlyEntry)) {
                    Logger.info(
                        TAG,
                        "resolveLaunchFile: ${romFile.name} names one existing file; " +
                            "pointed ${game.title} at ${onlyEntry.name}"
                    )
                }
                onlyEntry
                    ?: discFiles.firstOrNull()
                    ?: return LaunchResult.NoRomFile(romFile.absolutePath).also {
                        Logger.warn(
                            TAG,
                            "launch() failed: ${romFile.name} lists no file that exists, and " +
                                "${game.platformSlug} cannot boot a playlist"
                        )
                    }
            }
        } else if (isPrimary) {
            romFile = validateAndResolveLaunchFile(game, romFile)
        }

        val intent = buildIntent(emulator, romFile, game, forResume, variantFileId, builtInDiscM3u)
            ?: return when (emulator.launchConfig) {
                is LaunchConfig.RetroArch, is LaunchConfig.BuiltIn -> {
                    LaunchResult.NoCore(game.platformSlug, lastCoreDownloadError).also {
                        Logger.warn(TAG, "launch() failed: no core for platform=${game.platformSlug}")
                    }
                }
                is LaunchConfig.ScummVM -> {
                    LaunchResult.NoScummVMGameId(game.title).also {
                        Logger.warn(TAG, "launch() failed: no .scummvm file for game=${game.title}")
                    }
                }
                else -> {
                    LaunchResult.Error("Failed to launch ${emulator.displayName}").also {
                        Logger.error(TAG, "launch() failed: could not build or execute intent for ${emulator.displayName}")
                    }
                }
            }

        if (!forResume) {
            overlayWriter.recordPlayStart(gameId, Instant.now())
        }

        Logger.info(TAG, buildString {
            append("[Launch] ${romFile.name} via ${emulator.displayName}")
            append(" | gameId=$gameId")
            append(" | platform=${game.platformSlug}")
            append(" | size=${romFile.length()}b")
            append(" | ext=${romFile.extension}")
            if (emulator.launchConfig.isCoreSelectable) {
                append(" | config=${emulator.launchConfig::class.simpleName}")
            }
        })
        val alreadyLaunched = intent.getBooleanExtra(EXTRA_ALREADY_LAUNCHED, false)
        return LaunchResult.Success(
            intent,
            alreadyLaunched = alreadyLaunched,
            inProcess = emulator.launchConfig.isInProcess,
            variantFileId = variantFileId
        )
    }

    private suspend fun launchVariantFile(game: GameEntity, variant: com.nendo.argosy.data.local.entity.GameFileEntity, forResume: Boolean): LaunchResult {
        val variantPath = variant.localPath
            ?: return LaunchResult.NoRomFile(null)
        val variantFile = File(variantPath)
        if (!variantFile.exists()) return LaunchResult.NoRomFile(variantPath)

        if (variant.isMultiDisc) {
            val m3u = variant.m3uPath?.let { File(it) }
            if (m3u != null && m3u.exists()) {
                val emulator = resolveEmulator(game) ?: return LaunchResult.NoEmulator(game.platformSlug)
                val intent = buildIntent(emulator, m3u, game, forResume, variant.id) ?: return LaunchResult.NoCore(game.platformSlug, lastCoreDownloadError)
                overlayWriter.recordPlayStart(game.id, java.time.Instant.now())
                val alreadyLaunched = intent.getBooleanExtra(EXTRA_ALREADY_LAUNCHED, false)
                return LaunchResult.Success(
                    intent,
                    alreadyLaunched = alreadyLaunched,
                    inProcess = emulator.launchConfig.isInProcess,
                    variantFileId = variant.id
                )
            }
            Logger.debug(TAG, "launchVariantFile: no playlist for multi-disc variant ${variant.id}; launching its own disc")
        }

        return launchResolvedRom(
            game = game,
            initialRomFile = variantFile,
            forResume = forResume,
            selectedDiscPath = null,
            variantFileId = variant.id,
        )
    }

    /**
     * Registers the discs of a game whose files say it is multi-disc but whose own row does not,
     * which is how a library synced before disc promotion existed still looks. Without it the
     * launcher hands the core one disc instead of the playlist, and a core that decides an m3u by
     * substring reads that disc as a playlist and fails to open it.
     */
    private suspend fun repairedPlaylistOr(game: GameEntity, playlist: File): File {
        if (M3uManager.parseFirstDisc(playlist)?.exists() == true) return playlist
        Logger.warn(TAG, "playlist ${playlist.name} names no disc that exists; rebuilding it for gameId=${game.id}")
        return when (val result = m3uManager.ensureM3u(game)) {
            is M3uResult.Valid -> result.m3uFile
            is M3uResult.Generated -> result.m3uFile.also {
                Logger.info(TAG, "playlist rebuilt for gameId=${game.id}: ${it.absolutePath}")
            }
            is M3uResult.SingleDisc -> result.discFile
            else -> playlist
        }
    }

    private suspend fun backfillDiscModel(game: GameEntity): GameEntity {
        if (game.isMultiDisc) return game

        val registered = gameDiscDao.getDiscsForGame(game.id)
        if (registered.size >= 2) {
            val restored = game.copy(isMultiDisc = true)
            gameDao.update(restored)
            Logger.info(
                TAG,
                "backfillDiscModel: gameId=${game.id} already had ${registered.size} discs registered; " +
                    "restoring the multi-disc flag"
            )
            return restored
        }

        val discFiles = gameFileDao.getFilesForGame(game.id)
            .mapNotNull { file ->
                val number = discNumberOf(file.fileName) ?: return@mapNotNull null
                number to file
            }
            .distinctBy { it.first }
            .sortedBy { it.first }
        if (discFiles.size < 2) return game

        val existing = gameDiscDao.getDiscsForGame(game.id)
        gameDiscDao.insertAll(
            discFiles.map { (number, file) ->
                GameDiscEntity(
                    id = existing.firstOrNull { it.discNumber == number }?.id ?: 0,
                    gameId = game.id,
                    discNumber = number,
                    rommId = game.rommId ?: 0,
                    fileName = file.fileName,
                    localPath = file.localPath,
                    fileSize = file.fileSize,
                    parentRommId = game.rommId
                )
            }
        )
        val repaired = game.copy(isMultiDisc = true)
        gameDao.update(repaired)
        Logger.info(
            TAG,
            "backfillDiscModel: gameId=${game.id} registered ${discFiles.size} discs " +
                "from files that were never promoted"
        )
        return repaired
    }

    private fun discNumberOf(fileName: String): Int? =
        DISC_TAG_REGEX.find(fileName)?.let { DISC_NUMBER_REGEX.find(it.value)?.value?.toIntOrNull() }

    private suspend fun launchMultiDiscGame(game: GameEntity, requestedDiscId: Long?, forResume: Boolean): LaunchResult {
        Logger.debug(TAG, "launchMultiDiscGame(): discCount query for gameId=${game.id}, forResume=$forResume")

        val discs = gameDiscDao.getDiscsForGame(game.id)
        if (discs.isEmpty()) {
            return LaunchResult.Error("No discs found for multi-disc game").also {
                Logger.warn(TAG, "launchMultiDiscGame() failed: no discs in database")
            }
        }

        Logger.debug(TAG, "Multi-disc game has ${discs.size} discs")

        val presentDiscs = discs.filter { disc -> disc.localPath?.let { File(it).exists() } == true }
        if (presentDiscs.isEmpty()) {
            return LaunchResult.MissingDiscs(discs.map { it.discNumber }).also {
                Logger.warn(TAG, "launchMultiDiscGame() failed: no disc on disk")
            }
        }
        if (presentDiscs.size < discs.size) {
            Logger.info(TAG, "launchMultiDiscGame(): launching with discs ${presentDiscs.map { it.discNumber }} of ${discs.size}")
        }

        val emulator = resolveEmulator(game)
            ?: return LaunchResult.NoEmulator(game.platformSlug).also {
                Logger.warn(TAG, "launchMultiDiscGame() failed: no emulator for platform=${game.platformSlug}")
            }

        Logger.debug(TAG, "Emulator resolved: ${emulator.displayName}")

        consolidateExtContent(game, emulator)

        val launchFile = if (M3uManager.supportsM3u(game.platformSlug)) {
            when (val m3uResult = m3uManager.ensureM3u(game)) {
                is M3uResult.Valid -> {
                    Logger.debug(TAG, "Using existing m3u: ${m3uResult.m3uFile.name}")
                    m3uResult.m3uFile
                }
                is M3uResult.Generated -> {
                    Logger.debug(TAG, "Generated m3u: ${m3uResult.m3uFile.name}")
                    m3uResult.m3uFile
                }
                is M3uResult.SingleDisc -> {
                    Logger.debug(TAG, "Single runnable disc - launching ${m3uResult.discFile.name} directly")
                    m3uResult.discFile
                }
                is M3uResult.NotApplicable -> {
                    Logger.debug(TAG, "M3u not applicable: ${m3uResult.reason}, falling back to the first disc on disk")
                    File(presentDiscs.minBy { it.discNumber }.localPath!!)
                }
                is M3uResult.Error -> {
                    Logger.warn(TAG, "M3u error: ${m3uResult.message}, falling back to the first disc on disk")
                    File(presentDiscs.minBy { it.discNumber }.localPath!!)
                }
            }
        } else {
            val targetDisc: GameDiscEntity = when {
                requestedDiscId != null -> presentDiscs.find { it.id == requestedDiscId }
                game.lastPlayedDiscId != null -> presentDiscs.find { it.id == game.lastPlayedDiscId }
                else -> null
            } ?: presentDiscs.minByOrNull { it.discNumber }
                ?: return LaunchResult.Error("Could not determine which disc to launch").also {
                    Logger.error(TAG, "launchMultiDiscGame() failed: could not determine target disc")
                }
            Logger.debug(TAG, "Target disc: #${targetDisc.discNumber}")
            File(targetDisc.localPath!!)
        }

        val discM3u = launchFile.takeIf { it.extension.equals("m3u", ignoreCase = true) }?.absolutePath
        if (discM3u == null) {
            Logger.warn(
                TAG,
                "launchMultiDiscGame: launching ${launchFile.name} without an m3u, " +
                    "in-game disc switching will be unavailable for gameId=${game.id}"
            )
        }

        val intent = buildIntent(emulator, launchFile, game, forResume, discM3uPath = discM3u)
            ?: return if (emulator.launchConfig is LaunchConfig.RetroArch) {
                LaunchResult.NoCore(game.platformSlug, lastCoreDownloadError).also {
                    Logger.warn(TAG, "launchMultiDiscGame() failed: no core for platform=${game.platformSlug}")
                }
            } else {
                LaunchResult.Error("Failed to build launch intent").also {
                    Logger.error(TAG, "launchMultiDiscGame() failed: could not build intent")
                }
            }

        if (!forResume) {
            overlayWriter.recordPlayStart(game.id, Instant.now())
        }

        Logger.info(TAG, buildString {
            append("[Launch] ${launchFile.name} via ${emulator.displayName}")
            append(" | gameId=${game.id}")
            append(" | platform=${game.platformSlug}")
            append(" | multiDisc=true")
            append(" | size=${launchFile.length()}b")
            append(" | ext=${launchFile.extension}")
        })
        val alreadyLaunched = intent.getBooleanExtra(EXTRA_ALREADY_LAUNCHED, false)
        return LaunchResult.Success(
            intent,
            alreadyLaunched = alreadyLaunched,
            inProcess = emulator.launchConfig.isInProcess
        )
    }

    private suspend fun launchSteamGame(initialGame: GameEntity): LaunchResult {
        Logger.debug(TAG, "launchSteamGame(): steamAppId=${initialGame.steamAppId}, launcher=${initialGame.steamLauncher}")

        val steamAppId = initialGame.steamAppId
            ?: return LaunchResult.Error("Steam game missing app ID").also {
                Logger.warn(TAG, "launchSteamGame() failed: missing steamAppId")
            }

        val ownerUserId = userPreferencesRepository.userPreferences.first().rommUserId
        var game = initialGame
        repeat(2) {
            val storedPackage = game.steamLauncher?.takeIf { it != GameEntity.LAUNCHER_UNSPECIFIED }
            if (storedPackage != null && appsRepository.isPackageUpdating(storedPackage)) {
                return LaunchResult.NoSteamLauncher(storedPackage, LaunchResult.NoSteamLauncher.Reason.UPDATING)
            }
            if (storedPackage != null && game.launcherSetManually && appsRepository.isPackageMissing(storedPackage)) {
                if (userPreferencesRepository.userPreferences.first().rommUserId != ownerUserId) return LaunchResult.Cancelled
                if (gameDao.compareAndSetSteamLauncher(game.id, storedPackage, true, storedPackage, false, ownerUserId) == 0) {
                    game = gameDao.getById(game.id) ?: return LaunchResult.Cancelled
                    return@repeat
                }
                game = game.copy(launcherSetManually = false)
            }
            val pinned = game.launcherSetManually && storedPackage != null
            val candidates = SteamLaunchers.launchCandidates(
                storedPackage = storedPackage,
                pinned = pinned,
                reporting = if (pinned) emptyList() else steamInstallReports.launchersReporting(steamAppId),
                isInstalled = { pkg ->
                    runCatching { SteamLaunchers.getByPackage(pkg)?.isInstalled(context) == true }.getOrDefault(false)
                }
            )
            if (candidates.isEmpty()) {
                val installed = SteamLaunchers.all.any { runCatching { it.isInstalled(context) }.getOrDefault(false) }
                return LaunchResult.NoSteamLauncher(
                    storedPackage.orEmpty(),
                    if (installed) LaunchResult.NoSteamLauncher.Reason.NO_REPORTED_REPLACEMENT
                    else LaunchResult.NoSteamLauncher.Reason.NONE_INSTALLED
                )
            }
            val replacement = candidates.singleOrNull()
            if (storedPackage != null && replacement != null && replacement != storedPackage &&
                !game.launcherSetManually && appsRepository.isPackageMissing(storedPackage)
            ) {
                if (userPreferencesRepository.userPreferences.first().rommUserId != ownerUserId) return LaunchResult.Cancelled
                if (gameDao.compareAndSetSteamLauncher(game.id, storedPackage, false, replacement, false, ownerUserId) == 0) {
                    game = gameDao.getById(game.id) ?: return LaunchResult.Cancelled
                    return@repeat
                }
            }
            val chosenPackage = if (candidates.size > 1) {
                val ticket = launchProgressTracker.current ?: return LaunchResult.Cancelled
                val answer = ticket.chooseLauncher(candidates.mapNotNull(SteamLaunchers::promptOptionFor))
                    ?: return LaunchResult.Cancelled
                SteamLaunchers.forPromptOption(answer)?.packageName ?: return LaunchResult.Cancelled
            } else candidates.single()
            val launcher = SteamLaunchers.getByPackage(chosenPackage) ?: return LaunchResult.Cancelled
            if (userPreferencesRepository.userPreferences.first().rommUserId != ownerUserId) return LaunchResult.Cancelled
            if (!runCatching { launcher.isInstalled(context) }.getOrDefault(false)) {
                return LaunchResult.NoSteamLauncher(chosenPackage, LaunchResult.NoSteamLauncher.Reason.NO_REPORTED_REPLACEMENT)
            }
            val intent = launcher.createLaunchIntent(steamAppId)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            overlayWriter.recordPlayStart(game.id, Instant.now())
            steamSaveBackups.get().onLaunch(game)
            Logger.info(TAG, "Launching Steam: appId=$steamAppId via ${launcher.displayName}")
            return LaunchResult.Success(intent)
        }
        return LaunchResult.Cancelled
    }

    private suspend fun launchAndroidApp(game: GameEntity): LaunchResult {
        Logger.debug(TAG, "launchAndroidApp(): packageName=${game.packageName}")

        val packageName = game.packageName
            ?: return LaunchResult.Error("Android game missing package name").also {
                Logger.warn(TAG, "launchAndroidApp() failed: missing packageName")
            }

        val intent = context.packageManager.getLaunchIntentForPackage(packageName)
            ?: return LaunchResult.NoAndroidApp(packageName).also {
                Logger.warn(TAG, "launchAndroidApp() failed: package not found or no launch intent")
            }

        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        overlayWriter.recordPlayStart(game.id, Instant.now())

        Logger.info(TAG, "Launching Android app: $packageName")
        return LaunchResult.Success(intent)
    }

    private suspend fun buildBuiltInIntent(romFile: File, game: GameEntity, variantFileId: Long? = null, discM3uPath: String? = null): Intent? {
        Logger.debug(TAG, "[BuiltIn] Preparing launch: rom=${romFile.name}, platform=${game.platformSlug}")
        lastCoreDownloadError = null

        val selectedCoreId = resolveBuiltinCoreId(game)
        var corePath = libretroCoreMgr.getCorePathForPlatform(game.platformSlug, selectedCoreId)
        if (corePath == null) {
            if (!com.nendo.argosy.util.NetworkUtils.isOnline(context)) {
                lastCoreDownloadError = "Built-in core for ${game.platformSlug} isn't installed yet. Connect to a network so Argosy can download it, then try again."
                Logger.error(TAG, "[BuiltIn] Core missing for ${game.platformSlug} (selected=$selectedCoreId) and device is offline; aborting launch")
                return null
            }
            Logger.info(TAG, "[BuiltIn] Core not downloaded for ${game.platformSlug} (selected=$selectedCoreId), attempting download...")
            launchProgressTracker.report(LaunchStep.DownloadingCore(fraction = null))
            val downloadResult = libretroCoreMgr.downloadCoreForPlatform(game.platformSlug, selectedCoreId) { fraction, zipBytes ->
                launchProgressTracker.report(LaunchStep.DownloadingCore(fraction, zipBytes))
            }
            corePath = downloadResult.getOrElse { err ->
                val reason = err.message ?: "Unknown error"
                lastCoreDownloadError = com.nendo.argosy.libretro.formatCoreDownloadError(reason)
                Logger.error(TAG, "[BuiltIn] Failed to download core for platform ${game.platformSlug}: $reason")
                return null
            }
            Logger.info(TAG, "[BuiltIn] Successfully downloaded core for ${game.platformSlug}")
        }

        val coreFile = File(corePath)
        Logger.debug(TAG, "[BuiltIn] Core: ${coreFile.name}, exists=${coreFile.exists()}, size=${coreFile.length()}b")

        launchProgressTracker.report(LaunchStep.PreparingSystemFiles)
        biosRepository.distributeBiosToEmulator(game.platformSlug, EmulatorRegistry.BUILTIN_PACKAGE)
        val systemDir = biosRepository.getLibretroSystemDir()

        val coreName = LibretroCoreRegistry.getCoreByFileName(coreFile.name)?.coreId
            ?: coreFile.nameWithoutExtension
                .removeSuffix("_libretro_android")
                .removeSuffix("_libretro")

        if (!coreSystemDataManager.ensureCoreSystemData(coreName, systemDir)) {
            Logger.error(TAG, "Failed to download system data for $coreName")
            return null
        }

        val resolvedVariables = coreOptionResolver.resolveVariables(
            coreName,
            gameId = game.id.takeIf { game.perGameSettingsEnabled }
        )

        Logger.info(TAG, "[BuiltIn] Launching: rom=${romFile.name}, core=$coreName, romSize=${romFile.length()}b, coreVars=${resolvedVariables.size}")
        val builtinSettings = userPreferencesRepository.getBuiltinEmulatorSettings().first()
        val graphics = builtinGraphicsResolver.resolve(
            gameId = game.id,
            platformId = game.platformId,
            coreId = coreName,
            resolvedVariables = resolvedVariables.toList(),
            globalDriver = builtinSettings.gpuDriver
        )
        val coreVariables = graphics.coreVariables
        val vulkanDriver = graphics.driver.takeIf { graphics.preferVulkan }
        Logger.info(TAG, buildString {
            append("[BuiltIn] Graphics: backend=${graphics.backendValue}, preferVulkan=${graphics.preferVulkan}")
            if (graphics.preferVulkan) {
                append(", driver=${vulkanDriver?.id ?: GpuDriverToken.SYSTEM}")
                if (graphics.choice.fellBackToSystem) append(" (requested ${graphics.choice.requested})")
            }
        })
        val platformLibretroOverride = platformLibretroSettingsDao.getByPlatformId(game.platformId)
        val effectiveSavePath = builtinSaveBase.forGame(game, romFile.absolutePath)
        val effectiveStatePath = libretroStatePathResolver
            .liveStateBaseDir(platformLibretroOverride?.statePath, builtinSettings.customStatePath)
            .absolutePath
        dreamcastVmuMigrator.seedLegacyCard(
            platformSlug = game.platformSlug,
            romFile = romFile,
            saveDir = liveSaveDir(effectiveSavePath, variantFileId),
            systemDir = systemDir,
            saveId = game.saveId ?: game.titleId,
            perContentVmus = coreVariables
                .firstOrNull { it.key == DreamcastVmuMigrator.PER_CONTENT_VMUS_KEY }?.value
        )
        return Intent(context, LibretroActivity::class.java).apply {
            putExtra(LibretroActivity.EXTRA_ROM_PATH, romFile.absolutePath)
            putExtra(LibretroActivity.EXTRA_VARIANT_FILE_ID, variantFileId ?: -1L)
            discM3uPath?.let { putExtra(LibretroActivity.EXTRA_DISC_M3U_PATH, it) }
            putExtra(LibretroActivity.EXTRA_CORE_PATH, corePath)
            putExtra(LibretroActivity.EXTRA_SYSTEM_DIR, systemDir.absolutePath)
            putExtra(LibretroActivity.EXTRA_GAME_NAME, game.title)
            putExtra(LibretroActivity.EXTRA_GAME_ID, game.id)
            putExtra(LibretroActivity.EXTRA_PLATFORM_SLUG, game.platformSlug)
            putExtra(LibretroActivity.EXTRA_CORE_NAME, coreName)
            putExtra(LibretroActivity.EXTRA_CORE_VAR_KEYS, coreVariables.map { it.key }.toTypedArray())
            putExtra(LibretroActivity.EXTRA_CORE_VAR_VALUES, coreVariables.map { it.value }.toTypedArray())
            putExtra(LibretroActivity.EXTRA_PREFER_VULKAN, graphics.preferVulkan)
            vulkanDriver?.let {
                putExtra(LibretroActivity.EXTRA_VULKAN_DRIVER_DIR, it.directory.absolutePath)
                putExtra(LibretroActivity.EXTRA_VULKAN_DRIVER_LIBRARY, it.libraryName)
            }
            effectiveSavePath?.let { putExtra(LibretroActivity.EXTRA_SAVES_DIR, it) }
            putExtra(LibretroActivity.EXTRA_STATES_DIR, effectiveStatePath)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    /**
     * Where the built-in core will really write its saves. LibretroActivity isolates a version
     * variant into its own subdirectory, so anything that seeds a file for the core to read has to
     * land in the same place rather than in the base directory.
     */
    private fun liveSaveDir(basePath: String, variantFileId: Long?): File =
        if (variantFileId != null && variantFileId >= 0) {
            File(basePath, "variants/$variantFileId")
        } else {
            File(basePath)
        }

    private suspend fun launchStoreGame(game: GameEntity, owner: StoreLauncher): LaunchResult {
        val ownerId = game.steamAppId
            ?: return LaunchResult.Error("Missing ${owner.app.displayName} id for ${game.title}")
        val store = StorePlatform.forSlug(game.platformSlug)
            ?: return LaunchResult.Error("Unknown store platform ${game.platformSlug}")
        val reports = steamInstallReports.storeReports(owner, ownerId, game.title, store)
            .ifEmpty { listOf(StoreInstallReport(owner, ownerId)) }
        val installed = reports.filter { runCatching { it.launcher.app.isInstalled(context) }.getOrDefault(false) }
        if (installed.isEmpty()) return LaunchResult.NoSteamLauncher(owner.app.packageName)
        val chosen = if (installed.size > 1) {
            val ticket = launchProgressTracker.current ?: return LaunchResult.Cancelled
            val answer = ticket.chooseLauncher(installed.mapNotNull { SteamLaunchers.promptOptionFor(it.launcher.app.packageName) })
                ?: return LaunchResult.Cancelled
            val chosenPackage = SteamLaunchers.forPromptOption(answer)?.packageName
            installed.find { it.launcher.app.packageName == chosenPackage } ?: return LaunchResult.Cancelled
        } else installed.single()
        Logger.info(
            TAG,
            "launchStoreGame: gameId=${game.id}, store=${store.slug}, launcher=${chosen.launcher.name}, appId=${chosen.storeId.toULong()}"
        )
        overlayWriter.recordPlayStart(game.id, Instant.now())
        return LaunchResult.Success(chosen.launcher.launchIntent(chosen.storeId, store))
    }

    /** Windows/PC titles launch through GameNative's custom-game intent using the appId GameNative wrote to the folder's .gamenative file. */
    private suspend fun launchGameNativeCustomGame(game: GameEntity, romFile: File, forResume: Boolean): LaunchResult {
        val appId = readGameNativeAppId(romFile)
            ?: return LaunchResult.Error(
                "Add \"${game.title}\" in GameNative as a Custom Game first, then launch it from Argosy."
            ).also {
                Logger.warn(TAG, "launchGameNativeCustomGame: no .gamenative metadata near ${romFile.path}")
            }
        Logger.info(TAG, "launchGameNativeCustomGame: gameId=${game.id}, appId=$appId")
        if (!forResume) overlayWriter.recordPlayStart(game.id, Instant.now())
        return LaunchResult.Success(
            com.nendo.argosy.data.launcher.GameNativeLauncher.createCustomGameLaunchIntent(appId)
        )
    }

    private fun readGameNativeAppId(romFile: File): Int? {
        var dir: File? = if (romFile.isDirectory) romFile else romFile.parentFile
        repeat(3) {
            val meta = dir?.let { File(it, ".gamenative") } ?: return null
            if (meta.isFile) {
                val content = runCatching { meta.readText().trim() }.getOrNull() ?: return null
                if (content.isEmpty()) return null
                val fromJson = runCatching {
                    org.json.JSONObject(content).optInt("appId", -1)
                }.getOrDefault(-1)
                if (fromJson > 0) return fromJson
                return content.toIntOrNull()?.takeIf { it > 0 }
            }
            dir = dir?.parentFile
        }
        return null
    }

    private suspend fun ps2MemcardGate(gameId: Long, game: GameEntity, emulator: EmulatorDef): LaunchResult? {
        if (game.platformSlug != "ps2") return null
        if (emulator.launchConfig.isInProcess) return null
        if (emulatorConfigDao.getSelectedMemcardForGame(gameId) != null) return null
        val emulatorId = savePathAuthority.configIdFor(
            SavePathRequest(
                platformSlug = game.platformSlug,
                emulatorId = emulator.id,
                emulatorPackage = emulator.packageName
            )
        ) ?: return null
        val userConfig = emulatorSaveConfigRepository.getByEmulator(emulatorId)
        if (userConfig?.selectedMemcardPath != null) return null
        val cards = saveHandlerRegistry.listPs2FolderMemcardsForEmulator(
            emulatorId = emulatorId,
            emulatorPackage = emulator.packageName
        )
        if (cards.size <= 1) return null
        Logger.info(TAG, "[Launch] PS2 memcard gate triggered | gameId=$gameId, cards=${cards.size}")
        return LaunchResult.SelectMemcard(
            gameId = gameId,
            emulatorId = emulatorId,
            platformName = game.platformSlug,
            cards = cards
        )
    }

    private suspend fun placeMissingBios(game: GameEntity, emulator: EmulatorDef) {
        if (BiosPathRegistry.getEmulatorBiosPaths(emulator.id) == null) return
        val configuredDir = if (emulator.id.startsWith(RETROARCH_ID_PREFIX)) {
            retroArchConfigParser.parse(emulator.packageName)?.systemDirectory
        } else {
            null
        }
        runCatching { biosRepository.placeMissingBiosForLaunch(game.platformSlug, emulator.id, configuredDir) }
            .onFailure { Logger.warn(TAG, "Could not place missing BIOS for ${emulator.id}: ${it.message}") }
    }

    private suspend fun biosGate(game: GameEntity, emulator: EmulatorDef): LaunchResult? {
        if (!emulator.launchConfig.isInProcess) return null
        val requirements = BiosPathRegistry.getBuiltinMandatoryBios(game.platformSlug)
        val biosDir = BiosPathRegistry.getBuiltinPlatformBiosDir(game.platformSlug)
        if (requirements == null && biosDir == null) return null
        return try {
            biosRepository.distributeBiosToEmulator(game.platformSlug, EmulatorRegistry.BUILTIN_PACKAGE)
            val systemDir = biosRepository.getLibretroSystemDir()
            val unmetGroups = requirements.orEmpty().filter { group -> group.none { File(systemDir, it).exists() } }
            val unmetDir = biosDir?.takeIf { File(systemDir, it).listFiles()?.any { file -> file.isFile } != true }
            if (unmetGroups.isNotEmpty() || unmetDir != null) {
                Logger.warn(
                    TAG,
                    "[Launch] BIOS gate: ${game.platformSlug} missing required firmware | " +
                        "files=$unmetGroups folder=$unmetDir systemDir=${systemDir.absolutePath}"
                )
                val platformName = platformDao.getById(game.platformId)?.name?.takeIf { it.isNotBlank() }
                    ?: game.platformSlug
                LaunchResult.MissingBios(game.platformSlug, platformName, unmetGroups, unmetDir)
            } else {
                null
            }
        } catch (e: Exception) {
            Logger.warn(TAG, "BIOS gate check failed, allowing launch", e)
            null
        }
    }

    private suspend fun resolveEmulator(game: GameEntity): EmulatorDef? =
        emulatorResolver.resolveEmulatorForGame(game.id, game.platformId, game.platformSlug)

    private suspend fun buildIntent(emulator: EmulatorDef, romFile: File, game: GameEntity, forResume: Boolean, variantFileId: Long? = null, discM3uPath: String? = null): Intent? {
        val configType = emulator.launchConfig::class.simpleName
        Logger.debug(TAG, "buildIntent: emulator=${emulator.displayName}, config=$configType, rom=${romFile.name}, forResume=$forResume")

        if (emulator.launchConfig.isInProcess) {
            return buildBuiltInIntent(romFile, game, variantFileId, discM3uPath)
        }

        val built = buildEffectiveCommand(emulator, romFile, game, forResume) ?: return null
        val command = built.pinnedPastPathPattern(romFile.extension) { path -> resolveViewActivity(built, path) }
        return dispatch(command)
    }

    private suspend fun nativeBuildToLaunch(game: GameEntity): File? {
        if (!game.playableInPeanuts || !NativeBuildApp.isSwitchFamily(game.platformSlug)) return null
        val emulator = resolveEmulator(game) ?: return null
        if (emulator.launchConfig is LaunchConfig.Peanuts) return null
        return peanutsBuilds.get().launchBuildFor(game, emulator.id)
    }

    private fun needsOriginalFor(game: GameEntity, romFile: File, emulator: EmulatorDef): Boolean =
        isNativeBuildFile(romFile) &&
            PlatformDefinitions.getCanonicalSlug(game.platformSlug) == PeanutsNative.PLATFORM_SLUG &&
            NativeBuildApp.forEmulatorId(emulator.id) == null

    private suspend fun peanutsEmulatorFor(game: GameEntity): EmulatorDef? {
        if (PlatformDefinitions.getCanonicalSlug(game.platformSlug) != PeanutsNative.PLATFORM_SLUG) return null
        return resolveEmulator(game)?.takeIf { it.launchConfig is LaunchConfig.Peanuts }
    }

    private suspend fun launchPeanuts(game: GameEntity, emulator: EmulatorDef, forResume: Boolean): LaunchResult {
        val gamePath = if (forResume) null else peanutsGamePath(game)
        val command = peanutsLaunchCommand(emulator, game.titleId, gamePath)
            ?: return LaunchResult.Error("Failed to launch ${emulator.displayName}").also {
                Logger.warn(TAG, "launch() failed: no title id or game file for gameId=${game.id} on ${emulator.displayName}")
            }
        val flagged = if (forResume) {
            command
        } else {
            command.copy(intentFlags = keepAlivePolicy.launchFlags(emulator.packageName, command.intentFlags))
        }
        val intent = dispatch(flagged)
            ?: return LaunchResult.Error("Failed to launch ${emulator.displayName}").also {
                Logger.error(TAG, "launch() failed: could not dispatch ${emulator.displayName} for gameId=${game.id}")
            }
        if (!forResume) {
            overlayWriter.recordPlayStart(game.id, Instant.now())
        }
        Logger.info(TAG, "[Launch] title ${game.titleId} via ${emulator.displayName} | game=${gamePath ?: "by title id"} | gameId=${game.id} | platform=${game.platformSlug}")
        return LaunchResult.Success(intent, alreadyLaunched = intent.getBooleanExtra(EXTRA_ALREADY_LAUNCHED, false))
    }

    internal suspend fun peanutsGamePath(game: GameEntity): String? {
        val builds = peanutsBuilds.get()
        if (builds.isBuiltForLaunch(game)) return null
        builds.buildFilesFor(game).firstOrNull()?.let { return it.absolutePath }
        val dump = game.localPath?.let(::File)?.takeIf { it.exists() } ?: return null
        return baseRomFileResolver.resolve(game, dump).takeIf { it.isFile }?.absolutePath
    }

    private suspend fun dispatch(command: EffectiveLaunchCommand): Intent? {
        if (emulatorEditLocks.isEditing(command.packageName)) {
            launchProgressTracker.report(LaunchStep.FinishingEmulatorSettings)
        }
        if (!emulatorEditLocks.awaitEdits(command.packageName)) {
            Logger.warn(TAG, "config edit still running, launching anyway | pkg=${command.packageName}")
        }

        Logger.info(TAG, buildString {
            append("[Command] method=${command.launchMethod}")
            append(" action=${command.action}")
            append(" pkg=${command.packageName}")
            if (command.activityClass != null) append(" activity=${command.activityClass}")
            if (command.dataUri != null) append(" data=${command.dataUri}")
            if (command.mimeType != null) append(" mime=${command.mimeType}")
            append(" flags=0x${command.intentFlags.toString(16)}")
            if (command.extras.isNotEmpty()) {
                append(" extras=[")
                command.extras.forEachIndexed { i, e ->
                    if (i > 0) append(", ")
                    append("${e.key}=")
                    when (e) {
                        is ResolvedExtra.StringExtra -> append(e.value)
                        is ResolvedExtra.UriExtra -> append(e.uri)
                        is ResolvedExtra.BoolExtra -> append(e.value)
                        is ResolvedExtra.StringArrayExtra -> append(e.values.joinToString(","))
                    }
                }
                append("]")
            }
            if (command.clipDataUri != null) append(" clipData=${command.clipDataUri}")
            if (command.grantReadUriTo.isNotEmpty()) append(" grants=${command.grantReadUriTo.size}")
        })

        val hasContentUri = command.dataUri?.scheme == "content" ||
            command.extras.any { it is ResolvedExtra.UriExtra && it.uri.scheme == "content" } ||
            command.clipDataUri?.scheme == "content"
        val needsIntentForContentUri = command.launchMethod == LaunchMethod.SHELL && hasContentUri
        if (needsIntentForContentUri) {
            Logger.debug(TAG, "Falling back to Intent (shell can't grant content:// URIs)")
        }

        val effectiveMethod = when {
            needsIntentForContentUri -> LaunchMethod.INTENT
            command.launchMethod == LaunchMethod.SHELL && !shellAmAvailable -> {
                Logger.debug(TAG, "Falling back to Intent (am not available from app process)")
                LaunchMethod.INTENT
            }
            command.launchMethod == LaunchMethod.SHELL && shellLaunchRejected -> {
                Logger.debug(TAG, "Falling back to Intent (shell launch previously rejected on this device)")
                LaunchMethod.INTENT
            }
            else -> command.launchMethod
        }

        var dispatchedMethod = effectiveMethod
        val dispatched = when (effectiveMethod) {
            LaunchMethod.INTENT -> command.copy(launchMethod = LaunchMethod.INTENT).toIntent(context)
            LaunchMethod.SHELL -> when (val outcome = launchViaShell(command)) {
                is ShellLaunchOutcome.Success -> outcome.stubIntent
                ShellLaunchOutcome.Rejected -> {
                    shellLaunchRejected = true
                    dispatchedMethod = LaunchMethod.INTENT
                    Logger.info(TAG, "Shell launch rejected, launching via intent")
                    command.copy(launchMethod = LaunchMethod.INTENT).toIntent(context)
                }
            }
        }
        return dispatched?.also {
            Logger.debug(TAG, "Launch dispatched: method=$dispatchedMethod")
        }
    }

    private suspend fun buildEffectiveCommand(
        emulator: EmulatorDef,
        romFile: File,
        game: GameEntity,
        forResume: Boolean
    ): EffectiveLaunchCommand? {
        val rawBase = when (val config = emulator.launchConfig) {
            is LaunchConfig.FileUri -> commandForFileUri(emulator, romFile, forResume)
            is LaunchConfig.FilePathExtra -> commandForFilePathExtra(emulator, romFile, config, forResume)
            is LaunchConfig.Custom -> {
                val platformConfig = emulatorConfigDao.getByGameId(game.id)
                    ?: emulatorConfigDao.getDefaultForPlatform(game.platformId)
                val legacyUseFileUri = platformConfig?.useFileUri == true
                val effectiveConfig = if (legacyUseFileUri) config.copy(useFileUri = true) else config
                commandForCustom(emulator, romFile, game.platformSlug, effectiveConfig, forResume)
            }
            is LaunchConfig.RetroArch -> commandForRetroArch(emulator, romFile, game, config, forResume)
            is LaunchConfig.CustomScheme -> commandForCustomScheme(emulator, romFile, config, forResume)
            is LaunchConfig.Vita3K -> commandForVita3K(emulator, romFile, config)
            is LaunchConfig.Peanuts -> peanutsLaunchCommand(emulator, game.titleId)
            is LaunchConfig.ScummVM -> commandForScummVM(emulator, romFile, forResume)
            is LaunchConfig.BuiltIn -> null
        } ?: return null

        val methodBase = if (rawBase.launchMethod == LaunchMethod.INTENT) {
            rawBase.copy(launchMethod = emulator.defaultLaunchMethod)
        } else {
            rawBase
        }
        val base = if (forResume) methodBase
        else methodBase.copy(intentFlags = keepAlivePolicy.launchFlags(emulator.packageName, methodBase.intentFlags))

        val override = emulatorLaunchArgsDao.getByPlatformAndEmulator(game.platformId, emulator.id)
        if (override != null && override.hasAnyOverride()) {
            Logger.debug(TAG, "Applying launch args override: data=${override.dataBinding} extras=${override.extraBinding} clip=${override.clipDataBinding} flags=${override.intentFlagsMask} mime=${override.mimeType}")
            return applyLaunchArgsOverride(base, override, romFile, forResume)
        }
        return base
    }

    private fun applyLaunchArgsOverride(
        base: EffectiveLaunchCommand,
        override: EmulatorLaunchArgsEntity,
        romFile: File,
        forResume: Boolean
    ): EffectiveLaunchCommand {
        var result = base

        override.launchMethod?.let { method ->
            result = result.copy(
                launchMethod = runCatching { LaunchMethod.valueOf(method) }.getOrDefault(result.launchMethod)
            )
        }

        override.mimeType?.let { mime ->
            if (result.dataUri != null) {
                result = result.copy(mimeType = mime)
            }
        }

        override.intentFlagsMask?.let { mask ->
            if (!forResume) {
                result = result.copy(intentFlags = mask)
            }
        }

        val dataBinding = override.dataBinding?.let { parseBindingFormat(it) }
        val extraBinding = override.extraBinding?.let { parseBindingFormat(it) }
        val clipDataBinding = override.clipDataBinding?.let { parseBindingFormat(it) }
        if (dataBinding != null || extraBinding != null || clipDataBinding != null) {
            result = rewriteBindings(result, romFile, dataBinding, extraBinding, clipDataBinding)
        }

        val customExtras = parseCustomExtras(override.customExtras)
        if (customExtras.isNotEmpty()) {
            result = result.copy(extras = result.extras + customExtras)
        }

        return result
    }

    private fun parseCustomExtras(raw: String?): List<ResolvedExtra> {
        if (raw.isNullOrBlank()) return emptyList()
        val tokens = raw.trim().split(Regex("\\s+"))
        val extras = mutableListOf<ResolvedExtra>()
        var i = 0
        while (i < tokens.size) {
            when (tokens[i]) {
                "-e", "--es" -> if (i + 2 < tokens.size) {
                    extras.add(ResolvedExtra.StringExtra(tokens[i + 1], tokens[i + 2]))
                    i += 3
                } else i = tokens.size
                "--ez" -> if (i + 2 < tokens.size) {
                    extras.add(ResolvedExtra.BoolExtra(tokens[i + 1], tokens[i + 2].toBoolean()))
                    i += 3
                } else i = tokens.size
                else -> i++
            }
        }
        return extras
    }

    private fun parseBindingFormat(name: String): RomBindingFormat? =
        runCatching { RomBindingFormat.valueOf(name) }.getOrNull()

    private fun rewriteBindings(
        command: EffectiveLaunchCommand,
        romFile: File,
        dataBinding: RomBindingFormat?,
        extraBinding: RomBindingFormat?,
        clipDataBinding: RomBindingFormat?
    ): EffectiveLaunchCommand {
        val absolutePath = romFile.absolutePath
        val grantUris = command.grantReadUriTo.toMutableList()
        val fileUriString = runCatching { getFileUri(romFile).toString() }.getOrNull()

        fun targetUriFor(format: RomBindingFormat): Uri? = when (format) {
            RomBindingFormat.NONE -> null
            RomBindingFormat.ABSOLUTE_PATH -> Uri.parse(absolutePath)
            RomBindingFormat.FILE_PROVIDER -> {
                val uri = getFileUri(romFile)
                if (uri !in grantUris) grantUris += uri
                uri
            }
            RomBindingFormat.DOCUMENT_URI -> {
                val docUri = getDocumentUri(romFile)
                if (docUri != null && docUri !in grantUris) grantUris += docUri
                docUri
            }
        }

        val baseDataIsFilePath = command.dataUri == null ||
            command.dataUri.scheme == null ||
            command.dataUri.scheme in listOf("file", "content") ||
            command.dataUri.toString() == absolutePath
        val newDataUri: Uri? = when {
            dataBinding == null -> command.dataUri
            !baseDataIsFilePath -> command.dataUri
            dataBinding == RomBindingFormat.NONE -> null
            else -> targetUriFor(dataBinding) ?: command.dataUri
        }

        fun isPathExtra(extra: ResolvedExtra): Boolean = when (extra) {
            is ResolvedExtra.UriExtra -> true
            is ResolvedExtra.StringExtra -> extra.value == absolutePath || extra.value == fileUriString
            else -> false
        }
        val newExtras: List<ResolvedExtra> = when (extraBinding) {
            null -> command.extras
            RomBindingFormat.NONE -> command.extras.filterNot { isPathExtra(it) }
            RomBindingFormat.ABSOLUTE_PATH -> command.extras.map { extra ->
                if (isPathExtra(extra)) ResolvedExtra.StringExtra(extra.key, absolutePath) else extra
            }
            RomBindingFormat.FILE_PROVIDER -> {
                val uri = getFileUri(romFile)
                if (uri !in grantUris) grantUris += uri
                command.extras.map { extra ->
                    if (isPathExtra(extra)) ResolvedExtra.UriExtra(extra.key, uri) else extra
                }
            }
            RomBindingFormat.DOCUMENT_URI -> {
                val docUri = getDocumentUri(romFile)
                if (docUri != null && docUri !in grantUris) grantUris += docUri
                command.extras.map { extra ->
                    if (isPathExtra(extra) && docUri != null) ResolvedExtra.UriExtra(extra.key, docUri) else extra
                }
            }
        }

        val newClipDataUri: Uri? = when (clipDataBinding) {
            null -> command.clipDataUri
            RomBindingFormat.NONE -> null
            else -> targetUriFor(clipDataBinding) ?: command.clipDataUri
        }

        return command.copy(
            dataUri = newDataUri,
            extras = newExtras,
            clipDataUri = newClipDataUri,
            grantReadUriTo = grantUris
        )
    }

    private fun commandForFileUri(emulator: EmulatorDef, romFile: File, forResume: Boolean): EffectiveLaunchCommand {
        val uri = getFileUri(romFile)
        return EffectiveLaunchCommand(
            action = emulator.launchAction,
            packageName = emulator.packageName,
            activityClass = null,
            dataUri = uri,
            mimeType = getMimeType(romFile),
            intentFlags = if (forResume) {
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
            } else {
                LaunchConfig.FileUri.defaultIntentFlags(emulator)
            },
            grantReadUriTo = listOf(uri),
            clipDataUri = uri
        )
    }

    private fun commandForFilePathExtra(
        emulator: EmulatorDef,
        romFile: File,
        config: LaunchConfig.FilePathExtra,
        forResume: Boolean
    ): EffectiveLaunchCommand {
        return EffectiveLaunchCommand(
            action = emulator.launchAction,
            packageName = emulator.packageName,
            activityClass = null,
            categories = emptyList(),
            extras = config.extraKeys.map { key ->
                ResolvedExtra.StringExtra(key, romFile.absolutePath)
            },
            intentFlags = if (forResume) {
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            } else {
                config.defaultIntentFlags(emulator)
            }
        )
    }

    private suspend fun commandForRetroArch(
        emulator: EmulatorDef,
        romFile: File,
        game: GameEntity,
        config: LaunchConfig.RetroArch,
        forResume: Boolean
    ): EffectiveLaunchCommand? {
        val retroArchPackage = emulator.packageName
        val dataDir = "/data/data/$retroArchPackage"
        val primaryRoot = StoragePathUtils.primaryExternalRoot
        val externalDir = "$primaryRoot/Android/data/$retroArchPackage/files"
        val configPath = "$externalDir/retroarch.cfg"

        Logger.debug(TAG, "RetroArch: package=$retroArchPackage, activity=${config.activityClass}")

        val coreName = resolveCoreName(game) ?: run {
            Logger.error(TAG, "No compatible core found for platform: ${game.platformSlug}")
            return null
        }

        val coreFileName = "$dataDir/cores/${coreName}_libretro_android.so"
        Logger.debug(TAG, "RetroArch core: $coreFileName for platform: ${game.platformSlug}")

        val romUri: Uri? = try {
            getFileUri(romFile)
        } catch (e: Exception) {
            Logger.warn(TAG, "RetroArch: FileProvider URI unavailable for ${romFile.name}, falling back to path-only", e)
            null
        }
        val grantUris = listOfNotNull(romUri)

        val baseFlags = if (forResume) {
            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        } else {
            config.defaultIntentFlags(emulator)
        }
        val grantFlag = if (romUri != null) Intent.FLAG_GRANT_READ_URI_PERMISSION else 0

        return EffectiveLaunchCommand(
            action = emulator.launchAction,
            packageName = retroArchPackage,
            activityClass = config.activityClass,
            categories = emptyList(),
            extras = listOf(
                ResolvedExtra.StringExtra("ROM", romFile.absolutePath),
                ResolvedExtra.StringExtra("LIBRETRO", coreFileName),
                ResolvedExtra.StringExtra("CONFIGFILE", configPath),
                ResolvedExtra.StringExtra("IME", "com.android.inputmethod.latin/.LatinIME"),
                ResolvedExtra.StringExtra("DATADIR", dataDir),
                ResolvedExtra.StringExtra("SDCARD", primaryRoot),
                ResolvedExtra.StringExtra("EXTERNAL", externalDir)
            ),
            intentFlags = baseFlags or grantFlag,
            grantReadUriTo = grantUris,
            clipDataUri = romUri
        )
    }

    suspend fun forceStopEmulator(packageName: String) = withContext(Dispatchers.IO) {
        if (PACKAGE_NAME.matches(packageName) && com.nendo.argosy.util.RootShell.isAvailable) {
            val result = com.nendo.argosy.util.RootShell.execute("am force-stop $packageName")
            if (result.isSuccess) {
                Logger.debug(TAG, "force-stop via root shell: $packageName")
                return@withContext
            }
            Logger.warn(TAG, "Root force-stop failed for $packageName, falling back", result.exceptionOrNull())
        }
        try {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            am.killBackgroundProcesses(packageName)
            Logger.debug(TAG, "killBackgroundProcesses: $packageName")
        } catch (e: Exception) {
            Logger.warn(TAG, "Failed to kill $packageName", e)
        }
    }

    private suspend fun resolveBuiltinCoreId(game: GameEntity): String? {
        val resolution = builtinCoreResolver.resolve(game.id, game.platformId, game.platformSlug)
        val default = resolution.coreId
        Logger.debug(TAG, "[BuiltIn] core selection -> $default")

        val rejected = resolution.rejectedCoreId
        if (rejected != null && default != null) {
            val registry = com.nendo.argosy.libretro.LibretroCoreRegistry
            notificationManager.show(
                title = com.nendo.argosy.core.notification.NotificationText.Res(
                    com.nendo.argosy.R.string.sync_launch_core_fallback,
                    listOf(registry.displayNameFor(rejected), registry.displayNameFor(default))
                ),
                type = com.nendo.argosy.core.notification.NotificationType.WARNING
            )
        }
        return default
    }

    private suspend fun resolveCoreName(game: GameEntity): String? {
        val gameConfig = emulatorConfigDao.getByGameId(game.id)
        if (gameConfig?.coreName != null) {
            val corrected = normalizeLegacyCoreName(gameConfig.coreName, game.platformSlug)
            Logger.debug(TAG, "Core selection: game-specific override -> $corrected")
            return corrected
        }

        val platformConfig = emulatorConfigDao.getDefaultForPlatform(game.platformId)
        if (platformConfig?.coreName != null) {
            val corrected = normalizeLegacyCoreName(platformConfig.coreName, game.platformSlug)
            Logger.debug(TAG, "Core selection: platform default -> $corrected")
            return corrected
        }

        val defaultCore = EmulatorRegistry.getDefaultCore(game.platformSlug)
        if (defaultCore != null) {
            Logger.debug(TAG, "Core selection: registry default -> ${defaultCore.id}")
            return defaultCore.id
        }

        val preferredCore = EmulatorRegistry.getPreferredCore(game.platformSlug)
        Logger.debug(TAG, "Core selection: registry preferred -> $preferredCore")
        return preferredCore
    }

    /**
     * External RetroArch can run cores Argosy does not curate, so an unrecognised id is
     * passed through untouched. An id belonging to the built-in catalogue is the one
     * exception: it can only have been written for the built-in path, and pointing
     * RetroArch at it names a core file it does not have and a save directory it never
     * writes.
     */
    private fun normalizeLegacyCoreName(coreName: String, platformSlug: String): String {
        val externalCores = EmulatorRegistry.getSelectableCores(platformSlug, isBuiltIn = false)
        if (externalCores.any { it.id == coreName }) {
            return coreName
        }

        val isBuiltinCore = com.nendo.argosy.libretro.LibretroCoreRegistry
            .getCoresForPlatform(platformSlug).any { it.coreId == coreName }
        if (isBuiltinCore) {
            val fallback = EmulatorRegistry.getDefaultSelectableCore(platformSlug, isBuiltIn = false)?.id
            if (fallback != null) {
                Logger.warn(TAG, "Core '$coreName' is a built-in core; using '$fallback' for external RetroArch")
                return fallback
            }
        }

        val match = externalCores.find { it.id.startsWith(coreName) }
        if (match != null) {
            Logger.debug(TAG, "Core name corrected: $coreName -> ${match.id}")
            return match.id
        }
        return coreName
    }

    private fun commandForCustom(
        emulator: EmulatorDef,
        romFile: File,
        platformSlug: String,
        config: LaunchConfig.Custom,
        forResume: Boolean
    ): EffectiveLaunchCommand? {
        if (config.useFileUri && emulator.launchAction == Intent.ACTION_VIEW) {
            return EffectiveLaunchCommand(
                action = emulator.launchAction,
                packageName = emulator.packageName,
                activityClass = config.activityClass,
                categories = emptyList(),
                dataUri = Uri.parse(romFile.absolutePath),
                intentFlags = Intent.FLAG_ACTIVITY_CLEAR_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_NO_HISTORY,
                launchMethod = LaunchMethod.SHELL
            )
        }
        if (config.useShellLaunch && emulator.launchAction == Intent.ACTION_VIEW) {
            val uri = getFileUri(romFile)
            return EffectiveLaunchCommand(
                action = emulator.launchAction,
                packageName = emulator.packageName,
                activityClass = config.activityClass,
                categories = emptyList(),
                dataUri = uri,
                intentFlags = Intent.FLAG_ACTIVITY_CLEAR_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_NO_HISTORY,
                grantReadUriTo = listOf(uri),
                launchMethod = LaunchMethod.SHELL
            )
        }

        val resolvedExtras = mutableListOf<ResolvedExtra>()
        var documentUri: Uri? = null
        var fileUri: Uri? = null

        if (config.useAbsolutePath) {
            resolvedExtras += ResolvedExtra.StringExtra("path", romFile.absolutePath)
            resolvedExtras += ResolvedExtra.StringExtra("file", romFile.absolutePath)
            resolvedExtras += ResolvedExtra.StringExtra("filePath", romFile.absolutePath)
        }

        config.intentExtras.forEach { (key, extraValue) ->
            when (extraValue) {
                is ExtraValue.FilePath -> resolvedExtras += ResolvedExtra.StringExtra(key, romFile.absolutePath)
                is ExtraValue.DocumentUri -> {
                    val docUri = getDocumentUri(romFile)
                    if (docUri == null) {
                        Logger.error(TAG, "Cannot build document URI for ${romFile.absolutePath} -- game cannot be launched")
                        return null
                    }
                    documentUri = docUri
                    resolvedExtras += ResolvedExtra.UriExtra(key, docUri)
                }
                is ExtraValue.FileUri -> {
                    val uri = getFileUri(romFile)
                    fileUri = uri
                    resolvedExtras += ResolvedExtra.UriExtra(key, uri)
                }
                is ExtraValue.FileUriString -> {
                    val value = if (romFile.extension.equals("m3u", ignoreCase = true)) {
                        romFile.absolutePath
                    } else {
                        getFileUri(romFile).also { fileUri = it }.toString()
                    }
                    resolvedExtras += ResolvedExtra.StringExtra(key, value)
                }
                is ExtraValue.PathFromBuild -> {
                    val plainPath = romFile.extension.equals("m3u", ignoreCase = true) ||
                        (installedBuildNumber(emulator.packageName) ?: 0) >= extraValue.minBuild
                    val value = if (plainPath) {
                        romFile.absolutePath
                    } else {
                        getFileUri(romFile).also { fileUri = it }.toString()
                    }
                    resolvedExtras += ResolvedExtra.StringExtra(key, value)
                }
                is ExtraValue.Platform -> resolvedExtras += ResolvedExtra.StringExtra(key, platformSlug)
                is ExtraValue.Literal -> resolvedExtras += ResolvedExtra.StringExtra(key, extraValue.value)
                is ExtraValue.BooleanLiteral -> resolvedExtras += ResolvedExtra.BoolExtra(key, extraValue.value)
            }
        }

        if (emulator.launchAction == Intent.ACTION_VIEW) {
            val bindsPath = config.defaultDataBinding == RomBindingFormat.ABSOLUTE_PATH
            val bindsDocUri = config.defaultDataBinding == RomBindingFormat.DOCUMENT_URI
            val uri = when {
                bindsPath -> Uri.parse(romFile.absolutePath)
                bindsDocUri -> documentUri ?: getDocumentUri(romFile) ?: fileUri ?: getFileUri(romFile)
                else -> fileUri ?: getFileUri(romFile)
            }
            val mimeType = config.mimeTypeOverride ?: getMimeType(romFile)
            val grantUris = if (bindsPath) mutableListOf() else mutableListOf(uri)
            if (documentUri != null && documentUri !in grantUris) {
                grantUris += documentUri!!
            }
            return EffectiveLaunchCommand(
                action = emulator.launchAction,
                packageName = emulator.packageName,
                activityClass = config.activityClass,
                dataUri = uri,
                mimeType = mimeType,
                extras = resolvedExtras,
                intentFlags = if (forResume) {
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                } else {
                    config.defaultIntentFlags(emulator)
                },
                grantReadUriTo = grantUris,
                clipDataUri = documentUri ?: uri.takeUnless { bindsPath }
            )
        }

        val hasUriExtra = fileUri != null || documentUri != null
        val grantUris = mutableListOf<Uri>()
        var clipDataUri: Uri? = null
        if (hasUriExtra) {
            val providerUri = fileUri ?: getFileUri(romFile)
            grantUris += providerUri
            if (documentUri != null) {
                grantUris += documentUri!!
            }
            clipDataUri = documentUri ?: providerUri
        }

        var defaultDataUri: Uri? = null
        when (config.defaultDataBinding) {
            RomBindingFormat.FILE_PROVIDER -> {
                val providerUri = fileUri ?: getFileUri(romFile)
                defaultDataUri = providerUri
                if (providerUri !in grantUris) grantUris += providerUri
            }
            RomBindingFormat.DOCUMENT_URI -> {
                val docUri = documentUri ?: getDocumentUri(romFile)
                if (docUri != null) {
                    defaultDataUri = docUri
                    if (docUri !in grantUris) grantUris += docUri
                }
            }
            RomBindingFormat.ABSOLUTE_PATH -> {
                defaultDataUri = Uri.parse(romFile.absolutePath)
            }
            RomBindingFormat.NONE, null -> {}
        }
        val needsGrantFlag = hasUriExtra ||
            config.defaultDataBinding == RomBindingFormat.FILE_PROVIDER ||
            config.defaultDataBinding == RomBindingFormat.DOCUMENT_URI

        val grantFlag = if (needsGrantFlag) Intent.FLAG_GRANT_READ_URI_PERMISSION else 0

        return EffectiveLaunchCommand(
            action = emulator.launchAction,
            packageName = emulator.packageName,
            activityClass = config.activityClass,
            dataUri = defaultDataUri,
            extras = resolvedExtras,
            intentFlags = if (forResume) {
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or grantFlag
            } else {
                config.defaultIntentFlags(emulator) or grantFlag
            },
            grantReadUriTo = grantUris,
            clipDataUri = clipDataUri
        )
    }

    private fun demoteContentUrisToFilePaths(command: EffectiveLaunchCommand, romFile: File): EffectiveLaunchCommand {
        val absolutePath = romFile.absolutePath
        val pathUri = Uri.parse(absolutePath)
        val isContentUri = { uri: Uri? -> uri?.scheme == "content" }

        val newDataUri = if (isContentUri(command.dataUri)) pathUri else command.dataUri
        val newExtras = command.extras.map { extra ->
            if (extra is ResolvedExtra.UriExtra && isContentUri(extra.uri)) {
                ResolvedExtra.StringExtra(extra.key, absolutePath)
            } else extra
        }

        return command.copy(
            dataUri = newDataUri,
            clipDataUri = null,
            extras = newExtras,
            grantReadUriTo = emptyList()
        )
    }

    private sealed class ShellLaunchOutcome {
        data class Success(val stubIntent: Intent) : ShellLaunchOutcome()
        object Rejected : ShellLaunchOutcome()
    }

    private fun launchViaShell(command: EffectiveLaunchCommand): ShellLaunchOutcome {
        command.grantLaunchReads(context)

        val argv = command.toShellArgv()
        Logger.debug(TAG, "Shell command: ${argv.last()}")

        try {
            val process = ProcessBuilder(*argv).redirectErrorStream(true).start()
            val output = process.inputStream.bufferedReader().use { it.readText() }.trim()
            val exitCode = process.waitFor()
            if (exitCode != 0) {
                Logger.debug(TAG, "Shell launch exit=$exitCode output=$output")
                return ShellLaunchOutcome.Rejected
            }
            if (output.isNotEmpty()) {
                Logger.debug(TAG, "Shell launch output: $output")
            }
        } catch (e: Exception) {
            Logger.debug(TAG, "Shell exec threw for ${command.packageName}: ${e.message}")
            return ShellLaunchOutcome.Rejected
        }

        val stub = Intent(Intent.ACTION_VIEW).apply {
            this.component = ComponentName(
                command.packageName,
                command.activityClass ?: command.packageName
            )
            putExtra(EXTRA_ALREADY_LAUNCHED, true)
        }
        return ShellLaunchOutcome.Success(stub)
    }

    private fun commandForCustomScheme(
        emulator: EmulatorDef,
        romFile: File,
        config: LaunchConfig.CustomScheme,
        forResume: Boolean
    ): EffectiveLaunchCommand {
        val uri = Uri.Builder()
            .scheme(config.scheme)
            .authority(config.authority)
            .path(config.pathPrefix + romFile.absolutePath)
            .build()

        return EffectiveLaunchCommand(
            action = emulator.launchAction,
            packageName = emulator.packageName,
            activityClass = null,
            categories = emptyList(),
            dataUri = uri,
            intentFlags = if (forResume) {
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            } else {
                config.defaultIntentFlags(emulator)
            }
        )
    }

    private fun commandForVita3K(
        emulator: EmulatorDef,
        romFile: File,
        config: LaunchConfig.Vita3K
    ): EffectiveLaunchCommand {
        val titleId = extractVitaTitleId(romFile)
        val extras = if (titleId != null) {
            Logger.debug(TAG, "Vita3K: titleId=$titleId from ${romFile.name}")
            listOf(ResolvedExtra.StringArrayExtra("AppStartParameters", arrayOf("-r", titleId)))
        } else {
            Logger.debug(TAG, "Vita3K: no titleId in ${romFile.name}, opening emulator only")
            emptyList()
        }

        return EffectiveLaunchCommand(
            action = emulator.launchAction,
            packageName = emulator.packageName,
            activityClass = config.activityClass,
            categories = emptyList(),
            extras = extras,
            intentFlags = config.defaultIntentFlags(emulator)
        )
    }

    private fun extractVitaTitleId(romFile: File): String? {
        val filename = romFile.nameWithoutExtension

        val bracketPattern = Regex("""\[([A-Z]{4}\d{5})\]""")
        bracketPattern.find(filename)?.let { return it.groupValues[1] }

        val prefixPattern = Regex("""^([A-Z]{4}\d{5})""")
        prefixPattern.find(filename)?.let { return it.groupValues[1] }

        if (romFile.extension.equals("zip", ignoreCase = true)) {
            extractTitleIdFromZip(romFile)?.let { return it }
        }

        return null
    }

    private fun extractTitleIdFromZip(zipFile: File): String? {
        val titleIdPattern = Regex("""^([A-Z]{4}\d{5})/?""")
        return try {
            java.util.zip.ZipFile(zipFile).use { zip ->
                zip.entries().asSequence()
                    .mapNotNull { entry ->
                        titleIdPattern.find(entry.name)?.groupValues?.get(1)
                    }
                    .firstOrNull()
            }
        } catch (e: Exception) {
            Logger.warn(TAG, "Failed to read zip for titleId: ${zipFile.name}", e)
            null
        }
    }

    private fun commandForScummVM(emulator: EmulatorDef, romFile: File, forResume: Boolean): EffectiveLaunchCommand? {
        val gameId = findScummVMGameId(romFile)
        if (gameId == null) {
            Logger.error(TAG, "[ScummVM] No .scummvm file found for: ${romFile.name}")
            return null
        }

        Logger.debug(TAG, "[ScummVM] Found game ID: $gameId")

        return EffectiveLaunchCommand(
            action = Intent.ACTION_MAIN,
            packageName = emulator.packageName,
            activityClass = "org.scummvm.scummvm.SplashActivity",
            categories = emptyList(),
            dataUri = Uri.fromParts("scummvm", gameId, null),
            intentFlags = if (forResume) {
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            } else {
                LaunchConfig.ScummVM.defaultIntentFlags(emulator)
            }
        )
    }

    private fun findScummVMGameId(romFile: File): String? {
        if (romFile.extension.equals("scummvm", ignoreCase = true)) {
            return readScummVMFile(romFile)
        }

        if (romFile.isDirectory) {
            val scummvmFile = romFile.listFiles()?.find {
                it.extension.equals("scummvm", ignoreCase = true)
            }
            if (scummvmFile != null) {
                return readScummVMFile(scummvmFile)
            }
        }

        val parentDir = romFile.parentFile
        if (parentDir != null) {
            val scummvmFile = parentDir.listFiles()?.find {
                it.extension.equals("scummvm", ignoreCase = true)
            }
            if (scummvmFile != null) {
                return readScummVMFile(scummvmFile)
            }
        }

        if (romFile.extension.equals("zip", ignoreCase = true)) {
            findScummVMGameIdInZip(romFile)?.let {
                Logger.debug(TAG, "[ScummVM] Found game ID in zip: $it")
                return it
            }
        }

        if (romFile.extension.equals("7z", ignoreCase = true)) {
            findScummVMGameIdIn7z(romFile)?.let {
                Logger.debug(TAG, "[ScummVM] Found game ID in 7z: $it")
                return it
            }
        }

        val derived = (if (romFile.isDirectory) romFile.name else romFile.nameWithoutExtension)
            .lowercase()
            .takeIf { it.isNotBlank() }
        if (derived != null) {
            Logger.debug(TAG, "[ScummVM] No .scummvm stub found; deriving game ID from name: $derived")
            return derived
        }

        return null
    }

    private fun findScummVMGameIdIn7z(file: File): String? {
        return try {
            org.apache.commons.compress.archivers.sevenz.SevenZFile.builder().setFile(file).get().use { sevenZ ->
                var entry = sevenZ.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory && entry.name.endsWith(".scummvm", ignoreCase = true)) {
                        val content = sevenZ.getInputStream(entry).bufferedReader().readText().trim()
                        return@use if (content.isNotEmpty()) parseScummVMGameId(content) else null
                    }
                    entry = sevenZ.nextEntry
                }
                null
            }
        } catch (e: Exception) {
            Logger.warn(TAG, "[ScummVM] Failed to read .scummvm from 7z: ${file.name}", e)
            null
        }
    }

    private fun findScummVMGameIdInZip(zipFile: File): String? {
        return try {
            java.util.zip.ZipFile(zipFile).use { zip ->
                val scummvmEntry = zip.entries().asSequence().find { entry ->
                    entry.name.endsWith(".scummvm", ignoreCase = true)
                }
                if (scummvmEntry != null) {
                    val content = zip.getInputStream(scummvmEntry).bufferedReader().readText().trim()
                    if (content.isNotEmpty()) parseScummVMGameId(content) else null
                } else {
                    null
                }
            }
        } catch (e: Exception) {
            Logger.warn(TAG, "[ScummVM] Failed to read .scummvm from zip: ${zipFile.name}", e)
            null
        }
    }

    private fun readScummVMFile(file: File): String? {
        return try {
            val content = file.readText().trim()
            if (content.isEmpty()) return null
            parseScummVMGameId(content)
        } catch (e: Exception) {
            Logger.warn(TAG, "[ScummVM] Failed to read .scummvm file: ${file.name}", e)
            null
        }
    }

    private fun parseScummVMGameId(content: String): String {
        val colonIndex = content.indexOf(':')
        return if (colonIndex != -1) content.substring(colonIndex + 1) else content
    }

    private fun getFileUri(file: File): Uri {
        val resolved = try { file.canonicalFile } catch (_: Exception) { file }
        return try {
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                resolved
            ).also {
                Logger.debug(TAG, "FileProvider URI created for ${resolved.name}")
            }
        } catch (e: IllegalArgumentException) {
            Logger.error(TAG, "FileProvider failed for ${resolved.name}, file may not be launchable", e)
            throw e
        }
    }

    private fun installedBuildNumber(packageName: String): Int? = runCatching {
        buildNumberOf(context.packageManager.getPackageInfo(packageName, 0).versionName)
    }.getOrNull()

    private fun getDocumentUri(file: File): Uri? {
        val (volumeId, relativePath) = StoragePathUtils.extractVolumeAndPath(file.absolutePath)
            ?: run {
                Logger.warn(TAG, "Cannot build document URI for non-documentable path: ${file.absolutePath}")
                return null
            }
        return DocumentsContract.buildDocumentUri(
            "com.android.externalstorage.documents",
            "$volumeId:$relativePath"
        )
    }

    private fun resolveViewActivity(command: EffectiveLaunchCommand, pathOverride: String?): String? {
        val dataUri = command.dataUri ?: return null
        val uri = if (pathOverride == null) dataUri else dataUri.buildUpon().path(pathOverride).build()
        val intent = Intent(command.action)
        intent.setPackage(command.packageName)
        command.categories.forEach { intent.addCategory(it) }
        if (command.mimeType != null) intent.setDataAndType(uri, command.mimeType) else intent.data = uri
        return context.packageManager
            .queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
            .filter { it.activityInfo.packageName == command.packageName }
            .map { it.activityInfo.name }
            .distinct()
            .singleOrNull()
    }

    private fun getMimeType(file: File): String {
        return "application/octet-stream"
    }

    suspend fun buildInstallIntent(game: GameEntity, file: File): Intent? {
        val emulator = resolveEmulator(game) ?: return null

        Logger.debug(TAG, "buildInstallIntent: emulator=${emulator.displayName}, file=${file.name}")

        val uri = getFileUri(file)
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "*/*")
            setPackage(emulator.packageName)
            addCategory(Intent.CATEGORY_DEFAULT)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    suspend fun buildBatchInstallIntent(game: GameEntity, files: List<File>): Intent? {
        if (files.isEmpty()) return null

        val emulator = resolveEmulator(game) ?: return null

        Logger.debug(TAG, "buildBatchInstallIntent: emulator=${emulator.displayName}, files=${files.size}")

        val gameFile = game.localPath?.let { File(it) }
        if (gameFile == null || !gameFile.exists()) {
            Logger.warn(TAG, "buildBatchInstallIntent: base game file not found")
            return null
        }

        val gameUri = getFileUri(gameFile)
        val dlcUris = files.map { getFileUri(it) }

        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(gameUri, "*/*")
            setPackage(emulator.packageName)
            addCategory(Intent.CATEGORY_DEFAULT)

            clipData = ClipData.newRawUri(null, gameUri).apply {
                dlcUris.forEach { uri ->
                    addItem(ClipData.Item(uri))
                }
            }

            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    @Suppress("unused")
    private suspend fun killRetroArchProcess(packageName: String) {
        try {
            val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager

            activityManager.killBackgroundProcesses(packageName)

            @Suppress("DEPRECATION")
            val runningProcesses = activityManager.runningAppProcesses ?: emptyList()
            val isRunning = runningProcesses.any { it.processName == packageName }

            if (isRunning) {
                Logger.debug(TAG, "RetroArch running, attempting kill...")
                activityManager.killBackgroundProcesses(packageName)
                kotlinx.coroutines.delay(200)
            }

            Logger.debug(TAG, "Killed processes for RetroArch")
        } catch (e: Exception) {
            Logger.warn(TAG, "Failed to kill RetroArch process", e)
        }
    }

    private suspend fun validateAndResolveLaunchFile(game: GameEntity, romFile: File): File {
        if (romFile.extension.lowercase() != "m3u") return romFile

        if (!M3uManager.supportsM3u(game.platformSlug)) {
            val firstDisc = M3uManager.parseFirstDisc(romFile)
            if (firstDisc != null) {
                Logger.info(TAG, "${game.platformSlug} doesn't support m3u - using first disc: ${firstDisc.name}")
                repointUnlessOwned(game, firstDisc)
                return firstDisc
            }
            Logger.warn(TAG, "Could not parse first disc from m3u for ${game.platformSlug}")
        }

        val parentDir = romFile.parentFile ?: return romFile
        val siblingFiles = parentDir.listFiles() ?: return romFile

        val m3uLines = try {
            romFile.readLines().filter { it.isNotBlank() && !it.startsWith("#") }
        } catch (e: Exception) {
            Logger.warn(TAG, "Failed to read m3u: ${e.message}")
            emptyList()
        }

        val discFiles = siblingFiles.filter {
            !it.name.startsWith("._") && it.extension.lowercase() in setOf("cue", "gdi", "chd", "iso", "bin", "img")
        }
        val cueGdiFiles = discFiles.filter { it.extension.lowercase() in setOf("cue", "gdi") }
        val chdFiles = discFiles.filter { it.extension.lowercase() == "chd" }

        val launchableFiles = when {
            cueGdiFiles.isNotEmpty() -> cueGdiFiles
            chdFiles.isNotEmpty() -> chdFiles
            else -> discFiles.filter { it.extension.lowercase() in setOf("iso", "bin", "img") }
        }

        if (launchableFiles.size == 1) {
            val discFile = launchableFiles.first()
            if (!repointUnlessOwned(game, discFile)) return romFile
            Logger.info(TAG, "Single disc game - using ${discFile.name} instead of m3u")
            return discFile
        }

        val launchableNames = launchableFiles.map { it.name.lowercase() }.toSet()
        val allReferencesValid = m3uLines.all { line ->
            val refFile = File(parentDir, line)
            refFile.exists() && refFile.name.lowercase() in launchableNames
        }

        if (!allReferencesValid || m3uLines.size != launchableFiles.size) {
            val fallback = launchableFiles.minByOrNull { it.name }
            if (fallback != null && repointUnlessOwned(game, fallback)) {
                Logger.warn(TAG, "Invalid m3u detected - falling back to ${fallback.name}")
                return fallback
            }
        }

        return romFile
    }

    private suspend fun repointUnlessOwned(game: GameEntity, target: File): Boolean {
        if (RomPathOwners.load(gameDao).isOwnedByOtherThan(target.absolutePath, game.id)) {
            Logger.warn(TAG, "Kept ${game.title} on its own path: ${target.name} belongs to another game")
            return false
        }
        if (!game.source.isUserLibrary) {
            gameDao.updateLocalPath(game.id, target.absolutePath, game.source, game.fileOrigin)
        }
        return true
    }

    @Suppress("UNUSED_PARAMETER")
    private fun getRomCacheDir(platformSlug: String, gameId: Long, cacheKey: String): File {
        return File(context.filesDir, "rom_cache/$platformSlug/$gameId/$cacheKey")
    }

    private fun findCachedRom(cacheDir: File): File? {
        if (!cacheDir.exists() || !cacheDir.isDirectory) return null
        return cacheDir.listFiles()
            ?.filter { it.isFile && !it.name.startsWith(".") }
            ?.maxByOrNull { it.lastModified() }
    }

    private suspend fun extractArchiveIfNeeded(romFile: File, game: GameEntity, cacheKey: String): File {
        if (!ZipExtractor.isArchiveFile(romFile)) {
            return romFile
        }

        if (ZipExtractor.usesZipAsRomFormat(game.platformSlug)) {
            Logger.debug(TAG, "Platform ${game.platformSlug} uses ZIP as ROM format, skipping extraction")
            return romFile
        }

        val cacheDir = getRomCacheDir(game.platformSlug, game.id, cacheKey)
        val cachedRom = findCachedRom(cacheDir)

        if (cachedRom != null && cachedRom.exists()) {
            Logger.info(TAG, "Using cached extraction: ${cachedRom.name}")
            return cachedRom
        }

        val validation = ZipExtractor.validateArchive(romFile)
        if (validation is ZipExtractor.ArchiveValidationResult.Invalid) {
            Logger.error(
                TAG,
                "Archive ${romFile.name} failed validation before launch: ${validation.reason}"
            )
            return romFile
        }

        Logger.info(TAG, "Extracting archive to cache: ${romFile.name}")

        return try {
            cacheDir.mkdirs()

            val extractedFile = if (ZipExtractor.shouldExtractArchive(romFile, game.platformSlug)) {
                val gameTitle = game.title.ifEmpty { romFile.nameWithoutExtension }
                val extracted = ZipExtractor.extractFolderRom(
                    archiveFilePath = romFile,
                    gameTitle = gameTitle,
                    platformDir = cacheDir,
                    platformSlug = game.platformSlug
                )
                File(extracted.launchPath)
            } else {
                extractSingleFileArchive(romFile, cacheDir)
            }

            if (extractedFile.exists()) {
                Logger.info(TAG, "Extracted to cache: ${extractedFile.name}")
                attributionRepository.markDirty(StorageCategory.ROM_EXTRACTION)
                extractedFile
            } else {
                Logger.error(TAG, "Extraction failed: extracted file doesn't exist: ${extractedFile.absolutePath}")
                cacheDir.deleteRecursively()
                attributionRepository.markDirty(StorageCategory.ROM_EXTRACTION)
                romFile
            }
        } catch (e: Exception) {
            Logger.error(TAG, "Failed to extract archive: ${e.message}", e)
            cacheDir.deleteRecursively()
            attributionRepository.markDirty(StorageCategory.ROM_EXTRACTION)
            romFile
        }
    }

    private fun extractSingleFileArchive(archiveFile: File, targetDir: File): File {
        if (ZipExtractor.isSevenZFile(archiveFile)) {
            return extractSingleFile7z(archiveFile, targetDir)
        }

        java.util.zip.ZipFile(archiveFile).use { zip ->
            val entry = ArchiveRomNaming.primaryZipEntry(zip)
                ?: throw IllegalStateException("Archive is empty")

            val fileName = ArchiveRomNaming.launchFileName(entry.name)
            val targetFile = File(targetDir, fileName)

            zip.getInputStream(entry).use { input ->
                targetFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }

            Logger.debug(TAG, "Extracted single file: ${entry.name} -> ${targetFile.name}")
            return targetFile
        }
    }

    private fun extractSingleFile7z(archiveFile: File, targetDir: File): File {
        org.apache.commons.compress.archivers.sevenz.SevenZFile.builder()
            .setFile(archiveFile)
            .get()
            .use { sevenZ ->
                var entry = sevenZ.nextEntry
                while (entry != null) {
                    if (ArchiveRomNaming.isUsableEntry(entry.name, entry.isDirectory)) {
                        val fileName = ArchiveRomNaming.launchFileName(entry.name)
                        val targetFile = File(targetDir, fileName)

                        targetFile.outputStream().use { output ->
                            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                            val inputStream = sevenZ.getInputStream(entry)
                            var bytes = inputStream.read(buffer)
                            while (bytes >= 0) {
                                output.write(buffer, 0, bytes)
                                bytes = inputStream.read(buffer)
                            }
                        }

                        Logger.debug(TAG, "Extracted single file from 7z: ${entry.name} -> ${targetFile.name}")
                        return targetFile
                    }
                    entry = sevenZ.nextEntry
                }
            }
        throw IllegalStateException("No valid files found in 7z archive")
    }

    private companion object {
        const val PRIMARY_CACHE_KEY = "base"
        const val RETROARCH_ID_PREFIX = "retroarch"
        fun variantCacheKey(fileId: Long) = "v$fileId"
        val UPDATE_DLC_SUFFIX = Regex("(?i)[ _-]+(update|dlc)([ _-]?\\d+)?$")
        val UPDATE_DLC_TAG = Regex("(?i)\\[(upd|update|dlc)]")
    }

    /**
     * Returns the base rom's new location when the layout pass moved it, so the caller launches
     * from the file that now exists rather than the path it resolved before the move.
     */
    private suspend fun consolidateExtContent(game: GameEntity, emulator: EmulatorDef): File? {
        if (!extContentOrganizer.isExtcontentEmulator(emulator.id, game.platformSlug)) return null
        val platformDir = platformFolderResolver.downloadDirForPlatform(game.platformId, game.platformSlug)
            ?: return null
        if (extContentOrganizer.usesCombinedLayout(game.platformId, game.platformSlug)) {
            extContentOrganizer.enforceCombinedLayout(game, platformDir)?.let { return it }
        }
        val romPath = game.localPath ?: return null
        extContentOrganizer.consolidate(romPath, platformDir)
        return null
    }
}
