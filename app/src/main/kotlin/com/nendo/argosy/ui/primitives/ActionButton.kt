package com.nendo.argosy.ui.primitives

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.PixelLook
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.util.clickableNoFocus
import com.nendo.argosy.ui.util.pressScale

/**
 * The app's button. [primary] is the accent-filled look, whose focus border is drawn outside the
 * bounds by [gappedBorderOutset]. [destructive] is the critical look and wins over [primary].
 * [onArt] marks a button that sits directly on game art. The labelled form takes `raised`, the
 * resting fill of a button with no row behind it, such as a page header action.
 */
@Composable
fun ActionButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    focused: Boolean = false,
    primary: Boolean = false,
    accentColor: Color? = null,
    enabled: Boolean = true,
    destructive: Boolean = false,
    onArt: Boolean = false,
    content: @Composable RowScope.() -> Unit,
) {
    ActionButtonSurface(
        onClick = onClick,
        modifier = modifier
            .heightIn(min = Dimens.buttonHeight),
        focused = focused,
        primary = primary,
        accentColor = accentColor,
        enabled = enabled,
        destructive = destructive,
        onArt = onArt,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = Dimens.buttonPaddingH, vertical = Dimens.buttonPaddingV),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            content = content,
        )
    }
}

@Composable
fun ActionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    focused: Boolean = false,
    primary: Boolean = false,
    accentColor: Color? = null,
    enabled: Boolean = true,
    glyph: InputButton? = null,
    icon: ImageVector? = null,
    destructive: Boolean = false,
    onArt: Boolean = false,
    raised: Boolean = false,
) {
    val labelColor = actionButtonLabelColor(
        focused = focused,
        primary = primary,
        enabled = enabled,
        destructive = destructive,
    )
    ActionButton(
        onClick = onClick,
        modifier = modifier.raisedButtonFill(raised),
        focused = focused,
        primary = primary,
        accentColor = accentColor,
        enabled = enabled,
        destructive = destructive,
        onArt = onArt,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = actionButtonIconColor(
                    focused = focused,
                    primary = primary,
                    accentColor = accentColor,
                    enabled = enabled,
                    destructive = destructive,
                ),
                modifier = Modifier.size(ComponentDefaults.ActionButton.iconSize.dp),
            )
            Spacer(modifier = Modifier.width(ComponentDefaults.ActionButton.iconGap.dp))
        }
        Text(
            text = label,
            style = LocalArgosyType.current.body.copy(fontWeight = FontWeight.Bold),
            color = labelColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (glyph != null) {
            Spacer(modifier = Modifier.width(Dimens.spacingSm))
            InputGlyph(button = glyph, tint = labelColor)
        }
    }
}

@Composable
fun IconActionButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    focused: Boolean = false,
    primary: Boolean = false,
    enabled: Boolean = true,
    destructive: Boolean = false,
    onArt: Boolean = false,
    tint: Color? = null,
) {
    ActionButtonSurface(
        onClick = onClick,
        modifier = modifier.size(ComponentDefaults.ActionButton.iconOnlySize.dp),
        focused = focused,
        primary = primary,
        accentColor = null,
        enabled = enabled,
        destructive = destructive,
        onArt = onArt,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint ?: actionButtonIconColor(
                focused = focused,
                primary = primary,
                enabled = enabled,
                destructive = destructive,
            ),
            modifier = Modifier.size(ComponentDefaults.ActionButton.iconSize.dp),
        )
    }
}

@Composable
internal fun Modifier.raisedButtonFill(raised: Boolean): Modifier {
    if (!raised || PixelLook.isOn) return this
    val restFill = LocalArgosyTheme.current.textPrimary.copy(alpha = ComponentDefaults.RowFrame.restFillAlpha)
    return background(restFill, RoundedCornerShape(Dimens.radiusControl))
}

@Composable
fun actionButtonLabelColor(
    focused: Boolean,
    primary: Boolean = false,
    enabled: Boolean = true,
    destructive: Boolean = false,
): Color {
    val theme = LocalArgosyTheme.current
    return when {
        !enabled -> theme.textDisabled
        destructive -> if (focused) criticalOnFocus() else theme.statusCritical
        primary -> theme.onAccent
        focused -> theme.textPrimary
        else -> theme.textSecondary
    }
}

@Composable
fun actionButtonIconColor(
    focused: Boolean,
    primary: Boolean = false,
    accentColor: Color? = null,
    enabled: Boolean = true,
    destructive: Boolean = false,
): Color {
    val theme = LocalArgosyTheme.current
    return when {
        !enabled -> theme.textDisabled
        destructive -> if (focused) criticalOnFocus() else theme.statusCritical
        primary -> theme.onAccent
        focused -> accentColor ?: theme.accent
        else -> theme.textSecondary
    }
}

@Composable
private fun ActionButtonSurface(
    onClick: () -> Unit,
    modifier: Modifier,
    focused: Boolean,
    primary: Boolean,
    accentColor: Color?,
    enabled: Boolean,
    destructive: Boolean,
    onArt: Boolean,
    content: @Composable () -> Unit,
) {
    val theme = LocalArgosyTheme.current
    val accent = accentColor ?: theme.accent
    val accentFilled = primary && !destructive
    val interaction = remember { MutableInteractionSource() }
    if (PixelLook.isOn) {
        PixelButtonSurface(
            look = pixelButtonLook(focused = focused && enabled, filled = accentFilled && enabled, alert = destructive),
            modifier = modifier.clickableNoFocus(interactionSource = interaction, enabled = enabled, onClick = onClick),
            content = content
        )
        return
    }
    val shape = RoundedCornerShape(Dimens.radiusControl)
    val fill by animateColorAsState(
        targetValue = when {
            !accentFilled -> Color.Transparent
            enabled -> accent
            else -> accent.copy(alpha = ComponentDefaults.ActionButton.disabledFillAlpha)
        },
        animationSpec = Motion.focusColorSpec,
        label = "action-fill",
    )
    Box(
        modifier = modifier
            .pressScale(interaction)
            .argosyFocusIndicators(
                focused = focused && enabled,
                indicators = if (accentFilled) FocusIndicators.AccentControl else FocusIndicators.Button,
                tint = if (destructive) theme.statusCritical else accent,
                onArt = onArt,
                shape = shape,
            )
            .clip(shape)
            .background(fill, shape)
            .clickableNoFocus(interactionSource = interaction, enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}
