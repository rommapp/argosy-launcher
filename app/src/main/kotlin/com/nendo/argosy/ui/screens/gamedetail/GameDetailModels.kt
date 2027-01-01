package com.nendo.argosy.ui.screens.gamedetail

import android.content.Intent
import androidx.annotation.StringRes
import com.nendo.argosy.core.game.AchievementUi
import com.nendo.argosy.core.game.revealing
import com.nendo.argosy.data.model.ArtSlot
import com.nendo.argosy.data.social.SocialGameKey
import com.nendo.argosy.domain.model.SyncProgress
import com.nendo.argosy.domain.model.SyncState
import com.nendo.argosy.ui.common.savechannel.SaveChannelState
import com.nendo.argosy.ui.detail.DetailZone
import com.nendo.argosy.ui.gameoptions.GameOptionId
import com.nendo.argosy.ui.gameoptions.GameOptionRow
import com.nendo.argosy.ui.gameoptions.GameOptionsContext
import com.nendo.argosy.ui.gameoptions.GameOptionsDelete
import com.nendo.argosy.ui.gameoptions.GameOptionsDetails
import com.nendo.argosy.ui.gameoptions.GameOptionsGame
import com.nendo.argosy.ui.gameoptions.GameOptionsHost
import com.nendo.argosy.ui.gameoptions.GameOptionsRunning
import com.nendo.argosy.ui.gameoptions.buildGameOptions
import com.nendo.argosy.ui.gameoptions.gameOptionsDelete
import com.nendo.argosy.ui.screens.common.SyncOverlayState
import com.nendo.argosy.ui.screens.gamedetail.components.SaveStatusInfo
import com.nendo.argosy.ui.screens.gamedetail.components.unlockedFirst
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

/**
 * One entry of the game page's screenshot strip and viewer. A video entry is the game's RomM
 * gameplay video: [remoteUrl] holds its server resource path, [cachedPath] is always null, and it
 * is never decoded as an image, cached as a screenshot, or offered as artwork.
 */
data class ScreenshotPair(
    val remoteUrl: String,
    val cachedPath: String?,
    val isVideo: Boolean = false
)

data class UpdateFileUi(
    val fileName: String,
    val filePath: String,
    val sizeBytes: Long,
    val type: UpdateFileType = UpdateFileType.UPDATE,
    val isDownloaded: Boolean = true,
    val gameFileId: Long? = null,
    val rommFileId: Long? = null,
    val romId: Long? = null
)

enum class UpdateFileType {
    UPDATE, DLC
}

object UpdateFileVersionSort {
    private val VERSION_PATTERN = Regex("""[vV]?(\d+(?:\.\d+)*)""")

    fun parseVersion(fileName: String): List<Int> {
        val match = VERSION_PATTERN.findAll(fileName)
            .maxByOrNull { it.groupValues[1].length }
            ?: return listOf(0)
        return match.groupValues[1].split(".").map { it.toIntOrNull() ?: 0 }
    }

    val LATEST_FIRST = Comparator<UpdateFileUi> { a, b ->
        val va = parseVersion(a.fileName)
        val vb = parseVersion(b.fileName)
        val maxLen = maxOf(va.size, vb.size)
        for (i in 0 until maxLen) {
            val pa = va.getOrElse(i) { 0 }
            val pb = vb.getOrElse(i) { 0 }
            if (pa != pb) return@Comparator pb - pa
        }
        0
    }
}

data class CollectionItemUi(
    val id: Long,
    val name: String,
    val isInCollection: Boolean
)

data class GameDetailUi(
    val id: Long,
    val title: String,
    val platformId: Long,
    val platformSlug: String,
    val platformName: String,
    val coverPath: String?,
    val overriddenArtSlots: Set<ArtSlot> = emptySet(),
    val backgroundPath: String?,
    val boxBackPath: String? = null,
    val boxSpinePath: String? = null,
    val box3dPath: String? = null,
    val developer: String?,
    val publisher: String?,
    val releaseYear: Int?,
    val genre: String?,
    val description: String?,
    val players: String?,
    val rating: Float?,
    val timeToBeatMainSec: Int? = null,
    val timeToBeatExtraSec: Int? = null,
    val timeToBeatCompletionistSec: Int? = null,
    val userRating: Int,
    val userDifficulty: Int,
    val completion: Int,
    val status: String?,
    val isRommGame: Boolean,
    val isServerBacked: Boolean = false,
    val isLocalOnly: Boolean,
    val isRemovedFromRomm: Boolean = false,
    val canRemoveFromLibrary: Boolean = false,
    val isFavorite: Boolean,
    val playCount: Int,
    val playTimeMinutes: Int,
    val screenshots: List<ScreenshotPair>,
    val videoPath: String? = null,
    val achievements: List<AchievementUi> = emptyList(),
    val emulatorName: String?,
    val isMultiDisc: Boolean = false,
    val lastPlayedDiscId: Long? = null,
    val isRetroArchEmulator: Boolean = false,
    val isBuiltInEmulator: Boolean = false,
    val hasMultipleCores: Boolean = false,
    val selectedCoreName: String? = null,
    val canManageSaves: Boolean = false,
    val canManageStates: Boolean = false,
    val isSteamGame: Boolean = false,
    /**
     * Display label of the resolved Steam launcher, never compared.
     * Launcher identity is [steamLauncherPackage].
     */
    val steamLauncherName: String? = null,
    val steamLauncherPackage: String? = null,
    val steamLauncherSetManually: Boolean = false,
    val managingLauncherName: String? = null,
    val isAndroidApp: Boolean = false,
    val packageName: String? = null,
    val isHidden: Boolean = false,
    val titleId: String? = null,
    val igdbId: Long? = null,
    val socialKey: SocialGameKey = SocialGameKey(),
    val rommFileName: String? = null
) {
    val hasFinishTimes: Boolean
        get() = listOf(timeToBeatMainSec, timeToBeatExtraSec, timeToBeatCompletionistSec).any { (it ?: 0) > 0 }
}

sealed class LaunchEvent {
    data class LaunchIntent(val intent: Intent) : LaunchEvent()
    data object NavigateBack : LaunchEvent()
    data class OpenSaveTimeline(val gameId: Long) : LaunchEvent()
}

enum class GameDownloadStatus {
    NO_FILE,
    NOT_DOWNLOADED,
    QUEUED,
    WAITING_FOR_STORAGE,
    DOWNLOADING,
    EXTRACTING,
    PAUSED,
    FAILED,
    DOWNLOADED,
    NEEDS_INSTALL
}

enum class RatingType(val maxValue: Int, val step: Int) {
    OPINION(maxValue = 10, step = 1),
    DIFFICULTY(maxValue = 10, step = 1),
    PROGRESS(maxValue = 100, step = 5);

    fun clamp(value: Int): Int = value.coerceIn(0, maxValue)

    /**
     * The next value one step in [direction] (negative lowers, positive raises), landing on a
     * multiple of [step] so an off-grid value snaps to the grid first. Clamped to 0..[maxValue].
     */
    fun stepFrom(current: Int, direction: Int): Int {
        val base = clamp(current)
        val next = when {
            direction > 0 -> (base / step + 1) * step
            direction < 0 -> if (base % step == 0) base - step else base / step * step
            else -> base
        }
        return clamp(next)
    }
}

/**
 * A picture offered in the artwork picker. [source] is either a remote url or an absolute local
 * path; [thumbUrl] is what the tile shows when it differs. [titleCardCover] marks the tile that
 * stands for a title card drawn from that cover.
 */
data class ArtCandidate(
    val source: String,
    val thumbUrl: String? = null,
    val width: Int? = null,
    val height: Int? = null,
    @StringRes val originRes: Int? = null,
    val isRevert: Boolean = false,
    val titleCardCover: String? = null
) {
    val dimensionLabel: String?
        get() = if (width != null && height != null) "$width x $height" else null
}

/**
 * A manual or a walkthrough attached to a game. [localPath] is null while the document is only
 * on the server.
 */
data class GameDocument(
    val fileName: String,
    val title: String,
    val category: String,
    val rommFileId: Long? = null,
    val remoteUrl: String? = null,
    val source: String? = null,
    val localPath: String? = null,
    val sizeBytes: Long = 0
) {
    val isLocal: Boolean get() = localPath != null

    val isPdf: Boolean get() = fileName.endsWith(".pdf", ignoreCase = true)
}

data class MoreOptionsContext(
    val isDownloaded: Boolean = false,
    val playableWithoutFile: Boolean = false,
    val isRommGame: Boolean = false,
    val isLocalOnly: Boolean = false,
    val isAndroidApp: Boolean = false,
    val needsInstall: Boolean = false,
    val isSteamGame: Boolean = false,
    val canRemoveFromLibrary: Boolean = false,
    val canManageSaves: Boolean = false,
    val canManageStates: Boolean = false,
    val hasSteamBackups: Boolean = false,
    val isMultiDisc: Boolean = false,
    val hasVariants: Boolean = false,
    val hasSiblingGroup: Boolean = false,
    val hasUpdates: Boolean = false,
    val hasManageableFiles: Boolean = false,
    val platformSlug: String? = null,
    val launchDisplayCount: Int = 0,
    val offersDownload: Boolean = false,
    val offersDownloadAs: Boolean = false,
    val hasMusic: Boolean = false,
    val canRemoveOriginal: Boolean = false,
    val isHidden: Boolean = false,
    val managingLauncherName: String? = null,
    val steamLauncherName: String? = null,
    val titleId: String? = null,
    val launchDisplayNumber: Int? = null,
    val isRunning: Boolean = false,
    val moveTargetScreens: List<Int> = emptyList(),
    val offersStartOptions: Boolean = false,
    val offersLinkPlay: Boolean = false,
    val offersSyncSaves: Boolean = false,
    val visibleToFriends: Boolean? = null,
    val offersPerGameSettings: Boolean = false,
    val secondaryStream: com.nendo.argosy.ui.screens.stream.StreamOffer? = null
) {
    val hasLocalFile: Boolean get() = isDownloaded && !playableWithoutFile

    val deleteOption: GameOptionsDelete?
        get() = gameOptionsDelete(
            hasLocalFile = hasLocalFile,
            needsInstall = needsInstall,
            isAndroidApp = isAndroidApp,
            leavesLibrary = isLocalOnly,
            managingLauncherName = managingLauncherName
        )
}

/**
 * The rows of Game Details' Options menu, in order. The menu draws them and focus moves over
 * them.
 */
fun moreOptionRows(ctx: MoreOptionsContext): List<GameOptionRow> = buildGameOptions(
    GameOptionsContext(
        host = GameOptionsHost.GAME_DETAILS,
        game = GameOptionsGame(
            isDownloaded = ctx.isDownloaded,
            isRommGame = ctx.isRommGame,
            isAndroidApp = ctx.isAndroidApp,
            isSteamGame = ctx.isSteamGame,
            isHidden = ctx.isHidden,
            canRemoveOriginal = ctx.canRemoveOriginal,
            canRemoveFromLibrary = ctx.isSteamGame || ctx.canRemoveFromLibrary
        ),
        running = if (ctx.isRunning) GameOptionsRunning(moveTargetScreens = ctx.moveTargetScreens) else null,
        hasSiblingGroup = ctx.hasSiblingGroup,
        delete = ctx.deleteOption,
        details = GameOptionsDetails(
            offersDownload = ctx.offersDownload,
            offersDownloadAs = ctx.offersDownloadAs,
            launchScreenCount = ctx.launchDisplayCount,
            launchScreenNumber = ctx.launchDisplayNumber,
            isMultiDisc = ctx.isMultiDisc,
            hasVariants = ctx.hasVariants,
            canManageSaves = ctx.canManageSaves || ctx.canManageStates,
            hasSteamBackups = ctx.hasSteamBackups,
            hasMusic = ctx.hasMusic,
            steamLauncherName = ctx.steamLauncherName,
            usesTitleId = ctx.platformSlug?.let(com.nendo.argosy.data.platform.PlatformDefinitions::hasTitleId) == true,
            titleId = ctx.titleId,
            hasFiles = ctx.hasManageableFiles || ctx.hasUpdates,
            isLocalOnly = ctx.isLocalOnly,
            offersStartOptions = ctx.offersStartOptions,
            offersLinkPlay = ctx.offersLinkPlay,
            offersSyncSaves = ctx.offersSyncSaves,
            visibleToFriends = ctx.visibleToFriends,
            offersPerGameSettings = ctx.offersPerGameSettings,
            offersPattern = com.nendo.argosy.ui.theme.PixelLook.isOn,
            secondaryStream = ctx.secondaryStream
        )
    )
)

fun GameOptionRow.moreOptionAction(): MoreOptionAction? = when (id) {
    GameOptionId.RESUME -> MoreOptionAction.Resume
    GameOptionId.MOVE_TO_DISPLAY -> MoreOptionAction.MoveToDisplay(slot)
    GameOptionId.CLOSE_GAME -> MoreOptionAction.CloseGame
    GameOptionId.STREAM -> MoreOptionAction.Stream
    GameOptionId.START_OPTIONS -> MoreOptionAction.StartOptions
    GameOptionId.LINK_PLAY -> MoreOptionAction.LinkPlay
    GameOptionId.SYNC_SAVES -> MoreOptionAction.SyncSaves
    GameOptionId.VISIBLE_TO_FRIENDS -> MoreOptionAction.VisibleToFriends
    GameOptionId.PER_GAME_SETTINGS -> MoreOptionAction.PerGameSettings
    GameOptionId.DOWNLOAD -> MoreOptionAction.Download
    GameOptionId.DOWNLOAD_AS -> MoreOptionAction.DownloadAs
    GameOptionId.LAUNCH_ON_DISPLAY -> MoreOptionAction.LaunchOnDisplay
    GameOptionId.SELECT_DISC -> MoreOptionAction.SelectDisc
    GameOptionId.SELECT_VARIANT -> MoreOptionAction.SelectVariant
    GameOptionId.MANAGE_SAVES -> MoreOptionAction.ManageSaves
    GameOptionId.STEAM_BACKUPS -> MoreOptionAction.SteamBackups
    GameOptionId.RATINGS_STATUS -> MoreOptionAction.RatingsStatus
    GameOptionId.ADD_TO_COLLECTION -> MoreOptionAction.AddToCollection
    GameOptionId.ACTIVE_VARIANT -> MoreOptionAction.ActiveVariant
    GameOptionId.ARTWORK -> MoreOptionAction.Artwork
    GameOptionId.PATTERN -> MoreOptionAction.Pattern
    GameOptionId.RENAME -> MoreOptionAction.Rename
    GameOptionId.PLAY_MUSIC -> MoreOptionAction.PlayMusic
    GameOptionId.CHANGE_STEAM_LAUNCHER -> MoreOptionAction.ChangeSteamLauncher
    GameOptionId.SPEEDRUN_SPLITS -> MoreOptionAction.SpeedrunSplits
    GameOptionId.TITLE_ID -> MoreOptionAction.RefreshTitleId
    GameOptionId.FILES -> MoreOptionAction.Files
    GameOptionId.REFRESH_DATA -> MoreOptionAction.RefreshData
    GameOptionId.MATCH_GAME -> MoreOptionAction.MatchGame
    GameOptionId.DELETE -> MoreOptionAction.Delete
    GameOptionId.REMOVE_ORIGINAL -> MoreOptionAction.RemoveOriginal
    GameOptionId.REMOVE_FROM_LIBRARY -> MoreOptionAction.RemoveFromLibrary
    GameOptionId.HIDE, GameOptionId.SHOW -> MoreOptionAction.ToggleHide
    else -> null
}

sealed class MoreOptionAction {
    data object Resume : MoreOptionAction()
    data class MoveToDisplay(val slot: Int) : MoreOptionAction()
    data object CloseGame : MoreOptionAction()
    data object Stream : MoreOptionAction()
    data object StartOptions : MoreOptionAction()
    data object LinkPlay : MoreOptionAction()
    data object SyncSaves : MoreOptionAction()
    data object VisibleToFriends : MoreOptionAction()
    data object PerGameSettings : MoreOptionAction()
    data object Pattern : MoreOptionAction()
    data object Rename : MoreOptionAction()
    data object Download : MoreOptionAction()
    data object DownloadAs : MoreOptionAction()
    data object LaunchOnDisplay : MoreOptionAction()
    data object ManageSaves : MoreOptionAction()
    data object SteamBackups : MoreOptionAction()
    data object RatingsStatus : MoreOptionAction()
    data object PlayMusic : MoreOptionAction()
    data object RateGame : MoreOptionAction()
    data object SetDifficulty : MoreOptionAction()
    data object SetProgress : MoreOptionAction()
    data object SetStatus : MoreOptionAction()
    data object ChangeEmulator : MoreOptionAction()
    data object ChangeSteamLauncher : MoreOptionAction()
    data object ChangeCore : MoreOptionAction()
    data object PlatformSettings : MoreOptionAction()
    data object SelectDisc : MoreOptionAction()
    data object SelectVariant : MoreOptionAction()
    data object ActiveVariant : MoreOptionAction()
    data object Files : MoreOptionAction()
    data object RefreshData : MoreOptionAction()
    data object AddToCollection : MoreOptionAction()
    data object RefreshTitleId : MoreOptionAction()
    data object MatchGame : MoreOptionAction()
    data object SpeedrunSplits : MoreOptionAction()
    data object Artwork : MoreOptionAction()
    data object Delete : MoreOptionAction()
    data object RemoveOriginal : MoreOptionAction()
    data object RemoveFromLibrary : MoreOptionAction()
    data object ToggleHide : MoreOptionAction()
}

data class ExtractionFailedInfo(
    val gameId: Long,
    val fileName: String,
    val errorReason: com.nendo.argosy.core.notification.NotificationText
)

data class GameDetailUiState(
    val game: GameDetailUi? = null,
    /**
     * The focus the last input asked for. Every reader takes [detailFocus], which fits it to the
     * sections the game has now.
     */
    val requestedFocus: DetailFocus = DetailFocus(),
    val achievementFilter: AchievementFilter = AchievementFilter.ALL,
    val revealedAchievementKeys: Set<String> = emptySet(),
    val isNarrowLayout: Boolean = false,
    val overviewStacking: OverviewStacking = OverviewStacking(),
    val playHistory: com.nendo.argosy.data.model.GamePlayHistory = com.nendo.argosy.data.model.GamePlayHistory(),
    val playTimeTab: PlayTimeTab = PlayTimeTab.CALENDAR,
    val friendsPlayTime: List<com.nendo.argosy.data.social.FriendPlayTime> = emptyList(),
    val showDescription: Boolean = false,
    val showMoreOptions: Boolean = false,
    val documents: List<GameDocument> = emptyList(),
    val launchDisplayNumbers: List<Int> = emptyList(),
    val launchDisplayIndex: Int = 0,
    val showPlayOptions: Boolean = false,
    val playOptionsVersionName: String? = null,
    val playOptionsFocusIndex: Int = 0,
    val hasCasualSaves: Boolean = false,
    val hasHardcoreSave: Boolean = false,
    val hasRASupport: Boolean = false,
    val hardcoreAvailable: Boolean = false,
    val statesAvailable: Boolean = false,
    val isOnline: Boolean = false,
    val canSearchCovers: Boolean = false,
    val isLoading: Boolean = true,
    val isRefreshingGameData: Boolean = false,
    val downloadStatus: GameDownloadStatus = GameDownloadStatus.NOT_DOWNLOADED,
    val playableWithoutFile: Boolean = false,
    val canRemoveOriginal: Boolean = false,
    val hasManageableFiles: Boolean = false,
    val downloadWaitStatus: DownloadWaitStatus? = null,
    val downloadSizeBytes: Long? = null,
    val selectedCoreId: String? = null,
    val siblingGameIds: List<Long> = emptyList(),
    val currentGameIndex: Int = -1,
    val showRatingPicker: Boolean = false,
    val ratingPickerType: RatingType = RatingType.OPINION,
    val ratingPickerValue: Int = 0,
    val showStatusPicker: Boolean = false,
    val statusPickerValue: String? = null,
    val showRatingsStatusMenu: Boolean = false,
    val ratingsStatusFocusIndex: Int = 0,
    val showMissingDiscPrompt: Boolean = false,
    val missingDiscNumbers: List<Int> = emptyList(),
    val updateFiles: List<UpdateFileUi> = emptyList(),
    val dlcFiles: List<UpdateFileUi> = emptyList(),
    val syncProgress: SyncProgress = SyncProgress.Idle,
    @Deprecated("Use syncProgress instead")
    val syncState: SyncState = SyncState.Idle,
    val isSyncing: Boolean = false,
    val syncOverlayState: SyncOverlayState? = null,
    val sessionEndRunning: Boolean = false,
    val memcardPickerState: com.nendo.argosy.ui.screens.common.MemcardPickerState? = null,
    val memcardPickerFocusIndex: Int = 0,
    val launchVariantPickerState: com.nendo.argosy.ui.screens.common.VariantPickerState? = null,
    val launchVariantPickerFocusIndex: Int = 0,
    val relatedGames: List<com.nendo.argosy.ui.screens.home.HomeGameUi> = emptyList(),
    val saveChannel: SaveChannelState = SaveChannelState(),
    val syncScreenshotsEnabled: Boolean = false,
    val saveStatusInfo: SaveStatusInfo? = null,
    val isSyncingSaves: Boolean = false,
    val showPermissionModal: Boolean = false,
    val focusedScreenshotIndex: Int = 0,
    val showScreenshotViewer: Boolean = false,
    val viewerScreenshotIndex: Int = 0,
    val viewerVideoPaused: Boolean = false,
    val repairedBackgroundPath: String? = null,
    val showExtractionFailedPrompt: Boolean = false,
    val extractionFailedInfo: ExtractionFailedInfo? = null,
    val extractionPromptFocusIndex: Int = 0,
    val showAddToCollectionModal: Boolean = false,
    val collections: List<CollectionItemUi> = emptyList(),
    val collectionModalFocusIndex: Int = 0,
    val showCreateCollectionDialog: Boolean = false,
    /**
     * The achievement the Achievements section was opened on from outside game details, held until
     * the game's achievements arrive and the row can be found. Zero focuses the first row.
     */
    val achievementEntryFocusRaId: Long? = null,
    val reviewSummary: com.nendo.argosy.data.social.ReviewSummary? = null,
    val friendsActivity: List<com.nendo.argosy.data.social.FriendActivity> = emptyList(),
    val reviewPage: com.nendo.argosy.data.social.GameReviewsPage? = null,
    val reviewEditor: ReviewEditorState? = null,
    val hasVariants: Boolean = false,
    val hasSiblingGroup: Boolean = false,
    val hasGameMusic: Boolean = false,
    val hasDownloadFormats: Boolean = false,
    val canLinkConsoles: Boolean = false,
    val hasSocialAccount: Boolean = false,
    val isPrivate: Boolean = false,
    val canMarkPrivate: Boolean = false,
    val perGameSettings: com.nendo.argosy.ui.screens.gamedetail.delegates.PerGameSettingsState =
        com.nendo.argosy.ui.screens.gamedetail.delegates.PerGameSettingsState(),
    val running: com.nendo.argosy.ui.common.RunningGameUi? = null,
    val runningMoveTargets: List<com.nendo.argosy.ui.screens.running.RunningMoveTarget> = emptyList(),
    val stream: com.nendo.argosy.ui.screens.stream.StreamOffer? = null
) {
    val hasPreviousGame: Boolean get() = currentGameIndex > 0
    val hasNextGame: Boolean get() = currentGameIndex >= 0 && currentGameIndex < siblingGameIds.size - 1

    val offersPrivacy: Boolean get() = hasSocialAccount && canMarkPrivate

    val showsRunningFrame: Boolean get() = running?.snapshotPath != null

    val reviewListHasWriteRow: Boolean
        get() = hasSocialAccount && game?.igdbId != null && reviewPage?.myReview == null

    val reviewRowCount: Int get() = reviewRows(reviewPage, reviewListHasWriteRow).size

    val canSyncSaves: Boolean
        get() {
            val status = saveStatusInfo?.status
            return status != null &&
                status != com.nendo.argosy.ui.screens.gamedetail.components.SaveSyncStatus.NO_SAVE &&
                status != com.nendo.argosy.ui.screens.gamedetail.components.SaveSyncStatus.NOT_CONFIGURED
        }

    val offersPerGameSettings: Boolean
        get() = game != null && !game.isSteamGame && !game.isAndroidApp

    val offersStartOptions: Boolean
        get() = downloadStatus == GameDownloadStatus.DOWNLOADED && game?.isBuiltInEmulator == true

    private val offersLinkPlay: Boolean
        get() = canLinkConsoles && offersStartOptions && running == null &&
            game?.platformSlug?.let(com.nendo.argosy.libretro.linkplay.LinkCore::forPlatform) != null

    /**
     * The achievement rows the Achievements section lists under [achievementFilter], unlocked
     * first. A row index of [DetailFocus.achievementRow] counts into this list.
     */
    val achievementRows: List<AchievementUi>
        get() = game?.achievements.orEmpty().revealing(revealedAchievementKeys).unlockedFirst().filter { achievement ->
            when (achievementFilter) {
                AchievementFilter.ALL -> true
                AchievementFilter.UNLOCKED -> achievement.isUnlocked
                AchievementFilter.LOCKED -> !achievement.isUnlocked
            }
        }

    // Convenience accessors for backward compatibility
    val showSaveCacheDialog: Boolean get() = saveChannel.isVisible
    val showRenameDialog: Boolean get() = saveChannel.showRenameDialog

    val isViewerOnVideo: Boolean
        get() = showScreenshotViewer && game?.screenshots?.getOrNull(viewerScreenshotIndex)?.isVideo == true

    fun moreOptionsContext(hasSteamBackups: Boolean): MoreOptionsContext = MoreOptionsContext(
        isDownloaded = downloadStatus == GameDownloadStatus.DOWNLOADED,
        playableWithoutFile = playableWithoutFile,
        isRommGame = game?.isRommGame == true,
        isLocalOnly = game?.isLocalOnly == true,
        isAndroidApp = game?.isAndroidApp == true,
        needsInstall = downloadStatus == GameDownloadStatus.NEEDS_INSTALL,
        isSteamGame = game?.isSteamGame == true,
        canRemoveFromLibrary = game?.canRemoveFromLibrary == true &&
            (downloadStatus != GameDownloadStatus.DOWNLOADED || playableWithoutFile),
        canManageSaves = game?.canManageSaves == true,
        canManageStates = game?.canManageStates == true,
        hasSteamBackups = hasSteamBackups,
        isMultiDisc = game?.isMultiDisc == true,
        hasVariants = hasVariants,
        hasSiblingGroup = hasSiblingGroup,
        hasUpdates = updateFiles.isNotEmpty() || dlcFiles.isNotEmpty(),
        hasManageableFiles = hasManageableFiles,
        platformSlug = game?.platformSlug,
        launchDisplayCount = launchDisplayNumbers.size,
        offersDownload = stream?.leads == true,
        offersDownloadAs = hasDownloadFormats && downloadStatus == GameDownloadStatus.NOT_DOWNLOADED,
        hasMusic = hasGameMusic,
        canRemoveOriginal = canRemoveOriginal,
        isHidden = game?.isHidden == true,
        managingLauncherName = game?.managingLauncherName,
        steamLauncherName = game?.takeIf { it.steamLauncherSetManually }?.steamLauncherName,
        titleId = game?.titleId,
        launchDisplayNumber = launchDisplayNumbers.getOrNull(launchDisplayIndex),
        isRunning = running != null,
        moveTargetScreens = runningMoveTargets.map { it.screenNumber },
        offersStartOptions = offersStartOptions,
        offersLinkPlay = offersLinkPlay,
        offersSyncSaves = canSyncSaves,
        visibleToFriends = (!isPrivate).takeIf { offersPrivacy },
        offersPerGameSettings = offersPerGameSettings,
        secondaryStream = stream?.takeIf { !it.leads }
    )

    /**
     * The sections this state shows on the rail and the size of each. Focus is resolved against
     * it everywhere, so every reader has to build it here.
     */
    val detailLayout: DetailLayout
        get() {
            val shown = game
            val sections = buildList {
                add(DetailSection.OVERVIEW)
                if (playHistory.days.isNotEmpty()) add(DetailSection.PLAY_TIME)
                if (shown?.screenshots?.isNotEmpty() == true) add(DetailSection.SCREENSHOTS)
                if (shown?.achievements?.isNotEmpty() == true) add(DetailSection.ACHIEVEMENTS)
                if (documents.isNotEmpty()) add(DetailSection.DOCUMENTS)
                if (hasSocialAccount && shown?.igdbId != null) add(DetailSection.REVIEWS)
                if (relatedGames.isNotEmpty()) add(DetailSection.RELATED)
            }
            val overviewStops = buildList {
                add(OverviewStop.PLAY)
                add(OverviewStop.FAVORITE)
                add(OverviewStop.OPTIONS)
                if (shown?.isLocalOnly == true) add(OverviewStop.MATCH)
                if (!shown?.description.isNullOrBlank()) add(OverviewStop.DESCRIPTION)
                val scrollsToFigure = overviewStacking.body && shown?.hasFinishTimes == true
                if ((playHistory.days.isNotEmpty() || scrollsToFigure) && !showsRunningFrame) add(OverviewStop.PLAY_FIGURE)
            }
            val tokens = ComponentDefaults.GameDetail
            return DetailLayout(
                sections = sections,
                overviewStops = overviewStops,
                overviewStacking = overviewStacking,
                playTime = PlayTimeStops.of(playHistory, playTimeTab),
                screenshotCount = shown?.screenshots?.size ?: 0,
                screenshotColumns = if (isNarrowLayout) tokens.screenshotColumnsNarrow else tokens.screenshotColumns,
                achievementRowCount = achievementRows.size,
                achievementFilter = achievementFilter,
                documentCount = documents.size,
                reviewRowCount = reviewRowCount,
                relatedCount = relatedGames.size,
                relatedColumns = if (isNarrowLayout) tokens.relatedColumnsNarrow else tokens.relatedColumns
            )
        }

    val detailFocus: DetailFocus get() = requestedFocus.within(detailLayout)
}

/**
 * Moves focus onto the row of [GameDetailUiState.achievementEntryFocusRaId] in the Achievements
 * section once [achievements] has rows, with every achievement listed, and drops the request. An
 * achievement the section does not hold focuses the first row.
 */
fun GameDetailUiState.withAchievementEntryFocus(achievements: List<AchievementUi>): GameDetailUiState {
    val raId = achievementEntryFocusRaId ?: return this
    if (achievements.isEmpty()) return this
    val row = achievements.unlockedFirst().indexOfFirst { it.raId == raId }.coerceAtLeast(0)
    return copy(
        requestedFocus = DetailFocus(DetailSection.ACHIEVEMENTS, DetailZone.SECTION, ACHIEVEMENT_FILTER_STOPS + row),
        achievementFilter = AchievementFilter.ALL,
        achievementEntryFocusRaId = null
    )
}
