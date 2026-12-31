package com.nendo.argosy.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import com.nendo.argosy.data.preferences.ScreenRoom

/**
 * Tells [report] what the screen this composes on has room for, ahead of the content below it, and
 * [withdraw] when it stops composing. It belongs at the root of the surface that draws Home.
 */
@Composable
fun ReportScreenRoom(report: (reporter: Any, ScreenRoom) -> Unit, withdraw: (reporter: Any) -> Unit) {
    val reporter = remember { Any() }
    val screen = LocalConfiguration.current
    val room = ScreenRoom(
        largestUiScale = LocalCanvasScale.current?.largestStep ?: ScreenRoom().largestUiScale,
        isLandscape = screen.screenWidthDp > screen.screenHeightDp
    )
    remember(room) { room.also { report(reporter, it) } }
    DisposableEffect(reporter) { onDispose { withdraw(reporter) } }
}
