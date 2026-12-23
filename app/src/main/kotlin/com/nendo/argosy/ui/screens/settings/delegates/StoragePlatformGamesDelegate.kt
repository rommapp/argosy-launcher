package com.nendo.argosy.ui.screens.settings.delegates

import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.domain.usecase.download.FilePickerFlowUseCase
import com.nendo.argosy.domain.usecase.storage.GameStorageBreakdownUseCase
import com.nendo.argosy.domain.usecase.storage.GameStorageBucket
import com.nendo.argosy.ui.common.GameConfirm
import com.nendo.argosy.ui.screens.common.GameActionsDelegate
import com.nendo.argosy.ui.screens.settings.GameStorageCategoryDeleteConfirm
import com.nendo.argosy.ui.screens.settings.StorageLocationFilter
import com.nendo.argosy.ui.screens.settings.StoragePlatformFocusZone
import com.nendo.argosy.ui.screens.settings.StoragePlatformGamesState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

class StoragePlatformGamesDelegate @Inject constructor(
    private val breakdownUseCase: GameStorageBreakdownUseCase,
    private val gameActions: GameActionsDelegate,
    private val filePickerFlowUseCase: FilePickerFlowUseCase,
    private val gameRepository: GameRepository
) {
    private val _state = MutableStateFlow(StoragePlatformGamesState())
    val state: StateFlow<StoragePlatformGamesState> = _state.asStateFlow()

    fun open(platformId: Long, platformName: String, scope: CoroutineScope) {
        _state.update {
            StoragePlatformGamesState(
                selectedPlatformId = platformId,
                platformName = platformName,
                isLoading = true,
                sort = it.sort
            )
        }
        reload(scope)
    }

    fun openLocalOnly(scope: CoroutineScope) {
        _state.update { StoragePlatformGamesState(localOnly = true, isLoading = true, sort = it.sort) }
        reload(scope)
    }

    fun cycleSort() = _state.update {
        it.copy(sort = it.sort.next(), highlightedCategoryIndex = 0, focusZone = it.focusZone.leavingDetail())
    }

    fun setFocusZone(zone: StoragePlatformFocusZone) = _state.update {
        if (it.focusZone == zone) it else it.copy(focusZone = zone, highlightedCategoryIndex = 0)
    }

    private fun StoragePlatformFocusZone.leavingDetail(): StoragePlatformFocusZone =
        if (this == StoragePlatformFocusZone.DETAIL) StoragePlatformFocusZone.LIST else this

    fun reload(scope: CoroutineScope, onPlatformEmpty: (() -> Unit)? = null) {
        val current = _state.value
        if (!current.localOnly && current.selectedPlatformId < 0) return
        scope.launch {
            val games = if (current.localOnly) {
                breakdownUseCase.loadLocalOnly()
            } else {
                breakdownUseCase.loadPlatform(current.selectedPlatformId)
            }
            val covers = gameRepository.getArt(games.map { it.gameId }).mapValues { (_, art) -> art.coverPath }
            _state.update {
                it.copy(
                    isLoading = false,
                    games = games,
                    coverPaths = covers
                )
            }
            if (games.isEmpty()) onPlatformEmpty?.invoke()
        }
    }

    fun setHighlightedCategory(index: Int) = _state.update { it.copy(highlightedCategoryIndex = index) }

    fun setLocationFilter(filter: StorageLocationFilter) = _state.update {
        it.copy(
            locationFilter = filter,
            highlightedCategoryIndex = 0,
            focusZone = it.focusZone.leavingDetail()
        )
    }

    fun cycleLocationFilter(delta: Int) = _state.update {
        val entries = StorageLocationFilter.entries
        it.copy(
            locationFilter = entries[(it.locationFilter.ordinal + delta).mod(entries.size)],
            highlightedCategoryIndex = 0,
            focusZone = it.focusZone.leavingDetail()
        )
    }

    fun requestDeleteConfirm(gameId: Long) {
        val game = _state.value.games.find { it.gameId == gameId } ?: return
        val appName = game.nativeAppName
        if (game.canRemoveOriginal && appName != null) {
            _state.update {
                it.copy(
                    removeOriginalConfirm = GameConfirm.RemoveOriginal(
                        gameId = gameId,
                        title = game.title,
                        nativeAppName = appName,
                        offersDeleteGame = true
                    )
                )
            }
            return
        }
        showDeleteGameConfirm(gameId)
    }

    fun dismissDeleteConfirm() = _state.update { it.copy(deleteConfirm = null) }

    fun dismissRemoveOriginalConfirm() = _state.update { it.copy(removeOriginalConfirm = null) }

    fun switchToDeleteGame(gameId: Long) {
        _state.update { it.copy(removeOriginalConfirm = null) }
        showDeleteGameConfirm(gameId)
    }

    fun confirmRemoveOriginal(gameId: Long, scope: CoroutineScope, onPlatformEmpty: () -> Unit) {
        _state.update {
            it.copy(removeOriginalConfirm = null, focusZone = it.focusZone.leavingDetail(), highlightedCategoryIndex = 0)
        }
        scope.launch {
            gameActions.removal.removeOriginal(gameId)
            reload(scope, onPlatformEmpty)
        }
    }

    private fun showDeleteGameConfirm(gameId: Long) {
        val game = _state.value.games.find { it.gameId == gameId } ?: return
        _state.update {
            it.copy(
                deleteConfirm = GameConfirm.DeleteDownload(
                    gameId = gameId,
                    title = game.title,
                    hasSoundtrack = game.hasSoundtrack,
                    unsyncedSaves = game.unsyncedSaves,
                    nativeAppName = game.nativeAppName,
                    leavesLibrary = game.leavesLibraryOnDelete
                )
            )
        }
    }

    fun requestCategoryDeleteConfirm(gameId: Long, bucket: GameStorageBucket) {
        if (bucket == GameStorageBucket.BASE) return
        val game = _state.value.games.find { it.gameId == gameId } ?: return
        val row = game.buckets.firstOrNull { it.bucket == bucket } ?: return
        if (row.rommFileIds.isEmpty()) return
        _state.update {
            it.copy(
                categoryDeleteConfirm = GameStorageCategoryDeleteConfirm(
                    gameId = gameId,
                    bucket = bucket,
                    fileCount = row.fileCount,
                    totalBytes = row.totalBytes
                )
            )
        }
    }

    fun dismissCategoryDeleteConfirm() = _state.update { it.copy(categoryDeleteConfirm = null) }

    fun confirmDeleteGame(gameId: Long, withSoundtrack: Boolean, scope: CoroutineScope, onPlatformEmpty: () -> Unit) {
        _state.update {
            it.copy(deleteConfirm = null, focusZone = it.focusZone.leavingDetail(), highlightedCategoryIndex = 0)
        }
        scope.launch {
            gameActions.removal.deleteLocalFile(gameId, withSoundtrack)
            reload(scope, onPlatformEmpty)
        }
    }

    fun deleteCategory(gameId: Long, bucket: GameStorageBucket, scope: CoroutineScope, onPlatformEmpty: () -> Unit) {
        if (bucket == GameStorageBucket.BASE) return
        val current = _state.value
        val breakdown = current.games.find { it.gameId == gameId } ?: return
        val targetIds = breakdown.buckets.firstOrNull { it.bucket == bucket }?.rommFileIds?.toSet().orEmpty()
        _state.update { it.copy(categoryDeleteConfirm = null) }
        if (targetIds.isEmpty()) return
        scope.launch {
            val setup = filePickerFlowUseCase.buildManageRows(gameId)
            if (setup != null) {
                val keep = setup.preselectedFileIds - targetIds
                filePickerFlowUseCase.applyManagedSelection(gameId, setup.rows, keep)
            }
            reload(scope, onPlatformEmpty)
        }
    }
}
