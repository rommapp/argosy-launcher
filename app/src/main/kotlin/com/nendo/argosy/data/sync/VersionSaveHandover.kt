package com.nendo.argosy.data.sync

import com.nendo.argosy.data.emulator.EmulatorResolver
import com.nendo.argosy.data.local.entity.SaveCacheEntity
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.repository.ActiveSaveRepository
import com.nendo.argosy.data.repository.SaveCacheManager
import com.nendo.argosy.data.repository.SaveSyncApiClient
import com.nendo.argosy.data.repository.SaveSyncOrchestrator
import com.nendo.argosy.util.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Hands a save that two versions of a game keep in one place to the version about to start. The
 * version that last had it gets a copy in its own history before anything is written.
 */
@Singleton
class VersionSaveHandover @Inject constructor(
    private val versionFiles: VersionFileResolver,
    private val saveVersionKeys: SaveVersionKeys,
    private val sharedSaves: SharedVersionSaves,
    private val saveOwnershipTracker: SaveOwnershipTracker,
    private val activeSaveRepository: ActiveSaveRepository,
    private val saveCacheManager: SaveCacheManager,
    private val orchestrator: SaveSyncOrchestrator,
    private val apiClient: SaveSyncApiClient,
    private val emulatorResolver: EmulatorResolver,
    private val syncPreferencesRepository: SyncPreferencesRepository,
    private val crossEmulatorSaveMigrator: CrossEmulatorSaveMigrator
) {
    /**
     * [FAILED] means the save there is still another version's, and nothing may be written over it.
     */
    enum class Outcome { NOT_NEEDED, HANDED_OVER, FAILED }

    private class Place(
        val file: VersionFile,
        val emulatorId: String,
        val savePath: String,
        val disk: SaveCacheManager.LocalSaveProbe.Present
    ) {
        val version: SaveVersion get() = file.version
    }

    /**
     * Prepares the save of a session that starts without a sync, its save from another emulator
     * included.
     */
    suspend fun beforeSession(gameId: Long, variantFileId: Long?): Outcome {
        val version = saveVersionKeys.versionOfSession(gameId, variantFileId)
        val outcome = beforeLaunch(version) { _, _ -> false }
        if (outcome != Outcome.FAILED) crossEmulatorSaveMigrator.migrateBeforeLaunch(version)
        return outcome
    }

    /**
     * Whether the save at [savePath] is still the one another version left there, so a session of
     * [version] has nothing of its own to keep.
     */
    suspend fun isStillAnothers(version: SaveVersion, emulatorId: String, savePath: String): Boolean {
        val other = sharedSaves.otherVersionAt(savePath, emulatorId, version) ?: return false
        val probe = saveCacheManager.probeLocalSave(savePath, version, emulatorId)
        val disk = probe as? SaveCacheManager.LocalSaveProbe.Present ?: return false
        return disk.isAnyOf(setOf(saveOwnershipTracker.recordedHash(savePath, emulatorId))) || isInHistoryOf(other, disk)
    }

    private suspend fun isInHistoryOf(version: SaveVersion, disk: SaveCacheManager.LocalSaveProbe.Present): Boolean =
        saveCacheManager.findCachedByHash(version, disk.contentHash, disk.identityHash) != null

    /**
     * Puts [version]'s own save in the place it shares. When this device has none, [fetchOwnSave]
     * is asked with the emulator's ID and the active channel, and is true once it placed one.
     * Without one the version starts from the save already there.
     */
    suspend fun beforeLaunch(version: SaveVersion, fetchOwnSave: suspend (String, String?) -> Boolean): Outcome = try {
        withContext(Dispatchers.IO) { handOver(version, fetchOwnSave) }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Logger.error(TAG, "[SaveSync] SHARED gameId=${version.gameId} | could not hand the save to $version, leaving it as it is", e)
        Outcome.FAILED
    }

    private suspend fun handOver(version: SaveVersion, fetchOwnSave: suspend (String, String?) -> Boolean): Outcome {
        if (!versionFiles.hasOtherVersions(version.gameId)) return Outcome.NOT_NEEDED
        val file = versionFiles.resolve(version) ?: return Outcome.NOT_NEEDED
        val game = file.game
        val emulatorId = emulatorResolver.getEmulatorPackageForGame(game.id, game.platformId, game.platformSlug)
            ?.let { emulatorResolver.resolveEmulatorId(it) } ?: return Outcome.NOT_NEEDED
        val savePath = (orchestrator.lookupSystemSave(file, emulatorId) as? SaveLookup.Found)?.path ?: return Outcome.NOT_NEEDED
        if (saveOwnershipTracker.claim(savePath, emulatorId) is SaveClaim.Foreign) return Outcome.NOT_NEEDED

        val place = when (val probe = saveCacheManager.probeLocalSave(savePath, file.version, emulatorId)) {
            SaveCacheManager.LocalSaveProbe.Absent -> return Outcome.NOT_NEEDED
            SaveCacheManager.LocalSaveProbe.Unreadable ->
                return if (sharedSaves.otherVersionAt(savePath, emulatorId, file.version) == null) Outcome.NOT_NEEDED else Outcome.FAILED
            is SaveCacheManager.LocalSaveProbe.Present -> Place(file, emulatorId, savePath, probe)
        }
        val previous = previousOwnerAt(place) ?: return Outcome.NOT_NEEDED
        val keptId = withContext(NonCancellable) { keepFor(previous, place) } ?: run {
            Logger.error(TAG, "[SaveSync] SHARED gameId=${game.id} | could not keep $previous's save, leaving it for ${place.version} as it is | path=$savePath")
            return Outcome.FAILED
        }
        Logger.info(TAG, "[SaveSync] SHARED gameId=${game.id} | $previous's save is kept as cache id=$keptId before ${place.version} starts | path=$savePath")
        return giveTo(place, keptId, fetchOwnSave)
    }

    private suspend fun previousOwnerAt(place: Place): SaveVersion? {
        val version = place.version
        sharedSaves.otherVersionAt(place.savePath, place.emulatorId, version)?.let { return it }
        val last = saveOwnershipTracker.lastVersionAt(place.savePath, place.emulatorId)
        if (last?.gameId == version.gameId || isInHistoryOf(version, place.disk)) return null
        val sharing = sharedSaves.sharingWith(version, place.emulatorId)
        return sharing.firstOrNull { isInHistoryOf(it, place.disk) }
            ?: sharing.firstOrNull().takeIf { last == null && !place.file.isMain }
    }

    private suspend fun keepFor(previous: SaveVersion, place: Place): Long? {
        val active = activeSaveRepository.getActiveRow(previous)
        val isActiveCopy = active != null && place.disk.isAnyOf(setOf(active.contentHash, active.identityHash))
        if (active != null && isActiveCopy && saveCacheManager.getCacheFile(active).isFile) return active.id
        val isItsProgress = active == null || (!active.isHardcore && !syncPreferencesRepository.isSecureSaves())
        val kept = if (isItsProgress) {
            saveCacheManager.cacheCurrentSave(
                version = previous,
                emulatorId = place.emulatorId,
                savePath = place.savePath,
                channelName = activeSaveRepository.getActiveChannel(previous),
                needsRemoteSync = true
            )
        } else {
            saveCacheManager.cacheAsRollback(previous, place.emulatorId, place.savePath)
        }
        return when (kept) {
            is SaveCacheManager.CacheResult.Created -> kept.cacheId
            is SaveCacheManager.CacheResult.Duplicate -> kept.cacheId
            SaveCacheManager.CacheResult.Absent, SaveCacheManager.CacheResult.Failed -> null
        }
    }

    private suspend fun giveTo(place: Place, keptId: Long, fetchOwnSave: suspend (String, String?) -> Boolean): Outcome {
        val version = place.version
        val channel = activeSaveRepository.getActiveChannel(version)
        val newest = saveCacheManager.getMostRecentSave(version)
        val own = activeSaveRepository.getActiveRow(version)
            ?: if (channel == null) newest else saveCacheManager.getMostRecentInChannel(version, channel)
        if (own != null) {
            return withContext(NonCancellable) {
                if (own.emulatorId == place.emulatorId) placeOwn(place, own, keptId) else placeFromOtherEmulator(place, own, keptId)
            }
        }
        if (fetchOwnSave(place.emulatorId, channel)) return Outcome.HANDED_OVER
        return withContext(NonCancellable) {
            if (channel != null && newest != null) startBlank(place, keptId) else startFromDevice(place, channel)
        }
    }

    private suspend fun placeOwn(place: Place, own: SaveCacheEntity, keptId: Long): Outcome {
        val isPlaced = clear(place, saveCacheManager.archiveRootNames(own.id)) &&
            saveCacheManager.restoreSave(own.id, place.savePath, place.emulatorId)
        if (!isPlaced) {
            putBack(place, keptId)
            return Outcome.FAILED
        }
        activeSaveRepository.activateCache(place.version, own.id)
        return Outcome.HANDED_OVER
    }

    private suspend fun placeFromOtherEmulator(place: Place, own: SaveCacheEntity, keptId: Long): Outcome {
        if (startBlank(place, keptId) == Outcome.FAILED) return Outcome.FAILED
        return when (val migrated = crossEmulatorSaveMigrator.migrateBeforeLaunch(place.version)) {
            CrossEmulatorSaveMigrator.Outcome.Untouched -> placeOwn(place, own, keptId)
            is CrossEmulatorSaveMigrator.Outcome.Refused -> {
                Logger.warn(TAG, "[SaveSync] SHARED gameId=${place.version.gameId} | ${place.version} starts without a save, its own from ${own.emulatorId} can't be placed: ${migrated.refusal}")
                Outcome.HANDED_OVER
            }
            else -> {
                activeSaveRepository.activateCache(place.version, own.id)
                Outcome.HANDED_OVER
            }
        }
    }

    private suspend fun startBlank(place: Place, keptId: Long): Outcome {
        if (clear(place, archiveRoots = null)) return Outcome.HANDED_OVER
        putBack(place, keptId)
        return Outcome.FAILED
    }

    private suspend fun startFromDevice(place: Place, channel: String?): Outcome {
        val first = saveCacheManager.cacheCurrentSave(
            version = place.version,
            emulatorId = place.emulatorId,
            savePath = place.savePath,
            channelName = channel,
            needsRemoteSync = true
        )
        Logger.info(TAG, "[SaveSync] SHARED gameId=${place.version.gameId} | ${place.version} has no save yet and starts from the one on the device | cached=$first")
        if (!first.success) {
            saveOwnershipTracker.record(
                place.savePath, place.emulatorId, place.disk.contentHash, place.version, channel,
                deviceScoped = !place.file.game.isServerBacked
            )
        }
        return Outcome.HANDED_OVER
    }

    private suspend fun clear(place: Place, archiveRoots: Set<String>?): Boolean = apiClient.clearSavesBeforeRestore(
        place.savePath, place.file.game.platformSlug, place.file.lookupId, archiveRoots, place.version, place.emulatorId
    )

    private suspend fun putBack(place: Place, keptId: Long) {
        val isBack = saveCacheManager.restoreSave(keptId, place.savePath, place.emulatorId)
        Logger.error(TAG, "[SaveSync] SHARED gameId=${place.version.gameId} | could not place ${place.version}'s save, the one before it is back from cache id=$keptId ok=$isBack")
    }

    private companion object {
        const val TAG = "VersionSaveHandover"
    }
}
