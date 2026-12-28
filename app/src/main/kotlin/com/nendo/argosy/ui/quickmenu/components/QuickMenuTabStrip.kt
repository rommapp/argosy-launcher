package com.nendo.argosy.ui.quickmenu.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.height
import androidx.compose.ui.text.font.FontWeight
import com.nendo.argosy.ui.primitives.FocusIndicators
import com.nendo.argosy.ui.primitives.argosyFocusIndicators
import com.nendo.argosy.ui.quickmenu.QuickMenuOrb
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.progressColor
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.util.clickableNoFocus

enum class TabStripPlacement { TOP, BOTTOM }

/**
 * The section tabs. [TabStripPlacement.TOP] labels every tab when all labels fit the strip, and
 * the selected tab alone when they do not; it fills the selected tab, with the focus fill while
 * [stripFocused]. [TabStripPlacement.BOTTOM] is the phone bar, labelling the selected tab only.
 */
@Composable
fun QuickMenuTabStrip(
    selectedOrb: QuickMenuOrb,
    placement: TabStripPlacement,
    showRunningDot: Boolean,
    onTabClick: (QuickMenuOrb) -> Unit,
    modifier: Modifier = Modifier,
    stripFocused: Boolean = false
) {
    val top = placement == TabStripPlacement.TOP
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val labelsFit = top && topLabelsWidth(oneLabel = false) <= maxWidth - Dimens.spacingLg * 2
        val tight = top && !labelsFit && topLabelsWidth(oneLabel = true) > maxWidth - Dimens.spacingLg * 2
        val horizontalPadding = when {
            tight -> Dimens.spacingSm
            top -> Dimens.spacingLg
            else -> Dimens.spacingMd
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPadding, vertical = Dimens.spacingSm),
            horizontalArrangement = if (top && !labelsFit) Arrangement.SpaceBetween else Arrangement.spacedBy(Dimens.spacingXs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            QuickMenuOrb.entries.forEach { orb ->
                val isSelected = orb == selectedOrb
                val dot = showRunningDot && orb == QuickMenuOrb.RECENT
                if (top) {
                    TopTab(
                        orb = orb,
                        isSelected = isSelected,
                        isFocused = isSelected && stripFocused,
                        showRunningDot = dot,
                        showLabel = labelsFit || isSelected,
                        padding = if (tight) Dimens.spacingSm else Dimens.spacingMd,
                        onClick = { onTabClick(orb) },
                        modifier = if (labelsFit) Modifier.weight(1f, fill = false) else Modifier
                    )
                } else {
                    BottomTab(orb, isSelected, dot, { onTabClick(orb) }, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun topLabelsWidth(oneLabel: Boolean): Dp {
    val measurer = rememberTextMeasurer()
    val style = LocalArgosyType.current.body.copy(fontWeight = FontWeight.Bold)
    val labels = QuickMenuOrb.entries.map { stringResource(it.labelRes) }
    val density = LocalDensity.current
    return remember(labels, style, density, oneLabel) {
        val widths = labels.map { measurer.measure(it, style).size.width }
        val labelsWidth = with(density) { (if (oneLabel) widths.max() else widths.sum()).toDp() }
        val tabChrome = Dimens.spacingMd * 2 + Dimens.iconSm + Dimens.spacingSm
        labelsWidth + tabChrome * labels.size + Dimens.spacingXs * (labels.size - 1)
    }
}

@Composable
private fun TopTab(
    orb: QuickMenuOrb,
    isSelected: Boolean,
    isFocused: Boolean,
    showRunningDot: Boolean,
    showLabel: Boolean,
    padding: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalArgosyTheme.current
    val shape = RoundedCornerShape(Dimens.radiusControl)
    val ink = when {
        isFocused -> theme.accent
        isSelected -> theme.textPrimary
        else -> theme.textSecondary
    }
    Row(
        modifier = modifier
            .height(Dimens.menuRowHeight)
            .clip(shape)
            .background(if (isSelected && !isFocused) theme.surfaceRaised else Color.Transparent)
            .argosyFocusIndicators(focused = isFocused, indicators = FocusIndicators.TabRow, shape = shape)
            .clickableNoFocus(onClick = onClick)
            .padding(horizontal = padding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        TabIcon(orb = orb, tint = ink, showRunningDot = showRunningDot)
        if (showLabel) {
            Text(
                text = stringResource(orb.labelRes),
                style = LocalArgosyType.current.body.copy(
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold
                ),
                color = if (isSelected) theme.textPrimary else theme.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun BottomTab(
    orb: QuickMenuOrb,
    isSelected: Boolean,
    showRunningDot: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalArgosyTheme.current
    val accent = theme.accent
    val pill = RoundedCornerShape(Dimens.radiusPill)
    Column(
        modifier = modifier
            .clickableNoFocus(onClick = onClick)
            .padding(vertical = Dimens.spacingXs),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
    ) {
        Box(
            modifier = Modifier
                .clip(pill)
                .background(if (isSelected) accent.copy(alpha = QuickMenuTabTokens.chipTintAlpha) else Color.Transparent, pill)
                .padding(horizontal = Dimens.spacingMd, vertical = Dimens.spacingXs),
            contentAlignment = Alignment.Center
        ) {
            TabIcon(orb = orb, tint = if (isSelected) theme.accentInk else theme.textSecondary, showRunningDot = showRunningDot)
        }
        if (isSelected) {
            Text(
                text = stringResource(orb.labelRes),
                style = MaterialTheme.typography.labelSmall,
                color = theme.textPrimary,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Visible
            )
        }
    }
}

private val QuickMenuTabTokens = ComponentDefaults.QuickMenu

@Composable
private fun TabIcon(orb: QuickMenuOrb, tint: Color, showRunningDot: Boolean) {
    Box {
        Icon(
            imageVector = orb.icon,
            contentDescription = stringResource(orb.labelRes),
            tint = tint,
            modifier = Modifier.size(Dimens.iconSm)
        )
        if (showRunningDot) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(Dimens.spacingSm)
                    .background(LocalArgosyTheme.current.progressColor, CircleShape)
            )
        }
    }
}
