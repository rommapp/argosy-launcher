package com.nendo.argosy.ui.screens.library

import android.content.Context
import android.content.Intent
import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Folder
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.nendo.argosy.R
import com.nendo.argosy.data.model.ActiveSort
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.model.SortOption
import com.nendo.argosy.data.model.SourceFilter
import com.nendo.argosy.data.preferences.GameConfirmAction
import com.nendo.argosy.data.preferences.GridDensity
import com.nendo.argosy.data.preferences.LibraryLayout
import com.nendo.argosy.data.preferences.LibraryListStyle
import com.nendo.argosy.data.social.FriendActivity
import com.nendo.argosy.domain.model.PlayerCountBucket
import com.nendo.argosy.domain.model.SaveListState
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.ui.components.ListReorder
import com.nendo.argosy.ui.components.activeFilterSummary
import com.nendo.argosy.ui.gamesview.GAMES_VIEW_MIN_JUMP_LABELS
import com.nendo.argosy.ui.gamesview.GamesViewDensity
import com.nendo.argosy.ui.gamesview.GamesViewDetails
import com.nendo.argosy.ui.gamesview.GamesViewFocus
import com.nendo.argosy.ui.gamesview.GamesViewLayout
import com.nendo.argosy.ui.gamesview.GamesViewRegion
import com.nendo.argosy.ui.gamesview.GamesViewSettings
import com.nendo.argosy.ui.screens.common.DiscPickerState
import com.nendo.argosy.ui.screens.common.SyncOverlayState
import com.nendo.argosy.ui.screens.gamedetail.CollectionItemUi
import com.nendo.argosy.ui.screens.home.HomePlatformUi

internal const val DEFAULT_GRID_COLUMNS = 5

enum class FilterCategory(@StringRes val labelRes: Int) {
    SORT(R.string.library_filter_category_sort),
    SEARCH(R.string.library_filter_category_search),
    SOURCE(R.string.library_filter_category_source),
    PLATFORM(R.string.library_filter_category_platform),
    GENRE(R.string.library_filter_category_genre),
    REGION(R.string.library_filter_category_region),
    PLAYERS(R.string.library_filter_category_players),
    SERIES(R.string.library_filter_category_series)
}

/**
 * One filter category that is on: its category, the label or text that names its value, and how
 * many selections it holds.
 */
data class ActiveFilterEntry(
    val category: FilterCategory,
    @StringRes val labelRes: Int? = null,
    val text: String? = null,
    val count: Int = 1
)

/**
 * A platform a filter is limited to. A game matches when its platform is one of [memberIds].
 * [label] names it on a chip and is never compared.
 */
data class PlatformRef(val id: Long, val label: String, val memberIds: Set<Long> = setOf(id))

data class ActiveFilters(
    val searchQuery: String = "",
    val source: SourceFilter = SourceFilter.ALL,
    val platforms: Set<PlatformRef> = emptySet(),
    val genres: Set<String> = emptySet(),
    val regions: Set<String> = emptySet(),
    val players: PlayerCountBucket? = null,
    val series: Set<String> = emptySet(),
    val sort: ActiveSort = ActiveSort()
) {
    val entries: List<ActiveFilterEntry>
        get() = listOfNotNull(
            sort.option.takeIf { it != SortOption.TITLE }
                ?.let { ActiveFilterEntry(FilterCategory.SORT, labelRes = it.labelRes) },
            searchQuery.takeIf { it.isNotEmpty() }
                ?.let { ActiveFilterEntry(FilterCategory.SEARCH, text = it) },
            source.takeIf { it != SourceFilter.ALL }
                ?.let { ActiveFilterEntry(FilterCategory.SOURCE, labelRes = it.labelRes) },
            platforms.firstOrNull()?.let {
                ActiveFilterEntry(FilterCategory.PLATFORM, text = it.label, count = platforms.size)
            },
            multiSelectEntry(FilterCategory.GENRE, genres),
            multiSelectEntry(FilterCategory.REGION, regions),
            players?.let { ActiveFilterEntry(FilterCategory.PLAYERS, labelRes = it.labelRes) },
            multiSelectEntry(FilterCategory.SERIES, series)
        )

    val activeCount: Int
        get() = entries.sumOf { it.count }

    fun isActive(category: FilterCategory): Boolean = entries.any { it.category == category }

    fun summary(context: Context): String =
        chips.activeFilterSummary(context, R.plurals.library_filter_active_count)
            ?: context.getString(R.string.source_filter_all)

    private fun multiSelectEntry(category: FilterCategory, values: Set<String>): ActiveFilterEntry? =
        values.firstOrNull()?.let { ActiveFilterEntry(category, text = it, count = values.size) }
}

data class FilterOptions(
    val platforms: List<PlatformRef> = emptyList(),
    val genres: List<String> = emptyList(),
    val regions: List<String> = emptyList(),
    val series: List<String> = emptyList()
)

enum class FocusMove {
    UP, DOWN, LEFT, RIGHT
}

/**
 * What the library is showing. [PLATFORM_GRID] is the landing; arriving with a platform, a source
 * or a configured default goes straight to [GAMES].
 */
enum class LibraryView {
    PLATFORM_GRID, GAMES
}

sealed interface LibraryGridItem {
    data class Header(val label: String, val sidebarLabel: String = label) : LibraryGridItem
    data class Game(val game: LibraryGameUi, val gameIndex: Int) : LibraryGridItem
}

data class LibraryGameUi(
    val id: Long,
    val title: String,
    val sortTitle: String,
    val platformId: Long,
    val platformSlug: String,
    val platformDisplayName: String,
    val coverPath: String?,
    val boxSpinePath: String? = null,
    val box3dPath: String? = null,
    val gradientColors: Pair<Color, Color>? = null,
    val source: GameSource,
    val isFavorite: Boolean,
    val isDownloaded: Boolean,
    val playableWithoutFile: Boolean = false,
    val canRemoveOriginal: Boolean = false,
    val isRommGame: Boolean,
    val canRemoveFromLibrary: Boolean = false,
    val isAndroidApp: Boolean,
    val emulatorName: String?,
    val needsInstall: Boolean = false,
    val isHidden: Boolean = false,
    val listDetails: com.nendo.argosy.ui.common.GameListDetails
) {
    val hasLocalFile: Boolean get() = isDownloaded && !playableWithoutFile

    val sourceIcon: ImageVector?
        get() = when (source) {
            GameSource.LOCAL_ONLY -> Icons.Default.Folder
            GameSource.ROMM_SYNCED -> Icons.Default.CheckCircle
            GameSource.ROMM_REMOTE -> null
            GameSource.STEAM -> Icons.Default.Cloud
            GameSource.ANDROID_APP -> null
            GameSource.GAMENATIVE, GameSource.DROIDDECK -> Icons.Default.Cloud
        }
}

data class LibraryUiState(
    val view: LibraryView = LibraryView.PLATFORM_GRID,
    val platformCells: List<LibraryCellUi> = emptyList(),
    val platformGridFocusedIndex: Int = 0,
    val platformReorder: ListReorder<LibraryCellUi>? = null,
    val canReturnToPlatformGrid: Boolean = false,
    val platforms: List<HomePlatformUi> = emptyList(),
    val currentPlatformIndex: Int = -1,
    val games: List<LibraryGameUi> = emptyList(),
    val focusedIndex: Int = 0,
    val lastFocusMove: FocusMove? = null,
    val showFilterMenu: Boolean = false,
    val showQuickMenu: Boolean = false,
    val quickMenuHasSiblingGroup: Boolean = false,
    val quickMenuRunning: com.nendo.argosy.ui.common.RunningGameUi? = null,
    val quickMenuMoveTargets: List<com.nendo.argosy.ui.screens.running.RunningMoveTarget> = emptyList(),
    val quickMenuStream: com.nendo.argosy.ui.screens.stream.StreamOffer? = null,
    val quickMenuConfirmAction: GameConfirmAction = GameConfirmAction.PLAY,
    val isCustomGridHome: Boolean = false,
    val gridDensity: GridDensity = GridDensity.NORMAL,
    val libraryLayout: LibraryLayout = LibraryLayout.GRID,
    val libraryListStyle: LibraryListStyle = LibraryListStyle.RELAXED,
    val boxArt3d: Boolean = false,
    val showTitles: Boolean = false,
    val showDetailsPane: Boolean = true,
    val saveStates: Map<Long, SaveListState> = emptyMap(),
    val friendsActivity: Map<Int, List<FriendActivity>> = emptyMap(),
    val isLoading: Boolean = true,
    val activeFilters: ActiveFilters = ActiveFilters(),
    val filterOptions: FilterOptions = FilterOptions(),
    val filterCategoryIndex: Int = 0,
    val filterOptionIndex: Int = 0,
    val filterInOptions: Boolean = false,
    val filterOnClearAll: Boolean = false,
    val syncOverlayState: SyncOverlayState? = null,
    val discPickerState: DiscPickerState? = null,
    val discPickerFocusIndex: Int = 0,
    val variantPickerState: com.nendo.argosy.ui.screens.common.VariantPickerState? = null,
    val variantPickerFocusIndex: Int = 0,
    val memcardPickerState: com.nendo.argosy.ui.screens.common.MemcardPickerState? = null,
    val memcardPickerFocusIndex: Int = 0,
    val isTouchMode: Boolean = false,
    val hasSelectedGame: Boolean = false,
    val gridColumns: Int = DEFAULT_GRID_COLUMNS,
    val landingColumns: Int = DEFAULT_GRID_COLUMNS,
    val recentSearches: List<String> = emptyList(),
    val repairedCoverPaths: Map<Long, String> = emptyMap(),
    val showAddToCollectionModal: Boolean = false,
    val collectionGameId: Long? = null,
    val collections: List<CollectionItemUi> = emptyList(),
    val collectionModalFocusIndex: Int = 0,
    val showCreateCollectionDialog: Boolean = false,
    val gridItems: List<LibraryGridItem> = emptyList(),
    val sectionLabels: List<String> = emptyList(),
    val currentSectionLabel: String = "",
    val sectionJumpTrigger: Int = 0,
    val gamesFocus: GamesViewFocus = GamesViewFocus(),
    val showSetSwitcher: Boolean = false,
    val setSwitcherFocusIndex: Int = 0,
    val focusedDetails: GamesViewDetails? = null,
    val hiddenGameCount: Int = 0
) {
    val showsJumpList: Boolean
        get() = sectionLabels.size >= GAMES_VIEW_MIN_JUMP_LABELS

    val isJumpListFocused: Boolean
        get() = gamesFocus.region == GamesViewRegion.JUMP_LIST

    val jumpListFocusedLabel: String?
        get() = gamesFocus.jumpIndex.takeIf { isJumpListFocused }?.let { sectionLabels.getOrNull(it) }

    val isPlatformGrid: Boolean
        get() = view == LibraryView.PLATFORM_GRID

    val isReorderingPlatforms: Boolean
        get() = platformReorder != null

    val focusedPlatformCell: LibraryCellUi?
        get() = platformCells.getOrNull(platformGridFocusedIndex)?.takeIf { it.isPlatform }

    val platformGridColumns: Int
        get() = landingColumns.coerceAtLeast(1)

    /**
     * Nothing to land on: no platform row, no media library, and nothing in the library as a
     * whole. All Games alone still counts as a destination.
     */
    val platformGridIsEmpty: Boolean
        get() = platformCells.none { !it.isAllGames } &&
            platformCells.sumOf { it.itemCount } == 0

    val platformCellCount: Int
        get() = platformCells.count { it.isPlatform }

    val mediaCellCount: Int
        get() = platformCells.count { it.isMedia }

    val isListLayout: Boolean
        get() = libraryLayout == LibraryLayout.LIST

    val columnsCount: Int
        get() = if (isListLayout) 1 else gridColumns.coerceAtLeast(1)

    val currentPlatform: HomePlatformUi?
        get() = if (currentPlatformIndex >= 0) platforms.getOrNull(currentPlatformIndex) else null

    val focusedGame: LibraryGameUi?
        get() = games.getOrNull(focusedIndex)

    val viewSettings: GamesViewSettings
        get() = GamesViewSettings(
            layout = if (isListLayout) GamesViewLayout.LIST else GamesViewLayout.GRID,
            density = gridDensity.toGamesViewDensity(),
            showTitles = showTitles,
            showPane = showDetailsPane,
            boxArt3d = boxArt3d
        )

    val filterPanel: FilterPanelState
        get() = FilterPanelState(
            activeFilters = activeFilters,
            filterOptions = filterOptions,
            categoryIndex = filterCategoryIndex,
            optionIndex = filterOptionIndex,
            recentSearches = recentSearches,
            hiddenGameCount = hiddenGameCount,
            inOptions = filterInOptions,
            onClearAll = filterOnClearAll
        )

    val currentFilterCategory: FilterCategory
        get() = filterPanel.currentFilterCategory

    val hasOverlay: Boolean
        get() = showAddToCollectionModal || showFilterMenu || showQuickMenu || showSetSwitcher
}

fun GridDensity.toGamesViewDensity(): GamesViewDensity = when (this) {
    GridDensity.SPACIOUS -> GamesViewDensity.LARGE
    GridDensity.NORMAL -> GamesViewDensity.MEDIUM
    GridDensity.COMPACT -> GamesViewDensity.SMALL
}

fun GamesViewDensity.toGridDensity(): GridDensity = when (this) {
    GamesViewDensity.LARGE -> GridDensity.SPACIOUS
    GamesViewDensity.MEDIUM -> GridDensity.NORMAL
    GamesViewDensity.SMALL -> GridDensity.COMPACT
}

sealed class LibraryEvent {
    data class LaunchIntent(val intent: Intent) : LibraryEvent()
    data object OpenSearchKeyboard : LibraryEvent()
}
