package com.nendo.argosy.ui.screens.home

import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.model.GameButtonAction
import com.nendo.argosy.data.remote.romm.ServerState
import com.nendo.argosy.domain.model.HomeLayoutKind
import com.nendo.argosy.ui.gameoptions.GameDeleteKind
import com.nendo.argosy.ui.gameoptions.GameOptionId
import com.nendo.argosy.ui.gameoptions.GameOptionRow
import com.nendo.argosy.ui.gameoptions.GameOptionsContext
import com.nendo.argosy.ui.gameoptions.GameOptionsDelete
import com.nendo.argosy.ui.gameoptions.GameOptionsGame
import com.nendo.argosy.ui.gameoptions.GameOptionsHost
import com.nendo.argosy.ui.gameoptions.GameOptionsResync
import com.nendo.argosy.ui.gameoptions.GameOptionsRunning
import com.nendo.argosy.ui.gameoptions.buildGameOptions
import com.nendo.argosy.ui.gameoptions.deleteUninstallsApp
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.running.RunningMoveTarget

internal fun homeGameOptionsContext(
    state: HomeUiState,
    game: HomeGameUi,
    isDownloadPaused: Boolean,
    confirmAction: GameButtonAction = GameButtonAction.PLAY
): GameOptionsContext {
    val offersResync = state.currentRow is HomeRow.Platform && state.serverState.isConfigured && game.platformId > 0
    return GameOptionsContext(
        host = GameOptionsHost.HOME,
        game = GameOptionsGame(
            isDownloaded = game.isDownloaded,
            needsInstall = game.needsInstall,
            isDownloadPaused = isDownloadPaused,
            isRommGame = game.isRommGame,
            isAndroidApp = game.isAndroidApp,
            isSteamGame = game.isSteamGame,
            isFavorite = game.isFavorite,
            canRemoveOriginal = game.canRemoveOriginal,
            canRemoveFromLibrary = game.canRemoveFromLibrary
        ),
        confirmAction = confirmAction,
        running = state.gameMenuRunning?.let {
            GameOptionsRunning(moveTargetScreens = state.gameMenuMoveTargets.map { target -> target.screenNumber })
        },
        stream = state.gameMenuStream,
        playScreens = state.gameMenuDisplays.map { it.number },
        hasSiblingGroup = state.gameMenuHasSiblingGroup,
        resync = when {
            !offersResync -> GameOptionsResync.NONE
            state.serverState == ServerState.ONLINE -> GameOptionsResync.ONLINE
            else -> GameOptionsResync.OFFLINE
        },
        delete = when {
            !game.hasLocalFile && !game.needsInstall -> null
            deleteUninstallsApp(game.isAndroidApp, game.isDownloaded, game.needsInstall) ->
                GameOptionsDelete(GameDeleteKind.UNINSTALL)
            game.isUserLibrary -> GameOptionsDelete(GameDeleteKind.DELETE_GAME)
            else -> GameOptionsDelete(GameDeleteKind.DELETE_DOWNLOAD)
        },
        offersEditHome = state.layoutKind == HomeLayoutKind.CUSTOM_GRID,
        offersHomeSettings = state.layoutKind != HomeLayoutKind.CUSTOM_GRID
    )
}

internal fun homeGameOptionRows(state: HomeUiState, isDownloadPaused: Boolean): List<GameOptionRow> {
    val game = state.focusedGame
    if (!state.showGameMenu || game == null) return emptyList()
    return buildGameOptions(homeGameOptionsContext(state, game, isDownloadPaused))
}

internal class HomeGameOptionActions(
    val closeMenu: () -> Unit,
    val play: (HomeGameUi) -> Unit,
    val download: (HomeGameUi) -> Unit,
    val stream: (Long) -> Unit,
    val playOnDisplay: (Long, Int) -> Unit,
    val moveRunningGame: (RunningMoveTarget) -> Unit,
    val closeRunningGame: () -> Unit,
    val openDetails: (Long, List<Long>) -> Unit,
    val toggleFavorite: (Long) -> Unit,
    val addToCollection: (Long) -> Unit,
    val openActiveVariant: (Long) -> Unit,
    val refreshData: (HomeGameUi) -> Unit,
    val resyncPlatform: (Long, String) -> Unit,
    val delete: (HomeGameUi) -> Unit,
    val removeOriginal: (Long) -> Unit,
    val removeFromHome: (Long) -> Unit,
    val removeFromLibrary: (Long) -> Unit,
    val hide: (Long) -> Unit,
    val editHome: () -> Unit,
    val homeSettings: () -> Unit
)

internal fun runHomeGameOption(row: GameOptionRow, state: HomeUiState, actions: HomeGameOptionActions): InputResult {
    val game = state.focusedGame ?: return InputResult.HANDLED
    if (!row.isEnabled) return InputResult.handled(SoundType.SILENT)
    when (row.id) {
        GameOptionId.RESUME, GameOptionId.PLAY -> {
            actions.closeMenu()
            actions.play(game)
        }
        GameOptionId.DOWNLOAD -> {
            actions.closeMenu()
            actions.download(game)
        }
        GameOptionId.STREAM -> {
            actions.closeMenu()
            actions.stream(game.id)
        }
        GameOptionId.PLAY_ON_DISPLAY -> {
            val displayId = state.gameMenuDisplays.getOrNull(row.slot)?.displayId ?: return InputResult.HANDLED
            actions.closeMenu()
            actions.playOnDisplay(game.id, displayId)
        }
        GameOptionId.MOVE_TO_DISPLAY -> {
            state.gameMenuMoveTargets.getOrNull(row.slot)?.let(actions.moveRunningGame)
            actions.closeMenu()
        }
        GameOptionId.CLOSE_GAME -> {
            actions.closeRunningGame()
            actions.closeMenu()
        }
        GameOptionId.DETAILS -> {
            actions.closeMenu()
            actions.openDetails(game.id, state.currentItems.filterIsInstance<HomeRowItem.Game>().map { it.game.id })
        }
        GameOptionId.FAVORITE -> actions.toggleFavorite(game.id)
        GameOptionId.ADD_TO_COLLECTION -> {
            actions.closeMenu()
            actions.addToCollection(game.id)
        }
        GameOptionId.ACTIVE_VARIANT -> actions.openActiveVariant(game.id)
        GameOptionId.REFRESH_DATA -> actions.refreshData(game)
        GameOptionId.RESYNC_PLATFORM -> {
            actions.closeMenu()
            actions.resyncPlatform(game.platformId, game.platformDisplayName)
        }
        GameOptionId.DELETE -> {
            actions.closeMenu()
            actions.delete(game)
        }
        GameOptionId.REMOVE_ORIGINAL -> {
            actions.closeMenu()
            actions.removeOriginal(game.id)
        }
        GameOptionId.REMOVE_FROM_HOME -> {
            actions.closeMenu()
            actions.removeFromHome(game.id)
        }
        GameOptionId.REMOVE_FROM_LIBRARY -> {
            actions.closeMenu()
            actions.removeFromLibrary(game.id)
        }
        GameOptionId.HIDE -> {
            actions.closeMenu()
            actions.hide(game.id)
        }
        GameOptionId.EDIT_HOME -> {
            actions.closeMenu()
            actions.editHome()
        }
        GameOptionId.HOME_SETTINGS -> {
            actions.closeMenu()
            actions.homeSettings()
        }
        else -> Unit
    }
    return InputResult.HANDLED
}
