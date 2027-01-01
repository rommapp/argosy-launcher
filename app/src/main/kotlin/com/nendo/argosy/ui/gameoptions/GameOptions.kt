package com.nendo.argosy.ui.gameoptions

import androidx.annotation.StringRes
import com.nendo.argosy.R
import com.nendo.argosy.data.model.GameButtonAction
import com.nendo.argosy.data.preferences.MenuWrapMode
import com.nendo.argosy.ui.input.InputDispatcher
import com.nendo.argosy.ui.screens.stream.StreamOffer

/**
 * The screen a game's Options menu opens over. [QUICK_MENU] offers the short set its lists can
 * run; [GAME_DETAILS] offers the full set and leaves out what its own buttons already do.
 */
enum class GameOptionsHost { HOME, LIBRARY, QUICK_MENU, GAME_DETAILS }

enum class GameOptionGroup(@StringRes val titleRes: Int) {
    RUNNING(R.string.game_options_group_running),
    PLAY(R.string.game_options_group_play),
    SAVES(R.string.game_options_group_saves),
    THIS_GAME(R.string.game_options_group_this_game),
    GAME_DATA(R.string.game_options_group_game_data),
    REMOVE(R.string.game_options_group_remove),
    HOME(R.string.game_options_group_home),
    LIBRARY(R.string.game_options_group_library),
    GAME_SET(R.string.game_options_group_game_set)
}

enum class GameOptionId {
    RESUME,
    MOVE_TO_DISPLAY,
    CLOSE_GAME,
    PLAY,
    STREAM,
    DOWNLOAD,
    DOWNLOAD_AS,
    DETAILS,
    PLAY_ON_DISPLAY,
    START_OPTIONS,
    LINK_PLAY,
    LAUNCH_ON_DISPLAY,
    SELECT_DISC,
    SELECT_VARIANT,
    SYNC_SAVES,
    MANAGE_SAVES,
    STEAM_BACKUPS,
    FAVORITE,
    RATINGS_STATUS,
    VISIBLE_TO_FRIENDS,
    PER_GAME_SETTINGS,
    ADD_TO_COLLECTION,
    ADD_TO_HOME_GRID,
    ACTIVE_VARIANT,
    ARTWORK,
    PATTERN,
    RENAME,
    PLAY_MUSIC,
    CHANGE_STEAM_LAUNCHER,
    SPEEDRUN_SPLITS,
    NOT_INTERESTED,
    TITLE_ID,
    FILES,
    REFRESH_DATA,
    RESYNC_PLATFORM,
    MATCH_GAME,
    DELETE,
    REMOVE_ORIGINAL,
    REMOVE_FROM_HOME,
    REMOVE_FROM_LIBRARY,
    REMOVE_FROM_COLLECTION,
    HIDE,
    SHOW,
    EDIT_HOME,
    HOME_SETTINGS,
    FILTER,
    LIBRARY_SETTINGS
}

enum class GameOptionIcon {
    PLAY,
    INSTALL,
    DOWNLOAD,
    STREAM,
    DISPLAY,
    MOVE_DISPLAY,
    CLOSE,
    DETAILS,
    DISC,
    VARIANT_FILE,
    START_OPTIONS,
    SYNC_SAVES,
    FRIENDS,
    PER_GAME_SETTINGS,
    SAVES,
    CLOUD_BACKUP,
    FAVORITE_ON,
    FAVORITE_OFF,
    RATINGS,
    COLLECTION,
    HOME_GRID,
    ACTIVE_VARIANT,
    ARTWORK,
    PATTERN,
    RENAME,
    MUSIC,
    LAUNCHER,
    SPEEDRUN,
    NOT_INTERESTED,
    TITLE_ID,
    FILES,
    REFRESH,
    RESYNC,
    MATCH,
    DELETE,
    UNLINK,
    REMOVE_ORIGINAL,
    REMOVE_FROM_HOME,
    REMOVE_FROM_LIBRARY,
    REMOVE_FROM_COLLECTION,
    HIDE,
    SHOW,
    EDIT_HOME,
    FILTER,
    VIEW_SETTINGS
}

/**
 * Text for a row. [res] alone is a plain label. [number], [text] or [textRes] fills the one format
 * argument of [res], and without [res] the argument is the whole text.
 */
data class GameOptionText(
    @StringRes val res: Int? = null,
    val number: Int? = null,
    val text: String? = null,
    @StringRes val textRes: Int? = null
)

/**
 * One row of a game's Options menu. [slot] tells rows of one [id] apart, as an index into the
 * host's own list of screens. A row with a [disabledReasonRes] is drawn dimmed with that reason
 * and takes no focus. Left and right change the [value] of an [isAdjustable] row.
 */
data class GameOptionRow(
    val id: GameOptionId,
    val group: GameOptionGroup,
    val label: GameOptionText,
    val icon: GameOptionIcon,
    val slot: Int = 0,
    val value: GameOptionText? = null,
    val isDanger: Boolean = false,
    @StringRes val disabledReasonRes: Int? = null,
    val isAdjustable: Boolean = false
) {
    val isEnabled: Boolean get() = disabledReasonRes == null

    val key: String get() = "${id.name}:$slot"
}

data class GameOptionsGame(
    val isDownloaded: Boolean = false,
    val needsInstall: Boolean = false,
    val isDownloadPaused: Boolean = false,
    val isRommGame: Boolean = false,
    val isAndroidApp: Boolean = false,
    val isSteamGame: Boolean = false,
    val isFavorite: Boolean = false,
    val isHidden: Boolean = false,
    val canRemoveOriginal: Boolean = false,
    val canRemoveFromLibrary: Boolean = false
)

/**
 * A running game's rows: one Move to Display row per entry of [moveTargetScreens], which holds the
 * numbers drawn on those screens, and Close Game when the host can close it.
 */
data class GameOptionsRunning(
    val moveTargetScreens: List<Int> = emptyList(),
    val canClose: Boolean = true
)

enum class GameDeleteKind { DELETE_DOWNLOAD, DELETE_GAME, UNINSTALL, UNLINK_LAUNCHER }

/**
 * The Delete row a host offers. [launcherName] names the launcher an
 * [GameDeleteKind.UNLINK_LAUNCHER] row unlinks from.
 */
data class GameOptionsDelete(val kind: GameDeleteKind, val launcherName: String? = null)

/**
 * The Delete row of one game, on every host. Null when nothing of the game is on the device. A
 * downloaded APK still waiting to be installed has no app to uninstall, so Delete removes its file.
 * [managingLauncherName] is the launcher an installed Steam game is linked to, and [leavesLibrary]
 * holds for a game whose library entry goes with its files.
 */
fun gameOptionsDelete(
    hasLocalFile: Boolean,
    needsInstall: Boolean,
    isAndroidApp: Boolean,
    leavesLibrary: Boolean,
    managingLauncherName: String?
): GameOptionsDelete? = when {
    !hasLocalFile && !needsInstall -> null
    isAndroidApp && !needsInstall -> GameOptionsDelete(GameDeleteKind.UNINSTALL)
    managingLauncherName != null -> GameOptionsDelete(GameDeleteKind.UNLINK_LAUNCHER, managingLauncherName)
    leavesLibrary -> GameOptionsDelete(GameDeleteKind.DELETE_GAME)
    else -> GameOptionsDelete(GameDeleteKind.DELETE_DOWNLOAD)
}

enum class GameOptionsResync { NONE, ONLINE, OFFLINE }

/**
 * What only Game Details knows about its game. [launchScreenNumber] is the screen the Launch On
 * Display row would use, and [steamLauncherName] is null while the launcher is picked
 * automatically.
 */
data class GameOptionsDetails(
    val offersDownload: Boolean = false,
    val offersDownloadAs: Boolean = false,
    val launchScreenCount: Int = 0,
    val launchScreenNumber: Int? = null,
    val isMultiDisc: Boolean = false,
    val hasVariants: Boolean = false,
    val canManageSaves: Boolean = false,
    val hasSteamBackups: Boolean = false,
    val hasMusic: Boolean = false,
    val steamLauncherName: String? = null,
    val usesTitleId: Boolean = false,
    val titleId: String? = null,
    val hasFiles: Boolean = false,
    val isLocalOnly: Boolean = false,
    val offersStartOptions: Boolean = false,
    val offersLinkPlay: Boolean = false,
    val offersSyncSaves: Boolean = false,
    val visibleToFriends: Boolean? = null,
    val offersPerGameSettings: Boolean = false,
    val offersPattern: Boolean = false,
    val secondaryStream: StreamOffer? = null
)

/**
 * Everything the Options menu of one game is built from. [confirmAction] is what A press does to
 * a game on the host, [playScreens] the numbers of the screens a list host can start the game on,
 * and [running] is null for a game that is not running.
 */
data class GameOptionsContext(
    val host: GameOptionsHost,
    val game: GameOptionsGame,
    val confirmAction: GameButtonAction = GameButtonAction.PLAY,
    val running: GameOptionsRunning? = null,
    val stream: StreamOffer? = null,
    val playScreens: List<Int> = emptyList(),
    val hasSiblingGroup: Boolean = false,
    val resync: GameOptionsResync = GameOptionsResync.NONE,
    val delete: GameOptionsDelete? = null,
    val offersAddToHomeGrid: Boolean = false,
    val offersNotInterested: Boolean = false,
    val offersEditHome: Boolean = false,
    val offersHomeSettings: Boolean = false,
    val offersLibraryRows: Boolean = false,
    val offersAddToCollection: Boolean = false,
    val offersRefreshData: Boolean = false,
    val offersGameSetFilter: Boolean = false,
    val offersRemoveFromCollection: Boolean = false,
    val details: GameOptionsDetails? = null
)

private val PLAY_ROW_IDS = setOf(
    GameOptionId.RESUME,
    GameOptionId.PLAY,
    GameOptionId.STREAM,
    GameOptionId.DOWNLOAD
)

/**
 * The rows of a game's Options menu, in order, with each group's rows together. The one list
 * every host draws and moves focus over.
 */
fun buildGameOptions(context: GameOptionsContext): List<GameOptionRow> = buildList {
    addAll(runningRows(context))
    addAll(playRows(context))
    addAll(savesRows(context))
    addAll(thisGameRows(context))
    addAll(gameDataRows(context))
    addAll(removeRows(context))
    if (context.host == GameOptionsHost.HOME && context.offersEditHome) {
        add(row(GameOptionId.EDIT_HOME, GameOptionGroup.HOME, R.string.game_options_edit_home, GameOptionIcon.EDIT_HOME))
    }
    if (context.host == GameOptionsHost.HOME && context.offersHomeSettings) {
        add(
            row(
                GameOptionId.HOME_SETTINGS,
                GameOptionGroup.HOME,
                R.string.game_options_home_settings,
                GameOptionIcon.VIEW_SETTINGS
            )
        )
    }
    if (context.host == GameOptionsHost.LIBRARY && context.offersLibraryRows) {
        add(row(GameOptionId.FILTER, GameOptionGroup.LIBRARY, R.string.game_options_filter, GameOptionIcon.FILTER))
        add(
            row(
                GameOptionId.LIBRARY_SETTINGS,
                GameOptionGroup.LIBRARY,
                R.string.game_options_library_settings,
                GameOptionIcon.VIEW_SETTINGS
            )
        )
    }
    if (context.offersGameSetFilter) {
        add(row(GameOptionId.FILTER, GameOptionGroup.GAME_SET, R.string.game_options_filter, GameOptionIcon.FILTER))
    }
}

/**
 * The row focus opens on. From a list where A plays it is Details, and where A opens Details it
 * is the play row; with A on anything else, and on Game Details, it is the first row.
 */
fun gameOptionsOpeningFocus(rows: List<GameOptionRow>, context: GameOptionsContext): Int {
    if (context.host == GameOptionsHost.GAME_DETAILS) return firstEnabledIndex(rows)
    val target = when (context.confirmAction) {
        GameButtonAction.PLAY -> rows.indexOfFirst { it.id == GameOptionId.DETAILS && it.isEnabled }
        GameButtonAction.DETAILS -> rows.indexOfFirst { it.id in PLAY_ROW_IDS && it.isEnabled }
        else -> -1
    }
    return if (target >= 0) target else firstEnabledIndex(rows)
}

/**
 * The index focus lands on after moving [delta] rows from [current] over the enabled rows of
 * [rows], wrapping by [wrapMode]. [current] itself when no row is enabled.
 */
fun moveGameOptionsFocus(rows: List<GameOptionRow>, current: Int, delta: Int, wrapMode: MenuWrapMode): Int {
    val stops = rows.indices.filter { rows[it].isEnabled }
    if (stops.isEmpty()) return current
    val position = stops.indexOf(current)
    if (position < 0) {
        val ahead = stops.firstOrNull { it > current }
        val behind = stops.lastOrNull { it < current }
        return (if (delta > 0) ahead ?: behind else behind ?: ahead) ?: current
    }
    return stops[InputDispatcher.computeWrappedIndex(position, delta, stops.lastIndex, wrapMode)]
}

/**
 * Where the row at [focusIndex] sits in the drawn list, which holds a header above the first row
 * of each group.
 */
fun gameOptionsListIndex(rows: List<GameOptionRow>, focusIndex: Int): Int {
    if (focusIndex !in rows.indices) return 0
    val headers = (0..focusIndex).count { startsGroup(rows, it) }
    return focusIndex + headers
}

fun startsGroup(rows: List<GameOptionRow>, index: Int): Boolean =
    index == 0 || rows[index - 1].group != rows[index].group

private fun firstEnabledIndex(rows: List<GameOptionRow>): Int =
    rows.indexOfFirst { it.isEnabled }.coerceAtLeast(0)

private fun row(
    id: GameOptionId,
    group: GameOptionGroup,
    @StringRes labelRes: Int,
    icon: GameOptionIcon,
    isDanger: Boolean = false
) = GameOptionRow(id = id, group = group, label = GameOptionText(labelRes), icon = icon, isDanger = isDanger)

private fun runningRows(context: GameOptionsContext): List<GameOptionRow> {
    val running = context.running ?: return emptyList()
    return buildList {
        add(row(GameOptionId.RESUME, GameOptionGroup.RUNNING, R.string.library_quickmenu_resume_game, GameOptionIcon.PLAY))
        running.moveTargetScreens.forEachIndexed { slot, screen ->
            add(
                GameOptionRow(
                    id = GameOptionId.MOVE_TO_DISPLAY,
                    group = GameOptionGroup.RUNNING,
                    label = GameOptionText(R.string.library_quickmenu_move_to_display, number = screen),
                    icon = GameOptionIcon.MOVE_DISPLAY,
                    slot = slot
                )
            )
        }
        if (running.canClose) {
            add(
                row(
                    GameOptionId.CLOSE_GAME,
                    GameOptionGroup.RUNNING,
                    R.string.library_quickmenu_close_game,
                    GameOptionIcon.CLOSE,
                    isDanger = true
                )
            )
        }
    }
}

private fun playRows(context: GameOptionsContext): List<GameOptionRow> = buildList {
    val details = context.details
    if (context.host == GameOptionsHost.GAME_DETAILS) {
        if (details == null) return@buildList
        if (details.offersDownload) {
            add(row(GameOptionId.DOWNLOAD, GameOptionGroup.PLAY, R.string.stream_gamedetail_options_download, GameOptionIcon.DOWNLOAD))
        }
        if (details.offersDownloadAs) {
            add(row(GameOptionId.DOWNLOAD_AS, GameOptionGroup.PLAY, R.string.gamedetail_more_options_download_as, GameOptionIcon.DOWNLOAD))
        }
        details.secondaryStream?.let { stream ->
            add(
                GameOptionRow(
                    id = GameOptionId.STREAM,
                    group = GameOptionGroup.PLAY,
                    label = if (stream.isLive) {
                        GameOptionText(R.string.stream_entry_gamedetail_menu_resume)
                    } else {
                        GameOptionText(R.string.stream_entry_gamedetail_menu, text = stream.containerLabel)
                    },
                    icon = GameOptionIcon.STREAM
                )
            )
        }
        if (details.offersStartOptions) {
            add(
                row(
                    GameOptionId.START_OPTIONS,
                    GameOptionGroup.PLAY,
                    R.string.gamedetail_more_options_start_options,
                    GameOptionIcon.START_OPTIONS
                )
            )
        }
        if (details.offersLinkPlay) {
            add(row(GameOptionId.LINK_PLAY, GameOptionGroup.PLAY, R.string.link_play_option_label, GameOptionIcon.FRIENDS))
        }
        if (context.game.isDownloaded && details.launchScreenCount > 1) {
            add(
                GameOptionRow(
                    id = GameOptionId.LAUNCH_ON_DISPLAY,
                    group = GameOptionGroup.PLAY,
                    label = GameOptionText(R.string.gamedetail_more_options_launch_on_display),
                    icon = GameOptionIcon.DISPLAY,
                    value = details.launchScreenNumber?.let {
                        GameOptionText(R.string.gamedetail_more_options_launch_on_display_value, number = it)
                    },
                    isAdjustable = true
                )
            )
        }
        if (details.isMultiDisc) {
            add(row(GameOptionId.SELECT_DISC, GameOptionGroup.PLAY, R.string.gamedetail_more_options_select_disc, GameOptionIcon.DISC))
        }
        if (details.hasVariants && context.game.isEmulated) {
            add(
                row(
                    GameOptionId.SELECT_VARIANT,
                    GameOptionGroup.PLAY,
                    R.string.gamedetail_more_options_select_variant,
                    GameOptionIcon.VARIANT_FILE
                )
            )
        }
        return@buildList
    }
    val stream = context.stream
    val streamLeads = stream?.leads == true
    if (stream != null && streamLeads) add(streamRow(stream))
    if (context.running == null) add(primaryRow(context.game, streamLeads))
    add(row(GameOptionId.DETAILS, GameOptionGroup.PLAY, R.string.library_quickmenu_details, GameOptionIcon.DETAILS))
    if (stream != null && !streamLeads) add(streamRow(stream))
    if (context.game.isDownloaded && context.playScreens.size > 1) {
        context.playScreens.forEachIndexed { slot, screen ->
            add(
                GameOptionRow(
                    id = GameOptionId.PLAY_ON_DISPLAY,
                    group = GameOptionGroup.PLAY,
                    label = GameOptionText(R.string.home_quick_actions_play_on_screen, number = screen),
                    icon = GameOptionIcon.DISPLAY,
                    slot = slot
                )
            )
        }
    }
}

private val GameOptionsGame.isEmulated: Boolean get() = !isSteamGame && !isAndroidApp

private fun streamRow(stream: StreamOffer) = GameOptionRow(
    id = GameOptionId.STREAM,
    group = GameOptionGroup.PLAY,
    label = if (stream.isLive) {
        GameOptionText(R.string.stream_entry_library_menu_resume)
    } else {
        GameOptionText(R.string.stream_entry_library_menu, text = stream.containerLabel)
    },
    icon = GameOptionIcon.STREAM
)

private fun primaryRow(game: GameOptionsGame, streamLeads: Boolean): GameOptionRow {
    val id = if (streamLeads) GameOptionId.DOWNLOAD else GameOptionId.PLAY
    return when {
        game.needsInstall -> row(id, GameOptionGroup.PLAY, R.string.library_quickmenu_install, GameOptionIcon.INSTALL)
        game.isDownloaded -> row(id, GameOptionGroup.PLAY, R.string.library_quickmenu_play, GameOptionIcon.PLAY)
        game.isDownloadPaused ->
            row(id, GameOptionGroup.PLAY, R.string.home_quick_actions_resume_download, GameOptionIcon.DOWNLOAD)
        else -> row(id, GameOptionGroup.PLAY, R.string.library_quickmenu_download, GameOptionIcon.DOWNLOAD)
    }
}

private fun savesRows(context: GameOptionsContext): List<GameOptionRow> {
    val details = context.details ?: return emptyList()
    return buildList {
        if (details.offersSyncSaves) {
            add(row(GameOptionId.SYNC_SAVES, GameOptionGroup.SAVES, R.string.gamedetail_more_options_sync_saves, GameOptionIcon.SYNC_SAVES))
        }
        if (details.canManageSaves) {
            add(row(GameOptionId.MANAGE_SAVES, GameOptionGroup.SAVES, R.string.gamedetail_more_options_manage_saves, GameOptionIcon.SAVES))
        }
        if (details.hasSteamBackups) {
            add(
                row(
                    GameOptionId.STEAM_BACKUPS,
                    GameOptionGroup.SAVES,
                    R.string.gamedetail_more_options_steam_backups,
                    GameOptionIcon.CLOUD_BACKUP
                )
            )
        }
    }
}

private fun thisGameRows(context: GameOptionsContext): List<GameOptionRow> = buildList {
    val game = context.game
    val details = context.details
    val group = GameOptionGroup.THIS_GAME
    if (context.host != GameOptionsHost.GAME_DETAILS) {
        add(
            if (game.isFavorite) {
                row(GameOptionId.FAVORITE, group, R.string.library_quickmenu_unfavorite, GameOptionIcon.FAVORITE_ON)
            } else {
                row(GameOptionId.FAVORITE, group, R.string.library_quickmenu_favorite, GameOptionIcon.FAVORITE_OFF)
            }
        )
    }
    if (details != null && game.tracksProgress) {
        add(row(GameOptionId.RATINGS_STATUS, group, R.string.gamedetail_more_options_ratings_status, GameOptionIcon.RATINGS))
    }
    details?.visibleToFriends?.let { visible ->
        add(
            GameOptionRow(
                id = GameOptionId.VISIBLE_TO_FRIENDS,
                group = group,
                label = GameOptionText(R.string.gamedetail_more_options_visible_to_friends),
                icon = GameOptionIcon.FRIENDS,
                value = GameOptionText(
                    if (visible) R.string.gamedetail_more_options_value_on else R.string.gamedetail_more_options_value_off
                )
            )
        )
    }
    if (context.host != GameOptionsHost.QUICK_MENU || context.offersAddToCollection) {
        add(row(GameOptionId.ADD_TO_COLLECTION, group, R.string.library_quickmenu_add_to_collection, GameOptionIcon.COLLECTION))
    }
    if (context.host == GameOptionsHost.LIBRARY && context.offersAddToHomeGrid) {
        add(row(GameOptionId.ADD_TO_HOME_GRID, group, R.string.library_quickmenu_add_to_grid, GameOptionIcon.HOME_GRID))
    }
    if (context.hasSiblingGroup) {
        add(row(GameOptionId.ACTIVE_VARIANT, group, R.string.library_quickmenu_active_variant, GameOptionIcon.ACTIVE_VARIANT))
    }
    if (details != null) {
        add(row(GameOptionId.ARTWORK, group, R.string.gamedetail_more_options_artwork, GameOptionIcon.ARTWORK))
        if (details.offersPattern) {
            add(row(GameOptionId.PATTERN, group, R.string.gamedetail_more_options_pattern, GameOptionIcon.PATTERN))
        }
        if (game.isAndroidApp && !game.isRommGame) {
            add(row(GameOptionId.RENAME, group, R.string.gamedetail_more_options_rename, GameOptionIcon.RENAME))
        }
        if (details.hasMusic) {
            add(row(GameOptionId.PLAY_MUSIC, group, R.string.music_stats_game_action, GameOptionIcon.MUSIC))
        }
        if (game.isSteamGame) {
            add(
                GameOptionRow(
                    id = GameOptionId.CHANGE_STEAM_LAUNCHER,
                    group = group,
                    label = GameOptionText(R.string.gamedetail_more_options_change_launcher),
                    icon = GameOptionIcon.LAUNCHER,
                    value = details.steamLauncherName?.let { GameOptionText(text = it) }
                        ?: GameOptionText(R.string.gamedetail_steam_launcher_auto)
                )
            )
        }
        if (details.offersPerGameSettings) {
            add(row(GameOptionId.PER_GAME_SETTINGS, group, R.string.gamedetail_menu_per_game_settings, GameOptionIcon.PER_GAME_SETTINGS))
        }
        if (game.isEmulated) {
            add(row(GameOptionId.SPEEDRUN_SPLITS, group, R.string.gamedetail_more_options_speedrun_splits, GameOptionIcon.SPEEDRUN))
        }
    }
    if (context.host == GameOptionsHost.QUICK_MENU && context.offersNotInterested) {
        add(row(GameOptionId.NOT_INTERESTED, group, R.string.ui_quick_menu_actions_not_interested, GameOptionIcon.NOT_INTERESTED))
    }
}

private val GameOptionsGame.tracksProgress: Boolean get() = isRommGame || isAndroidApp

private fun gameDataRows(context: GameOptionsContext): List<GameOptionRow> = buildList {
    if (context.host == GameOptionsHost.QUICK_MENU && !context.offersRefreshData) return@buildList
    val game = context.game
    val details = context.details
    val group = GameOptionGroup.GAME_DATA
    if (details != null && details.usesTitleId && game.isEmulated) {
        add(
            GameOptionRow(
                id = GameOptionId.TITLE_ID,
                group = group,
                label = GameOptionText(R.string.gamedetail_more_options_title_id),
                icon = GameOptionIcon.TITLE_ID,
                value = details.titleId?.let { GameOptionText(text = it) }
                    ?: GameOptionText(R.string.gamedetail_more_options_title_id_missing)
            )
        )
    }
    if (details != null && details.hasFiles && game.isDownloaded) {
        add(row(GameOptionId.FILES, group, R.string.gamedetail_more_options_files, GameOptionIcon.FILES))
    }
    if (game.tracksProgress) {
        add(row(GameOptionId.REFRESH_DATA, group, R.string.library_quickmenu_refresh_data, GameOptionIcon.REFRESH))
    }
    if (context.resync != GameOptionsResync.NONE && details == null) {
        add(
            GameOptionRow(
                id = GameOptionId.RESYNC_PLATFORM,
                group = group,
                label = GameOptionText(R.string.library_quickmenu_resync_platform),
                icon = GameOptionIcon.RESYNC,
                disabledReasonRes = R.string.library_quickmenu_resync_platform_offline
                    .takeIf { context.resync == GameOptionsResync.OFFLINE }
            )
        )
    }
    if (details != null && details.isLocalOnly) {
        add(row(GameOptionId.MATCH_GAME, group, R.string.gamedetail_more_options_match_game, GameOptionIcon.MATCH))
    }
}

private fun removeRows(context: GameOptionsContext): List<GameOptionRow> = buildList {
    val group = GameOptionGroup.REMOVE
    if (context.offersRemoveFromCollection) {
        add(
            row(
                GameOptionId.REMOVE_FROM_COLLECTION,
                group,
                R.string.game_options_remove_from_collection,
                GameOptionIcon.REMOVE_FROM_COLLECTION,
                isDanger = true
            )
        )
    }
    if (context.host == GameOptionsHost.QUICK_MENU) return@buildList
    val game = context.game
    context.delete?.let { add(deleteRow(it)) }
    if (game.canRemoveOriginal) {
        add(
            row(
                GameOptionId.REMOVE_ORIGINAL,
                group,
                R.string.library_quickmenu_remove_original,
                GameOptionIcon.REMOVE_ORIGINAL,
                isDanger = true
            )
        )
    }
    if (context.host == GameOptionsHost.HOME && game.isAndroidApp) {
        add(
            row(
                GameOptionId.REMOVE_FROM_HOME,
                group,
                R.string.home_quick_actions_remove_from_home,
                GameOptionIcon.REMOVE_FROM_HOME,
                isDanger = true
            )
        )
    }
    if (game.canRemoveFromLibrary) {
        add(
            row(
                GameOptionId.REMOVE_FROM_LIBRARY,
                group,
                R.string.library_quickmenu_remove_from_library,
                GameOptionIcon.REMOVE_FROM_LIBRARY,
                isDanger = true
            )
        )
    }
    add(
        if (game.isHidden) {
            row(GameOptionId.SHOW, group, R.string.library_quickmenu_show, GameOptionIcon.SHOW)
        } else {
            row(GameOptionId.HIDE, group, R.string.library_quickmenu_hide, GameOptionIcon.HIDE, isDanger = true)
        }
    )
}

private fun deleteRow(delete: GameOptionsDelete): GameOptionRow {
    val group = GameOptionGroup.REMOVE
    return when (delete.kind) {
        GameDeleteKind.DELETE_DOWNLOAD ->
            row(GameOptionId.DELETE, group, R.string.library_quickmenu_delete_download, GameOptionIcon.DELETE, isDanger = true)
        GameDeleteKind.DELETE_GAME ->
            row(GameOptionId.DELETE, group, R.string.library_quickmenu_delete_local_game, GameOptionIcon.DELETE, isDanger = true)
        GameDeleteKind.UNINSTALL ->
            row(GameOptionId.DELETE, group, R.string.library_quickmenu_uninstall, GameOptionIcon.DELETE, isDanger = true)
        GameDeleteKind.UNLINK_LAUNCHER -> GameOptionRow(
            id = GameOptionId.DELETE,
            group = group,
            label = GameOptionText(
                res = R.string.gamedetail_more_options_unlink_from_launcher,
                text = delete.launcherName,
                textRes = R.string.gamedetail_more_options_unlink_launcher_fallback
                    .takeIf { delete.launcherName == null }
            ),
            icon = GameOptionIcon.UNLINK
        )
    }
}
