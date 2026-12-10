package com.nendo.argosy.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.ui.primitives.ArgosyConfirmModalHost
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface GameConfirm {
    val gameId: Long
    val title: String

    /**
     * @property nativeAppName the native app the game is built for: it keeps playing there after a
     * download is deleted, and its build goes too when [leavesLibrary].
     */
    data class DeleteDownload(
        override val gameId: Long,
        override val title: String,
        val hasSoundtrack: Boolean,
        val unsyncedSaves: Int,
        val nativeAppName: String? = null,
        val leavesLibrary: Boolean = false
    ) : GameConfirm

    data class Hide(
        override val gameId: Long,
        override val title: String
    ) : GameConfirm

    /**
     * @property offersDeleteGame the dialog also offers deleting the whole game, for surfaces where
     * the same control asks for both.
     */
    data class RemoveOriginal(
        override val gameId: Long,
        override val title: String,
        val nativeAppName: String,
        val offersDeleteGame: Boolean = false
    ) : GameConfirm
}

/**
 * Holds one screen's pending game confirmation. The action passed to a request runs only once the
 * player confirms, and receives whether the soundtrack goes too.
 */
class GameConfirmController(
    private val buildDelete: suspend (Long) -> GameConfirm.DeleteDownload?,
    private val buildHide: suspend (Long) -> GameConfirm.Hide?,
    private val scope: CoroutineScope,
    private val buildRemoveOriginal: suspend (Long) -> GameConfirm.RemoveOriginal? = { null }
) {
    private val _pending = MutableStateFlow<GameConfirm?>(null)
    val pending: StateFlow<GameConfirm?> = _pending.asStateFlow()
    private var onConfirmed: ((Boolean) -> Unit)? = null

    fun requestDelete(gameId: Long, onConfirmed: (withSoundtrack: Boolean) -> Unit) {
        scope.launch { show(buildDelete(gameId) ?: return@launch, onConfirmed) }
    }

    fun requestHide(gameId: Long, onConfirmed: () -> Unit) {
        scope.launch { show(buildHide(gameId) ?: return@launch) { onConfirmed() } }
    }

    fun requestRemoveOriginal(gameId: Long, onConfirmed: () -> Unit) {
        scope.launch { show(buildRemoveOriginal(gameId) ?: return@launch) { onConfirmed() } }
    }

    fun confirm(withSoundtrack: Boolean) {
        val action = onConfirmed ?: return
        dismiss()
        action(withSoundtrack)
    }

    fun dismiss() {
        onConfirmed = null
        _pending.value = null
    }

    private fun show(confirm: GameConfirm, action: (Boolean) -> Unit) {
        onConfirmed = action
        _pending.value = confirm
    }
}

@Composable
fun GameConfirmHost(controller: GameConfirmController) {
    val pending by controller.pending.collectAsState()
    GameConfirmModal(
        confirm = pending,
        onConfirm = controller::confirm,
        onDismiss = controller::dismiss
    )
}

@Composable
fun GameConfirmModal(
    confirm: GameConfirm?,
    onConfirm: (withSoundtrack: Boolean) -> Unit,
    onDismiss: () -> Unit,
    onDeleteGame: () -> Unit = {}
) {
    when (confirm) {
        null -> Unit
        is GameConfirm.Hide -> ArgosyConfirmModalHost(
            visible = true,
            title = stringResource(R.string.common_game_confirm_hide_title, confirm.title),
            message = stringResource(R.string.common_game_confirm_hide_message),
            confirmLabel = stringResource(R.string.common_game_confirm_hide_confirm),
            destructive = true,
            onConfirm = { onConfirm(false) },
            onDismiss = onDismiss
        )
        is GameConfirm.RemoveOriginal -> ArgosyConfirmModalHost(
            visible = true,
            title = stringResource(R.string.common_game_confirm_remove_original_title, confirm.title),
            message = stringResource(R.string.common_game_confirm_remove_original_message, confirm.nativeAppName),
            neutralLabel = if (confirm.offersDeleteGame) {
                stringResource(R.string.common_game_confirm_remove_original_delete_game)
            } else {
                null
            },
            onNeutral = onDeleteGame,
            confirmLabel = stringResource(R.string.common_game_confirm_remove_original_confirm),
            destructive = true,
            onConfirm = { onConfirm(false) },
            onDismiss = onDismiss
        )
        is GameConfirm.DeleteDownload -> {
            val unsyncedWarning = if (confirm.unsyncedSaves > 0) {
                " " + pluralStringResource(
                    R.plurals.settings_shell_unsynced_saves_warning,
                    confirm.unsyncedSaves,
                    confirm.unsyncedSaves
                )
            } else {
                ""
            }
            val nativeNote = when {
                confirm.nativeAppName == null -> ""
                confirm.leavesLibrary ->
                    " " + stringResource(R.string.common_game_confirm_delete_native_build_too, confirm.nativeAppName)
                else ->
                    " " + stringResource(R.string.common_game_confirm_delete_native_keeps_playing, confirm.nativeAppName)
            }
            val saveWarning = unsyncedWarning + nativeNote
            if (confirm.hasSoundtrack) {
                ArgosyConfirmModalHost(
                    visible = true,
                    title = stringResource(R.string.settings_shell_modal_delete_game_soundtrack_title, confirm.title),
                    message = stringResource(
                        if (confirm.leavesLibrary) {
                            R.string.settings_shell_modal_delete_game_soundtrack_message_local
                        } else {
                            R.string.settings_shell_modal_delete_game_soundtrack_message
                        },
                        saveWarning
                    ),
                    cancelLabel = stringResource(R.string.settings_shell_modal_delete_game_cancel),
                    neutralLabel = stringResource(R.string.settings_shell_modal_delete_game_only),
                    onNeutral = { onConfirm(false) },
                    confirmLabel = stringResource(R.string.settings_shell_modal_delete_game_with_soundtrack),
                    destructive = true,
                    onConfirm = { onConfirm(true) },
                    onDismiss = onDismiss
                )
            } else {
                ArgosyConfirmModalHost(
                    visible = true,
                    title = stringResource(R.string.settings_shell_modal_delete_game_plain_title, confirm.title),
                    message = stringResource(
                        if (confirm.leavesLibrary) {
                            R.string.settings_shell_modal_delete_game_plain_message_local
                        } else {
                            R.string.settings_shell_modal_delete_game_plain_message
                        },
                        saveWarning
                    ),
                    confirmLabel = stringResource(R.string.settings_shell_modal_delete_game_plain_confirm),
                    destructive = true,
                    onConfirm = { onConfirm(false) },
                    onDismiss = onDismiss
                )
            }
        }
    }
}
