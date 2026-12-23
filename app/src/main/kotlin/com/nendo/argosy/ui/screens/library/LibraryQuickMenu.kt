package com.nendo.argosy.ui.screens.library

import com.nendo.argosy.data.remote.romm.ServerState
import com.nendo.argosy.ui.gameoptions.GameOptionRow
import com.nendo.argosy.ui.gameoptions.GameOptionsContext
import com.nendo.argosy.ui.gameoptions.GameOptionsDelete
import com.nendo.argosy.ui.gameoptions.GameOptionsGame
import com.nendo.argosy.ui.gameoptions.GameOptionsHost
import com.nendo.argosy.ui.gameoptions.GameOptionsResync
import com.nendo.argosy.ui.gameoptions.GameOptionsRunning
import com.nendo.argosy.ui.gameoptions.buildGameOptions
import com.nendo.argosy.ui.gameoptions.gameOptionsDelete

/**
 * What the Library's Options menu for [game] is built from. The menu opens on whichever of Play and
 * Details the Confirm button does not do.
 */
fun libraryGameOptionsContext(
    state: LibraryUiState,
    game: LibraryGameUi,
    serverState: ServerState
): GameOptionsContext = GameOptionsContext(
    host = GameOptionsHost.LIBRARY,
    game = GameOptionsGame(
        isDownloaded = game.isDownloaded,
        needsInstall = game.needsInstall,
        isDownloadPaused = state.quickMenuDownloadPaused,
        isRommGame = game.isRommGame,
        isAndroidApp = game.isAndroidApp,
        isFavorite = game.isFavorite,
        isHidden = game.isHidden,
        canRemoveOriginal = game.canRemoveOriginal,
        canRemoveFromLibrary = game.canRemoveFromLibrary
    ),
    confirmAction = state.quickMenuConfirmAction,
    running = state.quickMenuRunning?.let {
        GameOptionsRunning(moveTargetScreens = state.quickMenuMoveTargets.map { target -> target.screenNumber })
    },
    stream = state.quickMenuStream,
    playScreens = state.quickMenuScreens.map { it.number },
    hasSiblingGroup = state.quickMenuHasSiblingGroup,
    resync = when {
        !serverState.isConfigured -> GameOptionsResync.NONE
        serverState == ServerState.ONLINE -> GameOptionsResync.ONLINE
        else -> GameOptionsResync.OFFLINE
    },
    delete = game.deleteOption,
    offersAddToHomeGrid = state.isCustomGridHome,
    offersLibraryRows = true
)

internal val LibraryGameUi.deleteOption: GameOptionsDelete?
    get() = gameOptionsDelete(
        hasLocalFile = hasLocalFile,
        needsInstall = needsInstall,
        isAndroidApp = isAndroidApp,
        leavesLibrary = source.isUserLibrary,
        managingLauncherName = managingLauncherName
    )

fun libraryGameOptionRows(state: LibraryUiState, serverState: ServerState): List<GameOptionRow> {
    val game = state.focusedGame
    if (!state.showQuickMenu || game == null) return emptyList()
    return buildGameOptions(libraryGameOptionsContext(state, game, serverState))
}
