package com.nendo.argosy.domain.usecase.state

import android.util.Log
import com.nendo.argosy.data.emulator.ArchiveRomNaming
import com.nendo.argosy.data.emulator.CoreVersionExtractor
import com.nendo.argosy.data.emulator.EmulatorDetector
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.LiveStateFolders
import com.nendo.argosy.data.emulator.StateNameKey
import com.nendo.argosy.data.emulator.StatePathConfig
import com.nendo.argosy.data.emulator.StatePathRegistry
import com.nendo.argosy.data.emulator.StateSerialResolver
import com.nendo.argosy.data.emulator.StateSlotPattern
import com.nendo.argosy.data.emulator.provenStateKey
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.StateCacheEntity
import com.nendo.argosy.data.repository.StateCacheManager
import com.nendo.argosy.libretro.LibretroStateFormat
import com.nendo.argosy.data.storage.FileAccessLayer
import com.nendo.argosy.data.sync.LiveStateOwners
import com.nendo.argosy.data.sync.LiveStateSlot
import com.nendo.argosy.data.sync.SaveVersion
import com.nendo.argosy.data.sync.StateClaim
import com.nendo.argosy.data.sync.StateOwnershipTracker
import com.nendo.argosy.data.sync.VersionFile
import com.nendo.argosy.data.sync.VersionFileResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

private const val TAG = "RestoreCachedStates"
private const val AUTO_SLOT = -1

sealed class RestoreCachedStatesResult {
    data class Success(val restoredCount: Int) : RestoreCachedStatesResult()
    data class Error(val reason: RestoreCachedStatesFailureReason) : RestoreCachedStatesResult()
    data object NotConfigured : RestoreCachedStatesResult()
    data object NoStates : RestoreCachedStatesResult()
}

/**
 * Why [RestoreCachedStatesUseCase] could not put cached states back on disk. [Unexpected] carries
 * the exception's own untranslated text.
 */
sealed class RestoreCachedStatesFailureReason {
    data object GameNotFound : RestoreCachedStatesFailureReason()
    data object NoLocalPath : RestoreCachedStatesFailureReason()
    data object StateDirectoryUnresolved : RestoreCachedStatesFailureReason()
    data class Unexpected(val message: String?) : RestoreCachedStatesFailureReason()
}

/**
 * Makes a game's live states exactly the ones its channel holds for the core it runs with. The
 * game's other live states are moved aside first. A live file stays, and its slot is left alone,
 * when it may be another game's or could not be moved.
 */
class RestoreCachedStatesUseCase @Inject constructor(
    private val stateCacheManager: StateCacheManager,
    private val versionFiles: VersionFileResolver,
    private val emulatorDetector: EmulatorDetector,
    private val coreVersionExtractor: CoreVersionExtractor,
    private val liveStateFolders: LiveStateFolders,
    private val stateOwnershipTracker: StateOwnershipTracker,
    private val liveStateOwners: LiveStateOwners,
    private val stateSerialResolver: StateSerialResolver,
    private val fileAccessLayer: FileAccessLayer,
) {
    /**
     * [keepsRemovedAutoState] leaves the auto-resume state out when it was taken off the device
     * after it was last put there.
     */
    suspend operator fun invoke(
        version: SaveVersion,
        channelName: String?,
        emulatorPackage: String,
        coreId: String? = null,
        skipAutoState: Boolean = false,
        keepsRemovedAutoState: Boolean = false
    ): RestoreCachedStatesResult = withContext(Dispatchers.IO) {
        restore(version, channelName, emulatorPackage, coreId, skipAutoState, keepsRemovedAutoState)
    }

    private suspend fun restore(
        version: SaveVersion,
        channelName: String?,
        emulatorPackage: String,
        coreId: String?,
        skipAutoState: Boolean,
        keepsRemovedAutoState: Boolean
    ): RestoreCachedStatesResult {
        val gameId = version.gameId
        val file = versionFiles.resolve(version)
        if (file == null) {
            Log.w(TAG, "Game not found: $version")
            return RestoreCachedStatesResult.Error(RestoreCachedStatesFailureReason.GameNotFound)
        }
        val game = file.game

        val romPath = game.localPath
        if (romPath == null) {
            Log.w(TAG, "Game has no local path: $gameId")
            return RestoreCachedStatesResult.Error(RestoreCachedStatesFailureReason.NoLocalPath)
        }

        val emulatorId = emulatorDetector.getByPackage(emulatorPackage)?.id
        val config = emulatorId?.let(StatePathRegistry::getConfig)
        if (config == null) {
            Log.w(TAG, "No state config for $emulatorPackage")
            return RestoreCachedStatesResult.NotConfigured
        }

        val core = coreId ?: coreVersionExtractor.getCoreIdForEmulator(emulatorId, game)
        if (core == null) {
            Log.w(TAG, "No core known for gameId=$gameId under $emulatorId, its states are left alone")
            return RestoreCachedStatesResult.NotConfigured
        }

        val romFile = File(romPath)
        val romBaseName = if (emulatorId == EmulatorRegistry.BUILTIN_ID) {
            ArchiveRomNaming.liveBaseName(romFile, game.platformSlug, game.isMultiDisc)
        } else {
            romFile.nameWithoutExtension
        }
        val serials = stateSerialResolver.serialsFor(file, emulatorId)
        stateCacheManager.detachForeignSerialStates(file.version, serials)

        val targetDir = liveStateFolders.folderFor(file, config, emulatorId, emulatorPackage, core)
        if (targetDir == null) {
            return RestoreCachedStatesResult.Error(RestoreCachedStatesFailureReason.StateDirectoryUnresolved)
        }
        val run = Run(file, emulatorId, config, StateNameKey(romBaseName, serials), core, channelName, targetDir)

        return try {
            targetDir.mkdirs()
            val live = targetDir.listFiles()
                ?: return RestoreCachedStatesResult.Error(RestoreCachedStatesFailureReason.StateDirectoryUnresolved)
            val wanted = placementsFor(run, skipAutoState, keepsRemovedAutoState)
            val settled = clear(run, live.filter { it.isFile }, wanted)
            val restored = wanted.filter { placement -> placement.target.name !in settled }.onEach { place(run, it) }.size
            Log.d(TAG, "Restored $restored states for channel ${channelName ?: "default"} core $core, ${settled.size} left as they were")
            RestoreCachedStatesResult.Success(restored)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to restore states", e)
            RestoreCachedStatesResult.Error(RestoreCachedStatesFailureReason.Unexpected(e.message))
        }
    }

    private class Run(
        val file: VersionFile,
        val emulatorId: String,
        val config: StatePathConfig,
        val nameKey: StateNameKey,
        val core: String,
        val channelName: String?,
        val targetDir: File
    ) {
        val game: GameEntity get() = file.game
        val version: SaveVersion get() = file.version
    }

    private class Placement(val state: StateCacheEntity, val cacheFile: File, val target: File)

    private suspend fun placementsFor(
        run: Run,
        skipAutoState: Boolean,
        keepsRemovedAutoState: Boolean
    ): List<Placement> {
        val runningCore = stateCacheManager.runningCore(run.game.id, run.emulatorId)
        return stateCacheManager.getStatesForCore(run.version, run.emulatorId, run.channelName, run.core)
            .filterNot { skipAutoState && it.slotNumber == AUTO_SLOT }
            .mapNotNull { state ->
                val cacheFile = stateCacheManager.getCacheFile(state)
                if (cacheFile == null) {
                    Log.w(TAG, "Cache file not found for state ${state.id}")
                    return@mapNotNull null
                }
                if (!LibretroStateFormat.readableBy(runningCore, cacheFile)) {
                    Log.w(TAG, "Skipping restore of ${cacheFile.name}: $runningCore cannot load a state saved by another core")
                    return@mapNotNull null
                }
                val name = provenStateKey(run.config.slotPattern, run.nameKey, cacheFile)
                    ?.let { run.config.slotPattern.targetFileName(it, state.slotNumber, cacheFile.name) }
                if (name == null) {
                    Log.w(TAG, "Skipping restore of ${cacheFile.name}: no live name belongs to this game")
                    return@mapNotNull null
                }
                Placement(state, cacheFile, File(run.targetDir, name))
            }
            .filterNot { keepsRemovedAutoState && it.state.slotNumber == AUTO_SLOT && wasRemoved(run, it) }
    }

    private suspend fun wasRemoved(run: Run, placement: Placement): Boolean {
        if (placement.target.exists()) return false
        val recorded = stateOwnershipTracker.recordOf(placement.target.absolutePath, run.emulatorId)?.contentHash
        return recorded != null && recorded == stateCacheManager.calculateLiveStateHash(placement.cacheFile.absolutePath)
    }

    private suspend fun clear(run: Run, files: List<File>, wanted: List<Placement>): Set<String> {
        val live = files.filter { run.config.slotPattern.parseSlotNumber(it.name, run.nameKey) != null }
        if (live.isEmpty()) return emptySet()
        fileAccessLayer.prepareFolderAccess(*live.map { it.absolutePath }.toTypedArray())
        val notProvenOwn = if (run.config.slotPattern is StateSlotPattern.RomNamed) {
            liveStateOwners.notProvenOwn(run.file, run.emulatorId, run.nameKey.romBaseName, run.targetDir, live)
        } else {
            emptySet()
        }

        val settled = mutableSetOf<String>()
        for (file in live) {
            val otherAccount = stateOwnershipTracker.claim(file.absolutePath, run.emulatorId) as? StateClaim.Foreign
            val sameSlot = wanted.firstOrNull { it.target.name == file.name && otherAccount == null }?.state
            val isDone = when {
                file in notProvenOwn && !isOtherVersions(run, file) -> {
                    Log.w(TAG, "Leaving ${file.name} in place: it may be another game's")
                    true
                }
                otherAccount != null && !archivedFor(otherAccount.ownerUserId, run, file) -> {
                    Log.w(TAG, "Leaving ${file.name} in place: it is another account's and could not be archived")
                    true
                }
                sameSlot != null && stateCacheManager.hasSameContent(sameSlot, file) -> true
                !stateCacheManager.displaceLiveState(file, run.emulatorId) -> {
                    Log.w(TAG, "Leaving ${file.name} in place: could not move it aside")
                    true
                }
                else -> false
            }
            if (isDone) settled += file.name else stateOwnershipTracker.clear(file.absolutePath, run.emulatorId)
        }
        return settled
    }

    private suspend fun isOtherVersions(run: Run, file: File): Boolean =
        run.emulatorId != EmulatorRegistry.BUILTIN_ID &&
            stateOwnershipTracker.recordOf(file.absolutePath, run.emulatorId)?.gameId == run.game.id

    private suspend fun archivedFor(ownerUserId: Long, run: Run, file: File): Boolean {
        val slotNumber = run.config.slotPattern.parseSlotNumber(file.name, run.nameKey) ?: return false
        return stateCacheManager.cacheState(
            version = run.version,
            platformSlug = run.game.platformSlug,
            emulatorId = run.emulatorId,
            slotNumber = slotNumber,
            statePath = file.absolutePath,
            coreId = run.core,
            channelName = run.channelName,
            ownerUserIdOverride = ownerUserId
        ) != null
    }

    private suspend fun place(run: Run, placement: Placement) {
        val state = placement.state
        placement.cacheFile.copyTo(placement.target, overwrite = true)
        placement.target.setLastModified(minOf(state.cachedAt, state.serverUpdatedAt ?: state.cachedAt).toEpochMilli())
        stateCacheManager.restoreScreenshot(state, placement.target)
        stateOwnershipTracker.record(
            statePath = placement.target.absolutePath,
            emulatorId = run.emulatorId,
            contentHash = stateCacheManager.calculateLiveStateHash(placement.target.absolutePath),
            slot = LiveStateSlot(
                gameId = run.game.id,
                romFileId = state.romFileId,
                slotNumber = state.slotNumber,
                channelName = state.channelName,
                coreId = state.writerCore ?: run.core
            ),
            ownerUserIdOverride = state.ownerUserId
        )
        Log.d(TAG, "Restored state slot ${state.slotNumber} to ${placement.target.absolutePath}")
    }
}
