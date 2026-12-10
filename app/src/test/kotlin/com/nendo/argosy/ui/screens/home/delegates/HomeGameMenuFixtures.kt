package com.nendo.argosy.ui.screens.home.delegates

import com.nendo.argosy.data.preferences.GameConfirmAction
import com.nendo.argosy.data.remote.romm.ServerState
import com.nendo.argosy.ui.gameoptions.GameOptionRow
import com.nendo.argosy.ui.gameoptions.buildGameOptions
import com.nendo.argosy.ui.gameoptions.gameOptionsOpeningFocus
import com.nendo.argosy.ui.screens.home.HomeGameUi
import com.nendo.argosy.ui.screens.home.HomeRow
import com.nendo.argosy.ui.screens.home.HomeRowItem
import com.nendo.argosy.ui.screens.home.HomeUiState
import com.nendo.argosy.ui.screens.home.homeGameOptionsContext

internal fun homeGame(
    isDownloaded: Boolean = false,
    playableWithoutFile: Boolean = false,
    isRommGame: Boolean = true,
    isAndroidApp: Boolean = false,
    isSteamGame: Boolean = false,
    isUserLibrary: Boolean = false,
    canRemoveFromLibrary: Boolean = false,
    needsInstall: Boolean = false
) = HomeGameUi(
    id = 1,
    title = "Game",
    platformId = 7,
    platformSlug = "psx",
    platformDisplayName = "PlayStation",
    platformShortName = "PS",
    coverPath = null,
    backgroundPath = null,
    developer = null,
    releaseYear = null,
    genre = null,
    isFavorite = false,
    isDownloaded = isDownloaded,
    playableWithoutFile = playableWithoutFile,
    isRommGame = isRommGame,
    isAndroidApp = isAndroidApp,
    isSteamGame = isSteamGame,
    isUserLibrary = isUserLibrary,
    canRemoveFromLibrary = canRemoveFromLibrary,
    needsInstall = needsInstall
)

internal fun homeMenuState(
    game: HomeGameUi,
    serverState: ServerState = ServerState.ONLINE,
    onPlatformRow: Boolean = false
) = HomeUiState(
    recentGames = listOf(game),
    platformItems = listOf(HomeRowItem.Game(game)),
    currentRow = if (onPlatformRow) HomeRow.Platform(0) else HomeRow.Continue,
    serverState = serverState,
    showGameMenu = true
)

internal fun homeOptionRows(
    state: HomeUiState,
    game: HomeGameUi,
    isDownloadPaused: Boolean = false
): List<GameOptionRow> = buildGameOptions(homeGameOptionsContext(state, game, isDownloadPaused))

internal fun homeOpeningRow(state: HomeUiState, game: HomeGameUi, confirm: GameConfirmAction): GameOptionRow {
    val context = homeGameOptionsContext(state, game, isDownloadPaused = false, confirmAction = confirm)
    val rows = buildGameOptions(context)
    return rows[gameOptionsOpeningFocus(rows, context)]
}
