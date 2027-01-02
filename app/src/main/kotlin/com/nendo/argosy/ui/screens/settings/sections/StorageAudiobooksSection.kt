package com.nendo.argosy.ui.screens.settings.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.data.download.AudiobookDownload
import com.nendo.argosy.ui.primitives.ArgosyRow
import com.nendo.argosy.ui.primitives.GroupHeader
import com.nendo.argosy.ui.primitives.RowText
import com.nendo.argosy.ui.primitives.RowValue
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.components.SectionPaneLayout
import com.nendo.argosy.ui.screens.settings.menu.SettingsLayout
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.util.formatBytes

private const val AUDIOBOOKS_SECTION = "audiobooks"

internal sealed class StorageAudiobooksItem(val key: String) {
    data object Total : StorageAudiobooksItem("audiobooksTotal")
    data object Empty : StorageAudiobooksItem("audiobooksEmpty")
    class Book(val download: AudiobookDownload) :
        StorageAudiobooksItem("audiobook_${download.ref.serverId}_${download.ref.itemId}")
}

private fun storageAudiobooksLayout(books: List<AudiobookDownload>) = SettingsLayout<StorageAudiobooksItem, Unit>(
    allItems = if (books.isEmpty()) {
        listOf(StorageAudiobooksItem.Empty)
    } else {
        listOf(StorageAudiobooksItem.Total) + books.map(StorageAudiobooksItem::Book)
    },
    isFocusable = { it is StorageAudiobooksItem.Book },
    visibleWhen = { _, _ -> true },
    sectionOf = { AUDIOBOOKS_SECTION },
    sectionTitleRes = { null }
)

internal fun storageAudiobooksMaxFocusIndex(state: SettingsUiState): Int =
    storageAudiobooksLayout(state.audiobookshelf.downloads).maxFocusIndex(Unit)

internal fun storedAudiobookAt(state: SettingsUiState): AudiobookDownload? =
    state.audiobookshelf.downloads.getOrNull(state.focusedIndex)

internal fun storageAudiobooksVisible(state: SettingsUiState): Boolean =
    state.audiobookshelf.isSignedIn || state.audiobookshelf.downloads.isNotEmpty()

@Composable
fun StorageAudiobooksSection(uiState: SettingsUiState, viewModel: SettingsViewModel) {
    val books = uiState.audiobookshelf.downloads
    val layout = remember(books) { storageAudiobooksLayout(books) }
    SectionPaneLayout(
        items = layout.visibleItems(Unit),
        sections = remember(layout) { layout.buildSections(Unit) },
        focusedIndex = uiState.focusedIndex,
        focusToListIndex = { layout.focusToListIndex(it, Unit) },
        itemKey = { it.key },
        isNavItem = { false },
        isHeader = { it is StorageAudiobooksItem.Total },
        onSectionTap = { viewModel.setFocusIndex(it.focusStartIndex) },
        modifier = Modifier.fillMaxSize().padding(Dimens.spacingMd),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) { item ->
        when (item) {
            StorageAudiobooksItem.Empty -> StorageEmptyState(
                title = stringResource(R.string.settings_storage_audiobooks_empty_title),
                message = stringResource(R.string.settings_storage_audiobooks_empty_message)
            )
            StorageAudiobooksItem.Total -> GroupHeader(
                stringResource(R.string.settings_storage_audiobooks_total, formatBytes(books.sumOf { it.downloadedBytes })),
                ruled = true
            )
            is StorageAudiobooksItem.Book -> {
                val index = layout.focusIndexOf(item, Unit)
                StoredAudiobookRow(
                    book = item.download,
                    isFocused = uiState.focusedIndex == index,
                    onClick = {
                        viewModel.setFocusIndex(index)
                        viewModel.audiobookshelfDelegate.requestRemoval(item.download)
                    }
                )
            }
        }
    }
}

@Composable
private fun StoredAudiobookRow(book: AudiobookDownload, isFocused: Boolean, onClick: () -> Unit) {
    ArgosyRow(
        focused = isFocused,
        restFill = true,
        minHeight = Dimens.settingsItemMinHeight,
        onClick = onClick
    ) {
        RowText(
            label = book.title,
            supporting = if (book.isOnDevice) {
                book.author
            } else {
                stringResource(R.string.settings_storage_audiobooks_unfinished)
            },
            focused = isFocused,
            labelMaxLines = 1,
            modifier = Modifier.weight(1f)
        )
        RowValue(text = formatBytes(book.downloadedBytes), focused = isFocused)
    }
}
