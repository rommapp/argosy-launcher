package com.nendo.argosy.ui.screens.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.nendo.argosy.R
import com.nendo.argosy.data.remote.romm.ServerState
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.primitives.BusyIndicator
import com.nendo.argosy.ui.primitives.InputGlyph
import com.nendo.argosy.ui.screens.media.components.MediaSignedOutState
import com.nendo.argosy.ui.theme.Dimens

internal enum class HomeRowFallback { MEDIA_SIGNED_OUT, MEDIA_LOADING, MEDIA_EMPTY, PLATFORM_LOADING, EMPTY }

internal fun homeRowFallback(state: HomeUiState): HomeRowFallback? = when {
    state.isMediaRow && !state.isMediaSignedIn -> HomeRowFallback.MEDIA_SIGNED_OUT
    state.isMediaRow && state.isMediaRowLoading && state.currentItems.isEmpty() -> HomeRowFallback.MEDIA_LOADING
    state.isMediaRow && state.currentItems.isEmpty() -> HomeRowFallback.MEDIA_EMPTY
    state.isPlatformRowLoading -> HomeRowFallback.PLATFORM_LOADING
    state.currentItems.isEmpty() -> HomeRowFallback.EMPTY
    else -> null
}

@Composable
internal fun HomeRowFallbackContent(uiState: HomeUiState, onSync: () -> Unit) {
    when (homeRowFallback(uiState)) {
        HomeRowFallback.MEDIA_SIGNED_OUT -> MediaSignedOutState()
        HomeRowFallback.MEDIA_LOADING -> MediaRowLoading()
        HomeRowFallback.MEDIA_EMPTY -> MediaRowEmptyState(row = uiState.currentRow)
        HomeRowFallback.EMPTY -> {
            val pinId = when (val row = uiState.currentRow) {
                is HomeRow.PinnedRegular -> row.pinId
                is HomeRow.PinnedVirtual -> row.pinId
                else -> null
            }
            EmptyState(
                serverState = uiState.serverState,
                currentRow = uiState.currentRow,
                isPinnedLoading = pinId != null && pinId in uiState.pinnedGamesLoading,
                onSync = onSync
            )
        }
        HomeRowFallback.PLATFORM_LOADING, null -> Unit
    }
}

@Composable
internal fun LoadingState() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(Dimens.gameCardHeight),
        contentAlignment = Alignment.Center
    ) {
        BusyIndicator(
            modifier = Modifier.size(Dimens.iconXl),
            tint = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
internal fun EmptyState(
    serverState: ServerState,
    currentRow: HomeRow,
    isPinnedLoading: Boolean,
    onSync: () -> Unit
) {
    val isPinnedRow = currentRow is HomeRow.PinnedRegular || currentRow is HomeRow.PinnedVirtual
    val collectionName = when (currentRow) {
        is HomeRow.PinnedRegular -> currentRow.name
        is HomeRow.PinnedVirtual -> currentRow.name
        else -> ""
    }

    when {
        isPinnedRow && isPinnedLoading -> {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(Dimens.spacingXxl),
                contentAlignment = Alignment.Center
            ) {
                BusyIndicator(
                    modifier = Modifier.size(Dimens.iconLg),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
        }
        isPinnedRow -> {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(Dimens.spacingXxl),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.home_empty_pinned_row, collectionName),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        else -> {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(Dimens.spacingXxl),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = stringResource(R.string.home_empty_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(Dimens.spacingSm))
                val isOnline = serverState == ServerState.ONLINE
                Text(
                    text = when (serverState) {
                        ServerState.ONLINE -> stringResource(R.string.home_empty_message_configured)
                        ServerState.CONFIGURED_OFFLINE -> stringResource(R.string.home_empty_message_offline)
                        ServerState.NOT_CONFIGURED -> stringResource(R.string.home_empty_message_local)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                if (isOnline) {
                    Spacer(modifier = Modifier.height(Dimens.spacingMd))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        InputGlyph(button = InputButton.A)
                        Spacer(modifier = Modifier.width(Dimens.spacingXs))
                        Text(
                            text = stringResource(R.string.home_empty_sync_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
