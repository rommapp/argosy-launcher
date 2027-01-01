package com.nendo.argosy.data.repository

import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.UserManager
import android.util.Log
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import com.nendo.argosy.data.download.ZipExtractor
import com.nendo.argosy.data.emulator.M3uManager
import com.nendo.argosy.data.emulator.NativeBuildApp
import com.nendo.argosy.data.emulator.PeanutsBuilds
import com.nendo.argosy.util.DiscSheets
import com.nendo.argosy.util.FileNames
import com.nendo.argosy.util.deleteRomTree
import com.nendo.argosy.data.local.dao.GameArtDao
import com.nendo.argosy.data.local.dao.GameChangeDao
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.GameDiscDao
import com.nendo.argosy.data.local.dao.GameFileDao
import com.nendo.argosy.data.local.dao.GameScreenshotDao
import com.nendo.argosy.data.local.dao.LibraryWallCover
import com.nendo.argosy.data.local.dao.PlatformDao
import com.nendo.argosy.data.local.dao.PlatformShowcaseStats
import com.nendo.argosy.data.local.dao.UserRomsHiddenDao
import com.nendo.argosy.data.local.dao.coverPathsForGamesChunked
import com.nendo.argosy.data.local.dao.firstWithCover
import com.nendo.argosy.data.local.dao.forGames
import com.nendo.argosy.data.local.dao.getByIdsChunked
import com.nendo.argosy.data.local.dao.getListedByIdsChunked
import com.nendo.argosy.data.local.dao.getByIgdbIdsChunked
import com.nendo.argosy.data.local.dao.resolved
import com.nendo.argosy.data.local.dao.resolvedFor
import com.nendo.argosy.data.local.dao.statsForGamesChunked
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.GameFileEntity
import com.nendo.argosy.data.local.entity.GameListItem
import com.nendo.argosy.data.local.entity.GameNames
import com.nendo.argosy.data.local.entity.GameScreenshotEntity
import com.nendo.argosy.data.local.entity.PlatformEntity
import com.nendo.argosy.data.platform.PlatformFolderResolver
import com.nendo.argosy.data.model.FileOrigin
import com.nendo.argosy.data.model.ResolvedGameArt
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.model.VariantCategory
import com.nendo.argosy.data.preferences.StoragePreferencesRepository
import com.nendo.argosy.data.remote.romm.RomMRepository
import com.nendo.argosy.data.remote.romm.RomMResult
import com.nendo.argosy.data.storage.RomPathOwners
import com.nendo.argosy.data.storage.StorageAttributionRepository
import com.nendo.argosy.data.storage.StorageCategory
import com.nendo.argosy.data.storage.StorageVolumeHealth
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "GameRepository"
private const val COVER_RATIO_TOLERANCE = 0.001f
private const val VALIDATION_COALESCE_MS = 10_000L

data class PlatformStats(
    val platformId: Long,
    val platformName: String,
    val totalGames: Int,
    val downloadedGames: Int,
    val downloadedSize: Long
)

@Singleton
class GameRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val gameDao: GameDao,
    private val userRomsHiddenDao: UserRomsHiddenDao,
    private val gameDiscDao: GameDiscDao,
    private val gameFileDao: GameFileDao,
    private val platformDao: PlatformDao,
    private val romMRepository: RomMRepository,
    private val overlayWriter: GameUserOverlayWriter,
    private val storagePreferencesRepository: StoragePreferencesRepository,
    private val fileAccessLayer: com.nendo.argosy.data.storage.FileAccessLayer,
    private val volumeHealth: StorageVolumeHealth,
    private val attributionRepository: StorageAttributionRepository,
    private val gameArtDao: GameArtDao,
    private val gameScreenshotDao: GameScreenshotDao,
    private val platformFolderResolver: PlatformFolderResolver,
    private val gameChangeDao: GameChangeDao,
    private val peanutsBuilds: dagger.Lazy<PeanutsBuilds>
) {
    private val legacyDownloadDir: File get() = platformFolderResolver.legacyAppDownloadsDir

    private val validationMutex = Mutex()
    private val validationPass = AtomicInteger()
    private var lastValidationAt = 0L

    /**
     * The folder [platformId]'s roms download into, or null while no game folder is set or the
     * platform is unknown.
     */
    suspend fun getDownloadDirForPlatformId(platformId: Long): File? = withContext(Dispatchers.IO) {
        val platform = platformDao.getById(platformId) ?: return@withContext null
        platformFolderResolver.downloadDirForPlatform(platformId, platform.slug)?.also { it.mkdirs() }
    }

    private suspend fun candidateRootsFor(platform: PlatformEntity): List<File> {
        if (platformFolderResolver.storageBase() == null) return emptyList()
        return platformFolderResolver.romRootsForPlatform(platform.id, platform.slug)
    }

    private suspend fun getGlobalDownloadDir(): File? = platformFolderResolver.storageBase()

    private fun isStorageReady(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val userManager = context.getSystemService(Context.USER_SERVICE) as UserManager
            if (!userManager.isUserUnlocked) return false
        }
        return Environment.getExternalStorageState() == Environment.MEDIA_MOUNTED
    }

    suspend fun awaitStorageReady(timeoutMs: Long = 10_000L): Boolean {
        if (isStorageReady()) {
            Log.d(TAG, "Storage already ready")
            return true
        }

        Log.d(TAG, "Storage not ready, waiting up to ${timeoutMs}ms")

        return withTimeoutOrNull(timeoutMs) {
            while (!isStorageReady()) {
                delay(500)
            }
            true
        } ?: run {
            Log.w(TAG, "Timeout waiting for storage")
            false
        }
    }

    private fun normalizeForMatch(name: String): String = FileNames.normalizeForMatch(name)

    private fun titlesMatch(a: String, b: String): Boolean {
        return normalizeForMatch(a) == normalizeForMatch(b)
    }

    /**
     * Match a local file against a RomM-reported filename (game.rommFileName).
     * RomM stores the canonical filename its server has on disk, so users who
     * point Argosy at an existing RomM-synced library (e.g. ES-DE-style flat
     * folders) get exact matches including region and revision suffixes.
     * Compares both with and without extension in case Argosy post-processed
     * the download (e.g. rename-by-magic turning .zip into .chd).
     */
    private fun filenamesMatch(localName: String, rommFileName: String?): Boolean {
        if (rommFileName.isNullOrBlank()) return false
        if (localName.equals(rommFileName, ignoreCase = true)) return true
        val localStem = localName.substringBeforeLast('.')
        val rommStem = rommFileName.substringBeforeLast('.')
        return localStem.isNotEmpty() && localStem.equals(rommStem, ignoreCase = true)
    }

    /**
     * Single source of truth for "which local file belongs to this game?" -- prefer
     * the exact RomM-reported filename and fall back to title-normalized matching
     * for legacy entries (pre-beta.44 rommFileName) or user-downloaded files that
     * weren't synced from RomM.
     */
    private fun findLocalFileForGame(files: List<File>, game: GameEntity): File? {
        files.find { filenamesMatch(it.name, game.rommFileName) }?.let { return it }
        return files.find { titlesMatch(it.nameWithoutExtension, game.title) }
    }

    private fun findPrimaryRomInFolder(folder: File, platform: PlatformEntity?): File? {
        val rootEntries = folder.listFiles() ?: return null
        val rootFiles = rootEntries.filter { it.isFile }

        val m3uFile = rootFiles.find { it.extension.lowercase() == "m3u" }
        if (m3uFile != null) {
            return M3uManager.parseFirstDisc(m3uFile)
        }

        if (platform == null) return null
        val platformSlug = platform.slug
        val validExtensions = platform.romExtensions
            .split(",")
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
            .toSet()

        val topLevelRoms = rootFiles.filter { it.extension.lowercase() in validExtensions }
        val topLevelMatch = topLevelRoms.filter { DiscSheets.isLoader(it.name) }.minByOrNull { it.name }
            ?: topLevelRoms.maxByOrNull { it.length() }
        if (topLevelMatch != null) return topLevelMatch

        if (platformSlug == "wiiu") {
            val codeDir = rootEntries.firstOrNull { it.isDirectory && it.name.equals("code", ignoreCase = true) }
            if (codeDir != null) {
                val rpx = codeDir.listFiles()
                    ?.filter { it.isFile && it.extension.equals("rpx", ignoreCase = true) }
                    ?.maxByOrNull { it.length() }
                if (rpx != null) return rpx
            }
        }

        return null
    }

    private suspend fun resolveFileFallback(
        game: GameEntity,
        originalPath: String,
        owners: RomPathOwners
    ): String? {
        val fileName = File(originalPath).name
        val candidateDirs = platformFolderResolver.romRootsForPlatform(game.platformId, game.platformSlug) +
            File(legacyDownloadDir, game.platformSlug)
        val folderName = File(originalPath).parentFile?.name

        for (dir in candidateDirs) {
            if (!dir.exists()) continue
            val candidates = listOfNotNull(
                File(dir, fileName),
                folderName?.let { File(File(dir, it), fileName) }
            )
            val found = candidates.firstOrNull { it.exists() && !owners.isOwnedByOtherThan(it.absolutePath, game.id) }
            if (found != null) return found.absolutePath
        }
        return null
    }

    private fun isGamePathValid(path: String, platformSlug: String): Boolean {
        return fileAccessLayer.exists(path)
    }

    /**
     * Whether every root this library can hold roms in currently answers as mounted and listable.
     * Any sweep that removes rows because their files were not found reads this once, before it
     * touches anything, so an unmounted card cannot be mistaken for an emptied library.
     */
    suspend fun romStorageVolumesReadable(): Boolean = withContext(Dispatchers.IO) {
        val roots = buildSet {
            add(legacyDownloadDir.absolutePath)
            storagePreferencesRepository.preferences.first().romStoragePath?.let { add(it) }
            platformDao.getAllPlatforms().forEach { platform ->
                platform.customRomPath?.let { add(it) }
            }
        }.filter { it.startsWith("/") }
        volumeHealth.newProbe().allVolumesReadable(roots)
    }

    /**
     * Links games with no recorded path to entries already on disk, one platform at a time.
     *
     * Only empty paths are filled. A game that already points somewhere is never repointed by a
     * scan, so a library the user chose not to migrate keeps working.
     */
    private suspend fun claimInto(platform: PlatformEntity, games: List<GameEntity>): Int {
        val roots = candidateRootsFor(platform)
        val entries = mutableMapOf<ClaimCandidate, File>()
        for (root in roots) {
            val listed = root.listFiles() ?: continue
            for (entry in listed) {
                if (entry.isFile && entry.name.endsWith(".tmp")) continue
                if (entry.name.startsWith("._")) continue
                entries.putIfAbsent(ClaimCandidate(entry.name, entry.isDirectory), entry)
            }
        }
        if (entries.isEmpty()) return 0

        val targets = games.map { ClaimTarget(it.id, it.rommFileName, it.title) }
        val claims = claimLocalEntries(targets, entries.keys.toList())
        val owners = RomPathOwners.load(gameDao)
        val claimedThisPass = mutableSetOf<String>()
        var discovered = 0

        for (game in games) {
            val candidate = claims[game.id] ?: continue
            val entry = entries[candidate] ?: continue
            val resolved = if (candidate.isDirectory) {
                findPrimaryRomInFolder(entry, platform)
            } else {
                entry
            } ?: continue
            if (owners.isOwnedByOtherThan(resolved.absolutePath, game.id) || resolved.absolutePath in claimedThisPass) {
                Log.d(TAG, "Discovery skipped: ${game.title} -> ${entry.name} already belongs to another game")
                continue
            }
            claimedThisPass += resolved.absolutePath
            gameDao.updateLocalPath(game.id, resolved.absolutePath, GameSource.ROMM_SYNCED, FileOrigin.ADOPTED)
            discovered++
            Log.d(TAG, "Discovered: ${game.title} -> ${entry.name}")
        }
        return discovered
    }

    suspend fun discoverLocalFiles(): Int? = claimUnlinkedLocalFiles().also { peanutsBuilds.get().refresh() }

    private suspend fun claimUnlinkedLocalFiles(): Int? = withContext(Dispatchers.IO) {
        if (!isStorageReady()) {
            Log.w(TAG, "discoverLocalFiles: storage not ready, skipping")
            return@withContext null
        }

        val startTime = System.currentTimeMillis()
        val gamesWithoutPath = gameDao.getGamesWithRommIdButNoPath()
        if (gamesWithoutPath.isEmpty()) return@withContext 0

        val gamesByPlatformId = gamesWithoutPath.groupBy { it.platformId }
        var discovered = 0

        for ((platformId, games) in gamesByPlatformId) {
            val platform = platformDao.getById(platformId) ?: continue
            discovered += claimInto(platform, games)
        }

        val elapsed = System.currentTimeMillis() - startTime
        Log.d(TAG, "Discovery complete: $discovered files found in ${elapsed}ms")
        discovered
    }

    /**
     * Clears the pointers of downloaded games whose file is gone, and flags `LOCAL_ONLY` games
     * whose file is gone as missing. Returns the number cleared or flagged, or null when no pass
     * walked the rows. [force] requests a pass of the caller's own.
     */
    suspend fun validateLocalFiles(force: Boolean = false): Int? {
        val requestedAt = validationPass.get()
        return validationMutex.withLock {
            if (!withContext(Dispatchers.IO) { isStorageReady() }) {
                Log.w(TAG, "validateLocalFiles: storage not ready, skipping")
                return@withLock null
            }
            if (!force) {
                if (validationPass.get() != requestedAt) return@withLock 0
                val sinceLast = System.currentTimeMillis() - lastValidationAt
                if (lastValidationAt > 0L && sinceLast < VALIDATION_COALESCE_MS) return@withLock 0
            }
            validationPass.incrementAndGet()
            val invalidated = runValidation()
            lastValidationAt = System.currentTimeMillis()
            invalidated
        }
    }

    private suspend fun runValidation(): Int = withContext(Dispatchers.IO) {
        val probe = volumeHealth.newProbe()
        val startTime = System.currentTimeMillis()
        val gamesWithPaths = gameDao.getGamesWithLocalPathInfo()
        var invalidated = 0
        var reclaimed = 0
        var withheld = 0
        for (info in gamesWithPaths) {
            val path = info.localPath ?: continue
            if (isGamePathValid(path, info.platformSlug)) continue
            if (!probe.isGenuinelyAbsent(path)) {
                withheld++
                continue
            }
            if (info.source == GameSource.LOCAL_ONLY) {
                gameDao.setLocalFilePresent(listOf(info.id), present = false)
                invalidated++
                continue
            }
            gameDao.clearLocalPath(info.id)
            if (validateAndDiscoverGame(info.id)) {
                reclaimed++
                Log.d(TAG, "Reclaimed game ${info.id}: found a new path for ($path)")
            } else {
                invalidated++
                Log.d(TAG, "Invalidated game ${info.id}: path no longer valid ($path)")
            }
        }
        var invalidatedFiles = 0
        for (row in gameFileDao.getAllWithLocalPath()) {
            val path = row.localPath ?: continue
            if (fileAccessLayer.exists(path)) continue
            if (!probe.isGenuinelyAbsent(path)) {
                withheld++
                continue
            }
            gameFileDao.clearLocalPath(row.id)
            gameDao.markChanged(row.gameId)
            invalidatedFiles++
            Log.d(TAG, "Invalidated file row ${row.id} (${row.fileName}): path no longer valid ($path)")
        }
        val elapsed = System.currentTimeMillis() - startTime
        Log.d(TAG, "Validation complete: $invalidated of ${gamesWithPaths.size} games ($reclaimed reclaimed) and $invalidatedFiles file rows invalidated in ${elapsed}ms")
        if (withheld > 0) {
            Log.w(TAG, "validateLocalFiles: kept $withheld pointers whose volume could not be read")
        }
        invalidated + invalidatedFiles
    }

    /**
     * Rewrites stale rom, variant and single-disc m3u pointers under the validation lock, so a
     * pass and a [validateLocalFiles] sweep never interleave. Returns false without touching
     * anything when storage is not ready yet.
     */
    suspend fun repairLibraryPointers(): Boolean {
        if (!isStorageReady()) return false
        validationMutex.withLock {
            repairFolderRomPointers()
            repairVariantFilePointers()
            repairUnnecessaryM3uPointers()
        }
        return true
    }

    private suspend fun repairFolderRomPointers(): Int = withContext(Dispatchers.IO) {
        if (!isStorageReady()) {
            Log.w(TAG, "repairFolderRomPointers: storage not ready, skipping")
            return@withContext 0
        }

        val startTime = System.currentTimeMillis()
        val gamesWithPaths = gameDao.getGamesWithLocalPathInfo()
        val owners = RomPathOwners.load(gameDao)
        var repaired = 0
        for (info in gamesWithPaths) {
            val path = info.localPath ?: continue
            val rebased = rebaseToFolderBase(
                info.id, info.platformId, info.platformSlug, info.source, info.fileOrigin, path, owners
            ) ?: continue
            repaired++
            Log.i(TAG, "Repaired rom pointer for game ${info.id}: $path -> $rebased")
        }
        val elapsed = System.currentTimeMillis() - startTime
        if (repaired > 0) Log.i(TAG, "Repaired $repaired rom pointers in ${elapsed}ms")
        repaired
    }

    private suspend fun repairUnnecessaryM3uPointers(): Int = withContext(Dispatchers.IO) {
        if (!isStorageReady()) {
            Log.w(TAG, "repairUnnecessaryM3uPointers: storage not ready, skipping")
            return@withContext 0
        }

        val owners = RomPathOwners.load(gameDao)
        var repaired = 0
        for (info in gameDao.getGamesWithLocalPathInfo()) {
            val path = info.localPath ?: continue
            val m3u = File(path)
            if (!m3u.extension.equals("m3u", ignoreCase = true)) continue
            if (M3uManager.isMultiDiscContainer(m3u)) continue
            if (gameDao.getById(info.id)?.isMultiDisc == true) continue

            val replacement = M3uManager.parseFirstDisc(m3u)
            if (replacement == null) {
                Log.w(TAG, "Unnecessary m3u for game ${info.id} ($path) but no launch target found")
                continue
            }
            if (owners.isOwnedByOtherThan(replacement.absolutePath, info.id)) {
                Log.w(TAG, "Unnecessary m3u for game ${info.id} ($path) names a file another game uses")
                continue
            }

            gameDao.updateLocalPath(info.id, replacement.absolutePath, info.source, info.fileOrigin)
            gameDao.updateM3uPath(info.id, null)
            val removesPlaylist = !info.source.isUserLibrary &&
                m3u.absolutePath != replacement.absolutePath &&
                !owners.isOwnedByOtherThan(m3u.absolutePath, info.id)
            if (removesPlaylist) m3u.delete()
            repaired++
            Log.i(TAG, "Repaired unnecessary m3u for game ${info.id} (${info.platformSlug}): $path -> ${replacement.absolutePath}")
        }
        if (repaired > 0) Log.i(TAG, "Repaired $repaired unnecessary m3u pointers")
        repaired
    }

    private suspend fun rebaseToFolderBase(
        gameId: Long,
        platformId: Long,
        platformSlug: String,
        source: GameSource,
        fileOrigin: FileOrigin,
        localPath: String,
        owners: RomPathOwners
    ): String? {
        val file = File(localPath)
        val gameFolder = when {
            file.isDirectory -> file
            platformSlug !in VariantCategory.VARIANT_EXCLUDED_PLATFORMS &&
                file.parentFile?.name?.lowercase() in VariantCategory.CATEGORY_FOLDER_NAMES ->
                file.parentFile?.parentFile
            else -> return null
        } ?: return null
        if (platformFolderResolver.isPlatformRoot(gameFolder, platformId, platformSlug)) return null
        val base = findPrimaryRomInFolder(gameFolder, platformDao.getById(platformId)) ?: return null
        if (base.absolutePath == localPath) return null
        if (owners.isOwnedByOtherThan(base.absolutePath, gameId)) {
            Log.w(TAG, "Kept rom pointer for game $gameId: ${base.name} belongs to another game")
            return null
        }
        gameDao.updateLocalPath(gameId, base.absolutePath, source, fileOrigin)
        return base.absolutePath
    }

    private suspend fun repairVariantFilePointers(): Int = withContext(Dispatchers.IO) {
        if (!isStorageReady()) {
            Log.w(TAG, "repairVariantFilePointers: storage not ready, skipping")
            return@withContext 0
        }

        val startTime = System.currentTimeMillis()
        val missing = gameFileDao.getMissingFilesWithGameInfo()
        if (missing.isEmpty()) return@withContext 0
        Log.d(
            TAG,
            "repairVariantFilePointers: checking ${missing.size} entries without localPath " +
                "(query ${System.currentTimeMillis() - startTime}ms)"
        )

        val owners = RomPathOwners.load(gameDao)
        var repaired = 0
        for ((platformId, entries) in missing.groupBy { it.platformId }) {
            val platformSlug = entries.first().platformSlug
            val platformDir = getDownloadDirForPlatformId(platformId) ?: continue
            if (!platformDir.isDirectory) continue
            val fileIndex by lazy { buildPlatformFileIndex(platformDir) }
            val listings = HashMap<String, Map<String, File>>()

            for (entry in entries) {
                val folderCandidates = buildList {
                    entry.rommFileName?.takeIf { it.isNotBlank() }?.let { add(it) }
                    add(entry.gameTitle)
                }.distinct()
                val categoryCandidates =
                    (listOf(entry.category) + ZipExtractor.addonFolderNames(entry.category)).distinct()

                val found = folderCandidates.firstNotNullOfOrNull { folderName ->
                    categoryCandidates.firstNotNullOfOrNull { category ->
                        val categoryFolder = File(File(platformDir, folderName), category)
                        listings.getOrPut(categoryFolder.path) { listFilesByName(categoryFolder) }[entry.fileName]
                    }
                } ?: fileIndex[entry.fileName]
                ?: continue
                if (owners.isOwnedByOtherThan(found.absolutePath, entry.gameId)) continue

                gameFileDao.updateLocalPath(entry.fileId, found.absolutePath, Instant.now())
                repaired++
                Log.i(TAG, "Repaired variant pointer for file ${entry.fileId} (${entry.fileName}) -> ${found.absolutePath}")
            }
        }
        val elapsed = System.currentTimeMillis() - startTime
        Log.d(TAG, "repairVariantFilePointers: $repaired repaired in ${elapsed}ms")
        repaired
    }

    private fun listFilesByName(dir: File): Map<String, File> =
        dir.listFiles()?.filter { it.isFile }?.associateBy { it.name } ?: emptyMap()

    private fun buildPlatformFileIndex(platformDir: File): Map<String, File> {
        val index = HashMap<String, File>()
        platformDir.walkTopDown()
            .maxDepth(3)
            .filter { it.isFile && !it.name.startsWith("._") }
            .forEach { file -> if (file.name !in index) index[file.name] = file }
        return index
    }

    suspend fun checkGameFileExists(gameId: Long): Boolean = withContext(Dispatchers.IO) {
        val game = gameDao.getById(gameId) ?: return@withContext false
        val path = game.localPath ?: return@withContext false
        isGamePathValid(path, game.platformSlug)
    }

    suspend fun validateAndDiscoverGame(gameId: Long): Boolean = withContext(Dispatchers.IO) {
        val game = gameDao.getById(gameId) ?: return@withContext false

        if (game.localPath != null) {
            if (isGamePathValid(game.localPath, game.platformSlug)) {
                if (!File(game.localPath).isDirectory) {
                    rebaseToFolderBase(
                        game.id, game.platformId, game.platformSlug, game.source, game.fileOrigin, game.localPath,
                        RomPathOwners.load(gameDao)
                    )
                }
                return@withContext true
            }
            if (!volumeHealth.newProbe().isGenuinelyAbsent(game.localPath)) {
                Log.w(TAG, "Kept path for ${game.title}: volume could not be read")
                return@withContext true
            }
            if (game.source == GameSource.LOCAL_ONLY) {
                gameDao.setLocalFilePresent(listOf(gameId), present = false)
                return@withContext false
            }
            gameDao.clearLocalPath(gameId)
            Log.d(TAG, "Cleared invalid path for: ${game.title}")
        }

        if (game.rommId == null) return@withContext false

        val platform = platformDao.getById(game.platformId) ?: return@withContext false
        claimInto(platform, listOf(game)) > 0
    }

    suspend fun getDownloadedGamesSize(): Long = withContext(Dispatchers.IO) {
        gameDao.getGamesWithLocalPathInfo().sumOf { info ->
            info.localPath?.let { path ->
                val file = File(path)
                if (file.exists()) file.length() else 0L
            } ?: 0L
        }
    }

    suspend fun getDownloadedGamesCount(): Int = withContext(Dispatchers.IO) {
        gameDao.getGamesWithLocalPathIds().size
    }

    suspend fun getLocalOnlyGamesCount(): Int = withContext(Dispatchers.IO) {
        gameDao.countWithLocalPathBySource(GameSource.LOCAL_ONLY)
    }

    suspend fun countBox3dCapableGames(): Int = withContext(Dispatchers.IO) {
        gameDao.countBox3dCapable(hiddenOwnerId())
    }

    suspend fun getAvailableStorageBytes(): Long = withContext(Dispatchers.IO) {
        try {
            val downloadDir = getGlobalDownloadDir() ?: return@withContext 0L
            downloadDir.mkdirs()
            val stat = android.os.StatFs(downloadDir.absolutePath)
            stat.availableBytes
        } catch (_: Exception) {
            0L
        }
    }

    suspend fun getGamesWithLocalPaths(): List<GameEntity> = withContext(Dispatchers.IO) {
        gameDao.getByIdsChunked(gameDao.getGamesWithLocalPathIds())
    }

    suspend fun getGamesWithLocalPathInfo() = withContext(Dispatchers.IO) {
        gameDao.getGamesWithLocalPathInfo()
    }

    suspend fun getGamesWithLocalPathsForPlatform(platformId: Long): List<GameEntity> = withContext(Dispatchers.IO) {
        val ids = gameDao.getGamesWithLocalPathInfo()
            .filter { it.platformId == platformId }
            .map { it.id }
        gameDao.getByIdsChunked(ids)
    }


    suspend fun getVariantsForGame(gameId: Long): List<GameFileEntity> = withContext(Dispatchers.IO) {
        gameFileDao.getVariantsForGame(gameId)
    }

    suspend fun setLastPlayedVersion(gameId: Long, fileId: Long?) = withContext(Dispatchers.IO) {
        gameDao.updateLastPlayedFileId(gameId, fileId)
    }

    suspend fun updateLocalPath(gameId: Long, newPath: String) = withContext(Dispatchers.IO) {
        val game = gameDao.getById(gameId) ?: return@withContext
        gameDao.updateLocalPath(gameId, newPath, game.source, game.fileOrigin)
    }

    suspend fun clearLocalPath(gameId: Long) = withContext(Dispatchers.IO) {
        gameDao.clearLocalPath(gameId)
    }

    /**
     * Whether [path] is missing from a volume that answers as mounted and listable. Callers
     * outside this repository use it so an unreadable card never reads as deleted content.
     */
    suspend fun isPathGenuinelyAbsent(path: String): Boolean = withContext(Dispatchers.IO) {
        volumeHealth.newProbe().isGenuinelyAbsent(path)
    }

    /**
     * Drops the pointer, or flags a `LOCAL_ONLY` game's file as missing, only when [path] is
     * missing from a volume that can actually be read.
     * Returns whether it was dropped, so callers that count "missing" can tell a file the user
     * removed from one sitting on a card that is not answering.
     */
    suspend fun clearLocalPathIfGenuinelyAbsent(gameId: Long, path: String): Boolean =
        withContext(Dispatchers.IO) {
            if (!volumeHealth.newProbe().isGenuinelyAbsent(path)) {
                Log.w(TAG, "Kept pointer for game $gameId: volume could not be read ($path)")
                return@withContext false
            }
            if (gameDao.getById(gameId)?.source == GameSource.LOCAL_ONLY) {
                gameDao.setLocalFilePresent(listOf(gameId), present = false)
            } else {
                gameDao.clearLocalPath(gameId)
            }
            true
        }

    suspend fun getPlatformBreakdowns(): List<PlatformStats> = withContext(Dispatchers.IO) {
        val platforms = platformDao.observeAllPlatforms().first()
        val storageInfo = gameDao.getAllStorageInfo(overlayWriter.activeOwnerId())
        val byPlatform = storageInfo.groupBy { it.platformId }

        platforms.mapNotNull { platform ->
            val platformGames = byPlatform[platform.id] ?: return@mapNotNull null
            if (platformGames.isEmpty()) return@mapNotNull null

            val downloadedGames = platformGames.filter { it.localPath != null }
            val downloadedSize = downloadedGames.sumOf { info ->
                info.localPath?.let { path ->
                    val file = File(path)
                    if (file.exists()) file.length() else 0L
                } ?: 0L
            }

            PlatformStats(
                platformId = platform.id,
                platformName = platform.name,
                totalGames = platformGames.size,
                downloadedGames = downloadedGames.size,
                downloadedSize = downloadedSize
            )
        }.sortedByDescending { stats -> stats.totalGames }
    }

    suspend fun cleanupEmptyNumericFolders(): Int = withContext(Dispatchers.IO) {
        val downloadDir = getGlobalDownloadDir() ?: return@withContext 0
        if (!downloadDir.exists()) return@withContext 0

        var removed = 0
        downloadDir.listFiles { file -> file.isDirectory }?.forEach { dir ->
            if (dir.name.toLongOrNull() != null && dir.listFiles().isNullOrEmpty()) {
                if (dir.delete()) {
                    removed++
                    Log.d(TAG, "Removed empty numeric folder: ${dir.name}")
                }
            }
        }
        removed
    }

    suspend fun validateLocalFilesForPlatform(platformId: Long): Int = withContext(Dispatchers.IO) {
        if (!isStorageReady()) return@withContext 0

        val probe = volumeHealth.newProbe()
        val games = gameDao.getGamesWithLocalPathByPlatform(platformId)
        val owners = RomPathOwners.load(gameDao)
        var invalidated = 0
        var withheld = 0
        for (game in games) {
            val path = game.localPath ?: continue
            if (isGamePathValid(path, game.platformSlug)) continue
            val resolved = resolveFileFallback(game, path, owners)
            if (resolved != null) {
                gameDao.updateLocalPath(game.id, resolved, game.source, game.fileOrigin)
                Log.d(TAG, "Resolved (fallback): ${game.title} -> $resolved")
                continue
            }
            if (!probe.isGenuinelyAbsent(path)) {
                withheld++
                continue
            }
            if (game.source == GameSource.LOCAL_ONLY) {
                gameDao.setLocalFilePresent(listOf(game.id), present = false)
            } else {
                gameDao.clearLocalPath(game.id)
            }
            invalidated++
            Log.d(TAG, "Invalidated (platform): ${game.title}")
        }
        if (withheld > 0) {
            Log.w(TAG, "validateLocalFilesForPlatform: kept $withheld pointers whose volume could not be read")
        }
        invalidated
    }

    private enum class FileRemoval { REMOVE, NOT_REMOVABLE, OTHER_OWNER, HOLDS_PLATFORM_FOLDER }

    private fun fileRemovalOf(game: GameEntity, owners: RomPathOwners, platformDir: java.io.File): FileRemoval {
        val path = game.localPath ?: return FileRemoval.NOT_REMOVABLE
        if (game.source.isUserLibrary) return FileRemoval.NOT_REMOVABLE
        if (owners.isOwnedByOtherThan(path, game.id)) return FileRemoval.OTHER_OWNER
        val file = java.io.File(path)
        if (file.isDirectory && FileNames.isWithin(platformDir, file)) return FileRemoval.HOLDS_PLATFORM_FOLDER
        return FileRemoval.REMOVE
    }

    /**
     * How many files [deleteLocalFilesForPlatform] would remove, judged by the same rule it
     * applies to each game.
     */
    suspend fun countRemovableFilesForPlatform(platformId: Long): Int = withContext(Dispatchers.IO) {
        val platformDir = getDownloadDirForPlatformId(platformId) ?: return@withContext 0
        val owners = RomPathOwners.load(gameDao)
        gameDao.getDownloadedByPlatform(platformId).count {
            fileRemovalOf(it, owners, platformDir) == FileRemoval.REMOVE
        }
    }

    suspend fun deleteLocalFilesForPlatform(platformId: Long): Int = withContext(Dispatchers.IO) {
        val platformDir = getDownloadDirForPlatformId(platformId) ?: run {
            Log.w(TAG, "deleteLocalFilesForPlatform: no game folder is set, nothing deleted")
            return@withContext 0
        }
        val games = gameDao.getDownloadedByPlatform(platformId)
        val owners = RomPathOwners.load(gameDao)
        var deleted = 0
        for (game in games) {
            try {
                when (fileRemovalOf(game, owners, platformDir)) {
                    FileRemoval.NOT_REMOVABLE -> continue
                    FileRemoval.OTHER_OWNER -> {
                        Log.w(TAG, "Kept ${game.localPath}: another game uses it")
                        continue
                    }
                    FileRemoval.HOLDS_PLATFORM_FOLDER -> {
                        Log.w(
                            TAG,
                            "Refusing to delete folder ${game.localPath}: it holds the platform folder ${platformDir.path}"
                        )
                        continue
                    }
                    FileRemoval.REMOVE -> Unit
                }
                val file = java.io.File(game.localPath ?: continue)
                if (file.exists()) {
                    file.deleteRomTree(game.platformSlug, peanutsBuilds.get().keepsBuildsOnDelete(game))
                }
                gameDao.clearLocalPath(game.id)
                deleted++
            } catch (e: Exception) {
                Log.e(TAG, "Failed to delete ${game.title}: ${e.message}")
            }
        }
        Log.i(TAG, "Deleted $deleted local files for platform $platformId")
        attributionRepository.markDirty(StorageCategory.GAMES)
        deleted
    }

    suspend fun discoverLocalFilesForPlatform(platformId: Long): Int =
        claimUnlinkedLocalFilesForPlatform(platformId).also {
            val slug = platformDao.getById(platformId)?.slug
            if (slug != null && NativeBuildApp.isSwitchFamily(slug)) {
                peanutsBuilds.get().refresh()
            }
        }

    private suspend fun claimUnlinkedLocalFilesForPlatform(platformId: Long): Int = withContext(Dispatchers.IO) {
        if (!isStorageReady()) return@withContext 0

        val games = gameDao.getGamesWithRommIdButNoPathByPlatform(platformId)
        if (games.isEmpty()) return@withContext 0

        val platform = platformDao.getById(platformId) ?: return@withContext 0
        claimInto(platform, games)
    }

    suspend fun validateDiscLocalFiles(platformId: Long): Int = withContext(Dispatchers.IO) {
        if (!isStorageReady()) return@withContext 0

        val probe = volumeHealth.newProbe()
        val discs = gameDiscDao.getDiscsWithLocalPathByPlatform(platformId)
        var invalidated = 0
        for (disc in discs) {
            val path = disc.localPath ?: continue
            if (!probe.isGenuinelyAbsent(path)) continue
            gameDiscDao.clearLocalPath(disc.id)
            invalidated++
        }
        invalidated
    }

    suspend fun validateFileLocalFiles(platformId: Long): Int = withContext(Dispatchers.IO) {
        if (!isStorageReady()) return@withContext 0

        val probe = volumeHealth.newProbe()
        val files = gameFileDao.getFilesWithLocalPathByPlatform(platformId)
        var invalidated = 0
        for (file in files) {
            val path = file.localPath ?: continue
            if (!probe.isGenuinelyAbsent(path)) continue
            gameFileDao.clearLocalPath(file.id)
            gameDao.markChanged(file.gameId)
            invalidated++
        }
        invalidated
    }

    /**
     * The account every hidden-aware query below is run for. Resolved once per call and passed
     * down, never re-read partway through an operation.
     */
    private suspend fun hiddenOwnerId(): Long? = overlayWriter.activeOwnerId()

    suspend fun isGameHidden(gameId: Long): Boolean =
        userRomsHiddenDao.isHidden(hiddenOwnerId(), gameId)

    suspend fun getHiddenGameIds(): Set<Long> =
        userRomsHiddenDao.hiddenGameIds(hiddenOwnerId()).toSet()

    suspend fun getById(id: Long): GameEntity? = gameDao.getById(id)

    fun observeById(id: Long): Flow<GameEntity?> = gameDao.observeById(id)

    suspend fun getPlayedGames(): List<GameEntity> = gameDao.getPlayedGames(hiddenOwnerId())

    suspend fun getRecentlyPlayed(limit: Int = 20): List<GameEntity> =
        gameDao.getRecentlyPlayed(hiddenOwnerId(), limit)

    fun observeRecentlyPlayed(limit: Int = 20): Flow<List<GameEntity>> = flow {
        emitAll(gameDao.observeRecentlyPlayed(hiddenOwnerId(), limit))
    }

    /**
     * The cover of each visible game among [gameIds] that has one, in no particular order.
     */
    suspend fun libraryWallCovers(gameIds: List<Long>): List<LibraryWallCover> =
        gameDao.libraryWallCovers(gameIds, hiddenOwnerId())

    suspend fun getFavorites(): List<GameEntity> =
        hydrateByIds(gameDao.getFavoriteIds(hiddenOwnerId()))

    /**
     * The first [limit] favorites in [getFavorites] order, with how many favorites there are in all.
     */
    suspend fun getFavoritesPage(limit: Int): Pair<List<GameEntity>, Int> {
        val ids = gameDao.getFavoriteIds(hiddenOwnerId())
        return hydrateByIds(ids.take(limit)) to ids.size
    }

    suspend fun getRandomGame(): GameEntity? = gameDao.getRandomGame(hiddenOwnerId())

    /**
     * A random game inside [filters]. Genres are matched here rather than in SQL because a game
     * carries them as one comma-joined column. [excludeGameId] keeps a re-roll from landing on the
     * game already showing, unless it is the only one that fits.
     */
    suspend fun pickRandomGame(
        filters: com.nendo.argosy.domain.model.RandomTileFilters,
        excludeGameId: Long? = null
    ): GameEntity? {
        val matching = randomCandidates(filters)
        val pool = matching.filter { it.id != excludeGameId }.ifEmpty { matching }
        val pick = pool.randomOrNull() ?: return null
        return gameDao.getById(pick.id)
    }

    suspend fun countRandomCandidates(filters: com.nendo.argosy.domain.model.RandomTileFilters): Int =
        randomCandidates(filters).size

    private suspend fun randomCandidates(filters: com.nendo.argosy.domain.model.RandomTileFilters) =
        gameDao.getRandomCandidates(
            ownerUserId = hiddenOwnerId(),
            downloadedOnly = filters.downloadedOnly,
            neverPlayed = filters.neverPlayed,
            platformCount = filters.platformIds.size,
            platformIds = filters.platformIds.toList()
        ).filter { candidate ->
            filters.genres.isEmpty() ||
                candidate.genres.orEmpty().split(',').any { it.trim() in filters.genres }
        }

    /**
     * Every game a library link's [filters] admit, from one candidate query. [seriesGameIds] are
     * the games in the link's series, resolved by the caller through the collection tables; null
     * when the link names no series. A title-sorted link whose filters need no row facts fetches
     * only the id, title and sibling visibility of each game.
     */
    suspend fun libraryLinkMatches(
        filters: com.nendo.argosy.domain.model.LibraryLinkFilters,
        seriesGameIds: Set<Long>?
    ): LibraryLinkMatches<*> {
        val ownerUserId = hiddenOwnerId()
        val platformIds = filters.platformIds.toList()
        val now = System.currentTimeMillis()
        if (!filters.needsRowFacts && filters.sort.option == com.nendo.argosy.data.model.SortOption.TITLE) {
            val rows = gameDao.getLibraryLinkTitleRows(
                ownerUserId = ownerUserId,
                platformCount = platformIds.size,
                platformIds = platformIds,
                source = filters.source.name
            )
            val admitted = rows.filter { row ->
                filters.admits(
                    com.nendo.argosy.domain.model.LibraryFilterFacts(id = row.id, genre = null, players = null),
                    seriesGameIds,
                    now
                )
            }
            return titleSortedMatches(admitted, filters.sort.descending)
        }
        val candidates = gameDao.getLibraryLinkCandidates(
            ownerUserId = ownerUserId,
            platformCount = platformIds.size,
            platformIds = platformIds,
            source = filters.source.name
        )
        val admitted = candidates.filter { candidate ->
            filters.admits(
                com.nendo.argosy.domain.model.LibraryFilterFacts(
                    id = candidate.id,
                    genre = candidate.genre,
                    players = candidate.players,
                    developer = candidate.developer,
                    releaseYear = candidate.releaseYear,
                    status = candidate.status,
                    addedAt = candidate.addedAt,
                    achievementCount = candidate.achievementCount,
                    earnedAchievementCount = candidate.earnedAchievementCount
                ),
                seriesGameIds,
                now
            )
        }
        return sortedMatches(admitted, filters.sort)
    }

    /**
     * How many of [matches] the link counts, and the first of them carrying a cover.
     * [collapseSiblings] counts one game per sibling group, the way the library lists them.
     */
    suspend fun summarizeLibraryLink(
        matches: LibraryLinkMatches<*>,
        collapseSiblings: Boolean = false
    ): LibraryLinkSummary {
        val ids = matches.listed(collapseSiblings).map { it.id }
        return LibraryLinkSummary(
            gameCount = ids.size,
            coverGameId = gameArtDao.firstWithCover(ids),
            gameIds = ids
        )
    }

    /**
     * The ids of [matches], one per sibling group the way the library lists them, in the sort of
     * the filters they were fetched for.
     */
    suspend fun libraryLinkStack(matches: LibraryLinkMatches<*>): List<Long> =
        withContext(Dispatchers.Default) { matches.stack() }

    suspend fun getByIds(ids: List<Long>): List<GameEntity> = gameDao.getByIds(ids)

    suspend fun getByIdsBatched(ids: List<Long>): List<GameEntity> = gameDao.getByIdsChunked(ids)

    /**
     * The games of [ids] the library shows: a `LOCAL_ONLY` game whose file is missing is left out.
     */
    suspend fun getListedByIds(ids: List<Long>): List<GameEntity> = gameDao.getListedByIdsChunked(ids)

    private suspend fun hydrateByIds(ids: List<Long>): List<GameEntity> {
        if (ids.isEmpty()) return emptyList()
        val byId = gameDao.getByIdsChunked(ids).associateBy { it.id }
        return ids.mapNotNull { byId[it] }
    }

    suspend fun updateUserRating(gameId: Long, rating: Int) =
        overlayWriter.updateUserRating(gameId, rating)

    suspend fun updateUserDifficulty(gameId: Long, difficulty: Int) =
        overlayWriter.updateUserDifficulty(gameId, difficulty)

    suspend fun updateStatus(gameId: Long, status: String?) =
        overlayWriter.updateStatus(gameId, status)

    suspend fun updateFavorite(gameId: Long, favorite: Boolean) =
        overlayWriter.updateFavorite(gameId, favorite)

    suspend fun updateFavoriteWithSync(gameId: Long, favorite: Boolean) {
        val rommId = gameDao.getById(gameId)?.rommId
        if (rommId != null) {
            romMRepository.toggleFavoriteWithSync(gameId, rommId, favorite)
        } else {
            overlayWriter.updateFavorite(gameId, favorite)
        }
    }

    /**
     * Hides or shows a rom for the signed-in account. A rom the server knows about also queues
     * the change onto its `rom_user` block; a purely local rom stops at the join table.
     */
    suspend fun updateHidden(gameId: Long, hidden: Boolean) {
        val rommId = gameDao.getById(gameId)?.rommId
        if (rommId != null) {
            romMRepository.updateHidden(gameId, hidden)
        } else {
            overlayWriter.setHidden(gameId, hidden)
        }
    }

    suspend fun getBySource(source: GameSource): List<GameEntity> =
        gameDao.getBySource(source)

    suspend fun getByPackageName(packageName: String): GameEntity? =
        gameDao.getByPackageName(packageName)

    suspend fun delete(game: GameEntity) = gameDao.delete(game)

    suspend fun delete(gameId: Long) = gameDao.delete(gameId)

    suspend fun insert(game: GameEntity): Long = gameDao.insert(game)

    suspend fun update(game: GameEntity) = gameDao.update(game)

    fun search(query: String): Flow<List<GameEntity>> = flow {
        emitAll(
            gameDao.search(
                com.nendo.argosy.util.SearchNormalizer.normalize(query),
                hiddenOwnerId()
            )
        )
    }

    suspend fun getDistinctGenres(oneEntryPerGroup: Boolean): List<String> =
        gameDao.getDistinctGenres(hiddenOwnerId(), oneEntryPerGroup)

    suspend fun getDistinctDevelopers(): List<String> = gameDao.getDistinctDevelopers(hiddenOwnerId())

    suspend fun getNames(): List<GameNames> = gameDao.getNames(hiddenOwnerId())

    suspend fun getDistinctRegions(): List<String> =
        gameDao.getDistinctRegions(hiddenOwnerId())
            .flatMap { splitRegions(it) }
            .distinct()
            .sorted()

    /**
     * Ids of the games tagged with at least one of [regions]. A game whose stored region list is
     * empty or absent never matches.
     */
    fun observeGameIdsInRegions(regions: Set<String>): Flow<Set<Long>> = flow {
        emitAll(GameScopeCursor(GameRegionScopeSource(gameChangeDao), gameChangeDao).observe())
    }.map { rows -> rows.idsInRegions(regions) }.distinctUntilChanged()

    fun observeHiddenByPlatformList(platformId: Long): Flow<List<GameListItem>> = flow {
        emitAll(gameDao.observeHiddenByPlatformList(platformId, hiddenOwnerId()))
    }

    fun observeHiddenList(): Flow<List<GameListItem>> = flow {
        emitAll(gameDao.observeHiddenList(hiddenOwnerId()))
    }

    fun observePlayableByPlatformList(platformId: Long): Flow<List<GameListItem>> =
        observeListScope(GameListScope.PlatformPlayable(platformId))

    fun observeFavoritesByPlatformList(platformId: Long): Flow<List<GameListItem>> =
        observeListScope(GameListScope.PlatformFavorites(platformId))

    fun observeByPlatformList(platformId: Long): Flow<List<GameListItem>> =
        observeListScope(GameListScope.Platform(platformId))

    fun observeAllList(): Flow<List<GameListItem>> = observeListScope(GameListScope.All)

    fun observePlayableList(): Flow<List<GameListItem>> = observeListScope(GameListScope.Playable)

    fun observeFavoritesList(): Flow<List<GameListItem>> = observeListScope(GameListScope.Favorites)

    private fun observeListScope(scope: GameListScope): Flow<List<GameListItem>> = flow {
        val source = GameListScopeSource(scope, hiddenOwnerId(), gameDao, gameChangeDao)
        emitAll(GameScopeCursor(source, gameChangeDao).observe())
    }

    suspend fun getNewlyAdded(
        threshold: Instant,
        installedOnly: Boolean,
        limit: Int = 20
    ): List<GameEntity> = gameDao.getNewlyAdded(threshold, hiddenOwnerId(), installedOnly, limit)

    suspend fun countByPlatform(platformId: Long): Int =
        gameDao.countByPlatform(platformId, hiddenOwnerId())

    /**
     * Game counts for every platform at once, keyed by platform id. A platform with nothing in it is
     * absent from the map rather than present as zero.
     */
    suspend fun countsByPlatform(): Map<Long, Int> =
        gameDao.countsByPlatform(hiddenOwnerId()).associate { it.platformId to it.gameCount }

    suspend fun statsByPlatform(): Map<Long, PlatformShowcaseStats> =
        gameDao.statsByPlatform(hiddenOwnerId()).associateBy { it.platformId }

    suspend fun showcaseCovers(platformId: Long?, oneEntryPerGroup: Boolean): List<String> =
        gameDao.showcaseCovers(platformId, hiddenOwnerId(), oneEntryPerGroup)

    /**
     * Library-wide covers with one per title, so a game released on several platforms appears
     * once. Titles compare without their bracketed region and revision tags.
     */
    suspend fun coversOnePerTitle(): List<String> =
        gameDao.libraryCoverCandidates(hiddenOwnerId())
            .distinctBy { titleKey(it.sortTitle) }
            .map { it.coverPath }

    suspend fun statsForGames(gameIds: List<Long>): PlatformShowcaseStats? =
        if (gameIds.isEmpty()) null else gameDao.statsForGamesChunked(gameIds, hiddenOwnerId())

    suspend fun coverPathsForGames(gameIds: List<Long>, limit: Int): List<String> =
        if (gameIds.isEmpty()) emptyList() else {
            gameDao.coverPathsForGamesChunked(gameIds, hiddenOwnerId(), limit)
        }

    /**
     * The same counts as a flow, re-keyed whenever the signed-in account changes so a switch does
     * not leave the previous user's totals on screen.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeCountsByPlatform(): Flow<Map<Long, Int>> =
        overlayWriter.observeActiveOwnerId()
            .flatMapLatest { owner -> gameDao.observeCountsByPlatform(owner) }
            .map { rows -> rows.associate { it.platformId to it.gameCount } }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeDownloadedCountsByPlatform(): Flow<Map<Long, Int>> =
        overlayWriter.observeActiveOwnerId()
            .flatMapLatest { owner -> gameDao.observeDownloadedCountsByPlatform(owner) }
            .map { rows -> rows.associate { it.platformId to it.gameCount } }

    suspend fun getByPlatformSorted(
        platformId: Long,
        limit: Int = 20
    ): List<GameEntity> = gameDao.getByPlatformSorted(platformId, hiddenOwnerId(), limit)

    suspend fun getPlatformLeadOrdered(platformId: Long, limit: Int): List<GameEntity> =
        gameDao.getPlatformLeadOrdered(platformId, hiddenOwnerId(), limit)

    suspend fun getGatheringDust(cutoff: Instant, limit: Int): List<GameEntity> =
        gameDao.getGatheringDust(cutoff, hiddenOwnerId(), limit)

    suspend fun getAlmostThere(maxRemainingSec: Long, limit: Int): List<GameEntity> =
        gameDao.getAlmostThere(maxRemainingSec, hiddenOwnerId(), limit)

    suspend fun getByIgdbIds(igdbIds: Collection<Long>): List<GameEntity> =
        gameDao.getByIgdbIdsChunked(igdbIds.distinct(), hiddenOwnerId())

    /**
     * A platform's games in the order a row carrying every game displays them: ownership tier, then
     * titles not starting with a letter, then title. Pages split by [offset] are disjoint, so a
     * leading page and the rest together hold each game exactly once.
     */
    suspend fun getByPlatformTitleOrdered(
        platformId: Long,
        limit: Int,
        offset: Int = 0
    ): List<GameEntity> =
        gameDao.getByPlatformTitleOrdered(platformId, hiddenOwnerId(), limit, offset)

    suspend fun getAllSortedByTitle(): List<GameEntity> =
        hydrateByIds(gameDao.getAllSortedByTitleIds(hiddenOwnerId()))

    suspend fun getHiddenSortedByTitle(): List<GameEntity> =
        hydrateByIds(gameDao.getHiddenSortedByTitleIds(hiddenOwnerId()))

    suspend fun getByPlatform(platformId: Long): List<GameEntity> =
        gameDao.getByPlatform(platformId, hiddenOwnerId())

    suspend fun getHiddenByPlatform(platformId: Long): List<GameEntity> =
        gameDao.getHiddenByPlatform(platformId, hiddenOwnerId())

    suspend fun countDownloadedByPlatform(platformId: Long): Int =
        gameDao.countDownloadedByPlatform(platformId)

    suspend fun countFavoritesByPlatform(platformId: Long): Int =
        gameDao.countFavoritesByPlatform(platformId, hiddenOwnerId())

    suspend fun updateSteamLauncher(
        gameId: Long,
        launcher: String?,
        setManually: Boolean
    ) = gameDao.updateSteamLauncher(gameId, launcher, setManually)

    suspend fun clearSteamLauncherPin(gameId: Long) = gameDao.clearSteamLauncherPin(gameId)

    suspend fun updateAchievementsFetchedAt(gameId: Long, timestamp: Long) =
        gameDao.updateAchievementsFetchedAt(gameId, timestamp)

    suspend fun updateAchievementCount(
        gameId: Long,
        count: Int,
        earnedCount: Int = 0
    ) = overlayWriter.updateAchievementCount(gameId, count, earnedCount)

    suspend fun updateFileSize(gameId: Long, sizeBytes: Long) =
        gameDao.updateFileSize(gameId, sizeBytes)

    suspend fun getFirstGameWithCover(): GameListItem? =
        gameDao.getFirstGameWithCover(hiddenOwnerId())

    suspend fun getRecentlyPlayedWithCovers(limit: Int = 10): List<GameListItem> =
        gameDao.getRecentlyPlayedWithCovers(hiddenOwnerId(), limit)

    suspend fun getRecentlyPlayedOnPlatforms(
        platformSlugs: List<String>,
        limit: Int = 10
    ): List<GameListItem> =
        gameDao.getRecentlyPlayedOnPlatforms(platformSlugs, hiddenOwnerId(), limit)

    suspend fun getScreenshots(gameId: Long): List<GameScreenshotEntity> =
        gameScreenshotDao.getForGame(gameId)

    suspend fun getScreenshotsWithGallery(gameId: Long): List<GameScreenshotEntity> =
        gameScreenshotDao.getAllForGame(gameId)

    suspend fun getScreenshots(gameIds: Collection<Long>): Map<Long, List<GameScreenshotEntity>> =
        gameScreenshotDao.forGames(gameIds)

    suspend fun replaceScreenshotSources(gameId: Long, urls: List<String>?) =
        gameScreenshotDao.replaceSources(gameId, urls)

    suspend fun getByIgdbId(igdbId: Long): GameEntity? = gameDao.getByIgdbId(igdbId)

    suspend fun getBySteamAppId(steamAppId: Long): GameEntity? =
        gameDao.getBySteamAppId(steamAppId)

    fun searchForQuickMenu(query: String, limit: Int = 10): Flow<List<GameEntity>> = flow {
        emitAll(
            gameDao.searchForQuickMenu(
                com.nendo.argosy.util.SearchNormalizer.normalize(query),
                hiddenOwnerId(),
                limit
            )
        )
    }

    /**
     * Writes only when the shape is new or has changed, so drawing a cover does not queue a write
     * on every pass over a row.
     */
    suspend fun recordCoverAspectRatio(gameId: Long, ratio: Float) {
        if (!ratio.isFinite() || ratio <= 0f) return
        val stored = gameArtDao.getCoverAspectRatio(gameId)
        if (stored != null && kotlin.math.abs(stored - ratio) < COVER_RATIO_TOLERANCE) return
        gameArtDao.setCoverAspectRatio(gameId, ratio)
    }

    fun searchInstalled(query: String, limit: Int): Flow<List<GameEntity>> = flow {
        emitAll(
            gameDao.searchInstalled(
                com.nendo.argosy.util.SearchNormalizer.normalize(query),
                hiddenOwnerId(),
                limit
            )
        )
    }

    fun searchRaCompatible(query: String, limit: Int): Flow<List<GameEntity>> = flow {
        emitAll(
            gameDao.searchRaCompatible(
                com.nendo.argosy.util.SearchNormalizer.normalize(query),
                hiddenOwnerId(),
                limit
            )
        )
    }

    suspend fun getByRaId(raId: Long): GameEntity? = gameDao.getByRaId(raId)

    suspend fun getGradientCandidates(): List<com.nendo.argosy.data.local.dao.GradientCandidate> =
        gameArtDao.getGradientCandidates(hiddenOwnerId())

    suspend fun updateGradientColors(gameId: Long, json: String) =
        gameArtDao.setGradientColors(gameId, json)

    suspend fun getArt(gameId: Long): ResolvedGameArt = gameArtDao.resolved(gameId)

    suspend fun coverPath(gameId: Long): String? = withContext(Dispatchers.IO) {
        try {
            gameArtDao.resolved(gameId).coverPath
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "coverPath: art for game $gameId could not be read", e)
            null
        }
    }

    suspend fun getArt(gameIds: Collection<Long>): Map<Long, ResolvedGameArt> =
        gameArtDao.resolvedFor(gameIds)

    suspend fun getGameFilesForGame(gameId: Long): List<com.nendo.argosy.data.local.entity.GameFileEntity> =
        gameFileDao.getFilesForGame(gameId)

    suspend fun getInstalledSteamGames(): List<GameEntity> =
        gameDao.getInstalledSteamGames()
}

private val BRACKETED_TAG = Regex("""\s*[(\[][^)\]]*[)\]]""")
private val NON_ALPHANUMERIC = Regex("[^a-z0-9]+")

fun splitRegions(joined: String?): List<String> =
    joined?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList()

internal fun titleKey(title: String): String =
    com.nendo.argosy.util.SearchNormalizer.normalize(title.replace(BRACKETED_TAG, ""))
        .replace(NON_ALPHANUMERIC, " ")
        .trim()
