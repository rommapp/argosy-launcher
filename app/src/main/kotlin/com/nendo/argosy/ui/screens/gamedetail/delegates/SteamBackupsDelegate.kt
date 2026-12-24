package com.nendo.argosy.ui.screens.gamedetail.delegates

import androidx.annotation.StringRes
import com.nendo.argosy.R
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.core.notification.NotificationManager
import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.core.notification.showError
import com.nendo.argosy.data.local.entity.SaveCacheEntity
import com.nendo.argosy.data.remote.romm.RomMSteamBinding
import com.nendo.argosy.data.remote.romm.SteamBindingGap
import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.data.repository.SaveCacheManager
import com.nendo.argosy.data.steam.SteamConnectionManager
import com.nendo.argosy.data.sync.SaveVersionKeys
import com.nendo.argosy.data.sync.steam.SteamBackupOutcome
import com.nendo.argosy.data.sync.steam.SteamBackupTrigger
import com.nendo.argosy.data.sync.steam.SteamSaveBackupService
import com.nendo.argosy.data.sync.steam.SteamSaveBackupUploader
import com.nendo.argosy.ui.input.SoundFeedbackManager
import com.nendo.argosy.util.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SteamBackupRowUi(
    val cacheId: Long,
    val cachedAtMillis: Long,
    val sizeBytes: Long
)

enum class SteamBackupResult(@StringRes val messageRes: Int) {
    BACKED_UP(R.string.gamedetail_steam_backups_result_backed_up),
    ALREADY_CURRENT(R.string.gamedetail_steam_backups_result_current),
    NO_CLOUD_FILES(R.string.gamedetail_steam_backups_result_no_cloud_files),
    IN_PROGRESS(R.string.gamedetail_steam_backups_result_in_progress),
    STEAM_NOT_CONNECTED(R.string.gamedetail_steam_backups_result_not_connected),
    ROMM_SIGNED_OUT(R.string.gamedetail_steam_backups_result_romm_signed_out),
    NOT_ON_SERVER(R.string.gamedetail_steam_backups_result_not_on_server),
    CLOUD_READ_FAILED(R.string.gamedetail_steam_backups_result_cloud_failed),
    CACHE_FAILED(R.string.gamedetail_steam_backups_result_cache_failed),
    UPLOAD_FAILED(R.string.gamedetail_steam_backups_result_upload_failed),
    FAILED(R.string.gamedetail_steam_backups_result_failed)
}

fun SteamBackupOutcome.toResult(): SteamBackupResult = when (this) {
    SteamBackupOutcome.BACKED_UP -> SteamBackupResult.BACKED_UP
    SteamBackupOutcome.UNCHANGED -> SteamBackupResult.ALREADY_CURRENT
    SteamBackupOutcome.NOTHING_TO_BACK_UP -> SteamBackupResult.NO_CLOUD_FILES
    SteamBackupOutcome.BUSY -> SteamBackupResult.IN_PROGRESS
    SteamBackupOutcome.NOT_BOUND -> SteamBackupResult.STEAM_NOT_CONNECTED
    SteamBackupOutcome.CLOUD_READ_FAILED -> SteamBackupResult.CLOUD_READ_FAILED
    SteamBackupOutcome.CACHE_FAILED -> SteamBackupResult.CACHE_FAILED
    SteamBackupOutcome.UPLOAD_FAILED -> SteamBackupResult.UPLOAD_FAILED
}

fun SteamBindingGap?.toResult(): SteamBackupResult = when (this) {
    SteamBindingGap.ROMM_SIGNED_OUT -> SteamBackupResult.ROMM_SIGNED_OUT
    SteamBindingGap.NO_SERVER_RECORD -> SteamBackupResult.NOT_ON_SERVER
    SteamBindingGap.STEAM_SIGNED_OUT, SteamBindingGap.NOT_A_STEAM_GAME, null -> SteamBackupResult.STEAM_NOT_CONNECTED
}

fun steamBackupRows(caches: List<SaveCacheEntity>): List<SteamBackupRowUi> =
    caches.asSequence()
        .filter { it.emulatorId == SteamSaveBackupUploader.STEAM_CLOUD_EMULATOR }
        .sortedWith(compareByDescending<SaveCacheEntity> { it.cachedAt }.thenByDescending { it.id })
        .map { SteamBackupRowUi(cacheId = it.id, cachedAtMillis = it.cachedAt.toEpochMilli(), sizeBytes = it.saveSize) }
        .toList()

/**
 * Focus index 0 is the back-up-now row; index `n` above it is `backups[n - 1]`.
 */
data class SteamBackupsState(
    val isAvailable: Boolean = false,
    val visible: Boolean = false,
    val isLoading: Boolean = false,
    val loadFailed: Boolean = false,
    val backups: List<SteamBackupRowUi> = emptyList(),
    val focusIndex: Int = 0,
    val isBackingUp: Boolean = false,
    val lastResult: SteamBackupResult? = null,
    val pendingDelete: SteamBackupRowUi? = null
) {
    val rowCount: Int get() = backups.size + BACKUP_ROW_OFFSET

    val focusedBackup: SteamBackupRowUi? get() = backups.getOrNull(focusIndex - BACKUP_ROW_OFFSET)

    companion object {
        const val BACK_UP_NOW_INDEX = 0
        const val BACKUP_ROW_OFFSET = 1
    }
}

class SteamBackupsDelegate @Inject constructor(
    private val gameRepository: GameRepository,
    private val binding: RomMSteamBinding,
    private val saveCacheManager: SaveCacheManager,
    private val backupService: SteamSaveBackupService,
    private val steamConnection: SteamConnectionManager,
    private val notificationManager: NotificationManager,
    private val soundManager: SoundFeedbackManager
) {
    private val _state = MutableStateFlow(SteamBackupsState())
    val state: StateFlow<SteamBackupsState> = _state.asStateFlow()

    private var scope: CoroutineScope? = null
    private var gameId: Long = NO_GAME
    private var availabilityJob: Job? = null
    private var rowsJob: Job? = null

    fun bind(scope: CoroutineScope, gameId: Long) {
        if (this.gameId == gameId && availabilityJob?.isActive == true) return
        this.scope = scope
        this.gameId = gameId
        availabilityJob?.cancel()
        rowsJob?.cancel()
        rowsJob = null
        _state.value = SteamBackupsState()
        availabilityJob = scope.launch {
            val game = gameRepository.getById(gameId) ?: return@launch
            binding.observeRecordFor(game)
                .map { it != null }
                .distinctUntilChanged()
                .collect { available -> applyAvailability(available) }
        }
    }

    private fun applyAvailability(available: Boolean) {
        if (!available) {
            rowsJob?.cancel()
            rowsJob = null
        }
        _state.update { current ->
            if (available) current.copy(isAvailable = true) else SteamBackupsState(isBackingUp = current.isBackingUp)
        }
    }

    fun open() {
        val currentScope = scope ?: return
        if (!_state.value.isAvailable) return
        val target = gameId
        _state.update {
            it.copy(
                visible = true,
                isLoading = true,
                loadFailed = false,
                backups = emptyList(),
                focusIndex = SteamBackupsState.BACK_UP_NOW_INDEX,
                lastResult = null,
                pendingDelete = null
            )
        }
        soundManager.play(SoundType.OPEN_MODAL)
        steamConnection.warm()
        rowsJob?.cancel()
        rowsJob = currentScope.launch {
            saveCacheManager.getCachesForGame(SaveVersionKeys.mainOf(target))
                .map { caches -> steamBackupRows(caches) }
                .catch { failure ->
                    Logger.warn(TAG, "backups for game $target could not be read: ${failure.message}")
                    _state.update { it.copy(isLoading = false, loadFailed = true) }
                }
                .collect { rows ->
                    _state.update {
                        it.copy(
                            isLoading = false,
                            loadFailed = false,
                            backups = rows,
                            focusIndex = it.focusIndex.coerceIn(0, rows.size)
                        )
                    }
                }
        }
    }

    fun dismiss() {
        if (_state.value.pendingDelete != null) {
            cancelDelete()
            return
        }
        if (!_state.value.visible) return
        close()
        soundManager.play(SoundType.CLOSE_MODAL)
    }

    fun reset() = close()

    private fun close() {
        rowsJob?.cancel()
        rowsJob = null
        _state.update {
            it.copy(
                visible = false,
                isLoading = false,
                loadFailed = false,
                backups = emptyList(),
                focusIndex = SteamBackupsState.BACK_UP_NOW_INDEX,
                pendingDelete = null
            )
        }
    }

    fun moveFocus(delta: Int) {
        _state.update { s ->
            if (s.pendingDelete != null) s else s.copy(focusIndex = (s.focusIndex + delta).mod(s.rowCount))
        }
    }

    fun confirmAt(index: Int) {
        if (!focusAt(index)) return
        confirmFocused()
    }

    fun confirmFocused(): Boolean {
        val s = _state.value
        return when {
            s.pendingDelete != null -> {
                confirmDelete()
                true
            }
            s.focusIndex == SteamBackupsState.BACK_UP_NOW_INDEX -> {
                backUpNow()
                true
            }
            else -> false
        }
    }

    fun requestDeleteAt(index: Int) {
        if (!focusAt(index)) return
        requestDeleteFocused()
    }

    fun requestDeleteFocused(): Boolean {
        val s = _state.value
        if (s.pendingDelete != null) return false
        val row = s.focusedBackup ?: return false
        _state.update { it.copy(pendingDelete = row) }
        return true
    }

    private fun focusAt(index: Int): Boolean {
        if (_state.value.pendingDelete != null) return false
        if (index !in 0 until _state.value.rowCount) return false
        _state.update { it.copy(focusIndex = index) }
        return true
    }

    fun cancelDelete() {
        _state.update { it.copy(pendingDelete = null) }
    }

    fun backUpNow() {
        val currentScope = scope ?: return
        if (_state.value.isBackingUp) return
        val target = gameId
        _state.update { it.copy(isBackingUp = true, lastResult = null) }
        currentScope.launch {
            val result = try {
                when (val outcome = backupService.backup(target, SteamBackupTrigger.MANUAL)) {
                    SteamBackupOutcome.NOT_BOUND ->
                        gameRepository.getById(target)?.let { binding.gapFor(it) }.toResult()
                    else -> outcome.toResult()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.warn(TAG, "manual backup for game $target threw: ${e.message}")
                SteamBackupResult.FAILED
            }
            if (gameId == target) {
                _state.update { it.copy(isBackingUp = false, lastResult = result) }
            }
        }
    }

    fun confirmDelete() {
        val currentScope = scope ?: return
        val row = _state.value.pendingDelete ?: return
        _state.update { it.copy(pendingDelete = null) }
        currentScope.launch {
            try {
                saveCacheManager.deleteCachedSave(row.cacheId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.warn(TAG, "backup ${row.cacheId} could not be deleted: ${e.message}")
                notificationManager.showError(NotificationText.Res(R.string.gamedetail_steam_backups_delete_failed))
            }
        }
    }

    private companion object {
        const val TAG = "SteamBackupsDelegate"
        const val NO_GAME = -1L
    }
}
