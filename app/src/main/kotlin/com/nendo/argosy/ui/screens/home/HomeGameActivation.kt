package com.nendo.argosy.ui.screens.home

enum class HomeGameActivation {
    INSTALL,
    LAUNCH,
    RESUME_DOWNLOAD,
    IN_PROGRESS,
    STEAM_LINK_LAUNCHER,
    STREAM,
    DOWNLOAD_EXACT,
    DOWNLOAD_WITH_CHOICE
}

/**
 * What pressing [game] does. [exactRow] marks a press on a surface bound to this exact rom, such as
 * a curated grid tile, which downloads that rom without offering its sibling group. [leadsWithStream]
 * is the stream-first answer for this game, and a game it covers streams in place of downloading.
 */
fun homeGameActivation(
    game: HomeGameUi,
    indicator: GameDownloadIndicator,
    exactRow: Boolean,
    leadsWithStream: Boolean = false
): HomeGameActivation = gameActivation(
    needsInstall = game.needsInstall,
    isDownloaded = game.isDownloaded,
    isSteamGame = game.isSteamGame,
    indicator = indicator,
    exactRow = exactRow,
    leadsWithStream = leadsWithStream
)

/**
 * What pressing a game does on any screen, from its install and download state. [exactRow] and
 * [leadsWithStream] mean what they do for [homeGameActivation].
 */
fun gameActivation(
    needsInstall: Boolean,
    isDownloaded: Boolean,
    isSteamGame: Boolean,
    indicator: GameDownloadIndicator,
    exactRow: Boolean = false,
    leadsWithStream: Boolean = false
): HomeGameActivation = when {
    needsInstall -> HomeGameActivation.INSTALL
    isDownloaded -> HomeGameActivation.LAUNCH
    indicator.isPaused || indicator.isQueued -> HomeGameActivation.RESUME_DOWNLOAD
    indicator.isDownloading || indicator.isExtracting -> HomeGameActivation.IN_PROGRESS
    isSteamGame -> HomeGameActivation.STEAM_LINK_LAUNCHER
    leadsWithStream -> HomeGameActivation.STREAM
    exactRow -> HomeGameActivation.DOWNLOAD_EXACT
    else -> HomeGameActivation.DOWNLOAD_WITH_CHOICE
}

fun HomeGameUi.isOnDevice(indicator: GameDownloadIndicator): Boolean =
    isDownloaded || needsInstall || indicator.isShown
