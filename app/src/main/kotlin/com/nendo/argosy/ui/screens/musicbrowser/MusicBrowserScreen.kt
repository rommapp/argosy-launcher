package com.nendo.argosy.ui.screens.musicbrowser

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.MusicOff
import com.nendo.argosy.ui.primitives.ArgosyTextField
import com.nendo.argosy.ui.primitives.BusyIndicator
import com.nendo.argosy.ui.primitives.Icon
import com.nendo.argosy.ui.primitives.IconActionButton
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Text
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.primitives.ArgosyRow
import com.nendo.argosy.ui.primitives.ChoiceChip
import com.nendo.argosy.ui.primitives.GroupHeader
import com.nendo.argosy.ui.primitives.OptionItem
import com.nendo.argosy.ui.primitives.RowChosenMark
import com.nendo.argosy.ui.primitives.RowText
import com.nendo.argosy.ui.primitives.StepperControl
import com.nendo.argosy.ui.primitives.rowFrameModifier
import com.nendo.argosy.ui.primitives.rowIconTint
import com.nendo.argosy.ui.theme.LocalArgosyType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import com.nendo.argosy.R
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.remote.romm.RomMMusicFacet
import com.nendo.argosy.ui.common.rememberFileImageModel
import com.nendo.argosy.ui.components.FocusedScroll
import com.nendo.argosy.ui.components.FooterHints
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.components.keyboard.ControllerKeyboardSession
import com.nendo.argosy.ui.components.keyboard.ControllerKeyboardTapTarget
import com.nendo.argosy.ui.primitives.Overlay
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.input.ModalInputEffect
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.util.clickableNoFocus

@Composable
fun MusicBrowserScreen(
    mode: MusicBrowserMode,
    sfxTargetLabel: String? = null,
    onSfxSelected: ((String) -> Unit)? = null,
    onDismiss: () -> Unit,
    viewModel: MusicBrowserViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val currentOnSfxSelected by rememberUpdatedState(onSfxSelected)

    LaunchedEffect(mode) {
        viewModel.open(mode)
    }

    LaunchedEffect(Unit) {
        viewModel.sfxAssignedEvent.collect { path ->
            currentOnSfxSelected?.invoke(path)
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) viewModel.stopPreview()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.onBrowserClosed()
        }
    }

    val inputHandler = remember(viewModel) {
        object : InputHandler {
            override fun onUp(): InputResult {
                val st = viewModel.uiState.value
                val moved = if (st.facetPicker != null) viewModel.moveFacetFocus(-1) else viewModel.moveFocus(-1)
                return if (moved) InputResult.HANDLED else InputResult.handled(SoundType.BOUNDARY)
            }

            override fun onDown(): InputResult {
                val st = viewModel.uiState.value
                val moved = if (st.facetPicker != null) viewModel.moveFacetFocus(1) else viewModel.moveFocus(1)
                return if (moved) InputResult.HANDLED else InputResult.handled(SoundType.BOUNDARY)
            }

            override fun onLeft(): InputResult = adjustDurationOrSilent(-1)
            override fun onRight(): InputResult = adjustDurationOrSilent(1)

            private fun adjustDurationOrSilent(delta: Int): InputResult {
                val st = viewModel.uiState.value
                val picker = st.facetPicker
                val onDurationRow = picker?.stage == FacetPickerStage.CHOOSER &&
                    picker.chooserOptions.getOrNull(picker.focusIndex) ==
                        FacetChooserOption.MAX_DURATION
                if (onDurationRow) {
                    viewModel.adjustSfxMaxDuration(delta)
                    return InputResult.HANDLED
                }
                return InputResult.handled(SoundType.SILENT)
            }

            override fun onConfirm(): InputResult {
                when (viewModel.uiState.value.confirmAction()) {
                    MusicBrowserConfirmAction.FACET_PICKER -> viewModel.confirmFacetSelection()
                    MusicBrowserConfirmAction.RETRY -> viewModel.retry()
                    MusicBrowserConfirmAction.OPEN_SEARCH_KEYBOARD -> viewModel.openSearchKeyboard()
                    MusicBrowserConfirmAction.TRACK -> viewModel.confirmRow()
                }
                return InputResult.HANDLED
            }

            override fun onBack(): InputResult {
                val st = viewModel.uiState.value
                when {
                    st.facetPicker != null -> viewModel.dismissFacetPicker()
                    st.previewingId != null -> viewModel.stopPreview()
                    else -> currentOnDismiss()
                }
                return InputResult.HANDLED
            }

            override fun onSecondaryAction(): InputResult = InputResult.handled(SoundType.SILENT)

            override fun onContextMenu(): InputResult {
                val st = viewModel.uiState.value
                if (st.facetPicker != null) return InputResult.handled(SoundType.SILENT)
                viewModel.togglePreview()
                return InputResult.HANDLED
            }

            override fun onPrevSection(): InputResult {
                val st = viewModel.uiState.value
                if (st.facetPicker == null) viewModel.openFacetChooser()
                return InputResult.HANDLED
            }

            override fun onNextSection(): InputResult = InputResult.handled(SoundType.SILENT)

            override fun onPrevTrigger(): InputResult {
                val st = viewModel.uiState.value
                if (st.facetPicker != null) return InputResult.handled(SoundType.SILENT)
                return if (viewModel.jumpGroup(-1)) InputResult.HANDLED else InputResult.handled(SoundType.BOUNDARY)
            }

            override fun onNextTrigger(): InputResult {
                val st = viewModel.uiState.value
                if (st.facetPicker != null) return InputResult.handled(SoundType.SILENT)
                return if (viewModel.jumpGroup(1)) InputResult.HANDLED else InputResult.handled(SoundType.BOUNDARY)
            }

            override fun onMenu(): InputResult = InputResult.handled(SoundType.SILENT)
            override fun onSelect(): InputResult = InputResult.handled(SoundType.SILENT)
        }
    }

    ModalInputEffect(active = true, handler = inputHandler)

    val listState = rememberLazyListState()
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val searchFocused = uiState.focusedIndex == MUSIC_BROWSER_SEARCH_INDEX

    LaunchedEffect(uiState.showKeyboard, searchFocused) {
        if (uiState.showKeyboard || !searchFocused) focusManager.clearFocus()
    }

    ControllerKeyboardSession(
        open = uiState.showKeyboard,
        label = stringResource(R.string.media_music_search_keyboard_label),
        text = uiState.searchQuery,
        onTextChange = viewModel::updateSearch,
        onSubmit = viewModel::closeSearchKeyboard,
        onClose = viewModel::closeSearchKeyboard,
        submitLabel = stringResource(R.string.media_music_search_keyboard_submit),
        placeholder = stringResource(R.string.media_music_search_placeholder),
        onSystemKeyboard = {
            viewModel.closeSearchKeyboard()
            focusRequester.requestFocus()
            keyboardController?.show()
        }
    )

    val density = LocalDensity.current
    val trackRowHeightPx = with(density) { Dimens.menuRowHeightLg.toPx() }
    val trackRowStridePx = with(density) { (Dimens.menuRowHeightLg + Dimens.spacingSm).toPx() }

    LaunchedEffect(uiState.focusedIndex, uiState.groups.size) {
        val groupIndex = uiState.groupIndexOf(uiState.focusedIndex)
        val group = uiState.groups.getOrNull(groupIndex) ?: return@LaunchedEffect
        val indexInGroup = uiState.focusedIndex - group.startIndex
        val viewportHeight = listState.layoutInfo.viewportEndOffset
        val centerOffset = (viewportHeight / 2) - (trackRowHeightPx / 2).toInt()
        val scrollOffset = (indexInGroup * trackRowStridePx).toInt() - centerOffset
        listState.animateScrollToItem(groupIndex, scrollOffset)
    }

    LaunchedEffect(listState, uiState.groups.size) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index }
            .collect { lastVisible ->
                val groupCount = viewModel.uiState.value.groups.size
                if (lastVisible != null && groupCount > 0 && lastVisible >= groupCount - 2) {
                    viewModel.onListEndApproached()
                }
            }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(LocalArgosyTheme.current.surfaceBase)
            .clickableNoFocus {}
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            MusicBrowserHeader(
                mode = mode,
                sfxTargetLabel = sfxTargetLabel,
                notice = uiState.notice,
                onBack = onDismiss
            )

            ControllerKeyboardTapTarget(
                onTap = viewModel::openSearchKeyboard,
                modifier = Modifier.padding(horizontal = Dimens.spacingLg, vertical = Dimens.spacingXs)
            ) {
                ArgosyTextField(
                    value = uiState.searchQuery,
                    onValueChange = { viewModel.updateSearch(it) },
                    focused = searchFocused,
                    placeholder = stringResource(R.string.media_music_search_placeholder),
                    leadingIcon = Icons.Default.Search,
                    focusRequester = focusRequester,
                    onFocusChanged = { if (it.isFocused) viewModel.setFocusIndex(MUSIC_BROWSER_SEARCH_INDEX) }
                )
            }

            MusicFilterChips(
                artistFilter = uiState.artistFilter,
                albumFilter = uiState.albumFilter,
                genreFilter = uiState.genreFilter,
                hasActiveFilters = uiState.hasActiveFilters,
                sfxMaxDuration = if (mode == MusicBrowserMode.SFX) uiState.sfxMaxDuration else null,
                onFacetTap = { viewModel.openFacetValues(it) },
                onDurationTap = { viewModel.openFacetChooser() },
                onClearAll = { viewModel.clearFilters() }
            )

            Box(modifier = Modifier.weight(1f)) {
                when {
                    uiState.isLoading -> MusicBrowserLoading()
                    uiState.isOffline -> MusicBrowserMessage(
                        icon = Icons.Outlined.CloudOff,
                        message = stringResource(R.string.media_music_offline_message)
                    )
                    uiState.isUnsupported -> MusicBrowserMessage(
                        icon = Icons.Outlined.MusicOff,
                        message = stringResource(R.string.media_music_unsupported_message)
                    )
                    uiState.errorMessage != null -> MusicBrowserError(
                        message = uiState.errorMessage
                            ?: stringResource(R.string.media_music_error_fallback),
                        onRetry = { viewModel.retry() }
                    )
                    uiState.tracks.isEmpty() -> MusicBrowserMessage(
                        icon = Icons.Outlined.MusicNote,
                        message = stringResource(R.string.media_music_empty_message)
                    )
                    else -> LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(
                            start = Dimens.spacingLg,
                            end = Dimens.spacingLg,
                            top = Dimens.spacingSm,
                            bottom = Dimens.spacingMd
                        ),
                        verticalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
                    ) {
                        itemsIndexed(uiState.groups, key = { _, group -> group.romId }) { groupIndex, group ->
                            var rowHeightPx by remember { mutableIntStateOf(0) }
                            Column {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd),
                                    modifier = Modifier.onSizeChanged { rowHeightPx = it.height }
                                ) {
                                    GameGroupPanel(
                                        group = group,
                                        listState = listState,
                                        itemIndex = groupIndex,
                                        containerHeightPx = { rowHeightPx }
                                    )
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
                                    ) {
                                        group.tracks.forEachIndexed { trackIndex, track ->
                                            val flatIndex = group.startIndex + trackIndex
                                            MusicTrackRow(
                                                track = track,
                                                isFocused = uiState.focusedIndex == flatIndex,
                                                isDownloaded = uiState.isDownloaded(track),
                                                isDownloading = track.romFileId in uiState.downloadingIds,
                                                isInPlaylist = mode == MusicBrowserMode.BGM && uiState.isInPlaylist(track),
                                                isPreviewing = uiState.previewingId == track.romFileId,
                                                onClick = {
                                                    viewModel.setFocusIndex(flatIndex)
                                                    viewModel.confirmRow(flatIndex)
                                                },
                                                onPreview = { viewModel.togglePreview(flatIndex) }
                                            )
                                        }
                                    }
                                }
                                if (groupIndex < uiState.groups.lastIndex) {
                                    Box(
                                        modifier = Modifier
                                            .padding(top = Dimens.spacingMd)
                                            .fillMaxWidth()
                                            .height(Dimens.borderThin)
                                            .background(LocalArgosyTheme.current.hairlineLow)
                                    )
                                }
                            }
                        }
                        if (uiState.isLoadingMore) {
                            item(key = "loading-more") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(Dimens.spacingMd),
                                    contentAlignment = Alignment.Center
                                ) {
                                    BusyIndicator(modifier = Modifier.size(Dimens.iconMd))
                                }
                            }
                        }
                    }
                }
            }
        }

        uiState.facetPicker?.let { picker ->
            FacetPickerPopup(
                picker = picker,
                sfxMaxDuration = if (mode == MusicBrowserMode.SFX) uiState.sfxMaxDuration else null,
                onAdjustDuration = { viewModel.adjustSfxMaxDuration(it) },
                onSelect = { viewModel.confirmFacetSelection(it) },
                onDismiss = { viewModel.dismissFacetPicker() }
            )
        }

        val focusedTrack = uiState.tracks.getOrNull(uiState.focusedIndex)
        val hints = if (uiState.facetPicker != null || uiState.isUnsupported || uiState.isOffline) {
            emptyList()
        } else {
            val stopLabel = stringResource(R.string.media_music_footer_stop)
            val previewLabel = stringResource(R.string.media_music_footer_preview)
            val assignLabel = stringResource(R.string.media_music_footer_assign)
            val removeLabel = stringResource(R.string.media_music_footer_remove)
            val addLabel = stringResource(R.string.media_music_footer_add)
            buildList {
                if (focusedTrack != null) {
                    val previewing = uiState.previewingId == focusedTrack.romFileId
                    add(InputButton.X to if (previewing) stopLabel else previewLabel)
                    add(
                        InputButton.A to when {
                            mode == MusicBrowserMode.SFX -> assignLabel
                            uiState.isInPlaylist(focusedTrack) -> removeLabel
                            else -> addLabel
                        }
                    )
                }
            }
        }

        FooterHints(
            hints = hints,
            onHintClick = { button ->
                when (button) {
                    InputButton.A -> inputHandler.onConfirm()
                    InputButton.B -> inputHandler.onBack()
                    InputButton.X -> inputHandler.onContextMenu()
                    else -> {}
                }
            }
        )
    }
}

@Composable
private fun MusicBrowserHeader(
    mode: MusicBrowserMode,
    sfxTargetLabel: String?,
    notice: String?,
    onBack: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.spacingMd, vertical = Dimens.spacingSm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconActionButton(
            icon = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(R.string.media_music_header_back),
            onClick = onBack,
            focused = false
        )

        Spacer(modifier = Modifier.width(Dimens.spacingSm))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.media_music_header_title),
                style = LocalArgosyType.current.screenTitle,
                color = LocalArgosyTheme.current.textPrimary
            )
            Text(
                text = when (mode) {
                    MusicBrowserMode.BGM ->
                        stringResource(R.string.media_music_header_subtitle_bgm)
                    MusicBrowserMode.SFX -> stringResource(
                        R.string.media_music_header_subtitle_sfx,
                        sfxTargetLabel
                            ?: stringResource(R.string.media_music_header_sfx_target_fallback)
                    )
                },
                style = LocalArgosyType.current.fact,
                color = LocalArgosyTheme.current.textSecondary
            )
        }

        notice?.let {
            Text(
                text = it,
                style = LocalArgosyType.current.body,
                color = LocalArgosyTheme.current.accentInk,
                modifier = Modifier.padding(horizontal = Dimens.spacingMd)
            )
        }
    }
}

@Composable
private fun MusicFilterChips(
    artistFilter: String?,
    albumFilter: String?,
    genreFilter: String?,
    hasActiveFilters: Boolean,
    sfxMaxDuration: Int?,
    onFacetTap: (RomMMusicFacet) -> Unit,
    onDurationTap: () -> Unit,
    onClearAll: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.spacingLg, vertical = Dimens.spacingXs),
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val artistLabel = artistFilter ?: stringResource(R.string.media_music_chip_artist)
        val albumLabel = albumFilter ?: stringResource(R.string.media_music_chip_album)
        val genreLabel = genreFilter ?: stringResource(R.string.media_music_chip_genre)
        FilterChip(label = artistLabel, isActive = artistFilter != null) {
            onFacetTap(RomMMusicFacet.ARTISTS)
        }
        FilterChip(label = albumLabel, isActive = albumFilter != null) {
            onFacetTap(RomMMusicFacet.ALBUMS)
        }
        FilterChip(label = genreLabel, isActive = genreFilter != null) {
            onFacetTap(RomMMusicFacet.GENRES)
        }
        if (sfxMaxDuration != null) {
            FilterChip(
                label = stringResource(R.string.media_music_chip_duration, sfxMaxDuration),
                isActive = sfxMaxDuration != SFX_DURATION_DEFAULT_SECONDS,
                onClick = onDurationTap
            )
        }
        if (hasActiveFilters) {
            FilterChip(
                label = stringResource(R.string.media_music_chip_clear),
                isActive = false,
                onClick = onClearAll
            )
        }
    }
}

@Composable
private fun FilterChip(
    label: String,
    isActive: Boolean,
    onClick: () -> Unit
) {
    ChoiceChip(label = label, selected = isActive, focused = false, onClick = onClick)
}

@Composable
private fun GameGroupPanel(
    group: GameGroup,
    listState: LazyListState,
    itemIndex: Int,
    containerHeightPx: () -> Int
) {
    var panelHeightPx by remember { mutableIntStateOf(0) }
    val stickyTranslation by remember(itemIndex) {
        derivedStateOf {
            val info = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == itemIndex }
            val maxShift = (containerHeightPx() - panelHeightPx).coerceAtLeast(0).toFloat()
            if (info == null || panelHeightPx == 0) 0f
            else (-info.offset.toFloat()).coerceIn(0f, maxShift)
        }
    }
    Column(
        modifier = Modifier
            .width(Dimens.coverPanelWidth)
            .onSizeChanged { panelHeightPx = it.height }
            .graphicsLayer { translationY = stickyTranslation },
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
    ) {
        val theme = LocalArgosyTheme.current
        val model = rememberFileImageModel(group.coverPath)
        if (model != null) {
            AsyncImage(
                model = model,
                contentDescription = group.gameName,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.75f)
                    .clip(RoundedCornerShape(Dimens.radiusControl))
                    .background(theme.surfaceRaised)
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.75f)
                    .clip(RoundedCornerShape(Dimens.radiusControl))
                    .background(theme.surfaceRaised),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.MusicNote,
                    contentDescription = null,
                    tint = theme.textFaint,
                    modifier = Modifier.size(Dimens.iconLg)
                )
            }
        }
        Text(
            text = group.gameName,
            style = LocalArgosyType.current.body,
            color = theme.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = group.platformName,
            style = LocalArgosyType.current.fact,
            color = theme.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun MusicTrackRow(
    track: MusicTrackUi,
    isFocused: Boolean,
    isDownloaded: Boolean,
    isDownloading: Boolean,
    isInPlaylist: Boolean,
    isPreviewing: Boolean,
    onClick: () -> Unit,
    onPreview: () -> Unit
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current

    Row(
        modifier = Modifier
            .height(Dimens.menuRowHeightLg)
            .then(
                rowFrameModifier(
                    focused = isFocused,
                    restFill = true,
                    minHeight = Dimens.menuRowHeightLg,
                    onClick = onClick
                )
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isDownloading) {
            BusyIndicator(modifier = Modifier.size(Dimens.iconMd))
        } else {
            Icon(
                imageVector = if (isPreviewing) Icons.Default.GraphicEq else Icons.Outlined.MusicNote,
                contentDescription = if (isInPlaylist) {
                    stringResource(R.string.media_music_track_in_playlist)
                } else {
                    null
                },
                tint = when {
                    isPreviewing -> theme.accentInk
                    isInPlaylist -> theme.accentInk
                    isDownloaded -> theme.statusGood
                    else -> rowIconTint(isFocused)
                },
                modifier = Modifier.size(Dimens.iconMd)
            )
        }

        Spacer(modifier = Modifier.width(Dimens.spacingMd))

        RowText(
            label = track.title,
            modifier = Modifier.weight(1f),
            supporting = track.artistAlbum,
            focused = isFocused,
            chosen = isInPlaylist,
            labelStyle = type.body,
            supportingStyle = type.fact,
            labelMaxLines = 1,
            supportingMaxLines = 1
        )

        if (isInPlaylist) RowChosenMark()

        track.durationLabel?.let {
            Text(
                text = it,
                style = type.fact,
                color = theme.textSecondary,
                modifier = Modifier.padding(horizontal = Dimens.spacingSm)
            )
        }

        IconActionButton(
            icon = if (isPreviewing) Icons.Default.Stop else Icons.Default.PlayArrow,
            contentDescription = if (isPreviewing) {
                stringResource(R.string.media_music_track_stop_preview)
            } else {
                stringResource(R.string.media_music_track_preview)
            },
            onClick = onPreview,
            focused = false,
            tint = LocalArgosyTheme.current.accentInk.takeIf { isPreviewing }
        )
    }
}

@Composable
private fun MusicBrowserLoading() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        BusyIndicator()
    }
}

@Composable
private fun MusicBrowserMessage(
    icon: ImageVector,
    message: String
) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = LocalArgosyTheme.current.textFaint,
                modifier = Modifier.size(Dimens.iconXl)
            )
            Spacer(modifier = Modifier.height(Dimens.spacingMd))
            Text(
                text = message,
                style = LocalArgosyType.current.row,
                color = LocalArgosyTheme.current.textSecondary
            )
        }
    }
}

@Composable
private fun MusicBrowserError(
    message: String,
    onRetry: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = message,
                style = LocalArgosyType.current.row,
                color = LocalArgosyTheme.current.textSecondary
            )
            Spacer(modifier = Modifier.height(Dimens.spacingMd))
            ActionButton(
                label = stringResource(R.string.media_music_error_retry),
                onClick = onRetry,
                focused = true,
                primary = true,
                glyph = InputButton.A,
                icon = Icons.Default.Refresh
            )
        }
    }
}

@Composable
private fun FacetPickerPopup(
    picker: FacetPickerUi,
    sfxMaxDuration: Int?,
    onAdjustDuration: (Int) -> Unit,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val listState = rememberLazyListState()

    FocusedScroll(listState = listState, focusedIndex = picker.focusIndex)

    Overlay(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .width(Dimens.modalWidthLg)
                .padding(Dimens.spacingLg),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
        ) {
            GroupHeader(title = picker.title, inset = false)

            if (picker.isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(Dimens.spacingXl),
                    contentAlignment = Alignment.Center
                ) {
                    BusyIndicator()
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f, fill = false),
                    contentPadding = PaddingValues(vertical = Dimens.spacingXs),
                    verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
                ) {
                    itemsIndexed(picker.options, key = { index, option -> "$index:$option" }) { index, option ->
                        val isFocused = picker.focusIndex == index
                        val chooserOption = picker.chooserOptions.getOrNull(index)
                        if (chooserOption == FacetChooserOption.MAX_DURATION && sfxMaxDuration != null) {
                            ArgosyRow(focused = isFocused) {
                                RowText(
                                    label = option,
                                    modifier = Modifier.weight(1f),
                                    focused = isFocused,
                                    labelMaxLines = 1
                                )
                                StepperControl(
                                    display = stringResource(R.string.media_music_duration_value, sfxMaxDuration),
                                    focused = isFocused,
                                    onDecrement = { onAdjustDuration(-1) },
                                    onIncrement = { onAdjustDuration(1) },
                                    numericValue = sfxMaxDuration
                                )
                            }
                        } else {
                            OptionItem(
                                label = option,
                                isFocused = isFocused,
                                onClick = { onSelect(index) }
                            )
                        }
                    }
                }
            }
        }
    }
}
