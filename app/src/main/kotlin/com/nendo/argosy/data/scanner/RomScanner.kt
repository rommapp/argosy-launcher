package com.nendo.argosy.data.scanner

import android.net.Uri
import android.util.Log
import com.nendo.argosy.data.emulator.NativeBuildApp
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.PlatformDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.PlatformEntity
import com.nendo.argosy.data.metadata.RomFingerprint
import com.nendo.argosy.data.metadata.RomHashes
import com.nendo.argosy.data.metadata.sharesAnyWith
import com.nendo.argosy.data.model.FileOrigin
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.model.LocalMetadataState
import com.nendo.argosy.data.model.VariantCategory
import com.nendo.argosy.data.remote.romm.RomMUtils
import com.nendo.argosy.data.repository.LocalBiosSources
import com.nendo.argosy.data.platform.LocalPlatformIds
import com.nendo.argosy.data.platform.PlatformDef
import com.nendo.argosy.data.platform.PlatformDefinitions
import com.nendo.argosy.data.platform.PlatformFolderResolver
import com.nendo.argosy.data.platform.platformRomRoots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "RomScanner"

data class ScanProgress(
    val isScanning: Boolean = false,
    val currentPath: String = "",
    val filesScanned: Int = 0,
    val gamesFound: Int = 0,
    val gamesSkipped: Int = 0,
    val platformsFound: Set<String> = emptySet()
)

data class ScanResult(
    val gamesAdded: Int,
    val gamesUpdated: Int,
    val gamesSkipped: Int,
    val platformsWithGames: Set<String>,
    val errors: List<String>
)

@Singleton
class RomScanner @Inject constructor(
    private val gameDao: GameDao,
    private val platformDao: PlatformDao,
    private val platformFolderResolver: PlatformFolderResolver,
    private val syncPreferencesRepository: com.nendo.argosy.data.preferences.SyncPreferencesRepository,
    private val switchLibrary: SwitchLibraryOrganizer
) {
    private val _progress = MutableStateFlow(ScanProgress())
    val progress: StateFlow<ScanProgress> = _progress.asStateFlow()

    private val scanLock = Mutex()

    suspend fun initializePlatforms() {
        withContext(Dispatchers.IO) {
            platformDao.insertAll(PlatformDefinitions.getLocalPlatformEntities())
        }
    }

    /**
     * Adds or relinks every loose rom under [path] as a `LOCAL_ONLY` game, one scan at a time. With
     * [adoptRomMMatches] a file instead fills the single file-less RomM game of the same title whose
     * file name or stored hash it matches; without it a file matching a RomM title is skipped.
     */
    suspend fun scanDirectory(path: String, adoptRomMMatches: Boolean = true): ScanResult = withContext(Dispatchers.IO) {
        scanLock.withLock { scanDirectoryLocked(path, adoptRomMMatches) }
    }

    private suspend fun scanDirectoryLocked(path: String, adoptRomMMatches: Boolean): ScanResult {
        val directory = File(path)
        if (!directory.exists() || !directory.isDirectory) {
            return ScanResult(0, 0, 0, emptySet(), listOf("Invalid directory: $path"))
        }

        _progress.value = ScanProgress(isScanning = true)
        Log.d(TAG, "Starting scan of $path")

        val errors = mutableListOf<String>()
        val pass = ScanPass(
            adoptRomMMatches = adoptRomMMatches,
            storageBase = platformFolderResolver.storageBase(),
            allPlatforms = platformDao.getAllPlatforms().toMutableList()
        )
        val switchFiles = mutableListOf<FoundRom>()

        try {
            scanRecursive(directory, errors) { rom ->
                if (NativeBuildApp.isSwitchFamily(rom.platformSlug)) {
                    switchFiles.add(rom)
                } else {
                    processRom(rom, pass)
                }
            }
            if (switchFiles.isNotEmpty()) processSwitchFiles(switchFiles, pass, errors)

            val ownerUserId = syncPreferencesRepository.getRommUserId()
            pass.touchedPlatformIds.forEach { platformId ->
                platformDao.updateGameCount(platformId, gameDao.countByPlatform(platformId, ownerUserId))
            }

            Log.d(TAG, "Scan complete: added=${pass.gamesAdded}, updated=${pass.gamesUpdated}, skipped=${pass.gamesSkipped}")
        } finally {
            _progress.value = ScanProgress(isScanning = false)
        }

        return ScanResult(pass.gamesAdded, pass.gamesUpdated, pass.gamesSkipped, pass.platformsWithGames, errors)
    }

    private class ScanPass(
        val adoptRomMMatches: Boolean,
        val storageBase: File?,
        val allPlatforms: MutableList<PlatformEntity>
    ) {
        var gamesAdded = 0
        var gamesUpdated = 0
        var gamesSkipped = 0
        val platformsWithGames = mutableSetOf<String>()
        val touchedPlatformIds = mutableSetOf<Long>()
    }

    private suspend fun processSwitchFiles(roms: List<FoundRom>, pass: ScanPass, errors: MutableList<String>) {
        val scanned = roms.map { rom ->
            val file = File(rom.localPath)
            SwitchScanFile(file, rom.platformSlug, switchLibrary.read(file))
        }
        val entries = switchLibrary.plan(scanned)
        val gameIdsByFile = mutableMapOf<File, Long>()
        for (entry in entries) {
            when (entry) {
                is SwitchScanEntry.Game -> try {
                    val gameId = processRom(entry.toFoundRom(), pass) ?: continue
                    gameIdsByFile[entry.file] = gameId
                    entry.pkg?.let { switchLibrary.recordTitleId(gameId, it) }
                } catch (e: Exception) {
                    errors.add("Failed to process ${entry.file.name}: ${e.message}")
                }
                is SwitchScanEntry.AddOn -> Unit
                is SwitchScanEntry.Skip -> pass.gamesSkipped++
            }
        }
        try {
            switchLibrary.attachAddOns(entries.filterIsInstance<SwitchScanEntry.AddOn>(), gameIdsByFile)
            switchLibrary.repairLibrary()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            errors.add("Failed to organize Switch content: ${e.message}")
        }
    }

    private fun SwitchScanEntry.Game.toFoundRom(): FoundRom {
        val title = RomTitles.clean(file.nameWithoutExtension, platformSlug)
        return FoundRom(title, RomMUtils.createSortTitle(title), platformSlug, file.absolutePath)
    }

    private suspend fun processRom(rom: FoundRom, pass: ScanPass): Long? {
        val ownedGame = gameDao.getByPath(rom.localPath)
        val owned = ownedGame != null
        val adopted = if (!owned && pass.adoptRomMMatches) adoptableRomMGame(rom, pass.allPlatforms) else null
        val titleMatches = if (owned || adopted != null) {
            emptyList()
        } else {
            findGames(rom.sortTitle, rom.platformSlug, rom.localPath, pass.storageBase, pass.allPlatforms)
        }
        val romMMatches = titleMatches.filter { it.source != GameSource.LOCAL_ONLY }
        val gameId = when {
            ownedGame != null -> {
                pass.gamesUpdated++
                ownedGame.id
            }
            adopted != null -> {
                gameDao.updateLocalPath(adopted.id, rom.localPath, GameSource.ROMM_SYNCED, FileOrigin.ADOPTED)
                pass.gamesUpdated++
                pass.platformsWithGames.add(rom.platformSlug)
                pass.touchedPlatformIds.add(adopted.platformId)
                Log.d(TAG, "Marked as installed: ${adopted.title}")
                adopted.id
            }
            !pass.adoptRomMMatches && romMMatches.isNotEmpty() -> {
                pass.gamesSkipped++
                null
            }
            romMMatches.any { it.localPath != null } -> {
                pass.gamesUpdated++
                null
            }
            else -> addOrRelinkLocal(rom, pass)
        }
        _progress.update {
            it.copy(
                gamesFound = pass.gamesUpdated + pass.gamesAdded,
                gamesSkipped = pass.gamesSkipped,
                platformsFound = pass.platformsWithGames.toSet()
            )
        }
        return gameId
    }

    private suspend fun addOrRelinkLocal(rom: FoundRom, pass: ScanPass): Long? {
        val moved = movedLocalGame(rom)
        if (moved != null) {
            gameDao.relinkMissingLocalFile(moved.id, rom.localPath)
            pass.gamesUpdated++
            pass.platformsWithGames.add(rom.platformSlug)
            pass.touchedPlatformIds.add(moved.platformId)
            return moved.id
        }
        val platform = localPlatformFor(rom.platformSlug, pass.allPlatforms)
        if (platform == null) {
            pass.gamesSkipped++
            return null
        }
        val gameId = gameDao.insert(localGame(rom, platform))
        pass.gamesAdded++
        pass.platformsWithGames.add(rom.platformSlug)
        pass.touchedPlatformIds.add(platform.id)
        return gameId
    }

    private suspend fun findGames(
        sortTitle: String,
        platformSlug: String,
        localPath: String,
        storageBase: File?,
        allPlatforms: List<PlatformEntity>
    ): List<GameEntity> {
        val candidates = allPlatforms.filter { it.slug == platformSlug }
        val (owning, others) = candidates.partition { platform ->
            storageBase != null && platformRomRoots(platform, storageBase, allPlatforms).any { root ->
                localPath.startsWith(root.absolutePath + File.separator)
            }
        }
        for (platform in owning + others) {
            val matches = gameDao.getAllBySortTitleAndPlatform(sortTitle, platform.id)
            if (matches.isNotEmpty()) return matches
        }
        return emptyList()
    }

    private suspend fun adoptableRomMGame(rom: FoundRom, allPlatforms: List<PlatformEntity>): GameEntity? {
        val platformIds = allPlatforms.filter { it.slug == rom.platformSlug }.map { it.id }
        if (platformIds.isEmpty()) return null
        val candidates = gameDao.getFilelessBySortTitle(rom.sortTitle, platformIds, ADOPTABLE_SOURCES.toList())
        if (candidates.isEmpty()) return null
        val file = File(rom.localPath)
        val found by lazy { fileHashes(rom.platformSlug, file) }
        return candidates.filter { game ->
            game.rommFileName == file.name || game.storedHashes().let { stored ->
                !stored.isEmpty && found?.let { stored.sharesAnyWith(it) } == true
            }
        }.singleOrNull()
    }

    private suspend fun movedLocalGame(rom: FoundRom): GameEntity? {
        val file = File(rom.localPath)
        val candidate = gameDao.getMissingLocalGamesNamed(rom.platformSlug, file.name, File.separator + file.name)
            .singleOrNull() ?: return null
        val stored = candidate.storedHashes()
        if (stored.isEmpty) return candidate
        val found = fileHashes(rom.platformSlug, file) ?: return null
        return candidate.takeIf { stored.sharesAnyWith(found) }
    }

    private fun GameEntity.storedHashes() = RomHashes(crc = crcHash, md5 = md5Hash, sha1 = sha1Hash)

    private fun fileHashes(platformSlug: String, file: File): RomHashes? =
        RomFingerprint.hashesFor(RomFingerprint.routeFor(platformSlug, file), file)

    private suspend fun localPlatformFor(slug: String, allPlatforms: MutableList<PlatformEntity>): PlatformEntity? {
        val fixedId = PlatformDefinitions.getLocalPlatformId(slug)
        allPlatforms.firstOrNull { row ->
            if (fixedId != null) row.id == fixedId else row.slug == slug && LocalPlatformIds.isLocalRomPlatform(row.id)
        }?.let { return it }
        val def = PlatformDefinitions.getBySlug(slug) ?: return null
        val platform = platformDao.getOrCreateLocalRomPlatform(def)
        allPlatforms.add(platform)
        return platform
    }

    private fun localGame(rom: FoundRom, platform: PlatformEntity): GameEntity = GameEntity(
        platformId = platform.id,
        platformSlug = platform.slug,
        title = rom.title,
        sortTitle = rom.sortTitle,
        localPath = rom.localPath,
        fileOrigin = FileOrigin.ADOPTED,
        rommId = null,
        igdbId = null,
        source = GameSource.LOCAL_ONLY,
        isIdentified = false,
        fileSizeBytes = File(rom.localPath).length().takeIf { it > 0 },
        metadataState = LocalMetadataState.PENDING
    )

    suspend fun scanUri(uri: Uri, contentResolver: android.content.ContentResolver): ScanResult {
        return withContext(Dispatchers.IO) {
            ScanResult(0, 0, 0, emptySet(), listOf("URI scanning not yet implemented"))
        }
    }

    private suspend fun scanRecursive(
        directory: File,
        errors: MutableList<String>,
        onRomFound: suspend (FoundRom) -> Unit
    ) {
        val files = directory.listFiles()?.filter { !it.name.startsWith("._") } ?: return

        for (file in files) {
            _progress.update {
                it.copy(
                    currentPath = file.absolutePath,
                    filesScanned = it.filesScanned + 1
                )
            }

            when {
                file.isDirectory && file.name.lowercase() in VariantCategory.CATEGORY_FOLDER_NAMES -> { }
                file.isDirectory && LocalBiosSources.isBiosFolder(file) -> { }
                file.isDirectory -> scanRecursive(file, errors, onRomFound)
                file.isFile -> tryParseRom(file, directory)?.let { rom ->
                    try {
                        onRomFound(rom)
                    } catch (e: Exception) {
                        errors.add("Failed to process ${file.name}: ${e.message}")
                    }
                }
            }
        }
    }

    private fun tryParseRom(file: File, parentDir: File): FoundRom? {
        val extension = file.extension.lowercase()
        if (extension.isEmpty()) return null

        val platforms = PlatformDefinitions.getPlatformsForExtension(extension)
            .filterNot { PlatformDefinitions.isLocalPlatform(it.slug) }
        if (platforms.isEmpty()) return null

        val platform = resolvePlatform(platforms, parentDir, file)
        val title = RomTitles.clean(file.nameWithoutExtension, platform.slug)

        return FoundRom(title, RomMUtils.createSortTitle(title), platform.slug, file.absolutePath)
    }

    private fun resolvePlatform(
        candidates: List<PlatformDef>,
        parentDir: File,
        file: File
    ): PlatformDef {
        if (candidates.size == 1) return candidates.first()

        val segments = file.absolutePath.lowercase().split(File.separatorChar).dropLast(1).asReversed()
        for (segment in segments) {
            candidates.firstOrNull { it.slug.lowercase() == segment || it.shortName.lowercase() == segment }
                ?.let { return it }
        }

        val dirName = parentDir.name.lowercase()
        val pathLower = file.absolutePath.lowercase()

        for (candidate in candidates) {
            val slugLower = candidate.slug.lowercase()
            val nameLower = candidate.name.lowercase()
            val shortLower = candidate.shortName.lowercase()

            if (dirName.contains(slugLower) ||
                dirName.contains(shortLower) ||
                pathLower.contains("/$slugLower/") ||
                pathLower.contains("/${shortLower.lowercase()}/")
            ) {
                return candidate
            }
        }

        val extension = file.extension.lowercase()
        return candidates
            .sortedWith(
                compareBy(
                    { if (extension in it.primaryExtensions) 0 else 1 },
                    { it.sortOrder }
                )
            )
            .firstOrNull() ?: candidates.first()
    }

    private data class FoundRom(
        val title: String,
        val sortTitle: String,
        val platformSlug: String,
        val localPath: String
    )

    private companion object {
        val ADOPTABLE_SOURCES = setOf(GameSource.ROMM_REMOTE, GameSource.ROMM_SYNCED)
    }
}
