package com.nendo.argosy.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

/**
 * The room the parts of an app dock take. [slot] is what one app or button takes, and [ring] how far
 * the focus ring stands out from an app's icon.
 */
data class DockSizes(
    val slot: Dp,
    val appIcon: Dp,
    val controlIcon: Dp,
    val gap: Dp,
    val padding: Dp,
    val ring: Dp,
    val widthShare: Float
)

/**
 * How an app dock is drawn: its [sizes], the [ground] under it, its buttons' colors, and the
 * [focusRing] around an app. [floats] is false for one that is part of the page's own bar.
 */
class DockLook(
    val sizes: DockSizes,
    val ground: Modifier,
    val ink: Color,
    val focusedInk: Color,
    val focusRing: Color,
    val floats: Boolean
)

/**
 * The look of the docks under it, or null for the usual one.
 */
val LocalDockLook = compositionLocalOf<DockLook?> { null }

@Composable
internal fun usualDockLook(): DockLook {
    val appIcon = ComponentDefaults.LauncherDock.appIconSizeDp.dp
    val theme = LocalArgosyTheme.current
    return DockLook(
        sizes = DockSizes(
            slot = maxOf(minimumTouchTarget, appIcon),
            appIcon = appIcon,
            controlIcon = Dimens.iconMd,
            gap = ComponentDefaults.LauncherDock.appGapDp.dp,
            padding = Dimens.spacingMd,
            ring = Dimens.spacingXs,
            widthShare = DOCK_MAXIMUM_WIDTH_FRACTION
        ),
        ground = Modifier.graphicsLayer { alpha = ComponentDefaults.LauncherDock.surfaceAlpha }.frostedSurface(),
        ink = theme.textPrimary,
        focusedInk = theme.accentInk,
        focusRing = theme.accent,
        floats = true
    )
}
