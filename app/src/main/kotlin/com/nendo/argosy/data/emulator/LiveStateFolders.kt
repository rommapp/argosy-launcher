package com.nendo.argosy.data.emulator

import com.nendo.argosy.data.local.dao.EmulatorSaveConfigDao
import com.nendo.argosy.data.sync.VersionFile
import java.io.File
import javax.inject.Inject

/**
 * The folder an emulator reads a version's save states from.
 */
class LiveStateFolders @Inject constructor(
    private val emulatorSaveConfigDao: EmulatorSaveConfigDao,
    private val retroArchPathResolver: RetroArchPathResolver,
    private val libretroStatePathResolver: LibretroStatePathResolver
) {
    /**
     * The first candidate that exists, else the first one, else null when none can be resolved.
     */
    suspend fun folderFor(file: VersionFile, config: StatePathConfig, emulatorId: String, emulatorPackage: String, core: String): File? {
        val chosen = emulatorSaveConfigDao.getByEmulator(emulatorId)
            ?.takeIf { it.isUserStateOverride }
            ?.statePathPattern
        val candidates = when {
            RetroArchPathResolver.isRetroArch(emulatorId) -> retroArchPathResolver.resolveStateDirectories(
                RetroArchPathResolver.Request(emulatorId = emulatorId, coreName = core, romPath = file.romPath)
            )
            chosen != null -> listOf(chosen)
            emulatorId == EmulatorRegistry.BUILTIN_ID ->
                listOf(libretroStatePathResolver.liveStateDir(file).absolutePath)
            else -> StatePathRegistry.resolvePath(config, file.game.platformSlug, emulatorPackage, emulatorId)
        }.map(::File)
        return candidates.firstOrNull { it.isDirectory } ?: candidates.firstOrNull()
    }
}
