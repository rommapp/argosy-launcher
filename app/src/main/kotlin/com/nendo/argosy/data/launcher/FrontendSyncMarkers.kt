package com.nendo.argosy.data.launcher

import com.nendo.argosy.data.preferences.StoragePreferencesRepository
import com.nendo.argosy.util.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reads the marker files in one Frontend Sync folder. A marker holds a single positive decimal id
 * of at most 128 bytes. Steam and GameNative markers carry 32-bit ids, so [read] skips anything
 * larger, such as DroidDeck's added-exe entries. DroidDeck's store markers carry unsigned 64-bit
 * ids, which [readStore] keeps. Anything else in the folder, such as DroidDeck's inventory json
 * and images directory, is skipped.
 */
object FrontendSyncMarkers {
    private const val TAG = "FrontendSyncMarkers"
    private const val MAX_MARKER_BYTES = 128L
    private val MARKER_ID = Regex("[1-9][0-9]{0,19}")

    /**
     * The markers in [dir], or null when the folder or any marker in it cannot be read, so a
     * caller never mistakes an unreadable marker for an uninstalled game.
     */
    fun read(dir: File, folder: GameNativeSyncFolder): List<Pair<Int, String>>? =
        readIds(dir, folder.markerExtension, ::parseId)

    /**
     * DroidDeck's [store] markers in [dir], each id an unsigned 64-bit value held in a Long's two's
     * complement bits (see [parseUnsignedId]). Null under the same conditions as [read].
     */
    fun readStore(dir: File, store: StorePlatform): List<Pair<Long, String>>? =
        readIds(dir, store.markerExtension, ::parseUnsignedId)

    fun parseId(content: String): Int? =
        content.trim().takeIf { MARKER_ID.matches(it) }?.toIntOrNull()

    /**
     * An unsigned 64-bit decimal id stored in a Long's two's complement bits, so ids past
     * Long.MAX_VALUE come back negative. `toULong()` recovers the exact upstream value.
     */
    fun parseUnsignedId(content: String): Long? =
        content.trim().takeIf { MARKER_ID.matches(it) }?.toULongOrNull()?.toLong()

    private fun <T : Any> readIds(dir: File, extension: String, parse: (String) -> T?): List<Pair<T, String>>? {
        val files = dir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(extension, ignoreCase = true) }
            ?: return null
        val markers = mutableListOf<Pair<T, String>>()
        for (file in files) {
            if (file.length() > MAX_MARKER_BYTES) continue
            val content = runCatching { file.readText() }.getOrElse {
                Logger.warn(TAG, "read: unreadable marker | file=${file.name}, error=${it.message}")
                return null
            }
            val id = parse(content) ?: continue
            markers += id to file.name.dropLast(extension.length)
        }
        return markers
    }
}

@Singleton
class SteamInstallReports @Inject constructor(
    private val storagePrefs: StoragePreferencesRepository
) {
    suspend fun launchersReporting(steamAppId: Long): List<String> = withContext(Dispatchers.IO) {
        val dirs = storagePrefs.preferences.first().gameNativeSyncDirs
        GameNativeSyncFolder.STEAM_INSTALL_MARKERS
            .filter { folder ->
                val dir = dirs[folder]?.let(::File) ?: return@filter false
                FrontendSyncMarkers.read(dir, folder)?.any { it.first.toLong() == steamAppId } == true
            }
            .map { it.launcherPackage }
            .distinct()
    }

    /**
     * The launchers whose live markers report a store game, read the same way as
     * [launchersReporting]. See [StoreInstallMatching.reports] for how a launcher other than the
     * row's [owner] is matched.
     */
    suspend fun storeReports(
        owner: StoreLauncher,
        ownerId: Long,
        title: String,
        store: StorePlatform
    ): List<StoreInstallReport> = withContext(Dispatchers.IO) {
        val dirs = storagePrefs.preferences.first().gameNativeSyncDirs
        val markers = StoreLauncher.entries.mapNotNull { launcher ->
            val dir = launcher.folderFor(store)?.let { dirs[it] }?.let(::File)?.takeIf { it.isDirectory }
                ?: return@mapNotNull null
            launcher.readMarkers(dir, store)?.let { launcher to it }
        }.toMap()
        StoreInstallMatching.reports(owner, ownerId, title, markers)
    }
}
