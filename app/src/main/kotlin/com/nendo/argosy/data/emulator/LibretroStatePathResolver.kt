package com.nendo.argosy.data.emulator

import android.content.Context
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.PlatformLibretroSettingsDao
import com.nendo.argosy.data.preferences.BuiltinEmulatorPreferencesRepository
import com.nendo.argosy.libretro.LibretroStateSlots
import com.nendo.argosy.util.AppPaths
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Where the built-in player keeps a game's live save states, for the launch and for everything that
 * reads or writes them outside it. The first of these that is set: the platform's own state folder,
 * the state folder for every platform, the platform's folder in [BuiltinStateFolders]. A chosen
 * folder holds its states directly. Channels live only in the cache, and LibretroActivity adds the
 * folder of a variant at launch.
 */
@Singleton
class LibretroStatePathResolver @Inject constructor(
    @ApplicationContext private val context: Context,
    private val gameDao: GameDao,
    private val platformLibretroSettingsDao: PlatformLibretroSettingsDao,
    private val builtinPreferences: BuiltinEmulatorPreferencesRepository,
    private val stateFolders: BuiltinStateFolders,
) {
    suspend fun liveStateBaseDir(gameId: Long): File {
        val game = gameDao.getById(gameId)
        val chosen = game?.let { platformLibretroSettingsDao.getByPlatformId(it.platformId)?.statePath }?.takeIf { it.isNotBlank() }
            ?: builtinPreferences.getBuiltinEmulatorSettings().first().customStatePath?.takeIf { it.isNotBlank() }
        return when {
            chosen != null -> File(chosen)
            game != null -> stateFolders.folderFor(game)
            else -> AppPaths.libretroStatesDir(context.filesDir)
        }
    }

    fun liveStateFile(baseDir: File, romBaseName: String, slotNumber: Int): File =
        File(baseDir, LibretroStateSlots.fileName(romBaseName, slotNumber))
}
