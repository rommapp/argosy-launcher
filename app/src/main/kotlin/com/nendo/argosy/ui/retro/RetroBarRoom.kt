package com.nendo.argosy.ui.retro

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.nendo.argosy.ui.theme.PixelLook

/**
 * Tells [retroBarRoom] that this page has the console's top and bottom bars while it is open.
 */
@Composable
fun ReportRetroBars() {
    DisposableEffect(Unit) {
        PixelLook.pagesWithBars++
        onDispose { PixelLook.pagesWithBars-- }
    }
}

/**
 * The room the console's bars take on the page in view, or none on a page without them.
 */
@Composable
fun retroBarRoom(): PaddingValues {
    if (!PixelLook.isOn || PixelLook.pagesWithBars == 0) return PaddingValues(0.dp)
    val screen = LocalContext.current.resources.displayMetrics
    val step = pixelStep(screen.widthPixels, screen.heightPixels)
    return with(LocalDensity.current) {
        PaddingValues(
            top = (RETRO_TOP_BAR_HEIGHT * step).toDp(),
            bottom = (RETRO_BOTTOM_BAR_HEIGHT * step).toDp()
        )
    }
}
