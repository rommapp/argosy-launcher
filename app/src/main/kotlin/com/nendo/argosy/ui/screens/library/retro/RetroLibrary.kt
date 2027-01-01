package com.nendo.argosy.ui.screens.library.retro

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.data.remote.romm.ServerState
import com.nendo.argosy.ui.cardart.CardArtViewModel
import com.nendo.argosy.ui.common.groupedCount
import com.nendo.argosy.ui.common.groupedPluralResource
import com.nendo.argosy.ui.gamesview.GamesViewRegion
import com.nendo.argosy.ui.input.LocalHintTapDispatch
import com.nendo.argosy.ui.retro.ReportConsole
import com.nendo.argosy.ui.retro.RetroPage
import com.nendo.argosy.ui.retro.rememberPageSkin
import com.nendo.argosy.ui.retro.retroWindow
import com.nendo.argosy.ui.screens.home.GameDownloadIndicator
import com.nendo.argosy.ui.screens.home.retro.RetroCovers
import com.nendo.argosy.ui.screens.home.retro.rememberRetroCovers
import com.nendo.argosy.ui.screens.library.LibraryCellTarget
import com.nendo.argosy.ui.screens.library.LibraryCellUi
import com.nendo.argosy.ui.screens.library.LibraryUiState
import com.nendo.argosy.ui.screens.library.LibraryViewModel
import com.nendo.argosy.ui.screens.library.currentCellIndex
import com.nendo.argosy.ui.screens.library.gamesEmptyText
import com.nendo.argosy.ui.screens.library.landingEmptyText
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private const val LOADING_SHOWS_AFTER_MS = 400L
private const val FRAME = 5
private const val LIST_FRAME = 4
private const val LIST_TOP = 9

/**
 * Where the Library leads. [onBack] is null on a Library with nothing to go back to.
 */
class RetroLibraryLinks(
    val onGameSelect: (Long) -> Unit,
    val onMediaLibrarySelect: (String) -> Unit,
    val onBack: (() -> Unit)?
)

/**
 * The 16-bit Library over [viewModel]: the consoles on the left, their covers on the right, and what
 * the cursor is on below.
 */
@Composable
fun RetroLibrary(
    uiState: LibraryUiState,
    serverState: ServerState,
    viewModel: LibraryViewModel,
    cardArt: CardArtViewModel,
    indicatorFor: (Long) -> GameDownloadIndicator,
    links: RetroLibraryLinks
) {
    val triggersChangeSets by viewModel.quickNavigationEnabled.collectAsState()
    DisposableEffect(viewModel) {
        viewModel.drawAsPlainGrid(true)
        onDispose { viewModel.drawAsPlainGrid(false) }
    }
    ReportConsole(uiState.skinSlug)
    RetroPage(
        bars = retroLibraryBars(uiState, triggersChangeSets, links.onBack != null, indicatorFor),
        skin = rememberPageSkin(uiState.skinSlug, uiState.patternGame),
        onJump = { delta ->
            when {
                uiState.isPlatformGrid -> Unit
                delta < 0 -> viewModel.previousPlatform()
                else -> viewModel.nextPlatform()
            }
        },
        onPress = LocalHintTapDispatch.current ?: {}
    ) {
        val shape = RetroLibraryShape(
            width = maxWidth.value.roundToInt(),
            height = maxHeight.value.roundToInt(),
            onLanding = uiState.isPlatformGrid,
            density = uiState.gridDensity
        )
        val covers = rememberRetroCovers(uiState.repairedCoverPaths, viewModel::repairCoverImage)
        LaunchedEffect(shape.columns) {
            viewModel.updateGridColumns(shape.columns)
            viewModel.updateLandingColumns(1)
        }
        when {
            uiState.isLoading -> LoadingWindow(shape)
            uiState.isPlatformGrid && uiState.platformGridIsEmpty -> {
                val words = landingEmptyText(serverState.isConfigured)
                RetroMessage(words.title, words.body, Modifier.wholeWindow(shape))
            }
            else -> {
                Header(uiState, viewModel, links, shape)
                if (shape.showsList) Consoles(uiState, viewModel, links, shape)
                if (uiState.isPlatformGrid) {
                    ConsoleWindows(uiState, cardArt, covers, shape)
                } else {
                    GamesWindows(uiState, viewModel, covers, indicatorFor, links, shape, serverState.isConfigured)
                }
            }
        }
    }
}

private fun Modifier.at(x: Int, y: Int, width: Int, height: Int): Modifier =
    offset(x.dp, y.dp).size(width.dp, height.dp)

@Composable
private fun Modifier.wholeWindow(shape: RetroLibraryShape): Modifier =
    retroWindow(shape.margin, shape.windowTop, shape.innerWidth, shape.infoTop - shape.windowTop)

@Composable
private fun Modifier.gamesWindow(shape: RetroLibraryShape): Modifier =
    retroWindow(shape.gamesLeft, shape.gamesTop, shape.gamesWidth, shape.gamesHeight)

@Composable
private fun Modifier.infoWindow(shape: RetroLibraryShape): Modifier =
    retroWindow(shape.margin, shape.infoTop, shape.innerWidth, INFO_HEIGHT)

@Composable
private fun LoadingWindow(shape: RetroLibraryShape) {
    var takesLong by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(LOADING_SHOWS_AFTER_MS)
        takesLong = true
    }
    if (takesLong) RetroMessage(stringResource(R.string.retro_library_loading), "", Modifier.wholeWindow(shape))
}

@Composable
private fun Header(uiState: LibraryUiState, viewModel: LibraryViewModel, links: RetroLibraryLinks, shape: RetroLibraryShape) {
    RetroLibraryHeader(
        ui = retroHeaderUi(uiState, hasBack = links.onBack != null),
        width = shape.innerWidth,
        onPress = { region ->
            when (region) {
                GamesViewRegion.SWITCHER -> if (!uiState.isPlatformGrid) viewModel.openSetSwitcher()
                GamesViewRegion.VIEW_BUTTON -> viewModel.openViewSettings()
                else -> viewModel.openFilterFrom(region)
            }
        },
        onBack = { links.onBack?.invoke() },
        modifier = Modifier.at(shape.margin, HEADER_TOP, shape.innerWidth, HEADER_HEIGHT)
    )
}

@Composable
private fun LibraryCellUi.shownName(): String = if (isAllGames) stringResource(R.string.library_cell_all_games) else name

@Composable
private fun Consoles(uiState: LibraryUiState, viewModel: LibraryViewModel, links: RetroLibraryLinks, shape: RetroLibraryShape) {
    val haptics = LocalHapticFeedback.current
    val onLanding = uiState.isPlatformGrid
    val marked = if (onLanding) uiState.platformGridFocusedIndex else uiState.currentCellIndex
    Box(Modifier.retroWindow(shape.margin, shape.windowTop, shape.listWidth, shape.listHeight))
    RetroConsoleList(
        consoles = RetroConsoles(
            rows = uiState.platformCells.map { RetroConsole(it.shownName(), groupedCount(it.itemCount)) },
            marked = marked,
            hasFocus = onLanding && uiState.landingHeaderStop == null,
            isHeld = uiState.isReorderingPlatforms
        ),
        shown = shape.listRows,
        onTap = { index ->
            when {
                uiState.isReorderingPlatforms -> viewModel.placeHeldPlatformCell(index)
                onLanding || index != marked -> viewModel.openLandingCell(index, links.onMediaLibrarySelect)
            }
        },
        onHold = { index ->
            if (onLanding && viewModel.liftPlatformCellAt(index)) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            }
        },
        modifier = Modifier.at(
            shape.margin + LIST_FRAME,
            shape.windowTop + LIST_TOP,
            shape.listWidth - 2 * LIST_FRAME,
            shape.listRows * CONSOLE_ROW
        )
    )
}

@Composable
private fun ConsoleWindows(uiState: LibraryUiState, cardArt: CardArtViewModel, covers: RetroCovers, shape: RetroLibraryShape) {
    val arts by cardArt.arts.collectAsState()
    val cell = uiState.platformCells.getOrNull(uiState.platformGridFocusedIndex) ?: return
    val width = shape.gamesWidth - 2 * FRAME
    Box(Modifier.gamesWindow(shape))
    RetroConsolePreview(
        cell = cell,
        art = arts[cell.artKey],
        width = width,
        covers = covers,
        modifier = Modifier.at(shape.gamesLeft + FRAME, shape.gamesTop + FRAME, width, shape.gamesHeight - 2 * FRAME)
    )
    val platformId = (cell.target as? LibraryCellTarget.Platform)?.platformId
    val wholeName = uiState.platforms.firstOrNull { it.id == platformId }?.displayName
    RetroConsoleInfo(
        name = wholeName ?: cell.shownName(),
        countText = groupedPluralResource(cell.itemCountRes, cell.itemCount, cell.itemCount),
        hint = if (uiState.focusedPlatformCell != null && !uiState.isReorderingPlatforms) customizeButton() else null,
        modifier = Modifier.infoWindow(shape)
    )
}

@Composable
private fun GamesWindows(
    uiState: LibraryUiState,
    viewModel: LibraryViewModel,
    covers: RetroCovers,
    indicatorFor: (Long) -> GameDownloadIndicator,
    links: RetroLibraryLinks,
    shape: RetroLibraryShape,
    serverConfigured: Boolean
) {
    if (uiState.games.isEmpty()) {
        val words = gamesEmptyText(uiState, serverConfigured)
        RetroMessage(words.title, words.body, Modifier.gamesWindow(shape))
        Box(Modifier.infoWindow(shape))
        return
    }
    val rows = rowCount(uiState.games.size, shape.columns)
    val scroll = rememberRetroScroll(
        shape.tileHeight,
        RetroFollow(
            row = uiState.focusedIndex / shape.columns,
            shown = shape.rows,
            count = rows,
            follows = !uiState.isTouchMode,
            trigger = uiState.sectionJumpTrigger + uiState.currentPlatformIndex
        )
    )
    Box(Modifier.gamesWindow(shape))
    RetroTileGrid(
        tiles = RetroTiles(
            games = uiState.games,
            focusedIndex = uiState.focusedIndex,
            showsCursor = uiState.showsCursor,
            active = uiState.gamesFocus.onGames,
            repaired = uiState.repairedCoverPaths
        ),
        shape = shape,
        scroll = scroll,
        covers = covers,
        indicatorFor = indicatorFor,
        actions = RetroTileActions(
            onTap = { viewModel.handleItemTap(it, links.onGameSelect) },
            onHold = { viewModel.handleItemLongPress(it) },
            onDrag = { viewModel.enterTouchMode() }
        ),
        modifier = Modifier.at(shape.tilesLeft, shape.tilesTop, shape.tilesWidth, shape.tilesHeight)
    )
    RetroJumpRail(
        jumps = RetroJumps(
            labels = uiState.sectionLabels,
            current = uiState.currentSectionLabel,
            focusedIndex = uiState.gamesFocus.jumpIndex.takeIf { uiState.isJumpListFocused }
        ),
        onJump = { viewModel.tapJumpLabel(it) },
        modifier = Modifier.at(shape.ticksLeft, shape.tilesTop, TICKS_WIDTH, shape.tilesHeight)
    )
    RetroGridScrollbar(
        scroll = scroll,
        shown = shape.rows,
        count = rows,
        modifier = Modifier.at(shape.barLeft, shape.tilesTop, BAR_WIDTH, shape.tilesHeight)
    )
    val game = uiState.focusedGame
    if (game != null && uiState.showsCursor) {
        RetroGameInfo(
            game = game,
            details = uiState.focusedDetails?.takeIf { it.gameId == game.id },
            showsPlatform = uiState.currentPlatformIndex < 0,
            indicatorFor = indicatorFor,
            modifier = Modifier.infoWindow(shape)
        )
    } else {
        Box(Modifier.infoWindow(shape))
    }
}
