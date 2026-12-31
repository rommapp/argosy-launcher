package com.nendo.argosy.ui.components.musicplayer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import com.nendo.argosy.ui.primitives.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import coil.compose.AsyncImage
import com.nendo.argosy.R
import com.nendo.argosy.domain.model.MusicArt
import com.nendo.argosy.domain.model.MusicSourceKind
import com.nendo.argosy.ui.components.LocalQuickPanelRowsFocused
import com.nendo.argosy.ui.components.ModalSearchField
import com.nendo.argosy.ui.components.QuickRowFrame
import com.nendo.argosy.ui.components.animateScrollToItemCentered
import com.nendo.argosy.ui.components.boxArtFrame
import com.nendo.argosy.ui.components.nowplaying.artScrimColor
import com.nendo.argosy.ui.components.quickPanelHeaderPadding
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.primitives.BusyIndicator
import com.nendo.argosy.ui.primitives.ChoiceChip
import com.nendo.argosy.ui.primitives.GroupHeader
import com.nendo.argosy.ui.primitives.IconActionButton
import com.nendo.argosy.ui.primitives.RowIcon
import com.nendo.argosy.ui.primitives.RowText
import com.nendo.argosy.ui.primitives.rowGap
import com.nendo.argosy.ui.primitives.rowPaddingHorizontal
import com.nendo.argosy.ui.screens.music.MusicSearchKind
import com.nendo.argosy.ui.screens.music.labelRes
import com.nendo.argosy.ui.screens.music.musicColumnSubtitle
import com.nendo.argosy.ui.screens.music.rememberMusicArtModel
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.clickableNoFocus
import com.nendo.argosy.ui.util.scrollEdgeFade

@Composable
internal fun QuickMusicAddTracks(
    view: MusicAddTracksUi,
    viewModel: MusicPlayerViewModel,
    onOpenMusic: (() -> Unit)?
) {
    val rowsFocused = LocalQuickPanelRowsFocused.current
    val focus = view.focus.takeIf { rowsFocused }
    Column(modifier = Modifier.fillMaxSize()) {
        AddTracksHeader(
            focusedStop = focus?.takeIf { it.zone == AddTracksZone.HEADER }?.index,
            onBack = viewModel::closeAddTracks,
            onOpenMusic = onOpenMusic
        )
        ModalSearchField(
            query = view.draft,
            onQueryChange = viewModel::setAddTracksDraft,
            keyboardOpen = view.keyboardOpen,
            onOpenKeyboard = viewModel::openAddTracksKeyboard,
            onCloseKeyboard = viewModel::closeAddTracksKeyboard,
            focused = focus?.zone == AddTracksZone.SEARCH,
            modifier = Modifier.padding(horizontal = Dimens.spacingSm, vertical = Dimens.spacingXs),
            placeholder = stringResource(R.string.ui_quick_settings_music_search_music),
            onSearch = viewModel::submitAddTracksSearch
        )
        if (view.isSearching) {
            KindChips(
                selected = view.kind,
                focusedIndex = focus?.takeIf { it.zone == AddTracksZone.KINDS }?.index,
                onSelect = viewModel::selectAddTracksKind
            )
        }
        GroupHeader(
            title = stringResource(
                if (view.isSearching) R.string.ui_quick_settings_music_results else R.string.ui_quick_settings_music_recent
            ),
            modifier = Modifier.quickPanelHeaderPadding(),
            ruled = true,
            inset = false
        )
        if (view.nothingPlayable) {
            QuickMusicMessage(stringResource(R.string.ui_quick_settings_music_notice_no_tracks))
        }
        Box(modifier = Modifier.weight(1f)) {
            AddTracksBody(
                view = view,
                focusedIndex = focus?.takeIf { it.zone == AddTracksZone.GRID }?.index,
                onConfirm = viewModel::confirmAddTracksItem
            )
        }
    }
}

@Composable
private fun AddTracksHeader(focusedStop: Int?, onBack: () -> Unit, onOpenMusic: (() -> Unit)?) {
    val theme = LocalArgosyTheme.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.spacingSm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        IconActionButton(
            icon = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(R.string.ui_quick_settings_music_back),
            onClick = onBack,
            focused = focusedStop == MusicAddTracksUi.HEADER_BACK
        )
        Text(
            text = stringResource(R.string.ui_quick_settings_music_add_tracks_title),
            style = LocalArgosyType.current.row,
            color = theme.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        ActionButton(
            label = stringResource(R.string.ui_quick_settings_music_open_music),
            onClick = { onOpenMusic?.invoke() },
            focused = focusedStop == MusicAddTracksUi.HEADER_OPEN_MUSIC,
            enabled = onOpenMusic != null,
            icon = Icons.Default.LibraryMusic
        )
    }
}

@Composable
private fun KindChips(selected: MusicSearchKind?, focusedIndex: Int?, onSelect: (Int) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.spacingSm, vertical = Dimens.spacingXs),
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
    ) {
        MusicAddTracksUi.KINDS.forEachIndexed { index, kind ->
            ChoiceChip(
                label = stringResource(kind?.quickLabelRes ?: R.string.ui_quick_settings_music_kind_all),
                selected = kind == selected,
                focused = index == focusedIndex,
                onClick = { onSelect(index) }
            )
        }
    }
}

private val MusicSearchKind.quickLabelRes: Int
    get() = when (this) {
        MusicSearchKind.ALBUMS -> R.string.ui_quick_settings_music_kind_albums
        MusicSearchKind.ARTISTS -> R.string.ui_quick_settings_music_kind_artists
        MusicSearchKind.PLAYLISTS -> R.string.ui_quick_settings_music_kind_playlists
    }

@Composable
private fun AddTracksBody(view: MusicAddTracksUi, focusedIndex: Int?, onConfirm: (Int) -> Unit) {
    val items = remember(view.recent, view.hits, view.kind, view.query) { view.items }
    when {
        view.status == AddTracksStatus.LOADING -> Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            BusyIndicator(modifier = Modifier.size(Dimens.iconLg))
        }
        view.status == AddTracksStatus.FAILED -> Column(modifier = Modifier.fillMaxWidth()) {
            QuickMusicMessage(stringResource(R.string.ui_quick_settings_music_load_failed))
            QuickRowFrame(isFocused = focusedIndex == 0, onClick = { onConfirm(0) }) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(rowGap)
                ) {
                    RowIcon(icon = Icons.Default.Refresh, focused = focusedIndex == 0)
                    RowText(
                        label = stringResource(R.string.ui_quick_settings_music_retry),
                        focused = focusedIndex == 0
                    )
                }
            }
        }
        items.isEmpty() -> QuickMusicMessage(stringResource(R.string.ui_quick_settings_music_no_results))
        else -> AddTracksGrid(
            items = items,
            focusedIndex = focusedIndex,
            pendingKey = view.pendingKey,
            onConfirm = onConfirm
        )
    }
}

@Composable
private fun AddTracksGrid(
    items: List<AddTracksItem>,
    focusedIndex: Int?,
    pendingKey: String?,
    onConfirm: (Int) -> Unit
) {
    val gridState = rememberLazyGridState()
    val reduced = reducedMotion()
    LaunchedEffect(focusedIndex, items.size) {
        if (focusedIndex != null && focusedIndex in items.indices) {
            gridState.animateScrollToItemCentered(focusedIndex, reduced)
        }
    }
    LazyVerticalGrid(
        columns = GridCells.Fixed(ComponentDefaults.MusicPlayer.addTracksColumns),
        state = gridState,
        contentPadding = PaddingValues(
            start = Dimens.spacingSm + rowPaddingHorizontal,
            end = Dimens.spacingSm + rowPaddingHorizontal,
            top = Dimens.spacingSm,
            bottom = Dimens.spacingLg
        ),
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm),
        modifier = Modifier
            .fillMaxSize()
            .scrollEdgeFade(gridState)
    ) {
        itemsIndexed(items, key = { _, item -> item.key }) { index, item ->
            AddTracksTile(
                item = item,
                isFocused = index == focusedIndex,
                isPending = item.key == pendingKey,
                onClick = { onConfirm(index) }
            )
        }
    }
}

@Composable
private fun AddTracksTile(item: AddTracksItem, isFocused: Boolean, isPending: Boolean, onClick: () -> Unit) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val face = addTracksFace(item)
    Column(modifier = Modifier.clickableNoFocus(onClick = onClick)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .boxArtFrame(isFocused = isFocused, background = SolidColor(theme.surfaceRaised)),
            contentAlignment = Alignment.Center
        ) {
            QuickMusicCover(art = face.art, modifier = Modifier.fillMaxSize(), fallback = face.fallback)
            if (face.source != null) {
                Text(
                    text = face.source,
                    style = type.caption,
                    color = theme.textPrimary,
                    maxLines = 1,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(Dimens.spacingXs)
                        .background(artScrimColor(), RoundedCornerShape(Dimens.radiusSmall))
                        .padding(horizontal = Dimens.spacingXs)
                )
            }
            if (isPending) BusyIndicator(modifier = Modifier.size(Dimens.iconLg))
        }
        Text(
            text = face.title,
            style = type.body,
            color = if (isFocused) theme.textPrimary else theme.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = Dimens.spacingXs)
        )
        if (face.subtitle != null) {
            Text(
                text = face.subtitle,
                style = type.fact,
                color = theme.textFaint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private class AddTracksFace(
    val title: String,
    val subtitle: String?,
    val source: String?,
    val art: MusicArt?,
    val fallback: ImageVector
)

@Composable
private fun addTracksFace(item: AddTracksItem): AddTracksFace = when (item) {
    AddTracksItem.Launcher -> AddTracksFace(
        title = stringResource(R.string.ui_quick_settings_music_source_launcher),
        subtitle = null,
        source = null,
        art = null,
        fallback = Icons.AutoMirrored.Filled.QueueMusic
    )
    is AddTracksItem.Album -> AddTracksFace(
        title = item.album.title,
        subtitle = item.album.artist,
        source = stringResource(item.album.source.labelRes),
        art = item.album.art,
        fallback = Icons.Default.MusicNote
    )
    is AddTracksItem.Hit -> {
        val column = item.hit.column
        val separator = stringResource(R.string.music_library_separator)
        AddTracksFace(
            title = column.title,
            subtitle = musicColumnSubtitle(column),
            source = MusicSourceKind.entries.filter { it in column.sources }
                .map { stringResource(it.labelRes) }
                .joinToString(separator)
                .ifEmpty { null },
            art = column.sleeves.firstOrNull() ?: column.photo ?: column.heroArt,
            fallback = when (item.hit.kind) {
                MusicSearchKind.ARTISTS -> Icons.Default.Person
                MusicSearchKind.PLAYLISTS -> Icons.AutoMirrored.Filled.QueueMusic
                MusicSearchKind.ALBUMS -> Icons.Default.MusicNote
            }
        )
    }
}

@Composable
internal fun QuickMusicCover(
    art: MusicArt?,
    modifier: Modifier = Modifier,
    fallback: ImageVector = Icons.Default.MusicNote
) {
    val theme = LocalArgosyTheme.current
    val model = rememberMusicArtModel(art)
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(Dimens.radiusSmall))
            .background(theme.surfaceRaised),
        contentAlignment = Alignment.Center
    ) {
        if (model == null) {
            Icon(
                imageVector = fallback,
                contentDescription = null,
                tint = theme.textFaint,
                modifier = Modifier.size(Dimens.iconMd)
            )
        } else {
            AsyncImage(
                model = model,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
internal fun QuickMusicMessage(message: String) {
    Text(
        text = message,
        style = LocalArgosyType.current.body,
        color = LocalArgosyTheme.current.textSecondary,
        modifier = Modifier.padding(horizontal = Dimens.spacingLg, vertical = Dimens.spacingMd)
    )
}
