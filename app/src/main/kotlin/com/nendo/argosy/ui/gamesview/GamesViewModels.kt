package com.nendo.argosy.ui.gamesview

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.nendo.argosy.domain.model.SaveListState
import com.nendo.argosy.ui.common.GameListDetails
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.screens.home.GameDownloadIndicator
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

enum class GamesViewLayout { GRID, LIST }

enum class GamesViewDensity { LARGE, MEDIUM, SMALL }

enum class GamesViewScroll { VERTICAL, HORIZONTAL }

/**
 * How many games of a set a host shows. [limit] is null for the whole set.
 */
enum class GamesViewCount(val limit: Int?) {
    FIVE(5),
    TEN(10),
    TWENTY(20),
    THIRTY(30),
    FORTY(40),
    ALL(null)
}

/**
 * A host's own copy of the games view choices. The Library and Home each hold one and write it
 * apart from the other. [scroll] turns the grid sideways, and [count] is applied by the host,
 * which hands the view the games it already cut down.
 */
data class GamesViewSettings(
    val layout: GamesViewLayout = GamesViewLayout.GRID,
    val density: GamesViewDensity = GamesViewDensity.MEDIUM,
    val showTitles: Boolean = false,
    val showPane: Boolean = true,
    val boxArt3d: Boolean = false,
    val scroll: GamesViewScroll = GamesViewScroll.VERTICAL,
    val count: GamesViewCount = GamesViewCount.ALL
) {
    val isList: Boolean get() = layout == GamesViewLayout.LIST

    val isHorizontal: Boolean get() = !isList && scroll == GamesViewScroll.HORIZONTAL
}

data class GamesViewGame(
    val id: Long,
    val title: String,
    val platformId: Long,
    val platformSlug: String,
    val platformName: String,
    val coverPath: String?,
    val boxSpinePath: String? = null,
    val box3dPath: String? = null,
    val gradientColors: Pair<Color, Color>? = null,
    val isFavorite: Boolean = false,
    val isDownloaded: Boolean = false,
    val playableWithoutFile: Boolean = false,
    val isRommGame: Boolean = false,
    val needsInstall: Boolean = false,
    val details: GameListDetails = GameListDetails()
)

/**
 * One entry of the games view's reading order. [Header.jumpLabel] is the short label the jump
 * list shows for the group, and [Game.gameIndex] is the game's place among the games alone.
 */
sealed interface GamesViewItem {
    data class Header(val label: String, val jumpLabel: String = label) : GamesViewItem
    data class Game(val game: GamesViewGame, val gameIndex: Int) : GamesViewItem
}

/**
 * A labelled button a host adds to its header for actions on the whole set, drawn before View.
 */
data class GamesViewHeaderAction(val label: String, val icon: ImageVector)

/**
 * The header of a set. [facts] is the line under the set name and [chips] the filters in effect.
 * [platformSlug] is null for a set with no platform icon. [hasViewButton] is false on a host whose
 * choices open from elsewhere, as Home's do from the Options menu. [filters] is null on a host
 * without Search and Filter buttons.
 */
data class GamesViewHeaderUi(
    val title: String,
    val facts: String,
    val platformSlug: String? = null,
    val chips: List<String> = emptyList(),
    val hasSwitcher: Boolean = false,
    val hasViewButton: Boolean = true,
    val action: GamesViewHeaderAction? = null,
    val filters: GamesViewHeaderFilters? = null
)

/**
 * What the read-only pane shows of the focused game beyond its [GamesViewGame].
 */
data class GamesViewDetails(
    val gameId: Long,
    val description: String? = null,
    val developer: String? = null,
    val players: String? = null,
    val playCount: Int = 0,
    val sizeBytes: Long? = null,
    val saveState: SaveListState? = null,
    val series: String? = null
)

enum class GamesViewRegion { GAMES, JUMP_LIST, SWITCHER, SEARCH_BUTTON, FILTER_BUTTON, ACTION_BUTTON, VIEW_BUTTON }

data class GamesViewFocus(
    val region: GamesViewRegion = GamesViewRegion.GAMES,
    val jumpIndex: Int = 0
) {
    val onGames: Boolean get() = region == GamesViewRegion.GAMES
}

data class GamesViewCellBounds(
    val gameIndex: Int,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
)

/**
 * Everything the games view draws. [header] is null for a host that draws its own, and
 * [paneAllowed] false where another screen shows the game. [fixedColumns] pins a vertical grid,
 * [tileCaptions] puts title and platform under every cover, [paneCover] draws the cover in the
 * pane, and [rowHints] end the focused row of a list.
 */
data class GamesViewState(
    val header: GamesViewHeaderUi?,
    val items: List<GamesViewItem> = emptyList(),
    val jumpLabels: List<String> = emptyList(),
    val currentJumpLabel: String = "",
    val focusedGameIndex: Int = 0,
    val focus: GamesViewFocus = GamesViewFocus(),
    val settings: GamesViewSettings = GamesViewSettings(),
    val details: GamesViewDetails? = null,
    val isLoading: Boolean = false,
    val showFocus: Boolean = true,
    val followFocus: Boolean = true,
    val showPlatformBadge: Boolean = false,
    val scrollTrigger: Int = 0,
    val coverOverrides: Map<Long, String> = emptyMap(),
    val paneAllowed: Boolean = true,
    val fixedColumns: Int? = null,
    val tileCaptions: Boolean = false,
    val paneCover: Boolean = false,
    val rowHints: List<Pair<InputButton, String>> = emptyList()
) {
    val focusedGame: GamesViewGame?
        get() = items.firstNotNullOfOrNull { item ->
            (item as? GamesViewItem.Game)?.takeIf { it.gameIndex == focusedGameIndex }?.game
        }

    val showsPane: Boolean get() = settings.showPane && paneAllowed

    /**
     * This state for a page too narrow for the pane or the focused game's name in the header: a
     * grid that had either names its games under the covers.
     */
    fun namedOnTiles(): GamesViewState = if (settings.isList || !paneAllowed) {
        this
    } else {
        copy(settings = settings.copy(showTitles = settings.showTitles || settings.showPane), paneAllowed = false)
    }
}

/**
 * The games view's callbacks. A host passes a remembered instance.
 */
class GamesViewCallbacks(
    val onGameClick: (Int) -> Unit,
    val onGameLongClick: (Int) -> Unit,
    val onJumpLabelClick: (String) -> Unit,
    val onSwitcherClick: () -> Unit,
    val onViewClick: () -> Unit,
    val onColumnsChange: (Int) -> Unit,
    val onActionClick: () -> Unit = {},
    val onSearchClick: () -> Unit = {},
    val onFilterClick: () -> Unit = {},
    val onBack: (() -> Unit)? = null,
    val onTouchDown: () -> Unit = {},
    val onCoverLoadFailed: ((Long, String) -> Unit)? = null,
    val onMasonryCells: (List<GamesViewCellBounds>) -> Unit = {},
    val downloadIndicatorFor: (Long) -> GameDownloadIndicator = { GameDownloadIndicator.NONE }
)

fun GamesViewDensity.coverWidthDp(): Int = when (this) {
    GamesViewDensity.LARGE -> ComponentDefaults.GamesView.coverWidthLargeDp
    GamesViewDensity.MEDIUM -> ComponentDefaults.GamesView.coverWidthMediumDp
    GamesViewDensity.SMALL -> ComponentDefaults.GamesView.coverWidthSmallDp
}

fun GamesViewDensity.horizontalRows(): Int = when (this) {
    GamesViewDensity.LARGE -> ComponentDefaults.GamesView.horizontalRowsLarge
    GamesViewDensity.MEDIUM -> ComponentDefaults.GamesView.horizontalRowsMedium
    GamesViewDensity.SMALL -> ComponentDefaults.GamesView.horizontalRowsSmall
}

/**
 * How many covers of [coverWidthDp] fit a row [contentWidthDp] wide with [gapDp] between them,
 * never fewer than [minColumns].
 */
fun gamesViewColumns(contentWidthDp: Float, coverWidthDp: Int, gapDp: Int, minColumns: Int): Int {
    val fit = ((contentWidthDp + gapDp) / (coverWidthDp + gapDp)).toInt()
    return fit.coerceAtLeast(minColumns)
}

/**
 * [columns], or as many more as it takes for a whole cover and its title to show in a view
 * [viewHeightDp] tall.
 */
fun gamesViewColumnsShowingCovers(
    columns: Int,
    contentWidthDp: Float,
    viewHeightDp: Float,
    coverAspectRatio: Float
): Int {
    val tokens = ComponentDefaults.GamesView
    return (columns until tokens.maxColumns).firstOrNull { count ->
        val coverWidth = (contentWidthDp - tokens.gridGapDp * (count - 1)) / count
        coverWidth / coverAspectRatio + tokens.tileTitleHeightDp <= viewHeightDp
    } ?: maxOf(columns, tokens.maxColumns)
}

/**
 * Where the item for game [gameIndex] sits in [items], headers included, or -1.
 */
fun gamesViewItemIndex(items: List<GamesViewItem>, gameIndex: Int): Int =
    items.indexOfFirst { it is GamesViewItem.Game && it.gameIndex == gameIndex }
