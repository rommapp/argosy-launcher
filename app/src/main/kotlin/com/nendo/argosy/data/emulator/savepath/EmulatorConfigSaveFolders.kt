package com.nendo.argosy.data.emulator.savepath

import android.content.Context
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.config.ConfigFileLocation
import com.nendo.argosy.data.emulator.config.ConfigRead
import com.nendo.argosy.data.emulator.config.ConfigRootRunner
import com.nendo.argosy.data.emulator.config.ConfigRootScripts
import com.nendo.argosy.data.storage.FileAccessLayer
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
 * settings name one. Settings in the emulator's private folder need root; settings on shared
 * storage are read directly and through root when that fails. When nothing can be read, or the
 * emulator has not chosen a folder, the answer is null and the other save path sources decide.
 */
@Singleton
class EmulatorConfigSaveFolders @Inject constructor(
    @ApplicationContext private val context: Context,
    private val fal: FileAccessLayer
) {
    private data class Snapshot(val readAt: Long, val folder: String?)

    private sealed interface Found {
        data class Text(val text: String, val dataRoot: String) : Found
        data object Absent : Found
        data object Unreadable : Found
    }

    private val snapshots = mutableMapOf<String, Snapshot>()

    suspend fun saveRootFor(configId: String, emulatorPackage: String?): String? {
        val rule = ConfigSaveRules.ruleFor(configId) ?: return null
        val packageName = emulatorPackage
            ?: EmulatorRegistry.getById(ConfigSaveRules.emulatorIdOf(configId))?.packageName
            ?: return null
        return withContext(Dispatchers.IO) { read(configId, packageName, rule) }
    }

    /**
     * The memory card settings [emulatorPackage] keeps in its private preferences, as
     * [Pcsx2DataFolder.cardSettingsOf] gives them. Null without root, and for an emulator that
     * keeps them in its data folder.
     */
    suspend fun privateCardSettings(emulatorPackage: String?): String? {
        if (emulatorPackage == null || !Pcsx2DataFolder.keepsPrivateSettings(emulatorPackage)) return null
        return withContext(Dispatchers.IO) { readCardSettings(emulatorPackage) }
    }

    private fun readCardSettings(packageName: String): String? {
        val cacheKey = "$CARD_SETTINGS_KEY|$packageName"
        synchronized(snapshots) {
            val now = System.currentTimeMillis()
            snapshots[cacheKey]?.takeIf { now - it.readAt < SNAPSHOT_TTL_MS }?.let { return it.folder }
            val path = "/data/data/$packageName/shared_prefs/${N3dsUserFolder.prefsFileName(packageName)}"
            val settings = when (val found = readPrivate(listOf(path), dataRoots(packageName).first())) {
                is Found.Text -> Pcsx2DataFolder.cardSettingsOf(found.text)
                Found.Absent -> null
                Found.Unreadable -> return null
            }
            Logger.debug(TAG, "[SaveSync] CARD_SETTINGS | package=$packageName found=${settings != null}")
            snapshots[cacheKey] = Snapshot(now, settings)
            return settings
        }
    }

    private fun read(configId: String, packageName: String, rule: ConfigSaveRule): String? {
        val cacheKey = "$configId|$packageName"
        synchronized(snapshots) {
            val now = System.currentTimeMillis()
            snapshots[cacheKey]?.takeIf { now - it.readAt < SNAPSHOT_TTL_MS }?.let { return it.folder }
            val folder = when (val found = find(packageName, rule)) {
                is Found.Text -> rule.saveRoot(found.text, found.dataRoot)
                Found.Absent -> null
                Found.Unreadable -> return null
            }
            Logger.debug(TAG, "[SaveSync] CONFIG_ROOT | config=$configId package=$packageName folder=${folder ?: "none"}")
            snapshots[cacheKey] = Snapshot(now, folder)
            return folder
        }
    }

    private fun find(packageName: String, rule: ConfigSaveRule): Found {
        val dataRoots = dataRoots(packageName)
        val relativePaths = rule.relativePaths(packageName)
        return when (rule.location) {
            ConfigFileLocation.PACKAGE_DATA -> readPrivate(
                relativePaths.map { "/data/data/$packageName/$it" },
                dataRoots.first()
            )
            ConfigFileLocation.DATA_ROOT -> readShared(dataRoots, relativePaths)
        }
    }

    private fun readShared(dataRoots: List<String>, relativePaths: List<String>): Found {
        val present = dataRoots.flatMap { root -> relativePaths.map { root to "$root/$it" } }
            .filter { (_, path) -> fal.exists(path) }
            .maxByOrNull { (_, path) -> fal.lastModified(path) }
        if (present != null) {
            val text = fal.readBytes(present.second)?.toString(Charsets.UTF_8)
            if (text != null) return Found.Text(text, present.first)
        }
        if (!RootShell.isAvailable) return if (present == null) Found.Absent else Found.Unreadable
        for (root in dataRoots) {
            when (val found = readPrivate(relativePaths.map { "$root/$it" }, root)) {
                is Found.Text, Found.Unreadable -> return found
                Found.Absent -> continue
            }
        }
        return Found.Absent
    }

    private fun readPrivate(paths: List<String>, dataRoot: String): Found {
        if (!RootShell.isAvailable) return Found.Unreadable
        for (path in paths) {
            when (val read = readThroughRoot(path)) {
                is ConfigRead.Found -> return Found.Text(read.bytes.toString(Charsets.UTF_8), dataRoot)
                ConfigRead.Missing -> continue
                ConfigRead.Unreadable -> return Found.Unreadable
            }
        }
        return Found.Absent
    }

    private fun readThroughRoot(path: String): ConfigRead =
        ConfigRootScripts.read(
            runner = ConfigRootRunner { script -> RootShell.run(context, script) },
            path = path,
            workDir = File(context.cacheDir, ConfigRootScripts.WORK_DIR)
        )

    private fun dataRoots(packageName: String): List<String> =
        fal.externalStorageRoots()
            .map { "${it.trimEnd('/')}/$ANDROID_DATA/$packageName/$FILES_DIR" }
            .ifEmpty { listOf("$PRIMARY_STORAGE/$ANDROID_DATA/$packageName/$FILES_DIR") }
            .distinct()

    private companion object {
        const val TAG = "EmulatorConfigSaveFolders"
        const val SNAPSHOT_TTL_MS = 10_000L
        const val CARD_SETTINGS_KEY = "cards"
        const val ANDROID_DATA = "Android/data"
        const val FILES_DIR = "files"
        const val PRIMARY_STORAGE = "/storage/emulated/0"
    }
}
