package com.nendo.argosy.ui.screens.settings.components

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.libretro.shader.ShaderPickerCatalog
import com.nendo.argosy.libretro.shader.ShaderRegistry
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.ui.components.FocusedScroll
import com.nendo.argosy.ui.primitives.ArgosyRow
import com.nendo.argosy.ui.primitives.BusyIndicator
import com.nendo.argosy.ui.primitives.GroupHeader
import com.nendo.argosy.ui.primitives.RowChevron
import com.nendo.argosy.ui.primitives.RowIcon
import com.nendo.argosy.ui.primitives.RowText
import com.nendo.argosy.ui.screens.settings.LibraryCategory
import com.nendo.argosy.ui.screens.settings.ShaderImportError
import com.nendo.argosy.ui.screens.settings.ShaderPickerAction
import com.nendo.argosy.ui.screens.settings.ShaderPickerRow
import com.nendo.argosy.ui.screens.settings.ShaderRemoteStatus
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.util.scrollEdgeFade

/**
 * What the catalogue reports beside its rows: the libretro library's load state, the shader being
 * downloaded or that failed, and the last file import.
 */
data class ShaderCatalogueStatus(
    val installedIds: Set<String> = emptySet(),
    val downloadingShaderId: String? = null,
    val failedShaderId: String? = null,
    val libraryStatus: ShaderRemoteStatus = ShaderRemoteStatus.IDLE,
    val importing: Boolean = false,
    val importError: ShaderImportError? = null
)

/**
 * The Add Shader catalogue, drawn in the values column. [rows] are the focusable rows of the
 * level on screen; [openCategory] is the library category being browsed, or null at the top
 * level. [focusIndex] is negative while the column does not hold focus.
 */
@Composable
fun ShaderCatalogue(
    rows: List<ShaderPickerRow>,
    openCategory: String?,
    focusIndex: Int,
    status: ShaderCatalogueStatus,
    rowRadius: Dp,
    onItemTap: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = remember(openCategory) { LazyListState() }
    val flatItems = remember(rows, openCategory, status.libraryStatus, status.importing, status.importError) {
        buildCatalogueItems(rows, openCategory, status)
    }
    val focusToListIndex = remember(flatItems) {
        flatItems.withIndex().filter { it.value is CatalogueItem.Row }.map { it.index }
    }
    FocusedScroll(
        listState = listState,
        focusedIndex = focusToListIndex.getOrElse(focusIndex) { 0 }
    )
    val tokens = ComponentDefaults.ShaderChain
    LazyColumn(
        state = listState,
        modifier = modifier.scrollEdgeFade(listState)
    ) {
        items(flatItems, key = { it.key }, contentType = { it::class }) { item ->
            when (item) {
                is CatalogueItem.Header -> GroupHeader(
                    title = item.labelRes?.let { stringResource(it) } ?: item.label.orEmpty(),
                    modifier = Modifier
                        .heightIn(min = tokens.groupHeaderHeightDp.dp)
                        .padding(top = if (item.isFirst) 0.dp else tokens.groupHeaderGapDp.dp)
                )
                is CatalogueItem.Status -> Text(
                    text = item.detail?.let { stringResource(item.labelRes, it) } ?: stringResource(item.labelRes),
                    style = LocalArgosyType.current.caption,
                    color = if (item.isError) {
                        LocalArgosyTheme.current.statusCritical
                    } else {
                        LocalArgosyTheme.current.textSecondary
                    },
                    modifier = Modifier.padding(horizontal = Dimens.spacingSm, vertical = Dimens.spacingXs)
                )
                is CatalogueItem.Row -> CatalogueRow(
                    row = item.row,
                    focused = focusIndex == item.focusIndex,
                    status = status,
                    radius = rowRadius,
                    onClick = { onItemTap(item.focusIndex) }
                )
            }
        }
    }
}

@Composable
private fun CatalogueRow(
    row: ShaderPickerRow,
    focused: Boolean,
    status: ShaderCatalogueStatus,
    radius: Dp,
    onClick: () -> Unit
) {
    val minHeight = ComponentDefaults.ShaderChain.rowHeightDp.dp
    when (row) {
        is ShaderPickerRow.Category -> ArgosyRow(
            focused = focused,
            radius = radius,
            minHeight = minHeight,
            onClick = onClick
        ) {
            RowText(
                label = row.category.builtIn?.let { stringResource(it.labelRes) } ?: row.category.key,
                supporting = categorySubtitle(row.category),
                supportingStyle = LocalArgosyType.current.caption,
                focused = focused,
                labelStyle = LocalArgosyType.current.body,
                labelMaxLines = 1,
                modifier = Modifier.weight(1f)
            )
            if (row.category.installedCount > 0) {
                TrailingFact(
                    pluralStringResource(
                        R.plurals.settings_shader_picker_library_installed,
                        row.category.installedCount,
                        row.category.installedCount
                    )
                )
            }
            RowChevron(focused = focused)
        }
        is ShaderPickerRow.Action -> ArgosyRow(
            focused = focused,
            radius = radius,
            minHeight = minHeight,
            onClick = onClick
        ) {
            RowIcon(icon = row.action.icon, focused = focused, size = Dimens.iconSm)
            RowText(
                label = stringResource(row.action.labelRes),
                focused = focused,
                labelStyle = LocalArgosyType.current.body,
                labelMaxLines = 1,
                modifier = Modifier.weight(1f)
            )
        }
        is ShaderPickerRow.Shader -> {
            val entry = row.entry
            val installed = entry.source == ShaderRegistry.Source.CUSTOM || entry.id in status.installedIds
            ArgosyRow(
                focused = focused,
                radius = radius,
                minHeight = minHeight,
                onClick = onClick
            ) {
                RowText(
                    label = entry.displayName,
                    supporting = entry.description.takeIf { entry.libraryCategory == null },
                    supportingStyle = LocalArgosyType.current.caption,
                    supportingMaxLines = 1,
                    focused = focused,
                    labelStyle = LocalArgosyType.current.body,
                    labelMaxLines = 1,
                    modifier = Modifier.weight(1f)
                )
                when {
                    entry.id == status.downloadingShaderId -> Box(contentAlignment = Alignment.Center) {
                        BusyIndicator(modifier = Modifier.size(Dimens.iconSm))
                    }
                    entry.id == status.failedShaderId -> Text(
                        text = stringResource(R.string.settings_shader_picker_failed_badge),
                        style = LocalArgosyType.current.fact,
                        color = LocalArgosyTheme.current.statusCritical,
                        maxLines = 1
                    )
                    entry.source == ShaderRegistry.Source.CUSTOM ->
                        TrailingFact(stringResource(R.string.settings_shader_picker_custom_badge))
                    !installed -> TrailingFact(stringResource(R.string.settings_shader_picker_download_badge))
                }
            }
        }
    }
}

@Composable
private fun TrailingFact(text: String) {
    Text(
        text = text,
        style = LocalArgosyType.current.fact,
        color = LocalArgosyTheme.current.textSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
private fun categorySubtitle(category: LibraryCategory): String = when {
    category.status == ShaderRemoteStatus.LOADING -> stringResource(R.string.settings_shader_picker_source_loading)
    category.status == ShaderRemoteStatus.FAILED -> stringResource(R.string.settings_shader_picker_source_failed)
    category.presetCount == 0 -> stringResource(R.string.settings_shader_picker_source_empty)
    else -> pluralStringResource(
        R.plurals.settings_shader_picker_library_presets,
        category.presetCount,
        category.presetCount
    )
}

private val ShaderPickerAction.icon: ImageVector
    get() = when (this) {
        ShaderPickerAction.ADD_GITHUB_SOURCE -> Icons.Filled.Add
        ShaderPickerAction.IMPORT_FILE -> Icons.Filled.FileOpen
    }

private val ShaderPickerAction.labelRes: Int
    @StringRes get() = when (this) {
        ShaderPickerAction.ADD_GITHUB_SOURCE -> R.string.settings_shader_picker_action_add_github
        ShaderPickerAction.IMPORT_FILE -> R.string.settings_shader_picker_action_import_file
    }

private sealed class CatalogueItem(val key: String) {
    class Header(
        @StringRes val labelRes: Int?,
        val label: String?,
        key: String,
        val isFirst: Boolean
    ) : CatalogueItem(key)

    class Status(
        @StringRes val labelRes: Int,
        key: String,
        val detail: String? = null,
        val isError: Boolean = false
    ) : CatalogueItem(key)

    class Row(val row: ShaderPickerRow, val focusIndex: Int) : CatalogueItem(row.key)
}

private fun buildCatalogueItems(
    rows: List<ShaderPickerRow>,
    openCategory: String?,
    status: ShaderCatalogueStatus
): List<CatalogueItem> = buildList {
    val header = { labelRes: Int?, label: String?, key: String ->
        add(CatalogueItem.Header(labelRes, label, key, isFirst = isEmpty()))
    }
    val libraryHeader = {
        header(R.string.settings_shader_picker_library_header, null, "header_library")
        remoteStatusLabel(status.libraryStatus)?.let { add(CatalogueItem.Status(it, "status_library")) }
    }
    val openBuiltIn = ShaderPickerCatalog.builtInCategoryOf(openCategory)
    when {
        openBuiltIn != null -> header(openBuiltIn.labelRes, null, "header_open_category")
        openCategory != null -> header(null, openCategory, "header_open_category")
    }
    var previousSection: String? = null
    var libraryStarted = false
    rows.forEachIndexed { index, row ->
        val section = ShaderPickerCatalog.sectionOf(row)
        if (section != previousSection) {
            when {
                ShaderPickerCatalog.isBuiltInSection(row) ->
                    header(R.string.settings_shader_picker_built_in_header, null, "header_built_in")
                openBuiltIn != null -> Unit
                ShaderPickerCatalog.isLibrarySection(row) -> {
                    libraryHeader()
                    libraryStarted = true
                }
                ShaderPickerCatalog.isSourcesSection(row) -> {
                    if (!libraryStarted && remoteStatusLabel(status.libraryStatus) != null) {
                        libraryHeader()
                        libraryStarted = true
                    }
                    header(R.string.settings_shader_picker_sources_header, null, "header_sources")
                    if (status.importing) {
                        add(CatalogueItem.Status(R.string.settings_shader_picker_importing, "status_import"))
                    }
                    status.importError?.let { error ->
                        add(CatalogueItem.Status(error.messageRes, "status_import_error", error.detail, isError = true))
                    }
                }
                row is ShaderPickerRow.Shader -> {
                    val entry = row.entry
                    when {
                        entry.libraryCategory == null ->
                            header(entry.category.labelRes, null, "header_${entry.category.name}")
                        entry.description != null ->
                            header(null, entry.description, "header_sub_${entry.description}")
                    }
                }
            }
            previousSection = section
        }
        add(CatalogueItem.Row(row, index))
    }
}

@StringRes
private fun remoteStatusLabel(status: ShaderRemoteStatus): Int? = when (status) {
    ShaderRemoteStatus.LOADING -> R.string.settings_shader_picker_remote_loading
    ShaderRemoteStatus.FAILED -> R.string.settings_shader_picker_remote_failed
    ShaderRemoteStatus.IDLE, ShaderRemoteStatus.READY -> null
}
