package com.nendo.argosy.ui.screens.gamedetail.modals

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.data.emulator.VariantOption
import com.nendo.argosy.data.model.VariantCategory
import androidx.compose.runtime.remember
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.ui.common.parseRomFileName
import com.nendo.argosy.ui.components.FocusedScroll
import com.nendo.argosy.ui.components.parseGameTitle
import com.nendo.argosy.ui.components.Modal
import com.nendo.argosy.ui.screens.gamedetail.components.OptionItem
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme

private const val VARIANT_TAG_SEPARATOR = " • "

fun isActiveVariant(variant: VariantOption, activeFileId: Long?): Boolean =
    variant.isDownloaded && variant.fileId == activeFileId

@Composable
fun VariantPickerModal(
    variants: List<VariantOption>,
    focusIndex: Int,
    onSelectVariant: (Long?) -> Unit,
    onDownloadVariant: ((Long) -> Unit)? = null,
    activeFileId: Long? = null,
    showActiveMarker: Boolean = false,
    onDismiss: () -> Unit
) {
    Modal(
        title = stringResource(R.string.gamedetail_variant_picker_title),
        subtitle = stringResource(R.string.gamedetail_variant_picker_subtitle),
        onDismiss = onDismiss
    ) {
        val listState = rememberLazyListState()
        FocusedScroll(listState = listState, focusedIndex = focusIndex)

        val sorted = variants.sortedBy { VariantCategory.fromKey(it.category).sortOrder }

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f, fill = false)
        ) {
            sorted.forEachIndexed { index, variant ->
                val category = VariantCategory.fromKey(variant.category)
                val prevCategory = sorted.getOrNull(index - 1)?.let { VariantCategory.fromKey(it.category) }
                if (category != prevCategory) {
                    item(key = "header_${category.key}") {
                        Text(
                            text = stringResource(category.labelRes),
                            style = MaterialTheme.typography.labelMedium,
                            color = LocalArgosyTheme.current.accentInk,
                            modifier = Modifier.padding(
                                top = Dimens.spacingMd,
                                bottom = Dimens.spacingXs,
                                start = Dimens.spacingSm
                            )
                        )
                    }
                }
                item(key = "variant_${variant.fileId ?: "primary"}") {
                    val original = stringResource(R.string.gamedetail_variant_picker_original)
                    val parts = remember(variant.fileName) {
                        parseRomFileName(variant.fileName)
                    }
                    val parsedTitle = remember(parts.title) { parseGameTitle(parts.title) }
                    val isOriginal = variant.fileId == null
                    val label = if (isOriginal) original else parsedTitle.gameName
                    val series = if (isOriginal) null else parsedTitle.seriesName
                    val subtext = parts.formatAndTags
                        .takeIf { !isOriginal && it.isNotEmpty() }
                        ?.joinToString(VARIANT_TAG_SEPARATOR)
                    val downloaded = variant.isDownloaded
                    val canDownload = !downloaded && variant.fileId != null && onDownloadVariant != null
                    OptionItem(
                        label = label,
                        series = series,
                        subtext = subtext,
                        trailingIcon = when {
                            !downloaded && canDownload -> Icons.Default.Download
                            !downloaded -> Icons.Default.CloudOff
                            variant.isMultiDisc -> Icons.Default.Album
                            else -> null
                        },
                        trailingTint = if (!downloaded && canDownload) LocalArgosyTheme.current.accentInk else null,
                        isFocused = focusIndex == index,
                        isSelected = showActiveMarker && isActiveVariant(variant, activeFileId),
                        isEnabled = downloaded || canDownload,
                        onClick = {
                            if (downloaded) {
                                onSelectVariant(variant.fileId)
                            } else if (canDownload) {
                                onDownloadVariant!!(variant.fileId!!)
                            }
                        }
                    )
                }
            }
        }
    }
}

