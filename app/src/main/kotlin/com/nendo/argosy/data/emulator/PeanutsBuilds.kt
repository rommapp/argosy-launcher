package com.nendo.argosy.data.emulator

import com.nendo.argosy.data.local.dao.EmulatorConfigDao
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.PlatformDao
import com.nendo.argosy.data.platform.PlatformDefinitions
import com.nendo.argosy.data.platform.PlatformFolderResolver
import com.nendo.argosy.data.preferences.UserPreferencesRepository
import com.nendo.argosy.util.Logger
import com.nendo.argosy.util.SafeCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "PeanutsBuilds"

/**
 * The Switch games Peanuts can play without their dump: built into a `.nup` under the Switch rom
 * folders or the Peanuts build folder, and launched with Peanuts. Held in memory and rebuilt from
 * disk by [refresh]; [start] keeps it current across Peanuts sessions and emulator choices.
 */
@Singleton
class PeanutsBuilds @Inject constructor(
    private val titleIdExtractor: TitleIdExtractor,
    private val gameDao: GameDao,
    private val platformDao: PlatformDao,
    private val platformFolderResolver: PlatformFolderResolver,
    private val emulatorResolver: EmulatorResolver,
    private val emulatorDetector: EmulatorDetector,
    private val emulatorConfigDao: EmulatorConfigDao,
    private val preferencesRepository: UserPreferencesRepository,
    private val playSessionTracker: dagger.Lazy<PlaySessionTracker>
) {
    private val scope = SafeCoroutineScope(Dispatchers.IO, TAG)
    private val refreshLock = Mutex()
    private val started = AtomicBoolean(false)
    private val titleIdByNupStamp = ConcurrentHashMap<String, String>()
    private val scanner = PeanutsBuildScanner(::readTitleId)

    private val builtTitleIds = MutableStateFlow<Set<String>>(emptySet())

    private val _playableGameIds = MutableStateFlow<Set<Long>>(emptySet())
    val playableGameIds: StateFlow<Set<Long>> = _playableGameIds.asStateFlow()

    fun isPlayable(gameId: Long): Boolean = gameId in _playableGameIds.value

    fun start() {
        if (!started.compareAndSet(false, true)) return
        scope.launch { refresh() }
        scope.launch { refreshWhenPeanutsSessionEnds() }
        scope.launch {
            emulatorConfigDao.observeEmulatorChoices().drop(1).collect { refreshChoices() }
        }
        scope.launch {
            emulatorDetector.installedEmulators
                .map { installed -> installed.any { it.def.packageName == PeanutsNative.PACKAGE } }
                .distinctUntilChanged()
                .drop(1)
                .collect { refresh() }
        }
    }

    suspend fun refresh() = withContext(Dispatchers.IO) {
        refreshLock.withLock {
            builtTitleIds.value = if (peanutsInstalled()) scanner.scan(scanRoots()) else emptySet()
            publish(resolvePlayable())
        }
    }

    private suspend fun refreshChoices() = withContext(Dispatchers.IO) {
        refreshLock.withLock { publish(resolvePlayable()) }
    }

    private suspend fun refreshWhenPeanutsSessionEnds() {
        var peanutsRunning = false
        playSessionTracker.get().activeSession.collect { session ->
            val running = session?.emulatorPackage == PeanutsNative.PACKAGE
            if (peanutsRunning && !running) refresh()
            peanutsRunning = running
        }
    }

    private fun peanutsInstalled(): Boolean =
        emulatorDetector.installedEmulators.value.any { it.def.packageName == PeanutsNative.PACKAGE }

    private suspend fun switchPlatforms() = platformDao.getAllPlatforms()
        .filter { PlatformDefinitions.getCanonicalSlug(it.slug) == PeanutsNative.PLATFORM_SLUG }

    private suspend fun scanRoots(): List<File> {
        val buildFolder = preferencesRepository.userPreferences.first().peanutsBuildPath
        val romRoots = if (platformFolderResolver.storageBase() == null) {
            emptyList()
        } else {
            switchPlatforms().flatMap { platformFolderResolver.romRootsForPlatform(it.id, it.slug) }
        }
        return PeanutsBuildScanner.roots(romRoots, buildFolder)
    }

    private suspend fun resolvePlayable(): Set<Long> {
        val built = builtTitleIds.value
        if (built.isEmpty()) return emptySet()
        return gameDao.getWithTitleIdOnPlatforms(switchPlatforms().map { it.id })
            .filter { isBuilt(built, it.titleId) }
            .filter { game ->
                val resolved = emulatorResolver.resolveEmulatorForGame(game.id, game.platformId, game.platformSlug)
                isPlayableInPeanuts(built, game.titleId, resolved?.id)
            }
            .map { it.id }
            .toSet()
    }

    private suspend fun publish(playable: Set<Long>) {
        val previous = _playableGameIds.value
        if (playable == previous) return
        _playableGameIds.value = playable
        val changed = (playable - previous) + (previous - playable)
        changed.chunked(RESTAMP_CHUNK).forEach { gameDao.restamp(it) }
        Logger.info(TAG, "playable in Peanuts: ${playable.size} games, ${changed.size} changed")
    }

    private fun readTitleId(nup: File): String? {
        val stamp = "${nup.absolutePath}|${nup.lastModified()}|${nup.length()}"
        titleIdByNupStamp[stamp]?.let { return it.ifEmpty { null } }
        val read = runCatching {
            titleIdExtractor.extractTitleIdWithSource(nup, PeanutsNative.PLATFORM_SLUG)
                ?.takeIf { it.fromBinary }
                ?.titleId
        }.onFailure { Logger.warn(TAG, "could not read ${nup.name}", it) }.getOrNull()
        titleIdByNupStamp[stamp] = read.orEmpty()
        return read
    }

    companion object {
        private const val RESTAMP_CHUNK = 500

        fun isBuilt(builtTitleIds: Set<String>, titleId: String?): Boolean =
            titleId?.let(PeanutsBuildScanner::switchOneApplicationId)?.let { it in builtTitleIds } == true

        /**
         * Whether a game counts as installed through Peanuts: its title is built and Peanuts is the
         * emulator it resolves to. A built game resolved to any other emulator still needs its dump.
         */
        fun isPlayableInPeanuts(builtTitleIds: Set<String>, titleId: String?, resolvedEmulatorId: String?): Boolean =
            resolvedEmulatorId == PeanutsNative.EMULATOR_ID && isBuilt(builtTitleIds, titleId)
    }
}
