package com.nendo.argosy.ui.screens.setup.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import com.nendo.argosy.ui.primitives.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.ui.components.keyboard.ControllerKeyboardTapTarget
import com.nendo.argosy.ui.primitives.FocusIndicators
import com.nendo.argosy.ui.primitives.argosyFocusIndicators
import com.nendo.argosy.ui.primitives.rowFrameModifier
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

@Composable
private fun focusedLabelColor(focused: Boolean): Color {
    val theme = LocalArgosyTheme.current
    return if (focused) theme.focusLabel else theme.textPrimary
}

/**
 * A single-select row: selected draws an accent icon and title and a trailing check, focus draws
 * the focus fill. A row with [enabled] false is dimmed and takes no tap.
 */
@Composable
fun SetupChoiceRow(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    selected: Boolean,
    focused: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    error: String? = null,
) {
    val theme = LocalArgosyTheme.current
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = rowFrameModifier(
                focused = focused,
                enabled = enabled,
                minHeight = Dimens.menuRowHeightLg,
                onClick = onClick,
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (focused || selected) theme.accentInk else theme.textSecondary,
                modifier = Modifier.size(Dimens.iconMd),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = setupRowTitleStyle(),
                    color = if (selected && !focused) theme.accentInk else focusedLabelColor(focused),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = LocalArgosyType.current.caption,
                        color = theme.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = stringResource(R.string.firstrun_save_sync_option_selected),
                    tint = theme.accentInk,
                    modifier = Modifier.size(Dimens.iconMd),
                )
            }
        }
        if (error != null) SetupErrorLine(error, Modifier.padding(horizontal = Dimens.spacingMd))
    }
}

/**
 * A text field drawn as a row. The value is typed on the controller keyboard; a tap reaches
 * [onOpen], the same path A takes.
 */
@Composable
fun SetupFieldRow(
    label: String,
    value: String,
    placeholder: String?,
    focused: Boolean,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val theme = LocalArgosyTheme.current
    val shape = RoundedCornerShape(Dimens.radiusControl)
    ControllerKeyboardTapTarget(onTap = onOpen, modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = Dimens.menuRowHeightLg)
                .clip(shape)
                .background(theme.surfaceRaised)
                .argosyFocusIndicators(focused = focused, indicators = FocusIndicators.ListRow, shape = shape)
                .padding(horizontal = Dimens.spacingMd, vertical = Dimens.spacingSm),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(text = label, style = setupLabelStyle(), color = theme.textSecondary)
            Text(
                text = value.ifEmpty { placeholder.orEmpty() },
                style = setupValueStyle(),
                color = if (value.isEmpty()) theme.textSecondary else focusedLabelColor(focused),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * A numbered step with a live state chip. [number] null draws an unnumbered step.
 */
@Composable
fun SetupStepCard(
    number: Int?,
    title: String,
    subtitle: String,
    chip: String,
    chipPositive: Boolean,
    focused: Boolean,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
) {
    val theme = LocalArgosyTheme.current
    Row(
        modifier = modifier.then(
            rowFrameModifier(
                focused = focused,
                minHeight = Dimens.menuRowHeightLg,
                onClick = onClick,
            )
        ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd),
    ) {
        when {
            leadingIcon != null -> Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = if (chipPositive) LocalArgosyTheme.current.statusGood else theme.textSecondary,
                modifier = Modifier.size(Dimens.iconMd),
            )
            number != null -> Box(
                modifier = Modifier
                    .size(Dimens.iconLg)
                    .clip(RoundedCornerShape(Dimens.radiusPill))
                    .background(theme.surfaceOverlay),
                contentAlignment = Alignment.Center,
            ) {
                Text(text = number.toString(), style = setupRowTitleStyle(), color = theme.textPrimary)
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = setupRowTitleStyle(), color = focusedLabelColor(focused))
            Text(text = subtitle, style = LocalArgosyType.current.caption, color = theme.textSecondary)
        }
        SetupStateChip(label = chip, positive = chipPositive)
    }
}

@Composable
fun SetupStateChip(label: String, positive: Boolean, modifier: Modifier = Modifier) {
    val theme = LocalArgosyTheme.current
    val success = LocalArgosyTheme.current.statusGood
    Row(
        modifier = modifier
            .height(ComponentDefaults.Setup.chipHeightDp.dp)
            .clip(RoundedCornerShape(Dimens.radiusPill))
            .background(if (positive) success.copy(alpha = ComponentDefaults.Setup.chipGrantedFillAlpha) else theme.surfaceOverlay)
            .padding(horizontal = Dimens.spacingSm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXs),
    ) {
        if (positive) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                tint = success,
                modifier = Modifier.size(Dimens.iconXs),
            )
        }
        Text(
            text = label,
            style = setupLabelStyle(),
            color = if (positive) success else theme.textSecondary,
            maxLines = 1,
        )
    }
}

@Composable
fun SetupErrorLine(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = LocalArgosyType.current.caption,
        color = LocalArgosyTheme.current.statusCritical,
        modifier = modifier.padding(top = Dimens.spacingXs),
    )
}

@Composable
fun SetupSummaryRow(icon: ImageVector, label: String, value: String, modifier: Modifier = Modifier) {
    val theme = LocalArgosyTheme.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(
                min = if (LocalSetupStepFrame.current.compact) Dimens.iconMd + Dimens.spacingSm else Dimens.menuRowHeight
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd),
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = theme.accentInk, modifier = Modifier.size(Dimens.iconSm))
        Text(text = label, style = LocalArgosyType.current.body, color = theme.textSecondary)
        Text(
            text = value,
            style = LocalArgosyType.current.body,
            color = theme.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}
