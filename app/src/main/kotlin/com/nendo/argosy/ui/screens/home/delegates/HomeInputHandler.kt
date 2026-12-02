package com.nendo.argosy.ui.screens.home.delegates

import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.domain.model.GridDirection2D
import com.nendo.argosy.domain.model.HomeLayoutKind
import com.nendo.argosy.ui.common.GridDirection
import com.nendo.argosy.ui.common.browseGameId
import com.nendo.argosy.ui.components.AutoGridMove
import com.nendo.argosy.ui.components.EditorLevel
import com.nendo.argosy.ui.home.grid.EditorPress
import com.nendo.argosy.ui.screens.home.HomeRow
import com.nendo.argosy.ui.screens.home.HomeGameUi
import com.nendo.argosy.ui.screens.home.HomeRowItem
import com.nendo.argosy.ui.screens.home.HomeUiState
import kotlinx.coroutines.flow.StateFlow

interface HomeInputActions {
    val uiState: StateFlow<HomeUiState>
    fun quickNavigation(): Boolean
    fun moveCollectionFocusUp()
    fun moveCollectionFocusDown()
    fun confirmCollectionSelection()
    fun dismissAddToCollectionModal()
    fun moveGameMenuFocus(delta: Int)
    fun toggleGameMenu()
    fun confirmGameMenuSelection(onGameSelect: (Long) -> Unit)
    fun previousRow()
    fun nextRow()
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
    fun moveGridFocus(direction: GridDirection): AutoGridMove
    fun moveColumn(delta: Int): Boolean
    fun stepColumnGame(delta: Int): Boolean
    fun jumpColumnRun(direction: Int): Boolean
    fun resetColumnsFocus(): Boolean
    fun moveCustomGridFocus(direction: com.nendo.argosy.domain.model.GridDirection2D): Boolean
    fun turnCustomGridPage(delta: Int): Boolean

    /**
     * Turns on the custom grid's edit mode at [level], from hold-confirm, the drawer or Settings.
     */
    fun enterEditMode(level: EditorLevel)
    fun exitEditMode()

    /**
     * Hold-confirm on a grid cell: opens the screen menu when the focused tile can launch on another
     * screen, and enters edit mode when it cannot.
     */
    fun holdGridCell()
    fun editorMove(direction: com.nendo.argosy.domain.model.GridDirection2D): EditorPress
    fun editorConfirm(): EditorPress
    fun editorBack(): EditorPress
    fun editorToggleStrip(): EditorPress
    fun editorStepLevel(delta: Int): EditorPress
    fun editorStepWidth(delta: Int): EditorPress
    fun editorStepHeight(delta: Int): EditorPress
    fun editorCycleLook(): EditorPress
    fun advanceFocusGame()
    fun rerollRandomTile()
    fun movePageChooserFocus(delta: Int)
    fun confirmPageChooser()
    fun backOutOfPageChooser()
    fun closeTileMenu()
    fun moveTileMenuFocus(delta: Int)
    fun confirmTileMenu()
    fun confirmAddPage()
    fun openTilePicker()
    fun closeTilePicker()
    fun openFolder(tile: com.nendo.argosy.domain.model.HomeTile)
    fun closeFolder(): Boolean
    fun moveFolderFocus(direction: com.nendo.argosy.domain.model.GridDirection2D): Boolean
    fun removeFocusedFolderMember(): Boolean
    fun moveFolderChooserFocus(delta: Int)
    fun confirmFolderChooser()
    fun closeFolderChooser()
    fun closeFolderAppearance(): Boolean
    fun moveFolderAppearanceFocus(delta: Int)
    fun cycleFolderAppearance(delta: Int): Boolean
    fun confirmFolderAppearance(): Boolean

    /**
     * Steps the media tab out of a library. False when it is already at the library list, which is
     * how back knows to close the picker instead.
     */
    fun backOutOfPickerLibrary(): Boolean
    fun openTilePickerSearch()
    fun cycleTilePickerCategory(delta: Int)

    fun jumpTilePickerLetter(forward: Boolean)

    fun engageFocusedTile(): Boolean

    fun disengageTile(): Boolean

    fun toggleEngagedPlayback()

    fun seekEngagedTile(forward: Boolean)

    /**
     * Moves an engaged RetroAchievements tile's cursor. False when the engaged tile is not one,
     * which is how the caller knows to seek a playing tile instead.
     */
    fun stepEngagedTile(delta: Int): Boolean

    /**
     * Moves an engaged library link stack one card. False at either end, where it stops without
     * wrapping.
     */
    fun stepLibraryStack(delta: Int): Boolean

    fun browseFocusedRaTile(): Boolean

    fun engageRaTileAt(index: Int): Boolean

    fun openRaSignIn()

    fun openEngagedFullscreen()
    fun launchTileApp(packageName: String)
    fun openTileCollection(collectionId: Long)
    fun openTileLibraryLink(filters: com.nendo.argosy.domain.model.LibraryLinkFilters)
    fun playTileMedia(itemId: String)
    fun confirmPendingTileAdd()
    fun dismissPendingTileAdd()
    fun movePendingTileAddFocus(delta: Int)
    fun moveTilePickerFocus(delta: Int)
    fun confirmTilePickerSelection()
    fun moveMediaTileSetupFocus(delta: Int)
    fun moveMediaTileSetupSideways(towardsEnd: Boolean)
    fun confirmMediaTileSetup()
    fun backFromMediaTileSetup()
    fun moveFeatureTileSetupFocus(delta: Int)
    fun confirmFeatureTileSetup()
    fun backFromFeatureTileSetup()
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
    fun toggleFavorite(gameId: Long)
    fun unfavoriteMedia(itemId: String)
    fun setNavigationContext(gameIds: List<Long>)
    fun scrollToFirst(): Boolean
    fun navigateToContinuePlaying(): Boolean
    fun syncFromRomm()
    fun playFocusedMedia(startOver: Boolean = false)
    fun confirmFocusedMedia()
    fun openMediaResumePrompt(): Boolean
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
}

class HomeInputHandler(
    private val actions: HomeInputActions,
    private val isDefaultView: Boolean,
    private val onGameSelect: (Long) -> Unit,
    private val onNavigateToDefault: () -> Unit,
    private val onDrawerToggle: () -> Unit,
    private val onScrollOverflow: ((direction: Int) -> Boolean)? = null,
    private val dockIsRtl: Boolean = false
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
        if (state.customGrid.engagedTileId != null) return InputResult.handled(SoundType.BOUNDARY)
        if (state.customGrid.mediaTileNotice != null) return InputResult.HANDLED
        if (state.customGrid.isMediaSetupOpen) {
            actions.moveMediaTileSetupFocus(-1)
            return InputResult.HANDLED
        }
        if (state.customGrid.isFeatureSetupOpen) {
            actions.moveFeatureTileSetupFocus(-1)
            return InputResult.HANDLED
        }
        if (state.customGrid.pageChooser != null) {
            actions.movePageChooserFocus(-1)
            return InputResult.HANDLED
        }
        if (state.customGrid.showMenu) {
            actions.moveTileMenuFocus(-1)
            return InputResult.HANDLED
        }
        return when {
            state.showAddToCollectionModal -> {
                actions.moveCollectionFocusUp()
                InputResult.HANDLED
            }
            state.showGameMenu -> {
                actions.moveGameMenuFocus(-1)
                InputResult.HANDLED
            }
            state.showTilePicker -> {
                actions.moveTilePickerFocus(-1)
                InputResult.HANDLED
            }
            inEditor(state) -> actions.editorMove(GridDirection2D.UP).result()
            isCustomGrid(state) -> customMove(GridDirection2D.UP)
            isGrid(state) -> gridMove(GridDirection.UP)
            isColumns(state) -> columnsStep(-1)
            else -> {
                if (onScrollOverflow?.invoke(-1) == true) return InputResult.HANDLED
                if (actions.appBarIsDrawn()) return InputResult.handled(SoundType.BOUNDARY)
                actions.previousRow()
                InputResult.handled(SoundType.SECTION_CHANGE)
            }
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
        if (state.customGrid.engagedTileId != null) return InputResult.handled(SoundType.BOUNDARY)
        if (state.customGrid.mediaTileNotice != null) return InputResult.HANDLED
        if (state.customGrid.isMediaSetupOpen) {
            actions.moveMediaTileSetupFocus(1)
            return InputResult.HANDLED
        }
        if (state.customGrid.isFeatureSetupOpen) {
            actions.moveFeatureTileSetupFocus(1)
            return InputResult.HANDLED
        }
        if (state.customGrid.pageChooser != null) {
            actions.movePageChooserFocus(1)
            return InputResult.HANDLED
        }
        if (state.customGrid.showMenu) {
            actions.moveTileMenuFocus(1)
            return InputResult.HANDLED
        }
        return when {
            state.showAddToCollectionModal -> {
                actions.moveCollectionFocusDown()
                InputResult.HANDLED
            }
            state.showGameMenu -> {
                actions.moveGameMenuFocus(1)
                InputResult.HANDLED
            }
            state.showTilePicker -> {
                actions.moveTilePickerFocus(1)
                InputResult.HANDLED
            }
            state.appBarFocused -> InputResult.handled(SoundType.BOUNDARY)
            inEditor(state) -> actions.editorMove(GridDirection2D.DOWN).result()
            isCustomGrid(state) -> customMove(GridDirection2D.DOWN)
            isGrid(state) -> gridMove(GridDirection.DOWN)
            isColumns(state) -> columnsStep(1)
            else -> {
                if (onScrollOverflow?.invoke(1) == true) return InputResult.HANDLED
                if (actions.focusAppBar()) {
                    return InputResult.handled(SoundType.SECTION_CHANGE)
                }
                actions.nextRow()
                InputResult.handled(SoundType.SECTION_CHANGE)
            }
        }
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
            if (!actions.stepEngagedTile(-1)) actions.seekEngagedTile(false)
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
        if (state.customGrid.isFeatureSetupOpen) return InputResult.HANDLED
        if (state.showAddToCollectionModal || state.showGameMenu) return InputResult.HANDLED
        if (inEditor(state)) return editorSideways(state, GridDirection2D.LEFT)
        if (isCustomGrid(state)) return customMove(GridDirection2D.LEFT)
        if (isGrid(state)) return gridMove(GridDirection.LEFT)
        if (isColumns(state)) return columnsMove(if (dockIsRtl) 1 else -1)
        val moved = if (railIsReversed(state)) actions.nextGame() else actions.previousGame()
        return if (moved) InputResult.HANDLED else InputResult.UNHANDLED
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
            if (!actions.stepEngagedTile(1)) actions.seekEngagedTile(true)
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
        if (state.customGrid.isFeatureSetupOpen) return InputResult.HANDLED
        if (state.showAddToCollectionModal || state.showGameMenu) return InputResult.HANDLED
        if (inEditor(state)) return editorSideways(state, GridDirection2D.RIGHT)
        if (isCustomGrid(state)) return customMove(GridDirection2D.RIGHT)
        if (isGrid(state)) return gridMove(GridDirection.RIGHT)
        if (isColumns(state)) return columnsMove(if (dockIsRtl) -1 else 1)
        val moved = if (railIsReversed(state)) actions.previousGame() else actions.nextGame()
        return if (moved) InputResult.HANDLED else InputResult.UNHANDLED
    }

    private fun stackStep(delta: Int): InputResult =
        if (actions.stepLibraryStack(delta)) InputResult.HANDLED else InputResult.handled(SoundType.BOUNDARY)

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
            state.customGrid.featureSetup != null ||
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

    private fun confirmColumn(state: HomeUiState) {
        when (val item = state.focusedItem) {
            is HomeRowItem.Game -> actions.activateGame(item.game)
            is HomeRowItem.Media -> actions.confirmFocusedMedia()
            is HomeRowItem.ViewAll -> Unit
            null -> if (state.isRommConfigured) actions.syncFromRomm()
        }
    }

    private fun columnsBack(): InputResult = when {
        actions.resetColumnsFocus() -> InputResult.handled(SoundType.SECTION_CHANGE)
        !isDefaultView -> {
            onNavigateToDefault()
            InputResult.HANDLED
        }
        else -> InputResult.UNHANDLED
    }

    /**
     * The press is always consumed: a curated page's edges are the end of the grid, and there is no
     * neighbouring zone for an unhandled move to fall through to.
     */
    /**
     * Confirm on a curated cell either launches what is there or offers to fill it, so the same
     * button reads as "use this" whether or not the cell holds anything yet.
     */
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
        if (!activateTileTarget(tile?.target, state)) actions.openTilePicker()
    }

    private fun activateTileTarget(
        target: com.nendo.argosy.domain.model.HomeTileTargetRef?,
        state: HomeUiState
    ): Boolean {
        when (target) {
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
            is com.nendo.argosy.domain.model.HomeTileTargetRef.Feature -> confirmFeatureTile(target, state)
            else -> return false
        }
        return true
    }

    /**
     * Input for an open folder. It takes every button, so nothing reaches the grid behind it: the
     * d-pad moves within the folder, confirm acts on the member as the grid would, the context
     * button returns a member to the grid, and back closes the folder onto its tile.
     */
    val folderOverlayInput: InputHandler = object : InputHandler {
        override fun onUp(): InputResult = folderMove(GridDirection2D.UP)
        override fun onDown(): InputResult = folderMove(GridDirection2D.DOWN)
        override fun onLeft(): InputResult = folderMove(GridDirection2D.LEFT)
        override fun onRight(): InputResult = folderMove(GridDirection2D.RIGHT)

        override fun onConfirm(): InputResult {
            val state = actions.uiState.value
            val member = state.customGrid.focusedFolderMember ?: return InputResult.handled(SoundType.BOUNDARY)
            return if (activateTileTarget(member.target, state)) {
                InputResult.HANDLED
            } else {
                InputResult.handled(SoundType.BOUNDARY)
            }
        }

        override fun onBack(): InputResult {
            actions.closeFolder()
            return InputResult.handled(SoundType.CLOSE_MODAL)
        }

        override fun onContextMenu(): InputResult =
            if (actions.removeFocusedFolderMember()) InputResult.HANDLED else InputResult.handled(SoundType.BOUNDARY)

        override fun onMenu(): InputResult = InputResult.HANDLED
        override fun onSecondaryAction(): InputResult = InputResult.HANDLED
        override fun onPrevSection(): InputResult = InputResult.HANDLED
        override fun onNextSection(): InputResult = InputResult.HANDLED
        override fun onPrevTrigger(): InputResult = InputResult.HANDLED
        override fun onNextTrigger(): InputResult = InputResult.HANDLED
        override fun onSelect(): InputResult = InputResult.HANDLED
        override fun onLongSelect(): InputResult = InputResult.HANDLED
        override fun onLeftStickClick(): InputResult = InputResult.HANDLED
        override fun onRightStickClick(): InputResult = InputResult.HANDLED
        override fun onLongConfirm(): InputResult = InputResult.HANDLED
    }

    private fun folderMove(direction: GridDirection2D): InputResult =
        if (actions.moveFolderFocus(direction)) InputResult.HANDLED else InputResult.handled(SoundType.BOUNDARY)

    /**
     * Input for the folder chooser, which lists where the focused tile can be moved.
     */
    val folderChooserInput: InputHandler = object : InputHandler {
        override fun onUp(): InputResult {
            actions.moveFolderChooserFocus(-1)
            return InputResult.HANDLED
        }

        override fun onDown(): InputResult {
            actions.moveFolderChooserFocus(1)
            return InputResult.HANDLED
        }

        override fun onConfirm(): InputResult {
            actions.confirmFolderChooser()
            return InputResult.HANDLED
        }

        override fun onBack(): InputResult {
            actions.closeFolderChooser()
            return InputResult.handled(SoundType.CLOSE_MODAL)
        }

        override fun onLeft(): InputResult = InputResult.HANDLED
        override fun onRight(): InputResult = InputResult.HANDLED
        override fun onMenu(): InputResult = InputResult.HANDLED
        override fun onSecondaryAction(): InputResult = InputResult.HANDLED
        override fun onContextMenu(): InputResult = InputResult.HANDLED
        override fun onPrevSection(): InputResult = InputResult.HANDLED
        override fun onNextSection(): InputResult = InputResult.HANDLED
        override fun onPrevTrigger(): InputResult = InputResult.HANDLED
        override fun onNextTrigger(): InputResult = InputResult.HANDLED
        override fun onSelect(): InputResult = InputResult.HANDLED
        override fun onLongSelect(): InputResult = InputResult.HANDLED
        override fun onLeftStickClick(): InputResult = InputResult.HANDLED
        override fun onRightStickClick(): InputResult = InputResult.HANDLED
        override fun onLongConfirm(): InputResult = InputResult.HANDLED
    }

    /**
     * Input for the folder appearance panel. Up and down move between rows, left and right step the
     * focused row's value, A opens a picture row's chooser or toggles the name, and back closes it.
     */
    val folderAppearanceInput: InputHandler = object : InputHandler {
        override fun onUp(): InputResult {
            actions.moveFolderAppearanceFocus(-1)
            return InputResult.HANDLED
        }

        override fun onDown(): InputResult {
            actions.moveFolderAppearanceFocus(1)
            return InputResult.HANDLED
        }

        override fun onLeft(): InputResult = appearanceStep(-1)
        override fun onRight(): InputResult = appearanceStep(1)

        override fun onConfirm(): InputResult =
            if (actions.confirmFolderAppearance()) {
                InputResult.handled(SoundType.SELECT)
            } else {
                InputResult.handled(SoundType.SILENT)
            }

        override fun onBack(): InputResult {
            actions.closeFolderAppearance()
            return InputResult.handled(SoundType.CLOSE_MODAL)
        }

        override fun onMenu(): InputResult = InputResult.HANDLED
        override fun onSecondaryAction(): InputResult = InputResult.HANDLED
        override fun onContextMenu(): InputResult = InputResult.HANDLED
        override fun onPrevSection(): InputResult = InputResult.HANDLED
        override fun onNextSection(): InputResult = InputResult.HANDLED
        override fun onPrevTrigger(): InputResult = InputResult.HANDLED
        override fun onNextTrigger(): InputResult = InputResult.HANDLED
        override fun onSelect(): InputResult = InputResult.HANDLED
        override fun onLongSelect(): InputResult = InputResult.HANDLED
        override fun onLeftStickClick(): InputResult = InputResult.HANDLED
        override fun onRightStickClick(): InputResult = InputResult.HANDLED
        override fun onLongConfirm(): InputResult = InputResult.HANDLED
    }

    private fun appearanceStep(delta: Int): InputResult =
        if (actions.cycleFolderAppearance(delta)) InputResult.HANDLED else InputResult.handled(SoundType.BOUNDARY)

    private fun activateTileGame(gameId: Long, state: HomeUiState) {
        val game = state.tileGames[gameId]
        if (game != null) actions.activateExactGame(game) else actions.launchGame(gameId)
    }

    private fun confirmFeatureTile(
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
            com.nendo.argosy.domain.model.FeatureTileKind.RA_SUMMARY -> confirmRaTile(state)
            com.nendo.argosy.domain.model.FeatureTileKind.LIBRARY_LINK ->
                actions.openTileLibraryLink(
                    target.libraryLink
                        ?: com.nendo.argosy.domain.model.LibraryLinkFilters()
                )
        }
    }

    /**
     * A press on the RetroAchievements tile when it is not engaged. Tracking a game plays it, the
     * way every other tile carrying a game does; the account tile has already engaged by here, so
     * what is left is the two states with nothing to browse.
     */
    private fun confirmRaTile(state: HomeUiState) {
        when (val content = state.raTileSummary) {
            null -> actions.openRaSignIn()
            is com.nendo.argosy.domain.model.RaTileContent.TrackedGame ->
                activateTileGame(content.gameId, state)
            is com.nendo.argosy.domain.model.RaTileContent.Account ->
                actions.navigateToLibrary(null, null)
        }
    }

    /**
     * A press while the tile is engaged opens whatever the cursor is on: the game an unlock was
     * earned in, or the tracked game for one of its own achievements.
     */
    private fun confirmEngagedRaTile(state: HomeUiState): Boolean {
        val content = state.raTileSummary ?: return false
        val gameId = content.browseGameId(state.customGrid.engagedIndex) ?: return false
        onGameSelect(gameId)
        return true
    }

    /**
     * A press while a library link stack is engaged: the cover on top plays the way any game tile
     * does, and the trailing card lets go of the stack and opens the library on the tile's filters.
     */
    private fun confirmEngagedLibraryStack(state: HomeUiState): Boolean {
        val grid = state.customGrid
        if (!grid.engagedLibraryStack) return false
        val gameId = engagedStackGameId(state)
        if (gameId != null) {
            activateTileGame(gameId, state)
            return true
        }
        val feature = grid.engagedTile?.target as? com.nendo.argosy.domain.model.HomeTileTargetRef.Feature
        actions.disengageTile()
        actions.openTileLibraryLink(feature?.libraryLink ?: com.nendo.argosy.domain.model.LibraryLinkFilters())
        return true
    }

    private fun engagedStackGameId(state: HomeUiState): Long? {
        val grid = state.customGrid
        val index = grid.engagedLibraryStackGameIndex ?: return null
        val tileId = grid.engagedTileId ?: return null
        return state.tileLibraryLinks[tileId]?.stackGameIds?.getOrNull(index)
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

    /**
     * A reversed rail draws later items to the left, so the stick has to be read the same way round
     * or pressing right walks the highlight left.
     */
    private fun railIsReversed(state: HomeUiState): Boolean = state.carouselConfig.inverted

    private fun gridMove(direction: GridDirection): InputResult =
        when (actions.moveGridFocus(direction)) {
            is AutoGridMove.Focus -> InputResult.HANDLED
            AutoGridMove.PreviousSection -> {
                if (actions.appBarIsDrawn()) {
                    InputResult.handled(SoundType.BOUNDARY)
                } else {
                    actions.previousRow()
                    InputResult.handled(SoundType.SECTION_CHANGE)
                }
            }
            AutoGridMove.NextSection -> {
                if (actions.appBarIsDrawn()) {
                    if (direction == GridDirection.DOWN && actions.focusAppBar()) {
                        InputResult.handled(SoundType.SECTION_CHANGE)
                    } else {
                        InputResult.handled(SoundType.BOUNDARY)
                    }
                } else {
                    actions.nextRow()
                    InputResult.handled(SoundType.SECTION_CHANGE)
                }
            }
            AutoGridMove.None -> {
                if (direction == GridDirection.DOWN) actions.focusAppBar()
                InputResult.HANDLED
            }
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
            if (!confirmEngagedRaTile(state)) actions.toggleEngagedPlayback()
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
            state.customGrid.pageChooser != null -> actions.confirmPageChooser()
            state.customGrid.isMediaSetupOpen -> actions.confirmMediaTileSetup()
            state.customGrid.isFeatureSetupOpen -> actions.confirmFeatureTileSetup()
            state.showTilePicker -> actions.confirmTilePickerSelection()
            state.customGrid.showMenu -> actions.confirmTileMenu()
            inEditor(state) -> return actions.editorConfirm().result()
            state.showAddToCollectionModal -> actions.confirmCollectionSelection()
            state.showGameMenu -> actions.confirmGameMenuSelection(onGameSelect)
            isCustomGrid(state) -> confirmCustomGridCell()
            isColumns(state) -> confirmColumn(state)
            else -> {
                when (val item = state.focusedItem) {
                    is HomeRowItem.Game -> actions.activateGame(item.game)
                    is HomeRowItem.Media -> actions.confirmFocusedMedia()
                    is HomeRowItem.ViewAll -> actions.navigateToLibrary(item.platformId, item.sourceFilter)
                    null -> when {
                        state.isMediaRow -> actions.refreshMediaRails()
                        state.currentRow is HomeRow.PinnedRegular ||
                            state.currentRow is HomeRow.PinnedVirtual -> Unit
                        state.isRommConfigured -> actions.syncFromRomm()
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
        if (state.customGrid.isFeatureSetupOpen) {
            actions.backFromFeatureTileSetup()
            return InputResult.handled(SoundType.CLOSE_MODAL)
        }
        if (state.customGrid.isMediaSetupOpen) {
            actions.backFromMediaTileSetup()
            return InputResult.handled(SoundType.CLOSE_MODAL)
        }
        if (state.showTilePicker) {
            if (actions.backOutOfPickerLibrary()) return InputResult.HANDLED
            actions.closeTilePicker()
            return InputResult.HANDLED
        }
        if (state.customGrid.pageChooser != null) {
            actions.backOutOfPageChooser()
            return InputResult.handled(SoundType.CLOSE_MODAL)
        }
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
        if (actions.focusAppBar()) {
            return InputResult.handled(SoundType.SECTION_CHANGE)
        }
        if (isColumns(state)) return columnsBack()
        if (actions.scrollToFirst()) {
            return InputResult.HANDLED
        }
        if (actions.navigateToContinuePlaying()) {
            return InputResult.handled(SoundType.SECTION_CHANGE)
        }
        if (!isDefaultView) {
            onNavigateToDefault()
            return InputResult.HANDLED
        }
        return InputResult.UNHANDLED
    }

    override fun onMenu(): InputResult {
        if (appOverlayOpen()) return InputResult.HANDLED
        if (restoredTakeover()) return InputResult.HANDLED
        val state = actions.uiState.value
        if (state.customGrid.mediaSetup != null || state.customGrid.featureSetup != null) return InputResult.HANDLED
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
        if (isCustomGrid(state)) return InputResult.UNHANDLED
        if (state.isMediaRow) return InputResult.HANDLED
        if (state.focusedGame != null) {
            actions.toggleGameMenu()
        }
        return InputResult.HANDLED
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
            state.customGrid.isFeatureSetupOpen ||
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
            state.customGrid.featureSetup != null ||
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
     * Holding confirm opens the menu under the cursor: the tile menu on the grid, the game menu on
     * a row, the app menu on the dock, where Reorder is the menu's first entry.
     * A second hold commits an arrange; on a title with something stored it asks to start over.
     */
    override fun onLongConfirm(): InputResult {
        val state = actions.uiState.value
        if (state.appBarMenu != null) return InputResult.HANDLED
        if (restoredTakeover()) return InputResult.HANDLED
        if (state.appBarFocused) {
            return if (actions.openDockAppMenu()) {
                InputResult.handled(SoundType.OPEN_MODAL)
            } else {
                InputResult.handled(SoundType.BOUNDARY)
            }
        }
        if (isCustomGrid(state)) {
            if (state.customGrid.mediaSetup != null || state.customGrid.featureSetup != null) return InputResult.HANDLED
            if (state.showTilePicker || state.customGrid.showMenu) return InputResult.UNHANDLED
            if (state.customGrid.isEditMode) {
                if (gridOverlayOpen(state) || !state.customGrid.isEditing) return InputResult.handled(SoundType.SILENT)
                return actions.editorConfirm().result()
            }
            actions.holdGridCell()
            return InputResult.handled(SoundType.OPEN_MODAL)
        }
        if (!focusedIsMedia(state)) {
            if (state.focusedGame == null) return InputResult.UNHANDLED
            actions.toggleGameMenu()
            return InputResult.handled(SoundType.OPEN_MODAL)
        }
        if (actions.openMediaResumePrompt()) return InputResult.handled(SoundType.OPEN_MODAL)
        actions.playFocusedMedia()
        return InputResult.HANDLED
    }

    /**
     * The row's second verb. On a row of games it marks and unmarks a favourite; on a media rail it
     * is the second way to the Start Over prompt, alongside holding confirm.
     *
     * The Favorites row is a row of favourites whichever kind is under the cursor, so it keeps the
     * first meaning for both halves: the button that put a title there is the button that takes it
     * back out, which is what the media half was missing.
     */
    override fun onSecondaryAction(): InputResult {
        if (appOverlayOpen()) return InputResult.HANDLED
        if (restoredTakeover()) return InputResult.HANDLED
        val state = actions.uiState.value
        if (state.appBarFocused) return InputResult.HANDLED
        if (state.customGrid.mediaSetup != null || state.customGrid.featureSetup != null) return InputResult.HANDLED
        if (state.showTilePicker) {
            actions.openTilePickerSearch()
            return InputResult.HANDLED
        }
        if (inEditor(state)) {
            if (gridOverlayOpen(state)) return InputResult.HANDLED
            return actions.editorCycleLook().result()
        }
        if (isCustomGrid(state)) {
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
            if (state.customGrid.browsesFocusedRaTileOnSecondary) {
                actions.browseFocusedRaTile()
                return InputResult.handled(SoundType.OPEN_MODAL)
            }
        }
        if (!isCustomGrid(state) && focusedIsMedia(state)) {
            val media = state.focusedMedia ?: return InputResult.UNHANDLED
            if (!isColumns(state) && state.currentRow == HomeRow.Favorites) {
                actions.unfavoriteMedia(media.itemId)
                return InputResult.HANDLED
            }
            if (actions.openMediaResumePrompt()) return InputResult.handled(SoundType.OPEN_MODAL)
            return InputResult.handled(SoundType.BOUNDARY)
        }
        val game = state.focusedGame ?: return InputResult.UNHANDLED
        actions.toggleFavorite(game.id)
        return InputResult.HANDLED
    }

    override fun onPrevTrigger(): InputResult = trigger(-1)

    override fun onNextTrigger(): InputResult = trigger(1)

    override fun onPrevSection(): InputResult = bumper(-1)

    override fun onNextSection(): InputResult = bumper(1)

    private fun trigger(delta: Int): InputResult {
        if (restoredTakeover()) return InputResult.HANDLED
        editorShoulder(delta, isTrigger = true)?.let { return it }
        val movesRows = isColumns(actions.uiState.value) || actions.rowsFollowTriggers() || actions.quickNavigation()
        return shiftRowOrPage(delta, movesRows = movesRows) {
            actions.jumpTilePickerLetter(delta > 0)
        }
    }

    private fun bumper(delta: Int): InputResult {
        if (restoredTakeover()) return InputResult.HANDLED
        editorShoulder(delta, isTrigger = false)?.let { return it }
        return if (isColumns(actions.uiState.value) || actions.rowsFollowTriggers() || actions.quickNavigation()) {
            bumperInModal(delta)
        } else {
            shiftRowOrPage(delta, movesRows = true) { actions.cycleTilePickerCategory(delta) }
        }
    }

    private fun shiftRowOrPage(delta: Int, movesRows: Boolean, pickerStep: () -> Unit): InputResult {
        if (appOverlayOpen()) return InputResult.handled(SoundType.BOUNDARY)
        val state = actions.uiState.value
        if (state.showAddToCollectionModal || state.showGameMenu) return InputResult.HANDLED
        if (state.customGrid.mediaSetup != null || state.customGrid.featureSetup != null) return InputResult.HANDLED
        if (state.showTilePicker) {
            pickerStep()
            return InputResult.handled(SoundType.SECTION_CHANGE)
        }
        if (gridOverlayOpen(state)) return InputResult.HANDLED
        if (!movesRows) return InputResult.UNHANDLED
        if (isCustomGrid(state)) return customPageTurn(delta)
        if (isColumns(state)) return columnsRunJump(delta)
        if (delta < 0) actions.previousRow() else actions.nextRow()
        return InputResult.handled(SoundType.SECTION_CHANGE)
    }

    private fun bumperInModal(delta: Int): InputResult {
        if (appOverlayOpen()) return InputResult.handled(SoundType.BOUNDARY)
        val state = actions.uiState.value
        if (state.showAddToCollectionModal || state.showGameMenu) return InputResult.HANDLED
        if (state.customGrid.mediaSetup != null || state.customGrid.featureSetup != null) return InputResult.HANDLED
        if (state.showTilePicker) {
            actions.cycleTilePickerCategory(delta)
            return InputResult.handled(SoundType.SECTION_CHANGE)
        }
        if (gridOverlayOpen(state)) return InputResult.HANDLED
        if (state.customGrid.isEditMode || state.customGrid.engagedTileId != null) return InputResult.HANDLED
        return InputResult.UNHANDLED
    }

    private fun gridOverlayOpen(state: HomeUiState): Boolean =
        focusPicker != null ||
            state.customGrid.pageChooser != null ||
            state.customGrid.showMenu ||
            state.customGrid.pendingAdd != null ||
            state.customGrid.mediaTileNotice != null

    override fun onContextMenu(): InputResult {
        if (appOverlayOpen()) return InputResult.HANDLED
        if (restoredTakeover()) return InputResult.HANDLED
        val state = actions.uiState.value
        if (state.appBarFocused) return InputResult.HANDLED
        if (state.customGrid.engagedLibraryStack) {
            val gameId = engagedStackGameId(state) ?: return InputResult.handled(SoundType.BOUNDARY)
            onGameSelect(gameId)
            return InputResult.HANDLED
        }
        if (state.customGrid.engagedTileId != null) {
            actions.openEngagedFullscreen()
            return InputResult.HANDLED
        }
        if (state.customGrid.mediaSetup != null || state.customGrid.featureSetup != null) return InputResult.HANDLED
        if (inEditor(state)) {
            if (gridOverlayOpen(state) || state.showTilePicker) return InputResult.HANDLED
            return actions.editorToggleStrip().result()
        }
        if (isCustomGrid(state)) {
            state.customGrid.focusedGameId?.let { gameId ->
                onGameSelect(gameId)
                return InputResult.HANDLED
            }
        }
        if (state.focusedMedia != null) {
            actions.openFocusedMediaDetail()
            return InputResult.HANDLED
        }
        if (!isCustomGrid(state) && state.isMediaRow) return InputResult.UNHANDLED
        val game = state.focusedGame ?: return InputResult.UNHANDLED
        actions.setNavigationContext(
            if (isColumns(state)) {
                state.columns.focusedColumnGameIds
            } else {
                state.currentItems.filterIsInstance<HomeRowItem.Game>().map { it.game.id }
            }
        )
        onGameSelect(game.id)
        return InputResult.HANDLED
    }
}
