package com.nendo.argosy.ui.screens.home.delegates

import com.nendo.argosy.ui.input.ConfirmSource
import com.nendo.argosy.ui.input.GamePress
import com.nendo.argosy.ui.input.InputDispatcher
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.input.armsFaceHold
import com.nendo.argosy.ui.input.gamePressAction
import com.nendo.argosy.ui.input.holdPress
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.model.GameButtonAction
import com.nendo.argosy.data.model.GameButtonView
import com.nendo.argosy.data.model.GameButtons
import com.nendo.argosy.data.preferences.MenuWrapMode
import com.nendo.argosy.data.remote.romm.ServerState
import com.nendo.argosy.domain.model.GridDirection2D
import com.nendo.argosy.domain.model.HomeLayoutKind
import com.nendo.argosy.domain.model.stackSource
import com.nendo.argosy.ui.common.RaAchievementTarget
import com.nendo.argosy.ui.common.achievementsTarget
import com.nendo.argosy.ui.gamesview.GamesViewConfirm
import com.nendo.argosy.ui.gamesview.GamesViewDirection
import com.nendo.argosy.ui.gamesview.GamesViewRegion
import com.nendo.argosy.ui.components.EditorLevel
import com.nendo.argosy.ui.home.grid.EditorPress
import com.nendo.argosy.ui.screens.home.HomeRow
import com.nendo.argosy.ui.screens.home.HomeGameUi
import com.nendo.argosy.ui.screens.home.HomeRowItem
import com.nendo.argosy.ui.screens.home.HomeUiState
import com.nendo.argosy.ui.screens.home.carousel.CarouselFocusRow
import com.nendo.argosy.ui.screens.home.carousel.CarouselRowTarget
import com.nendo.argosy.ui.screens.home.carousel.asTarget
import com.nendo.argosy.ui.screens.home.carousel.carouselRowStep
import kotlinx.coroutines.flow.StateFlow

interface HomeInputActions {
    val uiState: StateFlow<HomeUiState>
    fun quickNavigation(): Boolean
    fun moveCollectionFocusUp()
    fun moveCollectionFocusDown()
    fun confirmCollectionSelection()
    fun dismissAddToCollectionModal()
    fun toggleGameMenu()
    fun previousRow()
    fun nextRow()

    /**
     * Moves the carousel's focus onto its section list or its covers.
     */
    fun setCarouselRow(row: CarouselFocusRow)
    fun appBarIsDrawn(): Boolean

    /**
     * Whether the triggers move between rows and the bumpers stay inside the open view, as they do
     * while the presentation screen carries the control hints.
     */
    fun rowsFollowTriggers(): Boolean
    fun focusAppBar(): Boolean
    fun openDockAppMenu(): Boolean
    fun moveAppBarAppMenu(delta: Int)
    fun confirmAppBarAppMenu()
    fun dismissAppBarAppMenu()
    fun openAppsScreen()
    fun releaseAppBar()
    fun moveAppBarFocus(delta: Int)
    fun activateAppBarSlot()
    fun previousGame(): Boolean
    fun nextGame(): Boolean
    fun moveGames(direction: GamesViewDirection): Boolean
    fun confirmGames(): GamesViewConfirm
    fun backGames(): Boolean
    fun jumpGamesGroup(delta: Int): Boolean
    fun moveOnOverview(direction: GamesViewDirection): Boolean
    fun openOverviewCard(row: HomeRow)

    /**
     * Goes back to the Overview card the current section was opened from. False when it wasn't
     * opened from one.
     */
    fun returnToOverview(): Boolean
    fun openCardArt(section: com.nendo.argosy.domain.model.HomeSection)
    fun editSections()
    fun moveColumn(delta: Int): Boolean
    fun stepColumnGame(delta: Int): Boolean
    fun jumpColumnRun(direction: Int): Boolean
    fun resetColumnsFocus(): Boolean
    fun moveCustomGridFocus(direction: com.nendo.argosy.domain.model.GridDirection2D): Boolean
    fun turnCustomGridPage(delta: Int): Boolean

    /**
     * Turns on the custom grid's edit mode at [level], from Options, the tile menu, the drawer or
     * Settings.
     */
    fun enterEditMode(level: EditorLevel)
    fun exitEditMode()

    /**
     * Hold-confirm on a grid cell with no game: opens the tile menu on a tile, and enters edit mode
     * on an empty slot.
     */
    fun holdGridCell()
    fun editorMove(direction: com.nendo.argosy.domain.model.GridDirection2D): EditorPress
    fun editorConfirm(): EditorPress
    fun editorLongConfirm(): EditorPress
    fun editorBack(): EditorPress
    fun editorToggleStrip(): EditorPress
    fun editorStepLevel(delta: Int): EditorPress
    fun editorStepWidth(delta: Int): EditorPress
    fun editorStepHeight(delta: Int): EditorPress
    fun editorCycleLook(): EditorPress
    fun advanceFocusGame()
    fun rerollRandomTile()
    fun closeTileMenu()
    fun moveTileMenuFocus(delta: Int)
    fun confirmTileMenu()
    fun confirmAddPage()
    fun openTilePicker()
    fun openFolder(tile: com.nendo.argosy.domain.model.HomeTile)
    fun closeFolder(): Boolean
    fun moveFolderFocus(direction: com.nendo.argosy.domain.model.GridDirection2D): Boolean
    fun removeFocusedFolderMember(): Boolean

    fun engageFocusedTile(): Boolean

    fun disengageTile(): Boolean

    fun toggleEngagedPlayback()

    fun seekEngagedTile(forward: Boolean)

    /**
     * Moves an engaged library link stack one card. False at either end, where it stops without
     * wrapping.
     */
    fun stepLibraryStack(delta: Int): Boolean

    /**
     * Moves an engaged stack a jump of cards toward [delta]'s sign, stopping at either end. False
     * when it is already against that end.
     */
    fun jumpLibraryStack(delta: Int): Boolean

    /**
     * Opens [target]'s game details on its achievement list, focused on the target's achievement.
     */
    fun openGameAchievements(target: RaAchievementTarget)

    fun openRaSignIn()

    fun openEngagedFullscreen()
    fun launchTileApp(packageName: String)
    fun openTileCollection(collectionId: Long)
    fun openTileLibraryLink(filters: com.nendo.argosy.domain.model.LibraryLinkFilters)
    fun playTileMedia(itemId: String)
    fun confirmPendingTileAdd()
    fun dismissPendingTileAdd()
    fun movePendingTileAddFocus(delta: Int)
    fun moveMediaTileSetupFocus(delta: Int)
    fun moveMediaTileSetupSideways(towardsEnd: Boolean)
    fun confirmMediaTileSetup()
    fun backFromMediaTileSetup()
    fun confirmMediaTileNotice()
    fun dismissMediaTileNotice()
    fun moveMediaTileNoticeFocus(delta: Int)
    fun focusedTileGameId(): Long?
    fun installApk(gameId: Long)
    fun launchGame(gameId: Long, channelName: String? = null)
    fun activateGame(game: HomeGameUi)
    fun activateExactGame(game: HomeGameUi)
    fun resumeDownload(gameId: Long)
    fun queueDownload(gameId: Long)
    fun linkSteamLauncher(gameId: Long)
    fun navigateToLibrary(platformId: Long?, sourceFilter: String?)
    fun setNavigationContext(gameIds: List<Long>)
    fun scrollToFirst(): Boolean
    fun returnToFirstRow(): Boolean
    fun syncFromRomm()
    fun confirmFocusedMedia()
    fun openMediaMenu()
    fun openFocusedMediaDetail()
    fun refreshMediaRails()

    /**
     * Shrinks Columns' video takeover back into its column. False when no takeover is expanded.
     */
    fun restoreVideoTakeover(): Boolean

    /**
     * Runs [onSingle] once the double-tap window passes with no second press; a second press
     * inside the window opens last month's recap and drops [onSingle].
     */
    fun pressSelect(onSingle: () -> Unit)

    fun toggleFavoriteGame(gameId: Long)
    fun openAddToCollection(gameId: Long)

    /**
     * Opens Home's view settings: edit mode at the all-pages level on the custom grid, the Home
     * Settings panel on every other layout.
     */
    fun openViewSettings()

    fun openGameSearch()
}

class HomeInputHandler(
    private val actions: HomeInputActions,
    private val isDefaultView: Boolean,
    private val onGameSelect: (Long) -> Unit,
    private val onNavigateToDefault: () -> Unit,
    private val onDrawerToggle: () -> Unit,
    private val dockIsRtl: Boolean = false,
    private val gameButtons: () -> GameButtons = { GameButtons() },
    private val confirmSource: () -> ConfirmSource = { InputDispatcher.currentConfirmSource },
    private val wrapMode: () -> MenuWrapMode = { MenuWrapMode.HARD_STOP }
) : InputHandler {

    private val focusPicker: com.nendo.argosy.DualScreenManager?
        get() = com.nendo.argosy.DualScreenManagerHolder.instance
            ?.takeIf { it.focusPickerOpen.value }

    private fun appOverlayOpen(): Boolean {
        val state = actions.uiState.value
        return state.appBarMenu != null
    }

    private fun restoredTakeover(): Boolean {
        if (!actions.uiState.value.isVideoTakeoverEngaged) return false
        actions.restoreVideoTakeover()
        return true
    }

    override fun onUp(): InputResult {
        if (actions.uiState.value.appBarMenu != null) {
            actions.moveAppBarAppMenu(-1)
            return InputResult.HANDLED
        }
        focusPicker?.let {
            it.moveFocusPicker(-1)
            return InputResult.HANDLED
        }
        if (restoredTakeover()) return InputResult.HANDLED
        val state = actions.uiState.value
        if (state.appBarFocused) {
            actions.releaseAppBar()
            return InputResult.handled(SoundType.SECTION_CHANGE)
        }
        if (state.customGrid.engagedLibraryStack) return leaveStack(GridDirection2D.UP)
        if (state.customGrid.engagedTileId != null) return InputResult.handled(SoundType.BOUNDARY)
        if (state.customGrid.pendingAdd != null) return InputResult.HANDLED
        if (state.customGrid.mediaTileNotice != null) return InputResult.HANDLED
        if (state.customGrid.isMediaSetupOpen) {
            actions.moveMediaTileSetupFocus(-1)
            return InputResult.HANDLED
        }
        if (state.showTilePicker) return InputResult.HANDLED
        if (state.customGrid.showMenu) {
            actions.moveTileMenuFocus(-1)
            return InputResult.HANDLED
        }
        return when {
            state.showAddToCollectionModal -> {
                actions.moveCollectionFocusUp()
                InputResult.HANDLED
            }
            state.showGameMenu -> InputResult.HANDLED
            inEditor(state) -> actions.editorMove(GridDirection2D.UP).result()
            isCustomGrid(state) -> customMove(GridDirection2D.UP)
            onOverviewCards(state) -> overviewVertical(state, GamesViewDirection.UP)
            isGrid(state) -> gamesMove(GamesViewDirection.UP)
            isColumns(state) -> columnsStep(-1)
            else -> carouselVertical(state.carouselRow.asTarget(), -1)
        }
    }

    override fun onDown(): InputResult {
        if (actions.uiState.value.appBarMenu != null) {
            actions.moveAppBarAppMenu(1)
            return InputResult.HANDLED
        }
        focusPicker?.let {
            it.moveFocusPicker(1)
            return InputResult.HANDLED
        }
        if (restoredTakeover()) return InputResult.HANDLED
        val state = actions.uiState.value
        if (state.customGrid.engagedLibraryStack) return leaveStack(GridDirection2D.DOWN)
        if (state.customGrid.engagedTileId != null) return InputResult.handled(SoundType.BOUNDARY)
        if (state.customGrid.pendingAdd != null) return InputResult.HANDLED
        if (state.customGrid.mediaTileNotice != null) return InputResult.HANDLED
        if (state.customGrid.isMediaSetupOpen) {
            actions.moveMediaTileSetupFocus(1)
            return InputResult.HANDLED
        }
        if (state.showTilePicker) return InputResult.HANDLED
        if (state.customGrid.showMenu) {
            actions.moveTileMenuFocus(1)
            return InputResult.HANDLED
        }
        return when {
            state.showAddToCollectionModal -> {
                actions.moveCollectionFocusDown()
                InputResult.HANDLED
            }
            state.showGameMenu -> InputResult.HANDLED
            state.appBarFocused -> if (isCarousel(state)) {
                carouselVertical(CarouselRowTarget.DOCK, 1)
            } else {
                InputResult.handled(SoundType.BOUNDARY)
            }
            inEditor(state) -> actions.editorMove(GridDirection2D.DOWN).result()
            isCustomGrid(state) -> customMove(GridDirection2D.DOWN)
            onOverviewCards(state) -> overviewVertical(state, GamesViewDirection.DOWN)
            isGrid(state) -> gamesMove(GamesViewDirection.DOWN)
            isColumns(state) -> columnsStep(1)
            else -> carouselVertical(state.carouselRow.asTarget(), 1)
        }
    }

    private fun isCarousel(state: HomeUiState): Boolean = state.layoutKind == HomeLayoutKind.CAROUSEL

    private fun onCarouselSections(state: HomeUiState): Boolean =
        isCarousel(state) && state.carouselRow == CarouselFocusRow.SECTIONS

    private fun carouselVertical(from: CarouselRowTarget, delta: Int): InputResult =
        when (carouselRowStep(from, delta, actions.appBarIsDrawn(), wrapMode())) {
            CarouselRowTarget.SECTIONS -> {
                actions.releaseAppBar()
                actions.setCarouselRow(CarouselFocusRow.SECTIONS)
                InputResult.handled(SoundType.SECTION_CHANGE)
            }
            CarouselRowTarget.COVERS -> {
                actions.setCarouselRow(CarouselFocusRow.COVERS)
                InputResult.handled(SoundType.SECTION_CHANGE)
            }
            CarouselRowTarget.DOCK -> {
                actions.setCarouselRow(CarouselFocusRow.COVERS)
                if (actions.focusAppBar()) {
                    InputResult.handled(SoundType.SECTION_CHANGE)
                } else {
                    InputResult.handled(SoundType.BOUNDARY)
                }
            }
            CarouselRowTarget.NONE -> InputResult.handled(SoundType.BOUNDARY)
        }

    private fun onOverviewCards(state: HomeUiState): Boolean =
        state.isOverview && !onCarouselSections(state) && !onGamesChrome(state)

    private fun overviewVertical(state: HomeUiState, direction: GamesViewDirection): InputResult = when {
        actions.moveOnOverview(direction) -> InputResult.HANDLED
        isGrid(state) -> gamesMove(direction)
        else -> carouselVertical(CarouselRowTarget.COVERS, if (direction == GamesViewDirection.UP) -1 else 1)
    }

    private fun overviewSideways(direction: GamesViewDirection): InputResult =
        if (actions.moveOnOverview(direction)) InputResult.HANDLED else InputResult.handled(SoundType.BOUNDARY)

    private fun carouselSideways(state: HomeUiState, delta: Int): InputResult {
        val step = if (dockIsRtl) -delta else delta
        if (onCarouselSections(state)) {
            if (step < 0) actions.previousRow() else actions.nextRow()
            return InputResult.handled(SoundType.SECTION_CHANGE)
        }
        val moved = if (step < 0) actions.previousGame() else actions.nextGame()
        return if (moved) InputResult.HANDLED else InputResult.handled(SoundType.BOUNDARY)
    }

    override fun onLeft(): InputResult {
        if (actions.uiState.value.appBarMenu != null) return InputResult.handled(SoundType.BOUNDARY)
        if (focusPicker != null) return InputResult.handled(SoundType.BOUNDARY)
        if (restoredTakeover()) return InputResult.HANDLED
        if (actions.uiState.value.appBarFocused) {
            actions.moveAppBarFocus(if (dockIsRtl) 1 else -1)
            return InputResult.HANDLED
        }
        if (actions.uiState.value.customGrid.engagedLibraryStack) return stackStep(-1)
        if (actions.uiState.value.customGrid.engagedTileId != null) {
            actions.seekEngagedTile(false)
            return InputResult.HANDLED
        }
        if (actions.uiState.value.customGrid.pendingAdd != null) {
            actions.movePendingTileAddFocus(-1)
            return InputResult.HANDLED
        }
        val state = actions.uiState.value
        if (state.customGrid.mediaTileNotice != null) {
            actions.moveMediaTileNoticeFocus(-1)
            return InputResult.HANDLED
        }
        if (state.customGrid.isMediaSetupOpen) {
            actions.moveMediaTileSetupSideways(false)
            return InputResult.HANDLED
        }
        if (state.showTilePicker) return InputResult.HANDLED
        if (state.showAddToCollectionModal || state.showGameMenu) return InputResult.HANDLED
        if (inEditor(state)) return editorSideways(state, GridDirection2D.LEFT)
        if (isCustomGrid(state)) return customMove(GridDirection2D.LEFT)
        if (onOverviewCards(state)) return overviewSideways(if (dockIsRtl) GamesViewDirection.RIGHT else GamesViewDirection.LEFT)
        if (isGrid(state)) return gamesMove(GamesViewDirection.LEFT)
        if (isColumns(state)) return columnsMove(if (dockIsRtl) 1 else -1)
        return carouselSideways(state, -1)
    }

    override fun onRight(): InputResult {
        if (actions.uiState.value.appBarMenu != null) return InputResult.handled(SoundType.BOUNDARY)
        if (focusPicker != null) return InputResult.handled(SoundType.BOUNDARY)
        if (restoredTakeover()) return InputResult.HANDLED
        if (actions.uiState.value.appBarFocused) {
            actions.moveAppBarFocus(if (dockIsRtl) -1 else 1)
            return InputResult.HANDLED
        }
        if (actions.uiState.value.customGrid.engagedLibraryStack) return stackStep(1)
        if (actions.uiState.value.customGrid.engagedTileId != null) {
            actions.seekEngagedTile(true)
            return InputResult.HANDLED
        }
        if (actions.uiState.value.customGrid.pendingAdd != null) {
            actions.movePendingTileAddFocus(1)
            return InputResult.HANDLED
        }
        val state = actions.uiState.value
        if (state.customGrid.mediaTileNotice != null) {
            actions.moveMediaTileNoticeFocus(1)
            return InputResult.HANDLED
        }
        if (state.customGrid.isMediaSetupOpen) {
            actions.moveMediaTileSetupSideways(true)
            return InputResult.HANDLED
        }
        if (state.showTilePicker) return InputResult.HANDLED
        if (state.showAddToCollectionModal || state.showGameMenu) return InputResult.HANDLED
        if (inEditor(state)) return editorSideways(state, GridDirection2D.RIGHT)
        if (isCustomGrid(state)) return customMove(GridDirection2D.RIGHT)
        if (onOverviewCards(state)) return overviewSideways(if (dockIsRtl) GamesViewDirection.LEFT else GamesViewDirection.RIGHT)
        if (isGrid(state)) return gamesMove(GamesViewDirection.RIGHT)
        if (isColumns(state)) return columnsMove(if (dockIsRtl) -1 else 1)
        return carouselSideways(state, 1)
    }

    private fun stackStep(delta: Int): InputResult =
        if (actions.stepLibraryStack(delta)) InputResult.HANDLED else InputResult.handled(SoundType.BOUNDARY)

    private fun leaveStack(direction: GridDirection2D): InputResult {
        actions.disengageTile()
        return customMove(direction)
    }

    private fun openStackList(state: HomeUiState): Boolean {
        val grid = state.customGrid
        val tile = grid.engagedTile ?: grid.focusedTile ?: return false
        val source = tile.target.stackSource ?: return false
        if (grid.libraryStackCardsOf(tile.id) == 0) return false
        actions.disengageTile()
        when (source) {
            is com.nendo.argosy.domain.model.TileStackSource.Collection -> actions.openTileCollection(source.collectionId)
            is com.nendo.argosy.domain.model.TileStackSource.LibraryLink -> actions.openTileLibraryLink(source.filters)
        }
        return true
    }

    private fun isGrid(state: HomeUiState): Boolean = state.layoutKind == HomeLayoutKind.AUTO_GRID

    private fun isCustomGrid(state: HomeUiState): Boolean =
        state.layoutKind == HomeLayoutKind.CUSTOM_GRID

    private fun inEditor(state: HomeUiState): Boolean = isCustomGrid(state) && state.customGrid.isEditMode

    private fun editorSideways(state: HomeUiState, direction: GridDirection2D): InputResult =
        if (gridOverlayOpen(state) || state.showTilePicker) {
            InputResult.HANDLED
        } else {
            actions.editorMove(direction).result()
        }

    private fun editorBlocked(state: HomeUiState): Boolean =
        appOverlayOpen() ||
            state.showAddToCollectionModal ||
            state.showGameMenu ||
            state.customGrid.mediaSetup != null ||
            state.showTilePicker ||
            gridOverlayOpen(state)

    private fun editorShoulder(delta: Int, isTrigger: Boolean): InputResult? {
        val state = actions.uiState.value
        if (!inEditor(state) || editorBlocked(state)) return null
        if (state.customGrid.editor?.solo != null) return InputResult.handled(SoundType.SILENT)
        val press = when {
            state.customGrid.isEditing && isTrigger -> actions.editorStepHeight(delta)
            state.customGrid.isEditing -> actions.editorStepWidth(delta)
            isTrigger -> actions.editorStepLevel(delta)
            else -> return customPageTurn(delta)
        }
        return press.result()
    }

    private fun EditorPress.result(): InputResult = when (this) {
        EditorPress.DONE -> InputResult.HANDLED
        EditorPress.BOUNDARY -> InputResult.handled(SoundType.BOUNDARY)
        EditorPress.SECTION -> InputResult.handled(SoundType.SECTION_CHANGE)
        EditorPress.SELECT -> InputResult.handled(SoundType.SELECT)
        EditorPress.TOGGLE -> InputResult.handled(SoundType.TOGGLE)
        EditorPress.BACK -> InputResult.handled(SoundType.BACK)
        EditorPress.SILENT -> InputResult.handled(SoundType.SILENT)
    }

    private fun isColumns(state: HomeUiState): Boolean = state.layoutKind == HomeLayoutKind.COLUMNS

    private fun columnsMove(delta: Int): InputResult =
        if (actions.moveColumn(delta)) InputResult.HANDLED else InputResult.handled(SoundType.BOUNDARY)

    private fun columnsStep(delta: Int): InputResult = when {
        actions.stepColumnGame(delta) -> InputResult.HANDLED
        delta > 0 && actions.focusAppBar() -> InputResult.handled(SoundType.SECTION_CHANGE)
        else -> InputResult.handled(SoundType.BOUNDARY)
    }

    private fun columnsRunJump(delta: Int): InputResult =
        if (actions.jumpColumnRun(delta)) {
            InputResult.handled(SoundType.SECTION_CHANGE)
        } else {
            InputResult.handled(SoundType.BOUNDARY)
        }

    private fun buttonAction(press: GamePress): GameButtonAction =
        gamePressAction(gameButtons(), GameButtonView.HOME, press)

    private fun pressGame(game: HomeGameUi, press: GamePress, state: HomeUiState): InputResult =
        runGameAction(buttonAction(press), game.id, play = { actions.activateGame(game) }, details = {
            openDetails(game, state)
        })

    private fun runGameAction(
        action: GameButtonAction,
        gameId: Long,
        play: () -> Unit,
        details: () -> Unit
    ): InputResult = when (action) {
        GameButtonAction.PLAY -> {
            play()
            InputResult.HANDLED
        }
        GameButtonAction.DETAILS -> {
            details()
            InputResult.HANDLED
        }
        GameButtonAction.OPTIONS -> {
            actions.toggleGameMenu()
            InputResult.handled(SoundType.OPEN_MODAL)
        }
        GameButtonAction.FAVORITE -> {
            actions.toggleFavoriteGame(gameId)
            InputResult.HANDLED
        }
        GameButtonAction.ADD_TO_COLLECTION -> {
            actions.openAddToCollection(gameId)
            InputResult.handled(SoundType.OPEN_MODAL)
        }
        GameButtonAction.VIEW_SETTINGS -> {
            actions.openViewSettings()
            InputResult.handled(SoundType.OPEN_MODAL)
        }
        GameButtonAction.SEARCH -> {
            actions.openGameSearch()
            InputResult.HANDLED
        }
        GameButtonAction.FILTER, GameButtonAction.NOTHING -> InputResult.handled(SoundType.BOUNDARY)
    }

    private fun pressFocusedGame(press: GamePress): InputResult? {
        val state = actions.uiState.value
        if (isCustomGrid(state)) {
            val grid = state.customGrid
            if (grid.engagedTileId != null && !grid.engagedLibraryStack) return null
            val gameId = (if (grid.engagedLibraryStack) engagedStackGameId(state) else state.focusedGame?.id)
                ?: return null
            return runGameAction(buttonAction(press), gameId, play = { playTileGame(gameId, state) }) {
                onGameSelect(gameId)
            }
        }
        if (onCarouselSections(state) || onGamesChrome(state) || focusedIsMedia(state)) return null
        val game = state.focusedGame ?: return null
        return pressGame(game, press, state)
    }

    private fun openDetails(game: HomeGameUi, state: HomeUiState) {
        actions.setNavigationContext(
            if (isColumns(state)) {
                state.columns.focusedColumnGameIds
            } else {
                state.currentItems.filterIsInstance<HomeRowItem.Game>().map { it.game.id }
            }
        )
        onGameSelect(game.id)
    }

    private fun confirmColumn(state: HomeUiState) {
        when (val item = state.focusedItem) {
            is HomeRowItem.Game -> pressGame(item.game, GamePress.CONFIRM, state)
            is HomeRowItem.Media -> actions.confirmFocusedMedia()
            is HomeRowItem.ViewAll, is HomeRowItem.Section -> Unit
            null -> if (state.serverState == ServerState.ONLINE) actions.syncFromRomm()
        }
    }

    private fun columnsBack(): InputResult = when {
        actions.resetColumnsFocus() -> InputResult.handled(SoundType.SECTION_CHANGE)
        else -> backFromStart()
    }

    private fun confirmCustomGridCell() {
        val state = actions.uiState.value
        if (state.customGrid.isOnAddPage) {
            actions.confirmAddPage()
            return
        }
        if (actions.engageFocusedTile()) return
        val tile = state.customGrid.focusedTile
        if (tile != null && tile.target is com.nendo.argosy.domain.model.HomeTileTargetRef.Folder) {
            actions.openFolder(tile)
            return
        }
        if (!activateTile(tile, state)) actions.openTilePicker()
    }

    private fun activateTile(
        tile: com.nendo.argosy.domain.model.HomeTile?,
        state: HomeUiState
    ): Boolean {
        if (tile == null) return false
        when (val target = tile.target) {
            is com.nendo.argosy.domain.model.HomeTileTargetRef.Game ->
                activateTileGame(target.gameId, state)
            is com.nendo.argosy.domain.model.HomeTileTargetRef.App ->
                actions.launchTileApp(target.packageName)
            is com.nendo.argosy.domain.model.HomeTileTargetRef.Collection ->
                if (target.focusGameId != null) {
                    activateTileGame(target.focusGameId, state)
                } else {
                    actions.openTileCollection(target.collectionId)
                }
            is com.nendo.argosy.domain.model.HomeTileTargetRef.Media ->
                actions.playTileMedia(target.itemId)
            is com.nendo.argosy.domain.model.HomeTileTargetRef.Feature -> confirmFeatureTile(tile.id, target, state)
            else -> return false
        }
        return true
    }

    /**
     * Input for an open folder. It takes every button, so nothing reaches the grid behind it: the
     * d-pad moves within the folder, confirm acts on the member as the grid would, the context
     * button returns a member to the grid, and back closes the folder onto its tile. In edit mode the
     * d-pad, confirm, back, the context button, the triggers and menu go to the editor instead.
     */
    val folderOverlayInput: InputHandler = object : InputHandler {
        override fun onUp(): InputResult = folderMove(GridDirection2D.UP)
        override fun onDown(): InputResult = folderMove(GridDirection2D.DOWN)
        override fun onLeft(): InputResult = folderMove(GridDirection2D.LEFT)
        override fun onRight(): InputResult = folderMove(GridDirection2D.RIGHT)

        override fun onConfirm(): InputResult {
            if (folderEditing()) return actions.editorConfirm().result()
            val state = actions.uiState.value
            val member = state.customGrid.focusedFolderMember ?: return InputResult.handled(SoundType.BOUNDARY)
            return if (activateTile(member, state)) {
                InputResult.HANDLED
            } else {
                InputResult.handled(SoundType.BOUNDARY)
            }
        }

        override fun onBack(): InputResult {
            if (folderEditing()) return actions.editorBack().result()
            actions.closeFolder()
            return InputResult.handled(SoundType.CLOSE_MODAL)
        }

        override fun onContextMenu(): InputResult = when {
            folderEditing() -> actions.editorToggleStrip().result()
            actions.removeFocusedFolderMember() -> InputResult.HANDLED
            else -> InputResult.handled(SoundType.BOUNDARY)
        }

        override fun onMenu(): InputResult {
            if (!folderEditing()) return InputResult.HANDLED
            if (actions.uiState.value.customGrid.editor?.solo != null) return InputResult.handled(SoundType.SILENT)
            actions.exitEditMode()
            return InputResult.handled(SoundType.CLOSE_MODAL)
        }

        override fun onPrevTrigger(): InputResult = folderLevel(-1)
        override fun onNextTrigger(): InputResult = folderLevel(1)
        override fun onSecondaryAction(): InputResult = InputResult.HANDLED
        override fun onPrevSection(): InputResult = InputResult.HANDLED
        override fun onNextSection(): InputResult = InputResult.HANDLED
        override fun onSelect(): InputResult = InputResult.HANDLED
        override fun onLongSelect(): InputResult = InputResult.HANDLED
        override fun onLeftStickClick(): InputResult = InputResult.HANDLED
        override fun onRightStickClick(): InputResult = InputResult.HANDLED
        override fun onLongConfirm(): InputResult = InputResult.HANDLED
    }

    private fun folderEditing(): Boolean = actions.uiState.value.customGrid.isEditMode

    private fun folderMove(direction: GridDirection2D): InputResult = when {
        folderEditing() -> actions.editorMove(direction).result()
        actions.moveFolderFocus(direction) -> InputResult.HANDLED
        else -> InputResult.handled(SoundType.BOUNDARY)
    }

    private fun folderLevel(delta: Int): InputResult =
        if (folderEditing()) actions.editorStepLevel(delta).result() else InputResult.HANDLED

    private fun activateTileGame(gameId: Long, state: HomeUiState) {
        runGameAction(buttonAction(GamePress.CONFIRM), gameId, play = { playTileGame(gameId, state) }) {
            onGameSelect(gameId)
        }
    }

    private fun playTileGame(gameId: Long, state: HomeUiState) {
        val game = state.tileGames[gameId]
        if (game != null) actions.activateExactGame(game) else actions.launchGame(gameId)
    }

    private fun holdCustomGridGame(state: HomeUiState, press: GamePress): InputResult? {
        val grid = state.customGrid
        if (grid.engagedTileId != null && !grid.engagedLibraryStack) return null
        val gameId = if (grid.engagedLibraryStack) engagedStackGameId(state) else state.focusedGame?.id
        if (gameId == null) return null
        val action = buttonAction(press)
        if (action == GameButtonAction.OPTIONS && grid.engagedTileId != null) return null
        return runGameAction(action, gameId, play = { playTileGame(gameId, state) }) {
            onGameSelect(gameId)
        }
    }

    private fun confirmFeatureTile(
        tileId: Long,
        target: com.nendo.argosy.domain.model.HomeTileTargetRef.Feature,
        state: HomeUiState
    ) {
        when (target.kind) {
            com.nendo.argosy.domain.model.FeatureTileKind.RANDOM_GAME -> {
                val picked = target.pickedGameId
                if (picked != null) activateTileGame(picked, state) else actions.rerollRandomTile()
            }
            com.nendo.argosy.domain.model.FeatureTileKind.CONTINUE -> {
                state.continueGameId?.let { activateTileGame(it, state) }
            }
            com.nendo.argosy.domain.model.FeatureTileKind.RA_SUMMARY -> confirmRaTile(tileId, state)
            com.nendo.argosy.domain.model.FeatureTileKind.LIBRARY_LINK ->
                actions.openTileLibraryLink(
                    target.libraryLink
                        ?: com.nendo.argosy.domain.model.LibraryLinkFilters()
                )
        }
    }

    private fun confirmRaTile(tileId: Long, state: HomeUiState) {
        when (val content = state.raTileSummaries[tileId]) {
            null -> actions.openRaSignIn()
            is com.nendo.argosy.domain.model.RaTileContent.TrackedGame ->
                activateTileGame(content.gameId, state)
            is com.nendo.argosy.domain.model.RaTileContent.Account ->
                content.achievementsTarget?.let(actions::openGameAchievements)
                    ?: actions.navigateToLibrary(null, null)
        }
    }

    private fun openFocusedRaAchievements(state: HomeUiState): Boolean {
        val tileId = state.customGrid.focusedTile?.id ?: return false
        val target = state.raTileSummaries[tileId]?.achievementsTarget ?: return false
        actions.openGameAchievements(target)
        return true
    }

    private fun confirmEngagedLibraryStack(state: HomeUiState): Boolean {
        val grid = state.customGrid
        if (!grid.engagedLibraryStack) return false
        val gameId = engagedStackGameId(state)
        if (gameId != null) {
            activateTileGame(gameId, state)
            return true
        }
        if (!openStackList(state)) actions.disengageTile()
        return true
    }

    private fun engagedStackGameId(state: HomeUiState): Long? {
        val grid = state.customGrid
        val index = grid.engagedLibraryStackGameIndex ?: return null
        val tileId = grid.engagedTileId ?: return null
        return state.tileStacks[tileId]?.getOrNull(index)
    }

    private fun customPageTurn(delta: Int): InputResult {
        if (actions.uiState.value.customGrid.isScrolling) return InputResult.handled(SoundType.BOUNDARY)
        actions.turnCustomGridPage(delta)
        return InputResult.handled(SoundType.SECTION_CHANGE)
    }

    private fun customMove(direction: GridDirection2D): InputResult {
        val moved = actions.moveCustomGridFocus(direction)
        if (!moved && direction == GridDirection2D.DOWN && actions.focusAppBar()) {
            return InputResult.handled(SoundType.SECTION_CHANGE)
        }
        return if (moved) InputResult.HANDLED else InputResult.handled(SoundType.BOUNDARY)
    }

    private fun gamesMove(direction: GamesViewDirection): InputResult {
        val sideways = direction == GamesViewDirection.LEFT || direction == GamesViewDirection.RIGHT
        if (sideways && actions.uiState.value.gamesFocus.region == GamesViewRegion.SWITCHER) {
            if (direction == GamesViewDirection.LEFT) actions.previousRow() else actions.nextRow()
            return InputResult.handled(SoundType.SECTION_CHANGE)
        }
        return when {
            actions.moveGames(direction) -> InputResult.HANDLED
            direction == GamesViewDirection.DOWN && actions.focusAppBar() ->
                InputResult.handled(SoundType.SECTION_CHANGE)
            else -> InputResult.handled(SoundType.BOUNDARY)
        }
    }

    private fun onGamesChrome(state: HomeUiState): Boolean = isGrid(state) && !state.gamesFocus.onGames

    private fun confirmGamesChrome(): InputResult = when (actions.confirmGames()) {
        GamesViewConfirm.SWITCHER -> {
            actions.nextRow()
            InputResult.handled(SoundType.SECTION_CHANGE)
        }
        GamesViewConfirm.GAME,
        GamesViewConfirm.SEARCH,
        GamesViewConfirm.FILTER,
        GamesViewConfirm.ACTION,
        GamesViewConfirm.VIEW,
        GamesViewConfirm.CONSUMED -> InputResult.HANDLED
    }

    private fun gamesGroupJump(delta: Int): InputResult =
        if (actions.jumpGamesGroup(delta)) {
            InputResult.handled(SoundType.SECTION_CHANGE)
        } else {
            InputResult.handled(SoundType.BOUNDARY)
        }

    override fun onConfirm(): InputResult {
        if (actions.uiState.value.appBarMenu != null) {
            actions.confirmAppBarAppMenu()
            return InputResult.handled(SoundType.SELECT)
        }
        focusPicker?.let {
            it.confirmFocusPicker()
            return InputResult.handled(SoundType.SELECT)
        }
        val state = actions.uiState.value
        if (restoredTakeover()) {
            confirmColumn(state)
            return InputResult.HANDLED
        }
        if (state.appBarFocused) {
            actions.activateAppBarSlot()
            return InputResult.handled(SoundType.SELECT)
        }
        if (state.customGrid.engagedTileId != null) {
            if (confirmEngagedLibraryStack(state)) return InputResult.HANDLED
            actions.toggleEngagedPlayback()
            return InputResult.HANDLED
        }
        if (state.customGrid.pendingAdd != null) {
            if (state.customGrid.pendingAddFocusIndex == 0) {
                actions.confirmPendingTileAdd()
            } else {
                actions.dismissPendingTileAdd()
            }
            return InputResult.HANDLED
        }
        val notice = state.customGrid.mediaTileNotice
        if (notice != null) {
            if (notice.buttonIndex == 0) {
                actions.dismissMediaTileNotice()
            } else {
                actions.confirmMediaTileNotice()
            }
            return InputResult.HANDLED
        }
        when {
            state.customGrid.isMediaSetupOpen -> actions.confirmMediaTileSetup()
            state.showTilePicker -> Unit
            state.customGrid.showMenu -> actions.confirmTileMenu()
            inEditor(state) -> return actions.editorConfirm().result()
            state.showAddToCollectionModal -> actions.confirmCollectionSelection()
            state.showGameMenu -> Unit
            isCustomGrid(state) -> confirmCustomGridCell()
            isColumns(state) -> confirmColumn(state)
            onCarouselSections(state) -> {
                actions.setCarouselRow(CarouselFocusRow.COVERS)
                return InputResult.handled(SoundType.SECTION_CHANGE)
            }
            onGamesChrome(state) -> return confirmGamesChrome()
            else -> {
                when (val item = state.focusedItem) {
                    is HomeRowItem.Game -> pressGame(item.game, GamePress.CONFIRM, state)
                    is HomeRowItem.Media -> actions.confirmFocusedMedia()
                    is HomeRowItem.ViewAll -> actions.navigateToLibrary(item.platformId, item.sourceFilter)
                    is HomeRowItem.Section -> {
                        actions.openOverviewCard(item.row)
                        return InputResult.handled(SoundType.SECTION_CHANGE)
                    }
                    null -> when {
                        state.isMediaRow -> actions.refreshMediaRails()
                        state.currentRow is HomeRow.PinnedRegular ||
                            state.currentRow is HomeRow.PinnedVirtual -> Unit
                        state.serverState == ServerState.ONLINE -> actions.syncFromRomm()
                        else -> Unit
                    }
                }
            }
        }
        return InputResult.HANDLED
    }

    override fun onBack(): InputResult {
        if (actions.uiState.value.appBarMenu != null) {
            actions.dismissAppBarAppMenu()
            return InputResult.handled(SoundType.CLOSE_MODAL)
        }
        focusPicker?.let {
            it.closeFocusPicker()
            return InputResult.handled(SoundType.CLOSE_MODAL)
        }
        if (restoredTakeover()) return InputResult.HANDLED
        val state = actions.uiState.value
        if (state.appBarFocused) {
            actions.releaseAppBar()
            return InputResult.handled(SoundType.SECTION_CHANGE)
        }
        if (actions.disengageTile()) return InputResult.handled(SoundType.CLOSE_MODAL)
        if (state.customGrid.pendingAdd != null) {
            actions.dismissPendingTileAdd()
            return InputResult.HANDLED
        }
        if (state.customGrid.mediaTileNotice != null) {
            actions.dismissMediaTileNotice()
            return InputResult.handled(SoundType.CLOSE_MODAL)
        }
        if (state.customGrid.isMediaSetupOpen) {
            actions.backFromMediaTileSetup()
            return InputResult.handled(SoundType.CLOSE_MODAL)
        }
        if (state.showTilePicker) return InputResult.HANDLED
        if (state.customGrid.showMenu) {
            actions.closeTileMenu()
            return InputResult.handled(SoundType.CLOSE_MODAL)
        }
        if (inEditor(state)) return actions.editorBack().result()
        if (state.showAddToCollectionModal) {
            actions.dismissAddToCollectionModal()
            return InputResult.HANDLED
        }
        if (state.showGameMenu) {
            actions.toggleGameMenu()
            return InputResult.HANDLED
        }
        if (onCarouselSections(state)) {
            actions.setCarouselRow(CarouselFocusRow.COVERS)
            return InputResult.handled(SoundType.SECTION_CHANGE)
        }
        if (isGrid(state) && actions.backGames()) return InputResult.HANDLED
        if (isCustomGrid(state)) return backFromStart()
        if (actions.returnToOverview()) return InputResult.handled(SoundType.SECTION_CHANGE)
        if (actions.focusAppBar()) {
            return InputResult.handled(SoundType.SECTION_CHANGE)
        }
        if (isColumns(state)) return columnsBack()
        if (actions.scrollToFirst()) {
            return InputResult.HANDLED
        }
        if (actions.returnToFirstRow()) {
            return InputResult.handled(SoundType.SECTION_CHANGE)
        }
        return backFromStart()
    }

    private fun backFromStart(): InputResult {
        val secondScreenUp = actions.rowsFollowTriggers()
        when {
            !isDefaultView -> onNavigateToDefault()
            secondScreenUp -> return InputResult.UNHANDLED
            else -> onDrawerToggle()
        }
        return InputResult.HANDLED
    }

    override fun onMenu(): InputResult {
        if (appOverlayOpen()) return InputResult.HANDLED
        if (restoredTakeover()) return InputResult.HANDLED
        val state = actions.uiState.value
        if (state.customGrid.mediaSetup != null || state.showTilePicker) return InputResult.HANDLED
        if (state.showAddToCollectionModal) {
            actions.dismissAddToCollectionModal()
            return InputResult.UNHANDLED
        }
        if (state.showGameMenu) {
            actions.toggleGameMenu()
            return InputResult.UNHANDLED
        }
        if (inEditor(state) && !editorBlocked(state)) {
            if (state.customGrid.editor?.solo != null) return InputResult.handled(SoundType.SILENT)
            actions.exitEditMode()
            return InputResult.handled(SoundType.CLOSE_MODAL)
        }
        onDrawerToggle()
        return InputResult.HANDLED
    }

    /**
     * Opens the focused game's menu, or swaps the display roles when Select is the swap gesture.
     * With no Home overlay open, that action waits out the double-tap window and a second press
     * inside it opens last month's recap.
     */
    override fun onSelect(): InputResult {
        if (selectHeldByOverlay()) return InputResult.HANDLED
        if (restoredTakeover()) return InputResult.HANDLED
        if (homeOverlayOpen(actions.uiState.value)) return singleSelect()
        actions.pressSelect(onSingle = { deferredSelect() })
        return InputResult.HANDLED
    }

    private fun singleSelect(): InputResult {
        val state = actions.uiState.value
        if (com.nendo.argosy.ui.dualscreen.selectSwapsRoles()) return InputResult.UNHANDLED
        if (state.appBarFocused) return InputResult.HANDLED
        if (isCustomGrid(state)) {
            val gridBusy = state.customGrid.isEditMode || gridOverlayOpen(state)
            if (gridBusy || state.focusedGame == null) return InputResult.UNHANDLED
            return pressFocusedGame(GamePress.SELECT) ?: InputResult.UNHANDLED
        }
        if (onCarouselSections(state) || onGamesChrome(state)) return InputResult.HANDLED
        if (focusedIsMedia(state)) {
            actions.openMediaMenu()
            return InputResult.handled(SoundType.OPEN_MODAL)
        }
        if (state.isMediaRow) return InputResult.HANDLED
        return pressFocusedGame(GamePress.SELECT) ?: InputResult.HANDLED
    }

    private fun deferredSelect() {
        if (selectHeldByOverlay()) return
        if (com.nendo.argosy.ui.dualscreen.selectSwapsRoles()) {
            com.nendo.argosy.DualScreenManagerHolder.instance?.swapRoles()
            return
        }
        singleSelect()
    }

    private fun homeOverlayOpen(state: HomeUiState): Boolean =
        state.showGameMenu ||
            state.showTilePicker ||
            state.customGrid.isEditMode ||
            state.customGrid.isMediaSetupOpen ||
            gridOverlayOpen(state)

    override fun onLongSelect(): InputResult =
        if (selectHeldByOverlay() || restoredTakeover()) InputResult.HANDLED else InputResult.UNHANDLED

    override fun onLeftStickClick(): InputResult = takeoverOnly()

    override fun onRightStickClick(): InputResult = takeoverOnly()

    override fun onRightStickUp(): InputResult = takeoverOnly()

    override fun onRightStickDown(): InputResult = takeoverOnly()

    override fun onRightStickLeft(): InputResult = takeoverOnly()

    override fun onRightStickRight(): InputResult = takeoverOnly()

    private fun takeoverOnly(): InputResult =
        if (restoredTakeover()) InputResult.HANDLED else InputResult.UNHANDLED

    private fun selectHeldByOverlay(): Boolean {
        if (appOverlayOpen()) return true
        val state = actions.uiState.value
        return state.showAddToCollectionModal ||
            state.customGrid.mediaSetup != null ||
            state.showTilePicker ||
            state.customGrid.engagedTileId != null
    }

    /**
     * Whether the thing under the cursor is a title rather than a game. Read off the item, not off
     * the row: the Favorites row carries both, so a row-level answer would give the wrong buttons to
     * half of it.
     */
    private fun focusedIsMedia(state: HomeUiState): Boolean =
        state.focusedItem is HomeRowItem.Media

    /**
     * A held confirm. On a game a pad's hold runs the action Confirm is not set to and a remote's
     * opens Options; on the dock it opens the app menu, on a grid cell with no game the tile menu,
     * and on a film or show its Options.
     */
    override fun onLongConfirm(): InputResult = holdConfirm(holdPress(confirmSource()))

    /**
     * Touch's long press on the focused item: Options on a game, and what a held confirm does on
     * anything else.
     */
    fun onTouchLongPress(): InputResult = holdConfirm(GamePress.TOUCH_LONG_PRESS)

    private fun holdConfirm(press: GamePress): InputResult {
        val state = actions.uiState.value
        if (state.appBarMenu != null) return InputResult.HANDLED
        if (restoredTakeover()) return InputResult.HANDLED
        if (state.showGameMenu || state.showAddToCollectionModal) return InputResult.HANDLED
        if (state.appBarFocused) {
            return if (actions.openDockAppMenu()) {
                InputResult.handled(SoundType.OPEN_MODAL)
            } else {
                InputResult.handled(SoundType.BOUNDARY)
            }
        }
        if (isCustomGrid(state)) {
            if (state.customGrid.mediaSetup != null || state.showTilePicker) return InputResult.HANDLED
            if (state.customGrid.showMenu) return InputResult.UNHANDLED
            if (state.customGrid.isEditMode) {
                if (gridOverlayOpen(state)) return InputResult.handled(SoundType.SILENT)
                return actions.editorLongConfirm().result()
            }
            holdCustomGridGame(state, press)?.let { return it }
            actions.holdGridCell()
            return InputResult.handled(SoundType.OPEN_MODAL)
        }
        if (onCarouselSections(state) || onGamesChrome(state)) return InputResult.HANDLED
        if (state.isOverview) return editSections()
        if (!focusedIsMedia(state)) {
            val game = state.focusedGame ?: return InputResult.UNHANDLED
            return pressGame(game, press, state)
        }
        actions.openMediaMenu()
        return InputResult.handled(SoundType.OPEN_MODAL)
    }

    /**
     * Glyph Y. On a game it runs the player's Y binding, and on a film or show it opens Details; on
     * a grid tile it advances a queue, re-rolls a pick or opens a tracked game's achievements.
     */
    override fun onSecondaryAction(): InputResult = faceButton(GamePress.Y)

    override fun onLongSecondaryAction(): InputResult = faceButton(GamePress.HOLD_Y)

    override fun onContextMenu(): InputResult = faceButton(GamePress.X)

    override fun onLongContextMenu(): InputResult = faceButton(GamePress.HOLD_X)

    override fun armsHold(event: com.nendo.argosy.ui.input.GamepadEvent): Boolean {
        val state = actions.uiState.value
        if (state.appBarFocused || inEditor(state) || focusedIsMedia(state)) return false
        if (state.focusedGame == null) return false
        return armsFaceHold(gameButtons(), GameButtonView.HOME, event)
    }

    private fun editSections(): InputResult {
        actions.editSections()
        return InputResult.handled(SoundType.OPEN_MODAL)
    }

    private fun faceButton(press: GamePress): InputResult = when (press) {
        GamePress.Y, GamePress.HOLD_Y -> topFaceButton(press)
        else -> leftFaceButton(press)
    }

    private fun topFaceButton(press: GamePress): InputResult {
        if (appOverlayOpen()) return InputResult.HANDLED
        if (restoredTakeover()) return InputResult.HANDLED
        val state = actions.uiState.value
        if (state.appBarFocused) return InputResult.HANDLED
        if (state.showGameMenu || state.showAddToCollectionModal) return InputResult.HANDLED
        if (state.customGrid.mediaSetup != null || state.showTilePicker) return InputResult.HANDLED
        if (onOverviewCards(state) && focusPicker == null) return editSections()
        if (inEditor(state)) {
            if (gridOverlayOpen(state)) return InputResult.HANDLED
            return actions.editorCycleLook().result()
        }
        if (isCustomGrid(state) && press == GamePress.Y) {
            if (openStackList(state)) return InputResult.HANDLED
            val collection = state.customGrid.focusedCollection
            if (collection?.focusGameId != null) {
                actions.advanceFocusGame()
                return InputResult.HANDLED
            }
            val feature = state.customGrid.focusedTile?.target
                as? com.nendo.argosy.domain.model.HomeTileTargetRef.Feature
            if (feature?.kind == com.nendo.argosy.domain.model.FeatureTileKind.RANDOM_GAME) {
                actions.rerollRandomTile()
                return InputResult.handled(SoundType.TOGGLE)
            }
            if (state.customGrid.opensRaAchievementsOnSecondary && openFocusedRaAchievements(state)) {
                return InputResult.HANDLED
            }
        }
        if (!gridOverlayOpen(state)) boundGamePress(press)?.let { return it }
        if (press == GamePress.HOLD_Y) return InputResult.handled(SoundType.BOUNDARY)
        if (state.focusedMedia == null || gridOverlayOpen(state) || state.customGrid.engagedTileId != null) {
            return InputResult.UNHANDLED
        }
        actions.openFocusedMediaDetail()
        return InputResult.HANDLED
    }

    override fun onPrevTrigger(): InputResult = trigger(-1)

    override fun onNextTrigger(): InputResult = trigger(1)

    override fun onPrevSection(): InputResult = bumper(-1)

    override fun onNextSection(): InputResult = bumper(1)

    private fun trigger(delta: Int): InputResult {
        if (restoredTakeover()) return InputResult.HANDLED
        editorShoulder(delta, isTrigger = true)?.let { return it }
        if (isColumns(actions.uiState.value)) return InputResult.HANDLED
        val movesRows = actions.rowsFollowTriggers() || actions.quickNavigation()
        return shiftRowOrPage(delta, movesRows = movesRows)
    }

    private fun bumper(delta: Int): InputResult {
        if (restoredTakeover()) return InputResult.HANDLED
        val state = actions.uiState.value
        if (!appOverlayOpen() && focusPicker == null && state.customGrid.engagedLibraryStack) {
            val jumped = actions.jumpLibraryStack(delta)
            return if (jumped) InputResult.HANDLED else InputResult.handled(SoundType.BOUNDARY)
        }
        editorShoulder(delta, isTrigger = false)?.let { return it }
        return if ((actions.rowsFollowTriggers() && !isColumns(state)) || actions.quickNavigation()) {
            bumperInModal(delta)
        } else {
            shiftRowOrPage(delta, movesRows = true)
        }
    }

    private fun shiftRowOrPage(delta: Int, movesRows: Boolean): InputResult {
        if (appOverlayOpen()) return InputResult.handled(SoundType.BOUNDARY)
        val state = actions.uiState.value
        if (state.showAddToCollectionModal || state.showGameMenu) return InputResult.HANDLED
        if (state.customGrid.mediaSetup != null || state.showTilePicker) return InputResult.HANDLED
        if (gridOverlayOpen(state)) return InputResult.HANDLED
        if (!movesRows) return if (isGrid(state)) gamesGroupJump(delta) else InputResult.UNHANDLED
        if (isCustomGrid(state)) return customPageTurn(delta)
        if (isColumns(state)) return columnsRunJump(delta)
        if (delta < 0) actions.previousRow() else actions.nextRow()
        return InputResult.handled(SoundType.SECTION_CHANGE)
    }

    private fun bumperInModal(delta: Int): InputResult {
        if (appOverlayOpen()) return InputResult.handled(SoundType.BOUNDARY)
        val state = actions.uiState.value
        if (state.showAddToCollectionModal || state.showGameMenu) return InputResult.HANDLED
        if (state.customGrid.mediaSetup != null || state.showTilePicker) return InputResult.HANDLED
        if (gridOverlayOpen(state)) return InputResult.HANDLED
        if (state.customGrid.isEditMode || state.customGrid.engagedTileId != null) return InputResult.HANDLED
        return InputResult.UNHANDLED
    }

    private fun gridOverlayOpen(state: HomeUiState): Boolean =
        focusPicker != null ||
            state.customGrid.showMenu ||
            state.customGrid.pendingAdd != null ||
            state.customGrid.mediaTileNotice != null

    private fun boundGamePress(press: GamePress): InputResult? =
        if (buttonAction(press) == GameButtonAction.NOTHING) null else pressFocusedGame(press)

    private fun leftFaceButton(press: GamePress): InputResult {
        if (appOverlayOpen()) return InputResult.HANDLED
        if (restoredTakeover()) return InputResult.HANDLED
        val state = actions.uiState.value
        if (state.appBarFocused) return InputResult.HANDLED
        if (state.showGameMenu || state.showAddToCollectionModal) return InputResult.HANDLED
        if (state.customGrid.mediaSetup == null && !state.showTilePicker && !inEditor(state) && !gridOverlayOpen(state)) {
            boundGamePress(press)?.let { return it }
        }
        if (press == GamePress.HOLD_X) return InputResult.handled(SoundType.BOUNDARY)
        if (onOverviewCards(state) && focusPicker == null) {
            val card = state.focusedItem as? HomeRowItem.Section ?: return InputResult.handled(SoundType.BOUNDARY)
            actions.openCardArt(card.section)
            return InputResult.handled(SoundType.OPEN_MODAL)
        }
        if (state.customGrid.engagedLibraryStack) return InputResult.handled(SoundType.BOUNDARY)
        if (state.customGrid.engagedTileId != null) {
            actions.openEngagedFullscreen()
            return InputResult.HANDLED
        }
        if (state.customGrid.mediaSetup != null || state.showTilePicker) return InputResult.HANDLED
        if (inEditor(state)) {
            if (gridOverlayOpen(state)) return InputResult.HANDLED
            return actions.editorToggleStrip().result()
        }
        if (state.focusedMedia != null) return InputResult.handled(SoundType.BOUNDARY)
        return InputResult.UNHANDLED
    }
}
