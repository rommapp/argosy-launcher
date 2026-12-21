package com.nendo.argosy.data.emulator.savepath

import android.content.Context
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.config.ConfigRead
import com.nendo.argosy.data.emulator.config.ConfigRootRunner
import com.nendo.argosy.data.emulator.config.ConfigRootScripts
import com.nendo.argosy.util.Logger
import com.nendo.argosy.util.RootShell
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The save folder an installed emulator reports in its own settings, for the emulators whose
 * settings name one. Reading them needs root; without it, or when the emulator has not chosen a
 * folder, the answer is null and the other save path sources decide.
 */
@Singleton
class EmulatorConfigSaveFolders @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private data class Snapshot(val readAt: Long, val folder: String?)

    private val snapshots = mutableMapOf<String, Snapshot>()

    suspend fun saveRootFor(configId: String, emulatorPackage: String?): String? {
        val key = N3dsUserFolder.keyFor(configId) ?: return null
        val packageName = emulatorPackage ?: EmulatorRegistry.getById(configId)?.packageName ?: return null
        return withContext(Dispatchers.IO) { read(packageName, key) }
    }

    private fun read(packageName: String, key: String): String? {
        synchronized(snapshots) {
            val now = System.currentTimeMillis()
            snapshots[packageName]?.takeIf { now - it.readAt < SNAPSHOT_TTL_MS }?.let { return it.folder }
            if (!RootShell.isAvailable) return null
            val folder = when (val read = readPrefs(packageName)) {
                is ConfigRead.Found -> N3dsUserFolder.saveRoot(read.bytes.toString(Charsets.UTF_8), key)
                ConfigRead.Missing -> null
                ConfigRead.Unreadable -> return null
            }
            Logger.debug(TAG, "[SaveSync] CONFIG_ROOT | package=$packageName key=$key folder=${folder ?: "none"}")
            snapshots[packageName] = Snapshot(now, folder)
            return folder
        }
    }

    private fun readPrefs(packageName: String): ConfigRead =
        ConfigRootScripts.read(
            runner = ConfigRootRunner { script -> RootShell.run(context, script) },
            path = "/data/data/$packageName/shared_prefs/${N3dsUserFolder.prefsFileName(packageName)}",
            workDir = File(context.cacheDir, ConfigRootScripts.WORK_DIR)
        )

    private companion object {
        const val TAG = "EmulatorConfigSaveFolders"
        const val SNAPSHOT_TTL_MS = 10_000L
    }
}
