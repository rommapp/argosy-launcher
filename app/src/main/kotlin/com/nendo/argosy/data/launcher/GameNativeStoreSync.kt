package com.nendo.argosy.data.launcher

import android.content.Context
import com.nendo.argosy.data.cache.ImageCacheManager
import com.nendo.argosy.data.cache.recordArtSource
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.GameScreenshotDao
import com.nendo.argosy.data.local.dao.forGames
import com.nendo.argosy.data.local.dao.PlatformDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.model.ArtSlot
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.platform.LocalPlatformIds
import com.nendo.argosy.data.platform.PlatformDefinitions
import com.nendo.argosy.data.preferences.StoragePreferencesRepository
import com.nendo.argosy.data.preferences.UserPreferencesRepository
import com.nendo.argosy.data.repository.AppsRepository
import com.nendo.argosy.util.Logger
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * GameNative's storefronts whose markers create and delete library rows. Steam is deliberately
 * absent: its markers only flip install state on rows that already exist, so adding it here would
 * change how games launch.
 */
enum class GameNativeStore(
    val platform: StorePlatform,
    val folder: GameNativeSyncFolder
) {
    GOG(StorePlatform.GOG, GameNativeSyncFolder.GOG),
    EPIC(StorePlatform.EPIC, GameNativeSyncFolder.EPIC),
    AMAZON(StorePlatform.AMAZON, GameNativeSyncFolder.AMAZON);

    val slug: String get() = platform.slug

    companion object {
        fun forFolder(folder: GameNativeSyncFolder): GameNativeStore? = entries.find { it.folder == folder }
    }
}

/**
 * Per-folder outcome of one scan pass. Only folders the user configured get an entry, so an
 * absent key means "not set up" rather than "scanned and found nothing".
 */
sealed interface StoreScanResult {
    val markers: Int

    data class FolderMissing(val path: String) : StoreScanResult {
        override val markers: Int get() = 0
    }

    data class Library(
        override val markers: Int,
        val added: Int,
        val removed: Int
    ) : StoreScanResult

    data class InstallState(
        override val markers: Int,
        val matched: Int,
        val notInLibrary: Int
    ) : StoreScanResult
}

/**
 * Reads the Frontend Sync folders of GameNative and DroidDeck. Store markers own one library row
 * per game per store platform: a row stores the id of the launcher that owns it, and another
 * launcher's marker with the same title key joins that row instead of adding a second one (see
 * [StoreInstallMatching]). A launcher whose folder was not read this pass keeps its rows; when the
 * owner drops a game another launcher still reports, the row passes to that launcher, and it is
 * deleted only when no read launcher reports it. Steam markers only set install state for their
 * launcher on existing Steam rows, leaving hand-pinned rows and rows another launcher already
 * claimed untouched.
 */
@Singleton
class GameNativeStoreSync @Inject constructor(
    @ApplicationContext private val context: Context,
    private val appsRepository: AppsRepository,
    private val gameDao: GameDao,
    private val platformDao: PlatformDao,
    private val imageCacheManager: ImageCacheManager,
    private val storagePrefs: StoragePreferencesRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val syncPreferencesRepository: com.nendo.argosy.data.preferences.SyncPreferencesRepository,
    private val steamLibraryRepair: com.nendo.argosy.data.steam.SteamLibraryRepair,
    private val gameArtDao: com.nendo.argosy.data.local.dao.GameArtDao,
    private val gameScreenshotDao: GameScreenshotDao,
    private val storeMetadataSource: StoreMetadataSource,
    private val steamRecords: dagger.Lazy<com.nendo.argosy.data.remote.romm.RomMSteamRecords>
) {
    suspend fun scan(): ScanSummary = withContext(Dispatchers.IO) {
        storagePrefs.migrateLegacyGameNativeSyncDir()
        steamLibraryRepair.restoreSources()
        val dirs = storagePrefs.preferences.first().gameNativeSyncDirs
        val cacheScreenshots = preferencesRepository.userPreferences.first().sync.syncScreenshotsEnabled
        val ownerUserId = syncPreferencesRepository.getRommUserId()
        val results = linkedMapOf<GameNativeSyncFolder, StoreScanResult>()
        val droidDeckStores = linkedMapOf<StorePlatform, StoreScanResult>()
        val steamReports = linkedMapOf<GameNativeSyncFolder, List<Pair<Int, String>>>()
        val storeMarkers = StorePlatform.entries.associateWith { linkedMapOf<StoreLauncher, List<Pair<Long, String>>>() }
        val emptyFolders = StorePlatform.entries.associateWith { mutableSetOf<StoreLauncher>() }
        val unread = StorePlatform.entries.associateWith { mutableSetOf<StoreLauncher>() }

        for (folder in GameNativeSyncFolder.entries) {
            val path = dirs[folder] ?: continue
            val dir = File(path)
            val markers = if (dir.exists() && dir.isDirectory) FrontendSyncMarkers.read(dir, folder) else null
            if (markers == null) {
                Logger.warn(TAG, "scan: sync dir missing or unreadable | store=${folder.slug}, path=$path")
                results[folder] = StoreScanResult.FolderMissing(path)
                when (folder) {
                    GameNativeSyncFolder.DROIDDECK -> unread.values.forEach { it += StoreLauncher.DROIDDECK }
                    else -> GameNativeStore.forFolder(folder)?.let { unread.getValue(it.platform) += StoreLauncher.GAMENATIVE }
                }
                continue
            }
            val store = GameNativeStore.forFolder(folder)
            if (store == null) {
                steamReports[folder] = markers
            } else {
                storeMarkers.getValue(store.platform)[StoreLauncher.GAMENATIVE] =
                    markers.map { (id, name) -> id.toLong() to name }
                if (markers.isEmpty()) emptyFolders.getValue(store.platform) += StoreLauncher.GAMENATIVE
            }
            if (folder == GameNativeSyncFolder.DROIDDECK) {
                val reads = StorePlatform.entries.associateWith { StoreLauncher.DROIDDECK.readMarkers(dir, it) }
                reads.forEach { (store, read) ->
                    if (read == null) {
                        Logger.warn(TAG, "scan: droiddeck ${store.slug} markers unreadable | path=$path")
                        droidDeckStores[store] = StoreScanResult.FolderMissing(path)
                        unread.getValue(store) += StoreLauncher.DROIDDECK
                    } else {
                        storeMarkers.getValue(store)[StoreLauncher.DROIDDECK] = read
                    }
                }
                if (markers.isEmpty() && reads.values.all { it.isNullOrEmpty() }) {
                    emptyFolders.values.forEach { it += StoreLauncher.DROIDDECK }
                }
            }
        }
        for (store in StorePlatform.entries) {
            val known = storeMarkers.getValue(store)
            if (known.isEmpty()) continue
            val libraries = reconcileStore(
                store = store,
                known = known,
                emptyFolders = emptyFolders.getValue(store),
                unread = unread.getValue(store),
                cacheScreenshots = cacheScreenshots,
                ownerUserId = ownerUserId
            )
            libraries[StoreLauncher.GAMENATIVE]?.let { library ->
                StoreLauncher.GAMENATIVE.folderFor(store)?.let { results[it] = library }
            }
            libraries[StoreLauncher.DROIDDECK]
                ?.takeIf { it.markers > 0 || it.added > 0 || it.removed > 0 }
                ?.let { droidDeckStores[store] = it }
        }
        results.putAll(reconcileSteamInstallState(steamReports, ownerUserId))
        results.forEach { (folder, result) -> Logger.info(TAG, "scan: ${folder.slug} | $result") }
        droidDeckStores.forEach { (store, result) -> Logger.info(TAG, "scan: droiddeck ${store.slug} | $result") }
        ScanSummary(results, droidDeckStores)
    }

    suspend fun refreshSteamInstallations() = withContext(Dispatchers.IO) {
        val dirs = storagePrefs.preferences.first().gameNativeSyncDirs
        val reports = GameNativeSyncFolder.STEAM_INSTALL_MARKERS.mapNotNull { folder ->
            val dir = dirs[folder]?.let(::File)?.takeIf { it.isDirectory } ?: return@mapNotNull null
            FrontendSyncMarkers.read(dir, folder)?.let { folder to it }
        }.toMap()
        reconcileSteamInstallState(reports, syncPreferencesRepository.getRommUserId())
        Unit
    }

    private suspend fun reconcileSteamInstallState(
        reports: Map<GameNativeSyncFolder, List<Pair<Int, String>>>,
        ownerUserId: Long?
    ): Map<GameNativeSyncFolder, StoreScanResult.InstallState> {
        val steamGames = gameDao.getBySourcesForOwner(
            sources = listOf(GameSource.STEAM),
            platformId = LocalPlatformIds.STEAM,
            ownerUserId = ownerUserId
        )
        val byAppId = steamGames.mapNotNull { game -> game.steamAppId?.let { it to game } }.toMap()
        val markerIds = reports.mapValues { (_, markers) -> markers.map { it.first.toLong() }.toSet() }
        val results = reports.mapValues { (folder, markers) ->
            val ids = markerIds.getValue(folder)
            StoreScanResult.InstallState(markers.size, ids.count { it in byAppId }, ids.count { it !in byAppId })
        }
        val installed = SteamLaunchers.all.filter { runCatching { it.isInstalled(context) }.getOrDefault(false) }
            .map { it.packageName }.toSet()
        val missingPackages = steamGames.mapNotNull { it.steamLauncher }
            .filter { it != GameEntity.LAUNCHER_UNSPECIFIED && it !in installed }.distinct()
            .filter(appsRepository::isPackageMissing).toSet()
        gameLoop@ for (initial in steamGames) {
            var game = initial
            for (attempt in 0..1) {
                if (syncPreferencesRepository.getRommUserId() != ownerUserId) return results
                val stored = game.steamLauncher?.takeIf { it != GameEntity.LAUNCHER_UNSPECIFIED }
                if (stored != null && appsRepository.isPackageUpdating(stored)) continue@gameLoop
                val missing = stored in missingPackages
                if (missing && game.launcherSetManually) {
                    if (gameDao.compareAndSetSteamLauncher(game.id, stored, true, stored, false, ownerUserId) == 0) {
                        game = gameDao.getById(game.id) ?: continue@gameLoop
                        continue
                    }
                    game = game.copy(launcherSetManually = false)
                }
                if (game.launcherSetManually) continue@gameLoop
                val appId = game.steamAppId ?: continue@gameLoop
                val reporting = markerIds.filter { (folder, ids) -> folder.launcherPackage in installed && appId in ids }
                    .keys.map { it.launcherPackage }
                val ownInventory = markerIds.entries.firstOrNull { it.key.launcherPackage == stored }?.value
                val replacement = when {
                    missing -> reporting.singleOrNull() ?: game.steamLauncher
                    stored == null -> reporting.firstOrNull() ?: game.steamLauncher
                    ownInventory != null && appId !in ownInventory -> reporting.firstOrNull()
                    else -> game.steamLauncher
                }
                if (replacement == game.steamLauncher) continue@gameLoop
                if (gameDao.compareAndSetSteamLauncher(game.id, game.steamLauncher, false, replacement, false, ownerUserId) != 0) {
                    continue@gameLoop
                }
                game = gameDao.getById(game.id) ?: continue@gameLoop
            }
        }
        val installedAppIds = markerIds.filterKeys { it.launcherPackage in installed }.values.flatten().toSet()
        steamRecords.get().request(
            steamGames.filter { game -> game.steamAppId?.let { it in installedAppIds } == true }
        )
        return results
    }

    private suspend fun reconcileStore(
        store: StorePlatform,
        known: Map<StoreLauncher, List<Pair<Long, String>>>,
        emptyFolders: Set<StoreLauncher>,
        unread: Set<StoreLauncher>,
        cacheScreenshots: Boolean,
        ownerUserId: Long?
    ): Map<StoreLauncher, StoreScanResult.Library> {
        val existing = StoreLauncher.entries
            .flatMap { gameDao.getBySource(it.source) }
            .filter { it.platformId == store.platformId }
        val claimed = StoreLauncher.entries.associateWith { mutableSetOf<Long>() }
        val added = StoreLauncher.entries.associateWith { 0 }.toMutableMap()
        val removed = StoreLauncher.entries.associateWith { 0 }.toMutableMap()

        for (row in existing) {
            val owner = StoreLauncher.forSource(row.source) ?: continue
            val id = row.steamAppId ?: continue
            if (known[owner]?.any { it.first == id } == true) claimed.getValue(owner) += id
        }

        val kept = mutableListOf<GameEntity>()
        for (row in existing) {
            val owner = StoreLauncher.forSource(row.source) ?: continue
            val id = row.steamAppId ?: continue
            val available = known.mapValues { (launcher, markers) ->
                if (launcher == owner) markers else markers.filter { it.first !in claimed.getValue(launcher) }
            }
            val reports = StoreInstallMatching.reports(owner, id, row.title, available)
            reports.filter { it.launcher != owner }.forEach { claimed.getValue(it.launcher) += it.storeId }
            val heir = reports.firstOrNull()
            when {
                heir?.launcher == owner -> kept += row
                owner in emptyFolders -> {
                    Logger.warn(TAG, "reconcile: ${owner.name} ${store.slug} folder lists no markers; keeping ${row.title}")
                    kept += row
                }
                heir != null -> {
                    val moved = row.copy(
                        source = heir.launcher.source,
                        steamAppId = heir.storeId,
                        steamLauncher = heir.launcher.launcherTag
                    )
                    gameDao.update(moved)
                    kept += moved
                    Logger.debug(TAG, "reconcile: ${owner.name} dropped ${row.title}; ${heir.launcher.name} still reports it")
                }
                unread.any { it != owner } -> {
                    Logger.warn(TAG, "reconcile: ${owner.name} dropped ${row.title}; keeping it until ${unread.joinToString { it.name }} can be read")
                    kept += row
                }
                else -> {
                    Logger.debug(TAG, "reconcile: removing uninstalled | owner=${owner.name}, store=${store.slug}, title=${row.title}")
                    gameDao.delete(row.id)
                    removed[owner] = removed.getValue(owner) + 1
                }
            }
        }

        val createdKeys = mutableListOf<Pair<StoreLauncher, String>>()
        for ((launcher, markers) in known) {
            for ((id, name) in markers) {
                if (id in claimed.getValue(launcher)) continue
                val key = StoreInstallMatching.titleKey(name)
                if (key.isNotEmpty() && createdKeys.any { it.first != launcher && it.second == key }) continue
                ensurePlatformExists(store)
                val meta = storeMetadataSource.fetch(store, gogProductId(launcher, store, id), name)
                val game = GameEntity(
                    platformId = store.platformId,
                    platformSlug = store.slug,
                    title = meta.title,
                    sortTitle = createSortTitle(meta.title),
                    localPath = null,
                    rommId = null,
                    igdbId = null,
                    steamAppId = id,
                    steamLauncher = launcher.launcherTag,
                    source = launcher.source,
                    developer = meta.developer,
                    releaseYear = meta.releaseYear,
                    genre = meta.genre,
                    description = meta.description,
                    addedAt = Instant.now()
                )
                val insertedId = gameDao.insert(game)
                writeArtSource(insertedId, ArtSlot.COVER, meta.coverUrl, meta.title)
                writeArtSource(insertedId, ArtSlot.BACKGROUND, meta.backgroundUrl, meta.title)
                recordScreenshots(insertedId, meta.screenshotUrls, cacheScreenshots)
                Logger.debug(TAG, "reconcile: added | owner=${launcher.name}, store=${store.slug}, title=${meta.title}, id=${id.toULong()}")
                createdKeys += launcher to key
                added[launcher] = added.getValue(launcher) + 1
            }
        }

        backfillDetails(store, kept, cacheScreenshots)

        if (platformDao.getById(store.platformId) != null) {
            platformDao.updateGameCount(
                store.platformId,
                gameDao.countByPlatform(store.platformId, ownerUserId)
            )
        }
        return known.mapValues { (launcher, markers) ->
            StoreScanResult.Library(markers = markers.size, added = added.getValue(launcher), removed = removed.getValue(launcher))
        }
    }

    private suspend fun backfillDetails(store: StorePlatform, rows: List<GameEntity>, cacheScreenshots: Boolean) {
        val detailless = rows.filter { it.description == null }
        val withScreenshots = gameScreenshotDao.forGames(detailless.map { it.id }).keys
        detailless
            .filter { it.id !in withScreenshots }
            .forEach { game ->
                val id = game.steamAppId ?: return@forEach
                val owner = StoreLauncher.forSource(game.source) ?: return@forEach
                val meta = storeMetadataSource.fetch(store, gogProductId(owner, store, id), game.title)
                if (meta.description == null && meta.screenshotUrls.isEmpty()) return@forEach
                gameDao.update(
                    game.copy(
                        description = meta.description ?: game.description,
                        genre = meta.genre ?: game.genre
                    )
                )
                recordScreenshots(game.id, meta.screenshotUrls, cacheScreenshots)
                Logger.debug(TAG, "reconcile: backfilled details | owner=${owner.name}, store=${store.slug}, title=${game.title}")
            }
    }

    private fun gogProductId(owner: StoreLauncher, store: StorePlatform, id: Long): Long? =
        id.takeIf { owner.markersHoldGogProductIds && store == StorePlatform.GOG }

    private suspend fun writeArtSource(gameId: Long, slot: ArtSlot, url: String?, title: String) {
        url ?: return
        recordArtSource(gameArtDao, imageCacheManager, gameId, slot, listOf(url), title)
    }

    private suspend fun recordScreenshots(gameId: Long, urls: List<String>, cache: Boolean) {
        val rows = gameScreenshotDao.replaceSources(gameId, urls)
        if (cache && rows.isNotEmpty()) imageCacheManager.queueScreenshotCacheByGameId(gameId)
    }

    private suspend fun ensurePlatformExists(store: StorePlatform) {
        if (platformDao.getById(store.platformId) != null) return
        val platform = PlatformDefinitions.getBySlug(store.slug)?.let(PlatformDefinitions::toLocalPlatformEntity)
        if (platform == null) {
            Logger.warn(TAG, "ensurePlatformExists: no local platform definition for ${store.slug}")
            return
        }
        Logger.debug(TAG, "ensurePlatformExists: creating ${platform.name} platform")
        platformDao.insert(platform)
    }

    private fun createSortTitle(title: String): String {
        val lower = title.lowercase()
        return when {
            lower.startsWith("the ") -> title.drop(4)
            lower.startsWith("a ") -> title.drop(2)
            lower.startsWith("an ") -> title.drop(3)
            else -> title
        }.lowercase()
    }

    /**
     * [results] holds one entry per configured folder. [droidDeckStores] holds DroidDeck's store
     * libraries read from its one folder, for stores that listed markers, changed rows or could not
     * be read this pass.
     */
    data class ScanSummary(
        val results: Map<GameNativeSyncFolder, StoreScanResult>,
        val droidDeckStores: Map<StorePlatform, StoreScanResult> = emptyMap()
    ) {
        val configured: Boolean get() = results.isNotEmpty()
    }

    private companion object {
        private const val TAG = "GameNativeStoreSync"
    }
}
