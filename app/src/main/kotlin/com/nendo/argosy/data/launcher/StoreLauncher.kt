package com.nendo.argosy.data.launcher

import android.content.Intent
import com.nendo.argosy.data.model.GameSource
import java.io.File

/**
 * A launcher whose Frontend Sync markers own store library rows. [source] marks the launcher whose
 * id a row stores in `steamAppId`; [launcherTag] is the `steamLauncher` value its rows carry.
 * GameNative's GOG markers hold GOG product ids; DroidDeck's markers hold its own unsigned 64-bit
 * ids, so the same game has a different id under each launcher.
 */
enum class StoreLauncher(
    val source: GameSource,
    val launcherTag: String,
    val markersHoldGogProductIds: Boolean
) {
    GAMENATIVE(GameSource.GAMENATIVE, "gamenative", true),
    DROIDDECK(GameSource.DROIDDECK, DroidDeckLauncher.packageName, false);

    val app: SteamLauncher
        get() = when (this) {
            GAMENATIVE -> GameNativeLauncher
            DROIDDECK -> DroidDeckLauncher
        }

    fun folderFor(store: StorePlatform): GameNativeSyncFolder? = when (this) {
        GAMENATIVE -> GameNativeStore.entries.find { it.platform == store }?.folder
        DROIDDECK -> GameNativeSyncFolder.DROIDDECK
    }

    /**
     * This launcher's [store] markers in [dir], or null when it exports no such store or a
     * marker cannot be read.
     */
    fun readMarkers(dir: File, store: StorePlatform): List<Pair<Long, String>>? = when (this) {
        GAMENATIVE -> folderFor(store)
            ?.let { FrontendSyncMarkers.read(dir, it) }
            ?.map { (id, name) -> id.toLong() to name }
        DROIDDECK -> FrontendSyncMarkers.readStore(dir, store)
    }

    fun launchIntent(storeId: Long, store: StorePlatform): Intent = when (this) {
        GAMENATIVE -> GameNativeLauncher.createSourcedLaunchIntent(storeId.toInt(), store.launchSource)
        DROIDDECK -> DroidDeckLauncher.createStoreLaunchIntent(storeId, store)
    }

    companion object {
        fun forSource(source: GameSource): StoreLauncher? = entries.find { it.source == source }
    }
}

data class StoreInstallReport(val launcher: StoreLauncher, val storeId: Long)

/**
 * Which launchers report one store game. A row stores its owner's id; another launcher reports
 * the same game when one of its markers carries the same [titleKey] as the owner's marker, or as
 * the row title when the owner's marker is not readable.
 */
object StoreInstallMatching {
    private val TRADEMARKS = Regex("[\\u2122\\u00AE\\u00A9]")
    private val NON_WORD = Regex("[^\\p{L}\\p{N}]+")

    /**
     * Case-folded title with trademark symbols dropped and every run of punctuation or
     * whitespace collapsed to one space. Blank for a title with no letters or digits, which
     * never matches anything.
     */
    fun titleKey(title: String): String =
        title.replace(TRADEMARKS, "").lowercase().replace(NON_WORD, " ").trim()

    /**
     * The owner reports the game when its markers list [ownerId] or were not read at all;
     * [markers] holds only the launchers whose markers were read. The owner comes first.
     */
    fun reports(
        owner: StoreLauncher,
        ownerId: Long,
        title: String,
        markers: Map<StoreLauncher, List<Pair<Long, String>>>
    ): List<StoreInstallReport> {
        val ownerMarkers = markers[owner]
        val ownerName = ownerMarkers?.firstOrNull { it.first == ownerId }?.second
        val key = titleKey(ownerName ?: title)
        return buildList {
            if (ownerMarkers == null || ownerName != null) add(StoreInstallReport(owner, ownerId))
            if (key.isEmpty()) return@buildList
            for ((launcher, list) in markers) {
                if (launcher == owner) continue
                list.firstOrNull { titleKey(it.second) == key }?.let { add(StoreInstallReport(launcher, it.first)) }
            }
        }
    }
}
