package com.nendo.argosy.ui.home.grid

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.DualScreenManagerHolder
import com.nendo.argosy.R
import com.nendo.argosy.data.model.GameButtonView
import com.nendo.argosy.data.preferences.SelectSwapMode
import com.nendo.argosy.domain.model.FeatureTileKind
import com.nendo.argosy.domain.model.HomeTileTargetRef
import com.nendo.argosy.ui.components.CustomGridState
import com.nendo.argosy.ui.components.CustomTileMenuAction
import com.nendo.argosy.ui.components.CustomTileMenuModal
import com.nendo.argosy.ui.components.FooterHints
import com.nendo.argosy.ui.components.FullScreenPickerUi
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.components.MediaTileStep
import com.nendo.argosy.ui.components.editorFooterHints
import com.nendo.argosy.ui.components.footerHints
import com.nendo.argosy.ui.dualscreen.selectSwapModeState
import com.nendo.argosy.ui.gamebuttons.cornerGameButtonHints
import com.nendo.argosy.ui.screens.home.HomeUiState
import com.nendo.argosy.ui.screens.home.HomeViewModel
import com.nendo.argosy.ui.screens.home.delegates.HomeInputHandler

/**
 * The corner hints of the custom grid Home: the focused tile's shortcut, its game's X and Y
 * presses where the tile leaves the button free, an engaged tile's transport, and the edit
 * mode's or an open picker's own hints.
 */
@Composable
fun CustomGridFooterHints(
    grid: CustomGridState,
    hasFocusedGame: Boolean,
    focusedIsFavorite: Boolean,
    pickerUi: FullScreenPickerUi?,
    viewModel: HomeViewModel,
    inputHandler: HomeInputHandler
) {
    val openAllLabel = stringResource(R.string.home_footer_grid_stack_open_all)
    val finishedLabel = stringResource(R.string.home_footer_grid_finished)
    val rerollLabel = stringResource(R.string.home_footer_grid_reroll)
    val raBrowseLabel = stringResource(R.string.home_footer_grid_ra_browse)
    val swapScreensLabel = stringResource(R.string.home_footer_grid_swap_screens)
    val holdSwapScreensLabel = stringResource(R.string.home_footer_grid_hold_swap_screens)
    val fullscreenLabel = stringResource(R.string.home_footer_grid_engaged_fullscreen)
    val gameHints = cornerGameButtonHints(GameButtonView.HOME, focusedIsFavorite)
    val selectSwapMode = selectSwapModeState()
    val engagedIsMedia = grid.engagedTile?.target is HomeTileTargetRef.Media
    val overlayHints = (pickerUi?.footerHints() ?: grid.editorFooterHints())
        ?.map { it.button to stringResource(it.labelRes) }
    val editorCardEngaged = pickerUi == null && grid.editor?.solo != null
    FooterHints(
        forced = editorCardEngaged || pickerUi != null || grid.engagedLibraryStack,
        hints = when {
            grid.engagedLibraryStack -> listOf(InputButton.Y to openAllLabel)
            grid.engagedTileId != null -> listOfNotNull(
                InputButton.A to if (grid.engagedPaused) {
                    stringResource(R.string.home_footer_grid_engaged_play)
                } else {
                    stringResource(R.string.home_footer_grid_engaged_pause)
                },
                InputButton.DPAD_HORIZONTAL to stringResource(R.string.home_footer_grid_engaged_seek),
                if (engagedIsMedia) InputButton.X to fullscreenLabel else null,
                InputButton.B to stringResource(R.string.home_footer_grid_engaged_back)
            )
            grid.mediaTileNotice != null -> listOf(
                InputButton.DPAD_HORIZONTAL to stringResource(R.string.home_footer_media_notice_choose)
            )
            grid.isMediaSetupOpen && grid.mediaSetup?.step == MediaTileStep.EPISODES -> listOf(
                InputButton.A to stringResource(R.string.home_footer_media_setup_episode_tick),
                InputButton.B to stringResource(R.string.home_footer_media_setup_episode_back)
            )
            grid.isMediaSetupOpen -> listOf(
                InputButton.B to stringResource(R.string.home_footer_media_setup_back)
            )
            overlayHints != null -> overlayHints
            else -> buildList {
                if (grid.focusedStackGameCount > 0) add(InputButton.Y to openAllLabel)
                if (grid.focusedCollection?.focusGameId != null) add(InputButton.Y to finishedLabel)
                val feature = grid.focusedTile?.target as? HomeTileTargetRef.Feature
                if (feature?.kind == FeatureTileKind.RANDOM_GAME) add(InputButton.Y to rerollLabel)
                if (grid.opensRaAchievementsOnSecondary) add(InputButton.Y to raBrowseLabel)
                if (hasFocusedGame) addAll(gameHints.filter { (button, _) -> none { it.first == button } })
                when (selectSwapMode) {
                    SelectSwapMode.TAP -> add(InputButton.SELECT to swapScreensLabel)
                    SelectSwapMode.HOLD -> add(InputButton.SELECT to holdSwapScreensLabel)
                    null -> Unit
                }
            }
        },
        onHintClick = { button ->
            routeGridHint(
                button = button,
                pickerOpen = pickerUi != null,
                backIsLive = editorCardEngaged || grid.engagedTileId != null,
                viewModel = viewModel,
                inputHandler = inputHandler
            )
        }
    )
}

private fun routeGridHint(
    button: InputButton,
    pickerOpen: Boolean,
    backIsLive: Boolean,
    viewModel: HomeViewModel,
    inputHandler: HomeInputHandler
) {
    if (pickerOpen) {
        when (button) {
            InputButton.Y -> viewModel.gridPickers.openSearch()
            InputButton.B -> viewModel.gridPickers.back()
            else -> Unit
        }
        return
    }
    when (button) {
        InputButton.A -> inputHandler.onConfirm()
        InputButton.B -> if (backIsLive) inputHandler.onBack()
        InputButton.Y -> inputHandler.onSecondaryAction()
        InputButton.X -> inputHandler.onContextMenu()
        InputButton.START -> inputHandler.onMenu()
        InputButton.SELECT -> DualScreenManagerHolder.instance?.swapRoles()
        else -> Unit
    }
}

/**
 * The menu a hold opens on a tile with no game of its own: a row's full list first, the screens the
 * tile can launch on, and Edit Home last. It also lists the tiles this screen cannot draw.
 */
@Composable
fun CustomGridTileMenu(
    uiState: HomeUiState,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val grid = uiState.customGrid
    if (!grid.showMenu) return
    val context = LocalContext.current
    val hiddenFallback = stringResource(R.string.ui_custom_grid_hidden_tile_unnamed)
    val stackCount = grid.focusedStackGameCount
    val actionLabels = grid.menuActions.map { action ->
        when (action) {
            CustomTileMenuAction.OPEN_ALL ->
                pluralStringResource(R.plurals.home_tile_menu_open_all, stackCount, stackCount)
            CustomTileMenuAction.EDIT_HOME -> stringResource(R.string.home_tile_menu_edit_home)
        }
    }
    val focusedTile = grid.focusedTile
    val focusedContent = focusedTile?.let { uiState.tileContentFor(it, context) }
    val focusedFeature = focusedTile?.target as? HomeTileTargetRef.Feature
    val tileKindName = when {
        focusedFeature?.kind == FeatureTileKind.RA_SUMMARY -> stringResource(R.string.home_grid_tile_feature_ra_label)
        else -> focusedContent?.subtitle?.takeIf { it.isNotBlank() }
    }
    CustomTileMenuModal(
        header = when {
            grid.menuListsHidden -> stringResource(R.string.ui_custom_grid_hidden_tiles_title)
            tileKindName != null -> tileKindName
            else -> stringResource(R.string.ui_custom_tile_menu_header)
        },
        title = if (grid.menuListsHidden) {
            pluralStringResource(R.plurals.ui_custom_grid_hidden_count, grid.hiddenTiles.size, grid.hiddenTiles.size)
        } else {
            focusedContent?.label?.takeIf { it != tileKindName }.orEmpty()
        },
        entries = if (grid.menuListsHidden) {
            grid.hiddenTiles.map { uiState.tileContentFor(it, context)?.label ?: hiddenFallback }
        } else {
            grid.menuScreens.map { stringResource(grid.menuScreenLabelRes, it.number) } + actionLabels
        },
        focusIndex = grid.menuFocusIndex,
        onSelect = onSelect,
        onDismiss = onDismiss
    )
}
