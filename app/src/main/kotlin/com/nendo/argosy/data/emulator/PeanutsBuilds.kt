package com.nendo.argosy.data.emulator

import android.os.Environment
import com.nendo.argosy.data.local.dao.EmulatorConfigDao
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.PlatformDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.platform.PlatformFolderResolver
import com.nendo.argosy.data.preferences.StoragePreferencesRepository
import com.nendo.argosy.data.storage.FileAccessLayer
import com.nendo.argosy.util.Logger
import com.nendo.argosy.util.SafeCoroutineScope
import com.nendo.argosy.util.keepsNativeBuilds
import com.nendo.argosy.util.keepsNativeBuildsByDefault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "NativeBuilds"

@Singleton
class PeanutsBuilds @Inject constructor(
    private val switchContentReader: SwitchContentReader,
    private val gameDao: GameDao,
    private val platformDao: PlatformDao,
    private val platformFolderResolver: PlatformFolderResolver,
    private val emulatorResolver: EmulatorResolver,
    private val emulatorDetector: EmulatorDetector,
    private val emulatorConfigDao: EmulatorConfigDao,
    private val storagePreferencesRepository: StoragePreferencesRepository,
    private val playSessionTracker: dagger.Lazy<PlaySessionTracker>,
    private val fileAccessLayer: FileAccessLayer
) {
    private val scope = SafeCoroutineScope(Dispatchers.IO, TAG)
    private val refreshLock = Mutex()
    private val started = AtomicBoolean(false)
    private val scanner = PeanutsBuildScanner { nup -> switchContentReader.read(nup)?.applicationId }

    private val builds = MutableStateFlow<Map<String, List<File>>?>(null)

    fun start() {
        if (!started.compareAndSet(false, true)) return
        scope.launch { refresh() }
        scope.launch { refreshWhenNativeSessionEnds() }
        scope.launch {
            emulatorConfigDao.observeEmulatorChoices().drop(1).collect { refreshChoices() }
        }
        scope.launch {
            emulatorDetector.installedEmulators
                .map { installed -> installedApps(installed.map { it.def.packageName }) }
                .distinctUntilChanged()
                .drop(1)
                .collect { refresh() }
        }
    }

    suspend fun refresh() = withContext(Dispatchers.IO) {
        refreshLock.withLock {
            val apps = installedApps(emulatorDetector.installedEmulators.value.map { it.def.packageName })
            builds.value = if (apps.isEmpty()) {
                emptyMap()
            } else {
                scanner.scan(scanRoots()).filterKeys { id -> NativeBuildApp.forTitleId(id) in apps }
            }
            publish(resolvePlayable())
        }
    }

    /**
     * The `.nup` files built for [game]'s application id on its platform's native app, from the
     * last scan. Empty for a game with no title id or no build.
     */
    suspend fun buildFilesFor(game: GameEntity): List<File> {
        val app = NativeBuildApp.forPlatform(game.platformSlug) ?: return emptyList()
        val applicationId = game.titleId?.let(app::applicationId) ?: return emptyList()
        val known = builds.value ?: run { refresh(); builds.value }
        return known.orEmpty()[applicationId].orEmpty().filter { it.isFile }
    }

    /**
     * The build to hand an app that launches by file path, for a game resolved to
     * [resolvedEmulatorId]; null unless that emulator is the platform's native app.
     */
    suspend fun launchBuildFor(game: GameEntity, resolvedEmulatorId: String?): File? {
        val app = NativeBuildApp.forPlatform(game.platformSlug) ?: return null
        if (resolvedEmulatorId != app.emulatorId) return null
        return buildFilesFor(game).firstOrNull()
    }

    /**
     * Whether Peanuts Native can start [game] from a finished build: a pack for its application id
     * in its app storage or the build folder, and the build's input still present, either a `.nup`
     * or a direct-load folder. Peanuts keeps a pack after its `.nup` is deleted, and a launch by
     * title id then lands on the deleted file. A pack in Peanuts' private storage reads as absent.
     */
    suspend fun isBuiltForLaunch(game: GameEntity): Boolean = withContext(Dispatchers.IO) {
        val applicationId = peanutsApplicationId(game.titleId) ?: return@withContext false
        val buildFolder = storagePreferencesRepository.preferences.first().peanutsBuildPath
        val hasPack = peanutsPackDirs(Environment.getExternalStorageDirectory().absolutePath, buildFolder, applicationId)
            .any(fileAccessLayer::isDirectory)
        hasPack && (
            buildFilesFor(game).isNotEmpty() ||
                peanutsDirectLoadFiles(game.localPath, buildFolder, applicationId).any(fileAccessLayer::exists)
            )
    }

    suspend fun keepsBuildsOnDelete(game: GameEntity): Boolean {
        if (keepsNativeBuildsByDefault(game.platformSlug)) return true
        if (!NativeBuildApp.isSwitchFamily(game.platformSlug)) return false
        val resolved = emulatorResolver.resolveEmulatorForGame(game.id, game.platformId, game.platformSlug)
        return keepsNativeBuilds(game.platformSlug, resolved?.id)
    }

    private suspend fun refreshChoices() = withContext(Dispatchers.IO) {
        refreshLock.withLock {
            if (builds.value != null) publish(resolvePlayable())
        }
    }

    private suspend fun refreshWhenNativeSessionEnds() {
        val packages = NativeBuildApp.entries.map { it.packageName }.toSet()
        var nativeRunning = false
        playSessionTracker.get().activeSession.collect { session ->
            val running = session?.emulatorPackage in packages
            if (nativeRunning && !running) refresh()
            nativeRunning = running
        }
    }

    private fun installedApps(packages: List<String>): Set<NativeBuildApp> =
        NativeBuildApp.entries.filter { it.packageName in packages }.toSet()

    private suspend fun switchFamilyPlatforms() = platformDao.getAllPlatforms()
        .filter { NativeBuildApp.isSwitchFamily(it.slug) }

    private suspend fun scanRoots(): List<File> {
        val buildFolder = storagePreferencesRepository.preferences.first().peanutsBuildPath
        val romRoots = if (platformFolderResolver.storageBase() == null) {
            emptyList()
        } else {
            switchFamilyPlatforms().flatMap { platformFolderResolver.romRootsForPlatform(it.id, it.slug) }
        }
        return PeanutsBuildScanner.roots(romRoots, buildFolder)
    }

    private suspend fun resolvePlayable(): Set<Long> {
        val built = builds.value?.keys.orEmpty()
        if (built.isEmpty()) return emptySet()
        return gameDao.getWithTitleIdOnPlatforms(switchFamilyPlatforms().map { it.id })
            .filter { isBuilt(built, it.platformSlug, it.titleId) }
            .filter { game ->
                val resolved = emulatorResolver.resolveEmulatorForGame(game.id, game.platformId, game.platformSlug)
                isPlayableInNativeApp(built, game.platformSlug, game.titleId, resolved?.id)
            }
            .map { it.id }
            .toSet()
    }

    private suspend fun publish(playable: Set<Long>) {
        val flagged = gameDao.getPlayableInPeanutsIds().toSet()
        val dropped = flagged - playable
        val added = playable - flagged
        if (dropped.isEmpty() && added.isEmpty()) return
        dropped.chunked(FLAG_CHUNK).forEach { gameDao.setPlayableInPeanuts(it, false) }
        added.chunked(FLAG_CHUNK).forEach { gameDao.setPlayableInPeanuts(it, true) }
        Logger.info(TAG, "playable in native apps: ${playable.size} games, ${added.size} added, ${dropped.size} dropped")
    }

    companion object {
        private const val FLAG_CHUNK = 500

        fun isBuilt(builtApplicationIds: Set<String>, platformSlug: String, titleId: String?): Boolean {
            val app = NativeBuildApp.forPlatform(platformSlug) ?: return false
            return titleId?.let(app::applicationId)?.let { it in builtApplicationIds } == true
        }

        /**
         * Whether a game counts as installed through its native app: its title is built for the
         * app that serves [platformSlug] and that app is the emulator it resolves to. A built game
         * resolved to any other emulator still needs its dump.
         */
        fun isPlayableInNativeApp(
            builtApplicationIds: Set<String>,
            platformSlug: String,
            titleId: String?,
            resolvedEmulatorId: String?
        ): Boolean {
            val app = NativeBuildApp.forPlatform(platformSlug) ?: return false
            return resolvedEmulatorId == app.emulatorId && isBuilt(builtApplicationIds, platformSlug, titleId)
        }
    }
}
