package com.nendo.argosy.ui.components

import androidx.annotation.StringRes
import com.nendo.argosy.R
import com.nendo.argosy.data.local.entity.PageAudioKind
import com.nendo.argosy.data.local.entity.PageBackgroundKind
import com.nendo.argosy.data.repository.HomeTileRepository
import com.nendo.argosy.domain.model.CustomGridConfig
import com.nendo.argosy.domain.model.CustomGridLayout
import com.nendo.argosy.domain.model.CustomGridShape
import com.nendo.argosy.domain.model.FeatureTileKind
import com.nendo.argosy.domain.model.FolderAppearance
import com.nendo.argosy.domain.model.FolderMemberSize
import com.nendo.argosy.domain.model.GridCell
import com.nendo.argosy.domain.model.HomeGridKind
import com.nendo.argosy.domain.model.HomeScrollAxis
import com.nendo.argosy.domain.model.HomeTile
import com.nendo.argosy.domain.model.HomeTileTargetRef
import com.nendo.argosy.domain.model.SCROLL_AXIS_BOUND
import com.nendo.argosy.domain.model.TileImageSource
import com.nendo.argosy.domain.model.TilePlacement
import com.nendo.argosy.domain.model.TileRect
import com.nendo.argosy.domain.model.customCover
import com.nendo.argosy.domain.model.folderMembers
import com.nendo.argosy.domain.model.gridKindFor
import com.nendo.argosy.domain.model.isDecor
import com.nendo.argosy.domain.model.measureFillRows
import com.nendo.argosy.domain.model.mergeTargetFor
import com.nendo.argosy.domain.model.newSectionStart as sectionStartAtCursor
import com.nendo.argosy.domain.model.placeScrollTiles
import com.nendo.argosy.domain.model.placeTiles
import com.nendo.argosy.domain.model.sectionHolding
import com.nendo.argosy.domain.model.sectionLines
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

/**
 * Whether a tile of this target draws a game's cover, and so can choose how that cover sits in
 * its cell. A random or continue tile shows whichever game it currently resolves to.
 */
internal fun HomeTileTargetRef.showsGameCover(): Boolean = when (this) {
    is HomeTileTargetRef.Game -> true
    is HomeTileTargetRef.Feature -> kind != FeatureTileKind.RA_SUMMARY
    is HomeTileTargetRef.Folder -> true
    is HomeTileTargetRef.Collection -> coverSource != null
    else -> false
}

enum class CustomTileMenuAction {
    EDIT_HOME;

    @get:StringRes
    val labelRes: Int
        get() = when (this) {
            EDIT_HOME -> R.string.home_tile_menu_edit_home
        }
}

/**
 * A folder opened over the grid. [autoMembers] holds an auto-folder's matching games as tiles, and is
 * null for a hand-filled folder, whose members are read from the grid's own tiles.
 *
 * [heldMemberId] is the member lifted in edit mode, and [draftOrder] the member ids in the order the
 * lift has moved them to; both are null while nothing is lifted.
 */
data class FolderOverlayState(
    val folderId: Long,
    val focusIndex: Int = 0,
    val autoMembers: List<HomeTile>? = null,
    val isLoading: Boolean = false,
    val heldMemberId: Long? = null,
    val draftOrder: List<Long>? = null
)

/**
 * Choosing which folder the tile [tileId] goes into. Row 0 creates a new folder; the rest are
 * [CustomGridState.handFolders] in order.
 */
data class FolderChooserState(val tileId: Long, val focusIndex: Int = 0)

/**
 * Renaming the folder [folderId], starting from [initialName].
 */
data class FolderNamingState(
    val folderId: Long,
    val initialName: String
)

/**
 * Which decoration a source chooser or file browser is choosing a picture for.
 */
enum class DecorKind { IMAGE, STICKER }

/**
 * Where a picture chosen through the decoration chooser lands: a new image or sticker tile on the
 * cursor's cell, one of a folder's two pictures, the cover of a collection or library link tile, or
 * the picture an image or sticker tile already on the grid shows.
 */
sealed interface PicturePurpose {
    data class Decor(val kind: DecorKind) : PicturePurpose
    data class FolderCover(val folderId: Long) : PicturePurpose
    data class FolderBackdrop(val folderId: Long) : PicturePurpose
    data class TileCover(val tileId: Long) : PicturePurpose
    data class DecorPicture(val tileId: Long) : PicturePurpose
}

val FolderMemberSize.columns: Int
    get() = when (this) {
        FolderMemberSize.SMALL -> ComponentDefaults.CustomGrid.folderColumnsSmall
        FolderMemberSize.MEDIUM -> ComponentDefaults.CustomGrid.folderColumns
        FolderMemberSize.LARGE -> ComponentDefaults.CustomGrid.folderColumnsLarge
    }

/**
 * Which of a page's two decorations is being chosen. Both are picked the same way, so they share a
 * chooser rather than each growing their own.
 */
enum class PageChooserKind { BACKDROP, MUSIC, FOCUS_GAME, DECOR }

/**
 * What confirming a row in the page chooser does. Rows that lead somewhere are separate from rows
 * that settle the choice, so the chooser never has to guess which it is looking at.
 */
sealed interface PageChooserAction {
    data object OpenFileBrowser : PageChooserAction
    data object BrowseGameArt : PageChooserAction
    data class OpenGameArt(val gameId: Long, val title: String) : PageChooserAction
    data class UseArt(val path: String) : PageChooserAction
    data object UseGameBackground : PageChooserAction
    data class UseTrack(val path: String) : PageChooserAction
    data class UseFocusGame(val gameId: Long) : PageChooserAction
    data object UseTileAudio : PageChooserAction
    data object UseLauncherMusic : PageChooserAction
    data object UseSilence : PageChooserAction
    data object ClearBackdrop : PageChooserAction
    data object UseCoverGlow : PageChooserAction
    data object UseBackdropForAllPages : PageChooserAction
    data object UseDefaultBackdrop : PageChooserAction
    data object ClearDefaultBackdrop : PageChooserAction
    data class UseDecorArt(val slot: com.nendo.argosy.domain.model.TileArtSlot) : PageChooserAction
}

/**
 * A row in the page chooser. A header labels the group beneath it and is skipped by the cursor.
 * [themeLabel] and [themeSubtitle] replace [label] and [subtitle] while the theme draws a backdrop.
 */
data class PageChooserEntry(
    val label: String,
    val subtitle: String? = null,
    val previewPath: String? = null,
    val isHeader: Boolean = false,
    val action: PageChooserAction? = null,
    val themeLabel: String? = null,
    val themeSubtitle: String? = null
)

/**
 * Choosing what a page shows or plays. [gameId] is set once a game has been opened, which is what
 * tells Back whether to leave the chooser or step back to the list of games. [sectionStart] names
 * the section of a scrolling grid the choice lands on, and is null on a paged grid.
 */
data class PageChooserState(
    val kind: PageChooserKind,
    val page: Int,
    val sectionStart: Int? = null,
    val entries: List<PageChooserEntry> = emptyList(),
    val focusIndex: Int = 0,
    val query: String = "",
    val isSearching: Boolean = false,
    val isLoading: Boolean = false,
    val gameId: Long? = null,
    val gameTitle: String? = null,
    val searchFocused: Boolean = false,
    val searchKeyboardOpen: Boolean = false
) {
    val offersSearch: Boolean
        get() = gameTitle != null && gameId == null

    /**
     * Null once a game has been opened: the heading is then [gameTitle].
     */
    @get:StringRes
    val titleRes: Int?
        get() = when {
            kind == PageChooserKind.FOCUS_GAME -> R.string.ui_page_chooser_title_focus_game
            gameId != null && !gameTitle.isNullOrBlank() -> null
            kind == PageChooserKind.BACKDROP -> R.string.ui_page_chooser_title_backdrop
            kind == PageChooserKind.DECOR -> R.string.ui_page_chooser_title_decor
            else -> R.string.ui_page_chooser_title_music
        }

    @get:StringRes
    val subtitleRes: Int
        get() = when {
            kind == PageChooserKind.FOCUS_GAME -> R.string.ui_page_chooser_subtitle_focus_game
            gameId != null -> R.string.ui_page_chooser_subtitle_game_art
            kind == PageChooserKind.BACKDROP -> R.string.ui_page_chooser_subtitle_backdrop
            kind == PageChooserKind.DECOR -> R.string.ui_page_chooser_subtitle_decor
            else -> R.string.ui_page_chooser_subtitle_music
        }
}

/**
 * What a page shows behind its tiles and what it does about sound. Held per page rather than per
 * position, so an arrangement keeps its look when the pages around it move.
 *
 * [blurPercent] null follows the launcher's background blur; [dimPercent] null draws no dim.
 */
data class GridPageSettings(
    val backgroundKind: PageBackgroundKind = PageBackgroundKind.NONE,
    val backgroundPath: String? = null,
    val backgroundGameId: Long? = null,
    val audioKind: PageAudioKind = PageAudioKind.GLOBAL,
    val audioPath: String? = null,
    val blurPercent: Int? = null,
    val dimPercent: Int? = null
) {
    val hasBackground: Boolean
        get() = backgroundKind != PageBackgroundKind.NONE && backgroundPath != null

    val dimAlpha: Float
        get() = (dimPercent ?: 0).coerceIn(0, PAGE_LOOK_PERCENT_MAX) / PAGE_LOOK_PERCENT_MAX.toFloat()

    /**
     * Whether the launcher's own music should stand aside while this page is shown.
     */
    val silencesGlobalAudio: Boolean
        get() = audioKind != PageAudioKind.GLOBAL
}

const val PAGE_LOOK_PERCENT_MAX = 100

/**
 * The backdrop every page and section without one of its own shows, with its blur and dim. One per
 * account, shared by the paged and scrolling grids; it carries no sound.
 */
data class GridBackdrop(
    val kind: PageBackgroundKind,
    val path: String? = null,
    val gameId: Long? = null,
    val blurPercent: Int? = null,
    val dimPercent: Int? = null
)

fun GridPageSettings.toBackdrop(): GridBackdrop = GridBackdrop(
    kind = backgroundKind,
    path = backgroundPath,
    gameId = backgroundGameId,
    blurPercent = blurPercent,
    dimPercent = dimPercent
)

/**
 * The look drawn for these settings. A page or section with a backdrop of its own keeps its own
 * backdrop, blur and dim; one with none takes all three from [default]. Sound is never replaced.
 */
fun GridPageSettings.withDefaultBackdrop(default: GridBackdrop?): GridPageSettings {
    if (backgroundKind != PageBackgroundKind.NONE || default == null) return this
    return copy(
        backgroundKind = default.kind,
        backgroundPath = default.path,
        backgroundGameId = default.gameId,
        blurPercent = default.blurPercent,
        dimPercent = default.dimPercent
    )
}

/**
 * The rows closing the backdrop chooser for a page or section holding [own], given the shared
 * [default]: no backdrop while nothing is shared, sharing a backdrop the page owns that is not
 * already the shared one, returning a page with its own backdrop to the shared one, and removing
 * the shared one.
 */
fun sharedBackdropActions(own: GridPageSettings, default: GridBackdrop?): List<PageChooserAction> = buildList {
    val ownsBackdrop = own.backgroundKind != PageBackgroundKind.NONE
    if (default == null) add(PageChooserAction.ClearBackdrop)
    if (ownsBackdrop && own.toBackdrop() != default) add(PageChooserAction.UseBackdropForAllPages)
    if (ownsBackdrop && default != null) add(PageChooserAction.UseDefaultBackdrop)
    if (default != null) add(PageChooserAction.ClearDefaultBackdrop)
}

/**
 * Editing a placed tile. Moving and resizing are the same activity with the d-pad meaning two
 * different things, so they are one mode you switch within rather than two you enter separately.
 */
enum class TileEditMode { NONE, MOVE, RESIZE }

/**
 * What choosing a picker row does. [PLACE] fills the focused cell; [TRACK_RA_GAME] names the game
 * the RetroAchievements tile being set up will follow, so the same modal serves both without the
 * grid guessing from context which one it is answering.
 */
enum class TilePickerPurpose { PLACE, TRACK_RA_GAME }

/**
 * The little the grid has to know about one RetroAchievements tile's content to route a press and
 * name it on the editor's card. [entryCount] is every badge the tile could browse; how many its
 * shelf shows depends on the tile's size. [gameTitle], [earned] and [total] describe a followed
 * game; [latestUnlockGame] is the game of the newest unlock.
 */
data class RaTileStatus(
    val signedIn: Boolean = false,
    val tracksGame: Boolean = false,
    val entryCount: Int = 0,
    val gameTitle: String? = null,
    val earned: Int = 0,
    val total: Int = 0,
    val latestUnlockGame: String? = null
) {
    fun browseCount(size: RaTileSize): Int = raShelfCount(size, tracksGame, entryCount)
}

/**
 * Everything the custom grid needs to draw and edit itself, held once for both home surfaces.
 *
 * The page shape lives here rather than being derived at render time because the cursor, the bounds
 * a move is checked against and the tiles a page can hold all have to agree on it, and only the
 * composable that measures the screen knows what it is.
 */
data class CustomGridState(
    val tiles: List<HomeTile> = emptyList(),
    val page: Int = 0,
    val cell: GridCell = GridCell(0, 0),
    val columns: Int = 0,
    val rows: Int = 0,
    val editMode: TileEditMode = TileEditMode.NONE,
    val editingTileId: Long? = null,
    val editingRect: TileRect? = null,
    /**
     * The lifted tile's fill-row flag while it is held, or null to keep the stored one.
     */
    val editingFillRow: Boolean? = null,
    val editingPage: Int? = null,
    val pendingPage: Int? = null,
    val autoFit: Boolean = true,
    val storedPages: Int = 0,
    val showMenu: Boolean = false,
    val menuFocusIndex: Int = 0,
    val menuListsHidden: Boolean = false,
    /**
     * Screens the focused tile can be launched on, listed above the tile's own actions while the
     * menu is open. Empty unless two or more screens are attached and the tile is an app or a
     * downloaded game.
     */
    val menuScreens: List<AppMenuRow.OpenOnScreen> = emptyList(),
    val showPicker: Boolean = false,
    val pickerQuery: String = "",
    val pickerSearchFocused: Boolean = false,
    val pickerKeyboardOpen: Boolean = false,
    val pickerCategory: TilePickerCategory = TilePickerCategory.GAMES,
    /**
     * The media library the picker has drilled into, or null while it is offering the libraries
     * themselves. Back steps out of a library before it closes the picker.
     */
    val pickerLibraryId: String? = null,
    val pickerFocusIndex: Int = 0,
    val pickerEntries: List<TilePickerEntry> = emptyList(),
    val pickerPurpose: TilePickerPurpose = TilePickerPurpose.PLACE,
    val pickerTabsFocused: Boolean = false,
    /**
     * The tile a game named in the picker is given to, or null when the pick places a new tile.
     */
    val pickerTileId: Long? = null,
    val filterPicker: FilterPickerState? = null,
    val mediaAvailable: Boolean = false,
    val supportsLocalVideo: Boolean = false,
    /**
     * Whether this surface can run the RetroAchievements tile's setup. It needs a picker source for
     * the games the tile can follow, which the companion does not have.
     */
    val supportsRaTileSetup: Boolean = false,
    val supportsFolderRules: Boolean = false,
    /**
     * Each RetroAchievements tile's status, keyed by tile id. A tile with no entry reads as signed
     * out.
     */
    val raTiles: Map<Long, RaTileStatus> = emptyMap(),
    /**
     * The tile currently holding the d-pad, or null. An engaged tile plays with sound and takes
     * the directional keys for its own transport; Menu and system Back are never taken, so there
     * is always a way out.
     */
    val engagedTileId: Long? = null,
    val engagedPaused: Boolean = false,
    /**
     * Counts seek presses since the tile was engaged, signed by direction. The player owns the
     * clock, so a press is sent as a step to take rather than a position to move to.
     */
    val engagedSeekTicks: Int = 0,
    /**
     * Which badge an engaged RetroAchievements tile has under the cursor, as a position in its
     * browse list. Meaningless for a playing tile, which has a clock rather than a list.
     */
    val engagedIndex: Int = 0,
    /**
     * How many games each stack tile holds, library link or collection, keyed by tile id. A tile
     * absent here or at zero has no stack and draws its summary.
     */
    val libraryStackSizes: Map<Long, Int> = emptyMap(),
    /**
     * The card each stack tile was last left on, keyed by tile id. Held for as long as this
     * screen is, and never stored.
     */
    val libraryStackPositions: Map<Long, Int> = emptyMap(),
    /**
     * Local files the media tiles on this page resolve to, keyed by tile id. Only tiles with an
     * entry here can preview; everything else draws its poster.
     */
    val tilePlayback: Map<Long, String> = emptyMap(),
    /**
     * Where playback had reached when a tile was last torn down, keyed by the file itself. A page
     * turn releases the decoders that page was using, so without this a tile restarts every time it
     * is returned to. Keyed by file rather than by tile so a tile that moves on to another episode
     * starts that one from the beginning.
     */
    val playbackPositions: Map<String, Long> = emptyMap(),
    /**
     * Per-page look and sound, keyed by the page's position. Absent means the page has never been
     * given either and draws the launcher's own background and music.
     */
    val pageSettings: Map<Int, GridPageSettings> = emptyMap(),
    /**
     * Per-section look and sound of the scrolling grid, keyed by the line along the scroll axis each
     * section starts on. A section runs to the next section's start.
     */
    val sectionSettings: Map<Int, GridPageSettings> = emptyMap(),
    /**
     * The backdrop shown by every page and section without one of its own, or null when none is
     * shared.
     */
    val defaultBackdrop: GridBackdrop? = null,
    /**
     * The section whose music a scrolling grid is playing, which trails [currentSectionStart].
     */
    val heardSectionStart: Int? = null,
    val pendingBackgroundPage: Int? = null,
    val pendingBackgroundSection: Int? = null,
    val pageChooser: PageChooserState? = null,
    val mediaSetup: MediaTileSetup? = null,
    val showFileBrowser: Boolean = false,
    val pendingAdd: TilePickerEntry? = null,
    val pendingAddFocusIndex: Int = 0,
    val scrollAxis: HomeScrollAxis? = null,
    val gridConfig: CustomGridConfig = CustomGridConfig(),
    val folderOverlay: FolderOverlayState? = null,
    val folderChooser: FolderChooserState? = null,
    val folderNaming: FolderNamingState? = null,
    val pendingPicture: PicturePurpose? = null,
    /**
     * The edit mode, or null outside it. Image and sticker tiles take the cursor only while it is on.
     */
    val editor: GridEditorState? = null
) {

    /**
     * Whether edit mode has zoomed into an opened hand folder, editing its members.
     */
    val isFolderZoomed: Boolean
        get() = editor?.level == EditorLevel.FOLDER && folderOverlay != null

    val isHoldingMember: Boolean
        get() = folderOverlay?.heldMemberId != null

    val editedTile: HomeTile?
        get() = if (editor?.level == EditorLevel.FOLDER) focusedFolderMember else focusedTile

    /**
     * The folder a lifted tile would be filed into if dropped now: a folder under the cursor, once the
     * lift has moved the tile off where it was picked up. Null for a lifted folder or decoration, which
     * never go inside one.
     */
    val dropFolder: HomeTile?
        get() {
            if (!isEditing) return null
            val heldId = editingTileId ?: return null
            val stored = tiles.firstOrNull { it.id == heldId } ?: return null
            if (stored.target is HomeTileTargetRef.Folder || stored.target.isDecor) return null
            val draft = editingRect ?: return null
            val moved = draft.columnIndex != stored.rect.columnIndex ||
                draft.rowIndex != stored.rect.rowIndex ||
                (editingPage ?: stored.pageIndex) != stored.pageIndex
            if (!moved) return null
            return tilesOnPage(page).firstOrNull {
                it.id != heldId && it.target is HomeTileTargetRef.Folder && it.rect.covers(cell.columnIndex, cell.rowIndex)
            }
        }

    val openFolderAppearance: FolderAppearance
        get() = (openFolder?.target as? HomeTileTargetRef.Folder)?.appearance ?: FolderAppearance()

    val decorFocusable: Boolean
        get() = isEditMode

    fun isFocusable(tile: HomeTile): Boolean = decorFocusable || !tile.target.isDecor

    /**
     * The hand-filled folders on the grid, in stored order: the folders a tile can be moved into.
     */
    val handFolders: List<HomeTile>
        get() = tiles.filter { tile ->
            val folder = tile.target as? HomeTileTargetRef.Folder
            folder != null && folder.rule == null && !tile.isInFolder && tile.kind == kind
        }

    val openFolder: HomeTile?
        get() = folderOverlay?.let { overlay -> tiles.firstOrNull { it.id == overlay.folderId } }

    val openFolderMembers: List<HomeTile>
        get() {
            val overlay = folderOverlay ?: return emptyList()
            overlay.autoMembers?.let { return it }
            val members = folderMembers(tiles, overlay.folderId)
            val order = overlay.draftOrder ?: return members
            return members.sortedBy { member -> order.indexOf(member.id).let { if (it < 0) order.size else it } }
        }

    val focusedFolderMember: HomeTile?
        get() = folderOverlay?.let { openFolderMembers.getOrNull(it.focusIndex) }

    val isOpenFolderAuto: Boolean
        get() = (openFolder?.target as? HomeTileTargetRef.Folder)?.rule != null

    /**
     * Rows the folder chooser lists: a new folder first, then every hand-filled folder except the
     * one the tile already sits in.
     */
    val folderChooserTargets: List<HomeTile>
        get() {
            val chooser = folderChooser ?: return emptyList()
            val parent = tiles.firstOrNull { it.id == chooser.tileId }?.parentTileId
            return handFolders.filter { it.id != chooser.tileId && it.id != parent }
        }

    val isScrolling: Boolean
        get() = scrollAxis != null

    val layout: CustomGridLayout
        get() = CustomGridLayout(
            shape = CustomGridShape(columns.coerceAtLeast(1), rows.coerceAtLeast(1)),
            scrollAxis = scrollAxis
        )

    val kind: HomeGridKind
        get() = gridKindFor(scrollAxis)

    /**
     * The bounds tiles are placed and edited within: the page shape, with the scroll axis of a
     * scrolling grid raised to [SCROLL_AXIS_BOUND].
     */
    val layoutColumns: Int
        get() = if (scrollAxis == HomeScrollAxis.HORIZONTAL) SCROLL_AXIS_BOUND else columns

    val layoutRows: Int
        get() = if (scrollAxis == HomeScrollAxis.VERTICAL) SCROLL_AXIS_BOUND else rows

    /**
     * The widest a tile starting at [columnIndex] may be: the columns left before the grid's edge, and
     * never more than the screen shows when the columns scroll.
     */
    fun columnSpanCeiling(columnIndex: Int): Int =
        minOf(layoutColumns - columnIndex, columns.coerceAtLeast(1)).coerceAtLeast(1)

    /**
     * Lines a scrolling grid draws along its scroll axis: the tiles plus one empty line after the
     * furthest, never fewer than the screen shows or than the cursor needs. Zero for a paged grid.
     */
    val scrollExtent: Int
        get() {
            val axis = scrollAxis ?: return 0
            val visible = if (axis == HomeScrollAxis.VERTICAL) rows else columns
            val furthest = tilesOnPage(page).maxOfOrNull {
                if (axis == HomeScrollAxis.VERTICAL) it.rect.lastRow else it.rect.lastColumn
            } ?: -1
            return maxOf(visible, furthest + 2, cell.lineOn(axis) + 1)
        }

    /**
     * The bounds the cursor moves within: the page shape, or the fixed axis by [scrollExtent].
     */
    val canvasColumns: Int
        get() = if (scrollAxis == HomeScrollAxis.HORIZONTAL) scrollExtent else columns

    val canvasRows: Int
        get() = if (scrollAxis == HomeScrollAxis.VERTICAL) scrollExtent else rows

    val scrollBands: List<IntRange>
        get() {
            val axis = scrollAxis ?: return emptyList()
            val extent = scrollExtent
            val reach = IntArray(extent) { it }
            tilesOnPage(page).forEach { tile ->
                val start = if (axis == HomeScrollAxis.VERTICAL) tile.rect.rowIndex else tile.rect.columnIndex
                val end = if (axis == HomeScrollAxis.VERTICAL) tile.rect.lastRow else tile.rect.lastColumn
                if (start in 0 until extent) reach[start] = maxOf(reach[start], end.coerceAtMost(extent - 1))
            }
            val bands = mutableListOf<IntRange>()
            var bandStart = 0
            var bandEnd = -1
            for (line in 0 until extent) {
                bandEnd = maxOf(bandEnd, reach[line])
                if (line == bandEnd) {
                    bands += bandStart..bandEnd
                    bandStart = line + 1
                }
            }
            return bands
        }

    val focusedBandIndex: Int
        get() {
            val axis = scrollAxis ?: return 0
            val line = cell.lineOn(axis)
            return scrollBands.indexOfFirst { line in it }.coerceAtLeast(0)
        }

    private fun GridCell.lineOn(axis: HomeScrollAxis): Int =
        if (axis == HomeScrollAxis.VERTICAL) rowIndex else columnIndex

    /**
     * The kinds this grid can currently be filled from.
     *
     * Media stands on either of two feet. A signed-in account gives it library titles, and a surface
     * that can play a file already on the device gives it that file - so a reader with no media
     * server still meets the tab, because a video on their own storage is something they have rather
     * than a feature being advertised at them. A surface with neither sees no tab at all.
     */
    val pickerCategories: List<TilePickerCategory>
        get() = if (pickerPurpose == TilePickerPurpose.TRACK_RA_GAME) {
            listOf(TilePickerCategory.GAMES)
        } else {
            TilePickerCategory.entries.filter {
                it != TilePickerCategory.MEDIA || mediaAvailable || supportsLocalVideo
            }
        }

    val storedPageCount: Int
        get() = maxOf(
            (tiles.maxOfOrNull { it.pageIndex } ?: -1) + 1,
            storedPages,
            HomeTileRepository.DEFAULT_PAGE_COUNT
        )

    /**
     * Pages the grid currently shows. A tile carried onto the trailing stub makes that page real for
     * as long as the edit lasts, so the tile is visible on it while being placed; abandoning the edit
     * takes the page away again because nothing was ever stored there.
     */
    val pageCount: Int
        get() = maxOf(
            storedPageCount,
            (editingPage ?: -1) + 1,
            (pendingPage ?: -1) + 1
        )

    /**
     * Pages that actually exist, as opposed to pages the grid shows. The trailing stub and the
     * two-page display floor are conveniences of the view, so neither is something a delete can act
     * on: deleting one would remove nothing and leave the count where it was.
     */
    val realPageCount: Int
        get() = maxOf(
            (tiles.maxOfOrNull { it.pageIndex } ?: -1) + 1,
            storedPages,
            (pendingPage ?: -1) + 1
        )

    /**
     * Whether the current page can be deleted. The last remaining page is not offered: a grid with
     * no page at all is not a state the rest of the surface can render.
     */
    val canDeletePage: Boolean
        get() = !isScrolling && !isEditing && realPageCount > 1 && page in 0 until realPageCount

    val isOnAddPage: Boolean
        get() = !isScrolling && page >= pageCount

    /**
     * Whether a tile is lifted. Only true inside edit mode.
     */
    val isEditing: Boolean
        get() = editMode != TileEditMode.NONE

    val isEditMode: Boolean
        get() = editor != null

    /**
     * Whether the grid draws its cursor: never under a picker, and in edit mode only at the tile and
     * folder levels while the grid holds the d-pad.
     */
    val showsGridCursor: Boolean
        get() {
            if (activePicker != null) return false
            val editor = editor ?: return true
            val tileLevel = editor.level == EditorLevel.TILE || editor.level == EditorLevel.FOLDER
            return tileLevel && editor.area == EditorArea.GRID
        }

    /**
     * The lines of the section a scrolling grid highlights at the Section level while the grid holds
     * the d-pad, in place of a cursor; null everywhere else.
     */
    val focusedSectionLines: IntRange?
        get() {
            if (activePicker != null) return null
            val editor = editor ?: return null
            if (editor.level != EditorLevel.PAGE || editor.area != EditorArea.GRID) return null
            val start = currentSectionStart ?: return null
            return sectionLines(start, sectionSettings.keys)
        }

    /**
     * Whether edit mode draws its card strip: everywhere but the add-a-page stub below All pages.
     */
    val showsEditorStrip: Boolean
        get() {
            val editor = editor ?: return false
            return !isOnAddPage || editor.level == EditorLevel.ALL
        }

    /**
     * The card strip for the editor's current level; empty outside edit mode.
     */
    val editorStrip: List<EditorCard>
        get() = if (editor == null) emptyList() else editorCards(this)

    val focusedEditorCard: EditorCard?
        get() {
            val strip = editorStrip
            if (strip.isEmpty()) return null
            return strip[editor?.cardIndex?.coerceIn(0, strip.lastIndex) ?: 0]
        }

    /**
     * The destructive card a held confirm would commit: the focused strip card when it is one and
     * nothing is drawn over the strip.
     */
    val editorHoldTarget: EditorCardId?
        get() {
            val editor = editor ?: return null
            if (editor.area != EditorArea.STRIP || editor.solo != null || isEditing || isHoldingMember) return null
            val covered = showMenu || showPicker || showFileBrowser || pageChooser != null ||
                folderChooser != null || folderNaming != null ||
                filterPicker != null || mediaSetup != null || pendingAdd != null
            if (covered) return null
            return (focusedEditorCard as? EditorCard.Destructive)?.id
        }

    /**
     * The mode tab a lifted tile wears, or null without one. A tile lifted by an engaged Width or
     * Height card wears none.
     */
    @get:StringRes
    val editLabelRes: Int?
        get() = when {
            editor?.solo?.cardId?.let { it in SPAN_CARDS } == true -> null
            editMode == TileEditMode.MOVE -> R.string.ui_custom_grid_edit_move
            editMode == TileEditMode.RESIZE -> R.string.ui_custom_grid_edit_resize
            else -> null
        }

    /**
     * The page as it currently looks, with the tile being arranged shown at its draft rectangle.
     * The draft lives here rather than in the database so an interrupted edit leaves the stored
     * page exactly as it was.
     */
    fun tilesOnPage(pageIndex: Int): List<HomeTile> {
        val shown = placementOnPage(pageIndex).placed
        val editingId = editingTileId
        if (editingId == null || editingRect == null) return shown
        val withoutEditing = shown.filter { it.id != editingId }
        if (editingPage != pageIndex) return withoutEditing
        val carried = draftOf(editingId, withoutEditing) ?: return withoutEditing
        return withoutEditing + carried.copy(pageIndex = pageIndex)
    }

    private fun draftOf(id: Long, others: List<HomeTile>): HomeTile? {
        val stored = tiles.firstOrNull { it.id == id } ?: return null
        val rect = editingRect ?: return stored
        val drafted = stored.copy(rect = onScreen(rect), fillRow = editingFillRow ?: stored.fillRow)
        if (!drafted.fillRow) return drafted
        return measureFillRows(others + drafted, layoutColumns).firstOrNull { it.id == id } ?: drafted
    }

    /**
     * Stored tiles on [pageIndex] this screen cannot draw, in stored order. The tile being arranged
     * is never among them.
     */
    fun hiddenTilesOnPage(pageIndex: Int): List<HomeTile> =
        placementOnPage(pageIndex).displaced.filter { it.id != editingTileId }

    val hiddenTiles: List<HomeTile>
        get() = if (isOnAddPage) emptyList() else hiddenTilesOnPage(page)

    private fun placementOnPage(pageIndex: Int): TilePlacement {
        val stored = tiles.filter { it.pageIndex == pageIndex && it.kind == kind }
        if (columns <= 0 || rows <= 0) return TilePlacement(stored, emptyList())
        val axis = scrollAxis ?: return placeTiles(stored, layoutColumns, layoutRows)
        val lanes = CustomGridLayout(CustomGridShape(columns, rows), axis).lanes
        return TilePlacement(placeScrollTiles(stored, lanes, axis), emptyList())
    }

    private fun onScreen(rect: TileRect): TileRect =
        if (columns <= 0 || rows <= 0) rect else rect.trimmedTo(layoutColumns, layoutRows)

    /**
     * The tile being arranged, at its draft rectangle trimmed to this screen. Held by id so the tile
     * picked up stays the one that moves when two tiles cover the same cell.
     */
    val editingTile: HomeTile?
        get() = editingTileId?.let { id ->
            val page = editingPage ?: tiles.firstOrNull { it.id == id }?.pageIndex ?: return@let null
            draftOf(id, placementOnPage(page).placed.filter { it.id != id })
        }

    /**
     * The tile the next action applies to. While arranging that is the tile picked up, not whatever
     * happens to sit under the cursor: overlap is allowed there, so the cell can belong to two.
     */
    val focusedTile: HomeTile?
        get() = editingTile ?: tilesOnPage(page).firstOrNull {
            it.rect.covers(cell.columnIndex, cell.rowIndex) && isFocusable(it)
        }

    /**
     * Whether any tile, decoration included, covers the cursor's cell.
     */
    val isCellOccupied: Boolean
        get() = tilesOnPage(page).any { it.rect.covers(cell.columnIndex, cell.rowIndex) }

    /**
     * The start line of the section holding the cursor on a scrolling grid, or null on a paged grid.
     * Lines before every stored section belong to the first section, which starts at 0 whether or
     * not it has been stored.
     */
    val currentSectionStart: Int?
        get() {
            val axis = scrollAxis ?: return null
            return sectionHolding(cell.lineOn(axis), sectionSettings.keys)
        }

    /**
     * The file the page or section waiting on a chosen backdrop file shows now, or null when it
     * shows no file.
     */
    val pendingBackgroundFile: String?
        get() {
            val page = pendingBackgroundPage ?: return null
            val section = pendingBackgroundSection
            val settings = if (section != null) sectionSettings[section] else pageSettings[page]
            return settings?.takeIf { it.backgroundKind == PageBackgroundKind.FILE }?.backgroundPath
        }

    /**
     * The file the tile or folder waiting on [pendingPicture] shows now, or null when it shows no
     * file or the picture is for a decoration not yet placed.
     */
    val pendingPictureFile: String?
        get() {
            val purpose = pendingPicture ?: return null
            val target = when (purpose) {
                is PicturePurpose.Decor -> return null
                is PicturePurpose.TileCover -> tiles.firstOrNull { it.id == purpose.tileId }?.target
                is PicturePurpose.DecorPicture -> tiles.firstOrNull { it.id == purpose.tileId }?.target
                is PicturePurpose.FolderCover -> tiles.firstOrNull { it.id == purpose.folderId }?.target
                is PicturePurpose.FolderBackdrop -> tiles.firstOrNull { it.id == purpose.folderId }?.target
            }
            val source = when {
                purpose is PicturePurpose.TileCover -> target?.customCover
                target is HomeTileTargetRef.Image -> target.source
                target is HomeTileTargetRef.Sticker -> target.source
                target is HomeTileTargetRef.Folder && purpose is PicturePurpose.FolderCover ->
                    target.appearance.coverSource
                target is HomeTileTargetRef.Folder && purpose is PicturePurpose.FolderBackdrop ->
                    target.appearance.backdropSource
                else -> null
            }
            return (source as? TileImageSource.File)?.path
        }

    /**
     * The settings stored for the page shown, or for the section holding the cursor on a scrolling
     * grid, before [defaultBackdrop] fills a missing backdrop.
     */
    val ownPageSettings: GridPageSettings
        get() = if (isScrolling) {
            currentSectionStart?.let { sectionSettings[it] } ?: GridPageSettings()
        } else {
            pageSettings[page] ?: GridPageSettings()
        }

    val currentPageSettings: GridPageSettings
        get() = ownPageSettings.withDefaultBackdrop(defaultBackdrop)

    /**
     * Whether the page or section holding the cursor shows [defaultBackdrop] for want of its own.
     */
    val followsDefaultBackdrop: Boolean
        get() = defaultBackdrop != null && ownPageSettings.backgroundKind == PageBackgroundKind.NONE

    /**
     * The settings whose music plays: the page shown, or the section in [heardSectionStart].
     */
    val heardPageSettings: GridPageSettings
        get() = if (isScrolling) {
            heardSectionStart?.let { sectionSettings[it] } ?: GridPageSettings()
        } else {
            currentPageSettings
        }

    /**
     * Where a section created at the cursor would begin, or null when one already begins there or
     * the grid does not scroll.
     */
    val newSectionStart: Int?
        get() {
            val axis = scrollAxis ?: return null
            if (isEditing) return null
            return sectionStartAtCursor(cell.lineOn(axis), scrollBands, sectionSettings.keys)
        }

    /**
     * Whether the section holding the cursor can be deleted: a stored section other than the first.
     */
    val canDeleteSection: Boolean
        get() {
            val start = currentSectionStart ?: return false
            return !isEditing && start in sectionSettings && mergeTargetFor(start, sectionSettings.keys) != null
        }

    val engagedTile: HomeTile?
        get() = engagedTileId?.let { id -> tiles.firstOrNull { it.id == id } }

    /**
     * The file the engaged tile is playing, if it has one.
     */
    val engagedPlaybackPath: String?
        get() = engagedTileId?.let { tilePlayback[it] }

    /**
     * Whether the engaged tile is the RetroAchievements one, whose d-pad steps through badges
     * rather than scrubbing a clock.
     */
    val engagedRaTile: Boolean
        get() = engagedTile?.target.isRaSummary()

    val isFocusedRaTile: Boolean
        get() = focusedTile?.target.isRaSummary()

    fun raTileStatusOf(tileId: Long?): RaTileStatus = tileId?.let { raTiles[it] } ?: RaTileStatus()

    val focusedRaTileStatus: RaTileStatus
        get() = raTileStatusOf(focusedTile?.id)

    /**
     * How many badges the RetroAchievements tile [tileId] shows on its shelf at the size it is drawn
     * on this page, which is how far an engaged cursor walks.
     */
    fun raBrowseCountOf(tileId: Long?): Int {
        val id = tileId ?: return 0
        val tile = tilesOnPage(page).firstOrNull { it.id == id } ?: tiles.firstOrNull { it.id == id } ?: return 0
        return raTileStatusOf(id).browseCount(raTileSizeOf(tile.rect))
    }

    val focusedRaBrowseCount: Int
        get() = focusedTile?.let { raTileStatusOf(it.id).browseCount(raTileSizeOf(it.rect)) } ?: 0

    /**
     * Whether the secondary action browses the focused RetroAchievements tile: one following a game,
     * whose confirm plays the game, with achievements to step through.
     */
    val browsesFocusedRaTileOnSecondary: Boolean
        get() = !isEditMode && isFocusedRaTile && focusedRaTileStatus.tracksGame && focusedRaBrowseCount > 0

    fun libraryStackCardsOf(tileId: Long): Int = libraryStackCardCount(libraryStackSizes[tileId] ?: 0)

    fun libraryStackPosition(tileId: Long): Int =
        clampLibraryStackIndex(libraryStackPositions[tileId] ?: 0, libraryStackCardsOf(tileId))

    val engagedLibraryStack: Boolean
        get() = engagedTileId?.let { libraryStackCardsOf(it) > 0 } == true

    /**
     * The position in its game list of the cover on top of the engaged stack, or null when the
     * stack is not engaged or its trailing library card is on top.
     */
    val engagedLibraryStackGameIndex: Int?
        get() {
            val tileId = engagedTileId ?: return null
            return engagedIndex.takeIf { it in 0 until (libraryStackSizes[tileId] ?: 0) }
        }

    private fun HomeTileTargetRef?.isRaSummary(): Boolean =
        (this as? HomeTileTargetRef.Feature)?.kind == FeatureTileKind.RA_SUMMARY

    /**
     * The collection tile under the cursor, if it is one. A collection can be played through rather
     * than opened, so it is the one target that answers to more than a single action.
     */
    val focusedCollection: HomeTileTargetRef.Collection?
        get() = focusedTile?.target as? HomeTileTargetRef.Collection

    fun tileAt(target: GridCell): HomeTile? =
        tilesOnPage(page).firstOrNull { it.rect.covers(target.columnIndex, target.rowIndex) && isFocusable(it) }

    /**
     * The game under the cursor, which for a collection running as a queue is the game it would
     * launch. Everything acting on "the game here" then agrees, rather than a queue tile reading as
     * no game at all.
     */
    val focusedGameId: Long?
        get() = when (val target = focusedTile?.target) {
            is HomeTileTargetRef.Game -> target.gameId
            is HomeTileTargetRef.Collection -> target.focusGameId
            is HomeTileTargetRef.Feature ->
                target.pickedGameId.takeIf { target.kind == FeatureTileKind.RANDOM_GAME }
            else -> null
        }

    val focusedMediaItemId: String?
        get() = (focusedTile?.target as? HomeTileTargetRef.Media)?.itemId

    /**
     * What confirm will do to the cell under the cursor, as a word. Read off the target rather than
     * off whether a game is there, so an app tile no longer offers to add something to a cell that
     * is already full.
     *
     * A tile whose target this build cannot read answers null: confirm does nothing on one, and a
     * hint promising otherwise is worse than no hint.
     */
    @get:StringRes
    val confirmLabelRes: Int?
        get() = when (val target = focusedTile?.target) {
            is HomeTileTargetRef.Game -> R.string.ui_custom_grid_confirm_play
            is HomeTileTargetRef.Media -> R.string.ui_custom_grid_confirm_play
            is HomeTileTargetRef.LocalMedia -> R.string.ui_custom_grid_confirm_play
            is HomeTileTargetRef.App -> R.string.ui_custom_grid_confirm_open
            is HomeTileTargetRef.Collection -> when {
                target.focusGameId != null -> R.string.ui_custom_grid_confirm_play
                focusedTile?.let { libraryStackCardsOf(it.id) > 0 } == true -> R.string.ui_custom_grid_confirm_browse
                else -> R.string.ui_custom_grid_confirm_open
            }
            is HomeTileTargetRef.VirtualCollection -> R.string.ui_custom_grid_confirm_open
            is HomeTileTargetRef.Feature -> when {
                target.kind == FeatureTileKind.LIBRARY_LINK ->
                    if (focusedTile?.let { libraryStackCardsOf(it.id) > 0 } == true) {
                        R.string.ui_custom_grid_confirm_browse
                    } else {
                        R.string.ui_custom_grid_confirm_open
                    }
                target.kind != FeatureTileKind.RA_SUMMARY -> R.string.ui_custom_grid_confirm_play
                !focusedRaTileStatus.signedIn -> R.string.ui_custom_grid_confirm_sign_in
                focusedRaTileStatus.tracksGame -> R.string.ui_custom_grid_confirm_play
                focusedRaBrowseCount > 0 -> R.string.ui_custom_grid_confirm_browse
                else -> R.string.ui_custom_grid_confirm_library
            }
            is HomeTileTargetRef.Folder -> R.string.ui_custom_grid_confirm_open
            is HomeTileTargetRef.Image, is HomeTileTargetRef.Sticker -> null
            HomeTileTargetRef.Unresolvable -> null
            null -> if (isCellOccupied) null else R.string.ui_custom_grid_confirm_add
        }

    /**
     * Tiles the edited one is currently sitting on top of. They fade rather than refuse the move,
     * so the overlap is visible before it is committed and the arrangement stays possible.
     */
    val overlappedTileIds: Set<Long>
        get() {
            if (!isEditing) return emptySet()
            val editing = editingTile ?: return emptySet()
            val dropId = dropFolder?.id
            return tilesOnPage(page)
                .filter { it.id != editing.id && it.id != dropId && it.rect.overlaps(editing.rect) }
                .map { it.id }
                .toSet()
        }

    /**
     * The rows the hold menu lists after its screen rows. Empty while the menu lists hidden tiles.
     */
    val menuActions: List<CustomTileMenuAction>
        get() = if (menuListsHidden) emptyList() else listOf(CustomTileMenuAction.EDIT_HOME)

    val menuEntryCount: Int
        get() = if (menuListsHidden) hiddenTiles.size else menuScreens.size + menuActions.size

    @get:StringRes
    val menuScreenLabelRes: Int
        get() = if (focusedTile?.target is HomeTileTargetRef.App) {
            R.string.custom_tile_menu_action_open_on_screen
        } else {
            R.string.custom_tile_menu_action_play_on_screen
        }

    fun menuScreenAt(index: Int): AppMenuRow.OpenOnScreen? =
        if (menuListsHidden) null else menuScreens.getOrNull(index)

    fun menuActionAt(index: Int): CustomTileMenuAction? =
        if (menuListsHidden) null else menuActions.getOrNull(index - menuScreens.size)

    val pickerFocusCount: Int
        get() = pickerEntries.size

    /**
     * The full-screen picker input reaches, or null while none is open or something is drawn over
     * it: the file browser, the media questions, the folder name dialog or the add prompt.
     */
    val activePicker: GridPickerKind?
        get() = when {
            showFileBrowser || mediaSetup != null || folderNaming != null || pendingAdd != null -> null
            filterPicker != null -> GridPickerKind.FILTER
            pageChooser != null -> GridPickerKind.PAGE
            folderChooser != null -> GridPickerKind.FOLDER
            showPicker -> GridPickerKind.TILE
            else -> null
        }

    /**
     * The page look drawn behind the grid: [currentPageSettings], with the backdrop the page
     * chooser's cursor is on shown in its place while the chooser is open.
     */
    val shownPageSettings: GridPageSettings
        get() {
            val own = ownPageSettings
            val stored = currentPageSettings
            val chooser = pageChooser?.takeIf { it.kind == PageChooserKind.BACKDROP } ?: return stored
            val entry = chooser.entries.getOrNull(chooser.focusIndex)?.takeIf { !chooser.searchFocused }
                ?: return stored
            val previewed = when (val action = entry.action) {
                is PageChooserAction.UseArt -> own.copy(
                    backgroundKind = PageBackgroundKind.GAME_ART,
                    backgroundPath = action.path
                )
                PageChooserAction.UseGameBackground -> entry.previewPath?.let {
                    own.copy(backgroundKind = PageBackgroundKind.GAME_ART, backgroundPath = it)
                } ?: own
                PageChooserAction.UseCoverGlow -> own.copy(backgroundKind = PageBackgroundKind.COVER_GLOW)
                PageChooserAction.ClearBackdrop, PageChooserAction.UseDefaultBackdrop -> own.copy(
                    backgroundKind = PageBackgroundKind.NONE,
                    backgroundPath = null,
                    backgroundGameId = null
                )
                PageChooserAction.ClearDefaultBackdrop -> return own
                else -> own
            }
            return previewed.withDefaultBackdrop(defaultBackdrop)
        }

    /**
     * Whether the media setup is the thing input should be reaching. The download notice is drawn as
     * its own confirmation over the setup, so it answers separately: the two are never both the
     * target of a press.
     */
    val isMediaSetupOpen: Boolean
        get() = mediaSetup != null && mediaSetup.notice == null

    val mediaTileNotice: MediaTileNotice?
        get() = mediaSetup?.notice
}
