package com.nendo.argosy.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import com.nendo.argosy.data.preferences.ScreenRoom
import com.nendo.argosy.data.preferences.UiScaleStep
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

internal fun fitsEveryHomeLayout(widthUnits: Int, heightUnits: Int): Boolean {
    val tokens = ComponentDefaults.HomeLayout
    val wide = widthUnits >= tokens.roomyMinWidthDp && heightUnits >= tokens.roomyMinHeightDp
    val tall = widthUnits >= tokens.roomyTallMinWidthDp && heightUnits >= tokens.roomyTallMinHeightDp
    return wide || tall
}

/**
 * Tells [report] what the screen this composes on has room for, ahead of the content below it. It
 * belongs at the root of the surface that draws Home.
 */
@Composable
fun ReportScreenRoom(report: (ScreenRoom) -> Unit) {
    val configuration = LocalConfiguration.current
    val room = ScreenRoom(
        fitsEveryHomeLayout = fitsEveryHomeLayout(configuration.screenWidthDp, configuration.screenHeightDp),
        largestUiScale = LocalCanvasScale.current?.largestStep ?: UiScaleStep.EXTRA_LARGE
    )
    remember(room) { room.also(report) }
}
