package com.nendo.argosy.ui.components.filter

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FilterAltOff
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.ui.components.FocusedScroll
import com.nendo.argosy.ui.components.HintCluster
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.primitives.GroupHeader
import com.nendo.argosy.ui.primitives.OptionItem
import com.nendo.argosy.ui.primitives.Overlay
import com.nendo.argosy.ui.primitives.OverlayTier
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.isShortScreen
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.scrollEdgeFade

data class FilterDrawerCategory(val label: String, val value: String?)

data class FilterDrawerOption(
    val label: String,
    val isSelected: Boolean = false,
    val subtext: String? = null,
    val icon: ImageVector? = null
)

/**
 * What the drawer draws around its options. [summary] is null while nothing is filtered, and
 * [canReset] says whether the current category has something to reset.
 */
data class FilterDrawerUi(
    val summary: String?,
    val categories: List<FilterDrawerCategory>,
    val currentIndex: Int,
    val inOptions: Boolean,
    val showsClearAll: Boolean,
    val isClearAllFocused: Boolean,
    val canReset: Boolean
)

data class FilterDrawerActions(
    val onDismiss: () -> Unit,
    val onCategorySelect: (Int) -> Unit,
    val onReset: () -> Unit,
    val onClearAll: () -> Unit
)

/**
 * The filter drawer: the categories with their current values on the left, and [options] for the
 * focused category on the right. A drawer where the screen is wide enough for it and a full cover
 * where it is not. Visuals only; the host routes input through [FilterCursor.pressed].
 */
@Composable
fun FilterDrawer(
    visible: Boolean,
    ui: FilterDrawerUi,
    actions: FilterDrawerActions,
    options: @Composable (Modifier) -> Unit
) {
    val tokens = ComponentDefaults.FilterDrawer
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val fitsDrawer = tokens.widthDp.dp <= maxWidth * tokens.drawerMaxScreenRatio
        Overlay(
            onDismiss = actions.onDismiss,
            visible = visible,
            tier = if (fitsDrawer) OverlayTier.Drawer else OverlayTier.Takeover,
            maxWidth = tokens.widthDp.dp
        ) {
            FilterDrawerContent(ui = ui, actions = actions, options = options)
        }
    }
}

@Composable
private fun FilterDrawerContent(
    ui: FilterDrawerUi,
    actions: FilterDrawerActions,
    options: @Composable (Modifier) -> Unit
) {
    val tokens = ComponentDefaults.FilterDrawer
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                start = tokens.paddingHorizontalDp.dp,
                end = tokens.paddingHorizontalDp.dp,
                top = if (isShortScreen()) Dimens.spacingMd else tokens.paddingTopDp.dp,
                bottom = Dimens.spacingMd
            )
    ) {
        Text(
            text = stringResource(R.string.library_filter_drawer_title),
            style = type.sectionTitle.copy(fontWeight = FontWeight.Bold),
            color = theme.textPrimary,
            modifier = Modifier.padding(horizontal = Dimens.spacingSm)
        )
        Text(
            text = ui.summary ?: stringResource(R.string.library_filter_none_active),
            style = type.body,
            color = theme.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = Dimens.spacingSm)
        )
        Spacer(modifier = Modifier.height(Dimens.spacingMd))
        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val categoryWidth = filterCategoryWidth(maxWidth)
            Row(horizontalArrangement = Arrangement.spacedBy(tokens.columnGapDp.dp)) {
                FilterCategoryColumn(
                    ui = ui,
                    actions = actions,
                    showsValues = categoryWidth >= tokens.categoryColumnWidthDp.dp,
                    modifier = Modifier.width(categoryWidth).fillMaxHeight()
                )
                Box(
                    modifier = Modifier
                        .width(Dimens.borderThin)
                        .fillMaxHeight()
                        .background(theme.hairlineLow)
                )
                options(Modifier.weight(1f).fillMaxHeight())
            }
        }
        if (ui.canReset) {
            HintCluster(
                hints = listOf(InputButton.Y to stringResource(R.string.library_filter_hint_reset)),
                modifier = Modifier.align(Alignment.End),
                onHintClick = { actions.onReset() }
            )
        }
    }
}

internal fun filterCategoryWidth(available: Dp): Dp {
    val tokens = ComponentDefaults.FilterDrawer
    val beside = available - tokens.categoryColumnWidthDp.dp - tokens.columnGapDp.dp * 2 - Dimens.borderThin
    return if (beside >= tokens.optionsMinWidthDp.dp) {
        tokens.categoryColumnWidthDp.dp
    } else {
        tokens.categoryColumnNarrowDp.dp
    }
}

@Composable
private fun FilterCategoryColumn(
    ui: FilterDrawerUi,
    actions: FilterDrawerActions,
    showsValues: Boolean,
    modifier: Modifier = Modifier
) {
    val theme = LocalArgosyTheme.current
    val tokens = ComponentDefaults.FilterDrawer
    val currentShape = RoundedCornerShape(Dimens.radiusControl)
    val scrollState = rememberScrollState()
    val reduced = reducedMotion()
    LaunchedEffect(ui.currentIndex, ui.isClearAllFocused, scrollState.maxValue) {
        val target = if (ui.isClearAllFocused) {
            scrollState.maxValue
        } else {
            scrollState.maxValue * ui.currentIndex.coerceAtLeast(0) / ui.categories.lastIndex.coerceAtLeast(1)
        }
        if (reduced) scrollState.scrollTo(target) else scrollState.animateScrollTo(target)
    }
    Column(modifier = modifier.scrollEdgeFade(scrollState).verticalScroll(scrollState)) {
        ui.categories.forEachIndexed { index, category ->
            val isCurrent = index == ui.currentIndex
            Box(
                modifier = if (isCurrent && ui.inOptions) {
                    Modifier.background(theme.textPrimary.copy(alpha = tokens.currentCategoryFillAlpha), currentShape)
                } else {
                    Modifier
                }
            ) {
                OptionItem(
                    label = category.label,
                    value = category.value.takeIf { showsValues },
                    isFocused = isCurrent && !ui.inOptions && !ui.isClearAllFocused,
                    labelMaxLines = 1,
                    onClick = { actions.onCategorySelect(index) }
                )
            }
        }
        if (ui.showsClearAll) {
            Spacer(modifier = Modifier.height(Dimens.spacingMd))
            OptionItem(
                label = stringResource(R.string.library_filter_clear_all),
                icon = Icons.Default.FilterAltOff,
                isFocused = ui.isClearAllFocused,
                labelMaxLines = 1,
                onClick = actions.onClearAll
            )
        }
    }
}

/**
 * The option column of a filter drawer. [focusedIndex] is negative while another part of the drawer
 * holds focus, and [header] draws above the list.
 */
@Composable
fun FilterOptionList(
    options: List<FilterDrawerOption>,
    focusedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    header: @Composable () -> Unit = {}
) {
    val listState = rememberLazyListState()
    FocusedScroll(listState = listState, focusedIndex = focusedIndex)
    Column(modifier = modifier) {
        header()
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .scrollEdgeFade(listState)
        ) {
            itemsIndexed(options, key = { index, option -> "$index:${option.label}" }) { index, option ->
                OptionItem(
                    label = option.label,
                    subtext = option.subtext,
                    icon = option.icon,
                    isFocused = index == focusedIndex,
                    isSelected = option.isSelected,
                    labelMaxLines = 1,
                    onClick = { onSelect(index) }
                )
            }
        }
    }
}

@Composable
fun FilterPickHeader(isMultiSelect: Boolean) {
    GroupHeader(
        title = stringResource(
            if (isMultiSelect) R.string.library_filter_pick_any else R.string.library_filter_pick_one
        ),
        modifier = Modifier.padding(vertical = Dimens.spacingXs)
    )
}
