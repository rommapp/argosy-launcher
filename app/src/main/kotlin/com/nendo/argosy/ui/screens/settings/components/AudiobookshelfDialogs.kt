package com.nendo.argosy.ui.screens.settings.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.R
import com.nendo.argosy.ui.common.groupedPluralResource
import com.nendo.argosy.ui.primitives.ArgosyConfirmModalHost
import com.nendo.argosy.ui.screens.settings.AudiobookServerExit
import com.nendo.argosy.ui.screens.settings.AudiobookServerLeaving
import com.nendo.argosy.ui.screens.settings.AudiobookshelfState
import com.nendo.argosy.ui.screens.settings.SettingsSection
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.routePopSection

@Composable
internal fun AudiobookshelfDialogs(state: AudiobookshelfState, viewModel: SettingsViewModel) {
    val delegate = viewModel.audiobookshelfDelegate
    val signsOut = state.leaving?.exit == AudiobookServerExit.SIGN_OUT

    ArgosyConfirmModalHost(
        visible = state.leaving != null,
        title = stringResource(
            if (signsOut) R.string.settings_audiobookshelf_signout_title else R.string.settings_audiobookshelf_remove_title
        ),
        message = state.leaving?.let { leavingMessage(it) }.orEmpty(),
        confirmLabel = stringResource(
            if (signsOut) R.string.settings_audiobookshelf_signout_confirm else R.string.settings_audiobookshelf_remove_confirm
        ),
        destructive = true,
        onConfirm = {
            if (signsOut) viewModel.setFocusIndex(0)
            delegate.confirmExit(viewModel.viewModelScope) {
                if (viewModel.uiState.value.currentSection == SettingsSection.AUDIOBOOKSHELF_SERVER) {
                    routePopSection(viewModel)
                }
            }
        },
        onDismiss = { delegate.cancelExit() }
    )

    ArgosyConfirmModalHost(
        visible = state.locationChange != null,
        title = stringResource(R.string.settings_audiobookshelf_move_title),
        message = groupedPluralResource(
            R.plurals.settings_audiobookshelf_move_message,
            state.downloads.size,
            state.downloads.size
        ),
        confirmLabel = stringResource(R.string.settings_audiobookshelf_move_confirm),
        onConfirm = { delegate.applyLocation(viewModel.viewModelScope, movesBooks = true) },
        onDismiss = { delegate.cancelLocationChange() },
        neutralLabel = stringResource(R.string.settings_audiobookshelf_move_leave),
        onNeutral = { delegate.applyLocation(viewModel.viewModelScope, movesBooks = false) }
    )

    ArgosyConfirmModalHost(
        visible = state.removing != null,
        title = stringResource(R.string.settings_storage_audiobooks_remove_title),
        message = state.removing?.title.orEmpty(),
        confirmLabel = stringResource(R.string.settings_storage_audiobooks_remove_confirm),
        destructive = true,
        onConfirm = { delegate.confirmRemoval() },
        onDismiss = { delegate.cancelRemoval() }
    )
}

@Composable
private fun leavingMessage(leaving: AudiobookServerLeaving): String {
    val signsOut = leaving.exit == AudiobookServerExit.SIGN_OUT
    val consequences = listOfNotNull(
        stringResource(
            if (signsOut) R.string.settings_audiobookshelf_signout_message else R.string.settings_audiobookshelf_remove_message
        ),
        leaving.downloads.takeIf { it > 0 && !signsOut }?.let {
            groupedPluralResource(R.plurals.settings_audiobookshelf_remove_downloads, it, it)
        },
        leaving.unsentBooks.takeIf { it > 0 }?.let {
            groupedPluralResource(
                if (signsOut) R.plurals.settings_audiobookshelf_signout_unsent else R.plurals.settings_audiobookshelf_remove_unsent,
                it,
                it
            )
        }
    )
    return consequences.joinToString("\n\n")
}
