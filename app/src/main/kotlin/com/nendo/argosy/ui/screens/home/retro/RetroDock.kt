package com.nendo.argosy.ui.screens.home.retro

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import com.nendo.argosy.ui.components.DockLook
import com.nendo.argosy.ui.components.DockSizes
import com.nendo.argosy.ui.components.LocalDockLook
import com.nendo.argosy.ui.retro.PixelBevel
import com.nendo.argosy.ui.retro.RETRO_BOTTOM_BAR_HEIGHT
import com.nendo.argosy.ui.retro.RetroBottomLayout
import com.nendo.argosy.ui.retro.RetroColors
import com.nendo.argosy.ui.retro.RetroDockSize
import com.nendo.argosy.ui.retro.inPixels
import com.nendo.argosy.ui.retro.pixelBevel
import com.nendo.argosy.ui.retro.pixelHeight
import com.nendo.argosy.ui.retro.pixelStep
import com.nendo.argosy.ui.retro.pixelWidth
import com.nendo.argosy.ui.retro.rememberFadedSkin
import com.nendo.argosy.ui.retro.rememberPageSkin
import com.nendo.argosy.ui.retro.rememberRetroLeave
import com.nendo.argosy.ui.screens.home.HomeUiState
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import kotlin.math.roundToInt

private const val ICON = 18
private const val CONTROL_ICON = 16
private const val BELOW = 8

/**
 * Sets [dock] into the bottom bar of the 16-bit Home, between its two buttons. The dock gets the
 * modifier that puts it there.
 */
@Composable
fun RetroDock(uiState: HomeUiState, modifier: Modifier = Modifier, dock: @Composable (Modifier) -> Unit) {
    val skin = rememberFadedSkin(rememberPageSkin(uiState.skinSlug))
    val leave = rememberRetroLeave()
    BoxWithConstraints(modifier) {
        val step = pixelStep(constraints.maxWidth, constraints.maxHeight)
        val pixel = with(LocalDensity.current) { step.toDp() }
        val well = PixelBevel(high = skin.ink, face = skin.ink, low = skin.bright, edge = skin.ink, corner = 3)
        val look = DockLook(
            sizes = DockSizes(
                slot = pixel * RetroDockSize.SLOT,
                appIcon = pixel * ICON,
                controlIcon = pixel * CONTROL_ICON,
                gap = pixel * RetroDockSize.GAP,
                padding = pixel * RetroDockSize.PADDING,
                ring = pixel * 2,
                widthShare = 1f
            ),
            ground = Modifier.drawBehind { inPixels(step) { pixelBevel(0, 0, pixelWidth, pixelHeight, well) } },
            ink = RetroColors.white,
            focusedInk = LocalArgosyTheme.current.textPrimary,
            focusRing = RetroColors.white,
            floats = false
        )
        val room = RetroBottomLayout(constraints.maxWidth / step, uiState.homeApps.size).dockWidth
        CompositionLocalProvider(LocalDockLook provides look) {
            dock(
                Modifier
                    .align(Alignment.BottomCenter)
                    .offset { IntOffset(0, ((leave() * RETRO_BOTTOM_BAR_HEIGHT).roundToInt() - BELOW) * step) }
                    .width(pixel * room)
            )
        }
    }
}
