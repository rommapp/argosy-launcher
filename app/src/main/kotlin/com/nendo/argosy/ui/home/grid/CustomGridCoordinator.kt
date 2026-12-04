package com.nendo.argosy.ui.home.grid

import android.content.Context
import com.nendo.argosy.R
import com.nendo.argosy.data.repository.HomeTileRepository
import com.nendo.argosy.domain.model.CustomGridConfig
import com.nendo.argosy.domain.model.CustomGridLayout
import com.nendo.argosy.domain.model.CustomGridMove
import com.nendo.argosy.domain.model.CustomGridShape
import com.nendo.argosy.domain.model.GridCell
import com.nendo.argosy.domain.model.GridDirection2D
import com.nendo.argosy.domain.model.FeatureTileKind
import com.nendo.argosy.domain.model.HomeGridKind
import com.nendo.argosy.domain.model.HomeTile
import com.nendo.argosy.domain.model.LibraryLinkFilters
import com.nendo.argosy.domain.model.TileCoverScale
import com.nendo.argosy.domain.model.TileImageSource
import com.nendo.argosy.ui.components.DecorKind
import com.nendo.argosy.ui.components.FeatureFilterOptions
import com.nendo.argosy.domain.model.HomeTileTargetRef
import com.nendo.argosy.domain.model.TileRect
import com.nendo.argosy.domain.model.claimedRect
import com.nendo.argosy.domain.model.customGridStep
import com.nendo.argosy.domain.model.overflowPlacements
import com.nendo.argosy.domain.model.settleAfterEdit
import com.nendo.argosy.domain.model.tileLook
import com.nendo.argosy.domain.model.withCustomCover
import com.nendo.argosy.domain.model.withTileLook
import com.nendo.argosy.data.local.entity.HomeGridPageEntity
import com.nendo.argosy.data.local.entity.PageAudioKind
import com.nendo.argosy.data.local.entity.PageBackgroundKind
import com.nendo.argosy.ui.components.AppMenuRow
import com.nendo.argosy.ui.components.PAGE_LOOK_PERCENT_MAX
import com.nendo.argosy.ui.components.CustomGridState
import com.nendo.argosy.ui.components.CustomTileMenuAction
import com.nendo.argosy.ui.components.EditorArea
import com.nendo.argosy.ui.components.EditorCardId
import com.nendo.argosy.ui.components.EditorLevel
import com.nendo.argosy.ui.components.GridBackdrop
import com.nendo.argosy.ui.components.GridPageSettings
import com.nendo.argosy.ui.components.toBackdrop
import com.nendo.argosy.data.repository.HomeGridPageRepository
import com.nendo.argosy.ui.components.PicturePurpose
import com.nendo.argosy.ui.components.PageChooserAction
import com.nendo.argosy.ui.components.PageChooserEntry
import com.nendo.argosy.ui.components.PageChooserKind
import com.nendo.argosy.ui.components.PageChooserState
import com.nendo.argosy.ui.components.initialChooserFocus
import com.nendo.argosy.ui.components.RaTileStatus
import com.nendo.argosy.ui.components.TileEditMode
import com.nendo.argosy.ui.components.TilePickerAction
import com.nendo.argosy.ui.components.TilePickerCategory
import com.nendo.argosy.ui.components.TilePickerEntry
import com.nendo.argosy.ui.components.TilePickerPurpose
import com.nendo.argosy.ui.components.clampLibraryStackIndex
import com.nendo.argosy.ui.components.libraryStackCardCount
import com.nendo.argosy.ui.components.libraryStackJumpTarget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Every action the custom grid supports, held once for both home surfaces.
 *
 * The grid is the same feature on a phone and on a companion display, so the behaviour lives here
 * and the view models keep only the lens onto their own state. Two copies of this drifted the last
 * time it was written twice, and a divergence between them is silent: the surface not being tested
 * simply behaves differently.
 */
class CustomGridCoordinator(
    private val context: Context,
    private val scope: CoroutineScope,
    private val repository: HomeTileRepository?,
    private val pageRepository: com.nendo.argosy.data.repository.HomeGridPageRepository? = null,
    private val ownerUserId: suspend () -> Long?,
    private val pickerEntries: suspend (TilePickerCategory, String, String?) -> List<TilePickerEntry>,
    private val pageChooserEntries: (suspend (PageChooserState) -> List<PageChooserEntry>)? = null,
    private val onAdvanceFocusGame: (suspend (Long, Long) -> Long?)? = null,
    private val onPrepareQueue: (suspend (Long, Long) -> Unit)? = null,
    private val onFirstQueueGame: (suspend (Long) -> Long?)? = null,
    private val onPageAdded: ((Int) -> Unit)? = null,
    private val onPageRemoved: ((Int) -> Unit)? = null,
    private val mediaCatalog: MediaTileCatalog? = null,
    private val featureFilterOptions: (suspend () -> FeatureFilterOptions)? = null,
    private val raGamePickerEntries: (suspend (String) -> List<TilePickerEntry>)? = null,
    private val onOpenOnScreen: ((HomeTileTargetRef, AppMenuRow.OpenOnScreen) -> Unit)? = null,
    private val autoFolderGames: (suspend (LibraryLinkFilters) -> List<Long>)? = null,
    private val onGridConfig: ((CustomGridConfig) -> Unit)? = null,
    private val onNotice: ((Int) -> Unit)? = null,
    private val read: () -> CustomGridState,
    private val write: ((CustomGridState) -> CustomGridState) -> Unit
) {

    val state: CustomGridState get() = read()

    internal val folderController = FolderController(
        scope = scope,
        repository = repository,
        ownerUserId = ownerUserId,
        autoFolderGames = autoFolderGames,
        defaultFolderName = { context.getString(R.string.ui_folder_default_name) },
        onNotice = onNotice,
        read = read,
        write = write
    )

    internal val tileLook = TileLookController(
        scope = scope,
        repository = repository,
        read = read,
        write = write
    )

    val filters = TileFilterController(
        scope = scope,
        filterOptions = featureFilterOptions,
        read = read,
        write = write,
        retarget = { tileId, target -> applyTarget(tileId, target) }
    )

    val pickers = GridPickerController(grid = this, filters = filters, read = read, write = write)

    init {
        write {
            it.copy(
                supportsRaTileSetup = raGamePickerEntries != null,
                supportsFolderRules = featureFilterOptions != null
            )
        }
    }

    private val mediaSetupController = MediaTileSetupController(
        context = context,
        scope = scope,
        catalog = mediaCatalog,
        read = read,
        write = write,
        onPlace = { target, playlist ->
            val editing = recuratingTileId
            if (editing == null) {
                placeOnFocusedCell(target, playlist)
            } else {
                retargetTile(editing, target, playlist)
            }
            recuratingTileId = null
            closePicker()
        }
    )

    /**
     * Tile being re-curated, or null when the setup flow is placing a new one.
     */
    private var recuratingTileId: Long? = null

    private val sections = GridSectionController(
        scope = scope,
        pageRepository = pageRepository,
        ownerUserId = ownerUserId,
        read = read,
        write = write
    )

    private val sharedBackdrop = GridDefaultBackdropController(
        scope = scope,
        pageRepository = pageRepository,
        ownerUserId = ownerUserId,
        read = read,
        write = write
    )

    val editor = GridEditorController(
        grid = this,
        read = read,
        write = write,
        applySlider = ::applyEditorSlider,
        writeGridConfig = onGridConfig?.let { store ->
            { config: CustomGridConfig ->
                applyConfig(config)
                store(config)
            }
        },
        scope = scope
    )

    private fun applyEditorSlider(id: EditorCardId, value: Int?) {
        when (id) {
            EditorCardId.BLUR -> setPageBlur(value)
            EditorCardId.DIM -> setPageDim(value)
            else -> Unit
        }
    }

    fun setTiles(tiles: List<HomeTile>) = write { it.copy(tiles = tiles) }

    fun setTilePlayback(playback: Map<Long, String>) = write { it.copy(tilePlayback = playback) }

    /**
     * What the grid needs to know about each RetroAchievements tile's content, keyed by tile id,
     * refreshed whenever the surface re-reads that content.
     */
    fun setRaTiles(statuses: Map<Long, RaTileStatus>) = write { it.copy(raTiles = statuses) }

    /**
     * Hands the d-pad to the focused tile. Answers false when it has nothing to step through, so the
     * caller can fall back to whatever a press on that tile otherwise means. A tile playing a file
     * takes the d-pad for its transport; the account RetroAchievements tile takes it to browse its
     * unlocks. A tracked RetroAchievements tile does not engage on a press, because a press on it
     * plays the game; browsing that one is the secondary action. A library link tile with games takes it to
     * step through its stack, starting from the card it was last left on.
     */
    fun engageFocusedTile(): Boolean {
        val current = read()
        val tile = current.focusedTile ?: return false
        if (current.libraryStackCardsOf(tile.id) > 0) {
            engage(tile.id, index = current.libraryStackPosition(tile.id))
            return true
        }
        val browsesOnPress = current.isFocusedRaTile &&
            !current.focusedRaTileStatus.tracksGame &&
            current.focusedRaBrowseCount > 0
        if (tile.id !in current.tilePlayback && !browsesOnPress) return false
        engage(tile.id, index = 0)
        return true
    }

    /**
     * Hands the d-pad to the focused RetroAchievements tile whichever mode it is in.
     */
    fun browseFocusedRaTile(): Boolean {
        val current = read()
        val tile = current.focusedTile ?: return false
        if (!current.isFocusedRaTile || current.focusedRaBrowseCount == 0) return false
        engage(tile.id, index = 0)
        return true
    }

    /**
     * Touch's way in: a tapped badge engages the tile with that badge already selected.
     */
    fun engageRaTileAt(index: Int): Boolean {
        val current = read()
        if (current.isEditMode) return false
        val tile = current.focusedTile ?: return false
        val count = current.focusedRaBrowseCount
        if (!current.isFocusedRaTile || count == 0) return false
        engage(tile.id, index = index.coerceIn(0, count - 1))
        return true
    }

    private fun engage(tileId: Long, index: Int) = write {
        it.copy(
            engagedTileId = tileId,
            engagedPaused = false,
            engagedSeekTicks = 0,
            engagedIndex = index,
            showMenu = false
        )
    }

    fun disengageTile(): Boolean {
        if (read().engagedTileId == null) return false
        write {
            it.copy(
                engagedTileId = null,
                engagedPaused = false,
                engagedSeekTicks = 0,
                engagedIndex = 0
            )
        }
        return true
    }

    /**
     * Moves an engaged RetroAchievements tile's cursor along its browse list, wrapping at either
     * end. Answers false when the engaged tile is not that one, so a playing tile keeps its seek.
     */
    fun stepEngaged(delta: Int): Boolean {
        val current = read()
        if (!current.engagedRaTile) return false
        val count = current.raBrowseCountOf(current.engagedTileId)
        if (count == 0) return false
        write { it.copy(engagedIndex = (it.engagedIndex + delta).mod(count)) }
        return true
    }

    /**
     * Takes the game counts of every library link stack, keyed by tile id. Each remembered card
     * stays where it was, or moves onto the last card of a stack now shorter than that. An engaged
     * stack left with nothing in it lets go of the d-pad.
     */
    fun setLibraryStacks(gameCounts: Map<Long, Int>) = write { state ->
        val positions = state.libraryStackPositions.mapValues { (tileId, index) ->
            clampLibraryStackIndex(index, libraryStackCardCount(gameCounts[tileId] ?: 0))
        }
        val engaged = state.engagedTileId?.takeIf { it in state.libraryStackSizes }
        val resized = state.copy(libraryStackSizes = gameCounts, libraryStackPositions = positions)
        when {
            engaged == null -> resized
            resized.libraryStackCardsOf(engaged) == 0 -> resized.copy(engagedTileId = null, engagedIndex = 0)
            else -> resized.copy(engagedIndex = resized.libraryStackPosition(engaged))
        }
    }

    /**
     * Moves the engaged stack one card at a time, stopping at either end. Answers false when there
     * is no engaged stack or it is already against the end it was pushed toward.
     */
    fun stepLibraryStack(delta: Int): Boolean {
        val current = read()
        if (!current.engagedLibraryStack) return false
        return moveLibraryStackTo(current.engagedIndex + delta)
    }

    /**
     * Moves the engaged stack a jump of cards toward [delta]'s sign from the card now on top,
     * stopping at the first card and at the trailing card. Answers false when there is no engaged
     * stack or it is already against that end.
     */
    fun jumpLibraryStack(delta: Int): Boolean {
        val current = read()
        if (!current.engagedLibraryStack) return false
        val tileId = current.engagedTileId ?: return false
        return moveLibraryStackTo(
            libraryStackJumpTarget(current.engagedIndex, delta, current.libraryStackCardsOf(tileId))
        )
    }

    /**
     * Puts [index] on top of the engaged stack, clamped to its cards. Answers false when nothing
     * moved, which for a tap means the card was already on top.
     */
    fun moveLibraryStackTo(index: Int): Boolean {
        val current = read()
        val tileId = current.engagedTileId ?: return false
        val count = current.libraryStackCardsOf(tileId)
        if (count == 0) return false
        val target = clampLibraryStackIndex(index, count)
        if (target == current.engagedIndex) return false
        write {
            it.copy(
                engagedIndex = target,
                libraryStackPositions = it.libraryStackPositions + (tileId to target)
            )
        }
        return true
    }

    fun toggleEngagedPlayback() {
        if (read().engagedTileId == null) return
        write { it.copy(engagedPaused = !it.engagedPaused) }
    }

    fun seekEngagedTile(forward: Boolean) {
        if (read().engagedTileId == null) return
        write { it.copy(engagedSeekTicks = it.engagedSeekTicks + if (forward) 1 else -1) }
    }

    /**
     * Records where a file had reached, so the next tile to play it starts from there rather than
     * from the beginning.
     */
    fun rememberPlaybackPosition(filePath: String, positionMs: Long) = write {
        it.copy(playbackPositions = it.playbackPositions + (filePath to positionMs))
    }

    /**
     * Starting points from the library, for files this session has not played yet. A position
     * reached here outranks the stored one, so seeding never rewinds a tile that is mid-playback.
     */
    fun seedPlaybackPositions(positions: Map<String, Long>) = write { state ->
        val unseen = positions.filterKeys { it !in state.playbackPositions }
        if (unseen.isEmpty()) state else state.copy(playbackPositions = state.playbackPositions + unseen)
    }

    /**
     * Applies the parts of the layout config the grid itself has to obey. Kept on the state rather
     * than read from preferences at each decision point, so a placement and the page it lands on
     * cannot disagree about the rules mid-edit.
     */
    fun applyConfig(config: CustomGridConfig) = write {
        val scrollAxis = config.scrollAxis
        if (it.scrollAxis == scrollAxis) {
            it.copy(gridConfig = config, autoFit = config.autoFit, storedPages = config.pageCount)
        } else {
            it.copy(
                gridConfig = config,
                autoFit = config.autoFit,
                storedPages = config.pageCount,
                scrollAxis = scrollAxis,
                page = 0,
                cell = GridCell(0, 0),
                editMode = TileEditMode.NONE,
                editingTileId = null,
                editingRect = null,
                editingFillRow = null,
                editingPage = null,
                pendingPage = null,
                engagedTileId = null,
                heardSectionStart = null,
                showMenu = false,
                menuListsHidden = false,
                folderOverlay = null,
                folderChooser = null,
                editor = it.editor?.let { editor ->
                    editor.copy(
                        level = if (editor.level == EditorLevel.FOLDER) EditorLevel.TILE else editor.level,
                        solo = null,
                        thumbIndex = 0
                    )
                }
            )
        }
    }

    /**
     * Says whether media can be pinned at all. Signing out closes the Media tab and moves off it, so
     * the picker is never left listing a kind that has stopped existing underneath it.
     */
    fun setMediaAvailable(available: Boolean) {
        if (read().mediaAvailable == available) return
        write { state ->
            val category = state.pickerCategory
            state.copy(
                mediaAvailable = available,
                pickerCategory = if (
                    !available && category == TilePickerCategory.MEDIA
                ) {
                    TilePickerCategory.GAMES
                } else {
                    category
                }
            )
        }
        if (read().showPicker) refreshPicker()
    }

    /**
     * Says whether this surface can play a file already on the device. It is what keeps the Media tab
     * on offer for a reader with no media server: a video on their own storage is something they
     * have rather than a feature being advertised at them.
     */
    fun setLocalVideoSupported(supported: Boolean) {
        if (read().supportsLocalVideo == supported) return
        write { it.copy(supportsLocalVideo = supported) }
    }

    fun setShape(columns: Int, rows: Int) = write { it.copy(columns = columns, rows = rows) }

    fun setCell(cell: GridCell) = write {
        it.copy(cell = cell, editor = it.editor?.copy(area = EditorArea.GRID, solo = null))
    }

    fun focusedTile(): HomeTile? = read().focusedTile

    fun focusedGameId(): Long? = read().focusedGameId

    fun moveFocus(direction: GridDirection2D): Boolean {
        val current = read()
        val move = customGridStep(
            cell = current.cell,
            tiles = current.tilesOnPage(current.page),
            columns = current.canvasColumns,
            rows = current.canvasRows,
            direction = direction,
            isFocusable = current::isFocusable
        )
        return when (move) {
            is CustomGridMove.Focus -> {
                write { it.copy(cell = move.cell) }
                true
            }
            CustomGridMove.PreviousPage -> turnPage(-1)
            CustomGridMove.NextPage -> turnPage(1)
            CustomGridMove.None -> false
        }
    }

    /**
     * Turns to an adjacent page, entering from the edge the move came from on the cursor's line and
     * carrying a tile being arranged. Answers false on a scrolling grid, which has no pages.
     */
    fun turnPage(delta: Int): Boolean {
        val current = read()
        if (current.isScrolling) return false
        val editing = current.editingTile
        if (editing != null) return carryToPage(editing, delta)
        val target = current.page + delta
        if (target < 0 || target > current.pageCount) return false
        val entryColumn = if (delta > 0) 0 else (current.columns - 1).coerceAtLeast(0)
        write {
            it.copy(
                page = target,
                engagedTileId = null,
                cell = GridCell(
                    entryColumn,
                    it.cell.rowIndex.coerceIn(0, (it.rows - 1).coerceAtLeast(0))
                )
            )
        }
        return true
    }

    /**
     * Opens the hold menu. [screens] launch the focused tile on that screen through [onOpenOnScreen]
     * and are followed by the row that enters edit mode.
     */
    fun openMenu(screens: List<AppMenuRow.OpenOnScreen>) {
        if (screens.isEmpty()) return
        write {
            it.copy(showMenu = true, menuFocusIndex = 0, menuListsHidden = false, menuScreens = screens)
        }
    }

    /**
     * Opens the tile menu on the list of tiles this screen cannot draw on the current page.
     */
    fun openHiddenTiles() {
        if (read().hiddenTiles.isEmpty()) return
        write {
            it.copy(showMenu = true, menuFocusIndex = 0, menuListsHidden = true, menuScreens = emptyList())
        }
    }

    fun closeMenu() = write {
        it.copy(showMenu = false, menuListsHidden = false, menuScreens = emptyList())
    }

    fun moveMenuFocus(delta: Int) = write {
        val maxIndex = (it.menuEntryCount - 1).coerceAtLeast(0)
        it.copy(menuFocusIndex = (it.menuFocusIndex + delta).coerceIn(0, maxIndex))
    }

    fun confirmMenu() {
        val current = read()
        if (current.menuListsHidden) {
            val hidden = current.hiddenTiles.getOrNull(current.menuFocusIndex) ?: return
            closeMenu()
            placeHiddenTile(hidden)
            return
        }
        val screen = current.menuScreenAt(current.menuFocusIndex)
        val target = current.focusedTile?.target
        if (screen != null && target != null) {
            closeMenu()
            onOpenOnScreen?.invoke(target, screen)
            return
        }
        val action = current.menuActionAt(current.menuFocusIndex) ?: return
        closeMenu()
        when (action) {
            CustomTileMenuAction.EDIT_HOME -> editor.enter(EditorLevel.TILE)
        }
    }

    fun enterMoveMode() {
        val current = read()
        val focused = current.focusedTile ?: return
        val stored = current.tiles.firstOrNull { it.id == focused.id } ?: return
        write {
            it.copy(
                editMode = TileEditMode.MOVE,
                editingTileId = stored.id,
                editingRect = if (it.isScrolling) focused.rect else stored.rect,
                editingPage = it.page,
                engagedTileId = null,
                showMenu = false
            )
        }
    }

    fun toggleEditMode() = write {
        it.copy(
            editMode = when (it.editMode) {
                TileEditMode.MOVE -> TileEditMode.RESIZE
                TileEditMode.RESIZE -> TileEditMode.MOVE
                TileEditMode.NONE -> TileEditMode.NONE
            }
        )
    }

    fun moveFocusedTile(direction: GridDirection2D): Boolean {
        val current = read()
        val tile = current.focusedTile ?: return false
        val base = claimedRect(tile, current.layoutColumns)
        val moved = when (direction) {
            GridDirection2D.LEFT -> base.copy(columnIndex = base.columnIndex - 1)
            GridDirection2D.RIGHT -> base.copy(columnIndex = base.columnIndex + 1)
            GridDirection2D.UP -> base.copy(rowIndex = base.rowIndex - 1)
            GridDirection2D.DOWN -> base.copy(rowIndex = base.rowIndex + 1)
        }
        if (moved.withinBounds(current.layoutColumns, current.layoutRows)) {
            write {
                it.copy(
                    editingRect = moved,
                    cell = GridCell(moved.columnIndex, moved.rowIndex)
                )
            }
            return true
        }
        if (current.isScrolling) return false
        return when (direction) {
            GridDirection2D.LEFT -> carryToPage(tile, -1)
            GridDirection2D.RIGHT -> carryToPage(tile, 1)
            else -> false
        }
    }

    /**
     * Drops the tile being arranged on a cell chosen by touch. The anchor goes where the finger
     * went, clamped so the whole tile stays on the page: a touch has no direction to step in, so it
     * names a destination rather than a move.
     */
    fun moveEditingTileTo(target: GridCell): Boolean {
        val current = read()
        val tile = current.editingTile ?: return false
        val column = target.columnIndex.coerceIn(
            0,
            (current.layoutColumns - tile.rect.columnSpan).coerceAtLeast(0)
        )
        val row = target.rowIndex.coerceIn(
            0,
            (current.layoutRows - tile.rect.rowSpan).coerceAtLeast(0)
        )
        write {
            it.copy(
                editingRect = tile.rect.copy(columnIndex = column, rowIndex = row),
                cell = GridCell(column, row)
            )
        }
        return true
    }

    /**
     * Reshapes the tile being arranged so its far corner reaches the dragged cell. The anchor never
     * moves, which is what keeps resizing and moving distinguishable: one changes where a tile is,
     * the other only how much it covers.
     */
    fun resizeEditingTileTo(target: GridCell): Boolean {
        val current = read()
        val tile = current.editingTile ?: return false
        val floor = tile.minSpan
        val columnCeiling = current.columnSpanCeiling(tile.rect.columnIndex)
        val rowCeiling = (current.layoutRows - tile.rect.rowIndex).coerceAtLeast(1)
        val columnSpan = (target.columnIndex - tile.rect.columnIndex + 1)
            .coerceIn(floor.coerceAtMost(columnCeiling), columnCeiling)
        val rowSpan = (target.rowIndex - tile.rect.rowIndex + 1)
            .coerceIn(floor.coerceAtMost(rowCeiling), rowCeiling)
        write {
            it.copy(editingRect = tile.rect.copy(columnSpan = columnSpan, rowSpan = rowSpan))
        }
        return true
    }

    /**
     * Takes the tile being arranged onto the neighbouring page. Left and right already turn the page
     * when only the cursor moves, so a tile pushed past the same edge follows it rather than stopping
     * dead; without this a tile can only change page by being removed and added again.
     *
     * The trailing stub counts as a destination: a tile carried there is what makes the page exist,
     * which is the same way a page is created by placing on it.
     */
    private fun carryToPage(tile: HomeTile, delta: Int): Boolean {
        val current = read()
        val target = current.page + delta
        if (target < 0 || target > current.storedPageCount) return false
        val column = if (delta > 0) {
            0
        } else {
            (current.columns - tile.rect.columnSpan).coerceAtLeast(0)
        }
        val landed = tile.rect.copy(columnIndex = column)
        write {
            it.copy(
                page = target,
                editingPage = target,
                editingRect = landed,
                cell = GridCell(landed.columnIndex, landed.rowIndex)
            )
        }
        return true
    }

    /**
     * Resize driven by the d-pad: a press away from the anchor grows that edge, a press back toward
     * it shrinks. Since growth already runs down and right, right and down extend while left and up
     * pull in.
     */
    fun resizeFocusedTile(direction: GridDirection2D): Boolean = when (direction) {
        GridDirection2D.RIGHT -> resizeFocusedTile(horizontal = true, grow = true)
        GridDirection2D.LEFT -> resizeFocusedTile(horizontal = true, grow = false)
        GridDirection2D.DOWN -> resizeFocusedTile(horizontal = false, grow = true)
        GridDirection2D.UP -> resizeFocusedTile(horizontal = false, grow = false)
    }

    fun resizeFocusedTile(horizontal: Boolean, grow: Boolean): Boolean {
        val current = read()
        val tile = current.focusedTile ?: return false
        val step = if (grow) 1 else -1
        val resized = if (horizontal) {
            tile.rect.copy(columnSpan = tile.rect.columnSpan + step)
        } else {
            tile.rect.copy(rowSpan = tile.rect.rowSpan + step)
        }
        val floor = tile.minSpan
        if (resized.columnSpan < floor || resized.rowSpan < floor) return false
        if (!resized.withinBounds(current.layoutColumns, current.layoutRows)) return false
        if (horizontal && grow && resized.columnSpan > current.columnSpanCeiling(resized.columnIndex)) return false
        write { it.copy(editingRect = resized) }
        return true
    }

    /**
     * Commits the arrangement. Overlap is allowed while a tile is held; on drop the held tile keeps
     * the spot it was dropped on and the tiles it covers settle around it. A covered tile with no room
     * left on the page moves to the next page with a free spot for it ([overflowPlacements]). A
     * scrolling grid has no pages and leaves such a tile where it is.
     */
    fun commitEdit() {
        when (folderController.dropHeldTile()) {
            FolderDrop.FILED -> {
                clearEdit()
                return
            }
            FolderDrop.REFUSED -> {
                cancelEdit()
                return
            }
            FolderDrop.NONE -> Unit
        }
        val current = read()
        val draft = current.editingRect
        val stored = current.editingTileId?.let { id -> current.tiles.firstOrNull { it.id == id } }
        if (draft == null || stored == null || repository == null) {
            clearEdit()
            return
        }
        val page = current.editingPage ?: stored.pageIndex
        val fillRow = current.editingFillRow ?: stored.fillRow
        if (draft == stored.rect && page == stored.pageIndex && fillRow == stored.fillRow) {
            clearEdit()
            return
        }
        if (!storeArrangement(current, stored, draft, page, fillRow)) {
            cancelEdit()
            return
        }
        clearEdit()
    }

    private fun storeArrangement(
        current: CustomGridState,
        stored: HomeTile,
        rect: TileRect,
        page: Int,
        fillRow: Boolean = stored.fillRow
    ): Boolean {
        val tiles = repository ?: return false
        val others = current.tiles.filter {
            it.pageIndex == page && it.kind == current.kind && it.id != stored.id
        }
        val columns = current.layoutColumns
        val editing = stored.copy(rect = rect, pageIndex = page, fillRow = fillRow)
        if (!current.autoFit && others.any { claimedRect(it, columns).overlaps(claimedRect(editing, columns)) }) {
            return false
        }
        val settled = settleAfterEdit(
            editing = editing,
            others = others,
            columns = columns,
            rows = current.layoutRows
        )
        val landed = settled.placed.firstOrNull { it.id == stored.id }?.rect ?: rect
        val overflow = if (current.isScrolling) {
            emptyList()
        } else {
            overflowPlacements(
                dropped = settled.displaced,
                tilesByPage = current.tiles
                    .filter { it.kind == current.kind && it.id != stored.id && it.pageIndex != page }
                    .groupBy { it.pageIndex } + (page to settled.placed),
                startPage = page,
                columns = columns,
                rows = current.layoutRows
            )
        }
        scope.launch {
            if (fillRow != stored.fillRow) tiles.setFillRow(stored.id, fillRow)
            tiles.move(stored, landed, page)
            settled.placed.filter { it.id != stored.id }.forEach { moved ->
                val was = others.firstOrNull { it.id == moved.id }
                if (was != null && was.rect != moved.rect) tiles.move(was, moved.rect)
            }
            overflow.forEach { pushed ->
                others.firstOrNull { it.id == pushed.id }?.let { tiles.move(it, pushed.rect, pushed.pageIndex) }
            }
        }
        return true
    }

    /**
     * Brings a tile this screen cannot draw onto the cursor, keeping as much of its span as fits
     * from there. The anchor steps back only when the tile's minimum span would leave the page.
     */
    fun placeHiddenTile(tile: HomeTile) {
        val current = read()
        val stored = current.tiles.firstOrNull { it.id == tile.id } ?: return
        if (current.columns <= 0 || current.rows <= 0 || current.isOnAddPage) return
        val cell = current.cell
        val columns = current.layoutColumns
        val rows = current.layoutRows
        val columnSpan = stored.rect.columnSpan
            .coerceAtMost(columns - cell.columnIndex)
            .coerceAtLeast(stored.minSpan)
            .coerceAtMost(columns)
        val rowSpan = stored.rect.rowSpan
            .coerceAtMost(rows - cell.rowIndex)
            .coerceAtLeast(stored.minSpan)
            .coerceAtMost(rows)
        val rect = TileRect(
            columnIndex = cell.columnIndex.coerceAtMost(columns - columnSpan).coerceAtLeast(0),
            rowIndex = cell.rowIndex.coerceAtMost(rows - rowSpan).coerceAtLeast(0),
            columnSpan = columnSpan,
            rowSpan = rowSpan
        )
        if (!storeArrangement(current, stored, rect, current.page)) return
        write { it.copy(cell = GridCell(rect.columnIndex, rect.rowIndex)) }
    }

    /**
     * Abandons the arrangement. The draft never reached the database, so dropping it is the whole
     * undo and the stored page was never disturbed.
     */
    fun cancelEdit() {
        val current = read()
        val stored = current.editingTileId?.let { id -> current.tiles.firstOrNull { it.id == id } }
        if (stored != null) {
            write {
                it.copy(
                    page = stored.pageIndex,
                    cell = GridCell(stored.rect.columnIndex, stored.rect.rowIndex)
                )
            }
        }
        clearEdit()
    }

    private fun clearEdit() = write {
        it.copy(
            editMode = TileEditMode.NONE,
            editingTileId = null,
            editingRect = null,
            editingFillRow = null,
            editingPage = null
        )
    }

    /**
     * Removes the focused tile. A hand-filled folder returns its members to the grid first.
     */
    fun removeFocusedTile() {
        val tile = read().focusedTile ?: return
        val tiles = repository ?: return
        val folder = tile.target as? HomeTileTargetRef.Folder
        if (folder != null && folder.rule == null) {
            folderController.deleteFolder(tile)
            return
        }
        scope.launch { tiles.remove(tile.id) }
    }

    internal fun stepOffDecor() {
        val current = read()
        if (!current.isCellOccupied || current.focusedTile != null) return
        if (!moveFocus(GridDirection2D.RIGHT)) moveFocus(GridDirection2D.LEFT)
    }

    internal fun openFolderChooser() = folderController.openChooser()

    internal fun beginFolderRename() = folderController.beginRename()

    fun openFolder(tile: HomeTile) = folderController.open(tile)

    fun closeFolder(): Boolean = folderController.close()

    fun moveFolderFocus(direction: GridDirection2D): Boolean = folderController.moveFocus(direction)

    fun focusFolderMember(index: Int) = folderController.focusMember(index)

    fun removeFocusedFolderMember(): Boolean = folderController.removeFocusedMember()

    fun closeFolderChooser() = folderController.closeChooser()

    fun moveFolderChooserFocus(delta: Int) = folderController.moveChooserFocus(delta)

    fun confirmFolderChooser(index: Int? = null) = folderController.confirmChooser(index)

    fun submitFolderName(name: String) = folderController.submitName(name)

    fun cancelFolderNaming() = folderController.cancelNaming()

    internal fun setTileCoverScale(tileId: Long, scale: TileCoverScale) {
        val tiles = repository ?: return
        scope.launch { tiles.setCoverScale(tileId, scale) }
    }

    /**
     * Adds a page and moves onto it. Nothing is stored yet - a page exists because tiles reference
     * it - so the new page is held here until something is placed on it, and the stub moves along
     * to sit after it. Confirming here used to open the picker, which answered a different question
     * than the one the stub asks.
     */
    fun confirmAddPage() {
        val current = read()
        if (!current.isOnAddPage) return
        write { it.copy(pendingPage = current.page, cell = GridCell(0, 0)) }
        onPageAdded?.invoke(current.page + 1)
    }

    /**
     * Removes the page under the cursor and closes the gap behind it. The tiles go with the page;
     * nothing they pointed at is touched, so the games themselves stay on the device.
     *
     * The cursor lands on the page that took the deleted one's place, or on the new last page when
     * the deleted one was last - never past the end, where it would be sitting on the trailing stub
     * with nothing to go back to. A page that was only ever pending has nothing stored to delete, so
     * it is simply forgotten.
     */
    fun deleteCurrentPage() {
        val current = read()
        if (!current.canDeletePage) return
        val target = current.page
        val remaining = (current.realPageCount - 1).coerceAtLeast(1)
        val landing = target.coerceAtMost(remaining - 1).coerceAtLeast(0)
        val wasPending = current.pendingPage == target
        val pending = when {
            wasPending -> null
            current.pendingPage != null && current.pendingPage > target -> current.pendingPage - 1
            else -> current.pendingPage
        }
        write {
            it.copy(
                page = landing,
                cell = GridCell(0, 0),
                pendingPage = pending,
                storedPages = it.storedPages.coerceAtMost(remaining),
                showMenu = false,
                menuFocusIndex = 0,
                showPicker = false,
                pickerQuery = "",
                pickerSearchFocused = false,
                pickerKeyboardOpen = false,
                pickerFocusIndex = 0
            )
        }
        if (!wasPending) {
            scope.launch {
                val owner = ownerUserId()
                repository?.removePage(owner, target)
                pageRepository?.removePage(owner, target)
            }
        }
        onPageRemoved?.invoke(remaining)
    }

    /**
     * Opens the add-tile picker on the empty cell under the cursor, entering edit mode first when
     * the grid is not already in it.
     */
    fun openPicker() {
        if (read().isCellOccupied) return
        if (read().editor == null) editor.enter(EditorLevel.TILE)
        write {
            it.copy(
                showPicker = true,
                pickerQuery = "",
                pickerFocusIndex = 0,
                pickerSearchFocused = false,
                pickerKeyboardOpen = false,
                pickerTabsFocused = false,
                pickerTileId = null,
                pickerPurpose = TilePickerPurpose.PLACE,
                pickerCategory = TilePickerCategory.GAMES
            )
        }
        refreshPicker()
    }

    fun closePicker() = write {
        it.copy(
            showPicker = false,
            pickerQuery = "",
            pickerSearchFocused = false,
            pickerKeyboardOpen = false,
            pickerTabsFocused = false,
            pickerTileId = null,
            pickerPurpose = TilePickerPurpose.PLACE,
            mediaSetup = null,
            showFileBrowser = false
        )
    }

    /**
     * Leaves the game list of a new RetroAchievements tile for the Features tab it was opened from;
     * every other list closes.
     */
    fun backFromPicker() {
        val current = read()
        if (current.pickerPurpose != TilePickerPurpose.TRACK_RA_GAME || current.pickerTileId != null) {
            closePicker()
            return
        }
        write {
            it.copy(
                pickerPurpose = TilePickerPurpose.PLACE,
                pickerCategory = TilePickerCategory.FEATURES,
                pickerQuery = "",
                pickerSearchFocused = false,
                pickerKeyboardOpen = false,
                pickerTabsFocused = false,
                pickerFocusIndex = 0,
                pickerEntries = emptyList()
            )
        }
        refreshPicker()
    }

    private fun openRaGamePicker(tileId: Long?) {
        if (raGamePickerEntries == null) return
        write {
            it.copy(
                showPicker = true,
                pickerPurpose = TilePickerPurpose.TRACK_RA_GAME,
                pickerTileId = tileId,
                pickerCategory = TilePickerCategory.GAMES,
                pickerQuery = "",
                pickerSearchFocused = false,
                pickerKeyboardOpen = false,
                pickerTabsFocused = false,
                pickerFocusIndex = 0,
                pickerEntries = emptyList()
            )
        }
        refreshPicker()
    }

    internal fun chooseRaGame() {
        val tile = read().focusedTile ?: return
        if ((tile.target as? HomeTileTargetRef.Feature)?.kind != FeatureTileKind.RA_SUMMARY) return
        openRaGamePicker(tile.id)
    }

    internal fun showRaAccount() {
        val tile = read().focusedTile ?: return
        val feature = tile.target as? HomeTileTargetRef.Feature ?: return
        if (feature.kind != FeatureTileKind.RA_SUMMARY || feature.pickedGameId == null) return
        applyTarget(tile.id, feature.copy(pickedGameId = null))
    }

    private fun trackRaGame(gameId: Long) {
        val current = read()
        val tileId = current.pickerTileId
        val existing = tileId?.let { id -> current.tiles.firstOrNull { it.id == id }?.target as? HomeTileTargetRef.Feature }
        closePicker()
        if (tileId != null && existing != null) {
            applyTarget(tileId, existing.copy(pickedGameId = gameId))
            return
        }
        placeOnFocusedCell(HomeTileTargetRef.Feature(FeatureTileKind.RA_SUMMARY, pickedGameId = gameId))
    }

    internal fun applyTarget(tileId: Long, target: HomeTileTargetRef) {
        val tile = read().tiles.firstOrNull { it.id == tileId } ?: return
        write { state ->
            state.copy(tiles = state.tiles.map { if (it.id == tileId) it.copy(target = target) else it })
        }
        retargetTile(tileId, target, tile.playlist)
    }

    fun openPickerSearch() = write { it.copy(pickerSearchFocused = true, pickerKeyboardOpen = true) }

    fun closePickerKeyboard() = write { it.copy(pickerKeyboardOpen = false) }

    fun movePickerFocus(delta: Int) = write {
        when {
            it.pickerSearchFocused ->
                if (delta > 0 && it.pickerFocusCount > 0) {
                    it.copy(pickerSearchFocused = false, pickerFocusIndex = 0)
                } else {
                    it
                }
            delta < 0 && it.pickerFocusIndex == 0 -> it.copy(pickerSearchFocused = true)
            else -> {
                val maxIndex = (it.pickerFocusCount - 1).coerceAtLeast(0)
                it.copy(pickerFocusIndex = (it.pickerFocusIndex + delta).coerceIn(0, maxIndex))
            }
        }
    }

    /**
     * Jumps the picker to the next or previous initial letter, so a long library is crossed in
     * presses rather than in rows.
     */
    fun jumpPickerLetter(forward: Boolean) = write { state ->
        val entries = state.pickerEntries
        if (entries.isEmpty()) return@write state
        val from = state.pickerFocusIndex.coerceIn(0, entries.lastIndex)
        val current = entries[from].title.firstOrNull()?.uppercaseChar()
        val target = if (forward) {
            entries.withIndex().firstOrNull { (index, entry) ->
                index > from && entry.title.firstOrNull()?.uppercaseChar() != current
            }?.index
        } else {
            val start = entries.withIndex().lastOrNull { (index, entry) ->
                index < from && entry.title.firstOrNull()?.uppercaseChar() != current
            }?.index
            start?.let { end ->
                val letter = entries[end].title.firstOrNull()?.uppercaseChar()
                entries.withIndex().first { (index, entry) ->
                    index <= end && entry.title.firstOrNull()?.uppercaseChar() == letter
                }.index
            }
        }
        state.copy(pickerFocusIndex = target ?: if (forward) entries.lastIndex else 0)
    }

    fun setPickerQuery(query: String) {
        write { it.copy(pickerQuery = query, pickerFocusIndex = 0) }
        refreshPicker()
    }

    /**
     * Focus is clamped as the entries land, because a list that arrives shorter than the one it
     * replaces would otherwise leave the cursor past its end - and past the end is where the
     * destructive footer sits.
     */
    private fun refreshPicker() {
        scope.launch {
            val current = read()
            val query = current.pickerQuery.trim().lowercase()
            val entries = if (current.pickerPurpose == TilePickerPurpose.TRACK_RA_GAME) {
                raGamePickerEntries?.invoke(query).orEmpty()
            } else {
                withOrganizeRows(
                    current,
                    withLocalVideoRow(
                        current,
                        pickerEntries(current.pickerCategory, query, current.pickerLibraryId)
                    )
                )
            }
            write { state ->
                val updated = state.copy(pickerEntries = entries)
                updated.copy(
                    pickerFocusIndex = updated.pickerFocusIndex
                        .coerceIn(0, (updated.pickerFocusCount - 1).coerceAtLeast(0))
                )
            }
        }
    }

    /**
     * Moves between what the picker lists. The focus index resets because the lists have nothing to
     * do with each other, so keeping a position from one in another lands somewhere arbitrary.
     */
    fun setPickerCategory(category: TilePickerCategory) {
        val current = read()
        if (current.pickerCategory == category) return
        if (category !in current.pickerCategories) return
        write { it.copy(pickerCategory = category, pickerFocusIndex = 0, pickerLibraryId = null) }
        refreshPicker()
    }

    /**
     * Steps out of a media library back to the library list. Answers whether there was a library
     * to step out of, so back closes the picker only from its top level.
     */
    fun backOutOfPickerLibrary(): Boolean {
        if (read().pickerLibraryId == null) return false
        write { it.copy(pickerLibraryId = null, pickerFocusIndex = 0) }
        refreshPicker()
        return true
    }

    /**
     * Steps between the kinds actually on offer, not between every kind that exists. Cycling through
     * the enum would stop on a Media tab that is not drawn when nobody is signed in.
     */
    fun cyclePickerCategory(delta: Int) {
        val current = read()
        val entries = current.pickerCategories
        if (entries.isEmpty()) return
        val position = entries.indexOf(current.pickerCategory).coerceAtLeast(0)
        val next = entries[(position + delta).mod(entries.size)]
        write { it.copy(pickerCategory = next, pickerFocusIndex = 0, pickerLibraryId = null) }
        refreshPicker()
    }

    /**
     * The video and animation files a tile can be pointed at, offered at the head of the Media tab.
     *
     * It leads the list rather than trailing it because it is the one row that always works: the
     * titles under it depend on a media server having been reached, while a file on this device is
     * there whether anything has been synced or not.
     */
    private fun withLocalVideoRow(
        current: CustomGridState,
        entries: List<TilePickerEntry>
    ): List<TilePickerEntry> {
        if (current.pickerCategory != TilePickerCategory.MEDIA) return entries
        if (!current.supportsLocalVideo) return entries
        if (current.pickerLibraryId != null) return entries
        return listOf(
            TilePickerEntry(
                target = HomeTileTargetRef.Unresolvable,
                title = context.getString(R.string.home_grid_local_video_row_title),
                subtitle = context.getString(R.string.home_grid_local_video_row_subtitle),
                action = TilePickerAction.BROWSE_LOCAL_FILE,
                isLocal = true
            )
        ) + entries
    }

    private fun withOrganizeRows(
        current: CustomGridState,
        entries: List<TilePickerEntry>
    ): List<TilePickerEntry> {
        if (current.pickerCategory != TilePickerCategory.FEATURES) return entries
        val newFolderRow = TilePickerEntry(
            target = HomeTileTargetRef.Folder(name = ""),
            title = context.getString(R.string.home_grid_picker_folder_title),
            subtitle = context.getString(R.string.home_grid_picker_folder_subtitle)
        )
        val trackRow = TilePickerEntry(
            target = HomeTileTargetRef.Feature(FeatureTileKind.RA_SUMMARY),
            title = context.getString(R.string.home_grid_picker_ra_track_title),
            subtitle = context.getString(R.string.home_grid_picker_ra_track_subtitle),
            action = TilePickerAction.TRACK_RA_GAME
        ).takeIf { raGamePickerEntries != null }
        val raIndex = entries.indexOfFirst { (it.target as? HomeTileTargetRef.Feature)?.kind == FeatureTileKind.RA_SUMMARY }
        val features = if (trackRow == null || raIndex < 0) {
            entries
        } else {
            entries.take(raIndex + 1) + trackRow + entries.drop(raIndex + 1)
        }
        return listOf(newFolderRow) + features + listOfNotNull(
            TilePickerEntry(
                target = HomeTileTargetRef.Folder(name = "", rule = LibraryLinkFilters()),
                title = context.getString(R.string.home_grid_picker_auto_folder_title),
                subtitle = context.getString(R.string.home_grid_picker_auto_folder_subtitle)
            ).takeIf { featureFilterOptions != null },
            TilePickerEntry(
                target = HomeTileTargetRef.Image(TileImageSource.File("")),
                title = context.getString(R.string.home_grid_picker_image_title),
                subtitle = context.getString(R.string.home_grid_picker_image_subtitle)
            ).takeIf { pageChooserEntries != null },
            TilePickerEntry(
                target = HomeTileTargetRef.Sticker(TileImageSource.File("")),
                title = context.getString(R.string.home_grid_picker_sticker_title),
                subtitle = context.getString(R.string.home_grid_picker_sticker_subtitle)
            ).takeIf { pageChooserEntries != null }
        )
    }

    fun confirmPickerSelection() {
        val current = read()
        if (current.pickerSearchFocused) {
            openPickerSearch()
            return
        }
        val entry = current.pickerEntries.getOrNull(current.pickerFocusIndex) ?: return
        selectPickerEntry(entry)
    }

    /**
     * Acts on a chosen row, by tap or by confirm. Most rows place their tile on the cursor's cell
     * with its defaults, a folder empty under the default name; a media file or series and a
     * picture ask for one more thing first, and a followed RetroAchievements tile lists its games.
     */
    fun selectPickerEntry(entry: TilePickerEntry) {
        if (read().pickerPurpose == TilePickerPurpose.TRACK_RA_GAME) {
            entry.gameId?.let(::trackRaGame)
            return
        }
        if (entry.action == TilePickerAction.TRACK_RA_GAME) {
            openRaGamePicker(tileId = null)
            return
        }
        if (entry.action == TilePickerAction.BROWSE_LOCAL_FILE) {
            openFileBrowser()
            return
        }
        if (entry.action == TilePickerAction.OPEN_MEDIA_LIBRARY) {
            write { it.copy(pickerLibraryId = entry.libraryId, pickerFocusIndex = 0) }
            refreshPicker()
            return
        }
        when (val target = entry.target) {
            is HomeTileTargetRef.Folder -> {
                closePicker()
                placeOnFocusedCell(folderController.newFolder(target.rule))
                return
            }
            is HomeTileTargetRef.Image -> {
                beginDecor(DecorKind.IMAGE)
                return
            }
            is HomeTileTargetRef.Sticker -> {
                beginDecor(DecorKind.STICKER)
                return
            }
            else -> Unit
        }
        if (entry.target is HomeTileTargetRef.Media) {
            if (entry.isSeries) {
                mediaSetupController.begin(entry)
            } else {
                mediaSetupController.offerSingle(entry)
            }
            return
        }
        closePicker()
        placeOnFocusedCell(entry.target)
    }

    /**
     * Opens the chooser for one of a page's decorations. The rows are fetched rather than held,
     * because both the soundtrack library and the games with artwork change while the app runs.
     */
    fun openPageChooser(kind: PageChooserKind) {
        val current = read()
        write {
            it.copy(
                showMenu = false,
                pageChooser = PageChooserState(
                    kind = kind,
                    page = current.page,
                    sectionStart = current.currentSectionStart,
                    isLoading = true
                )
            )
        }
        loadChooserEntries()
    }

    private fun beginDecor(kind: DecorKind) {
        closePicker()
        choosePicture(PicturePurpose.Decor(kind))
    }

    internal fun choosePicture(purpose: PicturePurpose) {
        write { it.copy(pendingPicture = purpose) }
        openPageChooser(PageChooserKind.DECOR)
    }

    private fun usePicture(source: TileImageSource) {
        val purpose = read().pendingPicture ?: return
        write { it.copy(pendingPicture = null) }
        when (purpose) {
            is PicturePurpose.Decor -> placeOnFocusedCell(
                when (purpose.kind) {
                    DecorKind.IMAGE -> HomeTileTargetRef.Image(source)
                    DecorKind.STICKER -> HomeTileTargetRef.Sticker(source)
                }
            )
            is PicturePurpose.FolderCover -> tileLook.setFolderCover(purpose.folderId, source)
            is PicturePurpose.FolderBackdrop -> tileLook.setFolderBackdrop(purpose.folderId, source)
            is PicturePurpose.TileCover -> setTileCover(purpose.tileId, source)
            is PicturePurpose.DecorPicture -> tileLook.setDecorSource(purpose.tileId, source)
        }
    }

    internal fun setFocusedCollectionShowsName(shows: Boolean) {
        val tile = read().focusedTile ?: return
        val collection = tile.target as? HomeTileTargetRef.Collection ?: return
        val retargeted = collection.copy(showName = shows)
        write { state ->
            state.copy(tiles = state.tiles.map { if (it.id == tile.id) it.copy(target = retargeted) else it })
        }
        retargetTile(tile.id, retargeted, tile.playlist)
    }

    internal fun setTileLook(
        tileId: Long,
        look: com.nendo.argosy.domain.model.TileLook,
        coverScale: TileCoverScale?
    ) {
        val tile = read().tiles.firstOrNull { it.id == tileId } ?: return
        val current = tile.target.tileLook ?: return
        val retargeted = tile.target.withTileLook(look) ?: return
        val lookChanged = current != look
        val scale = coverScale?.takeIf { it != tile.coverScale }
        if (!lookChanged && scale == null) return
        write { state ->
            state.copy(
                tiles = state.tiles.map {
                    if (it.id == tileId) it.copy(target = retargeted, coverScale = scale ?: it.coverScale) else it
                }
            )
        }
        val tiles = repository ?: return
        scope.launch {
            if (lookChanged) tiles.retarget(tileId, retargeted, tile.playlist)
            if (scale != null) tiles.setCoverScale(tileId, scale)
        }
    }

    internal fun setTileCover(tileId: Long, source: TileImageSource?) {
        val tile = read().tiles.firstOrNull { it.id == tileId } ?: return
        val retargeted = tile.target.withCustomCover(source) ?: return
        write { state ->
            state.copy(tiles = state.tiles.map { if (it.id == tileId) it.copy(target = retargeted) else it })
        }
        retargetTile(tileId, retargeted, tile.playlist)
    }

    fun closePageChooser() = write { it.copy(pageChooser = null, pendingPicture = null) }

    /**
     * Steps the cursor over headers, which label a group rather than being something to choose.
     */
    fun movePageChooserFocus(delta: Int) = write { state ->
        val chooser = state.pageChooser ?: return@write state
        if (delta == 0) return@write state
        val firstEntry = chooser.entries.indexOfFirst { !it.isHeader }
        if (chooser.searchFocused) {
            if (delta < 0 || firstEntry < 0) return@write state
            return@write state.copy(pageChooser = chooser.copy(searchFocused = false, focusIndex = firstEntry))
        }
        if (chooser.offersSearch && delta < 0 && (firstEntry < 0 || chooser.focusIndex <= firstEntry)) {
            return@write state.copy(pageChooser = chooser.copy(searchFocused = true))
        }
        if (chooser.entries.isEmpty()) return@write state
        val step = if (delta > 0) 1 else -1
        var index = chooser.focusIndex
        repeat(kotlin.math.abs(delta)) {
            var next = index + step
            while (next in chooser.entries.indices && chooser.entries[next].isHeader) {
                next += step
            }
            if (next in chooser.entries.indices) index = next
        }
        state.copy(pageChooser = chooser.copy(focusIndex = index))
    }

    fun focusPageChooserEntry(index: Int) = write { state ->
        val chooser = state.pageChooser ?: return@write state
        if (index !in chooser.entries.indices || chooser.entries[index].isHeader) return@write state
        state.copy(pageChooser = chooser.copy(focusIndex = index, searchFocused = false))
    }

    fun openPageChooserKeyboard() = write { state ->
        val chooser = state.pageChooser?.takeIf { it.offersSearch } ?: return@write state
        state.copy(pageChooser = chooser.copy(searchFocused = true, searchKeyboardOpen = true))
    }

    fun closePageChooserKeyboard() = write { state ->
        val chooser = state.pageChooser ?: return@write state
        state.copy(pageChooser = chooser.copy(searchKeyboardOpen = false))
    }

    fun setPageChooserQuery(query: String) {
        write { state ->
            val chooser = state.pageChooser ?: return@write state
            state.copy(pageChooser = chooser.copy(query = query, focusIndex = 0, isLoading = true))
        }
        loadChooserEntries()
    }

    fun togglePageChooserSearch() = write { state ->
        val chooser = state.pageChooser ?: return@write state
        state.copy(pageChooser = chooser.copy(isSearching = !chooser.isSearching))
    }

    /**
     * Steps back out of a game's artwork to the list of games, and only leaves the chooser when
     * there is nowhere left to step back to.
     */
    fun backOutOfPageChooser(): Boolean {
        val chooser = read().pageChooser ?: return false
        if (chooser.gameId == null) {
            closePageChooser()
            return true
        }
        write {
            it.copy(
                pageChooser = chooser.copy(
                    gameId = null,
                    gameTitle = null,
                    focusIndex = 0,
                    isLoading = true,
                    searchFocused = false,
                    searchKeyboardOpen = false
                )
            )
        }
        loadChooserEntries()
        return true
    }

    private fun loadChooserEntries() {
        val source = pageChooserEntries ?: return
        scope.launch {
            val chooser = read().pageChooser ?: return@launch
            val entries = source(chooser)
            write { state ->
                val current = state.pageChooser ?: return@write state
                state.copy(
                    pageChooser = current.copy(
                        entries = entries,
                        isLoading = false,
                        focusIndex = state.initialChooserFocus(current, entries)
                    )
                )
            }
        }
    }

    fun confirmPageChooser() {
        val chooser = read().pageChooser ?: return
        if (chooser.searchFocused) {
            openPageChooserKeyboard()
            return
        }
        val entry = chooser.entries.getOrNull(chooser.focusIndex) ?: return
        when (val action = entry.action ?: return) {
            PageChooserAction.OpenFileBrowser -> if (chooser.kind == PageChooserKind.DECOR) {
                write { it.copy(showFileBrowser = true, pageChooser = null) }
            } else {
                write {
                    it.copy(
                        showFileBrowser = true,
                        pendingBackgroundPage = chooser.page,
                        pendingBackgroundSection = chooser.sectionStart
                    )
                }
            }

            is PageChooserAction.UseDecorArt -> {
                val gameId = chooser.gameId ?: return
                usePicture(TileImageSource.GameArt(gameId, action.slot))
                closePageChooser()
            }

            PageChooserAction.BrowseGameArt -> {
                write {
                    it.copy(
                        pageChooser = chooser.copy(
                            gameId = null,
                            gameTitle = "",
                            focusIndex = 0,
                            isLoading = true
                        )
                    )
                }
                loadChooserEntries()
            }

            is PageChooserAction.OpenGameArt -> {
                write {
                    it.copy(
                        pageChooser = chooser.copy(
                            gameId = action.gameId,
                            gameTitle = action.title,
                            focusIndex = 0,
                            isLoading = true,
                            searchFocused = false,
                            searchKeyboardOpen = false
                        )
                    )
                }
                loadChooserEntries()
            }

            is PageChooserAction.UseArt -> {
                applyBackdrop(chooser,PageBackgroundKind.GAME_ART, action.path, chooser.gameId)
                closePageChooser()
            }

            PageChooserAction.UseGameBackground -> {
                val gameId = chooser.gameId ?: return
                applyBackdrop(chooser,PageBackgroundKind.GAME_ART, null, gameId)
                closePageChooser()
            }

            PageChooserAction.ClearBackdrop -> {
                applyBackdrop(chooser,PageBackgroundKind.NONE, null, null)
                closePageChooser()
            }

            PageChooserAction.UseCoverGlow -> {
                applyBackdrop(chooser,PageBackgroundKind.COVER_GLOW, null, null)
                closePageChooser()
            }

            PageChooserAction.UseBackdropForAllPages -> {
                sharedBackdrop.shareFrom(chooser)
                closePageChooser()
            }

            PageChooserAction.UseDefaultBackdrop -> {
                applyBackdrop(chooser, PageBackgroundKind.NONE, null, null)
                closePageChooser()
            }

            PageChooserAction.ClearDefaultBackdrop -> {
                sharedBackdrop.clear()
                closePageChooser()
            }

            is PageChooserAction.UseFocusGame -> {
                setFocusGame(action.gameId)
                closePageChooser()
            }

            is PageChooserAction.UseTrack -> {
                applyAudio(chooser,PageAudioKind.THEME, action.path)
                closePageChooser()
            }

            PageChooserAction.UseTileAudio -> {
                applyAudio(chooser,PageAudioKind.TILE, null)
                closePageChooser()
            }

            PageChooserAction.UseLauncherMusic -> {
                applyAudio(chooser,PageAudioKind.GLOBAL, null)
                closePageChooser()
            }

            PageChooserAction.UseSilence -> {
                applyAudio(chooser, PageAudioKind.SILENT, null)
                closePageChooser()
            }
        }
    }

    /**
     * Points a collection tile at the game to play. The tile keeps its collection: the choice is
     * which of its games is current, not what the tile is.
     *
     * Naming a game is also what arms the queue, so the game and its successor are fetched here
     * rather than at launch, where a missing file is already a failure.
     */
    fun setFocusGame(gameId: Long?) {
        val tile = read().focusedTile ?: return
        val collection = tile.target as? HomeTileTargetRef.Collection ?: return
        applyFocusGame(tile, collection, gameId)
    }

    /**
     * Arms the queue on the collection's own order: the first game becomes the one to play and the
     * lookahead fetches it along with its successor.
     *
     * Starting is the point where no game has been chosen yet, so it does not ask which one -- the
     * list already says. Naming a different game is what the queue's own menu entry is for.
     */
    fun startGameQueue() {
        val tile = read().focusedTile ?: return
        val collection = tile.target as? HomeTileTargetRef.Collection ?: return
        val firstGame = onFirstQueueGame ?: return
        scope.launch {
            val gameId = firstGame(collection.collectionId) ?: return@launch
            applyFocusGame(tile, collection, gameId)
        }
    }

    private fun applyFocusGame(
        tile: HomeTile,
        collection: HomeTileTargetRef.Collection,
        gameId: Long?
    ) {
        val retargeted = collection.copy(focusGameId = gameId)
        write { state ->
            state.copy(
                tiles = state.tiles.map {
                    if (it.id == tile.id) it.copy(target = retargeted) else it
                }
            )
        }
        scope.launch {
            repository?.retarget(tile.id, retargeted, emptyList())
            if (gameId != null) {
                onPrepareQueue?.invoke(collection.collectionId, gameId)
            }
        }
    }

    /**
     * Moves a collection tile on to the next game and marks the one being left as finished, which is
     * what advancing means: the queue only moves because something was played through.
     *
     * Wraps at the end rather than stopping, so a finished list starts again instead of becoming a
     * tile that does nothing.
     */
    fun advanceFocusGame() {
        val tile = read().focusedTile ?: return
        val collection = tile.target as? HomeTileTargetRef.Collection ?: return
        val current = collection.focusGameId ?: return
        val advance = onAdvanceFocusGame ?: return
        scope.launch {
            val next = advance(collection.collectionId, current) ?: return@launch
            setFocusGame(next)
        }
    }

    private fun applyBackdrop(chooser: PageChooserState, kind: PageBackgroundKind, path: String?, gameId: Long?) {
        val section = chooser.sectionStart
        if (section != null) {
            sections.setBackdrop(section, kind, path, gameId)
            return
        }
        val page = chooser.page
        applyPageSettings(page) {
            it.copy(backgroundKind = kind, backgroundPath = path, backgroundGameId = gameId)
        }
        scope.launch { pageRepository?.setBackground(ownerUserId(), page, kind, path, gameId) }
    }

    private fun applyAudio(chooser: PageChooserState, kind: PageAudioKind, path: String?) {
        val section = chooser.sectionStart
        if (section != null) {
            sections.setAudio(section, kind, path)
            return
        }
        val page = chooser.page
        applyPageSettings(page) { it.copy(audioKind = kind, audioPath = path ?: it.audioPath) }
        scope.launch { pageRepository?.setAudio(ownerUserId(), page, kind, path) }
    }

    fun createSectionAtCursor(): Boolean = sections.createAtCursor()

    fun deleteCurrentSection(): Boolean = sections.deleteCurrent()

    /**
     * Hands a scrolling grid's music to the section starting at [start].
     */
    fun setHeardSection(start: Int?) = write { it.copy(heardSectionStart = start) }

    /**
     * Applies a chosen file to the page or section that asked for it.
     */
    fun setPageBackground(path: String) {
        val current = read()
        val page = current.pendingBackgroundPage ?: return
        val section = current.pendingBackgroundSection
        write { it.copy(showFileBrowser = false, pendingBackgroundPage = null, pendingBackgroundSection = null) }
        if (path.isBlank()) return
        if (section != null) {
            sections.setBackdrop(section, PageBackgroundKind.FILE, path, null)
            return
        }
        applyPageSettings(page) {
            it.copy(
                backgroundKind = PageBackgroundKind.FILE,
                backgroundPath = path,
                backgroundGameId = null
            )
        }
        scope.launch {
            pageRepository?.setBackground(ownerUserId(), page, PageBackgroundKind.FILE, path)
        }
    }

    fun clearPageBackground() {
        val page = read().page
        applyPageSettings(page) {
            it.copy(
                backgroundKind = PageBackgroundKind.NONE,
                backgroundPath = null,
                backgroundGameId = null
            )
        }
        scope.launch { pageRepository?.setBackground(ownerUserId(), page, PageBackgroundKind.NONE) }
    }

    private fun applyPageSettings(page: Int, transform: (GridPageSettings) -> GridPageSettings) =
        write { state ->
            val existing = state.pageSettings[page] ?: GridPageSettings()
            state.copy(pageSettings = state.pageSettings + (page to transform(existing)))
        }

    /**
     * Sets the blur of the page shown, or of the section holding the cursor on a scrolling grid, as
     * a percentage; null follows the launcher's background blur. A page or section showing the shared
     * backdrop sets the shared backdrop's blur.
     */
    fun setPageBlur(percent: Int?) = applyLook { it.copy(blurPercent = percent?.coerceIn(0, PAGE_LOOK_PERCENT_MAX)) }

    /**
     * Sets the dim of the page shown, or of the section holding the cursor on a scrolling grid, as a
     * percentage; null draws no dim. A page or section showing the shared backdrop sets the shared
     * backdrop's dim.
     */
    fun setPageDim(percent: Int?) = applyLook { it.copy(dimPercent = percent?.coerceIn(0, PAGE_LOOK_PERCENT_MAX)) }

    private fun applyLook(transform: (GridPageSettings) -> GridPageSettings) {
        if (sharedBackdrop.setLookIfShown(transform)) return
        val current = read()
        if (!current.isScrolling) {
            val page = current.page
            val updated = transform(current.pageSettings[page] ?: GridPageSettings())
            applyPageSettings(page) { updated }
            scope.launch {
                pageRepository?.setLook(ownerUserId(), page, updated.blurPercent, updated.dimPercent)
            }
            return
        }
        val start = current.currentSectionStart ?: return
        sections.setLook(start, transform)
    }

    fun setPageSettings(
        pages: Map<Int, GridPageSettings>,
        sections: Map<Int, GridPageSettings>,
        defaultBackdrop: GridBackdrop?
    ) = write {
        it.copy(pageSettings = pages, sectionSettings = sections, defaultBackdrop = defaultBackdrop)
    }

    /**
     * Keeps the pages' look and sound in step with what is stored, for whichever surface asked.
     *
     * Both home surfaces draw a page's backdrop and play its music, so both have to be reading the
     * same rows: a surface that never subscribed would show a page the user had already decorated
     * as bare.
     */
    fun observePageSettings(onChanged: () -> Unit = {}) {
        val pages = pageRepository ?: return
        scope.launch {
            pages.observePages(ownerUserId()).collect { rows ->
                setPageSettings(
                    pages = rows.filter { it.gridKind == HomeGridKind.PAGED.name }
                        .associate { it.sortOrder to it.toGridPageSettings() },
                    sections = rows.filter { it.gridKind == HomeGridKind.SCROLL.name }
                        .associate { it.startLine to it.toGridPageSettings() },
                    defaultBackdrop = rows
                        .firstOrNull { it.gridKind == HomeGridPageRepository.DEFAULT_BACKDROP_KIND }
                        ?.toGridPageSettings()
                        ?.takeIf { it.backgroundKind != PageBackgroundKind.NONE }
                        ?.toBackdrop()
                )
                onChanged()
            }
        }
    }

    fun openFileBrowser() = write { it.copy(showFileBrowser = true) }

    fun closeFileBrowser() = write {
        it.copy(
            showFileBrowser = false,
            pendingBackgroundPage = null,
            pendingBackgroundSection = null,
            pendingPicture = null
        )
    }

    /**
     * Places a file from this device. Nothing is fetched and nothing is asked: the file is already
     * where it needs to be, which is the whole point of offering it.
     */
    fun placeLocalVideo(path: String) {
        if (read().pendingBackgroundPage != null) {
            setPageBackground(path)
            return
        }
        if (read().pendingPicture != null) {
            write { it.copy(showFileBrowser = false) }
            if (path.isBlank()) {
                write { it.copy(pendingPicture = null) }
            } else {
                usePicture(TileImageSource.File(path))
            }
            return
        }
        write { it.copy(showFileBrowser = false) }
        if (path.isBlank()) return
        placeOnFocusedCell(HomeTileTargetRef.LocalMedia(path))
        closePicker()
    }

    fun moveMediaSetupFocus(delta: Int) = mediaSetupController.moveFocus(delta)

    fun moveMediaSetupSideways(towardsEnd: Boolean) =
        mediaSetupController.moveSideways(towardsEnd)

    fun confirmMediaSetup(index: Int? = null) = mediaSetupController.confirm(index)

    /**
     * Steps back through the media questions, closing the whole run once there is nothing behind the
     * first one. Answers whether anything was handled, so the caller can fall through to closing the
     * picker itself.
     */
    fun backFromMediaSetup(): Boolean {
        if (read().mediaSetup == null) return false
        if (mediaSetupController.back()) return true
        mediaSetupController.close()
        return true
    }

    fun confirmMediaTileNotice() = mediaSetupController.confirmNotice()

    fun dismissMediaTileNotice() = mediaSetupController.dismissNotice()

    fun moveMediaTileNoticeFocus(delta: Int) = mediaSetupController.moveNoticeFocus(delta)

    /**
     * Raises the offer a finished download left behind. Only one is shown at a time: a batch of
     * downloads would otherwise stack modals over the grid, and the rest stay queued until this one
     * is answered.
     */
    fun showPendingAdd(entry: TilePickerEntry) {
        if (read().pendingAdd != null) return
        write { it.copy(pendingAdd = entry, pendingAddFocusIndex = 0) }
    }

    fun movePendingAddFocus(delta: Int) = write {
        it.copy(pendingAddFocusIndex = (it.pendingAddFocusIndex + delta).coerceIn(0, 1))
    }

    /**
     * Accepts the offer by appending to the last page, the same placement the automatic mode uses,
     * so the two modes differ only in whether they ask.
     */
    fun confirmPendingAdd(onResolved: (Long) -> Unit) {
        val entry = read().pendingAdd ?: return
        val tiles = repository
        write { it.copy(pendingAdd = null) }
        entry.gameId?.let(onResolved)
        if (tiles == null) return
        val layout = read().layout
        scope.launch {
            tiles.append(
                ownerUserId = ownerUserId(),
                target = entry.target,
                layout = layout
            )
        }
    }

    fun dismissPendingAdd(onResolved: (Long) -> Unit) {
        val entry = read().pendingAdd ?: return
        write { it.copy(pendingAdd = null) }
        entry.gameId?.let(onResolved)
    }

    private fun retargetTile(tileId: Long, target: HomeTileTargetRef, playlist: List<String>) {
        val tiles = repository ?: return
        if (read().tiles.none { it.id == tileId }) return
        scope.launch { tiles.retarget(tileId, target, playlist) }
    }

    /**
     * Reopens the media setup flow for a tile already on the grid.
     */
    fun recurateFocusedTile() {
        val tile = read().focusedTile ?: return
        val target = tile.target as? HomeTileTargetRef.Media ?: return
        val catalog = mediaCatalog ?: return
        scope.launch {
            val entry = catalog.entryFor(target.itemId) ?: return@launch
            recuratingTileId = tile.id
            mediaSetupController.begin(entry)
        }
    }

    /**
     * Places [target] on the cursor's cell. In edit mode the new tile arrives lifted, as if confirm
     * had picked it up, so it can be moved and sized at once; Back leaves it where it landed.
     */
    fun placeOnFocusedCell(target: HomeTileTargetRef, playlist: List<String> = emptyList()) {
        val current = read()
        val tiles = repository ?: return
        val page = current.page
        scope.launch {
            val id = tiles.place(
                ownerUserId = ownerUserId(),
                kind = current.kind,
                pageIndex = page,
                rect = TileRect(current.cell.columnIndex, current.cell.rowIndex),
                target = target,
                playlist = playlist
            )
            holdPlaced(id, page)
        }
    }

    internal fun holdPlaced(tileId: Long, page: Int) = write {
        if (it.editor == null || it.isEditing) {
            it
        } else {
            it.copy(
                editMode = TileEditMode.MOVE,
                editingTileId = tileId,
                editingRect = null,
                editingFillRow = null,
                editingPage = page,
                engagedTileId = null
            )
        }
    }
}

private fun HomeGridPageEntity.toGridPageSettings(): GridPageSettings = GridPageSettings(
    backgroundKind = PageBackgroundKind.fromString(backgroundKind),
    backgroundPath = backgroundPath,
    backgroundGameId = backgroundGameId,
    audioKind = PageAudioKind.fromString(audioKind),
    audioPath = audioPath,
    blurPercent = blurPercent,
    dimPercent = dimPercent
)
