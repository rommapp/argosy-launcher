package com.nendo.argosy.ui.common.savechannel

import android.content.Context
import com.nendo.argosy.R
import com.nendo.argosy.data.emulator.EmulatorResolver
import com.nendo.argosy.data.emulator.StateSupportResolver
import com.nendo.argosy.data.emulator.packageForEmulator
import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.data.repository.StateCacheManager
import com.nendo.argosy.domain.model.UnifiedStateEntry
import com.nendo.argosy.domain.usecase.state.GetUnifiedStatesUseCase
import com.nendo.argosy.domain.usecase.state.RestoreStateResult
import com.nendo.argosy.domain.usecase.state.RestoreStateUseCase
import com.nendo.argosy.core.notification.NotificationManager
import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.core.notification.showError
import com.nendo.argosy.core.notification.showSuccess
import com.nendo.argosy.ui.common.toNotificationText
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

class SaveChannelStatesDelegate @Inject constructor(
    @ApplicationContext private val context: Context,
    private val holder: SaveChannelStateHolder,
    private val getUnifiedStatesUseCase: GetUnifiedStatesUseCase,
    private val restoreStateUseCase: RestoreStateUseCase,
    private val stateCacheManager: StateCacheManager,
    private val gameRepository: GameRepository,
    private val emulatorResolver: EmulatorResolver,
    private val stateSupportResolver: StateSupportResolver,
    private val notificationManager: NotificationManager,
) {
    private val _state get() = holder.state
    private val currentGameId get() = holder.currentGameId

    suspend fun supportsStatesFor(emulatorId: String?): Boolean {
        val game = gameRepository.getById(currentGameId)
        return stateSupportResolver.supportsStates(
            emulatorId = emulatorId,
            gameId = currentGameId,
            platformId = game?.platformId,
            platformSlug = game?.platformSlug
        )
    }

    suspend fun loadInitialStates(
        emulatorId: String?,
        channelName: String?,
        currentCoreId: String?,
        currentCoreVersion: String?
    ): List<UnifiedStateEntry> {
        if (!supportsStatesFor(emulatorId)) return emptyList()
        return getUnifiedStatesUseCase(
            gameId = currentGameId,
            emulatorId = emulatorId,
            channelName = channelName,
            currentCoreId = currentCoreId,
            currentCoreVersion = currentCoreVersion
        )
    }

    fun moveStateFocus(delta: Int) {
        _state.update { s ->
            val size = s.statesEntries.size
            if (size == 0) return@update s
            val maxIndex = (size - 1).coerceAtLeast(0)
            val newIndex = (s.focusIndex + delta).coerceIn(0, maxIndex)
            if (newIndex != s.focusIndex) {
            }
            s.copy(focusIndex = newIndex)
        }
    }

    fun setFocusIndex(index: Int) {
        _state.update { state ->
            val size = state.statesEntries.size
            if (size == 0) return@update state
            val maxIndex = (size - 1).coerceAtLeast(0)
            state.copy(focusIndex = index.coerceIn(0, maxIndex))
        }
    }

    fun confirmFocusedState(scope: CoroutineScope) {
        val state = _state.value
        val stateEntry = state.focusedStateEntry ?: return
        if (stateEntry.localCacheId == null) {
            if (stateEntry.serverStateId != null) {
                forceDownloadState(scope, stateEntry)
            }
            return
        }
        if (stateEntry.versionStatus == UnifiedStateEntry.VersionStatus.MISMATCH) {
            _state.update {
                it.copy(
                    showVersionMismatchDialog = true,
                    versionMismatchState = stateEntry
                )
            }
        } else {
            restoreState(scope, stateEntry, forceRestore = false)
        }
    }

    private fun forceDownloadState(scope: CoroutineScope, stateEntry: UnifiedStateEntry) {
        val serverStateId = stateEntry.serverStateId ?: return
        scope.launch {
            stateCacheManager.clearStateTombstone(serverStateId)
            refreshStates()
            val slotLabel = if (stateEntry.slotNumber == -1) {
                context.getString(R.string.ui_save_channel_notice_download_target_auto)
            } else {
                context.getString(
                    R.string.ui_save_channel_notice_download_target_slot,
                    stateEntry.slotNumber
                )
            }
            notificationManager.showSuccess(
                NotificationText.Res(R.string.ui_save_channel_notice_downloaded, listOf(slotLabel))
            )
        }
    }

    fun dismissVersionMismatch() {
        _state.update {
            it.copy(
                showVersionMismatchDialog = false,
                versionMismatchState = null
            )
        }
    }

    fun confirmVersionMismatch(scope: CoroutineScope) {
        val stateEntry = _state.value.versionMismatchState ?: return
        _state.update {
            it.copy(
                showVersionMismatchDialog = false,
                versionMismatchState = null
            )
        }
        restoreState(scope, stateEntry, forceRestore = true)
    }

    private fun restoreState(
        scope: CoroutineScope,
        stateEntry: UnifiedStateEntry,
        forceRestore: Boolean
    ) {
        val state = _state.value
        val cacheId = stateEntry.localCacheId ?: return

        scope.launch {
            val game = gameRepository.getById(currentGameId)
            val romPath = game?.localPath
            if (romPath == null) {
                notificationManager.showError(
                    NotificationText.Res(R.string.ui_save_channel_notice_no_local_path)
                )
                return@launch
            }
            val resolvedPackage = emulatorResolver.getEmulatorPackageForGame(currentGameId, game.platformId, game.platformSlug)
            val emulatorId = resolvedPackage?.let { emulatorResolver.resolveEmulatorId(it) }
                ?: state.emulatorId
                ?: return@launch
            val emulatorPackage = emulatorResolver.packageForEmulator(emulatorId, resolvedPackage)

            val result = restoreStateUseCase(
                cacheId = cacheId,
                emulatorId = emulatorId,
                platformId = game.platformSlug,
                romPath = romPath,
                currentCoreId = state.currentCoreId,
                currentCoreVersion = state.currentCoreVersion,
                forceRestore = forceRestore,
                emulatorPackage = emulatorPackage
            )

            when (result) {
                is RestoreStateResult.Success -> {
                    val slotLabel = if (stateEntry.slotNumber == -1) {
                        context.getString(R.string.ui_save_channel_notice_restore_target_auto)
                    } else {
                        context.getString(
                            R.string.ui_save_channel_notice_restore_target_slot,
                            stateEntry.slotNumber
                        )
                    }
                    notificationManager.showSuccess(
                        NotificationText.Res(R.string.ui_save_channel_notice_restored_state, listOf(slotLabel))
                    )
                    _state.update { it.copy(isVisible = false) }
                }
                is RestoreStateResult.VersionMismatch -> {
                    _state.update {
                        it.copy(
                            showVersionMismatchDialog = true,
                            versionMismatchState = stateEntry
                        )
                    }
                }
                is RestoreStateResult.Error -> {
                    notificationManager.showError(result.reason.toNotificationText())
                }
                is RestoreStateResult.NotFound -> {
                    notificationManager.showError(
                        NotificationText.Res(R.string.ui_save_channel_notice_state_not_cached)
                    )
                }
                is RestoreStateResult.NoConfig -> {
                    notificationManager.showError(
                        NotificationText.Res(R.string.ui_save_channel_notice_state_no_config)
                    )
                }
                is RestoreStateResult.OtherCoreFormat -> {
                    notificationManager.showError(
                        NotificationText.Res(R.string.ui_save_channel_notice_state_other_core)
                    )
                }
            }
        }
    }

    fun showStateDeleteConfirmation() {
        val state = _state.value
        if (state.selectedTab != SaveTab.STATES) return
        val entry = state.focusedStateEntry ?: return
        if (entry.localCacheId == null) return

        _state.update {
            it.copy(
                showStateDeleteConfirmation = true,
                stateDeleteTarget = entry
            )
        }
    }

    fun dismissStateDeleteConfirmation() {
        _state.update {
            it.copy(
                showStateDeleteConfirmation = false,
                stateDeleteTarget = null
            )
        }
    }

    fun confirmDeleteState(scope: CoroutineScope) {
        val state = _state.value
        val entry = state.stateDeleteTarget ?: return
        val cacheId = entry.localCacheId ?: return

        scope.launch {
            stateCacheManager.purgeState(currentGameId, cacheId, entry.serverStateId)
            refreshStates()
            _state.update {
                it.copy(
                    showStateDeleteConfirmation = false,
                    stateDeleteTarget = null,
                    focusIndex = it.focusIndex.coerceAtMost(
                        (it.statesEntries.size - 2).coerceAtLeast(0)
                    )
                )
            }
            val slotLabel = if (entry.slotNumber == -1) {
                context.getString(R.string.ui_save_channel_notice_delete_target_auto)
            } else {
                context.getString(
                    R.string.ui_save_channel_notice_delete_target_slot,
                    entry.slotNumber
                )
            }
            notificationManager.showSuccess(
                NotificationText.Res(R.string.ui_save_channel_notice_deleted_state, listOf(slotLabel))
            )
        }
    }

    fun showScreenshotPreview() {
        val state = _state.value
        if (state.selectedTab != SaveTab.STATES) return
        val entry = state.focusedStateEntry ?: return
        if (entry.screenshotPath == null) return

        _state.update {
            it.copy(
                showScreenshotPreview = true,
                screenshotPreviewEntry = entry
            )
        }
    }

    fun dismissScreenshotPreview() {
        _state.update {
            it.copy(
                showScreenshotPreview = false,
                screenshotPreviewEntry = null
            )
        }
    }

    fun showStateReplaceAutoConfirmation() {
        val state = _state.value
        if (state.selectedTab != SaveTab.STATES) return
        val entry = state.focusedStateEntry ?: return
        if (entry.localCacheId == null || entry.slotNumber < 0) return

        _state.update {
            it.copy(
                showStateReplaceAutoConfirmation = true,
                stateReplaceAutoTarget = entry
            )
        }
    }

    fun dismissStateReplaceAutoConfirmation() {
        _state.update {
            it.copy(
                showStateReplaceAutoConfirmation = false,
                stateReplaceAutoTarget = null
            )
        }
    }

    fun confirmReplaceAutoWithSlot(scope: CoroutineScope) {
        val state = _state.value
        val sourceEntry = state.stateReplaceAutoTarget ?: return
        val sourceCacheId = sourceEntry.localCacheId ?: return

        scope.launch {
            val copied = stateCacheManager.copyStateToSlot(sourceCacheId, -1)
            if (!copied) {
                notificationManager.showError(
                    NotificationText.Res(R.string.ui_save_channel_notice_replace_auto_failed)
                )
                _state.update {
                    it.copy(
                        showStateReplaceAutoConfirmation = false,
                        stateReplaceAutoTarget = null
                    )
                }
                return@launch
            }

            refreshStates()
            _state.update {
                it.copy(
                    showStateReplaceAutoConfirmation = false,
                    stateReplaceAutoTarget = null
                )
            }
            notificationManager.showSuccess(
                NotificationText.Res(
                    R.string.ui_save_channel_notice_replaced_auto,
                    listOf(sourceEntry.slotNumber)
                )
            )
        }
    }

    suspend fun refreshStates() {
        val state = _state.value
        val game = gameRepository.getById(currentGameId)
        val resolvedEmulatorId = game?.let {
            emulatorResolver.getEmulatorIdForGame(currentGameId, it.platformId, it.platformSlug)
        } ?: state.emulatorId
        val states = getUnifiedStatesUseCase(
            gameId = currentGameId,
            emulatorId = resolvedEmulatorId,
            channelName = state.activeChannel,
            currentCoreId = state.currentCoreId,
            currentCoreVersion = state.currentCoreVersion
        )
        _state.update { it.copy(statesEntries = states) }
    }
}
