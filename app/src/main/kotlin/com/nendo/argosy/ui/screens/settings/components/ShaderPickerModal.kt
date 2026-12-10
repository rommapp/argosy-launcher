package com.nendo.argosy.ui.screens.settings.components

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.libretro.shader.ShaderPickerCatalog
import com.nendo.argosy.libretro.shader.ShaderRegistry
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.ui.components.FocusedScroll
import com.nendo.argosy.ui.components.FooterHints
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.components.ModalBackdrop
import com.nendo.argosy.ui.input.ModalPresenceEffect
import com.nendo.argosy.ui.screens.settings.LibraryCategory
import com.nendo.argosy.ui.screens.settings.ShaderImportError
import com.nendo.argosy.ui.screens.settings.ShaderPickerAction
import com.nendo.argosy.ui.screens.settings.ShaderPickerRow
import com.nendo.argosy.ui.screens.settings.ShaderRemoteStatus
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.components.materialScrim
import com.nendo.argosy.ui.components.surfaceMaterial
import com.nendo.argosy.ui.theme.SurfaceRole
import com.nendo.argosy.ui.util.clickableNoFocus

/**
 * The Add Shader picker. [rows] are the focusable rows of the level on screen; [openCategory] is
 * the library category being browsed, or null at the top level. [libraryStatus] is the libretro
 * library's load state; [importing] and [importError] report the last file import.
 */
@Composable
fun ShaderPickerModal(
    rows: List<ShaderPickerRow>,
    openCategory: String?,
    focusIndex: Int,
    installedIds: Set<String>,
    downloadingShaderId: String?,
    failedShaderId: String?,
    libraryStatus: ShaderRemoteStatus,
    importing: Boolean,
    importError: ShaderImportError?,
    onConfirm: () -> Unit,
    onBack: () -> Unit,
    onDismiss: () -> Unit,
    onRemoveSource: () -> Unit,
    onItemTap: (Int) -> Unit
) {
    val listState = remember(openCategory) { LazyListState() }

    val flatItems = remember(rows, libraryStatus, importing, importError) {
        buildItems(rows, libraryStatus, importing, importError)
    }
    val focusedRow = rows.getOrNull(focusIndex)
    val focusedSource = (focusedRow as? ShaderPickerRow.Category)?.category?.isUserSource == true

    val focusToListIndex = remember(flatItems) {
        flatItems.withIndex()
            .filter { it.value is ShaderListItem.Row }
            .map { it.index }
    }

    val hasSections = remember(rows) { ShaderPickerCatalog.sectionStarts(rows).size > 1 }

    FocusedScroll(
        listState = listState,
        focusedIndex = focusToListIndex.getOrElse(focusIndex) { focusIndex }
    )

    ModalPresenceEffect()
    val overlayColor = materialScrim()

    ModalBackdrop(color = overlayColor, onDismiss = onDismiss) {
        val maxModalHeight = maxHeight * 0.9f

        Column(
            modifier = Modifier
                .width(Dimens.modalWidthLg)
                .heightIn(max = maxModalHeight)
                .clip(RoundedCornerShape(Dimens.radiusContainer))
                .surfaceMaterial(SurfaceRole.PANEL, RoundedCornerShape(Dimens.radiusContainer))
                .clickableNoFocus(enabled = false) {}
                .padding(Dimens.spacingLg),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
        ) {
            Text(
                text = openCategory ?: stringResource(R.string.settings_shader_picker_title),
                style = MaterialTheme.typography.labelLarge,
                color = LocalArgosyTheme.current.accentInk
            )

            Spacer(modifier = Modifier.height(Dimens.spacingSm))

            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
            ) {
                items(flatItems, key = { it.key }) { item ->
                    when (item) {
                        is ShaderListItem.Header -> PickerHeader(
                            text = item.labelRes?.let { stringResource(it) } ?: item.label.orEmpty()
                        )
                        is ShaderListItem.Status -> {
                            Text(
                                text = item.detail?.let { stringResource(item.labelRes, it) }
                                    ?: stringResource(item.labelRes),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (item.isError) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.padding(
                                    horizontal = Dimens.spacingMd,
                                    vertical = Dimens.spacingXs
                                )
                            )
                        }
                        is ShaderListItem.Row -> {
                            val isFocused = focusIndex == item.focusIndex
                            val onClick = { onItemTap(item.focusIndex) }
                            when (val row = item.row) {
                                is ShaderPickerRow.Category -> LibraryCategoryEntry(
                                    category = row.category,
                                    isFocused = isFocused,
                                    onClick = onClick
                                )
                                is ShaderPickerRow.Action -> PickerActionEntry(
                                    action = row.action,
                                    isFocused = isFocused,
                                    onClick = onClick
                                )
                                is ShaderPickerRow.Shader -> ShaderPickerEntry(
                                    entry = row.entry,
                                    isFocused = isFocused,
                                    isInstalled = row.entry.source == ShaderRegistry.Source.CUSTOM ||
                                        row.entry.id in installedIds,
                                    isDownloading = row.entry.id == downloadingShaderId,
                                    hasFailed = row.entry.id == failedShaderId,
                                    onClick = onClick
                                )
                            }
                        }
                    }
                }
            }

            FooterHints(
                hints = buildList {
                    if (hasSections) {
                        add(InputButton.LB_RB to stringResource(R.string.settings_shader_picker_hint_section))
                    }
                    if (focusedSource) {
                        add(InputButton.X to stringResource(R.string.settings_shader_picker_hint_remove_source))
                    }
                    add(InputButton.A to stringResource(R.string.settings_shader_picker_hint_add))
                    add(InputButton.B to stringResource(R.string.settings_shader_picker_hint_cancel))
                },
                onHintClick = { button ->
                    when (button) {
                        InputButton.A -> onConfirm()
                        InputButton.B -> onBack()
                        InputButton.X -> onRemoveSource()
                        else -> Unit
                    }
                }
            )
        }
    }
}

@Composable
private fun PickerHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = LocalArgosyTheme.current.accentInk,
        modifier = Modifier.padding(
            top = Dimens.spacingSm,
            bottom = Dimens.spacingXs
        )
    )
}

@Composable
private fun LibraryCategoryEntry(
    category: LibraryCategory,
    isFocused: Boolean,
    onClick: () -> Unit
) {
    val textColor = if (isFocused) LocalArgosyTheme.current.focusLabel else MaterialTheme.colorScheme.onSurface
    val subtitle = when {
        category.status == ShaderRemoteStatus.LOADING -> stringResource(R.string.settings_shader_picker_source_loading)
        category.status == ShaderRemoteStatus.FAILED -> stringResource(R.string.settings_shader_picker_source_failed)
        category.presetCount == 0 -> stringResource(R.string.settings_shader_picker_source_empty)
        else -> pluralStringResource(
            R.plurals.settings_shader_picker_library_presets,
            category.presetCount,
            category.presetCount
        )
    }
    PickerRowFrame(isFocused = isFocused, onClick = onClick) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = category.key,
                style = MaterialTheme.typography.bodyMedium,
                color = textColor
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = textColor.copy(alpha = 0.7f)
            )
        }
        if (category.installedCount > 0) {
            Text(
                text = pluralStringResource(
                    R.plurals.settings_shader_picker_library_installed,
                    category.installedCount,
                    category.installedCount
                ),
                style = MaterialTheme.typography.labelSmall,
                color = textColor.copy(alpha = 0.5f)
            )
        }
    }
}

@Composable
private fun PickerActionEntry(
    action: ShaderPickerAction,
    isFocused: Boolean,
    onClick: () -> Unit
) {
    val textColor = if (isFocused) LocalArgosyTheme.current.focusLabel else MaterialTheme.colorScheme.onSurface
    val icon = when (action) {
        ShaderPickerAction.ADD_GITHUB_SOURCE -> Icons.Filled.Add
        ShaderPickerAction.IMPORT_FILE -> Icons.Filled.FileOpen
    }
    val label = when (action) {
        ShaderPickerAction.ADD_GITHUB_SOURCE -> stringResource(R.string.settings_shader_picker_action_add_github)
        ShaderPickerAction.IMPORT_FILE -> stringResource(R.string.settings_shader_picker_action_import_file)
    }
    PickerRowFrame(isFocused = isFocused, onClick = onClick) {
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = textColor,
                modifier = Modifier.size(Dimens.iconSm)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = textColor
            )
        }
    }
}

@Composable
private fun ShaderPickerEntry(
    entry: ShaderRegistry.ShaderEntry,
    isFocused: Boolean,
    isInstalled: Boolean,
    isDownloading: Boolean,
    hasFailed: Boolean,
    onClick: () -> Unit
) {
    val textColor = if (isFocused) {
        LocalArgosyTheme.current.focusLabel
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val nameAlpha = if (isInstalled) 1f else 0.6f
    val description = entry.description.takeIf { entry.libraryCategory == null }

    PickerRowFrame(isFocused = isFocused, onClick = onClick) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.displayName,
                style = MaterialTheme.typography.bodyMedium,
                color = textColor.copy(alpha = nameAlpha)
            )
            description?.let { desc ->
                Text(
                    text = desc,
                    style = MaterialTheme.typography.bodySmall,
                    color = textColor.copy(alpha = 0.7f * nameAlpha)
                )
            }
        }
        when {
            isDownloading -> {
                CircularProgressIndicator(
                    modifier = Modifier.size(Dimens.iconXs),
                    strokeWidth = Dimens.borderMedium,
                    color = textColor.copy(alpha = 0.5f)
                )
            }
            hasFailed -> {
                Text(
                    text = stringResource(R.string.settings_shader_picker_failed_badge),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            entry.source == ShaderRegistry.Source.CUSTOM -> {
                Text(
                    text = stringResource(R.string.settings_shader_picker_custom_badge),
                    style = MaterialTheme.typography.labelSmall,
                    color = textColor.copy(alpha = 0.5f)
                )
            }
            !isInstalled -> {
                Text(
                    text = stringResource(R.string.settings_shader_picker_download_badge),
                    style = MaterialTheme.typography.labelSmall,
                    color = textColor.copy(alpha = 0.4f)
                )
            }
        }
    }
}

@Composable
private fun PickerRowFrame(
    isFocused: Boolean,
    onClick: () -> Unit,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit
) {
    val bgColor = if (isFocused) LocalArgosyTheme.current.accent.copy(alpha = 0.15f) else Color.Transparent
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Dimens.radiusSmall))
            .background(bgColor)
            .clickableNoFocus(onClick = onClick)
            .padding(horizontal = Dimens.spacingMd, vertical = Dimens.spacingSm)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )
    }
}

private sealed class ShaderListItem(val key: String) {
    class Header(@StringRes val labelRes: Int?, val label: String?, key: String) : ShaderListItem(key)
    class Status(
        @StringRes val labelRes: Int,
        key: String,
        val detail: String? = null,
        val isError: Boolean = false
    ) : ShaderListItem(key)
    class Row(val row: ShaderPickerRow, val focusIndex: Int) : ShaderListItem(row.key)
}

private fun buildItems(
    rows: List<ShaderPickerRow>,
    libraryStatus: ShaderRemoteStatus,
    importing: Boolean,
    importError: ShaderImportError?
): List<ShaderListItem> = buildList {
    val libraryHeader = { add(ShaderListItem.Header(R.string.settings_shader_picker_library_header, null, "header_library")) }
    val libraryStatusRow = {
        remoteStatusLabel(libraryStatus)?.let { add(ShaderListItem.Status(it, "status_library")) }
    }
    var previousSection: String? = null
    var libraryStarted = false
    rows.forEachIndexed { index, row ->
        val section = ShaderPickerCatalog.sectionOf(row)
        if (section != previousSection) {
            when {
                ShaderPickerCatalog.isLibrarySection(row) -> {
                    libraryHeader()
                    libraryStatusRow()
                    libraryStarted = true
                }
                ShaderPickerCatalog.isSourcesSection(row) -> {
                    if (!libraryStarted && remoteStatusLabel(libraryStatus) != null) {
                        libraryHeader()
                        libraryStatusRow()
                        libraryStarted = true
                    }
                    add(ShaderListItem.Header(R.string.settings_shader_picker_sources_header, null, "header_sources"))
                    if (importing) {
                        add(ShaderListItem.Status(R.string.settings_shader_picker_importing, "status_import"))
                    }
                    importError?.let { error ->
                        add(ShaderListItem.Status(error.messageRes, "status_import_error", error.detail, isError = true))
                    }
                }
                row is ShaderPickerRow.Shader -> {
                    val entry = row.entry
                    when {
                        entry.libraryCategory == null ->
                            add(ShaderListItem.Header(entry.category.labelRes, null, "header_${entry.category.name}"))
                        entry.description != null ->
                            add(ShaderListItem.Header(null, entry.description, "header_sub_${entry.description}"))
                    }
                }
            }
            previousSection = section
        }
        add(ShaderListItem.Row(row, index))
    }
}

@StringRes
private fun remoteStatusLabel(status: ShaderRemoteStatus): Int? = when (status) {
    ShaderRemoteStatus.LOADING -> R.string.settings_shader_picker_remote_loading
    ShaderRemoteStatus.FAILED -> R.string.settings_shader_picker_remote_failed
    ShaderRemoteStatus.IDLE, ShaderRemoteStatus.READY -> null
}

fun shaderPickerMaxFocusIndex(shaders: List<ShaderRegistry.ShaderEntry>): Int =
    (shaders.size - 1).coerceAtLeast(0)
