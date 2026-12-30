package com.nendo.argosy.domain.usecase.state

import android.util.Log
import com.nendo.argosy.data.emulator.CoreVersionExtractor
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.EmulatorResolver
import com.nendo.argosy.data.emulator.StatePathRegistry
import com.nendo.argosy.data.emulator.StateSerialResolver
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.getByIdsChunked
import com.nendo.argosy.data.local.entity.StateCacheEntity
import com.nendo.argosy.data.preferences.AccountSwitchMarkerStore
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.repository.DiscoveredState
import com.nendo.argosy.data.repository.ActiveSaveRepository
import com.nendo.argosy.data.repository.StateCacheManager
import com.nendo.argosy.data.sync.SaveVersion
import com.nendo.argosy.data.sync.SaveVersionKeys
import com.nendo.argosy.data.sync.StateClaim
import com.nendo.argosy.data.sync.StateOwnershipTracker
import com.nendo.argosy.data.sync.VersionFile
import com.nendo.argosy.data.sync.VersionFileResolver
import com.nendo.argosy.data.sync.snapshot.SnapshotSyncRouter
import com.nendo.argosy.data.sync.version
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import javax.inject.Inject

private const val TAG = "SyncStatesOnSessionEnd"

sealed class StateSyncResult {
    data class Cached(val count: Int, val queued: Int = 0) : StateSyncResult()
    data object NoStatesFound : StateSyncResult()
    data object NotConfigured : StateSyncResult()
    data class Error(val reason: StateSyncFailureReason) : StateSyncResult()
}

/**
 * Why [SyncStatesOnSessionEndUseCase] could not cache a game's states after a session.
 */
sealed class StateSyncFailureReason {
    data object GameNotFound : StateSyncFailureReason()
    data object NoLocalPath : StateSyncFailureReason()
}

class SyncStatesOnSessionEndUseCase @Inject constructor(
    private val stateCacheManager: StateCacheManager,
    private val gameDao: GameDao,
    private val activeSaveRepository: ActiveSaveRepository,
    private val coreVersionExtractor: CoreVersionExtractor,
    private val syncPreferencesRepository: SyncPreferencesRepository,
    private val stateOwnershipTracker: StateOwnershipTracker,
    private val emulatorResolver: EmulatorResolver,
    private val accountSwitchMarkerStore: AccountSwitchMarkerStore,
    private val stateSerialResolver: StateSerialResolver,
    private val fileAccessLayer: com.nendo.argosy.data.storage.FileAccessLayer,
    private val versionFiles: VersionFileResolver,
    private val snapshotRouter: dagger.Lazy<SnapshotSyncRouter>
) {
    suspend operator fun invoke(
        version: SaveVersion,
        emulatorPackage: String,
        queueUploads: Boolean = true
    ): StateSyncResult = sync(version, emulatorPackage, queueUploads, skipKnownContent = false)

    /**
     * Adopts states written outside a session, except those already cached for the active channel. One
     * older than the server's copy becomes its own state. With Secure Saves on, one no newer than
     * Argosy's is not adopted. Another version's go to its own history, and a launch, which passes
     * [queueUploads] false, also takes them over when [version] has none.
     */
    suspend fun adoptOffSessionStates(
        version: SaveVersion,
        emulatorPackage: String,
        queueUploads: Boolean
    ): StateSyncResult {
        if (accountSwitchMarkerStore.isSwitching()) {
            Log.i(TAG, "Account switch in progress, not adopting on-disk states")
            return StateSyncResult.NotConfigured
        }
        return sync(version, emulatorPackage, queueUploads, skipKnownContent = true)
    }

    /**
     * [adoptOffSessionStates] for the main file of every downloaded game with a server copy, for the
     * periodic reconcile that already sweeps saves the same way.
     */
    suspend fun adoptOffSessionStatesForDownloadedGames(): Int {
        if (syncPreferencesRepository.preferences.first().secureSaves) return 0
        var adopted = 0
        for (game in gameDao.getByIdsChunked(gameDao.getDownloadedRommGameIds())) {
            val emulatorPackage = emulatorResolver.getEmulatorPackageForGame(
                game.id,
                game.platformId,
                game.platformSlug
            ) ?: continue
            val result = adoptOffSessionStates(SaveVersionKeys.mainOf(game.id), emulatorPackage, queueUploads = true)
            if (result is StateSyncResult.Cached) adopted += result.count
        }
        return adopted
    }

    private suspend fun sync(
        version: SaveVersion,
        sessionPackage: String,
        queueUploads: Boolean,
        skipKnownContent: Boolean
    ): StateSyncResult = withContext(Dispatchers.IO) {
        cacheAndQueue(version, sessionPackage, queueUploads, skipKnownContent)
    }

    private suspend fun cacheAndQueue(
        version: SaveVersion,
        sessionPackage: String,
        queueUploads: Boolean,
        skipKnownContent: Boolean
    ): StateSyncResult {
        val gameId = version.gameId
        val prefs = syncPreferencesRepository.preferences.first()
        if (!prefs.stateCacheEnabled) {
            Log.d(TAG, "State caching disabled")
            return StateSyncResult.NotConfigured
        }

        val file = versionFiles.resolve(version)
        if (file == null) {
            Log.w(TAG, "Game not found: $gameId")
            return StateSyncResult.Error(StateSyncFailureReason.GameNotFound)
        }
        val game = file.game

        if (game.localPath == null) {
            Log.w(TAG, "Game has no local path: $gameId")
            return StateSyncResult.Error(StateSyncFailureReason.NoLocalPath)
        }

        val sessionEmulator = emulatorResolver.resolveSessionEmulator(
            game.id,
            game.platformId,
            game.platformSlug,
            sessionPackage
        )
        if (sessionEmulator == null) {
            Log.w(TAG, "Unknown emulator: $sessionPackage")
            return StateSyncResult.NotConfigured
        }
        val emulatorId = sessionEmulator.emulatorId
        val emulatorPackage = sessionEmulator.packageName

        val config = StatePathRegistry.getConfig(emulatorId)
        if (config == null) {
            Log.d(TAG, "No state config for emulator: $emulatorId")
            return StateSyncResult.NotConfigured
        }

        val coreId = coreVersionExtractor.getCoreIdForEmulator(emulatorId, game)
        val coreVersion = if (coreId != null && emulatorId.startsWith("retroarch")) {
            coreVersionExtractor.getRetroArchCoreVersion(coreId, emulatorPackage)
        } else {
            null
        }

        val serials = stateSerialResolver.serialsFor(file, emulatorId)
        stateCacheManager.detachForeignSerialStates(version, serials)

        val discoveredStates = stateCacheManager.discoverStatesForGame(
            version = file,
            emulatorId = emulatorId,
            serials = serials,
            emulatorPackage = emulatorPackage,
            coreName = coreId
        )

        if (discoveredStates.isEmpty()) {
            Log.d(TAG, "No states found for game $gameId")
            return StateSyncResult.NoStatesFound
        }
        fileAccessLayer.prepareFolderAccess(*discoveredStates.map { it.file.absolutePath }.toTypedArray())

        var cachedCount = 0
        val channelName = activeSaveRepository.getActiveChannel(version)
        val mainFilesStates = if (skipKnownContent) statesOfMainFileToo(file, emulatorId, emulatorPackage, coreId) else emptySet()
        val startsFromDevice = skipKnownContent && !queueUploads && !stateCacheManager.hasStatesForGame(version)

        for (state in discoveredStates) {
            val claim = stateOwnershipTracker.claim(state.file.absolutePath, emulatorId)
            if (claim is StateClaim.Foreign) {
                Log.i(
                    TAG,
                    "Slot ${state.slotNumber} on disk belongs to user ${claim.ownerUserId}, not adopting | path=${state.file.absolutePath}"
                )
                continue
            }

            val record = stateOwnershipTracker.recordOf(state.file.absolutePath, emulatorId)
            val isAsRecorded = record?.describes(
                record.contentHash?.let { stateCacheManager.calculateLiveStateHash(state.file.absolutePath) }
            ) == true
            if (isAsRecorded && record?.gameId != null && record.gameId != gameId) {
                Log.i(TAG, "Slot ${state.slotNumber} on disk is game ${record.gameId}'s, not adopting | path=${state.file.absolutePath}")
                continue
            }
            val previous = record?.version?.takeIf { it.gameId == gameId && !versionFiles.areSame(it, version) }
                ?: SaveVersionKeys.mainOf(gameId).takeIf { record == null && state.file.absolutePath in mainFilesStates }
            val isKnown = isAsRecorded && record?.contentHash != null
            val stateCore = record?.coreId?.takeIf { isAsRecorded && it != emulatorId } ?: coreId
            if (previous != null) {
                if (!skipKnownContent && isKnown) continue
                if (skipKnownContent && !isKnown && !keepFor(previous, state, game.platformSlug, emulatorId, stateCore)) {
                    Log.e(TAG, "Slot ${state.slotNumber} is $previous's and could not be kept, leaving every state as it is | path=${state.file.absolutePath}")
                    return StateSyncResult.NotConfigured
                }
                if (skipKnownContent && !startsFromDevice) continue
            } else if (skipKnownContent && isKnown) {
                continue
            }

            val existingCache = stateCacheManager.getStateBySlot(
                version = version,
                emulatorId = emulatorId,
                slotNumber = state.slotNumber,
                channelName = channelName,
                coreId = stateCore
            )
            val isNewer = existingCache != null && state.lastModified.isAfter(existingCache.cachedAt)
            val isPlayersOwn = isAsRecorded || existingCache == null || isNewer || previous != null
            if (skipKnownContent && prefs.secureSaves && !isPlayersOwn) continue

            val screenshotFile = config.slotPattern.screenshotFile(state.file)
            val screenshotMissing = existingCache?.screenshotPath == null && screenshotFile.exists()

            Log.d(TAG, "Slot ${state.slotNumber}: fileModified=${state.lastModified}, cachedAt=${existingCache?.cachedAt}, isNewer=$isNewer, screenshotMissing=$screenshotMissing")

            val contentKnown = skipKnownContent && existingCache != null && isNewer &&
                !screenshotMissing && stateCacheManager.hasSameContent(existingCache, state.file)
            val shouldCache = !contentKnown && (existingCache == null || isNewer || screenshotMissing)

            if (shouldCache && skipKnownContent && existingCache != null && staleOnServer(existingCache, state)) {
                Log.i(
                    TAG,
                    "Slot ${state.slotNumber} has a newer server state; uploading the on-disk one as its own state"
                )
                stateCacheManager.clearServerLink(existingCache.id)
            }

            if (shouldCache) {
                val cacheId = stateCacheManager.cacheState(
                    version = version,
                    platformSlug = game.platformSlug,
                    emulatorId = emulatorId,
                    slotNumber = state.slotNumber,
                    statePath = state.file.absolutePath,
                    coreId = stateCore,
                    coreVersion = coreVersion.takeIf { stateCore == coreId },
                    channelName = channelName,
                    isLocked = channelName != null
                )
                if (cacheId != null) {
                    cachedCount++
                    Log.d(TAG, "Cached state slot ${state.slotNumber} for game $gameId")
                    stateCacheManager.markForUpload(cacheId)
                }
            }
        }

        Log.d(TAG, "Cached $cachedCount states for game $gameId")

        val queuedCount = if (queueUploads && prefs.saveSyncEnabled && game.rommId != null) {
            queueStatesForUpload(version, game.rommId, emulatorId)
        } else {
            Log.d(TAG, "State cloud sync skipped: queueUploads=$queueUploads, saveSyncEnabled=${prefs.saveSyncEnabled}, rommId=${game.rommId}")
            0
        }

        return StateSyncResult.Cached(cachedCount, queuedCount)
    }

    private suspend fun statesOfMainFileToo(
        file: VersionFile,
        emulatorId: String,
        emulatorPackage: String?,
        coreId: String?
    ): Set<String> {
        if (file.isMain || emulatorId == EmulatorRegistry.BUILTIN_ID) return emptySet()
        val main = versionFiles.resolve(SaveVersionKeys.mainOf(file.version.gameId))?.takeIf { it.romPath != null } ?: return emptySet()
        return stateCacheManager.discoverStatesForGame(
            version = main,
            emulatorId = emulatorId,
            serials = stateSerialResolver.serialsFor(main, emulatorId),
            emulatorPackage = emulatorPackage,
            coreName = coreId
        ).map { it.file.absolutePath }.toSet()
    }

    private suspend fun keepFor(
        previous: SaveVersion,
        state: DiscoveredState,
        platformSlug: String,
        emulatorId: String,
        coreId: String?
    ): Boolean {
        val channelName = activeSaveRepository.getActiveChannel(previous)
        val held = stateCacheManager.getStateBySlot(previous, emulatorId, state.slotNumber, channelName, coreId)
        val isNewer = held == null || state.lastModified.isAfter(held.cachedAt)
        if (!isNewer && syncPreferencesRepository.preferences.first().secureSaves) {
            return stateCacheManager.copyLiveStateAside(state.file, emulatorId)
        }
        return stateCacheManager.cacheState(
            version = previous,
            platformSlug = platformSlug,
            emulatorId = emulatorId,
            slotNumber = state.slotNumber,
            statePath = state.file.absolutePath,
            coreId = coreId,
            channelName = channelName,
            isLocked = channelName != null
        )?.also { stateCacheManager.markForUpload(it) } != null
    }

    private fun staleOnServer(existing: StateCacheEntity, discovered: DiscoveredState): Boolean {
        val serverUpdatedAt = existing.serverUpdatedAt ?: return false
        return existing.rommSaveId != null && serverUpdatedAt.isAfter(discovered.lastModified)
    }

    private suspend fun queueStatesForUpload(version: SaveVersion, rommId: Long, emulatorId: String): Int {
        if (!versionFiles.olderEndpointsCarry(version) || snapshotRouter.get().placesStates(version, emulatorId)) return 0
        val gameId = version.gameId
        val pendingStates = stateCacheManager.getByGameAndEmulator(version, emulatorId)
            .filter { it.syncStatus != StateCacheEntity.STATUS_SYNCED || it.rommSaveId == null }

        if (pendingStates.isEmpty()) {
            Log.d(TAG, "[StateSync] QUEUE gameId=$gameId | No states to queue")
            return 0
        }

        Log.d(TAG, "[StateSync] QUEUE gameId=$gameId | Queueing ${pendingStates.size} states for upload")

        var queuedCount = 0
        for (state in pendingStates) {
            val queued = stateCacheManager.queueStateForUpload(
                stateCacheId = state.id,
                gameId = gameId,
                rommId = rommId,
                emulatorId = emulatorId
            )
            if (queued) {
                queuedCount++
            }
        }

        Log.d(TAG, "[StateSync] QUEUE gameId=$gameId | Queued $queuedCount states")

        if (queuedCount > 0) {
            stateCacheManager.processPendingStateUploads()
        }

        return queuedCount
    }
}
