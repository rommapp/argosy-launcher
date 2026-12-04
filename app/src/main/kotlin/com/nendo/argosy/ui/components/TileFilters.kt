package com.nendo.argosy.ui.components

import androidx.annotation.StringRes
import com.nendo.argosy.R
import com.nendo.argosy.data.model.ActiveSort
import com.nendo.argosy.data.model.SortOption
import com.nendo.argosy.data.model.SourceFilter
import com.nendo.argosy.domain.model.FeatureTileKind
import com.nendo.argosy.domain.model.HomeTileTargetRef
import com.nendo.argosy.domain.model.LibraryLinkFilters
import com.nendo.argosy.domain.model.PlayerCountBucket
import com.nendo.argosy.domain.model.RaProgressFilter
import com.nendo.argosy.domain.model.RandomTileFilters

/**
 * The release year ranges an auto-folder rule offers. The bounds are what gets stored.
 */
enum class ReleaseYearPreset(val from: Int?, val to: Int?) {
    ANY(null, null),
    BEFORE_1990(null, 1989),
    YEARS_1990S(1990, 1999),
    YEARS_2000S(2000, 2009),
    YEARS_2010S(2010, 2019),
    SINCE_2020(2020, null);

    @get:StringRes
    val labelRes: Int
        get() = when (this) {
            ANY -> R.string.ui_feature_setup_year_any
            BEFORE_1990 -> R.string.ui_feature_setup_year_before_1990
            YEARS_1990S -> R.string.ui_feature_setup_year_1990s
            YEARS_2000S -> R.string.ui_feature_setup_year_2000s
            YEARS_2010S -> R.string.ui_feature_setup_year_2010s
            SINCE_2020 -> R.string.ui_feature_setup_year_since_2020
        }

    companion object {
        fun of(filters: LibraryLinkFilters): ReleaseYearPreset? =
            entries.find { it.from == filters.releaseYearFrom && it.to == filters.releaseYearTo }
    }
}

/**
 * The windows the recently added card steps through, in days; null is no limit.
 */
val RECENTLY_ADDED_DAYS: List<Int?> = listOf(null, 7, 30, 90)

/**
 * A platform a tile can be limited to. The id is what gets stored; [label] names it in the row
 * that offers it and [shortLabel] on the tile, where several names share one cell.
 */
/**
 * A choice in a tile's setup. For a platform, [memberIds] are the platform rows the choice stands
 * for, [id] among them.
 */
data class FeatureSetupOption(
    val id: Long,
    val label: String,
    val shortLabel: String = label,
    val memberIds: Set<Long> = setOf(id)
)

/**
 * [keys] with each stored platform id replaced by the id of the option standing for its row, so a
 * tile saved against any row of a platform shows that platform ticked.
 */
fun List<FeatureSetupOption>.standingPlatformKeys(keys: Set<String>): Set<String> =
    keys.mapTo(LinkedHashSet()) { key ->
        key.toLongOrNull()?.let { id -> firstOrNull { id in it.memberIds }?.id?.toString() } ?: key
    }

data class FeatureFilterOptions(
    val platforms: List<FeatureSetupOption>,
    val genres: List<String>,
    val series: List<String> = emptyList(),
    val developers: List<String> = emptyList()
)

/**
 * One filter a tile can be tuned by at the Tile level. Each becomes one card; the multi-select ones
 * open the full-screen picker with checkboxes.
 */
enum class TileFilterRow(@StringRes val labelRes: Int) {
    SOURCE(R.string.ui_feature_setup_source),
    PLATFORMS(R.string.ui_feature_setup_platforms),
    GENRES(R.string.ui_feature_setup_genres),
    SERIES(R.string.ui_feature_setup_series),
    DEVELOPERS(R.string.ui_feature_setup_developers),
    PLAYERS(R.string.ui_feature_setup_players),
    SORT(R.string.ui_feature_setup_sort),
    SORT_ORDER(R.string.home_editor_card_order),
    RELEASE_YEAR(R.string.ui_feature_setup_release_year),
    PLAY_STATUS(R.string.ui_feature_setup_play_status),
    RECENTLY_ADDED(R.string.ui_feature_setup_recently_added),
    RA_PROGRESS(R.string.ui_feature_setup_ra_progress),
    DOWNLOADED_ONLY(R.string.ui_feature_setup_downloaded_only),
    NEVER_PLAYED(R.string.ui_feature_setup_never_played);

    val isMultiSelect: Boolean
        get() = this == PLATFORMS || this == GENRES || this == SERIES || this == DEVELOPERS ||
            this == PLAY_STATUS
}

/**
 * The filters [target] is tuned by, in card order. A library link offers the library's own
 * categories, a random game tile what it may pick from, and an auto-folder's rule the library's
 * categories plus the ones only a folder applies. Every other target has none.
 */
fun tileFilterRows(target: HomeTileTargetRef): List<TileFilterRow> = when {
    target is HomeTileTargetRef.Folder && target.rule != null -> listOf(
        TileFilterRow.SOURCE,
        TileFilterRow.PLATFORMS,
        TileFilterRow.GENRES,
        TileFilterRow.SERIES,
        TileFilterRow.DEVELOPERS,
        TileFilterRow.PLAYERS,
        TileFilterRow.RELEASE_YEAR,
        TileFilterRow.PLAY_STATUS,
        TileFilterRow.RECENTLY_ADDED,
        TileFilterRow.RA_PROGRESS
    )
    target is HomeTileTargetRef.Feature && target.kind == FeatureTileKind.LIBRARY_LINK -> listOf(
        TileFilterRow.SOURCE,
        TileFilterRow.PLATFORMS,
        TileFilterRow.GENRES,
        TileFilterRow.SERIES,
        TileFilterRow.PLAYERS,
        TileFilterRow.SORT,
        TileFilterRow.SORT_ORDER
    )
    target is HomeTileTargetRef.Feature && target.kind == FeatureTileKind.RANDOM_GAME -> listOf(
        TileFilterRow.DOWNLOADED_ONLY,
        TileFilterRow.NEVER_PLAYED,
        TileFilterRow.PLATFORMS,
        TileFilterRow.GENRES
    )
    else -> emptyList()
}

/**
 * The library filters [this] stores: an auto-folder's rule or a library link's filters.
 */
val HomeTileTargetRef.linkFilters: LibraryLinkFilters?
    get() = when (this) {
        is HomeTileTargetRef.Folder -> rule
        is HomeTileTargetRef.Feature -> if (kind == FeatureTileKind.LIBRARY_LINK) libraryLink ?: LibraryLinkFilters() else null
        else -> null
    }

val HomeTileTargetRef.randomFilters: RandomTileFilters?
    get() = (this as? HomeTileTargetRef.Feature)?.takeIf { it.kind == FeatureTileKind.RANDOM_GAME }?.filters

fun HomeTileTargetRef.withLinkFilters(filters: LibraryLinkFilters): HomeTileTargetRef = when (this) {
    is HomeTileTargetRef.Folder -> if (rule == null) this else copy(rule = filters)
    is HomeTileTargetRef.Feature -> if (kind == FeatureTileKind.LIBRARY_LINK) copy(libraryLink = filters) else this
    else -> this
}

fun HomeTileTargetRef.withRandomFilters(filters: RandomTileFilters): HomeTileTargetRef =
    if (this is HomeTileTargetRef.Feature && kind == FeatureTileKind.RANDOM_GAME) copy(filters = filters) else this

/**
 * The keys [row] has chosen on [target], as the multi-select picker stores them.
 */
fun selectedFilterKeys(target: HomeTileTargetRef, row: TileFilterRow): Set<String> {
    val link = target.linkFilters
    val random = target.randomFilters
    return when (row) {
        TileFilterRow.PLATFORMS ->
            (link?.platformIds ?: random?.platformIds).orEmpty().map { it.toString() }.toSet()
        TileFilterRow.GENRES -> link?.genres ?: random?.genres.orEmpty()
        TileFilterRow.SERIES -> link?.series.orEmpty()
        TileFilterRow.DEVELOPERS -> link?.developers.orEmpty()
        TileFilterRow.PLAY_STATUS -> link?.playStatuses.orEmpty()
        else -> emptySet()
    }
}

/**
 * [target] with the multi-select [row] set to [keys].
 */
fun withFilterKeys(target: HomeTileTargetRef, row: TileFilterRow, keys: Set<String>): HomeTileTargetRef {
    val link = target.linkFilters
    if (link != null) {
        return target.withLinkFilters(
            when (row) {
                TileFilterRow.PLATFORMS -> link.copy(platformIds = keys.mapNotNull { it.toLongOrNull() }.toSet())
                TileFilterRow.GENRES -> link.copy(genres = keys)
                TileFilterRow.SERIES -> link.copy(series = keys)
                TileFilterRow.DEVELOPERS -> link.copy(developers = keys)
                TileFilterRow.PLAY_STATUS -> link.copy(playStatuses = keys)
                else -> link
            }
        )
    }
    val random = target.randomFilters ?: return target
    return target.withRandomFilters(
        when (row) {
            TileFilterRow.PLATFORMS -> random.copy(platformIds = keys.mapNotNull { it.toLongOrNull() }.toSet())
            TileFilterRow.GENRES -> random.copy(genres = keys)
            else -> random
        }
    )
}

val PLAYER_CHOICES: List<PlayerCountBucket?> = listOf<PlayerCountBucket?>(null) + PlayerCountBucket.entries

val RA_PROGRESS_CHOICES: List<RaProgressFilter?> = listOf<RaProgressFilter?>(null) + RaProgressFilter.entries

/**
 * The position of [target]'s value for the single-choice [row] among that row's options.
 */
fun filterChoiceIndex(target: HomeTileTargetRef, row: TileFilterRow): Int {
    val link = target.linkFilters ?: return 0
    return when (row) {
        TileFilterRow.SOURCE -> link.source.ordinal
        TileFilterRow.PLAYERS -> PLAYER_CHOICES.indexOf(link.players)
        TileFilterRow.SORT -> link.sort.option.ordinal
        TileFilterRow.SORT_ORDER -> if (link.sort.descending) 1 else 0
        TileFilterRow.RELEASE_YEAR -> (ReleaseYearPreset.of(link) ?: ReleaseYearPreset.ANY).ordinal
        TileFilterRow.RECENTLY_ADDED -> RECENTLY_ADDED_DAYS.indexOf(link.addedWithinDays)
        TileFilterRow.RA_PROGRESS -> RA_PROGRESS_CHOICES.indexOf(link.raProgress)
        else -> 0
    }.coerceAtLeast(0)
}

/**
 * [target] with the single-choice [row] set to option [index]; unchanged for an index out of range.
 */
fun withFilterChoice(target: HomeTileTargetRef, row: TileFilterRow, index: Int): HomeTileTargetRef {
    val link = target.linkFilters ?: return target
    val next = when (row) {
        TileFilterRow.SOURCE -> SourceFilter.entries.getOrNull(index)?.let { link.copy(source = it) }
        TileFilterRow.PLAYERS -> PLAYER_CHOICES.getOrElse(index) { link.players }.let { link.copy(players = it) }
        TileFilterRow.SORT -> SortOption.entries.getOrNull(index)?.let {
            link.copy(sort = ActiveSort(option = it, descending = it.defaultDescending))
        }
        TileFilterRow.SORT_ORDER -> link.copy(sort = link.sort.copy(descending = index == 1))
        TileFilterRow.RELEASE_YEAR -> ReleaseYearPreset.entries.getOrNull(index)?.let {
            link.copy(releaseYearFrom = it.from, releaseYearTo = it.to)
        }
        TileFilterRow.RECENTLY_ADDED -> if (index in RECENTLY_ADDED_DAYS.indices) {
            link.copy(addedWithinDays = RECENTLY_ADDED_DAYS[index])
        } else {
            null
        }
        TileFilterRow.RA_PROGRESS -> RA_PROGRESS_CHOICES.getOrElse(index) { link.raProgress }.let {
            link.copy(raProgress = it)
        }
        else -> null
    } ?: return target
    return target.withLinkFilters(next)
}

fun filterToggleOn(target: HomeTileTargetRef, row: TileFilterRow): Boolean {
    val random = target.randomFilters ?: return false
    return when (row) {
        TileFilterRow.DOWNLOADED_ONLY -> random.downloadedOnly
        TileFilterRow.NEVER_PLAYED -> random.neverPlayed
        else -> false
    }
}

fun withFilterToggle(target: HomeTileTargetRef, row: TileFilterRow, on: Boolean): HomeTileTargetRef {
    val random = target.randomFilters ?: return target
    return when (row) {
        TileFilterRow.DOWNLOADED_ONLY -> target.withRandomFilters(random.copy(downloadedOnly = on))
        TileFilterRow.NEVER_PLAYED -> target.withRandomFilters(random.copy(neverPlayed = on))
        else -> target
    }
}

/**
 * One row of the multi-select filter picker. [key] is what gets stored; a row names itself with
 * either [label] or [labelRes].
 */
data class FilterOption(
    val key: String,
    val label: String = "",
    @StringRes val labelRes: Int? = null
)

/**
 * The multi-select filter picker for [row] of tile [tileId]. [selected] holds the ticks made while
 * it is open; nothing is stored until Done.
 */
data class FilterPickerState(
    val tileId: Long,
    val row: TileFilterRow,
    val options: List<FilterOption> = emptyList(),
    val selected: Set<String> = emptySet(),
    val focusIndex: Int = 0,
    val isLoading: Boolean = true
) {
    /**
     * Rows the cursor reaches: Done first, then every option.
     */
    val rowCount: Int
        get() = options.size + 1

    val isDoneFocused: Boolean
        get() = focusIndex == 0

    fun optionAt(index: Int): FilterOption? = options.getOrNull(index - 1)

    @get:StringRes
    val titleRes: Int
        get() = when (row) {
            TileFilterRow.PLATFORMS -> R.string.ui_feature_setup_step_platforms
            TileFilterRow.GENRES -> R.string.ui_feature_setup_step_genres
            TileFilterRow.SERIES -> R.string.ui_feature_setup_step_series
            TileFilterRow.DEVELOPERS -> R.string.ui_feature_setup_step_developers
            else -> R.string.ui_feature_setup_step_play_status
        }
}
