package com.nendo.argosy.data.emulator

import android.content.Context
import com.nendo.argosy.data.local.dao.PlatformLibretroSettingsDao
import com.nendo.argosy.data.preferences.BuiltinEmulatorPreferencesRepository
import com.nendo.argosy.util.AppPaths
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.firstOrNull
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Where the built-in player keeps battery saves: beside the rom, else the folder chosen for the
 * platform, else the one chosen for every platform, else the platform's folder in
 * [BuiltinSaveFolders]. Cores that save whole folders keep them inside it.
 */
@Singleton
class LibretroSavePathResolver @Inject constructor(
    @ApplicationContext private val context: Context,
    private val platformLibretroSettingsDao: PlatformLibretroSettingsDao,
    private val builtinPreferences: BuiltinEmulatorPreferencesRepository,
    private val saveFolders: BuiltinSaveFolders,
) {
    suspend fun liveSaveBaseDir(platformId: Long?, besideRomDir: String? = null): File {
        val chosen = besideRomDir?.takeIf { it.isNotBlank() }
            ?: platformId?.let { platformLibretroSettingsDao.getByPlatformId(it)?.savePath }?.takeIf { it.isNotBlank() }
            ?: builtinPreferences.getBuiltinEmulatorSettings().firstOrNull()?.customSavePath?.takeIf { it.isNotBlank() }
        return when {
            chosen != null -> File(chosen)
            platformId != null -> saveFolders.folderFor(platformId)
            else -> AppPaths.libretroSavesDir(context.filesDir)
        }
    }

    suspend fun liveSaveBaseDir(platformSlug: String): File =
        liveSaveBaseDir(saveFolders.platformIdOf(platformSlug))

    fun isDefaultBase(dir: File): Boolean =
        AppPaths.libretroSavesDir(context.filesDir).let { it == dir.absoluteFile || it == dir.absoluteFile.parentFile }
}
