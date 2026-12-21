package com.nendo.argosy.data.emulator.savepath

import android.content.Context
import com.nendo.argosy.data.repository.EmulatorSaveConfigRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The save folder the player set for [configId] in Argosy, [chosenFolder], and the different one
 * the installed emulator's own settings name, [reportedFolder].
 */
data class SaveFolderMismatch(
    val configId: String,
    val platformSlug: String,
    val chosenFolder: String,
    val reportedFolder: String
)

internal interface KeptSaveFolders {
    fun keptOver(configId: String): String?
    fun keep(configId: String, reportedFolder: String)
}

private class SharedPreferencesKeptSaveFolders(context: Context) : KeptSaveFolders {
    private val prefs by lazy { context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }

    override fun keptOver(configId: String): String? = prefs.getString(configId, null)

    override fun keep(configId: String, reportedFolder: String) {
        prefs.edit().putString(configId, reportedFolder).apply()
    }

    private companion object {
        const val PREFS_NAME = "save_folder_mismatch_kept"
    }
}

@Singleton
class SaveFolderMismatchCheck internal constructor(
    private val authority: SavePathAuthority,
    private val repository: EmulatorSaveConfigRepository,
    private val keptFolders: KeptSaveFolders
) {
    @Inject constructor(
        authority: SavePathAuthority,
        repository: EmulatorSaveConfigRepository,
        @ApplicationContext context: Context
    ) : this(authority, repository, SharedPreferencesKeptSaveFolders(context))

    /**
     * The mismatch to ask about before launch, or null when either folder is unknown, both name
     * the same place, or the player already kept their folder over this exact reported one.
     */
    suspend fun find(platformSlug: String, emulatorId: String, emulatorPackage: String?): SaveFolderMismatch? {
        val configId = authority.configIdFor(SavePathRequest(platformSlug, emulatorId, emulatorPackage)) ?: return null
        val chosen = repository.resolveUserSavePath(configId, platformSlug, emulatorPackage) ?: return null
        val reported = repository.resolveConfigSavePath(configId, emulatorPackage) ?: return null
        if (sameFolder(chosen, reported)) return null
        val kept = withContext(Dispatchers.IO) { keptFolders.keptOver(configId) }
        if (kept != null && sameFolder(kept, reported)) return null
        return SaveFolderMismatch(configId, platformSlug, chosen, reported)
    }

    suspend fun useReported(mismatch: SaveFolderMismatch) {
        repository.resetUserSavePath(mismatch.configId, mismatch.platformSlug)
    }

    suspend fun keepChosen(mismatch: SaveFolderMismatch) {
        withContext(Dispatchers.IO) { keptFolders.keep(mismatch.configId, mismatch.reportedFolder) }
    }

    private fun sameFolder(a: String, b: String): Boolean =
        canonical(a).equals(canonical(b), ignoreCase = true)

    private fun canonical(path: String): String {
        val trimmed = path.trimEnd('/')
        return SHARED_STORAGE_ALIASES.firstOrNull { trimmed == it || trimmed.startsWith("$it/") }
            ?.let { PRIMARY_STORAGE + trimmed.removePrefix(it) }
            ?: trimmed
    }

    private companion object {
        const val PRIMARY_STORAGE = "/storage/emulated/0"
        val SHARED_STORAGE_ALIASES = listOf("/sdcard", "/storage/self/primary", "/mnt/sdcard")
    }
}
