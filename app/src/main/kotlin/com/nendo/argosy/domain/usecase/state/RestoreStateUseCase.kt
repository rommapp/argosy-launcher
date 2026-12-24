package com.nendo.argosy.domain.usecase.state

import com.nendo.argosy.data.emulator.ArchiveRomNaming
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.StateNameKey
import com.nendo.argosy.data.emulator.StatePathRegistry
import com.nendo.argosy.data.emulator.StateSerialResolver
import com.nendo.argosy.data.repository.StateCacheManager
import com.nendo.argosy.data.sync.SaveVersionKeys
import com.nendo.argosy.data.sync.VersionFileResolver
import com.nendo.argosy.libretro.LibretroStateFormat
import java.io.File
import javax.inject.Inject

sealed class RestoreStateResult {
    data object Success : RestoreStateResult()
    data class Error(val reason: RestoreStateFailureReason) : RestoreStateResult()
    data class OtherCoreFormat(val writerCore: String?) : RestoreStateResult()
    data object NotFound : RestoreStateResult()
    data object NoConfig : RestoreStateResult()
}

/**
 * Why [RestoreStateUseCase] could not write a cached save state back to disk.
 */
sealed class RestoreStateFailureReason {
    data object TargetPathUnresolved : RestoreStateFailureReason()
    data object WriteFailed : RestoreStateFailureReason()
}

class RestoreStateUseCase @Inject constructor(
    private val stateCacheManager: StateCacheManager,
    private val stateSerialResolver: StateSerialResolver,
    private val versionFiles: VersionFileResolver
) {
    /**
     * Writes a cached state back to where the emulator will look for it.
     *
     * RetroArch sorts states into a per-core folder by default, so the core has to be known to
     * land the file in the same directory the capture came from - without one the state goes to
     * the parent and the emulator never sees it. [currentCoreId] is the core the game runs with, and
     * a state another core made is refused. The core's version is never compared.
     */
    suspend operator fun invoke(
        cacheId: Long,
        emulatorId: String,
        currentCoreId: String? = null,
        emulatorPackage: String? = null
    ): RestoreStateResult {
        val cache = stateCacheManager.getStateById(cacheId)
            ?: return RestoreStateResult.NotFound

        val config = StatePathRegistry.getConfig(emulatorId)
            ?: return RestoreStateResult.NoConfig

        val writer = cache.writerCore
        if (writer != null && currentCoreId != null && writer != currentCoreId) {
            return RestoreStateResult.OtherCoreFormat(writer)
        }
        if (!stateCacheManager.loadableByRunningCore(cache, emulatorId)) {
            val headerWriter = stateCacheManager.getCacheFile(cache)
                ?.let { LibretroStateFormat.writerOf(LibretroStateFormat.headerOf(it)) }
            return RestoreStateResult.OtherCoreFormat(headerWriter)
        }

        val file = versionFiles.resolve(SaveVersionKeys.ofRecord(cache.gameId, cache.romFileId))
        val romFile = file?.romPath?.let(::File)
            ?: return RestoreStateResult.Error(RestoreStateFailureReason.TargetPathUnresolved)
        val romBaseName = if (emulatorId == EmulatorRegistry.BUILTIN_ID) {
            ArchiveRomNaming.liveBaseName(romFile, file.game.platformSlug, file.game.isMultiDisc)
        } else {
            romFile.nameWithoutExtension
        }
        val targetPath = stateCacheManager.buildStateTargetPath(
            version = file,
            config = config,
            key = StateNameKey(romBaseName, stateSerialResolver.serialsFor(file, emulatorId)),
            cache = cache,
            emulatorId = emulatorId,
            coreName = currentCoreId ?: cache.coreId,
            emulatorPackage = emulatorPackage
        ) ?: return RestoreStateResult.Error(RestoreStateFailureReason.TargetPathUnresolved)

        val success = stateCacheManager.restoreState(cacheId, targetPath)
        return if (success) {
            RestoreStateResult.Success
        } else {
            RestoreStateResult.Error(RestoreStateFailureReason.WriteFailed)
        }
    }
}
