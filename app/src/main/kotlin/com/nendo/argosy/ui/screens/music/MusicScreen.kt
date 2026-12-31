package com.nendo.argosy.ui.screens.music

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.MusicOff
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.nendo.argosy.DualScreenManagerHolder
import com.nendo.argosy.R
import com.nendo.argosy.data.preferences.SelectSwapMode
import com.nendo.argosy.domain.model.MusicGrouping
import com.nendo.argosy.ui.components.FooterHints
import com.nendo.argosy.ui.components.shortScreenHintClearance
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.components.LetterJumpOverlay
import com.nendo.argosy.ui.components.PageTab
import com.nendo.argosy.ui.components.PageTabStrip
import com.nendo.argosy.ui.components.ScreenBackdropLayer
import com.nendo.argosy.ui.components.music.MusicPlaylistPermissionModal
import com.nendo.argosy.ui.components.music.MusicPlaylistPickerDialogs
import com.nendo.argosy.ui.components.withNavBarClearance
import com.nendo.argosy.ui.dualscreen.PresentOnCompanionLive
import com.nendo.argosy.ui.dualscreen.SlotOwner
import com.nendo.argosy.ui.dualscreen.presentationTakesSlotsState
import com.nendo.argosy.ui.dualscreen.selectSwapModeState
import com.nendo.argosy.ui.input.LocalInputDispatcher
import com.nendo.argosy.ui.navigation.Screen
import com.nendo.argosy.ui.primitives.HeaderActionButton
import com.nendo.argosy.ui.primitives.HeaderActionsRow
import com.nendo.argosy.ui.primitives.rememberTitleWidth
import com.nendo.argosy.ui.screens.home.homeColumnsSlotCount
import com.nendo.argosy.ui.retro.LocalRetroBarOver
import com.nendo.argosy.ui.retro.rememberRetroPageInput
import com.nendo.argosy.ui.screens.music.retro.RetroMusicPage
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.PixelLook
import com.nendo.argosy.ui.theme.backdrop.BackdropRole
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.isShortScreen

private const val MUSIC_SLOT_OWNER = "music"

@Composable
fun MusicScreen(
    onBack: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    onOpenMusicSettings: () -> Unit,
    onOpenListening: () -> Unit,
    onOpenRommSettings: () -> Unit,
    viewModel: MusicViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val inputDispatcher = LocalInputDispatcher.current
    val pageInput = remember(viewModel, onBack, onOpenMusicSettings, onOpenListening) {
        MusicInputHandler(
            viewModel = viewModel,
            onExit = onBack,
            onOpenSettings = onOpenMusicSettings,
            onOpenListening = onOpenListening
        )
    }
    val inputHandler = rememberRetroPageInput(pageInput, Screen.Music.route) {
        viewModel.uiState.value.let { it.search == null && it.contents?.isMoving != true }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, inputHandler) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                inputDispatcher.subscribeView(inputHandler, forRoute = Screen.ROUTE_MUSIC)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        inputDispatcher.subscribeView(inputHandler, forRoute = Screen.ROUTE_MUSIC)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(viewModel, onOpenNowPlaying) {
        viewModel.playbackStarted.collect { onOpenNowPlaying() }
    }

    val configuration = LocalConfiguration.current
    val slots = homeColumnsSlotCount(configuration.screenWidthDp.toFloat(), configuration.screenHeightDp.toFloat())
    LaunchedEffect(slots) { viewModel.setSlotCount(slots) }

    val split = presentationTakesSlotsState()
    val slotOwner = remember(viewModel) { SlotOwner.of(MUSIC_SLOT_OWNER, viewModel) }
    if (split) {
        uiState.showcaseSlot()?.let { slot -> PresentOnCompanionLive(owner = slotOwner, slot = slot) }
    }
    val selectSwaps = selectSwapModeState() == SelectSwapMode.TAP
    val inPixels = PixelLook.isOn && uiState.search == null

    Box(
        modifier = Modifier.fillMaxSize()
    ) {
        if (split && !inPixels) ScreenBackdropLayer(BackdropRole.CONTENT)
        val contents = uiState.contents
        val search = uiState.search
        when {
            inPixels -> CompositionLocalProvider(LocalRetroBarOver provides inputHandler.barOver()) {
                RetroMusicPage(
                    uiState = uiState,
                    viewModel = viewModel,
                    onOpenMusicSettings = onOpenMusicSettings,
                    onOpenListening = onOpenListening
                )
            }
            search != null -> MusicSearchView(
                search = search,
                delegate = viewModel.search,
                onBack = { inputHandler.onBack() }
            )
            contents != null -> MusicContentsView(
                contents = contents,
                playingTrackId = uiState.playing.trackId,
                onBack = { inputHandler.onBack() },
                onRetry = viewModel::retryContents,
                onSelectAlbum = viewModel::selectAlbum,
                onPlayTrack = viewModel::playTrackAt,
                onTrackOptions = viewModel::openTrackOptionsAt,
                onAction = viewModel::confirmContentsAction,
                onMoveTrack = { delta -> viewModel.playlistActions.moveFocused(delta) },
                onEndMove = { viewModel.playlistActions.endMove() },
                split = split
            )
            else -> MusicColumnsPane(
                uiState = uiState,
                viewModel = viewModel,
                split = split,
                onOpenMusicSettings = onOpenMusicSettings,
                onOpenListening = onOpenListening
            )
        }
    }

    if (!inPixels) {
        FooterHints(
            hints = musicFooterHints(uiState, selectSwaps = selectSwaps),
            onHintClick = { button ->
                when (button) {
                    InputButton.Y -> inputHandler.onSecondaryAction()
                    InputButton.X -> inputHandler.onContextMenu()
                    InputButton.SELECT -> {
                        if (selectSwaps) DualScreenManagerHolder.instance?.swapRoles()
                    }
                    else -> Unit
                }
            }
        )
    }

    LetterJumpOverlay(
        letter = uiState.jumpLabel.orEmpty(),
        visible = uiState.showsJumpLabel && uiState.contents == null && uiState.search == null
    )

    MusicOptionsModalHost(
        options = uiState.options,
        onMove = viewModel.actions::moveOptionsFocus,
        onFocus = viewModel.actions::focusOption,
        onConfirm = { viewModel.actions.confirmOption(onOpenNowPlaying, onOpenListening) },
        onBack = viewModel.actions::backOptions,
        onDismiss = viewModel.actions::dismissOptions
    )

    val picker = viewModel.playlistActions.picker
    MusicPlaylistPickerDialogs(
        picker = uiState.options?.picker,
        onSubmitName = picker::submitName,
        onCancelName = picker::cancelNaming,
        onConfirmConflict = picker::confirmConflict,
        onDismissConflict = picker::dismissConflict
    )

    MusicPlaylistDialogHost(
        dialog = uiState.playlistDialog,
        onSubmitRename = viewModel.playlistActions::submitRename,
        onConfirmDelete = viewModel.playlistActions::confirmDelete,
        onDismiss = viewModel.playlistActions::dismissDialog
    )

    MusicPlaylistPermissionModal(
        visible = uiState.showsPlaylistPermission,
        onOpenSettings = {
            viewModel.playlistActions.dismissPermission()
            onOpenRommSettings()
        },
        onDismiss = viewModel.playlistActions::dismissPermission
    )

    MusicFilterModalHost(
        filter = uiState.filterPicker,
        selected = uiState.filter,
        onMove = viewModel.actions::moveFilterFocus,
        onFocus = viewModel.actions::focusFilter,
        onConfirm = viewModel::confirmFilter,
        onDismiss = viewModel.actions::dismissFilter
    )
}

@Composable
private fun MusicColumnsPane(
    uiState: MusicUiState,
    viewModel: MusicViewModel,
    split: Boolean,
    onOpenMusicSettings: () -> Unit,
    onOpenListening: () -> Unit
) {
    val short = isShortScreen()
    Column(modifier = Modifier.fillMaxSize()) {
        MusicHeader(
            uiState = uiState,
            onOpenSearch = viewModel.search::open,
            onOpenListening = onOpenListening
        )
        if (uiState.showsChrome) {
            MusicGroupingTabs(
                selected = uiState.grouping,
                focused = uiState.zone == MusicZone.TABS,
                onSelect = viewModel::selectGrouping
            )
        }
        Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
            when {
                uiState.hasNoSources -> MusicMessageState(
                    icon = Icons.Outlined.LibraryMusic,
                    title = stringResource(R.string.music_library_empty_title),
                    message = stringResource(R.string.music_library_empty_message),
                    actionLabel = stringResource(R.string.music_library_empty_action),
                    actionIcon = Icons.Default.Settings,
                    onAction = onOpenMusicSettings
                )
                uiState.loadFailed -> MusicMessageState(
                    icon = Icons.Outlined.CloudOff,
                    title = stringResource(R.string.music_library_error_title),
                    message = stringResource(R.string.music_library_error_message),
                    actionLabel = stringResource(R.string.music_library_error_retry),
                    actionIcon = Icons.Default.Refresh,
                    actionFocused = uiState.zone == MusicZone.COLUMNS,
                    onAction = viewModel::retry
                )
                uiState.columns.isEmpty() && (uiState.isLoading || uiState.sources == null) -> MusicLoadingState()
                uiState.columns.isEmpty() -> MusicMessageState(
                    icon = Icons.Outlined.MusicOff,
                    title = stringResource(R.string.music_library_no_columns_title),
                    message = null
                )
                else -> Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
                ) {
                    MusicColumnsStrip(
                        state = uiState,
                        onColumnTap = { fromFocus ->
                            viewModel.focusColumns()
                            viewModel.tapColumn(fromFocus)
                        },
                        onColumnLongPress = { fromFocus ->
                            viewModel.focusColumns()
                            if (fromFocus == 0) viewModel.openFocusedColumnOptions() else viewModel.tapColumn(fromFocus)
                        },
                        onFlip = { delta -> viewModel.moveStack(delta) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(if (split || short) 1f else ComponentDefaults.HomeColumns.stripWeightRatio)
                            .padding(
                                top = Dimens.spacingSm,
                                bottom = if (split) withNavBarClearance(Dimens.spacingLg) else 0.dp
                            )
                    )
                    if (!split) {
                        MusicDetails(
                            uiState = uiState,
                            short = short,
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(
                                    if (short) {
                                        Modifier.padding(bottom = shortScreenHintClearance())
                                    } else {
                                        Modifier.weight(ComponentDefaults.HomeColumns.bandWeightRatio)
                                    }
                                )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MusicHeader(uiState: MusicUiState, onOpenSearch: () -> Unit, onOpenListening: () -> Unit) {
    val theme = LocalArgosyTheme.current
    val headerFocused = uiState.zone == MusicZone.HEADER
    val frame = ComponentDefaults.GamesView
    val title = stringResource(R.string.music_library_title)
    HeaderActionsRow(
        titleWidth = rememberTitleWidth(title),
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = frame.headerInsetStartDp.dp,
                end = frame.headerInsetStartDp.dp,
                top = frame.headerInsetTopDp.dp
            ),
        actions = { labelled ->
            if (uiState.showsChrome) {
                Row(horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)) {
                    HeaderActionButton(
                        label = stringResource(R.string.music_library_search_button),
                        icon = Icons.Default.Search,
                        labelled = labelled,
                        onClick = onOpenSearch,
                        focused = headerFocused && uiState.headerButton == MusicHeaderButton.SEARCH
                    )
                    HeaderActionButton(
                        label = stringResource(R.string.music_stats_entry_header),
                        icon = Icons.Filled.Insights,
                        labelled = labelled,
                        onClick = onOpenListening,
                        focused = headerFocused && uiState.headerButton == MusicHeaderButton.LISTENING
                    )
                }
            }
        }
    ) {
        Text(
            text = title,
            style = LocalArgosyType.current.screenTitle,
            color = theme.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun MusicGroupingTabs(selected: MusicGrouping, focused: Boolean, onSelect: (MusicGrouping) -> Unit) {
    val context = LocalContext.current
    PageTabStrip(
        tabs = remember(context) { MusicGrouping.entries.map { PageTab(it.name, context.getString(it.labelRes)) } },
        selectedIndex = selected.ordinal,
        focused = focused,
        onSelect = { index -> onSelect(MusicGrouping.entries[index]) }
    )
}

@Composable
private fun MusicDetails(uiState: MusicUiState, short: Boolean, modifier: Modifier = Modifier) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val column = uiState.focusedColumn ?: return
    Column(
        modifier = modifier.padding(
            start = ComponentDefaults.GamesView.headerInsetStartDp.dp,
            end = ComponentDefaults.GamesView.headerInsetStartDp.dp,
            bottom = withNavBarClearance(0.dp)
        )
    ) {
        Text(
            text = musicColumnTitle(column),
            style = if (short) type.sectionTitle else type.hero,
            color = theme.textPrimary,
            maxLines = if (short) 1 else ComponentDefaults.MusicColumns.detailsTitleMaxLines,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = musicColumnFacts(column),
            style = type.fact,
            color = theme.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = Dimens.spacingXs)
        )
        val frontTitle = musicFrontTitle(column, uiState.focusedStack?.front)
        if (frontTitle != null && !short) {
            Text(
                text = frontTitle,
                style = type.body,
                color = theme.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = Dimens.spacingXs)
            )
        }
        if (uiState.page?.offline == true) {
            Text(
                text = stringResource(R.string.music_library_offline),
                style = type.caption,
                color = theme.textFaint,
                modifier = Modifier.padding(top = Dimens.spacingXs)
            )
        }
    }
}

@Composable
private fun musicFooterHints(uiState: MusicUiState, selectSwaps: Boolean): List<Pair<InputButton, String>> {
    val play = stringResource(R.string.music_library_footer_play)
    val filter = stringResource(R.string.music_library_footer_filter)
    val playAlbum = stringResource(R.string.music_library_footer_play_album)
    val swapScreens = stringResource(R.string.music_library_footer_swap_screens)
    val contents = uiState.contents
    return buildList {
        when {
            uiState.search != null -> Unit
            contents != null && contents.isMoving -> Unit
            contents != null -> {
                if (!contents.isFlat && contents.tracks.isNotEmpty()) add(InputButton.Y to playAlbum)
                if (selectSwaps && contents.tracks.isNotEmpty()) add(InputButton.SELECT to swapScreens)
            }
            !uiState.showsChrome -> Unit
            else -> {
                if (uiState.showsColumns) add(InputButton.Y to play)
                add(InputButton.X to filter)
                if (selectSwaps && uiState.showsColumns) add(InputButton.SELECT to swapScreens)
            }
        }
    }
}
