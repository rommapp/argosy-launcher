package com.nendo.argosy.ui.util

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable
import androidx.compose.runtime.NonRestartableComposable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import com.nendo.argosy.DualScreenManagerHolder
import com.nendo.argosy.ui.components.materialColor
import com.nendo.argosy.ui.theme.SurfaceRole
import com.nendo.argosy.ui.theme.backdrop.BackdropRole
import com.nendo.argosy.ui.theme.backdrop.surfaceBackdrop
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

private val notMirrored: StateFlow<Boolean> = MutableStateFlow(false)

/**
 * The insets a launcher surface keeps its content clear of: the visible system bars and the
 * display cutout. Hidden bars report zero, while the cutout stays reported, so a camera hole on a
 * phone in landscape still pushes the content aside. The cutout drops out while an external
 * display mirrors the panel, where the hole does not exist.
 */
val WindowInsets.Companion.launcherContent: WindowInsets
    @Composable
    @NonRestartableComposable
    get() {
        val manager by DualScreenManagerHolder.instanceFlow.collectAsState()
        val mirrored by (manager?.panelMirroredToExternal ?: notMirrored).collectAsState()
        return if (mirrored) systemBars else systemBars.union(displayCutout)
    }

/**
 * What is behind the whole launcher: the theme's backdrop on a screen where [launcherContent] leaves a
 * strip of it in view, and the plain canvas color on the others.
 */
@Composable
fun Modifier.launcherGround(): Modifier {
    val insets = WindowInsets.launcherContent
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val leavesStrip = insets.getLeft(density, direction) > 0 || insets.getRight(density, direction) > 0 ||
        insets.getTop(density) > 0 || insets.getBottom(density) > 0
    return if (leavesStrip) surfaceBackdrop(BackdropRole.CONTENT) else background(materialColor(SurfaceRole.CANVAS))
}
