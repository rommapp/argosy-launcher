package com.nendo.argosy.ui.screens.media

import androidx.annotation.StringRes
import com.nendo.argosy.data.media.MediaAvailability
import com.nendo.argosy.data.preferences.MediaDownloadQuality
import com.nendo.argosy.data.repository.MediaTransferProgress
import com.nendo.argosy.domain.model.HomeColumnLabel
import com.nendo.argosy.ui.components.EpisodePickerState
import com.nendo.argosy.ui.detail.DetailZone
import com.nendo.argosy.ui.screens.home.ColumnsState
import com.nendo.argosy.ui.screens.home.HomeColumnUi
import com.nendo.argosy.ui.screens.home.HomeMediaUi
import com.nendo.argosy.ui.screens.home.HomeRowItem
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

enum class MediaDetailMode { MOVIE, SERIES }

enum class SeasonsRefresh { RUNNING, DONE, FAILED }

/**
 * One person credited on a title. [role] is the character an actor played and is absent for crew.
 * [imageUrl] is empty when the server holds no portrait.
 */
data class MediaCastUi(
    val personId: String,
    val name: String,
    val role: String? = null,
    val imageUrl: String = ""
)

/**
 * How much of a title is on this device. [downloaded] counts copies that have a file, [known] the
 * items this device has heard of, [pending] the ones queued or in flight, and [unavailable] how
 * many of the [downloaded] sit on storage that is not connected.
 */
data class MediaDownloadSummary(
    val downloaded: Int = 0,
    val known: Int = 0,
    val pending: Int = 0,
    val unavailable: Int = 0
) {
    val isComplete: Boolean get() = known > 0 && downloaded >= known
    val isPartial: Boolean get() = downloaded > 0 && !isComplete
    val hasAny: Boolean get() = downloaded > 0 || pending > 0
    val activeCount: Int get() = pending
}

enum class MediaDownloadStep { EPISODES, QUALITY, CONFIRM }

/**
 * One row of the download prompt. [key] identifies the row for the list that draws it.
 */
data class MediaDownloadOption(
    val key: String,
    val quality: MediaDownloadQuality? = null,
    val label: String,
    val supporting: String? = null,
    val enabled: Boolean = true,
    val isRemoval: Boolean = false
)

/**
 * The download choice, in the order it is asked: what to fetch, then at which quality.
 * [focusedIndex] belongs to the option steps; the chooser step keeps its own index in [episodes].
 */
data class MediaDownloadPrompt(
    val step: MediaDownloadStep,
    val title: String,
    val subtitle: String? = null,
    val options: List<MediaDownloadOption> = emptyList(),
    val focusedIndex: Int = 0,
    val targets: List<String> = emptyList(),
    val totalRuntimeTicks: Long = 0,
    val note: String? = null,
    val warning: String? = null,
    val episodes: EpisodePickerState = EpisodePickerState()
) {
    val focusedOption: MediaDownloadOption? get() = options.getOrNull(focusedIndex)
}

/**
 * What an Options menu is opened on: the title of a detail page, one of its episodes, or an item
 * of a library view.
 */
enum class MediaMenuTarget { TITLE, EPISODE, LIBRARY_ITEM }

/**
 * What an Options menu may offer, resolved from the screen before the menu is built.
 */
data class MediaMenuContext(
    val target: MediaMenuTarget = MediaMenuTarget.TITLE,
    val hasItem: Boolean = true,
    val isSeries: Boolean = false,
    val isDownloaded: Boolean = false,
    val canStartOver: Boolean = false,
    val canDownloadSeason: Boolean = false,
    val seasonHasDownloads: Boolean = false,
    val canRefreshEpisodes: Boolean = false,
    val hasLibrary: Boolean = false
)

/**
 * The focusable menu rows, in render order. An action with a button on the screen the menu opens
 * over is left out, and rows that remove something come last in their group.
 */
fun buildMediaMenu(ctx: MediaMenuContext): List<MediaMenuAction> = buildList {
    when (ctx.target) {
        MediaMenuTarget.LIBRARY_ITEM -> {
            if (ctx.hasItem) {
                add(MediaMenuAction.OpenDetails)
                add(MediaMenuAction.ToggleWatched)
                add(MediaMenuAction.ToggleFavorite)
                add(MediaMenuAction.Download)
                if (ctx.isDownloaded) add(MediaMenuAction.RemoveDownloads)
            }
            add(MediaMenuAction.RefreshLibrary)
        }
        MediaMenuTarget.TITLE -> {
            if (ctx.canStartOver) add(MediaMenuAction.StartOver)
            add(MediaMenuAction.ToggleWatched)
            if (ctx.isSeries) add(MediaMenuAction.Download)
            if (ctx.isDownloaded) add(MediaMenuAction.RemoveDownloads)
            if (ctx.canRefreshEpisodes) add(MediaMenuAction.RefreshSeries)
            if (ctx.hasLibrary) add(MediaMenuAction.GoToLibrary)
        }
        MediaMenuTarget.EPISODE -> {
            add(MediaMenuAction.ToggleWatched)
            add(MediaMenuAction.ToggleFavorite)
            add(if (ctx.isDownloaded) MediaMenuAction.RemoveDownloads else MediaMenuAction.Download)
            if (ctx.canDownloadSeason) add(MediaMenuAction.DownloadSeason)
            if (ctx.seasonHasDownloads) add(MediaMenuAction.RemoveSeasonDownloads)
        }
    }
}

sealed class MediaMenuAction {
    data object OpenDetails : MediaMenuAction()
    data object StartOver : MediaMenuAction()
    data object ToggleWatched : MediaMenuAction()
    data object ToggleFavorite : MediaMenuAction()
    data object Download : MediaMenuAction()
    data object RemoveDownloads : MediaMenuAction()
    data object DownloadSeason : MediaMenuAction()
    data object RemoveSeasonDownloads : MediaMenuAction()
    data object RefreshSeries : MediaMenuAction()
    data object RefreshLibrary : MediaMenuAction()
    data object GoToLibrary : MediaMenuAction()
}

/**
 * The open menu and what it acts on. The target is the item focused when the menu opened.
 */
data class MediaMenuState(
    val targetItemId: String,
    val title: String,
    val subtitle: String? = null,
    val target: MediaMenuTarget = MediaMenuTarget.TITLE,
    val targetIsSeries: Boolean = false,
    val actions: List<MediaMenuAction> = emptyList(),
    val focusedIndex: Int = 0,
    val targetPlayed: Boolean = false,
    val targetIsFavorite: Boolean = false,
    val isBusy: Boolean = false
) {
    val focusedAction: MediaMenuAction? get() = actions.getOrNull(focusedIndex)
}

/**
 * How strongly the artwork behind a media screen is drawn, from the Home background settings.
 * Percentages are kept as the settings screen states them.
 */
data class MediaBackdropSettings(
    val saturation: Int = FULL_PERCENT,
    val opacity: Int = FULL_PERCENT
)

data class MediaLibraryUi(
    val libraryId: String,
    val name: String,
    val isSeriesLibrary: Boolean,
    val itemCount: Int
)

data class MediaSeasonUi(
    val itemId: String,
    val name: String,
    val seasonNumber: Int?,
    val episodeCount: Int?
)

/**
 * One movie, series, or episode as the media screens draw it. [progressFraction] is zero for
 * anything unwatched and one for anything finished.
 */
data class MediaItemUi(
    val itemId: String,
    val libraryId: String? = null,
    val title: String,
    val posterUrl: String,
    val backdropUrl: String,
    val thumbUrl: String,
    val overview: String? = null,
    val year: Int? = null,
    val communityRating: Float? = null,
    val officialRating: String? = null,
    val genres: String? = null,
    val studios: String? = null,
    val seriesId: String? = null,
    val seriesName: String? = null,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val childCount: Int? = null,
    val isSeries: Boolean = false,
    val availability: MediaAvailability = MediaAvailability.NOT_DOWNLOADED,
    val resumeTicks: Long = 0,
    val runTimeTicks: Long? = null,
    val played: Boolean = false,
    val isFavorite: Boolean = false,
    val progressFraction: Float = 0f,
    val gradientColors: Pair<androidx.compose.ui.graphics.Color, androidx.compose.ui.graphics.Color>? = null
) {
    val hasResumePosition: Boolean get() = resumeTicks > 0 && !played

    val isPlayable: Boolean get() = !isSeries

    val isDownloaded: Boolean get() = availability.hasLocalCopy

    /**
     * Ticks still to play, or null when the item has no runtime or no position to resume.
     */
    val remainingTicks: Long?
        get() = runTimeTicks?.takeIf { hasResumePosition }?.let { (it - resumeTicks).coerceAtLeast(0) }

    /**
     * The item whose detail page describes this one: an episode's show, or the item itself.
     */
    val detailItemId: String get() = seriesId ?: itemId
}

/**
 * What the resume prompt needs to draw itself, free of any screen's state.
 */
data class MediaResumePrompt(
    val itemId: String,
    val title: String,
    val subtitle: String? = null,
    val resumeTicks: Long = 0
)

sealed interface MediaLibraryTab {
    val key: String

    data object UpNext : MediaLibraryTab {
        override val key: String get() = UP_NEXT_TAB_KEY
    }

    data class Library(val library: MediaLibraryUi) : MediaLibraryTab {
        override val key: String get() = library.libraryId
    }
}

enum class MediaLibraryView { UP_NEXT, POSTERS, SHOWS }

enum class MediaLibraryZone { HEADER, CONTENT }

enum class MediaShelfKind { CONTINUE_WATCHING, NEXT_UP }

data class MediaShelfUi(
    val kind: MediaShelfKind,
    val items: List<MediaItemUi>,
    val focusedIndex: Int = 0
) {
    val focusedItem: MediaItemUi? get() = items.getOrNull(focusedIndex)
}

/**
 * The media library. [selectedTabKey] is null until the player picks a tab, which shows the first
 * one. Header stops are the tabs in order and then the Search button. [items] is the open
 * library's titles, and [shows] the same titles as columns when the library holds shows.
 */
data class MediaLibraryUiState(
    val libraries: List<MediaLibraryUi> = emptyList(),
    val shelves: List<MediaShelfUi> = emptyList(),
    val selectedTabKey: String? = null,
    val zone: MediaLibraryZone = MediaLibraryZone.CONTENT,
    val headerIndex: Int = 0,
    val shelfIndex: Int = 0,
    val items: List<MediaItemUi> = emptyList(),
    val focusedIndex: Int = 0,
    val columnsCount: Int = DEFAULT_GRID_COLUMNS,
    val shows: ColumnsState = ColumnsState(),
    val showEpisodes: Map<String, List<MediaItemUi>> = emptyMap(),
    val transfers: Map<String, MediaTransferProgress> = emptyMap(),
    val isSignedIn: Boolean = true,
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    @StringRes val refreshLabel: Int? = null,
    val errorMessage: String? = null,
    val resumePrompt: MediaResumePrompt? = null,
    val menu: MediaMenuState? = null,
    val downloadPrompt: MediaDownloadPrompt? = null
) {
    val tabs: List<MediaLibraryTab>
        get() = buildList {
            if (shelves.isNotEmpty()) add(MediaLibraryTab.UpNext)
            libraries.forEach { add(MediaLibraryTab.Library(it)) }
        }

    val selectedTabIndex: Int get() = tabs.indexOfFirst { it.key == selectedTabKey }.coerceAtLeast(0)

    val selectedTab: MediaLibraryTab? get() = tabs.getOrNull(selectedTabIndex)

    val selectedLibrary: MediaLibraryUi? get() = (selectedTab as? MediaLibraryTab.Library)?.library

    val view: MediaLibraryView
        get() = when (val tab = selectedTab) {
            MediaLibraryTab.UpNext -> MediaLibraryView.UP_NEXT
            is MediaLibraryTab.Library ->
                if (tab.library.isSeriesLibrary) MediaLibraryView.SHOWS else MediaLibraryView.POSTERS
            null -> MediaLibraryView.POSTERS
        }

    val searchHeaderIndex: Int get() = tabs.size

    val focusedShelf: MediaShelfUi? get() = shelves.getOrNull(shelfIndex)

    /**
     * The show under the columns cursor, or null outside the Shows view.
     */
    val focusedShow: MediaItemUi?
        get() = shows.focusedColumn?.id
            ?.takeIf { view == MediaLibraryView.SHOWS }
            ?.let { id -> items.firstOrNull { it.itemId == id } }

    /**
     * The item the cursor is on: a shelf card, a poster, or the episode a show's column is turned
     * to, falling back to the show while its episodes are not loaded.
     */
    val focusedItem: MediaItemUi?
        get() = when (view) {
            MediaLibraryView.UP_NEXT -> focusedShelf?.focusedItem
            MediaLibraryView.POSTERS -> items.getOrNull(focusedIndex)
            MediaLibraryView.SHOWS -> focusedShow?.let { show ->
                val column = shows.focusedColumn
                val episode = column?.let { showEpisodes[show.itemId]?.getOrNull(shows.itemIndexOf(it)) }
                episode ?: show
            }
        }

    val isEmpty: Boolean
        get() = !isLoading && errorMessage == null && view != MediaLibraryView.UP_NEXT && items.isEmpty()
}

/**
 * The Shows columns: one per show, holding its loaded [episodes] or the show itself until they
 * arrive.
 */
fun buildShowColumns(
    shows: List<MediaItemUi>,
    episodes: Map<String, List<MediaItemUi>>
): List<HomeColumnUi> = shows.map { show ->
    val loaded = episodes[show.itemId].orEmpty()
    HomeColumnUi(
        id = show.itemId,
        label = HomeColumnLabel.Platform(name = show.title, shortName = show.title),
        items = if (loaded.isEmpty()) listOf(show.toShowColumnItem()) else loaded.map { it.toEpisodeColumnItem(show) },
        count = show.childCount ?: 0
    )
}

/**
 * This title as a poster tile draws it.
 */
fun MediaItemUi.toTileUi(): HomeMediaUi = HomeMediaUi(
    itemId = itemId,
    title = title,
    subtitle = year?.toString(),
    posterUrl = posterUrl,
    overview = overview,
    isSeries = isSeries,
    availability = availability,
    resumeTicks = if (hasResumePosition) resumeTicks else 0,
    progressFraction = progressFraction,
    gradientColors = gradientColors
)

/**
 * A show as its column draws it at rest: the poster through the window.
 */
fun MediaItemUi.toShowColumnItem(): HomeRowItem = HomeRowItem.Media(toTileUi())

private fun MediaItemUi.toEpisodeColumnItem(show: MediaItemUi): HomeRowItem = HomeRowItem.Media(
    HomeMediaUi(
        itemId = itemId,
        title = title,
        subtitle = null,
        posterUrl = show.posterUrl,
        overview = overview,
        backdropUrl = thumbUrl.takeIf { it.isNotBlank() } ?: show.backdropUrl.takeIf { it.isNotBlank() },
        seriesId = show.itemId,
        isEpisode = true,
        availability = availability,
        resumeTicks = resumeTicks,
        progressFraction = progressFraction
    )
)

data class MediaDetailUiState(
    val item: MediaItemUi? = null,
    val mode: MediaDetailMode = MediaDetailMode.MOVIE,
    val focus: MediaDetailFocus = MediaDetailFocus(),
    val narrow: Boolean = false,
    val seasons: List<MediaSeasonUi> = emptyList(),
    val seasonIndex: Int = 0,
    val episodes: List<MediaItemUi> = emptyList(),
    val cast: List<MediaCastUi> = emptyList(),
    val similar: List<MediaItemUi> = emptyList(),
    val transfers: Map<String, MediaTransferProgress> = emptyMap(),
    val isLoading: Boolean = true,
    val isLoadingEpisodes: Boolean = false,
    val errorMessage: String? = null,
    val episodesErrorMessage: String? = null,
    val seasonsRefresh: SeasonsRefresh = SeasonsRefresh.DONE,
    val resumePrompt: MediaResumePrompt? = null,
    val downloadSummary: MediaDownloadSummary = MediaDownloadSummary(),
    val downloadPrompt: MediaDownloadPrompt? = null,
    val menu: MediaMenuState? = null
) {
    val selectedSeason: MediaSeasonUi? get() = seasons.getOrNull(seasonIndex)
    val hasSeasons: Boolean get() = mode == MediaDetailMode.SERIES && seasons.isNotEmpty()

    /**
     * What focus can move over for the content that has arrived. A show always has an Episodes
     * section; Cast and More Like This appear once they hold something.
     */
    val layout: MediaDetailLayout
        get() {
            val tokens = ComponentDefaults.MediaDetail
            return MediaDetailLayout(
                sections = buildList {
                    add(MediaDetailSection.OVERVIEW)
                    if (mode == MediaDetailMode.SERIES) add(MediaDetailSection.EPISODES)
                    if (cast.isNotEmpty()) add(MediaDetailSection.CAST)
                    if (similar.isNotEmpty()) add(MediaDetailSection.SIMILAR)
                },
                overviewStops = buildList {
                    add(MediaOverviewStop.OPTIONS)
                    add(MediaOverviewStop.FAVORITE)
                    if (mode == MediaDetailMode.MOVIE) add(MediaOverviewStop.DOWNLOAD)
                    add(MediaOverviewStop.PLAY)
                    if (item?.overview != null) add(MediaOverviewStop.DESCRIPTION)
                },
                seasonCount = if (hasSeasons) seasons.size else 0,
                seasonIndex = seasonIndex,
                episodeCount = episodes.size,
                castCount = cast.size,
                castColumns = if (narrow) tokens.castColumnsNarrow else tokens.castColumns,
                similarCount = similar.size,
                similarColumns = if (narrow) tokens.similarColumnsNarrow else tokens.similarColumns
            )
        }

    val shownFocus: MediaDetailFocus get() = focus.within(layout)

    val focusedEpisode: MediaItemUi? get() = layout.episodeRow(shownFocus)?.let { episodes.getOrNull(it) }

    val focusedSimilar: MediaItemUi?
        get() = shownFocus
            .takeIf { it.section == MediaDetailSection.SIMILAR && it.zone == DetailZone.SECTION }
            ?.let { similar.getOrNull(it.index) }

    val seasonsLoading: Boolean get() = seasonsRefresh == SeasonsRefresh.RUNNING && seasons.isEmpty()

    val seasonsUnavailable: Boolean get() = seasonsRefresh == SeasonsRefresh.FAILED && seasons.isEmpty()

    fun seasonsRefreshStarted(): MediaDetailUiState = copy(seasonsRefresh = SeasonsRefresh.RUNNING)

    fun seasonsRefreshEnded(arrived: Boolean): MediaDetailUiState =
        copy(seasonsRefresh = if (arrived) SeasonsRefresh.DONE else SeasonsRefresh.FAILED)

    fun withSeasons(seasons: List<MediaSeasonUi>, seasonIndex: Int): MediaDetailUiState = copy(
        seasons = seasons,
        seasonIndex = seasonIndex.coerceAtMost((seasons.size - 1).coerceAtLeast(0))
    )

    /**
     * What a press on Play starts. For a show that is the episode the viewer is up to.
     */
    val playTarget: MediaItemUi?
        get() = when (mode) {
            MediaDetailMode.MOVIE -> item
            MediaDetailMode.SERIES -> episodes.firstOrNull { it.hasResumePosition }
                ?: episodes.firstOrNull { !it.played }
                ?: episodes.firstOrNull()
        }
}

const val DEFAULT_GRID_COLUMNS = 5

const val FULL_PERCENT = 100

const val UP_NEXT_TAB_KEY = "up-next"
