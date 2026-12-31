package com.nendo.argosy.ui.screens.library

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.ui.common.groupedPluralResource
import com.nendo.argosy.ui.common.labelRes

@Composable
internal fun librarySetName(uiState: LibraryUiState): String =
    uiState.currentPlatform?.displayName ?: stringResource(R.string.library_set_all_games)

data class LibraryEmptyText(val title: String, val body: String)

@Composable
internal fun landingEmptyText(serverConfigured: Boolean): LibraryEmptyText = LibraryEmptyText(
    title = stringResource(R.string.library_landing_empty_title),
    body = stringResource(
        if (serverConfigured) R.string.library_landing_empty_body else R.string.library_landing_empty_body_local
    )
)

@Composable
internal fun gamesEmptyText(uiState: LibraryUiState, serverConfigured: Boolean): LibraryEmptyText {
    val platformName = uiState.currentPlatform?.name
    val filters = uiState.activeFilters
    return LibraryEmptyText(
        title = if (platformName != null) {
            stringResource(R.string.library_empty_title_platform, platformName)
        } else {
            stringResource(R.string.library_empty_title_all)
        },
        body = when {
            filters.activeCount > 0 ->
                stringResource(R.string.library_empty_filtered_body, filters.summary(LocalContext.current))
            serverConfigured -> stringResource(R.string.library_empty_body)
            else -> stringResource(R.string.library_empty_body_local)
        }
    )
}

@Composable
internal fun librarySetFacts(uiState: LibraryUiState): String = listOf(
    groupedPluralResource(R.plurals.library_header_game_count, uiState.games.size, uiState.games.size),
    stringResource(uiState.activeFilters.sort.option.labelRes)
).joinToString(stringResource(R.string.gamesview_fact_separator))
