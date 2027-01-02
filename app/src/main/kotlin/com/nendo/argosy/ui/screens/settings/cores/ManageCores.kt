package com.nendo.argosy.ui.screens.settings.cores

import com.nendo.argosy.R
import com.nendo.argosy.core.notification.NotificationManager
import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.core.notification.showError
import com.nendo.argosy.data.emulator.BuiltinCoreCatalog
import com.nendo.argosy.data.emulator.BuiltinCoreChoice
import com.nendo.argosy.data.emulator.PlatformCores
import com.nendo.argosy.data.local.entity.CoreVersionHistoryEntity
import com.nendo.argosy.libretro.CoreDownloadQueue
import com.nendo.argosy.libretro.CoreUpdateCheck
import com.nendo.argosy.libretro.LibretroCoreManager
import com.nendo.argosy.util.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import javax.inject.Inject

/**
 * The Manage Cores pages: which core each platform uses, and what is downloaded.
 */
class ManageCores @Inject constructor(
    private val catalog: BuiltinCoreCatalog,
    private val queue: CoreDownloadQueue,
    private val choice: BuiltinCoreChoice,
    private val updateCheck: CoreUpdateCheck,
    private val coreManager: LibretroCoreManager,
    private val notifications: NotificationManager
) {
    private val _state = MutableStateFlow(ManageCoresState())
    val state: StateFlow<ManageCoresState> = _state.asStateFlow()

    private val loading = Mutex()
    private lateinit var scope: CoroutineScope
    private var onCoresChanged: suspend () -> Unit = {}

    fun start(scope: CoroutineScope, onCoresChanged: suspend () -> Unit) {
        this.scope = scope
        this.onCoresChanged = onCoresChanged
        scope.launch { queue.state.collect { now -> _state.update { it.copy(queue = now) } } }
        scope.launch {
            queue.state.map { it.finished }.distinctUntilChanged().drop(1).collect { reload(hasChanged = true) }
        }
    }

    fun open() {
        _state.update { it.copy(popups = emptyList(), deletingId = null) }
        scope.launch { reload(hasChanged = false) }
    }

    private suspend fun reload(hasChanged: Boolean) = loading.withLock {
        try {
            val cores = catalog.load()
            _state.update { it.copy(cores = cores, isLoaded = true) }
            if (hasChanged) onCoresChanged()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.error(TAG, "Couldn't read the cores", e)
            _state.update { it.copy(isLoaded = true) }
            notifications.showError(NotificationText.Res(R.string.settings_cores_load_failed))
        }
    }

    fun updateAllOrCheck() {
        val now = _state.value
        when {
            now.queue.updateAll != null || now.check.isRunning || now.cores.downloaded.isEmpty() -> Unit
            now.updatesToGet.isNotEmpty() -> queue.updateAll(now.updatesToGet.map { it.info.coreId })
            now.cores.updates.isEmpty() -> check()
        }
    }

    private fun check() {
        val before = _state.getAndUpdate { it.copy(check = it.check.copy(isRunning = true, hasFailed = false)) }
        if (before.check.isRunning) return
        scope.launch {
            val result = runCatching { updateCheck.checkAll() }.getOrNull()
            val hasFailed = result == null || result.unanswered == result.checked
            reload(hasChanged = true)
            _state.update {
                it.copy(
                    check = CoreCheckState(
                        hasFailed = hasFailed,
                        finishedAt = if (hasFailed) it.check.finishedAt else Instant.now()
                    )
                )
            }
        }
    }

    fun openPlatform(row: PlatformCores) {
        val queue = _state.value.queue
        val focused = queue.pickFor(row.platform.slug)?.coreId ?: queue.failedPicks[row.platform.slug] ?: row.inUseId
        push(OpenCorePopup(CorePopup.Platform(row.platform.slug), focused))
    }

    fun openCore(coreId: String) {
        if (_state.value.queue.jobOf(coreId) == null) push(OpenCorePopup(CorePopup.Core(coreId)))
    }

    private fun push(popup: OpenCorePopup) = _state.update { it.copy(popups = it.popups + popup) }

    fun closePopup() = _state.update { it.copy(popups = it.popups.dropLast(1)) }

    fun closeAllPopups() = _state.update { it.copy(popups = emptyList()) }

    fun movePopupFocus(delta: Int): Boolean {
        val open = _state.value.popups.lastOrNull() ?: return false
        val keys = _state.value.keysOf(open.popup)
        val next = keys.getOrNull(keys.indexOf(_state.value.focusedKeyOf(open)) + delta) ?: return false
        focusPopupRow(next)
        return true
    }

    fun focusPopupRow(key: String) = _state.update { state ->
        val open = state.popups.lastOrNull() ?: return@update state
        state.copy(popups = state.popups.dropLast(1) + open.copy(focusedKey = key))
    }

    /**
     * Uses [coreId] for the platform right away when it is downloaded, or once its download ends.
     */
    fun pick(slug: String, coreId: String) {
        val row = _state.value.platform(slug) ?: return
        when (_state.value.offerOf(row, coreId)) {
            CoreOffer.IN_USE -> {
                queue.dropPick(slug)
                closePopup()
            }
            CoreOffer.USE -> {
                queue.dropPick(slug)
                closePopup()
                change { choice.use(row.platform, coreId) }
            }
            CoreOffer.DOWNLOAD, CoreOffer.DOWNLOAD_AGAIN, CoreOffer.TRY_AGAIN, CoreOffer.BUSY ->
                queue.downloadFor(row.platform, coreId)
        }
    }

    fun resetToDefault(row: PlatformCores): Boolean {
        if (!_state.value.canReset(row)) return false
        change { choice.reset(row.platform) }
        return true
    }

    fun download(coreId: String) {
        closeAllPopups()
        queue.download(coreId)
    }

    fun openOlderVersions(coreId: String) = push(OpenCorePopup(CorePopup.OlderVersions(coreId)))

    fun goBackTo(coreId: String, build: CoreVersionHistoryEntity) {
        closePopup()
        change {
            if (!coreManager.rollbackToHistory(coreId, build)) {
                notifications.showError(NotificationText.Res(R.string.settings_cores_go_back_failed))
            }
            queue.forgetFailures(coreId)
        }
    }

    fun askToDelete(coreId: String) = _state.update { it.copy(deletingId = coreId) }

    fun keep() = _state.update { it.copy(deletingId = null) }

    fun delete() {
        val now = _state.value
        val coreId = now.deletingId ?: return
        _state.update { it.copy(deletingId = null, popups = emptyList()) }
        if (now.queue.jobOf(coreId) != null) return
        change {
            coreManager.deleteCore(coreId)
            choice.forget(coreId, now.cores.platforms.map { it.platform })
            queue.forgetFailures(coreId)
        }
    }

    private fun change(action: suspend () -> Unit) {
        scope.launch {
            action()
            reload(hasChanged = true)
        }
    }

    private companion object {
        const val TAG = "ManageCores"
    }
}
