package com.nendo.argosy.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.nendo.argosy.R
import com.nendo.argosy.ui.common.rememberFileImageModel
import com.nendo.argosy.ui.primitives.FocusIndicators
import com.nendo.argosy.ui.primitives.argosyFocusIndicators
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.SurfaceRole
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.util.clickableNoFocus

private val LIST_MAX_WIDTH = ComponentDefaults.FullScreenPicker.listMaxWidthDp.dp
private val ROW_HEIGHT = ComponentDefaults.FullScreenPicker.rowHeightDp.dp
private val THUMB_WIDTH = ComponentDefaults.FullScreenPicker.thumbWidthDp.dp
private val PREVIEW_WIDTH = ComponentDefaults.FullScreenPicker.previewWidthDp.dp
private const val SCRIM_ALPHA = ComponentDefaults.FullScreenPicker.scrimAlpha
private const val THUMB_ASPECT = 0.7f

/**
 * A single-purpose list drawn over the live grid, which stays visible dimmed behind it. Draws [ui]
 * and reports touches; the caller owns every index and routes the gamepad itself, so the same
 * picker can be drawn on any screen.
 */
@Composable
fun FullScreenPicker(
    ui: FullScreenPickerUi,
    onSelectTab: (Int) -> Unit,
    onSelectRow: (Int) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    onQueryChange: (String) -> Unit = {},
    onOpenKeyboard: () -> Unit = {},
    onCloseKeyboard: () -> Unit = {}
) {
    val theme = LocalArgosyTheme.current
    Scrim(
        color = Color.Black.copy(alpha = SCRIM_ALPHA),
        modifier = modifier
            .fillMaxSize()
            .clickableNoFocus(onClick = onDismiss)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = Dimens.spacingLg,
                    end = Dimens.spacingLg,
                    top = Dimens.spacingLg + frostedVisualChromeHeight + Dimens.spacingSm,
                    bottom = Dimens.spacingLg
                ),
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingLg, Alignment.CenterHorizontally)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .widthIn(max = LIST_MAX_WIDTH)
                    .weight(1f, fill = false)
                    .clickableNoFocus {}
            ) {
                PickerHeading(ui)
                if (ui.showsTabs) {
                    PickerTabs(
                        tabs = ui.tabs,
                        tabIndex = ui.tabIndex,
                        focused = ui.tabsFocused,
                        onSelectTab = onSelectTab
                    )
                }
                ui.search?.let { search ->
                    ModalSearchField(
                        query = search.query,
                        onQueryChange = onQueryChange,
                        keyboardOpen = search.keyboardOpen,
                        onOpenKeyboard = onOpenKeyboard,
                        onCloseKeyboard = onCloseKeyboard,
                        focused = search.focused,
                        placeholder = search.placeholderRes?.let { stringResource(it) }
                            ?: stringResource(R.string.ui_modal_search_placeholder),
                        modifier = Modifier.padding(bottom = Dimens.spacingSm)
                    )
                }
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when {
                        ui.isLoading -> PickerMessage(stringResource(R.string.ui_page_chooser_loading))
                        ui.rows.isEmpty() -> PickerMessage(stringResource(ui.emptyRes))
                        else -> PickerList(ui = ui, onSelectRow = onSelectRow)
                    }
                }
                FooterSpacer()
            }
            if (ui.previewPath != null) {
                Box(
                    modifier = Modifier
                        .width(PREVIEW_WIDTH)
                        .aspectRatio(THUMB_ASPECT)
                        .align(Alignment.CenterVertically)
                        .clip(RoundedCornerShape(Dimens.radiusControl))
                        .surfaceMaterial(SurfaceRole.PANEL, RoundedCornerShape(Dimens.radiusControl), theme.surfaceRaised)
                ) {
                    AsyncImage(
                        model = rememberFileImageModel(ui.previewPath),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }
}

@Composable
private fun PickerHeading(ui: FullScreenPickerUi) {
    val theme = LocalArgosyTheme.current
    val title = ui.title.ifBlank { ui.titleRes?.let { stringResource(it) }.orEmpty() }
    Column(
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs),
        modifier = Modifier.padding(bottom = Dimens.spacingMd)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            color = theme.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        ui.subtitleRes?.let {
            Text(
                text = stringResource(it),
                style = MaterialTheme.typography.bodyMedium,
                color = theme.textDim,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PickerTabs(
    tabs: List<PickerTab>,
    tabIndex: Int,
    focused: Boolean,
    onSelectTab: (Int) -> Unit
) {
    val theme = LocalArgosyTheme.current
    val shape = RoundedCornerShape(Dimens.radiusControl)
    val listState = rememberLazyListState()
    LaunchedEffect(tabIndex) {
        if (tabIndex in tabs.indices) listState.animateScrollToItem(tabIndex)
    }
    LazyRow(
        state = listState,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = Dimens.spacingSm),
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        itemsIndexed(tabs, key = { _, tab -> tab.key }) { index, tab ->
            val current = index == tabIndex
            Text(
                text = stringResource(tab.labelRes),
                style = MaterialTheme.typography.titleSmall,
                color = if (current) theme.focusAccent else theme.textDim,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .clip(shape)
                    .argosyFocusIndicators(
                        focused = current && focused,
                        indicators = FocusIndicators.ListRow,
                        shape = shape
                    )
                    .then(if (current) Modifier.surfaceMaterial(SurfaceRole.PANEL, shape, theme.surfaceRaised) else Modifier)
                    .clickableNoFocus { onSelectTab(index) }
                    .padding(horizontal = Dimens.spacingMd, vertical = Dimens.spacingSm)
            )
        }
    }
}

@Composable
private fun PickerList(ui: FullScreenPickerUi, onSelectRow: (Int) -> Unit) {
    val listState = rememberLazyListState()
    FocusedScroll(listState = listState, focusedIndex = if (ui.listFocused) ui.focusIndex else -1)
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(Dimens.listGap)
    ) {
        itemsIndexed(ui.rows, key = { _, row -> row.key }) { index, row ->
            if (row.isHeader) {
                PickerHeader(row)
            } else {
                PickerRowItem(
                    row = row,
                    isFocused = ui.listFocused && index == ui.focusIndex,
                    onClick = { onSelectRow(index) }
                )
            }
        }
    }
}

@Composable
private fun PickerHeader(row: PickerRow) {
    Text(
        text = row.title.ifBlank { row.titleRes?.let { stringResource(it) }.orEmpty() },
        style = MaterialTheme.typography.labelMedium,
        color = LocalArgosyTheme.current.textDim,
        modifier = Modifier.padding(top = Dimens.spacingSm, start = Dimens.spacingSm)
    )
}

@Composable
private fun PickerRowItem(row: PickerRow, isFocused: Boolean, onClick: () -> Unit) {
    val theme = LocalArgosyTheme.current
    val shape = RoundedCornerShape(Dimens.radiusControl)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(ROW_HEIGHT)
            .clip(shape)
            .argosyFocusIndicators(
                focused = isFocused,
                indicators = FocusIndicators.ListRow,
                selected = row.isCurrent,
                shape = shape
            )
            .clickableNoFocus(onClick = onClick)
            .padding(horizontal = Dimens.spacingSm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        row.checked?.let { PickerCheck(it) }
        PickerThumb(row)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = row.title.ifBlank { row.titleRes?.let { stringResource(it) }.orEmpty() },
                style = MaterialTheme.typography.bodyLarge,
                color = theme.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val subtitle = row.subtitle ?: row.subtitleRes?.let { stringResource(it) }
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = theme.textDim,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (row.needsDownload) {
            Icon(
                imageVector = Icons.Outlined.Download,
                contentDescription = null,
                tint = theme.textDim,
                modifier = Modifier.size(Dimens.iconSm)
            )
        }
        if (row.isCurrent) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                tint = theme.focusAccent,
                modifier = Modifier.size(Dimens.iconSm)
            )
        }
    }
}

@Composable
private fun PickerCheck(checked: Boolean) {
    val theme = LocalArgosyTheme.current
    Box(
        modifier = Modifier
            .size(Dimens.iconSm)
            .clip(RoundedCornerShape(Dimens.radiusSm))
            .background(if (checked) theme.focusAccent else theme.surfaceRaised),
        contentAlignment = Alignment.Center
    ) {
        if (checked) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                tint = theme.textPrimary,
                modifier = Modifier.size(Dimens.iconXs)
            )
        }
    }
}

@Composable
private fun PickerThumb(row: PickerRow) {
    val appIcon = row.packageName?.let { com.nendo.argosy.ui.coil.AppIconData(it) }
    val poster = row.posterUrl?.takeIf { it.isNotBlank() }
    val file = rememberFileImageModel(row.imagePath)
    if (appIcon == null && poster == null && file == null) return
    Box(
        modifier = Modifier
            .width(THUMB_WIDTH)
            .aspectRatio(THUMB_ASPECT)
            .clip(RoundedCornerShape(Dimens.radiusSm))
            .surfaceMaterial(SurfaceRole.PANEL, RoundedCornerShape(Dimens.radiusSm), LocalArgosyTheme.current.surfaceRaised)
    ) {
        AsyncImage(
            model = appIcon ?: poster ?: file,
            contentDescription = null,
            contentScale = if (appIcon != null) ContentScale.Fit else ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
private fun PickerMessage(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = LocalArgosyTheme.current.textDim,
        modifier = Modifier.padding(Dimens.spacingMd)
    )
}

