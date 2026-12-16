package com.nendo.argosy.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import androidx.compose.ui.Modifier
import com.nendo.argosy.domain.model.CarouselDataLevel
import com.nendo.argosy.domain.model.HomeColumnTheme
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.domain.model.GamesLayoutCount
import com.nendo.argosy.domain.model.GamesLayoutDensity
import com.nendo.argosy.domain.model.GamesLayoutMode
import com.nendo.argosy.domain.model.HomeLayoutKind
import com.nendo.argosy.domain.model.HomeLayoutSettings
import com.nendo.argosy.domain.model.HomeScrollAxis
import com.nendo.argosy.ui.primitives.SegmentedControl

/**
 * Every adjustable home field, so a caller routes one exhaustive `when` instead of one per layout.
 *
 * Most entries belong to a single layout and are listed by [homeLayoutFieldsFor]. The rail entries
 * are the exception: they say which rows home offers rather than how one layout draws, so they are
 * listed by [homeRailFields] and a host places them among its own content rows.
 */
enum class HomeLayoutSettingField(val columnTheme: HomeColumnTheme? = null) {
    CAROUSEL_DATA_LEVEL,
    PLATFORM_BADGE,
    CAROUSEL_COUNT,
    GAMES_MODE,
    GAMES_DENSITY,
    SCROLL_AXIS,
    GAMES_COUNT,
    SHOW_TITLES,
    GAMES_PANE,
    COLUMNS_INFO_BAND,
    COLUMNS_COUNT,
    COLUMNS_THEME_CONTINUE(HomeColumnTheme.CONTINUE),
    COLUMNS_THEME_RECOMMENDATIONS(HomeColumnTheme.RECOMMENDATIONS),
    COLUMNS_THEME_PLAY_IT_AGAIN(HomeColumnTheme.PLAY_IT_AGAIN),
    COLUMNS_THEME_ALMOST_THERE(HomeColumnTheme.ALMOST_THERE),
    COLUMNS_THEME_FRIENDS_PLAYING(HomeColumnTheme.FRIENDS_PLAYING),
    COLUMNS_THEME_JUST_ADDED(HomeColumnTheme.JUST_ADDED),
    COLUMNS_THEME_GATHERING_DUST(HomeColumnTheme.GATHERING_DUST),
    COLUMNS_THEME_FAVORITES(HomeColumnTheme.FAVORITES),
    COLUMNS_THEME_PINNED_COLLECTION(HomeColumnTheme.PINNED_COLLECTION),
    COLUMNS_THEME_MOST_PLAYED_GENRE(HomeColumnTheme.MOST_PLAYED_GENRE),
    COLUMNS_PLATFORMS,
    RAIL_RECOMMENDATIONS,
    RAIL_MEDIA_LIBRARIES,
    RAIL_CONTINUE_WATCHING,
    RAIL_NEXT_UP
}

private val COLUMN_THEME_FIELDS: List<HomeLayoutSettingField> =
    HomeLayoutSettingField.entries.filter { it.columnTheme != null }

/**
 * The row toggles, in render order. Kept apart from the per-layout lists because which rows home
 * offers is not a layout setting; the host decides which of them each layout offers.
 */
fun homeRailFields(): List<HomeLayoutSettingField> = listOf(
    HomeLayoutSettingField.RAIL_RECOMMENDATIONS,
    HomeLayoutSettingField.RAIL_MEDIA_LIBRARIES,
    HomeLayoutSettingField.RAIL_CONTINUE_WATCHING,
    HomeLayoutSettingField.RAIL_NEXT_UP
)

private val GAMES_GRID_ONLY_FIELDS: Set<HomeLayoutSettingField> = setOf(
    HomeLayoutSettingField.GAMES_DENSITY,
    HomeLayoutSettingField.SCROLL_AXIS,
    HomeLayoutSettingField.SHOW_TITLES
)

@get:StringRes
val HomeLayoutSettingField.titleRes: Int
    get() = when (this) {
        HomeLayoutSettingField.CAROUSEL_DATA_LEVEL -> R.string.ui_home_layout_carousel_data_level
        HomeLayoutSettingField.PLATFORM_BADGE -> R.string.ui_home_layout_platform_badge
        HomeLayoutSettingField.CAROUSEL_COUNT -> R.string.ui_home_layout_carousel_count
        HomeLayoutSettingField.GAMES_MODE -> R.string.ui_home_layout_games_mode
        HomeLayoutSettingField.GAMES_DENSITY -> R.string.ui_home_layout_games_density
        HomeLayoutSettingField.SCROLL_AXIS -> R.string.ui_home_layout_scroll_axis
        HomeLayoutSettingField.GAMES_COUNT -> R.string.ui_home_layout_games_count
        HomeLayoutSettingField.SHOW_TITLES -> R.string.ui_home_layout_games_titles
        HomeLayoutSettingField.GAMES_PANE -> R.string.ui_home_layout_games_pane
        HomeLayoutSettingField.COLUMNS_INFO_BAND -> R.string.ui_home_layout_columns_info_band
        HomeLayoutSettingField.COLUMNS_COUNT -> R.string.ui_home_layout_columns_games_count
        HomeLayoutSettingField.COLUMNS_THEME_CONTINUE -> R.string.ui_home_layout_columns_theme_continue
        HomeLayoutSettingField.COLUMNS_THEME_RECOMMENDATIONS -> R.string.ui_home_layout_columns_theme_recommendations
        HomeLayoutSettingField.COLUMNS_THEME_PLAY_IT_AGAIN -> R.string.ui_home_layout_columns_theme_play_it_again
        HomeLayoutSettingField.COLUMNS_THEME_ALMOST_THERE -> R.string.ui_home_layout_columns_theme_almost_there
        HomeLayoutSettingField.COLUMNS_THEME_FRIENDS_PLAYING -> R.string.ui_home_layout_columns_theme_friends_playing
        HomeLayoutSettingField.COLUMNS_THEME_JUST_ADDED -> R.string.ui_home_layout_columns_theme_just_added
        HomeLayoutSettingField.COLUMNS_THEME_GATHERING_DUST -> R.string.ui_home_layout_columns_theme_gathering_dust
        HomeLayoutSettingField.COLUMNS_THEME_FAVORITES -> R.string.ui_home_layout_columns_theme_favorites
        HomeLayoutSettingField.COLUMNS_THEME_PINNED_COLLECTION ->
            R.string.ui_home_layout_columns_theme_pinned_collection
        HomeLayoutSettingField.COLUMNS_THEME_MOST_PLAYED_GENRE ->
            R.string.ui_home_layout_columns_theme_most_played_genre
        HomeLayoutSettingField.COLUMNS_PLATFORMS -> R.string.ui_home_layout_columns_platforms
        HomeLayoutSettingField.RAIL_RECOMMENDATIONS -> R.string.ui_home_layout_rail_recommendations
        HomeLayoutSettingField.RAIL_MEDIA_LIBRARIES -> R.string.ui_home_layout_rail_libraries
        HomeLayoutSettingField.RAIL_CONTINUE_WATCHING -> R.string.ui_home_layout_rail_continue_watching
        HomeLayoutSettingField.RAIL_NEXT_UP -> R.string.ui_home_layout_rail_next_up
    }

/**
 * The fields [kind] owns, in render order. The host lays these out among its own rows and drives
 * focus against them, so what gamepad focus reaches and what is drawn cannot drift apart.
 */
fun homeLayoutFieldsFor(kind: HomeLayoutKind): List<HomeLayoutSettingField> = when (kind) {
    HomeLayoutKind.CAROUSEL -> listOf(
        HomeLayoutSettingField.CAROUSEL_DATA_LEVEL,
        HomeLayoutSettingField.PLATFORM_BADGE,
        HomeLayoutSettingField.CAROUSEL_COUNT
    )
    HomeLayoutKind.AUTO_GRID -> listOf(
        HomeLayoutSettingField.GAMES_MODE,
        HomeLayoutSettingField.GAMES_DENSITY,
        HomeLayoutSettingField.SCROLL_AXIS,
        HomeLayoutSettingField.GAMES_COUNT,
        HomeLayoutSettingField.SHOW_TITLES,
        HomeLayoutSettingField.GAMES_PANE
    )
    HomeLayoutKind.CUSTOM_GRID -> emptyList()
    HomeLayoutKind.COLUMNS -> listOf(
        HomeLayoutSettingField.COLUMNS_INFO_BAND,
        HomeLayoutSettingField.COLUMNS_COUNT
    ) + COLUMN_THEME_FIELDS + HomeLayoutSettingField.COLUMNS_PLATFORMS
}

/**
 * Whether [field] is offered for [settings]. A Games field that applies to the grid only is left
 * out while that layout draws a list.
 */
fun isHomeLayoutFieldShown(settings: HomeLayoutSettings, field: HomeLayoutSettingField): Boolean =
    field in homeLayoutFieldsFor(settings.selected) &&
        !(settings.autoGrid.mode == GamesLayoutMode.LIST && field in GAMES_GRID_ONLY_FIELDS)

/**
 * True for a switch. A switch flips on confirm through [toggleHomeLayoutField] and takes no
 * left/right adjustment.
 */
val HomeLayoutSettingField.isToggle: Boolean
    get() = when (this) {
        HomeLayoutSettingField.CAROUSEL_DATA_LEVEL,
        HomeLayoutSettingField.CAROUSEL_COUNT,
        HomeLayoutSettingField.GAMES_MODE,
        HomeLayoutSettingField.GAMES_DENSITY,
        HomeLayoutSettingField.SCROLL_AXIS,
        HomeLayoutSettingField.GAMES_COUNT,
        HomeLayoutSettingField.COLUMNS_COUNT -> false
        else -> true
    }

/**
 * Left/right adjustment for [field]. Enums and numbers stop at either end; a switch is returned
 * unchanged.
 */
fun adjustHomeLayoutField(
    settings: HomeLayoutSettings,
    field: HomeLayoutSettingField,
    direction: Int
): HomeLayoutSettings = when (field) {
        HomeLayoutSettingField.CAROUSEL_DATA_LEVEL ->
            settings.copy(carousel = settings.carousel.copy(dataLevel = step(settings.carousel.dataLevel, direction)))
        HomeLayoutSettingField.CAROUSEL_COUNT ->
            settings.copy(carousel = settings.carousel.copy(count = step(settings.carousel.count, direction)))
        HomeLayoutSettingField.GAMES_MODE ->
            settings.copy(autoGrid = settings.autoGrid.copy(mode = step(settings.autoGrid.mode, direction)))
        HomeLayoutSettingField.GAMES_DENSITY ->
            settings.copy(autoGrid = settings.autoGrid.copy(density = step(settings.autoGrid.density, direction)))
        HomeLayoutSettingField.SCROLL_AXIS ->
            settings.copy(autoGrid = settings.autoGrid.copy(scrollAxis = step(settings.autoGrid.scrollAxis, direction)))
        HomeLayoutSettingField.GAMES_COUNT ->
            settings.copy(autoGrid = settings.autoGrid.copy(count = step(settings.autoGrid.count, direction)))
        HomeLayoutSettingField.COLUMNS_COUNT ->
            settings.copy(columns = settings.columns.copy(count = step(settings.columns.count, direction)))
        else -> settings
}

fun isHomeLayoutFieldAtBound(
    settings: HomeLayoutSettings,
    field: HomeLayoutSettingField,
    direction: Int
): Boolean = when (field) {
    HomeLayoutSettingField.CAROUSEL_DATA_LEVEL ->
        settings.carousel.dataLevel.isAtEnd(direction, CarouselDataLevel.entries.size)
    HomeLayoutSettingField.CAROUSEL_COUNT ->
        settings.carousel.count.isAtEnd(direction, GamesLayoutCount.entries.size)
    HomeLayoutSettingField.GAMES_MODE ->
        settings.autoGrid.mode.isAtEnd(direction, GamesLayoutMode.entries.size)
    HomeLayoutSettingField.GAMES_DENSITY ->
        settings.autoGrid.density.isAtEnd(direction, GamesLayoutDensity.entries.size)
    HomeLayoutSettingField.SCROLL_AXIS ->
        settings.autoGrid.scrollAxis.isAtEnd(direction, HomeScrollAxis.entries.size)
    HomeLayoutSettingField.GAMES_COUNT ->
        settings.autoGrid.count.isAtEnd(direction, GamesLayoutCount.entries.size)
    HomeLayoutSettingField.COLUMNS_COUNT ->
        settings.columns.count.isAtEnd(direction, GamesLayoutCount.entries.size)
    else -> false
}

/**
 * Confirm handling for [field]. Toggles flip; everything else is unchanged, because confirm never
 * adjusts a value in this menu system.
 */
fun toggleHomeLayoutField(settings: HomeLayoutSettings, field: HomeLayoutSettingField): HomeLayoutSettings {
    return when (field) {
        HomeLayoutSettingField.PLATFORM_BADGE ->
            settings.copy(carousel = settings.carousel.copy(showPlatformBadge = !settings.carousel.showPlatformBadge))
        HomeLayoutSettingField.SHOW_TITLES ->
            settings.copy(autoGrid = settings.autoGrid.copy(showTitles = !settings.autoGrid.showTitles))
        HomeLayoutSettingField.GAMES_PANE ->
            settings.copy(autoGrid = settings.autoGrid.copy(showPane = !settings.autoGrid.showPane))
        HomeLayoutSettingField.COLUMNS_INFO_BAND ->
            settings.copy(columns = settings.columns.copy(showInfoBand = !settings.columns.showInfoBand))
        HomeLayoutSettingField.COLUMNS_THEME_CONTINUE,
        HomeLayoutSettingField.COLUMNS_THEME_RECOMMENDATIONS,
        HomeLayoutSettingField.COLUMNS_THEME_PLAY_IT_AGAIN,
        HomeLayoutSettingField.COLUMNS_THEME_ALMOST_THERE,
        HomeLayoutSettingField.COLUMNS_THEME_FRIENDS_PLAYING,
        HomeLayoutSettingField.COLUMNS_THEME_JUST_ADDED,
        HomeLayoutSettingField.COLUMNS_THEME_GATHERING_DUST,
        HomeLayoutSettingField.COLUMNS_THEME_FAVORITES,
        HomeLayoutSettingField.COLUMNS_THEME_PINNED_COLLECTION,
        HomeLayoutSettingField.COLUMNS_THEME_MOST_PLAYED_GENRE ->
            settings.withColumnTheme(field, shown = !settings.showsColumnTheme(field))
        HomeLayoutSettingField.COLUMNS_PLATFORMS ->
            settings.copy(
                columns = settings.columns.copy(showPlatformColumns = !settings.columns.showPlatformColumns)
            )
        HomeLayoutSettingField.RAIL_RECOMMENDATIONS ->
            settings.copy(rails = settings.rails.copy(showRecommendations = !settings.rails.showRecommendations))
        HomeLayoutSettingField.RAIL_MEDIA_LIBRARIES ->
            settings.copy(rails = settings.rails.copy(showLibraries = !settings.rails.showLibraries))
        HomeLayoutSettingField.RAIL_CONTINUE_WATCHING ->
            settings.copy(
                rails = settings.rails.copy(
                    showContinueWatching = !settings.rails.showContinueWatching
                )
            )
        HomeLayoutSettingField.RAIL_NEXT_UP ->
            settings.copy(rails = settings.rails.copy(showNextUp = !settings.rails.showNextUp))
        else -> settings
    }
}

/**
 * The layout selector: a segmented track with one segment per layout. Kept separate from the picker
 * so a settings pane can place it among its own rows with the preview sitting directly above it.
 */
@Composable
fun HomeLayoutSelectorRow(
    selected: HomeLayoutKind,
    isFocused: Boolean,
    onSelect: (HomeLayoutKind) -> Unit
) {
    SegmentedControl(
        options = HomeLayoutKind.entries.map { layoutLabel(it) },
        selectedIndex = selected.ordinal,
        onSelect = { onSelect(HomeLayoutKind.entries[it]) },
        focused = isFocused,
        modifier = Modifier.fillMaxWidth()
    )
}

/**
 * One layout setting rendered with the standard preference controls, so a layout field looks and
 * behaves like every other row wherever it is hosted.
 */
@Composable
fun HomeLayoutSettingRow(
    settings: HomeLayoutSettings,
    field: HomeLayoutSettingField,
    isFocused: Boolean,
    onAdjust: (Int) -> Unit,
    onToggle: () -> Unit
) {
    when (field) {
        HomeLayoutSettingField.CAROUSEL_DATA_LEVEL -> SegmentedPreference(
            title = stringResource(field.titleRes),
            options = CarouselDataLevel.entries.map { stringResource(it.labelRes) },
            selectedIndex = settings.carousel.dataLevel.ordinal,
            isFocused = isFocused,
            onSelect = { onAdjust(it - settings.carousel.dataLevel.ordinal) }
        )
        HomeLayoutSettingField.PLATFORM_BADGE -> SwitchPreference(
            title = stringResource(field.titleRes),
            isEnabled = settings.carousel.showPlatformBadge,
            isFocused = isFocused,
            onToggle = { onToggle() }
        )
        HomeLayoutSettingField.CAROUSEL_COUNT -> SegmentedPreference(
            title = stringResource(field.titleRes),
            options = GamesLayoutCount.entries.map { count ->
                count.limit?.toString() ?: stringResource(R.string.ui_home_layout_carousel_count_all)
            },
            selectedIndex = settings.carousel.count.ordinal,
            isFocused = isFocused,
            onSelect = { onAdjust(it - settings.carousel.count.ordinal) }
        )
        HomeLayoutSettingField.SCROLL_AXIS -> SegmentedPreference(
            title = stringResource(field.titleRes),
            options = HomeScrollAxis.entries.map { scrollAxisLabel(it) },
            selectedIndex = settings.autoGrid.scrollAxis.ordinal,
            isFocused = isFocused,
            onSelect = { onAdjust(it - settings.autoGrid.scrollAxis.ordinal) }
        )
        HomeLayoutSettingField.SHOW_TITLES -> SwitchPreference(
            title = stringResource(field.titleRes),
            isEnabled = settings.autoGrid.showTitles,
            isFocused = isFocused,
            onToggle = { onToggle() }
        )
        HomeLayoutSettingField.GAMES_PANE -> SwitchPreference(
            title = stringResource(field.titleRes),
            isEnabled = settings.autoGrid.showPane,
            isFocused = isFocused,
            onToggle = { onToggle() }
        )
        HomeLayoutSettingField.GAMES_MODE -> SegmentedPreference(
            title = stringResource(field.titleRes),
            options = listOf(
                stringResource(R.string.ui_home_layout_games_mode_grid),
                stringResource(R.string.ui_home_layout_games_mode_list)
            ),
            selectedIndex = settings.autoGrid.mode.ordinal,
            isFocused = isFocused,
            onSelect = { onAdjust(it - settings.autoGrid.mode.ordinal) }
        )
        HomeLayoutSettingField.GAMES_DENSITY -> SegmentedPreference(
            title = stringResource(field.titleRes),
            options = listOf(
                stringResource(R.string.ui_home_layout_games_density_large),
                stringResource(R.string.ui_home_layout_games_density_medium),
                stringResource(R.string.ui_home_layout_games_density_small)
            ),
            selectedIndex = settings.autoGrid.density.ordinal,
            isFocused = isFocused,
            onSelect = { onAdjust(it - settings.autoGrid.density.ordinal) }
        )
        HomeLayoutSettingField.GAMES_COUNT -> SegmentedPreference(
            title = stringResource(field.titleRes),
            options = GamesLayoutCount.entries.map { count ->
                count.limit?.toString() ?: stringResource(R.string.ui_home_layout_games_count_all)
            },
            selectedIndex = settings.autoGrid.count.ordinal,
            isFocused = isFocused,
            onSelect = { onAdjust(it - settings.autoGrid.count.ordinal) }
        )
        HomeLayoutSettingField.COLUMNS_INFO_BAND -> SwitchPreference(
            title = stringResource(field.titleRes),
            isEnabled = settings.columns.showInfoBand,
            isFocused = isFocused,
            onToggle = { onToggle() }
        )
        HomeLayoutSettingField.COLUMNS_COUNT -> SegmentedPreference(
            title = stringResource(field.titleRes),
            options = GamesLayoutCount.entries.map { count ->
                count.limit?.toString() ?: stringResource(R.string.ui_home_layout_columns_games_count_all)
            },
            selectedIndex = settings.columns.count.ordinal,
            isFocused = isFocused,
            onSelect = { onAdjust(it - settings.columns.count.ordinal) }
        )
        HomeLayoutSettingField.COLUMNS_THEME_CONTINUE,
        HomeLayoutSettingField.COLUMNS_THEME_RECOMMENDATIONS,
        HomeLayoutSettingField.COLUMNS_THEME_PLAY_IT_AGAIN,
        HomeLayoutSettingField.COLUMNS_THEME_ALMOST_THERE,
        HomeLayoutSettingField.COLUMNS_THEME_FRIENDS_PLAYING,
        HomeLayoutSettingField.COLUMNS_THEME_JUST_ADDED,
        HomeLayoutSettingField.COLUMNS_THEME_GATHERING_DUST,
        HomeLayoutSettingField.COLUMNS_THEME_FAVORITES,
        HomeLayoutSettingField.COLUMNS_THEME_PINNED_COLLECTION,
        HomeLayoutSettingField.COLUMNS_THEME_MOST_PLAYED_GENRE -> SwitchPreference(
            title = stringResource(field.titleRes),
            isEnabled = settings.showsColumnTheme(field),
            isFocused = isFocused,
            onToggle = { onToggle() }
        )
        HomeLayoutSettingField.COLUMNS_PLATFORMS -> SwitchPreference(
            title = stringResource(field.titleRes),
            subtitle = stringResource(R.string.ui_home_layout_columns_platforms_subtitle),
            isEnabled = settings.columns.showPlatformColumns,
            isFocused = isFocused,
            onToggle = { onToggle() }
        )
        HomeLayoutSettingField.RAIL_RECOMMENDATIONS -> SwitchPreference(
            title = stringResource(field.titleRes),
            subtitle = stringResource(R.string.ui_home_layout_rail_recommendations_subtitle),
            isEnabled = settings.rails.showRecommendations,
            isFocused = isFocused,
            onToggle = { onToggle() }
        )
        HomeLayoutSettingField.RAIL_MEDIA_LIBRARIES -> SwitchPreference(
            title = stringResource(field.titleRes),
            subtitle = stringResource(R.string.ui_home_layout_rail_libraries_subtitle),
            isEnabled = settings.rails.showLibraries,
            isFocused = isFocused,
            onToggle = { onToggle() }
        )
        HomeLayoutSettingField.RAIL_CONTINUE_WATCHING -> SwitchPreference(
            title = stringResource(field.titleRes),
            subtitle = stringResource(R.string.ui_home_layout_rail_continue_watching_subtitle),
            isEnabled = settings.rails.showContinueWatching,
            isFocused = isFocused,
            onToggle = { onToggle() }
        )
        HomeLayoutSettingField.RAIL_NEXT_UP -> SwitchPreference(
            title = stringResource(field.titleRes),
            subtitle = stringResource(R.string.ui_home_layout_rail_next_up_subtitle),
            isEnabled = settings.rails.showNextUp,
            isFocused = isFocused,
            onToggle = { onToggle() }
        )
    }
}

private fun HomeLayoutSettings.showsColumnTheme(field: HomeLayoutSettingField): Boolean =
    field.columnTheme?.let { columns.showsTheme(it) } ?: false

private fun HomeLayoutSettings.withColumnTheme(field: HomeLayoutSettingField, shown: Boolean): HomeLayoutSettings {
    val theme = field.columnTheme ?: return this
    return copy(columns = columns.withTheme(theme, shown))
}

@Composable
private fun layoutLabel(kind: HomeLayoutKind): String = when (kind) {
    HomeLayoutKind.CAROUSEL -> stringResource(R.string.ui_home_layout_kind_carousel)
    HomeLayoutKind.AUTO_GRID -> stringResource(R.string.home_games_layout_name)
    HomeLayoutKind.CUSTOM_GRID -> stringResource(R.string.ui_home_layout_kind_custom_grid)
    HomeLayoutKind.COLUMNS -> stringResource(R.string.ui_home_layout_kind_columns)
}

@Composable
private fun scrollAxisLabel(axis: HomeScrollAxis): String = when (axis) {
    HomeScrollAxis.VERTICAL -> stringResource(R.string.ui_home_layout_axis_vertical)
    HomeScrollAxis.HORIZONTAL -> stringResource(R.string.ui_home_layout_axis_horizontal)
}

private inline fun <reified T : Enum<T>> step(current: T, direction: Int): T {
    val values = enumValues<T>()
    return values[(current.ordinal + direction).coerceIn(0, values.size - 1)]
}

private fun Enum<*>.isAtEnd(direction: Int, count: Int): Boolean =
    if (direction < 0) ordinal == 0 else ordinal == count - 1
