package com.nendo.argosy.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.min
import coil.compose.AsyncImage
import com.nendo.argosy.R
import com.nendo.argosy.ui.common.rememberFileImageModel
import com.nendo.argosy.ui.components.launch.rememberLastShown
import com.nendo.argosy.ui.primitives.FocusIndicators
import com.nendo.argosy.ui.primitives.argosyFocusIndicators
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.SurfaceRole
import com.nendo.argosy.ui.theme.backdrop.LocalSurfaceBackdrop
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.generated.DimensionTokens
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.clickableNoFocus

private val LIST_MAX_WIDTH = ComponentDefaults.FullScreenPicker.listMaxWidthDp.dp
private val ROW_HEIGHT = ComponentDefaults.FullScreenPicker.rowHeightDp.dp
private val SINGLE_LINE_ROW_HEIGHT = DimensionTokens.Layout.menuRowHeight.dp
private val THUMB_WIDTH = ComponentDefaults.FullScreenPicker.thumbWidthDp.dp
private val PREVIEW_WIDTH = ComponentDefaults.FullScreenPicker.previewWidthDp.dp
private val DRAWER_MIN_WIDTH = ComponentDefaults.FullScreenPicker.drawerMinWidthDp.dp
private const val DRAWER_WIDTH_RATIO = ComponentDefaults.FullScreenPicker.drawerWidthRatio
private const val THUMB_ASPECT = 0.7f
private const val COMPACT_TITLE_LINES = 2
private const val COMPACT_SUBTITLE_LINES = 2

/**
 * A single-purpose list drawn full screen over a material scrim, for a screen that does not show
 * the edited grid. Draws [ui] and reports touches; the caller owns every index and routes the
 * gamepad itself.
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
    Scrim(
        color = materialDim(Color.Black.copy(alpha = ComponentDefaults.FullScreenPicker.scrimAlpha)),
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
            PickerBody(
                ui = ui,
                compact = false,
                onSelectTab = onSelectTab,
                onSelectRow = onSelectRow,
                onQueryChange = onQueryChange,
                onOpenKeyboard = onOpenKeyboard,
                onCloseKeyboard = onCloseKeyboard,
                modifier = Modifier
                    .fillMaxHeight()
                    .widthIn(max = LIST_MAX_WIDTH)
                    .weight(1f, fill = false)
                    .clickableNoFocus {}
            )
            ui.previewPath?.let { path ->
                PickerPreview(path = path, modifier = Modifier.align(Alignment.CenterVertically))
            }
        }
    }
}

/**
 * The picker as a full-height drawer on the right edge of the edited screen, over a light scrim
 * that keeps the grid and its live changes readable. Slides in while [ui] is non-null and out once
 * it turns null; a tap outside the drawer calls [onDismiss].
 */
@Composable
fun PickerDrawer(
    ui: FullScreenPickerUi?,
    onSelectTab: (Int) -> Unit,
    onSelectRow: (Int) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    onQueryChange: (String) -> Unit = {},
    onOpenKeyboard: () -> Unit = {},
    onCloseKeyboard: () -> Unit = {}
) {
    val visible = ui != null
    val shown = rememberLastShown(ui, visible)
    val theme = LocalArgosyTheme.current
    val phase = if (reducedMotion()) 0 else Motion.durationSlide
    val scrimFade by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(phase),
        label = "picker-drawer-scrim"
    )
    if (shown == null || (!visible && scrimFade == 0f)) return
    val scrim = materialDim(
        if (theme.isDark) {
            Color.Black.copy(alpha = ComponentDefaults.FullScreenPicker.drawerScrimAlphaDark)
        } else {
            Color.White.copy(alpha = ComponentDefaults.FullScreenPicker.drawerScrimAlphaLight)
        }
    )
    Scrim(
        color = scrim.copy(alpha = scrim.alpha * scrimFade),
        modifier = modifier.fillMaxSize()
    ) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(phase)),
            exit = fadeOut(tween(phase))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickableNoFocus(onClick = onDismiss)
            )
        }
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.CenterEnd
        ) {
            val drawerWidth = min(max(maxWidth * DRAWER_WIDTH_RATIO, DRAWER_MIN_WIDTH), maxWidth)
            AnimatedVisibility(
                visible = visible,
                enter = slideInHorizontally(tween(phase, easing = Motion.argosyEase)) { it },
                exit = slideOutHorizontally(tween(phase, easing = Motion.argosyEase)) { it }
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    shown.previewPath?.let { path ->
                        PickerPreview(path = path, modifier = Modifier.padding(end = Dimens.spacingLg))
                    }
                    PickerBody(
                        ui = shown,
                        compact = true,
                        onSelectTab = onSelectTab,
                        onSelectRow = onSelectRow,
                        onQueryChange = onQueryChange,
                        onOpenKeyboard = onOpenKeyboard,
                        onCloseKeyboard = onCloseKeyboard,
                        modifier = Modifier
                            .width(drawerWidth)
                            .fillMaxHeight()
                            .surfaceMaterial(SurfaceRole.PANEL, base = theme.surfaceBase)
                            .clickableNoFocus {}
                            .padding(
                                start = Dimens.spacingLg,
                                end = Dimens.spacingLg,
                                top = Dimens.spacingLg + frostedVisualChromeHeight + Dimens.spacingSm
                            )
                    )
                }
            }
        }
    }
}

@Composable
private fun PickerBody(
    ui: FullScreenPickerUi,
    compact: Boolean,
    onSelectTab: (Int) -> Unit,
    onSelectRow: (Int) -> Unit,
    onQueryChange: (String) -> Unit,
    onOpenKeyboard: () -> Unit,
    onCloseKeyboard: () -> Unit,
    modifier: Modifier
) {
    Column(modifier = modifier) {
        PickerHeading(ui = ui, compact = compact)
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
                else -> PickerList(ui = ui, compact = compact, onSelectRow = onSelectRow)
            }
        }
        FooterSpacer()
    }
}

@Composable
private fun PickerPreview(path: String, modifier: Modifier) {
    val theme = LocalArgosyTheme.current
    val shape = RoundedCornerShape(Dimens.radiusControl)
    Box(
        modifier = modifier
            .width(PREVIEW_WIDTH)
            .aspectRatio(THUMB_ASPECT)
            .clip(shape)
            .surfaceMaterial(SurfaceRole.PANEL, shape, theme.surfaceRaised)
    ) {
        AsyncImage(
            model = rememberFileImageModel(path),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
private fun PickerHeading(ui: FullScreenPickerUi, compact: Boolean) {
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
            maxLines = if (compact) COMPACT_TITLE_LINES else 1,
            overflow = TextOverflow.Ellipsis
        )
        ui.subtitleRes?.let {
            Text(
                text = stringResource(it),
                style = MaterialTheme.typography.bodyMedium,
                color = theme.textDim,
                maxLines = if (compact) COMPACT_SUBTITLE_LINES else 1,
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
private fun PickerList(ui: FullScreenPickerUi, compact: Boolean, onSelectRow: (Int) -> Unit) {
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
                    compact = compact,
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
private fun PickerRowItem(row: PickerRow, compact: Boolean, isFocused: Boolean, onClick: () -> Unit) {
    val theme = LocalArgosyTheme.current
    val shape = RoundedCornerShape(Dimens.radiusControl)
    val themed = LocalSurfaceBackdrop.current.enabled
    val rowHeight = if (row.isSingleLine) SINGLE_LINE_ROW_HEIGHT else ROW_HEIGHT
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (compact) Modifier.heightIn(min = rowHeight) else Modifier.height(rowHeight))
            .clip(shape)
            .argosyFocusIndicators(
                focused = isFocused,
                indicators = FocusIndicators.ListRow,
                shape = shape
            )
            .clickableNoFocus(onClick = onClick)
            .padding(horizontal = Dimens.spacingSm, vertical = if (compact) Dimens.spacingXs else 0.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        row.checked?.let { PickerCheck(it) }
        PickerThumb(row)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = row.themeTitle?.takeIf { themed }
                    ?: row.title.ifBlank { row.titleRes?.let { stringResource(it) }.orEmpty() },
                style = MaterialTheme.typography.bodyLarge,
                color = if (row.isCurrent) theme.focusAccent else theme.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val subtitle = row.themeSubtitle?.takeIf { themed }
                ?: row.subtitle
                ?: row.subtitleRes?.let { stringResource(it) }
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = theme.textDim,
                    maxLines = if (compact) COMPACT_SUBTITLE_LINES else 1,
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
