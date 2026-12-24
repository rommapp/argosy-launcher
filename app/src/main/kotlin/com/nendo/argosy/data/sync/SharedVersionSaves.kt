package com.nendo.argosy.data.sync

import com.nendo.argosy.data.emulator.EmulatorResolver
import com.nendo.argosy.data.repository.SaveSyncApiClient
import com.nendo.argosy.data.sync.platform.PlatformSaveHandlerRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Finds the versions of a game that write one and the same save on this device. Versions with
 * their own entries on one memory card or in one folder don't share a save.
 */
@Singleton
class SharedVersionSaves @Inject constructor(
    private val versionFiles: VersionFileResolver,
    private val savePathResolver: SavePathResolver,
    private val saveHandlerRegistry: PlatformSaveHandlerRegistry,
    private val emulatorResolver: EmulatorResolver,
    private val saveOwnershipTracker: SaveOwnershipTracker,
    private val apiClient: dagger.Lazy<SaveSyncApiClient>
) {
    private data class Place(val path: String, val entry: String?)

    /**
     * The other downloaded versions of [version]'s game that keep their save under [emulatorId] in
     * the same place as [version]. Empty when [version] has no save place there.
     */
    suspend fun sharingWith(version: SaveVersion, emulatorId: String): List<SaveVersion> = withContext(Dispatchers.IO) {
        val file = versionFiles.resolve(version) ?: return@withContext emptyList()
        val others = versionFiles.downloadedVersions(version.gameId).filter { it.variantFileId != file.variantFileId }
        if (others.isEmpty()) return@withContext emptyList()
        val place = placeOf(file, emulatorId) ?: return@withContext emptyList()
        others.filter { isSamePlace(place, placeOf(it, emulatorId)) }.map { it.version }
    }

    /**
     * The other version of [version]'s game that last had the save at [savePath], or null when it is
     * [version]'s own or that other file is not among the game's.
     */
    suspend fun otherVersionAt(savePath: String, emulatorId: String, version: SaveVersion): SaveVersion? =
        saveOwnershipTracker.otherVersionAt(savePath, emulatorId, version)?.takeIf { versionFiles.resolve(it) != null }

    /**
     * Whether the save where [emulatorId] keeps [version]'s is [version]'s own. One that two versions
     * share and nobody is recorded for is the main file's. True when there is no save there.
     */
    suspend fun ownsSave(version: SaveVersion, emulatorId: String): Boolean = withContext(Dispatchers.IO) {
        if (!versionFiles.hasOtherVersions(version.gameId)) return@withContext true
        val file = versionFiles.resolve(version) ?: return@withContext false
        val path = existingSaveOf(file, emulatorId) ?: return@withContext true
        when {
            otherVersionAt(path, emulatorId, version) != null -> false
            file.isMain || saveOwnershipTracker.lastVersionAt(path, emulatorId) != null -> true
            else -> sharingWith(version, emulatorId).isEmpty()
        }
    }

    private suspend fun existingSaveOf(file: VersionFile, emulatorId: String): String? {
        val game = file.game
        val coreName = apiClient.get().resolveCoreForGame(game, emulatorId)
        val emulatorPackage = emulatorResolver.getEmulatorPackageForGame(game.id, game.platformId, game.platformSlug)
        return savePathResolver.discoverSavePath(file, emulatorId, coreName, emulatorPackage)
    }

    private suspend fun placeOf(file: VersionFile, emulatorId: String): Place? {
        val game = file.game
        val coreName = apiClient.get().resolveCoreForGame(game, emulatorId)
        val emulatorPackage = emulatorResolver.getEmulatorPackageForGame(game.id, game.platformId, game.platformSlug)
        val path = existingSaveOf(file, emulatorId)
            ?: savePathResolver.constructSavePath(file, emulatorId, coreName, emulatorPackage = emulatorPackage)
            ?: return null
        val within = saveHandlerRegistry.sigil.saveWithin(file.version, emulatorId, path)?.key
        val entry = within ?: file.lookupId?.takeIf { saveHandlerRegistry.getFolderHandler(game.platformSlug) != null }
        return Place(path.trimEnd('/'), entry)
    }

    private fun isSamePlace(own: Place, other: Place?): Boolean {
        if (other == null || !own.path.equals(other.path, ignoreCase = true)) return false
        if (own.entry == null || other.entry == null) return true
        return own.entry.equals(other.entry, ignoreCase = true)
    }
}
