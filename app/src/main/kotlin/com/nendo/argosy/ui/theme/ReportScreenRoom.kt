package com.nendo.argosy.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.nendo.argosy.data.preferences.ScreenRoom

/**
 * Tells [report] what the screen this composes on has room for, ahead of the content below it. It
 * belongs at the root of the surface that draws Home.
 */
@Composable
fun ReportScreenRoom(report: (ScreenRoom) -> Unit) {
    val room = LocalCanvasScale.current?.let { ScreenRoom(it.largestStep) } ?: ScreenRoom()
    remember(room) { room.also(report) }
}
