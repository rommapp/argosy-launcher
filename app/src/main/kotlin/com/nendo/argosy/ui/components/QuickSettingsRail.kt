package com.nendo.argosy.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import com.nendo.argosy.ui.primitives.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nendo.argosy.ui.primitives.FocusIndicators
import com.nendo.argosy.ui.primitives.argosyFocusIndicators
import com.nendo.argosy.ui.primitives.rowIconTint
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.util.clickableNoFocus

/**
 * False while the quick panel's page rail holds focus. A page drawn in the panel shows none of its
 * rows as focused then.
 */
val LocalQuickPanelRowsFocused = compositionLocalOf { true }

internal val LocalQuickPanelNarrow = compositionLocalOf { false }

private val railItemSize: Dp get() = ComponentDefaults.QuickPanel.railItemDp.dp
private val railItemGap: Dp get() = ComponentDefaults.QuickPanel.railGapDp.dp

@Composable
internal fun QuickSettingsRail(
    pages: List<QuickSettingsPage>,
    activePage: QuickSettingsPage,
    focused: Boolean,
    onPageSelect: (QuickSettingsPage) -> Unit,
    modifier: Modifier = Modifier,
    onStart: Boolean = false
) {
    val theme = LocalArgosyTheme.current
    val divider: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .width(Dimens.borderThin)
                .fillMaxHeight()
                .background(theme.hairlineLow)
        )
    }
    Row(
        modifier = modifier
            .width(Dimens.quickPanelRailWidth)
            .fillMaxHeight()
    ) {
        if (!onStart) divider()
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(top = ComponentDefaults.QuickPanel.railTopPaddingDp.dp - railItemGap / 2),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            pages.forEach { page ->
                key(page) {
                    QuickSettingsRailItem(
                        page = page,
                        isCurrent = page == activePage,
                        isFocused = focused && page == activePage,
                        onClick = { onPageSelect(page) }
                    )
                }
            }
        }
        if (onStart) divider()
    }
}

@Composable
private fun QuickSettingsRailItem(
    page: QuickSettingsPage,
    isCurrent: Boolean,
    isFocused: Boolean,
    onClick: () -> Unit
) {
    val theme = LocalArgosyTheme.current
    val shape = RoundedCornerShape(Dimens.radiusControl)
    val restFill = if (isCurrent && !isFocused) {
        Modifier.background(
            theme.textPrimary.copy(alpha = ComponentDefaults.QuickPanel.railCurrentFillAlpha),
            shape
        )
    } else {
        Modifier
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(railItemSize + railItemGap)
            .clickableNoFocus(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(railItemSize)
                .then(restFill)
                .argosyFocusIndicators(
                    focused = isFocused,
                    indicators = FocusIndicators.NavRow,
                    shape = shape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isCurrent) page.icon else page.outlineIcon,
                contentDescription = stringResource(page.titleRes),
                tint = when {
                    isFocused -> rowIconTint(focused = true)
                    isCurrent -> theme.textPrimary
                    else -> theme.textFaint
                },
                modifier = Modifier.size(ComponentDefaults.QuickPanel.railIconDp.dp)
            )
        }
    }
}
