package com.nendo.argosy.data.metadata

import com.nendo.argosy.data.model.LocalMetadataState
import com.nendo.argosy.data.platform.PlatformFolderResolver
import com.nendo.argosy.data.repository.LocalBiosImporter
import com.nendo.argosy.data.scanner.RomScanner
import com.nendo.argosy.util.Logger
import com.nendo.argosy.util.SafeCoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Runs the local metadata chain over every [LocalMetadataState.PENDING] local game, one pass at
 * a time, in a scope that outlives any screen. Pending games left by a killed process are picked
 * up when the service is first created.
 */
@Singleton
class LocalMetadataService internal constructor(
    private val scope: CoroutineScope,
    private val scan: suspend (path: String, adoptRomMMatches: Boolean) -> Unit,
    private val romFolder: suspend () -> String?,
    private val audit: suspend (romFolder: String) -> MissingCheckResult,
    private val store: LocalMetadataStore,
    private val chain: LocalMetadataChain,
    private val settings: suspend () -> MetadataProviderSettings
) {
    @Inject constructor(
        romScanner: RomScanner,
        folderResolver: PlatformFolderResolver,
        fileAudit: LocalFileAudit,
        store: LocalMetadataStore,
        chain: LocalMetadataChain,
        settingsSource: MetadataProviderSettingsSource,
        localBiosImporter: LocalBiosImporter
    ) : this(
        SafeCoroutineScope(Dispatchers.IO, TAG),
        { path, adopt ->
            romScanner.scanDirectory(path, adopt)
            localBiosImporter.importFrom(File(path))
        },
        { folderResolver.storageBase()?.absolutePath },
        { folder -> fileAudit.check(folder) },
        store,
        chain,
        { settingsSource.read() }
    )

    private val _progress = MutableStateFlow(LocalMetadataProgress())
    val progress: StateFlow<LocalMetadataProgress> = _progress.asStateFlow()

    private val _lastRescan = MutableStateFlow<LocalRescanResult?>(null)
    val lastRescan: StateFlow<LocalRescanResult?> = _lastRescan.asStateFlow()

    private val passLock = Mutex()
    private val passRequested = AtomicBoolean(false)
    private val rescanning = AtomicBoolean(false)

    init {
        scope.launch { runChain() }
    }

    fun scanAndEnrich(romFolderPath: String) {
        scope.launch {
            passLock.withLock { scan(romFolderPath, true) }
            runChain()
        }
    }

    fun refresh() {
        scope.launch {
            store.requeue(LocalMetadataState.REFRESHABLE)
            runChain()
        }
    }

    /**
     * Flags local games whose file is gone, then scans the configured rom folder for files no game
     * points at and adds them as local games, leaving every game RomM owns untouched. Returns false
     * without starting when a rescan is already running.
     */
    fun rescan(mode: LocalRescanMode): Boolean {
        if (!rescanning.compareAndSet(false, true)) return false
        _progress.value = LocalMetadataProgress(running = true, rescan = true)
        scope.launch {
            try {
                passLock.withLock { runRescan(mode) }
            } finally {
                _progress.value = LocalMetadataProgress()
                rescanning.set(false)
            }
            runChain()
        }
        return true
    }

    private suspend fun runRescan(mode: LocalRescanMode) {
        val folder = romFolder()
        if (folder == null) {
            _lastRescan.value = LocalRescanResult.NoRomFolder
            return
        }
        val missing = audit(folder)
        scan(folder, false)
        val rematch = mode == LocalRescanMode.NEW_AND_MATCHED
        runPass(if (rematch) store.rematchIds() else store.pendingIds(), rematch = rematch, rescan = true)
        _lastRescan.value = LocalRescanResult.Completed(mode, missing)
    }

    private suspend fun runChain() {
        passRequested.set(true)
        while (passRequested.get()) {
            if (!passLock.tryLock()) return
            try {
                while (passRequested.getAndSet(false)) runPass(store.pendingIds(), rematch = false, rescan = false)
            } finally {
                _progress.value = LocalMetadataProgress(running = rescanning.get(), rescan = rescanning.get())
                passLock.unlock()
            }
        }
    }

    private suspend fun runPass(gameIds: List<Long>, rematch: Boolean, rescan: Boolean) {
        if (gameIds.isEmpty()) return
        val passSettings = settings()
        _progress.value = LocalMetadataProgress(running = true, evaluated = 0, total = gameIds.size, rescan = rescan)
        gameIds.forEach { gameId ->
            try {
                chain.enrich(gameId, passSettings, rematch)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.warn(TAG, "Metadata chain failed for game $gameId", e)
            }
            _progress.update { it.copy(evaluated = it.evaluated + 1) }
        }
    }

    private companion object {
        const val TAG = "LocalMetadataService"
    }
}
