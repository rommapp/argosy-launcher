package com.nendo.argosy.ui.components.musicplayer.book

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.domain.model.MusicArt
import com.nendo.argosy.ui.components.LocalQuickPanelRowsFocused
import com.nendo.argosy.ui.components.QuickRowFrame
import com.nendo.argosy.ui.components.animateScrollToItemCentered
import com.nendo.argosy.ui.components.musicplayer.MusicLinkRow
import com.nendo.argosy.ui.components.musicplayer.QuickMusicCover
import com.nendo.argosy.ui.components.musicplayer.QuickMusicMessage
import com.nendo.argosy.ui.components.quickPanelHeaderPadding
import com.nendo.argosy.ui.primitives.BusyIndicator
import com.nendo.argosy.ui.primitives.GroupHeader
import com.nendo.argosy.ui.primitives.IconActionButton
import com.nendo.argosy.ui.primitives.RowText
import com.nendo.argosy.ui.primitives.rowGap
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.scrollEdgeFade

@Composable
internal fun QuickBookShelf(state: QuickBooksUi, controller: QuickBooksController) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Dimens.spacingSm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
        ) {
            IconActionButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.quick_book_shelf_back),
                onClick = controller::closeShelf,
                focused = false
            )
            Text(
                text = stringResource(R.string.quick_book_shelf_title),
                style = LocalArgosyType.current.row,
                color = LocalArgosyTheme.current.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
        GroupHeader(
            title = stringResource(R.string.quick_book_shelf_continue),
            modifier = Modifier.quickPanelHeaderPadding(),
            ruled = true,
            inset = false
        )
        when {
            state.shelf.isNotEmpty() -> ShelfList(state, controller, Modifier.weight(1f))
            state.isShelfLoading -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                BusyIndicator(modifier = Modifier.size(Dimens.iconLg))
            }
            state.offersShelfRetry -> {
                QuickMusicMessage(stringResource(R.string.quick_book_shelf_failed))
                MusicLinkRow(
                    icon = Icons.Default.Refresh,
                    label = stringResource(R.string.quick_book_shelf_retry),
                    isFocused = LocalQuickPanelRowsFocused.current,
                    onClick = controller::openShelf
                )
            }
            else -> QuickMusicMessage(stringResource(R.string.quick_book_shelf_empty))
        }
    }
}

@Composable
private fun ShelfList(state: QuickBooksUi, controller: QuickBooksController, modifier: Modifier) {
    val rowsFocused = LocalQuickPanelRowsFocused.current
    val listState = rememberLazyListState()
    val reduced = reducedMotion()
    LaunchedEffect(state.shelfFocus) { listState.animateScrollToItemCentered(state.shelfFocus, reduced) }
    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxWidth()
            .scrollEdgeFade(listState, length = Dimens.spacingLg)
    ) {
        itemsIndexed(
            state.shelf,
            key = { _, cover -> "${cover.inProgress.book.serverId}:${cover.inProgress.book.itemId}" }
        ) { index, cover ->
            ShelfRow(
                cover = cover,
                isFocused = rowsFocused && index == state.shelfFocus,
                onClick = { controller.playFromShelf(index) }
            )
        }
    }
}

@Composable
private fun ShelfRow(cover: QuickBookCover, isFocused: Boolean, onClick: () -> Unit) {
    val book = cover.inProgress.book
    val length = cover.inProgress.progress.durationSeconds.takeIf { it > 0.0 } ?: book.durationSeconds
    QuickRowFrame(isFocused = isFocused, onClick = onClick, twoLine = true) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(rowGap)
        ) {
            QuickMusicCover(
                art = cover.coverUrl?.let { MusicArt.Remote(it, it) },
                modifier = Modifier.size(ComponentDefaults.MusicPlayer.rowCoverDp.dp),
                fallback = Icons.AutoMirrored.Filled.MenuBook
            )
            RowText(
                label = book.title,
                modifier = Modifier.weight(1f),
                supporting = book.author,
                focused = isFocused,
                labelStyle = LocalArgosyType.current.body,
                supportingStyle = LocalArgosyType.current.fact,
                labelMaxLines = 1,
                supportingMaxLines = 1
            )
            Text(
                text = bookTimeLeft(length - cover.inProgress.progress.currentTimeSeconds),
                style = LocalArgosyType.current.fact,
                color = LocalArgosyTheme.current.textSecondary,
                maxLines = 1
            )
        }
    }
}
