package com.nendo.argosy.ui.screens.home

import com.nendo.argosy.data.model.GameButtonAction
import com.nendo.argosy.data.remote.romm.ServerState
import com.nendo.argosy.domain.model.HomeLayoutKind
import com.nendo.argosy.ui.common.RunningGameUi
import com.nendo.argosy.ui.gameoptions.GameOptionHandlers
import com.nendo.argosy.ui.gameoptions.GameOptionId
import com.nendo.argosy.ui.gameoptions.GameOptionRow
import com.nendo.argosy.ui.gameoptions.GameOptionsContext
import com.nendo.argosy.ui.gameoptions.GameOptionsDelete
import com.nendo.argosy.ui.gameoptions.GameOptionsGame
import com.nendo.argosy.ui.gameoptions.GameOptionsHost
import com.nendo.argosy.ui.gameoptions.GameOptionsResync
import com.nendo.argosy.ui.gameoptions.GameOptionsRunning
import com.nendo.argosy.ui.gameoptions.buildGameOptions
import com.nendo.argosy.ui.gameoptions.gameOptionsDelete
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
        delete = game.deleteOption,
        offersEditHome = state.layoutKind == HomeLayoutKind.CUSTOM_GRID,
        offersHomeSettings = state.layoutKind != HomeLayoutKind.CUSTOM_GRID
    )
}

internal val HomeGameUi.deleteOption: GameOptionsDelete?
    get() = gameOptionsDelete(
        hasLocalFile = hasLocalFile,
        needsInstall = needsInstall,
        isAndroidApp = isAndroidApp,
        leavesLibrary = isUserLibrary,
        managingLauncherName = managingLauncherName
    )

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
    val moveRunningGame: (RunningGameUi, RunningMoveTarget, String) -> Unit,
    val closeRunningGame: (RunningGameUi?, String) -> Unit,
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

internal fun homeGameOptionHandlers(state: HomeUiState, game: HomeGameUi, actions: HomeGameOptionActions) =
    GameOptionHandlers(
        closeMenu = actions.closeMenu,
        keepsMenuOpen = setOf(GameOptionId.FAVORITE, GameOptionId.REFRESH_DATA),
        handlers = mapOf(
            GameOptionId.RESUME to { _ -> actions.play(game) },
            GameOptionId.PLAY to { _ -> actions.play(game) },
            GameOptionId.DOWNLOAD to { _ -> actions.download(game) },
            GameOptionId.STREAM to { _ -> actions.stream(game.id) },
            GameOptionId.PLAY_ON_DISPLAY to { row ->
                state.gameMenuDisplays.getOrNull(row.slot)?.let { actions.playOnDisplay(game.id, it.displayId) }
            },
            GameOptionId.MOVE_TO_DISPLAY to { row ->
                val running = state.gameMenuRunning
                val target = state.gameMenuMoveTargets.getOrNull(row.slot)
                if (running != null && target != null) actions.moveRunningGame(running, target, game.title)
            },
            GameOptionId.CLOSE_GAME to { _ -> actions.closeRunningGame(state.gameMenuRunning, game.title) },
            GameOptionId.DETAILS to { _ ->
                actions.openDetails(game.id, state.currentItems.filterIsInstance<HomeRowItem.Game>().map { it.game.id })
            },
            GameOptionId.FAVORITE to { _ -> actions.toggleFavorite(game.id) },
            GameOptionId.ADD_TO_COLLECTION to { _ -> actions.addToCollection(game.id) },
            GameOptionId.ACTIVE_VARIANT to { _ -> actions.openActiveVariant(game.id) },
            GameOptionId.REFRESH_DATA to { _ -> actions.refreshData(game) },
            GameOptionId.RESYNC_PLATFORM to { _ -> actions.resyncPlatform(game.platformId, game.platformDisplayName) },
            GameOptionId.DELETE to { _ -> actions.delete(game) },
            GameOptionId.REMOVE_ORIGINAL to { _ -> actions.removeOriginal(game.id) },
            GameOptionId.REMOVE_FROM_HOME to { _ -> actions.removeFromHome(game.id) },
            GameOptionId.REMOVE_FROM_LIBRARY to { _ -> actions.removeFromLibrary(game.id) },
            GameOptionId.HIDE to { _ -> actions.hide(game.id) },
            GameOptionId.EDIT_HOME to { _ -> actions.editHome() },
            GameOptionId.HOME_SETTINGS to { _ -> actions.homeSettings() }
        )
    )
