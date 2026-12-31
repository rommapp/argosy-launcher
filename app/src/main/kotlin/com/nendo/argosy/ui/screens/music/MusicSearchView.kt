package com.nendo.argosy.ui.screens.music

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.SearchOff
import com.nendo.argosy.ui.primitives.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.nendo.argosy.R
import com.nendo.argosy.domain.model.MusicSourceKind
import com.nendo.argosy.ui.components.ModalSearchField
import com.nendo.argosy.ui.components.animateScrollToItemCentered
import com.nendo.argosy.ui.components.boxArtFrame
import com.nendo.argosy.ui.components.withNavBarClearance
import com.nendo.argosy.ui.primitives.BusyIndicator
import com.nendo.argosy.ui.primitives.ChoiceChip
import com.nendo.argosy.ui.primitives.GroupHeader
import com.nendo.argosy.ui.primitives.IconActionButton
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.clickableNoFocus
import com.nendo.argosy.ui.util.scrollEdgeFade

private sealed interface SearchRow {
    val key: String

    data class Heading(val kind: MusicSearchKind, val count: Int) : SearchRow {
        override val key: String get() = "heading:${kind.name}"
    }

    data class Tiles(val kind: MusicSearchKind, val start: Int, val hits: List<MusicSearchHit>) : SearchRow {
        override val key: String get() = "tiles:${kind.name}:$start"
    }
}

private fun searchRows(groups: List<Pair<MusicSearchKind, List<MusicSearchHit>>>, columns: Int): List<SearchRow> {
    var start = 0
    return buildList {
        groups.forEach { (kind, hits) ->
            add(SearchRow.Heading(kind, hits.size))
            hits.chunked(columns.coerceAtLeast(1)).forEach { chunk ->
                add(SearchRow.Tiles(kind, start, chunk))
                start += chunk.size
            }
        }
    }
}

@Composable
fun MusicSearchView(search: MusicSearchUiState, delegate: MusicSearchDelegate, onBack: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = Dimens.spacingLg, end = Dimens.spacingLg, top = Dimens.spacingLg)
    ) {
        SearchBar(search = search, delegate = delegate, onBack = onBack)
        BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f)) {
            val tileWidth = ComponentDefaults.MusicColumns.searchTileWidthDp.dp
            val columns = ((maxWidth + Dimens.spacingSm) / (tileWidth + Dimens.spacingSm)).toInt().coerceAtLeast(1)
            LaunchedEffect(columns) { delegate.setColumns(columns) }
            when (search.status) {
                MusicSearchStatus.IDLE -> Unit
                MusicSearchStatus.LOADING -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    BusyIndicator(modifier = Modifier.size(Dimens.iconLg))
                }
                MusicSearchStatus.FAILED -> MusicMessageState(
                    icon = Icons.Outlined.CloudOff,
                    title = stringResource(R.string.music_library_search_error),
                    message = null,
                    actionLabel = stringResource(R.string.music_library_search_retry),
                    actionIcon = Icons.Default.Refresh,
                    actionFocused = search.zone == MusicSearchZone.GRID,
                    onAction = { delegate.confirmAt(0) }
                )
                MusicSearchStatus.READY -> if (search.hits.isEmpty()) {
                    MusicMessageState(
                        icon = Icons.Outlined.SearchOff,
                        title = stringResource(R.string.music_library_search_no_results),
                        message = null
                    )
                } else {
                    SearchResults(search = search, columns = columns, onConfirm = delegate::confirmAt)
                }
            }
        }
    }
}

@Composable
private fun SearchBar(search: MusicSearchUiState, delegate: MusicSearchDelegate, onBack: () -> Unit) {
    val theme = LocalArgosyTheme.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm),
        modifier = Modifier.fillMaxWidth()
    ) {
        IconActionButton(
            icon = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(R.string.music_library_search_back_desc),
            onClick = onBack
        )
        ModalSearchField(
            query = search.draft,
            onQueryChange = delegate::setDraft,
            keyboardOpen = search.keyboardOpen,
            onOpenKeyboard = delegate::openKeyboard,
            onCloseKeyboard = delegate::closeKeyboard,
            focused = search.zone == MusicSearchZone.FIELD,
            modifier = Modifier.width(ComponentDefaults.MusicColumns.searchFieldWidthDp.dp),
            placeholder = stringResource(R.string.music_library_search_placeholder),
            onSearch = delegate::submit
        )
        Spacer(modifier = Modifier.weight(1f))
        if (search.showsKinds) {
            search.kinds.forEachIndexed { index, kind ->
                val count = if (kind == null) search.hits.size else search.hits.count { it.kind == kind }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ChoiceChip(
                        label = stringResource(kind?.labelRes ?: R.string.music_library_search_kind_all),
                        selected = kind == search.kind,
                        focused = search.zone == MusicSearchZone.KINDS && index == search.index,
                        onClick = { delegate.selectKind(kind) }
                    )
                    Text(
                        text = count.toString(),
                        style = LocalArgosyType.current.fact,
                        color = theme.textSecondary,
                        modifier = Modifier.padding(start = Dimens.spacingXs, end = Dimens.spacingSm)
                    )
                }
            }
        }
    }
}

private val MusicSearchKind.labelRes: Int
    get() = when (this) {
        MusicSearchKind.ALBUMS -> R.string.music_library_search_kind_albums
        MusicSearchKind.ARTISTS -> R.string.music_library_search_kind_artists
        MusicSearchKind.PLAYLISTS -> R.string.music_library_search_kind_playlists
    }

@Composable
private fun SearchResults(search: MusicSearchUiState, columns: Int, onConfirm: (Int) -> Unit) {
    val theme = LocalArgosyTheme.current
    val rows = remember(search.hits, search.kind, columns) { searchRows(search.groups, columns) }
    val focused = search.index.takeIf { search.zone == MusicSearchZone.GRID }
    val listState = rememberLazyListState()
    val reduced = reducedMotion()
    LaunchedEffect(focused, rows) {
        val target = focused ?: return@LaunchedEffect
        val rowIndex = rows.indexOfFirst { it is SearchRow.Tiles && target in it.start until it.start + it.hits.size }
        if (rowIndex >= 0) listState.animateScrollToItemCentered(rowIndex, reduced)
    }
    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(top = Dimens.spacingMd, bottom = withNavBarClearance(Dimens.spacingLg)),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm),
        modifier = Modifier
            .fillMaxSize()
            .scrollEdgeFade(listState)
    ) {
        itemsIndexed(rows, key = { _, row -> row.key }) { _, row ->
            when (row) {
                is SearchRow.Heading -> GroupHeader(
                    title = stringResource(row.kind.labelRes),
                    modifier = Modifier.padding(top = Dimens.spacingSm),
                    ruled = true,
                    inset = false
                ) {
                    Text(
                        text = row.count.toString(),
                        style = LocalArgosyType.current.fact,
                        color = theme.textSecondary
                    )
                }
                is SearchRow.Tiles -> Row(horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)) {
                    row.hits.forEachIndexed { offset, hit ->
                        val index = row.start + offset
                        SearchTile(hit = hit, isFocused = index == focused, onClick = { onConfirm(index) })
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchTile(hit: MusicSearchHit, isFocused: Boolean, onClick: () -> Unit) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val column = hit.column
    val separator = stringResource(R.string.music_library_separator)
    val facts = buildList {
        add(musicColumnSubtitle(column))
        MusicSourceKind.entries.filter { it in column.sources }.forEach { add(stringResource(it.labelRes)) }
    }.joinToString(separator)
    val model = rememberMusicArtModel(column.sleeves.firstOrNull() ?: column.photo ?: column.heroArt)
    Column(
        modifier = Modifier
            .width(ComponentDefaults.MusicColumns.searchTileWidthDp.dp)
            .clickableNoFocus(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .boxArtFrame(isFocused = isFocused, background = SolidColor(theme.surfaceRaised)),
            contentAlignment = Alignment.Center
        ) {
            if (model == null) {
                Icon(
                    imageVector = when (hit.kind) {
                        MusicSearchKind.ARTISTS -> Icons.Default.Person
                        MusicSearchKind.PLAYLISTS -> Icons.AutoMirrored.Filled.QueueMusic
                        MusicSearchKind.ALBUMS -> Icons.Default.MusicNote
                    },
                    contentDescription = null,
                    tint = theme.textFaint,
                    modifier = Modifier.size(Dimens.iconLg)
                )
            } else {
                AsyncImage(
                    model = model,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(Dimens.radiusSmall))
                        .background(theme.surfaceRaised)
                )
            }
        }
        Text(
            text = column.title,
            style = type.body,
            color = if (isFocused) theme.textPrimary else theme.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = Dimens.spacingXs)
        )
        Text(
            text = facts,
            style = type.fact,
            color = theme.textFaint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
