package com.nendo.argosy.ui.screens.library

import com.nendo.argosy.data.model.GameButtonAction
import com.nendo.argosy.data.remote.romm.ServerState
import com.nendo.argosy.ui.gameoptions.GameDeleteKind
import com.nendo.argosy.ui.gameoptions.GameOptionRow
import com.nendo.argosy.ui.gameoptions.GameOptionsContext
import com.nendo.argosy.ui.gameoptions.GameOptionsDelete
import com.nendo.argosy.ui.gameoptions.GameOptionsGame
import com.nendo.argosy.ui.gameoptions.GameOptionsHost
import com.nendo.argosy.ui.gameoptions.GameOptionsResync
import com.nendo.argosy.ui.gameoptions.GameOptionsRunning
import com.nendo.argosy.ui.gameoptions.buildGameOptions
import com.nendo.argosy.ui.gameoptions.deleteUninstallsApp
import com.nendo.argosy.ui.screens.stream.StreamOffer

/**
 * What the Library's Options menu for [game] is built from. [confirmAction] is what Confirm does
 * to a Library game, so the menu opens on the other of Play and Details. [moveTargetScreens] is
 * null for a game that is not running, and [offersLibraryRows] adds Filter and Library Settings.
 */
fun libraryGameOptionsContext(
    game: LibraryGameUi,
    isCustomGridHome: Boolean,
    hasSiblingGroup: Boolean,
    serverState: ServerState,
    moveTargetScreens: List<Int>? = null,
    stream: StreamOffer? = null,
    playScreens: List<Int> = emptyList(),
    confirmAction: GameButtonAction = GameButtonAction.PLAY,
    offersLibraryRows: Boolean = false,
    isDownloadPaused: Boolean = false
):GameOptionsContext = GameOptionsContext(
    host = GameOptionsHost.LIBRARY,
    game = GameOptionsGame(
        isDownloaded = game.isDownloaded,
        needsInstall = game.needsInstall,
        isDownloadPaused = isDownloadPaused,
        isRommGame = game.isRommGame,
        isAndroidApp = game.isAndroidApp,
        isFavorite = game.isFavorite,
        isHidden = game.isHidden,
        canRemoveOriginal = game.canRemoveOriginal,
        canRemoveFromLibrary = game.canRemoveFromLibrary
    ),
    confirmAction = confirmAction,
    running = moveTargetScreens?.let { GameOptionsRunning(moveTargetScreens = it) },
    stream = stream,
    playScreens = playScreens,
    hasSiblingGroup = hasSiblingGroup,
    resync = when {
        !serverState.isConfigured -> GameOptionsResync.NONE
        serverState == ServerState.ONLINE -> GameOptionsResync.ONLINE
        else -> GameOptionsResync.OFFLINE
    },
    delete = when {
        !game.hasLocalFile && !game.needsInstall -> null
        deleteUninstallsApp(game.isAndroidApp, game.isDownloaded, game.needsInstall) ->
            GameOptionsDelete(GameDeleteKind.UNINSTALL)
        game.source.isUserLibrary -> GameOptionsDelete(GameDeleteKind.DELETE_GAME)
        else -> GameOptionsDelete(GameDeleteKind.DELETE_DOWNLOAD)
    },
    offersAddToHomeGrid = isCustomGridHome,
    offersLibraryRows = offersLibraryRows
)

fun libraryGameOptionsContext(state: LibraryUiState, game: LibraryGameUi, serverState: ServerState): GameOptionsContext =
    libraryGameOptionsContext(
        game = game,
        isCustomGridHome = state.isCustomGridHome,
        hasSiblingGroup = state.quickMenuHasSiblingGroup,
        serverState = serverState,
        moveTargetScreens = state.quickMenuRunning?.let { state.quickMenuMoveTargets.map { target -> target.screenNumber } },
        stream = state.quickMenuStream,
        playScreens = state.quickMenuScreens.map { it.number },
        confirmAction = state.quickMenuConfirmAction,
        offersLibraryRows = true,
        isDownloadPaused = state.quickMenuDownloadPaused
    )

fun libraryGameOptionRows(state: LibraryUiState, serverState: ServerState): List<GameOptionRow> {
    val game = state.focusedGame
    if (!state.showQuickMenu || game == null) return emptyList()
    return buildGameOptions(libraryGameOptionsContext(state, game, serverState))
}
