package com.nendo.argosy.data.emulator.savepath

import android.content.Context
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.SavePathConfig
import com.nendo.argosy.data.emulator.config.ConfigRead
import com.nendo.argosy.data.emulator.config.ConfigRootRunner
import com.nendo.argosy.data.emulator.config.ConfigRootScripts
import com.nendo.argosy.data.storage.FileAccessLayer
import com.nendo.argosy.util.Logger
import com.nendo.argosy.util.RootShell
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The folder a melonDS Android build saves a ROM into when that is not its app folder.
 *
 * With root, [MelonDsSaveLocation] decides from the emulator's own settings and ROM library.
 * Without root those files are out of reach, so the save beside the ROM wins when it is the newer
 * of the two copies; a folder chosen in the emulator's settings cannot be seen then.
 */
@Singleton
class MelonDsSaveFolder @Inject constructor(
    @ApplicationContext private val context: Context,
    private val fal: FileAccessLayer
) {
    private data class Snapshot(val readAt: Long, val prefs: MelonDsSaveLocation.Prefs, val romData: String?)

    private val snapshots = mutableMapOf<String, Snapshot>()

    /**
     * The app folder of [emulatorPackage] when it is another build than the one [config]'s default
     * paths name, such as the nightly. Null for that one, and for any other emulator.
     */
    fun appFolderOfOtherBuild(config: SavePathConfig, emulatorPackage: String?): String? {
        if (emulatorPackage == null || config.emulatorId !in MELONDS_CONFIG_IDS) return null
        return appSaveDir(emulatorPackage).takeIf { emulatorPackage != EmulatorRegistry.getById(config.emulatorId)?.packageName }
    }

    fun saveDirFor(config: SavePathConfig, romPath: String?, emulatorPackage: String?): String? {
        if (romPath == null || config.emulatorId !in MELONDS_CONFIG_IDS) return null
        val packageName = emulatorPackage ?: EmulatorRegistry.getById(config.emulatorId)?.packageName ?: return null
        val rom = File(romPath)
        val extension = config.saveExtensions.firstOrNull { it != "*" } ?: SAVE_EXTENSION
        val snapshot = snapshot(packageName)
        val dir = if (snapshot != null) {
            val library = MelonDsSaveLocation.libraryFolder(
                snapshot.romData,
                rom.name,
                romSize = fal.length(romPath).takeIf { it > 0 },
                sizeOf = { path -> fal.length(path).takeIf { it > 0 } }
            )
            MelonDsSaveLocation.saveDir(snapshot.prefs, library)
        } else {
            besideRomWhenNewer(rom, packageName, extension)
        }
        Logger.debug(TAG, "[SaveSync] MELONDS | package=$packageName rooted=${snapshot != null} dir=${dir ?: "app folder"}")
        return dir
    }

    private fun besideRomWhenNewer(rom: File, packageName: String, extension: String): String? {
        val romDir = rom.parent ?: return null
        val beside = "$romDir/${rom.nameWithoutExtension}.$extension"
        if (!fal.exists(beside)) return null
        val appCopy = "${appSaveDir(packageName)}/${rom.nameWithoutExtension}.$extension"
        if (fal.exists(appCopy) && fal.lastModified(appCopy) > fal.lastModified(beside)) return null
        return romDir
    }

    private fun snapshot(packageName: String): Snapshot? = synchronized(snapshots) {
        val now = System.currentTimeMillis()
        snapshots[packageName]?.takeIf { now - it.readAt < SNAPSHOT_TTL_MS }?.let { return it }
        if (!RootShell.isAvailable) return null
        val prefsText = when (val read = readPrivate(packageName, "shared_prefs/${MelonDsSaveLocation.prefsFileName(packageName)}")) {
            is ConfigRead.Found -> read.bytes.toString(Charsets.UTF_8)
            ConfigRead.Missing -> null
            ConfigRead.Unreadable -> return null
        }
        val prefs = MelonDsSaveLocation.parsePrefs(prefsText) ?: return null
        val romData = when (val read = readPrivate(packageName, "files/$ROM_DATA_FILE")) {
            is ConfigRead.Found -> read.bytes.toString(Charsets.UTF_8)
            ConfigRead.Missing -> null
            ConfigRead.Unreadable -> return null
        }
        Snapshot(now, prefs, romData).also { snapshots[packageName] = it }
    }

    private fun readPrivate(packageName: String, relativePath: String): ConfigRead =
        ConfigRootScripts.read(
            runner = ConfigRootRunner { script -> RootShell.run(context, script) },
            path = "/data/data/$packageName/$relativePath",
            workDir = File(context.cacheDir, ConfigRootScripts.WORK_DIR)
        )

    private fun appSaveDir(packageName: String): String =
        "${android.os.Environment.getExternalStorageDirectory().absolutePath}/Android/data/$packageName/files/saves"

    private companion object {
        const val TAG = "MelonDsSaveFolder"
        const val ROM_DATA_FILE = "rom_data.json"
        const val SAVE_EXTENSION = "sav"
        const val SNAPSHOT_TTL_MS = 10_000L
        val MELONDS_CONFIG_IDS = setOf("melonds", "melondualds")
    }
}
