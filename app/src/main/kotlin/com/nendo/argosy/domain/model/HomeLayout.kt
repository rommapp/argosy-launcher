package com.nendo.argosy.domain.model

import org.json.JSONArray
import org.json.JSONObject

enum class HomeScrollAxis { VERTICAL, HORIZONTAL }

/**
 * How much of a game's data the carousel shows beside its covers. [RATINGS] is the ratings row;
 * [RATINGS_AND_PLAY] adds the play row for a game that has been played.
 */
enum class CarouselDataLevel { RATINGS, RATINGS_AND_PLAY }


/**
 * Per-layout presentation settings. Each layout owns its own type, so a name two layouts happen to
 * share cannot leak between them and adding a fourth layout stays additive.
 */
sealed interface HomeLayoutConfig {
    val kind: HomeLayoutKind
}

data class CarouselConfig(
    val dataLevel: CarouselDataLevel = CarouselDataLevel.RATINGS,
    val showPlatformBadge: Boolean = true,
    val count: GamesLayoutCount = GamesLayoutCount.TWENTY
) : HomeLayoutConfig {
    override val kind: HomeLayoutKind get() = HomeLayoutKind.CAROUSEL
}

enum class GamesLayoutMode { GRID, LIST }

enum class GamesLayoutDensity { LARGE, MEDIUM, SMALL }

/**
 * How many games a row of the carousel, a door of the Games layout or a column of Columns shows.
 * [limit] is null for every game.
 */
enum class GamesLayoutCount(val limit: Int?) {
    FIVE(5),
    TEN(10),
    TWENTY(20),
    THIRTY(30),
    FORTY(40),
    ALL(null)
}

/**
 * The Games layout's own copy of the games view choices, kept apart from the Library's.
 * [scrollAxis] and [density] apply to the grid only.
 */
data class GamesLayoutConfig(
    val mode: GamesLayoutMode = GamesLayoutMode.GRID,
    val density: GamesLayoutDensity = GamesLayoutDensity.LARGE,
    val scrollAxis: HomeScrollAxis = HomeScrollAxis.VERTICAL,
    val count: GamesLayoutCount = GamesLayoutCount.TWENTY,
    val showTitles: Boolean = true,
    val showPane: Boolean = false
) : HomeLayoutConfig {
    override val kind: HomeLayoutKind get() = HomeLayoutKind.AUTO_GRID
}

private const val LARGE_MAX_COLUMNS = 4

private const val MEDIUM_MAX_COLUMNS = 6

private const val LARGE_MAX_ROWS = 2

private const val MEDIUM_MAX_ROWS = 3

/**
 * The density a lane count stored by the automatic grid maps onto. [lanes] counted columns on a
 * vertical grid and rows on a horizontal one.
 */
fun gamesDensityForLanes(lanes: Int, axis: HomeScrollAxis): GamesLayoutDensity {
    val (largeMax, mediumMax) = when (axis) {
        HomeScrollAxis.VERTICAL -> LARGE_MAX_COLUMNS to MEDIUM_MAX_COLUMNS
        HomeScrollAxis.HORIZONTAL -> LARGE_MAX_ROWS to MEDIUM_MAX_ROWS
    }
    return when {
        lanes <= largeMax -> GamesLayoutDensity.LARGE
        lanes <= mediumMax -> GamesLayoutDensity.MEDIUM
        else -> GamesLayoutDensity.SMALL
    }
}

/**
 * What happens to a game the moment its download finishes, for a grid whose contents are otherwise
 * placed by hand. Off leaves the grid alone; the other two exist because a freshly downloaded game
 * is the one thing a curator almost always wants to hand.
 */
enum class HomeTileAutoAdd { OFF, AUTO, PROMPT }

/**
 * One axis of the custom grid. [Fill] takes as many square cells as the screen fits; [Scroll] is an
 * unbounded axis the grid scrolls along. At most one axis of a config is anything but [Fixed].
 */
sealed interface GridAxis {
    data class Fixed(val count: Int) : GridAxis
    data object Fill : GridAxis
    data object Scroll : GridAxis
}

val GridAxis.isFixed: Boolean get() = this is GridAxis.Fixed

const val MIN_GRID_AXIS_COUNT = 2

const val MAX_GRID_AXIS_COUNT = 12

/**
 * The values the settings stepper walks, left to right.
 */
val GRID_AXIS_STEPS: List<GridAxis> =
    listOf(GridAxis.Scroll, GridAxis.Fill) +
        (MIN_GRID_AXIS_COUNT..MAX_GRID_AXIS_COUNT).map { GridAxis.Fixed(it) }

val GridAxis.stepIndex: Int
    get() = GRID_AXIS_STEPS.indexOf(this).coerceAtLeast(0)

/**
 * The neighbouring stepper value in [direction], clamped at either end.
 */
fun GridAxis.stepped(direction: Int): GridAxis =
    GRID_AXIS_STEPS[(stepIndex + direction).coerceIn(0, GRID_AXIS_STEPS.lastIndex)]

fun GridAxis.isAtStepBound(direction: Int): Boolean = direction != 0 && stepped(direction) == this

/**
 * How many columns and rows a page actually has on one screen.
 */
data class CustomGridShape(val columns: Int, val rows: Int)

/**
 * A shape a screen measured, with the axes it was measured for. A shape measured for other axes
 * says nothing about the current config.
 */
data class ResolvedGridShape(
    val columns: GridAxis,
    val rows: GridAxis,
    val shape: CustomGridShape,
    val portrait: Boolean = false
)

/**
 * Which set of tiles a custom grid shows. Paged and scrolling grids hold separate tiles; the name is
 * the token stored on each tile row.
 */
enum class HomeGridKind { PAGED, SCROLL }

fun gridKindFor(scrollAxis: HomeScrollAxis?): HomeGridKind =
    if (scrollAxis == null) HomeGridKind.PAGED else HomeGridKind.SCROLL

/**
 * Where a grid puts new tiles: a page of [shape] when [scrollAxis] is null, else one canvas unbounded
 * along [scrollAxis] with [lanes] cells across it.
 */
data class CustomGridLayout(
    val shape: CustomGridShape,
    val scrollAxis: HomeScrollAxis? = null
) {
    val kind: HomeGridKind get() = gridKindFor(scrollAxis)

    val lanes: Int
        get() = when (scrollAxis) {
            HomeScrollAxis.HORIZONTAL -> shape.rows
            else -> shape.columns
        }

    val scrollArrangement: ScrollArrangement?
        get() = scrollAxis?.let { ScrollArrangement(it, lanes) }

    /**
     * True when both layouts scroll and differ in scroll axis or lane count. Entering or leaving
     * scroll mode is never a reflow.
     */
    fun needsScrollReflowTo(next: CustomGridLayout): Boolean =
        scrollAxis != null && next.scrollAxis != null &&
            (scrollAxis != next.scrollAxis || lanes != next.lanes)
}

/**
 * The scroll axis and lane count the stored scrolling tiles are arranged for. It outlives a switch to
 * the paged grid, so returning to scroll mode in a different shape still reflows from the right one.
 */
data class ScrollArrangement(val axis: HomeScrollAxis, val lanes: Int) {
    val layout: CustomGridLayout
        get() = CustomGridLayout(CustomGridShape(columns = lanes, rows = lanes), axis)
}

/**
 * @param lanesOnShortEdge marks axes migrated from a single lane count, which counted lanes along the
 *   screen's short edge. [columns] and [rows] hold the landscape reading until [orientedTo] settles it.
 */
data class CustomGridConfig(
    val columns: GridAxis = GridAxis.Fill,
    val rows: GridAxis = GridAxis.Fixed(DEFAULT_LANE_COUNT),
    val autoAdd: HomeTileAutoAdd = HomeTileAutoAdd.OFF,
    val showEmptySlots: Boolean = true,
    val persistBlankPages: Boolean = false,
    val autoFit: Boolean = true,
    val pageCount: Int = 0,
    val scrollArrangement: ScrollArrangement? = null,
    val lanesOnShortEdge: Boolean = false
) : HomeLayoutConfig {
    override val kind: HomeLayoutKind get() = HomeLayoutKind.CUSTOM_GRID

    val scrollAxis: HomeScrollAxis?
        get() = when {
            rows is GridAxis.Scroll -> HomeScrollAxis.VERTICAL
            columns is GridAxis.Scroll -> HomeScrollAxis.HORIZONTAL
            else -> null
        }

    val gridKind: HomeGridKind get() = gridKindFor(scrollAxis)

    fun layoutFor(resolved: ResolvedGridShape?): CustomGridLayout =
        CustomGridLayout(shapeFor(resolved), scrollAxis)

    fun shapeFor(resolved: ResolvedGridShape?): CustomGridShape {
        val measured = resolved?.takeIf { it.columns == columns && it.rows == rows }?.shape
        if (measured != null) return measured
        val fixedColumns = (columns as? GridAxis.Fixed)?.count
        val fixedRows = (rows as? GridAxis.Fixed)?.count
        return CustomGridShape(
            columns = fixedColumns ?: fixedRows ?: DEFAULT_LANE_COUNT,
            rows = fixedRows ?: fixedColumns ?: DEFAULT_LANE_COUNT
        )
    }

    fun withColumns(axis: GridAxis, resolved: CustomGridShape): CustomGridConfig =
        if (!axis.isFixed && !rows.isFixed) {
            copy(
                columns = axis,
                rows = GridAxis.Fixed(resolved.rows.coerceIn(MIN_GRID_AXIS_COUNT, MAX_GRID_AXIS_COUNT)),
                lanesOnShortEdge = false
            )
        } else {
            copy(columns = axis, lanesOnShortEdge = false)
        }

    fun withRows(axis: GridAxis, resolved: CustomGridShape): CustomGridConfig =
        if (!axis.isFixed && !columns.isFixed) {
            copy(
                rows = axis,
                columns = GridAxis.Fixed(resolved.columns.coerceIn(MIN_GRID_AXIS_COUNT, MAX_GRID_AXIS_COUNT)),
                lanesOnShortEdge = false
            )
        } else {
            copy(rows = axis, lanesOnShortEdge = false)
        }

    /**
     * Settles a migrated lane count onto the short edge of a screen that is [portrait] or not.
     * Returns this config unchanged when it carries no migrated lane count.
     */
    fun orientedTo(portrait: Boolean): CustomGridConfig = when {
        !lanesOnShortEdge -> this
        portrait -> copy(columns = rows, rows = columns, lanesOnShortEdge = false)
        else -> copy(lanesOnShortEdge = false)
    }
}

data class ColumnsConfig(
    val count: GamesLayoutCount = GamesLayoutCount.TWENTY,
    val showInfoBand: Boolean = true
) : HomeLayoutConfig {
    override val kind: HomeLayoutKind get() = HomeLayoutKind.COLUMNS
}

const val DEFAULT_LANE_COUNT = 3

/**
 * The layout in use plus every layout's settings. On a screen without room for the player's own
 * choice, [keptChoice] holds it and is what gets stored as the selection. [fitsEveryLayout] and
 * [isLandscape] describe the screen and are never stored. [modern] is the layout to go back to
 * while the style is Classic.
 */
data class HomeLayoutSettings(
    val selected: HomeLayoutKind = HomeLayoutKind.CAROUSEL,
    val carousel: CarouselConfig = CarouselConfig(),
    val autoGrid: GamesLayoutConfig = GamesLayoutConfig(),
    val customGrid: CustomGridConfig = CustomGridConfig(),
    val columns: ColumnsConfig = ColumnsConfig(),
    val retro: RetroConfig = RetroConfig(),
    val sections: HomeSections = HomeSections(),
    val boxArt3d: Boolean = false,
    val fitsEveryLayout: Boolean = true,
    val isLandscape: Boolean = true,
    val keptChoice: HomeLayoutKind? = null,
    val modern: HomeLayoutKind = HomeLayoutKind.CAROUSEL
) {
    /**
     * The layouts of the Modern style this screen has room for.
     */
    val offeredKinds: List<HomeLayoutKind>
        get() = HomeLayoutKind.entries.filter { it != HomeLayoutKind.RETRO && fits(it) }

    /**
     * The style the player chose, also while this screen has no room for it.
     */
    val style: AppStyle
        get() = if ((keptChoice ?: selected) == HomeLayoutKind.RETRO) AppStyle.CLASSIC else AppStyle.MODERN

    /**
     * The styles to pick from on this screen: the ones it has room for, and the one in use.
     */
    val offeredStyles: List<AppStyle>
        get() = AppStyle.entries.filter { it == AppStyle.MODERN || it == style || fits(HomeLayoutKind.RETRO) }

    /**
     * These settings in [style]. Modern comes back with the layout it had.
     */
    fun styled(style: AppStyle): HomeLayoutSettings = when {
        style == this.style -> this
        style == AppStyle.CLASSIC -> copy(
            selected = HomeLayoutKind.RETRO,
            keptChoice = null,
            modern = keptChoice ?: selected
        ).onScreen(fitsEveryLayout, isLandscape)
        else -> copy(selected = modern, keptChoice = null).onScreen(fitsEveryLayout, isLandscape)
    }

    private fun fits(kind: HomeLayoutKind): Boolean =
        (fitsEveryLayout || !kind.needsRoom) && (isLandscape || !kind.needsLandscape)

    /**
     * These settings on a screen that [fitsEveryLayout] or not and [isLandscape] or not. A choice
     * that doesn't fit gives way to the auto grid, or Classic to its [modern] layout, and comes back
     * on a screen it fits.
     */
    fun onScreen(fitsEveryLayout: Boolean, isLandscape: Boolean = true): HomeLayoutSettings {
        val choice = keptChoice ?: selected
        val here = copy(fitsEveryLayout = fitsEveryLayout, isLandscape = isLandscape)
        return if (here.fits(choice)) {
            here.copy(selected = choice, keptChoice = null)
        } else {
            val standIn = modern.takeIf { choice == HomeLayoutKind.RETRO && here.fits(it) }
            here.copy(selected = standIn ?: HomeLayoutKind.AUTO_GRID, keptChoice = choice)
        }
    }

    /**
     * These settings with [kind] as the player's layout. Choosing the layout already in use keeps
     * a choice that gave way to it, and the style stays while this screen has no room for Classic.
     */
    fun choosing(kind: HomeLayoutKind): HomeLayoutSettings = when {
        kind == selected -> this
        kind == HomeLayoutKind.RETRO -> styled(AppStyle.CLASSIC)
        keptChoice == HomeLayoutKind.RETRO -> copy(selected = kind, modern = kind)
        else -> copy(selected = kind, keptChoice = null)
    }

    val active: HomeLayoutConfig
        get() = when (selected) {
            HomeLayoutKind.CAROUSEL -> carousel
            HomeLayoutKind.AUTO_GRID -> autoGrid
            HomeLayoutKind.CUSTOM_GRID -> customGrid
            HomeLayoutKind.COLUMNS -> columns
            HomeLayoutKind.RETRO -> retro
        }

    /**
     * The selected layout's game count, or null for the custom grid, which has none.
     */
    val gamesCount: GamesLayoutCount?
        get() = when (selected) {
            HomeLayoutKind.CAROUSEL -> carousel.count
            HomeLayoutKind.AUTO_GRID -> autoGrid.count
            HomeLayoutKind.COLUMNS -> columns.count
            HomeLayoutKind.RETRO -> GamesLayoutCount.ALL
            HomeLayoutKind.CUSTOM_GRID -> null
        }

    val showsEveryGame: Boolean
        get() = gamesCount == GamesLayoutCount.ALL

    /**
     * The count the selected layout caps a row at, or null when its count is All or the custom grid
     * is selected.
     */
    val gamesCountLimit: Int?
        get() = gamesCount?.limit

    fun toJson(): String = JSONObject().apply {
        put(KEY_SELECTED, (keptChoice ?: selected).name)
        put(KEY_MODERN, modern.name)
        put(KEY_BOX_ART_3D, boxArt3d)
        put(
            KEY_CAROUSEL,
            JSONObject().apply {
                put(KEY_DATA_LEVEL, carousel.dataLevel.name)
                put(KEY_PLATFORM_BADGE, carousel.showPlatformBadge)
                put(KEY_GAMES_COUNT, carousel.count.name)
            }
        )
        put(
            KEY_AUTO_GRID,
            JSONObject().apply {
                put(KEY_GAMES_MODE, autoGrid.mode.name)
                put(KEY_GAMES_DENSITY, autoGrid.density.name)
                put(KEY_SCROLL_AXIS, autoGrid.scrollAxis.name)
                put(KEY_GAMES_COUNT, autoGrid.count.name)
                put(KEY_SHOW_TITLES, autoGrid.showTitles)
                put(KEY_GAMES_PANE, autoGrid.showPane)
            }
        )
        put(
            KEY_CUSTOM_GRID,
            JSONObject().apply {
                put(KEY_COLUMNS, customGrid.columns.toJsonValue())
                put(KEY_ROWS, customGrid.rows.toJsonValue())
                put(KEY_AUTO_ADD, customGrid.autoAdd.name)
                put(KEY_EMPTY_SLOTS, customGrid.showEmptySlots)
                put(KEY_PERSIST_PAGES, customGrid.persistBlankPages)
                put(KEY_AUTO_FIT, customGrid.autoFit)
                put(KEY_PAGE_COUNT, customGrid.pageCount)
                if (customGrid.lanesOnShortEdge) put(KEY_LANES_ON_SHORT_EDGE, true)
                customGrid.scrollArrangement?.let { arrangement ->
                    put(
                        KEY_SCROLL_ARRANGEMENT,
                        JSONObject().apply {
                            put(KEY_SCROLL_AXIS, arrangement.axis.name)
                            put(KEY_LANE_COUNT, arrangement.lanes)
                        }
                    )
                }
            }
        )
        put(
            KEY_COLUMNS_LAYOUT,
            JSONObject().apply {
                put(KEY_GAMES_COUNT, columns.count.name)
                put(KEY_INFO_BAND, columns.showInfoBand)
            }
        )
        put(KEY_RETRO, retro.toJson())
        put(KEY_SECTIONS, sections.toJson())
    }.toString()

    companion object {
        private const val KEY_SELECTED = "selected"
        private const val KEY_MODERN = "modern"
        private const val KEY_CAROUSEL = "carousel"
        private const val KEY_AUTO_GRID = "autoGrid"
        private const val KEY_CUSTOM_GRID = "customGrid"
        private const val KEY_COLUMNS_LAYOUT = "columns"
        private const val KEY_RETRO = "retro"
        private const val KEY_DATA_LEVEL = "dataLevel"
        private const val KEY_PLATFORM_BADGE = "showPlatformBadge"
        private const val KEY_SCROLL_AXIS = "scrollAxis"
        private const val KEY_LANE_COUNT = "laneCount"
        private const val KEY_SHOW_TITLES = "showTitles"
        private const val KEY_SHOW_ALL_GAMES = "showAllGames"
        private const val KEY_GAMES_MODE = "layout"
        private const val KEY_GAMES_DENSITY = "density"
        private const val KEY_GAMES_COUNT = "count"
        private const val KEY_GAMES_PANE = "showPane"
        private const val KEY_LEGACY_USE_BOX_ART = "useBoxArt"
        private const val KEY_BOX_ART_3D = "boxArt3d"
        private const val KEY_AUTO_ADD = "autoAdd"
        private const val KEY_EMPTY_SLOTS = "showEmptySlots"
        private const val KEY_PERSIST_PAGES = "persistBlankPages"
        private const val KEY_AUTO_FIT = "autoFit"
        private const val KEY_PAGE_COUNT = "pageCount"
        private const val KEY_COLUMNS = "columns"
        private const val KEY_ROWS = "rows"
        private const val KEY_SCROLL_ARRANGEMENT = "scrollArrangement"
        private const val KEY_LANES_ON_SHORT_EDGE = "lanesOnShortEdge"
        private const val TOKEN_FILL = "FILL"
        private const val TOKEN_SCROLL = "SCROLL"
        private const val KEY_SECTIONS = "sections"
        private const val KEY_LEGACY_RAILS = "rails"
        private const val KEY_LEGACY_CONTINUE_WATCHING = "showContinueWatching"
        private const val KEY_LEGACY_NEXT_UP = "showNextUp"
        private const val KEY_LEGACY_LIBRARIES = "showLibraries"
        private const val KEY_LEGACY_RECOMMENDATIONS = "showRecommendations"
        private const val KEY_LEGACY_HIDDEN_THEMES = "hiddenThemes"
        private const val KEY_LEGACY_PLATFORM_COLUMNS = "showPlatformColumns"
        private const val KEY_INFO_BAND = "showInfoBand"

        /**
         * Reads what it can and defaults the rest. A layout the user curated is not thrown away
         * because one field arrived malformed or a newer build wrote a key this one does not know,
         * so every field is recovered independently rather than the whole object being discarded.
         */
        fun fromJson(raw: String?): HomeLayoutSettings {
            if (raw.isNullOrBlank()) return HomeLayoutSettings()
            val root = runCatching { JSONObject(raw) }.getOrNull() ?: return HomeLayoutSettings()
            val defaults = HomeLayoutSettings()
            val carousel = root.optJSONObject(KEY_CAROUSEL)
            val autoGrid = root.optJSONObject(KEY_AUTO_GRID)
            val customGrid = root.optJSONObject(KEY_CUSTOM_GRID)
            val columns = root.optJSONObject(KEY_COLUMNS_LAYOUT)
            val selected = enumOrDefault(root.optString(KEY_SELECTED), defaults.selected)
            return HomeLayoutSettings(
                selected = selected,
                modern = enumOrDefault(root.optString(KEY_MODERN), defaults.modern)
                    .takeIf { it != HomeLayoutKind.RETRO } ?: defaults.modern,
                carousel = CarouselConfig(
                    dataLevel = enumOrDefault(
                        carousel?.optString(KEY_DATA_LEVEL),
                        defaults.carousel.dataLevel
                    ),
                    showPlatformBadge = carousel?.optBoolean(KEY_PLATFORM_BADGE, defaults.carousel.showPlatformBadge)
                        ?: defaults.carousel.showPlatformBadge,
                    count = enumOrDefault(carousel?.optString(KEY_GAMES_COUNT), defaults.carousel.count)
                ),
                autoGrid = gamesLayoutConfig(autoGrid, defaults.autoGrid),
                customGrid = customGridAxes(customGrid, defaults.customGrid).copy(
                    autoAdd = enumOrDefault(
                        customGrid?.optString(KEY_AUTO_ADD),
                        defaults.customGrid.autoAdd
                    ),
                    showEmptySlots = customGrid?.optBoolean(
                        KEY_EMPTY_SLOTS,
                        defaults.customGrid.showEmptySlots
                    ) ?: defaults.customGrid.showEmptySlots,
                    persistBlankPages = customGrid?.optBoolean(
                        KEY_PERSIST_PAGES,
                        defaults.customGrid.persistBlankPages
                    ) ?: defaults.customGrid.persistBlankPages,
                    autoFit = customGrid?.optBoolean(KEY_AUTO_FIT, defaults.customGrid.autoFit)
                        ?: defaults.customGrid.autoFit,
                    pageCount = customGrid?.optInt(KEY_PAGE_COUNT, defaults.customGrid.pageCount)
                        ?.coerceAtLeast(0) ?: defaults.customGrid.pageCount,
                    scrollArrangement = scrollArrangementOrNull(customGrid?.optJSONObject(KEY_SCROLL_ARRANGEMENT))
                ),
                columns = ColumnsConfig(
                    count = enumOrDefault(
                        columns?.optString(KEY_GAMES_COUNT),
                        GamesLayoutCount.ALL.takeIf { columns?.optBoolean(KEY_SHOW_ALL_GAMES, false) == true }
                            ?: defaults.columns.count
                    ),
                    showInfoBand = columns?.optBoolean(KEY_INFO_BAND, defaults.columns.showInfoBand)
                        ?: defaults.columns.showInfoBand
                ),
                retro = RetroConfig.fromJson(root.optJSONObject(KEY_RETRO)),
                sections = root.optJSONObject(KEY_SECTIONS)?.let(HomeSections::fromJson)
                    ?: legacySections(selected, root.optJSONObject(KEY_LEGACY_RAILS), columns),
                boxArt3d = if (root.has(KEY_BOX_ART_3D)) {
                    root.optBoolean(KEY_BOX_ART_3D, defaults.boxArt3d)
                } else {
                    carousel?.optBoolean(KEY_LEGACY_USE_BOX_ART) == true ||
                        autoGrid?.optBoolean(KEY_LEGACY_USE_BOX_ART) == true
                }
            )
        }

        private fun gamesLayoutConfig(json: JSONObject?, defaults: GamesLayoutConfig): GamesLayoutConfig {
            if (json == null) return defaults
            val scrollAxis = enumOrDefault(json.optString(KEY_SCROLL_AXIS), defaults.scrollAxis)
            val legacyDensity = json.takeIf { it.has(KEY_LANE_COUNT) }
                ?.let { gamesDensityForLanes(it.optInt(KEY_LANE_COUNT, DEFAULT_LANE_COUNT), scrollAxis) }
            val legacyCount = GamesLayoutCount.ALL.takeIf { json.optBoolean(KEY_SHOW_ALL_GAMES, false) }
            return GamesLayoutConfig(
                mode = enumOrDefault(json.optString(KEY_GAMES_MODE), defaults.mode),
                density = enumOrDefault(json.optString(KEY_GAMES_DENSITY), legacyDensity ?: defaults.density),
                scrollAxis = scrollAxis,
                count = enumOrDefault(json.optString(KEY_GAMES_COUNT), legacyCount ?: defaults.count),
                showTitles = json.optBoolean(KEY_SHOW_TITLES, defaults.showTitles),
                showPane = json.optBoolean(KEY_GAMES_PANE, defaults.showPane)
            )
        }

        private fun customGridAxes(json: JSONObject?, defaults: CustomGridConfig): CustomGridConfig {
            val columns = axisOrNull(json, KEY_COLUMNS)
            val rows = axisOrNull(json, KEY_ROWS)
            val legacyLanes = json?.takeIf { columns == null && rows == null && it.has(KEY_LANE_COUNT) }
                ?.optInt(KEY_LANE_COUNT, DEFAULT_LANE_COUNT)
                ?.coerceIn(MIN_GRID_AXIS_COUNT, MAX_GRID_AXIS_COUNT)
            val resolvedColumns = columns ?: if (legacyLanes != null) GridAxis.Fill else defaults.columns
            val resolvedRows = rows ?: legacyLanes?.let { GridAxis.Fixed(it) } ?: defaults.rows
            val lanesOnShortEdge = legacyLanes != null ||
                json?.optBoolean(KEY_LANES_ON_SHORT_EDGE, false) == true
            return if (!resolvedColumns.isFixed && !resolvedRows.isFixed) {
                defaults.copy(columns = resolvedColumns, rows = GridAxis.Fixed(DEFAULT_LANE_COUNT))
            } else {
                defaults.copy(columns = resolvedColumns, rows = resolvedRows, lanesOnShortEdge = lanesOnShortEdge)
            }
        }

        private fun legacySections(selected: HomeLayoutKind, rails: JSONObject?, columns: JSONObject?): HomeSections {
            fun off(json: JSONObject?, key: String, default: Boolean = true) = json?.optBoolean(key, default)?.not() ?: !default
            val hiddenThemes = columns?.optJSONArray(KEY_LEGACY_HIDDEN_THEMES).let { json ->
                HomeColumnTheme.entries.filter { theme -> json != null && (0 until json.length()).any { json.optString(it) == theme.name } }
            }
            val isColumns = selected == HomeLayoutKind.COLUMNS
            val hidden = buildSet {
                hiddenThemes.map(HomeSectionKey::theme).filterTo(this) { isColumns || !HomeLayoutKind.CAROUSEL.draws(it) }
                remove(HomeSectionKey.theme(HomeColumnTheme.PINNED_COLLECTION))
                if (isColumns) {
                    if (HomeColumnTheme.PINNED_COLLECTION in hiddenThemes) add(HomeSectionKey.everyOf(HomeSectionGroup.COLLECTION))
                    if (off(columns, KEY_LEGACY_PLATFORM_COLUMNS)) add(HomeSectionKey.everyOf(HomeSectionGroup.PLATFORM))
                } else if (off(rails, KEY_LEGACY_RECOMMENDATIONS)) {
                    add(HomeSectionKey.theme(HomeColumnTheme.RECOMMENDATIONS))
                }
                if (off(rails, KEY_LEGACY_LIBRARIES)) add(HomeSectionKey.everyOf(HomeSectionGroup.LIBRARY))
                if (off(rails, KEY_LEGACY_NEXT_UP)) add(HomeSectionKey.media(HomeMediaColumnKind.NEXT_UP))
                if (off(rails, KEY_LEGACY_CONTINUE_WATCHING, default = false)) {
                    add(HomeSectionKey.media(HomeMediaColumnKind.CONTINUE_WATCHING))
                }
            }
            return HomeSections(hidden = hidden)
        }

        private fun scrollArrangementOrNull(json: JSONObject?): ScrollArrangement? {
            val axis = json?.optString(KEY_SCROLL_AXIS)
                ?.let { name -> HomeScrollAxis.entries.firstOrNull { it.name == name } }
                ?: return null
            val lanes = json.optInt(KEY_LANE_COUNT, 0).takeIf { it > 0 } ?: return null
            return ScrollArrangement(axis, lanes)
        }

        private fun axisOrNull(json: JSONObject?, key: String): GridAxis? {
            if (json == null || !json.has(key)) return null
            return when (val raw = json.opt(key)) {
                is Number -> GridAxis.Fixed(raw.toInt().coerceIn(MIN_GRID_AXIS_COUNT, MAX_GRID_AXIS_COUNT))
                TOKEN_FILL -> GridAxis.Fill
                TOKEN_SCROLL -> GridAxis.Scroll
                else -> raw?.toString()?.toIntOrNull()
                    ?.let { GridAxis.Fixed(it.coerceIn(MIN_GRID_AXIS_COUNT, MAX_GRID_AXIS_COUNT)) }
            }
        }

        private fun GridAxis.toJsonValue(): Any = when (this) {
            is GridAxis.Fixed -> count
            GridAxis.Fill -> TOKEN_FILL
            GridAxis.Scroll -> TOKEN_SCROLL
        }
    }
}
