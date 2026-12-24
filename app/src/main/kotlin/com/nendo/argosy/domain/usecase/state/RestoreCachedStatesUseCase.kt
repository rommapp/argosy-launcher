package com.nendo.argosy.domain.usecase.state

import android.util.Log
import com.nendo.argosy.data.emulator.ArchiveRomNaming
import com.nendo.argosy.data.emulator.CoreVersionExtractor
import com.nendo.argosy.data.emulator.EmulatorDetector
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.LibretroStatePathResolver
import com.nendo.argosy.data.emulator.RetroArchPathResolver
import com.nendo.argosy.data.emulator.StateNameKey
import com.nendo.argosy.data.emulator.StatePathConfig
import com.nendo.argosy.data.emulator.StatePathRegistry
import com.nendo.argosy.data.emulator.StateSerialResolver
import com.nendo.argosy.data.emulator.StateSlotPattern
import com.nendo.argosy.data.emulator.provenStateKey
import com.nendo.argosy.data.local.dao.EmulatorSaveConfigDao
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.StateCacheEntity
import com.nendo.argosy.data.local.entity.othersNamed
import com.nendo.argosy.data.repository.StateCacheManager
import com.nendo.argosy.libretro.LibretroStateFormat
import com.nendo.argosy.data.storage.FileAccessLayer
import com.nendo.argosy.data.sync.StateClaim
import com.nendo.argosy.data.sync.StateOwnershipTracker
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
    private val gameDao: GameDao,
    private val emulatorSaveConfigDao: EmulatorSaveConfigDao,
    private val emulatorDetector: EmulatorDetector,
    private val coreVersionExtractor: CoreVersionExtractor,
    private val retroArchPathResolver: RetroArchPathResolver,
    private val libretroStatePathResolver: LibretroStatePathResolver,
    private val stateOwnershipTracker: StateOwnershipTracker,
    private val stateSerialResolver: StateSerialResolver,
    private val fileAccessLayer: FileAccessLayer,
) {
    /**
     * [keepsRemovedAutoState] leaves the auto-resume state out when it was taken off the device
     * after it was last put there.
     */
    suspend operator fun invoke(
        gameId: Long,
        channelName: String?,
        emulatorPackage: String,
        coreId: String? = null,
        skipAutoState: Boolean = false,
        keepsRemovedAutoState: Boolean = false
    ): RestoreCachedStatesResult {
        val game = gameDao.getById(gameId)
        if (game == null) {
            Log.w(TAG, "Game not found: $gameId")
            return RestoreCachedStatesResult.Error(RestoreCachedStatesFailureReason.GameNotFound)
        }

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
        val serials = stateSerialResolver.serialsFor(gameId, emulatorId)
        stateCacheManager.detachForeignSerialStates(gameId, serials)

        val targetDir = stateDirectory(game, romPath, emulatorId, emulatorPackage, config, core)
        if (targetDir == null) {
            return RestoreCachedStatesResult.Error(RestoreCachedStatesFailureReason.StateDirectoryUnresolved)
        }
        val run = Run(game, emulatorId, config, StateNameKey(romBaseName, serials), core, channelName, targetDir)

        return try {
            targetDir.mkdirs()
            val live = targetDir.listFiles()
                ?: return RestoreCachedStatesResult.Error(RestoreCachedStatesFailureReason.StateDirectoryUnresolved)
            val wanted = placementsFor(run, skipAutoState, keepsRemovedAutoState)
            val settled = clear(run, live.filter { it.isFile }, wanted)
            val restored = wanted.filter { it.target.name !in settled }.onEach { place(run, it) }.size
            Log.d(TAG, "Restored $restored states for channel ${channelName ?: "default"} core $core, ${settled.size} left as they were")
            RestoreCachedStatesResult.Success(restored)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to restore states", e)
            RestoreCachedStatesResult.Error(RestoreCachedStatesFailureReason.Unexpected(e.message))
        }
    }

    private class Run(
        val game: GameEntity,
        val emulatorId: String,
        val config: StatePathConfig,
        val nameKey: StateNameKey,
        val core: String,
        val channelName: String?,
        val targetDir: File
    )

    private class Placement(val state: StateCacheEntity, val cacheFile: File, val target: File)

    private suspend fun stateDirectory(
        game: GameEntity,
        romPath: String,
        emulatorId: String,
        emulatorPackage: String,
        config: StatePathConfig,
        core: String
    ): File? {
        val userStateOverride = emulatorSaveConfigDao.getByEmulator(emulatorId)
            ?.takeIf { it.isUserStateOverride }
            ?.statePathPattern
        val paths = when {
            RetroArchPathResolver.isRetroArch(emulatorId) -> retroArchPathResolver.resolveStateDirectories(
                RetroArchPathResolver.Request(emulatorId = emulatorId, coreName = core, romPath = romPath)
            )
            userStateOverride != null -> listOf(userStateOverride)
            emulatorId == EmulatorRegistry.BUILTIN_ID ->
                listOf(libretroStatePathResolver.liveStateBaseDir(game.id).absolutePath)
            else -> StatePathRegistry.resolvePath(config, game.platformSlug, emulatorPackage, emulatorId)
        }.map(::File)
        return paths.firstOrNull { it.isDirectory } ?: paths.firstOrNull()
    }

    private suspend fun placementsFor(
        run: Run,
        skipAutoState: Boolean,
        keepsRemovedAutoState: Boolean
    ): List<Placement> {
        val runningCore = stateCacheManager.runningCore(run.game.id, run.emulatorId)
        return stateCacheManager.getStatesForCore(run.game.id, run.emulatorId, run.channelName, run.core)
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
        val isNameShared = run.config.slotPattern is StateSlotPattern.RomNamed &&
            gameDao.getAllRomPathOwners().othersNamed(run.game.id, run.nameKey.romBaseName).isNotEmpty()

        val settled = mutableSetOf<String>()
        for (file in live) {
            val otherAccount = stateOwnershipTracker.claim(file.absolutePath, run.emulatorId) as? StateClaim.Foreign
            val sameSlot = wanted.firstOrNull { it.target.name == file.name && otherAccount == null }?.state
            val isDone = when {
                mayBeAnotherGames(run, file, isNameShared) -> {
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

    private suspend fun mayBeAnotherGames(run: Run, file: File, isNameShared: Boolean): Boolean {
        val record = stateOwnershipTracker.recordOf(file.absolutePath, run.emulatorId)
        val recordedGame = record?.gameId ?: return isNameShared
        if (recordedGame == run.game.id) return false
        return record.describes(stateCacheManager.calculateLiveStateHash(file.absolutePath)) || isNameShared
    }

    private suspend fun archivedFor(ownerUserId: Long, run: Run, file: File): Boolean {
        val slotNumber = run.config.slotPattern.parseSlotNumber(file.name, run.nameKey) ?: return false
        return stateCacheManager.cacheState(
            gameId = run.game.id,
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
            gameId = run.game.id,
            slotNumber = state.slotNumber,
            channelName = state.channelName,
            coreId = state.writerCore ?: run.core,
            ownerUserIdOverride = state.ownerUserId
        )
        Log.d(TAG, "Restored state slot ${state.slotNumber} to ${placement.target.absolutePath}")
    }
}
