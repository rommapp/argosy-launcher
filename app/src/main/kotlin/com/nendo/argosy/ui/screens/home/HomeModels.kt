package com.nendo.argosy.ui.screens.home

import android.content.Context
import android.content.Intent
import androidx.annotation.StringRes
import com.nendo.argosy.R
import com.nendo.argosy.data.emulator.EmulatorDetector
import com.nendo.argosy.data.local.entity.PlatformEntity
import com.nendo.argosy.data.local.entity.getDisplayName
import com.nendo.argosy.data.media.MediaAvailability
import com.nendo.argosy.data.model.SortableProps
import com.nendo.argosy.data.platform.PlatformDefinitions
import com.nendo.argosy.data.preferences.HomeBackground
import com.nendo.argosy.domain.model.HomeColumnTheme
import com.nendo.argosy.domain.model.HomeMediaColumnKind
import com.nendo.argosy.domain.model.HomeSection
import com.nendo.argosy.domain.model.HomeSectionKey
import com.nendo.argosy.domain.model.HomeSectionKind
import com.nendo.argosy.domain.model.HomeSections
import com.nendo.argosy.domain.model.PinnedCollection
import com.nendo.argosy.domain.model.customCover
import com.nendo.argosy.domain.model.draws
import com.nendo.argosy.domain.model.stackSource
import com.nendo.argosy.domain.usecase.collection.CategoryType
import com.nendo.argosy.ui.common.groundGameId
import com.nendo.argosy.ui.screens.common.DiscPickerState
import com.nendo.argosy.ui.screens.common.SyncOverlayState
import com.nendo.argosy.ui.screens.gamedetail.CollectionItemUi
import com.nendo.argosy.ui.screens.home.overview.HomeSectionSet
import com.nendo.argosy.ui.screens.home.overview.overviewCards

data class GameDownloadIndicator(
    val isDownloading: Boolean = false,
    val isExtracting: Boolean = false,
    val isPaused: Boolean = false,
    val isQueued: Boolean = false,
    val progress: Float = 0f,
    val isStalled: Boolean = false,
    val needsAttention: Boolean = false,
    val isConverting: Boolean = false
) {
    /**
     * Whether work is moving right now. Paused is not active: nothing is progressing, and a cover
     * that keeps rippling over a stopped download states the opposite of what is true.
     */
    val isActive: Boolean get() = isDownloading || isExtracting || isQueued

    /**
     * Whether the cover should be drawn as a part-finished copy at all. Wider than [isActive],
     * because a paused transfer still has bytes on disk worth showing - it is stilled, not gone.
     */
    val isShown: Boolean get() = isActive || isPaused

    val hasMark: Boolean get() = isShown || needsAttention

    companion object {
        val NONE = GameDownloadIndicator()
    }
}

/**
 * The same indicator a game tile gets, for a title being fetched. A series answers for whatever
 * episode of it is on the way, so the row a viewer is looking at is the one that shows the work.
 */
fun Map<String, com.nendo.argosy.data.repository.MediaTransferProgress>.indicatorFor(
    media: HomeMediaUi
): GameDownloadIndicator {
    val transfer = this[media.itemId]
        ?: media.seriesId?.let { this[it] }
        ?: return GameDownloadIndicator.NONE
    return GameDownloadIndicator(
        isDownloading = !transfer.isPaused,
        isPaused = transfer.isPaused,
        progress = transfer.fraction
    )
}

/**
 * How deep the resume rail runs on the carousel. A rail is walked one cover at a time, so it stays
 * short and ends in the way into the full list; a grid shows the whole shelf at once and does not.
 */
private const val CAROUSEL_RECENT_LIMIT = 10

/**
 * What a library link tile shows: how many games its filters match, one of them to draw a cover
 * from, and the platform and genre names naming the filter.
 */
data class LibraryLinkTileUi(
    val gameCount: Int = 0,
    val coverGameId: Long? = null,
    val gameIds: List<Long> = emptyList(),
    val platformNames: List<String> = emptyList(),
    val genres: List<String> = emptyList(),
    val series: List<String> = emptyList(),
    val source: com.nendo.argosy.data.model.SourceFilter =
        com.nendo.argosy.data.model.SourceFilter.ALL,
    val players: com.nendo.argosy.domain.model.PlayerCountBucket? = null
)

fun Map<Long, List<Long>>.stackGameCounts(): Map<Long, Int> =
    mapValues { (_, ids) -> ids.size }

/**
 * A folder tile resolved for drawing: how many members it holds and the games among them, in folder
 * order, which its mosaic and the presentation screen draw from.
 */
data class FolderTileUi(
    val memberCount: Int = 0,
    val gameIds: List<Long> = emptyList()
)

data class HomeGameUi(
    val id: Long,
    val title: String,
    val platformId: Long,
    val platformSlug: String,
    val platformDisplayName: String,
    val platformShortName: String,
    val coverPath: String?,
    val coverAspectRatio: Float? = null,
    val gradientColors: Pair<androidx.compose.ui.graphics.Color, androidx.compose.ui.graphics.Color>? = null,
    val backgroundPath: String?,
    val backgroundIsScreenshotOrArt: Boolean = false,
    val boxBackPath: String? = null,
    val boxSpinePath: String? = null,
    val box3dPath: String? = null,
    val logoPath: String? = null,
    val developer: String?,
    val releaseYear: Int?,
    val genre: String?,
    val isFavorite: Boolean,
    val isDownloaded: Boolean,
    val playableWithoutFile: Boolean = false,
    val canRemoveOriginal: Boolean = false,
    val isRommGame: Boolean = false,
    val isUserLibrary: Boolean = false,
    val managingLauncherName: String? = null,
    val canRemoveFromLibrary: Boolean = false,
    val isSteamGame: Boolean = false,
    val rating: Float? = null,
    val userRating: Int = 0,
    val userDifficulty: Int = 0,
    val achievementCount: Int = 0,
    val earnedAchievementCount: Int = 0,
    val downloadIndicator: GameDownloadIndicator = GameDownloadIndicator.NONE,
    val isAndroidApp: Boolean = false,
    val packageName: String? = null,
    val needsInstall: Boolean = false,
    val youtubeVideoId: String? = null,
    val videoNormalizedPath: String? = null,
    val isNew: Boolean = false,
    val isHidden: Boolean = false,
    val sortTitle: String = "",
    val franchises: String? = null,
    val addedAt: Long? = null,
    val playCount: Int = 0,
    val playTimeMinutes: Int = 0,
    val lastPlayedAt: Long? = null,
    val isPlayable: Boolean = isDownloaded,
    val description: String? = null,
    val status: String? = null,
    val titleId: String? = null,
    val igdbId: Long? = null,
    val timeToBeatMainSec: Int? = null,
    val timeToBeatExtraSec: Int? = null,
    val timeToBeatCompletionistSec: Int? = null,
    val players: String? = null
) {
    val hasLocalFile: Boolean get() = isDownloaded && !playableWithoutFile
}

object HomeGameUiSortProps : SortableProps<HomeGameUi> {
    override fun isInstalled(item: HomeGameUi) = item.isDownloaded
    override fun isFavorite(item: HomeGameUi) = item.isFavorite
    override fun sortTitle(item: HomeGameUi) = item.sortTitle
    override fun rating(item: HomeGameUi) = item.rating
    override fun userRating(item: HomeGameUi) = item.userRating
    override fun userDifficulty(item: HomeGameUi) = item.userDifficulty
    override fun releaseYear(item: HomeGameUi) = item.releaseYear
    override fun playCount(item: HomeGameUi) = item.playCount
    override fun playTimeMinutes(item: HomeGameUi) = item.playTimeMinutes
    override fun lastPlayedEpochMilli(item: HomeGameUi) = item.lastPlayedAt
    override fun addedAtEpochMilli(item: HomeGameUi) = item.addedAt ?: 0L
}

/**
 * One tile on a media row.
 *
 * The tile and the thing it plays are deliberately not the same item: for an episode the tile wears
 * the show's poster and the show's name, because that is how someone recognises what they are
 * watching, while [itemId] is the episode the server said to play. [subtitle] carries the episode
 * that confirm will actually start, so the tile never hides which one that is.
 *
 * [resumeTicks] is zero for anything not yet started, which is the normal case on the Next Up rail:
 * the episode after a finished one has never been played, so there is nothing to resume and confirm
 * simply starts it.
 *
 * A series tile stands for a whole show rather than one position in it, so [itemId] is the series
 * and the episode a press starts has to be worked out. [resumeItemId] carries that episode for the
 * one case it is known without asking anything -- a show the Continue Watching rail is already
 * holding a part-watched episode of -- which is what lets the footer promise Resume and mean it.
 */
data class HomeMediaUi(
    val itemId: String,
    val title: String,
    val subtitle: String?,
    val posterUrl: String,
    val overview: String? = null,
    val backdropUrl: String? = null,
    val seriesId: String? = null,
    val isEpisode: Boolean = false,
    val isSeries: Boolean = false,
    val availability: MediaAvailability = MediaAvailability.NOT_DOWNLOADED,
    val resumeTicks: Long = 0,
    val progressFraction: Float = 0f,
    val resumeItemId: String? = null,
    val gradientColors: Pair<androidx.compose.ui.graphics.Color, androidx.compose.ui.graphics.Color>? = null
) {
    val hasResumePosition: Boolean get() = resumeTicks > 0

    val isDownloaded: Boolean get() = availability.hasLocalCopy

    /**
     * The item a resume prompt is about. A series tile is asking about the episode it would resume,
     * never about the show, because starting a show over is not a thing the player can be told to do.
     */
    val resumeTargetId: String get() = resumeItemId ?: itemId

    /**
     * What opening the details of this tile should show. An episode's details are its show's, since
     * that is where the seasons and the rest of the episodes are.
     */
    val detailItemId: String get() = seriesId ?: itemId
}

sealed class HomeRowItem {
    data class Game(val game: HomeGameUi) : HomeRowItem()
    data class Media(val media: HomeMediaUi) : HomeRowItem()
    data class ViewAll(
        val platformId: Long? = null,
        val platformName: String? = null,
        val logoPath: String? = null,
        val sourceFilter: String? = null
    ) : HomeRowItem()

    /**
     * The Overview card that opens [row].
     */
    data class Section(val row: HomeRow, val section: HomeSection) : HomeRowItem()

    val artworkGradient: Pair<androidx.compose.ui.graphics.Color, androidx.compose.ui.graphics.Color>?
        get() = when (this) {
            is Game -> game.gradientColors
            is Media -> media.gradientColors
            is ViewAll, is Section -> null
        }
}

data class HomePlatformUi(
    val id: Long,
    val slug: String,
    val name: String,
    val shortName: String,
    val displayName: String,
    val logoPath: String?,
    val hasEmulator: Boolean = true,
    val fsSlug: String? = null
) {
    val sectionKey: HomeSectionKey get() = HomeSectionKey.platform(slug, fsSlug)
}

fun PlatformEntity.toHomePlatformUi(emulatorDetector: EmulatorDetector) = HomePlatformUi(
    id = id,
    slug = slug,
    name = name,
    shortName = shortName,
    displayName = getDisplayName(),
    logoPath = logoPath,
    hasEmulator = emulatorDetector.hasAnyEmulator(slug),
    fsSlug = fsSlug
)

/**
 * One row on the home surface.
 *
 * A row that repeats carries the thing it repeats over, the way [Platform] carries a position in the
 * platform list; [MediaLibrary] is the same shape because the libraries a media server offers are
 * discovered at runtime and there is no fixed set of them to name here.
 *
 * [shortLabelRes] is the breadcrumb wording for a row that always reads the same way. A row named
 * after something in the library carries none, and [HomeUiState.shortLabelFor] answers for it.
 */
sealed class HomeRow(
    val kind: HomeSectionKind,
    @StringRes val shortLabelRes: Int? = null
) {
    data object Overview :
        HomeRow(HomeSectionKind.OVERVIEW, R.string.home_breadcrumb_overview)
    data object Favorites :
        HomeRow(HomeSectionKind.FAVORITES, R.string.home_breadcrumb_favorites)
    data class Platform(val index: Int) : HomeRow(HomeSectionKind.PLATFORM)
    data object Continue :
        HomeRow(HomeSectionKind.CONTINUE, R.string.home_breadcrumb_continue)
    data object Recommendations :
        HomeRow(HomeSectionKind.RECOMMENDATIONS, R.string.home_breadcrumb_recommendations)
    data object Android : HomeRow(HomeSectionKind.ANDROID)
    data object Steam : HomeRow(HomeSectionKind.STEAM)
    data object ContinueWatching :
        HomeRow(HomeSectionKind.CONTINUE_WATCHING, R.string.home_breadcrumb_continue_watching)
    data object NextUp :
        HomeRow(HomeSectionKind.NEXT_UP, R.string.home_breadcrumb_next_up)
    data class MediaLibrary(val index: Int) : HomeRow(HomeSectionKind.MEDIA_LIBRARY)
    data class PinnedRegular(val pinId: Long, val collectionId: Long, val name: String) :
        HomeRow(HomeSectionKind.PINNED_REGULAR)
    data class PinnedVirtual(val pinId: Long, val type: CategoryType, val name: String) :
        HomeRow(HomeSectionKind.PINNED_VIRTUAL)
}

data class AppBarLaunchMenu(
    val packageName: String,
    val label: String,
    val rows: List<com.nendo.argosy.ui.components.AppMenuRow>,
    val focusIndex: Int = 0,
    val isPinned: Boolean = false
)

data class HomeUiState(
    val homeApps: List<String> = emptyList(),
    val appBarFocused: Boolean = false,
    val appBarIndex: Int = 0,
    val appBarToolsOpen: Boolean = false,
    val appBarToolIndex: Int = 1,
    val appBarMenu: AppBarLaunchMenu? = null,
    val platforms: List<HomePlatformUi> = emptyList(),
    val platformItems: List<HomeRowItem> = emptyList(),
    val platformItemsFor: Long? = null,
    val focusedGameIndex: Int = 0,
    val recentGames: List<HomeGameUi> = emptyList(),
    val favoriteGames: List<HomeGameUi> = emptyList(),
    val recommendedGames: List<HomeGameUi> = emptyList(),
    val androidGames: List<HomeGameUi> = emptyList(),
    val steamGames: List<HomeGameUi> = emptyList(),
    val pinnedCollections: List<PinnedCollection> = emptyList(),
    val pinnedGames: Map<Long, List<HomeGameUi>> = emptyMap(),
    val pinnedGamesLoading: Set<Long> = emptySet(),
    val nextUpMedia: List<HomeMediaUi> = emptyList(),
    val continueWatchingMedia: List<HomeMediaUi> = emptyList(),
    val favoriteMedia: List<HomeMediaUi> = emptyList(),
    val mediaLibraries: List<com.nendo.argosy.ui.screens.media.MediaLibraryUi> = emptyList(),
    val mediaLibraryItems: List<HomeMediaUi> = emptyList(),
    val mediaLibraryItemsFor: String? = null,
    val mediaLibrariesLoaded: Boolean = false,
    val isMediaSignedIn: Boolean = false,
    val isMediaLoading: Boolean = false,
    val sections: HomeSections = HomeSections(),
    val platformSets: Map<HomeSectionKey, HomeSectionSet> = emptyMap(),
    val isEditingSections: Boolean = false,
    val currentRow: HomeRow = HomeRow.Continue,
    val carouselConfig: com.nendo.argosy.domain.model.CarouselConfig =
        com.nendo.argosy.domain.model.CarouselConfig(),
    val carouselRow: com.nendo.argosy.ui.screens.home.carousel.CarouselFocusRow =
        com.nendo.argosy.ui.screens.home.carousel.CarouselFocusRow.COVERS,
    val friendsActivity: Map<Int, List<com.nendo.argosy.data.social.FriendActivity>> = emptyMap(),
    val gamesConfig: com.nendo.argosy.domain.model.GamesLayoutConfig =
        com.nendo.argosy.domain.model.GamesLayoutConfig(),
    val gamesFocus: com.nendo.argosy.ui.gamesview.GamesViewFocus =
        com.nendo.argosy.ui.gamesview.GamesViewFocus(),
    val boxArt3d: Boolean = false,
    val installedOnlyHome: Boolean = false,
    val newBadgePlacement: com.nendo.argosy.data.preferences.NewBadgePlacement =
        com.nendo.argosy.data.preferences.NewBadgePlacement.RIGHT,
    val layoutKind: com.nendo.argosy.domain.model.HomeLayoutKind =
        com.nendo.argosy.domain.model.HomeLayoutKind.CAROUSEL,
    val columnsConfig: com.nendo.argosy.domain.model.ColumnsConfig =
        com.nendo.argosy.domain.model.ColumnsConfig(),
    val customGrid: com.nendo.argosy.ui.components.CustomGridState =
        com.nendo.argosy.ui.components.CustomGridState(),
    val tileGames: Map<Long, HomeGameUi> = emptyMap(),
    val tileCollections: Map<Long, com.nendo.argosy.ui.components.TileCollectionUi> = emptyMap(),
    val tileApps: Map<String, String> = emptyMap(),
    val tileLibraryLinks: Map<Long, LibraryLinkTileUi> = emptyMap(),
    val tileStacks: Map<Long, List<Long>> = emptyMap(),
    val tileFolders: Map<Long, FolderTileUi> = emptyMap(),
    val tileShowcases: Map<Long, com.nendo.argosy.ui.dualscreen.PresentationSlot.PlatformShowcase> =
        emptyMap(),
    val tileMedia: Map<String, HomeMediaUi> = emptyMap(),
    val pendingTileIds: Set<Long> = emptySet(),
    val columns: ColumnsState = ColumnsState(),
    val continueGameId: Long? = null,
    val runningOrder: Map<Long, Int> = emptyMap(),
    val raTileSummaries: Map<Long, com.nendo.argosy.domain.model.RaTileContent> = emptyMap(),
    val isLoading: Boolean = true,
    val serverState: com.nendo.argosy.data.remote.romm.ServerState =
        com.nendo.argosy.data.remote.romm.ServerState.NOT_CONFIGURED,
    val showGameMenu: Boolean = false,
    val gameMenuDisplays: List<com.nendo.argosy.ui.components.AppLaunchTarget> = emptyList(),
    val gameMenuHasSiblingGroup: Boolean = false,
    val gameMenuStream: com.nendo.argosy.ui.screens.stream.StreamOffer? = null,
    val gameMenuRunning: com.nendo.argosy.ui.common.RunningGameUi? = null,
    val gameMenuMoveTargets: List<com.nendo.argosy.ui.screens.running.RunningMoveTarget> = emptyList(),
    val showAddToCollectionModal: Boolean = false,
    val collectionGameId: Long? = null,
    val collections: List<CollectionItemUi> = emptyList(),
    val collectionModalFocusIndex: Int = 0,
    val showCreateCollectionDialog: Boolean = false,
    val repairedCoverPaths: Map<Long, String> = emptyMap(),
    val homeArtBlur: Int = 0,
    val backgroundSaturation: Int = 100,
    val backgroundOpacity: Int = 100,
    val customBackgroundPath: String? = null,
    val homeBackground: HomeBackground = HomeBackground.GAME_ART,
    val syncOverlayState: SyncOverlayState? = null,
    val discPickerState: DiscPickerState? = null,
    val discPickerFocusIndex: Int = 0,
    val memcardPickerState: com.nendo.argosy.ui.screens.common.MemcardPickerState? = null,
    val memcardPickerFocusIndex: Int = 0,
    val changelogEntry: com.nendo.argosy.domain.model.ChangelogEntry? = null,
    val changelogFocus: com.nendo.argosy.ui.components.ChangelogButton =
        com.nendo.argosy.ui.components.ChangelogButton.OFFER,
    val inputTourOpen: Boolean = false,
    val classicOffer: com.nendo.argosy.ui.screens.home.delegates.ClassicOfferFocus? = null,
    val videoPreviewPhase: com.nendo.argosy.ui.screens.home.delegates.VideoPreviewPhase =
        com.nendo.argosy.ui.screens.home.delegates.VideoPreviewPhase.IDLE,
    val videoPreviewClip: com.nendo.argosy.ui.components.GameVideoClip? = null,
    val muteVideoPreview: Boolean = com.nendo.argosy.ui.theme.generated.ComponentDefaults.Background.videoWallpaperMuted,
    val videoWallpaperEnabled: Boolean = false,
    val videoWallpaperDelayMs: Long = 3000L,
    val videoWallpaperStyle: com.nendo.argosy.data.preferences.VideoWallpaperStyle =
        com.nendo.argosy.data.preferences.VideoWallpaperStyle.FULL_SCREEN,
    val videoWallpaperDim: com.nendo.argosy.data.preferences.VideoWallpaperDim =
        com.nendo.argosy.data.preferences.VideoWallpaperDim.MEDIUM
) {
    val isVideoPreviewActive: Boolean get() = videoPreviewPhase.isActive

    val videoBehindMenu: Boolean
        get() = videoWallpaperStyle == com.nendo.argosy.data.preferences.VideoWallpaperStyle.BEHIND_MENU

    val isVideoFullScreen: Boolean get() = isVideoPreviewActive && !videoBehindMenu

    val isVideoPreviewLoading: Boolean
        get() = videoPreviewPhase == com.nendo.argosy.ui.screens.home.delegates.VideoPreviewPhase.LOADING

    val videoPreviewId: String? get() = videoPreviewClip?.key

    /**
     * Whether the preview hides the header and footer. Columns hides them once expanded, the other
     * layouts while the clip plays full screen.
     */
    val videoChromeHidden: Boolean
        get() = when (layoutKind) {
            com.nendo.argosy.domain.model.HomeLayoutKind.COLUMNS -> videoPreviewPhase.isExpanded
            com.nendo.argosy.domain.model.HomeLayoutKind.CAROUSEL,
            com.nendo.argosy.domain.model.HomeLayoutKind.RETRO,
            com.nendo.argosy.domain.model.HomeLayoutKind.AUTO_GRID,
            com.nendo.argosy.domain.model.HomeLayoutKind.CUSTOM_GRID -> isVideoFullScreen
        }

    val isVideoTakeoverEngaged: Boolean
        get() = layoutKind == com.nendo.argosy.domain.model.HomeLayoutKind.COLUMNS && videoPreviewPhase.isExpanded

    /**
     * The rows on offer, in the player's order. The order [HomeSectionKind] declares stands until
     * they change it.
     */
    val availableRows: List<HomeRow> by lazy {
        val rows = buildList {
            HomeSectionKind.LEADING.forEach { kind -> fixedRow(kind)?.let { add(it) } }
            HomeSectionKind.REPEATING.forEach { kind -> addAll(repeatingRows(kind)) }
            HomeSectionKind.TRAILING.forEach { kind -> fixedRow(kind)?.let { add(it) } }
        }.mapNotNull { row -> sectionKeyOf(row)?.let { it to row } }
        val byKey = rows.groupBy({ it.first }, { it.second })
        val shown = sections.shown(rows.map { it.first }).flatMap { byKey.getValue(it) }
        if (shown == listOf(HomeRow.Overview)) emptyList() else shown
    }

    val isOverview: Boolean get() = currentRow == HomeRow.Overview && layoutKind.draws(HomeSectionKey.OVERVIEW)

    fun sectionKeyOf(row: HomeRow): HomeSectionKey? = when (row) {
        HomeRow.Overview -> HomeSectionKey.OVERVIEW
        HomeRow.Continue -> HomeSectionKey.theme(HomeColumnTheme.CONTINUE)
        HomeRow.Recommendations -> HomeSectionKey.theme(HomeColumnTheme.RECOMMENDATIONS)
        HomeRow.Favorites -> HomeSectionKey.theme(HomeColumnTheme.FAVORITES)
        HomeRow.Android -> HomeSectionKey.ANDROID
        HomeRow.Steam -> HomeSectionKey.STEAM
        is HomeRow.Platform -> platforms.getOrNull(row.index)?.sectionKey
        is HomeRow.PinnedRegular -> pinnedCollections.firstOrNull { it.id == row.pinId }?.let(HomeSectionKey::collection)
        is HomeRow.PinnedVirtual -> pinnedCollections.firstOrNull { it.id == row.pinId }?.let(HomeSectionKey::collection)
        is HomeRow.MediaLibrary -> mediaLibraries.getOrNull(row.index)?.let { HomeSectionKey.library(it.libraryId) }
        HomeRow.ContinueWatching -> HomeSectionKey.media(HomeMediaColumnKind.CONTINUE_WATCHING)
        HomeRow.NextUp -> HomeSectionKey.media(HomeMediaColumnKind.NEXT_UP)
    }

    private fun fixedRow(kind: HomeSectionKind): HomeRow? = when (kind) {
        HomeSectionKind.OVERVIEW -> HomeRow.Overview.takeIf { layoutKind.draws(HomeSectionKey.OVERVIEW) }
        HomeSectionKind.CONTINUE -> HomeRow.Continue.takeIf { recentGames.isNotEmpty() }
        HomeSectionKind.RECOMMENDATIONS ->
            HomeRow.Recommendations.takeIf { recommendedGames.isNotEmpty() }
        HomeSectionKind.FAVORITES -> HomeRow.Favorites.takeIf { hasFavorites }
        HomeSectionKind.ANDROID -> HomeRow.Android.takeIf { androidGames.isNotEmpty() }
        HomeSectionKind.STEAM -> HomeRow.Steam.takeIf { steamGames.isNotEmpty() }
        HomeSectionKind.CONTINUE_WATCHING ->
            HomeRow.ContinueWatching.takeIf { showsMediaRows }
        HomeSectionKind.NEXT_UP -> HomeRow.NextUp.takeIf { showsMediaRows }
        else -> null
    }

    /**
     * The rows one repeating kind contributes.
     *
     * The two pinned kinds share a single display order rather than running one after the other, so
     * the whole pinned run is built at the first of them and the second contributes nothing; sorting
     * each kind separately would split a hand-ordered set of pins into two blocks.
     */
    private fun repeatingRows(kind: HomeSectionKind): List<HomeRow> = when (kind) {
        HomeSectionKind.PLATFORM -> platforms.indices.map { HomeRow.Platform(it) }
        HomeSectionKind.PINNED_REGULAR -> pinnedRows
        HomeSectionKind.PINNED_VIRTUAL -> emptyList()
        HomeSectionKind.MEDIA_LIBRARY ->
            if (showsMediaRows) {
                mediaLibraries.indices.map { HomeRow.MediaLibrary(it) }
            } else {
                emptyList()
            }
        else -> emptyList()
    }

    private val pinnedRows: List<HomeRow>
        get() = pinnedCollections.sortedByDescending { it.displayOrder }.map { pinned ->
            when (pinned) {
                is PinnedCollection.Regular ->
                    HomeRow.PinnedRegular(pinned.id, pinned.collectionId, pinned.displayName)
                is PinnedCollection.Virtual ->
                    HomeRow.PinnedVirtual(pinned.id, pinned.type, pinned.categoryName)
            }
        }

    private val showsMediaRows: Boolean get() = isMediaSignedIn && !isGamesLayout

    private val isGamesLayout: Boolean
        get() = layoutKind == com.nendo.argosy.domain.model.HomeLayoutKind.AUTO_GRID

    /**
     * The door under the cursor as the Games layout shows it. Built once per state.
     */
    val gamesSet: com.nendo.argosy.ui.screens.home.games.HomeGamesSet by lazy {
        com.nendo.argosy.ui.screens.home.games.homeGamesSet(rowItems, gamesConfig.count)
    }

    /**
     * The titles among the favourites, which is nothing at all without a media account. Marking a
     * title a favourite writes to the media server, so the row can only speak for an account that is
     * signed in; the flags are not lost while it is not, they simply have nobody to belong to.
     */
    val favoriteMediaShown: List<HomeMediaUi>
        get() = if (isMediaSignedIn && !isGamesLayout) favoriteMedia else emptyList()

    /**
     * Whether the Favorites row stands. Either kind alone is enough: a library of favourite shows
     * and no favourite games is still a set of favourites, and hiding the row for it would be the
     * same write-only button the media half was before it had anywhere to appear.
     */
    val hasFavorites: Boolean
        get() = favoriteGames.isNotEmpty() || favoriteMediaShown.isNotEmpty()

    /**
     * Whether the row under the cursor is still one of the rows on offer.
     *
     * A library row is held while the library listing has not arrived: until then there are no
     * library rows to be found among the available ones, and a row restored from saved state would be
     * discarded a moment before the row it names comes into existence.
     */
    val holdsCurrentRow: Boolean
        get() = when {
            currentRow in availableRows -> true
            currentRow is HomeRow.MediaLibrary -> !mediaLibrariesLoaded
            else -> false
        }

    val currentPlatform: HomePlatformUi?
        get() = (currentRow as? HomeRow.Platform)?.let { platforms.getOrNull(it.index) }

    val currentMediaLibrary: com.nendo.argosy.ui.screens.media.MediaLibraryUi?
        get() = (currentRow as? HomeRow.MediaLibrary)?.let { mediaLibraries.getOrNull(it.index) }

    val isPlatformRowLoading: Boolean
        get() = currentRow is HomeRow.Platform && platformItemsFor != currentPlatform?.id

    /**
     * The Continue row in its shown order: games left running first, in the Resume list's order,
     * then the rest by last played.
     */
    val continueGames: List<HomeGameUi>
        get() = if (runningOrder.isEmpty()) {
            recentGames
        } else {
            recentGames.sortedBy { runningOrder[it.id] ?: Int.MAX_VALUE }
        }

    /**
     * What the row under the cursor holds, in the order it is walked.
     *
     * Favorites is the one row carrying both kinds, and they run one after the other -- games, then
     * titles -- rather than being interleaved, the way search holds its two kinds apart. There is no
     * sort key both answer to: a game orders by its sort title and a title by the server's own, so
     * any merged order would be invented here and would shuffle on every refresh. Games lead because
     * the row was theirs, and an existing shelf should not move when titles start appearing after it.
     */
    fun friendsFor(game: HomeGameUi?): List<com.nendo.argosy.data.social.FriendActivity> =
        game?.igdbId?.let { friendsActivity[it.toInt()] }.orEmpty()

    val currentItems: List<HomeRowItem>
        get() = if (isGamesLayout && !isOverview) gamesSet.items else rowItems

    private val rowItems: List<HomeRowItem>
        get() = when {
            sectionKeyOf(currentRow)?.let(sections::isHidden) == true -> emptyList()
            layoutKind == com.nendo.argosy.domain.model.HomeLayoutKind.RETRO ->
                currentRowItems.filter { it is HomeRowItem.Game || it is HomeRowItem.Media }
            else -> currentRowItems
        }

    private val currentRowItems: List<HomeRowItem>
        get() = when (currentRow) {
            HomeRow.Overview -> overviewCards()
            HomeRow.Favorites -> {
                if (!hasFavorites) emptyList()
                else favoriteGames.map { HomeRowItem.Game(it) } +
                    favoriteMediaShown.map { HomeRowItem.Media(it) } +
                    HomeRowItem.ViewAll(sourceFilter = "FAVORITES")
            }
            is HomeRow.Platform -> if (isPlatformRowLoading) emptyList() else platformItems
            HomeRow.Continue -> when {
                recentGames.isEmpty() -> emptyList()
                layoutKind == com.nendo.argosy.domain.model.HomeLayoutKind.CAROUSEL ->
                    continueGames.take(CAROUSEL_RECENT_LIMIT).map { HomeRowItem.Game(it) } +
                        HomeRowItem.ViewAll(sourceFilter = "PLAYABLE")
                else -> continueGames.map { HomeRowItem.Game(it) }
            }
            HomeRow.Recommendations -> recommendedGames.map { HomeRowItem.Game(it) }
            HomeRow.Android -> {
                if (androidGames.isEmpty()) emptyList()
                else androidGames.map { HomeRowItem.Game(it) } + HomeRowItem.ViewAll(
                    platformId = com.nendo.argosy.data.platform.LocalPlatformIds.ANDROID,
                    platformName = "Android",
                    logoPath = null
                )
            }
            HomeRow.Steam -> {
                if (steamGames.isEmpty()) emptyList()
                else steamGames.map { HomeRowItem.Game(it) } + HomeRowItem.ViewAll(
                    platformId = com.nendo.argosy.data.platform.LocalPlatformIds.STEAM,
                    platformName = "Steam",
                    logoPath = null
                )
            }
            HomeRow.ContinueWatching -> continueWatchingMedia.map { HomeRowItem.Media(it) }
            HomeRow.NextUp -> nextUpMedia.map { HomeRowItem.Media(it) }
            is HomeRow.MediaLibrary -> {
                if (mediaLibraryItemsFor == currentMediaLibrary?.libraryId) {
                    mediaLibraryItems.map { HomeRowItem.Media(it) }
                } else {
                    emptyList()
                }
            }
            is HomeRow.PinnedRegular -> {
                pinnedGames[currentRow.pinId]?.map { HomeRowItem.Game(it) } ?: emptyList()
            }
            is HomeRow.PinnedVirtual -> {
                pinnedGames[currentRow.pinId]?.map { HomeRowItem.Game(it) } ?: emptyList()
            }
        }

    /**
     * Whether the row on screen is made of media rather than games. Every media row draws the same
     * tiles and suppresses the game info panel, so presentation reads this one accessor.
     */
    val isMediaRow: Boolean
        get() = if (layoutKind == com.nendo.argosy.domain.model.HomeLayoutKind.COLUMNS) {
            columns.focusedColumn?.kind == com.nendo.argosy.domain.model.HomeColumnKind.MEDIA
        } else {
            currentRow.kind in HomeSectionKind.MEDIA
        }

    /**
     * A library row browses a library's own top-level items, so its tile is a movie or a series
     * rather than the specific episode the two personal rails name. Confirm no longer routes on it --
     * every media row plays -- but where a row's contents come from still does: a library is filled
     * by the library sync and the rails by their own fetch, so an empty one asks for a different
     * thing.
     */
    val isMediaLibraryRow: Boolean
        get() = currentRow is HomeRow.MediaLibrary

    /**
     * Whether the media row on screen is still waiting on its contents. A library row that has not
     * had its own items delivered yet is loading rather than empty, since saying "nothing here" about
     * a library that simply has not been read would be wrong every time a row is entered.
     */
    val isMediaRowLoading: Boolean
        get() = when {
            !isMediaRow -> false
            isMediaLibraryRow -> mediaLibraryItemsFor != currentMediaLibrary?.libraryId
            else -> isMediaLoading
        }

    /**
     * The title under the cursor, whichever layout is showing. A curated grid answers from its own
     * cursor for the same reason [focusedGame] does: the tiles on a page are not a row, so nothing
     * downstream can find the focused title by looking at one.
     */
    val focusedMedia: HomeMediaUi?
        get() = when (layoutKind) {
            com.nendo.argosy.domain.model.HomeLayoutKind.CUSTOM_GRID -> focusedTileMedia
            com.nendo.argosy.domain.model.HomeLayoutKind.COLUMNS ->
                (columns.focusedItem as? HomeRowItem.Media)?.media
            com.nendo.argosy.domain.model.HomeLayoutKind.CAROUSEL,
            com.nendo.argosy.domain.model.HomeLayoutKind.RETRO,
            com.nendo.argosy.domain.model.HomeLayoutKind.AUTO_GRID ->
                (focusedItem as? HomeRowItem.Media)?.media
        }

    val focusedItem: HomeRowItem?
        get() = if (layoutKind == com.nendo.argosy.domain.model.HomeLayoutKind.COLUMNS) {
            columns.focusedItem
        } else {
            currentItems.getOrNull(focusedGameIndex)
        }

    /**
     * The game under the cursor, whichever layout is showing. Everything downstream reads this one
     * accessor - background art, the info panel, favourites, details, the ambient LED - so a curated
     * grid has to answer it from its own cursor rather than leave them all reading a section list
     * that this layout never puts on screen.
     */
    val focusedGame: HomeGameUi?
        get() = when (layoutKind) {
            com.nendo.argosy.domain.model.HomeLayoutKind.CUSTOM_GRID -> focusedTileGame
            com.nendo.argosy.domain.model.HomeLayoutKind.COLUMNS ->
                (columns.focusedItem as? HomeRowItem.Game)?.game
            com.nendo.argosy.domain.model.HomeLayoutKind.CAROUSEL,
            com.nendo.argosy.domain.model.HomeLayoutKind.RETRO,
            com.nendo.argosy.domain.model.HomeLayoutKind.AUTO_GRID ->
                (focusedItem as? HomeRowItem.Game)?.game
        }

    val focusedTile: com.nendo.argosy.domain.model.HomeTile?
        get() = customGrid.focusedFolderMember ?: customGrid.focusedTile

    val focusedTileGame: HomeGameUi?
        get() = when (val target = focusedTile?.target) {
            is com.nendo.argosy.domain.model.HomeTileTargetRef.Game -> tileGames[target.gameId]
            is com.nendo.argosy.domain.model.HomeTileTargetRef.Collection ->
                target.focusGameId?.let { tileGames[it] }
            is com.nendo.argosy.domain.model.HomeTileTargetRef.Feature -> when (target.kind) {
                com.nendo.argosy.domain.model.FeatureTileKind.RANDOM_GAME ->
                    target.pickedGameId?.let { tileGames[it] }
                com.nendo.argosy.domain.model.FeatureTileKind.CONTINUE ->
                    continueGameId?.let { tileGames[it] }
                com.nendo.argosy.domain.model.FeatureTileKind.RA_SUMMARY -> null
                com.nendo.argosy.domain.model.FeatureTileKind.LIBRARY_LINK -> null
            }
            else -> null
        }

    /**
     * The game whose cover the focused element shows, which the cover glow and a stack's focus ring
     * take their colours from. On the custom grid this is [coverGameOf] the focused tile.
     */
    val focusedCoverGame: HomeGameUi?
        get() = if (layoutKind == com.nendo.argosy.domain.model.HomeLayoutKind.CUSTOM_GRID) {
            focusedTile?.let(::coverGameOf)
        } else {
            focusedGame
        }

    /**
     * The game whose cover [tile] shows: an engaged stack's front card, or the game behind the
     * tile's own cover. Null for a picture no game owns.
     */
    fun coverGameOf(tile: com.nendo.argosy.domain.model.HomeTile): HomeGameUi? {
        val stack = stackGameIdsOf(tile)
        if (stack != null) {
            return com.nendo.argosy.ui.components.libraryStackFrontGameId(
                stack,
                customGrid.libraryStackPosition(tile.id)
            )?.let { tileGames[it] }
        }
        val custom = tile.target.customCover
        if (custom is com.nendo.argosy.domain.model.TileImageSource.File) return null
        val customGameId = (custom as? com.nendo.argosy.domain.model.TileImageSource.GameArt)?.gameId
        val gameId = customGameId ?: when (val target = tile.target) {
            is com.nendo.argosy.domain.model.HomeTileTargetRef.Game -> target.gameId
            is com.nendo.argosy.domain.model.HomeTileTargetRef.Collection ->
                target.focusGameId ?: tileCollections[target.collectionId]?.coverGameId
            is com.nendo.argosy.domain.model.HomeTileTargetRef.Feature -> when (target.kind) {
                com.nendo.argosy.domain.model.FeatureTileKind.RANDOM_GAME -> target.pickedGameId
                com.nendo.argosy.domain.model.FeatureTileKind.CONTINUE -> continueGameId
                com.nendo.argosy.domain.model.FeatureTileKind.RA_SUMMARY ->
                    raTileSummaries[tile.id]?.groundGameId
                com.nendo.argosy.domain.model.FeatureTileKind.LIBRARY_LINK -> tileLibraryLinks[tile.id]?.coverGameId
            }
            is com.nendo.argosy.domain.model.HomeTileTargetRef.Folder -> folderCoverGameId(tile)
            else -> null
        }
        return gameId?.let { tileGames[it] }
    }

    private fun folderCoverGameId(folder: com.nendo.argosy.domain.model.HomeTile): Long? {
        val appearance = (folder.target as? com.nendo.argosy.domain.model.HomeTileTargetRef.Folder)?.appearance
            ?: return null
        if (appearance.cover != com.nendo.argosy.domain.model.FolderCoverStyle.MOSAIC) {
            return (appearance.coverSource as? com.nendo.argosy.domain.model.TileImageSource.GameArt)?.gameId
        }
        return tileFolders[folder.id]?.gameIds?.firstOrNull()
    }

    val focusedTileMedia: HomeMediaUi?
        get() = (focusedTile?.target as? com.nendo.argosy.domain.model.HomeTileTargetRef.Media)
            ?.let { tileMedia[it.itemId] }

    /**
     * The breadcrumb label for a row named after something in the library rather than by wording
     * that never changes. A platform strips its manufacturer prefix when that lands in 4..9
     * characters, otherwise keeps the raw name if it is short enough, otherwise falls back to the
     * acronym. The two store rows answer with their product names, which are not translated.
     *
     * Rows worded the same way every time carry [HomeRow.shortLabelRes] and are resolved at the
     * render site, so they answer with nothing here.
     */
    fun shortLabelFor(row: HomeRow): String = when (row) {
        HomeRow.Android -> "Android"
        HomeRow.Steam -> "Steam"
        is HomeRow.Platform -> platforms.getOrNull(row.index)?.let { p ->
            val normalized = PlatformDefinitions.normalizeDisplayName(p.name)
            when {
                normalized.length in 4..9 -> normalized
                p.name.length <= 9        -> p.name
                else                       -> p.shortName
            }
        } ?: "?"
        is HomeRow.MediaLibrary -> mediaLibraries.getOrNull(row.index)?.name?.take(6) ?: "?"
        is HomeRow.PinnedRegular -> row.name.take(6)
        is HomeRow.PinnedVirtual -> row.name.take(6)
        HomeRow.Overview,
        HomeRow.Continue,
        HomeRow.Recommendations,
        HomeRow.Favorites,
        HomeRow.ContinueWatching,
        HomeRow.NextUp -> ""
    }

    fun breadcrumbItems(maxNeighbors: Int = 2): List<BreadcrumbItem> {
        val rows = availableRows
        if (rows.isEmpty()) return emptyList()
        val currentIdx = rows.indexOf(currentRow).coerceAtLeast(0)
        return (-maxNeighbors..maxNeighbors).map { offset ->
            val idx = (currentIdx + offset).mod(rows.size)
            BreadcrumbItem(
                label = shortLabelFor(rows[idx]),
                isCurrent = idx == currentIdx
            )
        }
    }

    val homeTiles: List<com.nendo.argosy.domain.model.HomeTile> get() = customGrid.tiles

    val customGridPage: Int get() = customGrid.page

    val customGridPageCount: Int get() = customGrid.pageCount

    val customGridCell: com.nendo.argosy.domain.model.GridCell get() = customGrid.cell

    /**
     * Whether a full-screen picker holds the input over the custom grid.
     */
    val showTilePicker: Boolean get() = customGrid.activePicker != null

    val mediaTileSetup: com.nendo.argosy.ui.components.MediaTileSetup?
        get() = customGrid.mediaSetup

    val mediaTileNotice: com.nendo.argosy.ui.components.MediaTileNotice?
        get() = customGrid.mediaTileNotice

    val showMediaTileSetup: Boolean get() = customGrid.isMediaSetupOpen

    val showTileFileBrowser: Boolean get() = customGrid.showFileBrowser

    fun tilesOnPage(pageIndex: Int): List<com.nendo.argosy.domain.model.HomeTile> =
        customGrid.tilesOnPage(pageIndex)

    /**
     * What a tile draws: a missing marker when its target does not resolve, blank while the tile is
     * in [pendingTileIds]. [context] supplies the missing marker's wording.
     */
    fun tileContentFor(
        tile: com.nendo.argosy.domain.model.HomeTile,
        context: Context
    ): com.nendo.argosy.ui.components.CustomGridTileContent? =
        targetContentFor(tile, context)
            ?.let { content ->
                val unresolvedFeature = tile.target is com.nendo.argosy.domain.model.HomeTileTargetRef.Feature &&
                    content.game == null && content.libraryStack == null
                if ((content.isMissing || unresolvedFeature) && tile.id in pendingTileIds) {
                    content.copy(isMissing = false, label = "", subtitle = null, stats = emptyList())
                } else {
                    content
                }
            }
            ?.copy(coverGradient = coverGameOf(tile)?.gradientColors)

    private fun targetContentFor(
        tile: com.nendo.argosy.domain.model.HomeTile,
        context: Context
    ): com.nendo.argosy.ui.components.CustomGridTileContent? =
        when (val target = tile.target) {
            is com.nendo.argosy.domain.model.HomeTileTargetRef.Game -> {
                val game = tileGames[target.gameId]
                com.nendo.argosy.ui.components.CustomGridTileContent(
                    game = game,
                    label = game?.title
                        ?: context.getString(R.string.home_grid_tile_missing_game),
                    isMissing = game == null,
                    subtitle = game?.platformDisplayName,
                    stats = game?.let { com.nendo.argosy.ui.components.tileStatsFor(it, context) }.orEmpty()
                )
            }
            is com.nendo.argosy.domain.model.HomeTileTargetRef.Collection -> {
                val collection = tileCollections[target.collectionId]
                val focus = target.focusGameId?.let { tileGames[it] }
                val picture = target.coverSource?.let(::pictureFor)
                com.nendo.argosy.ui.components.CustomGridTileContent(
                    game = focus,
                    label = focus?.title ?: collection?.name
                        ?: context.getString(R.string.home_grid_tile_missing_collection),
                    isMissing = collection == null,
                    coverPath = if (focus == null) collection?.coverPath else null,
                    subtitle = collection?.name?.takeIf { focus != null }
                        ?: context.getString(R.string.home_grid_tile_collection_subtitle),
                    customCoverPath = picture,
                    showName = target.showName || picture == null,
                    isCollectionQueue = focus != null,
                    libraryStack = stackContentFor(tile, com.nendo.argosy.ui.components.LibraryStackKind.COLLECTION),
                    stats = collection?.let {
                        listOf(
                            com.nendo.argosy.ui.components.TileStat(
                                context.getString(R.string.home_grid_tile_collection_games_stat),
                                it.gameCount.toString()
                            )
                        )
                    }.orEmpty()
                )
            }
            is com.nendo.argosy.domain.model.HomeTileTargetRef.VirtualCollection ->
                com.nendo.argosy.ui.components.CustomGridTileContent(
                    game = null,
                    label = target.name
                )
            is com.nendo.argosy.domain.model.HomeTileTargetRef.App -> {
                val name = tileApps[target.packageName]
                com.nendo.argosy.ui.components.CustomGridTileContent(
                    game = null,
                    label = name ?: context.getString(R.string.home_grid_tile_missing_app),
                    isMissing = name == null,
                    packageName = target.packageName,
                    subtitle = context.getString(R.string.home_grid_tile_app_subtitle)
                )
            }
            is com.nendo.argosy.domain.model.HomeTileTargetRef.Media -> {
                val media = tileMedia[target.itemId]
                com.nendo.argosy.ui.components.CustomGridTileContent(
                    game = null,
                    media = media,
                    label = media?.title
                        ?: context.getString(R.string.home_grid_tile_missing_media),
                    isMissing = media == null,
                    subtitle = media?.subtitle,
                    posterUrl = media?.posterUrl
                )
            }
            is com.nendo.argosy.domain.model.HomeTileTargetRef.LocalMedia ->
                com.nendo.argosy.ui.components.CustomGridTileContent(
                    game = null,
                    label = target.filePath.substringAfterLast('/').substringBeforeLast('.'),
                    subtitle = context.getString(R.string.home_grid_tile_local_media_subtitle)
                )
            is com.nendo.argosy.domain.model.HomeTileTargetRef.Feature ->
                com.nendo.argosy.ui.common.featureTileContentFor(
                    target = target,
                    tileGames = tileGames,
                    continueGameId = continueGameId,
                    raSummary = raTileSummaries[tile.id],
                    context = context,
                    strings = HOME_FEATURE_TILE_STRINGS,
                    libraryLink = tileLibraryLinks[tile.id],
                    libraryStack = stackContentFor(tile, com.nendo.argosy.ui.components.LibraryStackKind.LIBRARY_LINK)
                ).copy(customCoverPath = target.customCover?.let(::pictureFor))
            is com.nendo.argosy.domain.model.HomeTileTargetRef.Folder -> {
                val folder = tileFolders[tile.id]
                val count = folder?.memberCount ?: 0
                val appearance = target.appearance
                com.nendo.argosy.ui.components.CustomGridTileContent(
                    game = null,
                    label = target.name,
                    subtitle = context.resources.getQuantityString(
                        R.plurals.home_grid_tile_folder_count,
                        count,
                        count
                    ),
                    folder = com.nendo.argosy.ui.components.FolderTileContent(
                        coverPaths = folderMosaicPaths(tile.id),
                        memberCount = count,
                        isAuto = target.rule != null,
                        coverStyle = appearance.cover,
                        picturePath = folderCoverPicture(appearance),
                        outline = appearance.coverOutline.takeIf { it.enabled },
                        showName = appearance.showName
                    )
                )
            }
            is com.nendo.argosy.domain.model.HomeTileTargetRef.Image -> decorContent(target.source, null, isSticker = false, context)
            is com.nendo.argosy.domain.model.HomeTileTargetRef.Sticker ->
                decorContent(target.source, target.outline.takeIf { it.enabled }, isSticker = true, context)
            com.nendo.argosy.domain.model.HomeTileTargetRef.Unresolvable ->
                com.nendo.argosy.ui.components.CustomGridTileContent(
                    game = null,
                    label = context.getString(R.string.home_grid_tile_unresolvable),
                    isMissing = true
                )
        }

    private fun stackContentFor(
        tile: com.nendo.argosy.domain.model.HomeTile,
        kind: com.nendo.argosy.ui.components.LibraryStackKind
    ): com.nendo.argosy.ui.components.LibraryStackContent? {
        val ids = stackGameIdsOf(tile) ?: return null
        return com.nendo.argosy.ui.components.libraryStackContent(
            kind = kind,
            gameIds = ids,
            games = tileGames,
            position = customGrid.libraryStackPosition(tile.id)
        )
    }

    private fun stackGameIdsOf(tile: com.nendo.argosy.domain.model.HomeTile): List<Long>? =
        tileStacks[tile.id]?.takeIf { tile.target.stackSource != null }

    private fun pictureFor(source: com.nendo.argosy.domain.model.TileImageSource): String? = when (source) {
        is com.nendo.argosy.domain.model.TileImageSource.File -> source.path
        is com.nendo.argosy.domain.model.TileImageSource.GameArt -> tileGames[source.gameId]?.let { game ->
            when (source.slot) {
                com.nendo.argosy.domain.model.TileArtSlot.COVER -> game.coverPath
                com.nendo.argosy.domain.model.TileArtSlot.LOGO -> game.logoPath
                com.nendo.argosy.domain.model.TileArtSlot.BACKGROUND -> game.backgroundPath
            }
        }
    }

    private fun folderMosaicPaths(folderId: Long): List<String> =
        tileFolders[folderId]?.gameIds.orEmpty()
            .mapNotNull { tileGames[it]?.coverPath }
            .take(com.nendo.argosy.ui.theme.generated.ComponentDefaults.CustomGrid.folderMosaicCount)

    private fun folderCoverPicture(appearance: com.nendo.argosy.domain.model.FolderAppearance): String? =
        appearance.coverSource
            ?.takeIf { appearance.cover != com.nendo.argosy.domain.model.FolderCoverStyle.MOSAIC }
            ?.let(::pictureFor)

    /**
     * The picture an open folder draws behind its members, or null for no backdrop.
     */
    fun folderBackdropPath(folder: com.nendo.argosy.domain.model.HomeTile): String? {
        val appearance = (folder.target as? com.nendo.argosy.domain.model.HomeTileTargetRef.Folder)?.appearance
            ?: return null
        return when (appearance.backdrop) {
            com.nendo.argosy.domain.model.FolderBackdropStyle.NONE -> null
            com.nendo.argosy.domain.model.FolderBackdropStyle.COVER_BLURRED ->
                folderCoverPicture(appearance) ?: folderMosaicPaths(folder.id).firstOrNull()
            com.nendo.argosy.domain.model.FolderBackdropStyle.IMAGE -> appearance.backdropSource?.let(::pictureFor)
        }
    }

    private fun decorContent(
        source: com.nendo.argosy.domain.model.TileImageSource,
        outline: com.nendo.argosy.domain.model.StickerOutline?,
        isSticker: Boolean,
        context: Context
    ): com.nendo.argosy.ui.components.CustomGridTileContent {
        val path = pictureFor(source)
        return com.nendo.argosy.ui.components.CustomGridTileContent(
            game = null,
            label = context.getString(
                if (isSticker) R.string.home_grid_tile_sticker_label else R.string.home_grid_tile_image_label
            ),
            isMissing = path == null,
            decor = com.nendo.argosy.ui.components.DecorTileContent(path = path, isSticker = isSticker, outline = outline)
        )
    }
}

/**
 * The words this surface lends the shared feature tiles. The mapping is written once in
 * [com.nendo.argosy.ui.common.featureTileContentFor]; the keys stay the home screen's own.
 */
internal val HOME_FEATURE_TILE_STRINGS = com.nendo.argosy.ui.common.FeatureTileStrings(
    randomLabel = R.string.home_grid_tile_feature_random_label,
    randomEmpty = R.string.home_grid_tile_feature_random_empty,
    continueLabel = R.string.home_grid_tile_feature_continue_label,
    continueEmpty = R.string.home_grid_tile_feature_continue_empty,
    raLabel = R.string.home_grid_tile_feature_ra_label,
    libraryLinkLabel = R.string.home_grid_tile_feature_library_link_label,
    libraryLinkAll = R.string.home_grid_tile_feature_library_link_all,
    libraryLinkCount = R.string.home_grid_tile_feature_library_link_count,
    libraryLinkMore = R.string.home_grid_tile_feature_library_link_more,
    ra = com.nendo.argosy.ui.components.RaTileLabels(
        signedOut = R.string.home_grid_tile_feature_ra_signed_out,
        empty = R.string.home_grid_tile_feature_ra_no_unlocks,
        modeHardcore = R.string.home_grid_tile_ra_mode_hardcore,
        modeSoftcore = R.string.home_grid_tile_ra_mode_softcore,
        mastered = R.string.home_grid_tile_ra_mastered,
        locked = R.string.home_grid_tile_ra_locked,
        points = R.plurals.home_grid_tile_ra_points,
        unlocks = R.plurals.home_grid_tile_ra_unlocks,
        tallyPoints = R.string.home_grid_tile_ra_tally_points,
        tallyUnlocks = R.string.home_grid_tile_ra_tally_unlocks,
        ofTotal = R.string.home_grid_tile_ra_of_total,
        unlockMeta = R.string.home_grid_tile_ra_unlock_meta,
        lockedMeta = R.string.home_grid_tile_ra_locked_meta
    )
)

data class BreadcrumbItem(val label: String, val isCurrent: Boolean)

sealed class HomeEvent {
    data class LaunchIntent(val intent: Intent, val options: android.os.Bundle? = null) : HomeEvent()
    data class NavigateToCollections(val collectionId: Long) : HomeEvent()
    data object NavigateToApps : HomeEvent()
    data object OpenSearch : HomeEvent()
    data class OpenCardArt(val section: HomeSection) : HomeEvent()
    data class NavigateToLibrary(
        val platformId: Long? = null,
        val sourceFilter: String? = null,
        val tileFilters: com.nendo.argosy.domain.model.LibraryLinkFilters? = null
    ) : HomeEvent()

    /**
     * Starts playback of one media item. [startOver] discards the stored position rather than
     * resuming from it, which is the only thing the Start Over prompt does differently.
     */
    data class PlayMedia(val itemId: String, val startOver: Boolean) : HomeEvent()
    data class NavigateToMediaDetail(val itemId: String) : HomeEvent()

    /**
     * Opens one settings section directly, for a tile whose whole answer is a setting the user has
     * not made yet. [section] is the stored [com.nendo.argosy.ui.screens.settings.SettingsSection]
     * name, matched the way a changelog action's is.
     */
    data class NavigateToSettings(val section: String) : HomeEvent()

    /**
     * Opens a game's details on its achievement list, focused on [achievementRaId], or on the first
     * row when it is null.
     */
    data class OpenGameAchievements(val gameId: Long, val achievementRaId: Long?) : HomeEvent()
}

/**
 * Puts the cursor on a row it was actually measured against.
 *
 * [HomeUiState.focusedGameIndex] is a position in the current row's items, so carrying it into a
 * different row aims it at a list it was never measured against, and the tile drawn stops being the
 * tile launched. Rows loaded during start-up arrive after the row itself is chosen, which is how a
 * press made as the first screen settled could start a title that was never under the cursor.
 */
fun HomeUiState.movedTo(row: HomeRow): HomeUiState =
    if (row == currentRow) this else copy(currentRow = row, focusedGameIndex = 0)

/**
 * Moves the cursor to the first row on offer when the row it was on was offered in [before] and is
 * not offered here. A row that was not yet offered in [before], such as one restored before its
 * games load, is left alone.
 */
fun HomeUiState.leavingWithdrawnRow(before: HomeUiState): HomeUiState =
    if (currentRow != before.currentRow || currentRow !in before.availableRows || holdsCurrentRow) {
        this
    } else {
        movedTo(availableRows.firstOrNull() ?: HomeRow.Continue)
    }

fun HomeUiState.withDockApps(apps: List<String>): HomeUiState {
    val packageName = homeApps.getOrNull(appBarIndex)
    val index = packageName?.let { apps.indexOf(it) }?.takeIf { it >= 0 }
        ?: if (appBarFocused && appBarIndex == homeApps.size) apps.size
        else appBarIndex.coerceIn(-1, apps.size)
    return copy(homeApps = apps, appBarIndex = index)
}

fun HomeUiState.keepingFocusOn(gameId: Long?): HomeUiState {
    when (layoutKind) {
        com.nendo.argosy.domain.model.HomeLayoutKind.CUSTOM_GRID,
        com.nendo.argosy.domain.model.HomeLayoutKind.COLUMNS -> return this
        com.nendo.argosy.domain.model.HomeLayoutKind.CAROUSEL,
        com.nendo.argosy.domain.model.HomeLayoutKind.RETRO,
        com.nendo.argosy.domain.model.HomeLayoutKind.AUTO_GRID -> Unit
    }
    val items = currentItems
    if (items.isEmpty()) return this
    val index = gameId?.let { id -> items.indexOfFirst { (it as? HomeRowItem.Game)?.game?.id == id } }
        ?.takeIf { it >= 0 }
        ?: focusedGameIndex.coerceAtMost(items.lastIndex)
    return if (index == focusedGameIndex) this else copy(focusedGameIndex = index)
}
