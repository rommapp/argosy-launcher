package com.nendo.argosy.ui.screens.running

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import com.nendo.argosy.ui.retro.pixelChipGround
import com.nendo.argosy.ui.retro.pixelTelevision
import com.nendo.argosy.ui.retro.retroSkinFor
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.PixelLook

@Composable
internal fun OpenSlot() {
    val theme = LocalArgosyTheme.current
    val ground = if (PixelLook.isOn) {
        Modifier.pixelChipGround(theme.surfaceBase, theme.hairlineHigh)
    } else {
        Modifier.clip(RoundedCornerShape(Dimens.radiusSmall)).background(theme.surfaceOverlay)
    }
    Box(Modifier.width(Dimens.runningCartridgeWidth).height(Dimens.runningCartridgeHeight).then(ground))
}

@Composable
internal fun Modifier.runningCardFrame(app: RunningAppUi, isFocused: Boolean): Modifier =
    if (PixelLook.isOn) pixelTelevision(retroSkinFor(app.platformSlug.orEmpty()), lit = isFocused) else this
