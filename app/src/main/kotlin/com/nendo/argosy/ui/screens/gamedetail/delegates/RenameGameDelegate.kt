package com.nendo.argosy.ui.screens.gamedetail.delegates

import com.nendo.argosy.domain.usecase.game.RenameAndroidGameUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

class RenameGameDelegate @Inject constructor(private val renameAndroidGame: RenameAndroidGameUseCase) {
    private val _renaming = MutableStateFlow<RenamingGame?>(null)

    /**
     * The game whose name is being changed, or null while the dialog is closed.
     */
    val renaming: StateFlow<RenamingGame?> = _renaming.asStateFlow()

    fun open(gameId: Long, title: String) {
        _renaming.value = RenamingGame(gameId, title)
    }

    fun dismiss() {
        _renaming.value = null
    }

    fun submit(scope: CoroutineScope, name: String, onRenamed: (gameId: Long) -> Unit) {
        val gameId = _renaming.value?.gameId ?: return
        dismiss()
        scope.launch { if (renameAndroidGame(gameId, name)) onRenamed(gameId) }
    }
}

data class RenamingGame(val gameId: Long, val title: String)
