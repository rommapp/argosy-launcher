package com.nendo.argosy.ui.dualscreen.media

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.nendo.argosy.DualScreenManager
import com.nendo.argosy.ui.dualscreen.PresentationSlot
import com.nendo.argosy.ui.dualscreen.onDisplay
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.backdrop.BackdropRole
import com.nendo.argosy.ui.theme.backdrop.surfaceBackdrop
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.clickableNoFocus
import com.nendo.argosy.ui.util.launcherContent

/**
 * Whether the launcher on [hereDisplayId] gives its screen to the open title's details: a video is
 * open on another display and its controls aren't locked. Locking them hands the gamepad back to
 * the launcher.
 */
fun launcherShowsMediaPanel(
    itemId: String?,
    hereDisplayId: Int?,
    playerDisplayId: Int?,
    controlsLocked: Boolean
): Boolean = itemId != null && !controlsLocked &&
    hereDisplayId != null && playerDisplayId != null && hereDisplayId != playerDisplayId

fun DualScreenManager.launcherShowsMediaPanel(hereDisplayId: Int?): Boolean = launcherShowsMediaPanel(
    itemId = mediaPanelItemId.value,
    hereDisplayId = hereDisplayId,
    playerDisplayId = mediaPlayerDisplayId ?: mediaPlayerRelocationDisplayId(),
    controlsLocked = mediaPlayerControlsLocked.value
)

/**
 * Whether presses arriving on [hereDisplayId] belong to the open video: the screen shows its
 * details, over the launcher if it [hostsLauncher] or as the presentation screen's content. True
 * between two titles as well, when no player is there to take them.
 */
fun DualScreenManager.mediaPanelTakesPresses(hereDisplayId: Int?, hostsLauncher: Boolean): Boolean = when {
    mediaPlayerControlsLocked.value -> false
    hostsLauncher -> launcherShowsMediaPanel(hereDisplayId)
    else -> presentationSlot.value
        .onDisplay(hereDisplayId, emulatorDisplay.value, mediaPlayerDisplayId) is PresentationSlot.MediaPlayback
}

/**
 * The launcher on the control screen, covered by the open title's details while a video plays on
 * the other one. The launcher stays where it was underneath.
 */
@Composable
fun LauncherWithMediaPanel(manager: DualScreenManager, launcher: @Composable () -> Unit) {
    val itemId by manager.mediaPanelItemId.collectAsState()
    val playerDisplay by manager.mediaPlayerDisplay.collectAsState()
    val controlsLocked by manager.mediaPlayerControlsLocked.collectAsState()
    val here = LocalView.current.display?.displayId
    val shown = remember(itemId, playerDisplay, controlsLocked, here) { manager.launcherShowsMediaPanel(here) }
    var lastItemId by remember { mutableStateOf(itemId) }
    LaunchedEffect(itemId) { itemId?.let { lastItemId = it } }
    val fadeMs = if (reducedMotion()) 0 else Motion.durationMedium
    Box(modifier = Modifier.fillMaxSize()) {
        launcher()
        AnimatedVisibility(visible = shown, enter = fadeIn(tween(fadeMs)), exit = fadeOut(tween(fadeMs))) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .surfaceBackdrop(BackdropRole.CONTENT)
                    .clickableNoFocus {}
                    .windowInsetsPadding(WindowInsets.launcherContent)
            ) {
                (itemId ?: lastItemId)?.let { CompanionMediaPanel(itemId = it, bottomInset = 0.dp) }
            }
        }
    }
}
