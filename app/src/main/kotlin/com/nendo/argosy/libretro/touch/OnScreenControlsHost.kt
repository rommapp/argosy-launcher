package com.nendo.argosy.libretro.touch

import android.content.res.Configuration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.DpSize
import com.nendo.argosy.data.local.entity.HotkeyAction
import com.nendo.argosy.data.preferences.BuiltinEmulatorSettings
import com.nendo.argosy.data.repository.TouchLayoutRepository
import com.nendo.argosy.ui.components.FullWindowLayer
import com.nendo.argosy.ui.components.LocalFullWindowLayer
import com.nendo.argosy.ui.components.rememberFullWindowLayer
import com.nendo.argosy.ui.input.InputDispatcher
import com.nendo.argosy.ui.input.LocalInputDispatcher
import kotlinx.coroutines.launch

data class TouchControlsSession(
    val platformSlug: String,
    val coreId: String?,
    val hwCoreSaveStatesEnabled: Boolean,
    val isGamepadConnected: Boolean,
    val isLinkMatch: Boolean = false
) {
    val hotkeys: List<HotkeyAction>
        get() = if (isLinkMatch) LINK_MATCH_HOTKEYS else touchHotkeysFor(platformSlug, listOfNotNull(coreId), hwCoreSaveStatesEnabled)
}

data class TouchControlsRotation(val orientation: Int, val rotation: Int, val baseline: Int)

/**
 * The in-game editor while it is open: where its gamepad input goes, and how it closes.
 */
class TouchControlsEditing(val inputDispatcher: InputDispatcher, val onClose: () -> Unit)

@Composable
fun OnScreenControlsHost(
    session: TouchControlsSession,
    rotation: TouchControlsRotation,
    settings: BuiltinEmulatorSettings,
    repository: TouchLayoutRepository,
    actions: TouchControlActions,
    editing: TouchControlsEditing?
) {
    val hidden = !settings.showTouchControlsWhenNoGamepad || session.isGamepadConnected
    if (editing == null && hidden) return

    val spec = remember(
        session,
        settings.touchControlsGenesis6Button,
        settings.touchControlsColouredFaceButtons
    ) {
        TouchLayoutRegistry.forPlatform(
            session.platformSlug,
            genesis6Button = settings.touchControlsGenesis6Button,
            colouredPsx = settings.touchControlsColouredFaceButtons
        ).copy(hotkeys = session.hotkeys)
    }
    val mirrored = controlsMirrored(
        swapHanded = settings.touchControlsSwapHanded,
        mirror180 = settings.touchControlsMirror180,
        rotation = rotation.rotation,
        baseline = rotation.baseline
    )

    Box(modifier = Modifier.fillMaxSize()) {
        if (editing != null) {
            val state = remember(spec, repository) { TouchEditorState(spec, session.platformSlug, repository) }
            InGameTouchLayoutEditor(state, rotation.orientation, settings.touchControlsSizeScale, mirrored, editing)
        } else {
            @Suppress("ProduceStateDoesNotAssignValue")
            val stored by produceState<ResolvedLayout?>(null, rotation.orientation, spec, repository) {
                value = repository.load(spec, session.platformSlug, rotation.orientation)
            }
            val layout = stored ?: LayoutDefaults.forOrientation(spec, rotation.orientation)
            OnScreenControls(
                spec = spec,
                layout = remember(layout, mirrored) { layout.applyHandedness(mirrored) },
                sizeScale = settings.touchControlsSizeScale,
                haptic = settings.touchControlsHaptic,
                actions = actions,
                modifier = touchControlsArea(rotation.orientation).alpha(settings.opacityFor(rotation.orientation))
            )
        }
    }
}

private fun BuiltinEmulatorSettings.opacityFor(orientation: Int): Float =
    if (orientation == Configuration.ORIENTATION_PORTRAIT) touchControlsOpacityPortrait else touchControlsOpacityLandscape

/**
 * The part of a full screen box that the touch controls take: the lower half of an upright screen,
 * all of a sideways one, less the cutout and system bars.
 */
@Composable
fun BoxScope.touchControlsArea(orientation: Int): Modifier {
    val placed = if (orientation == Configuration.ORIENTATION_PORTRAIT) {
        Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.5f)
    } else {
        Modifier.fillMaxSize()
    }
    return placed.windowInsetsPadding(WindowInsets.safeDrawing)
}

/**
 * The part of a full screen box that holds the editor's panel, clear of the controls on an upright
 * screen and between them on a sideways one.
 */
fun BoxScope.touchEditorPanelArea(orientation: Int): Modifier =
    if (orientation == Configuration.ORIENTATION_PORTRAIT) {
        Modifier.align(Alignment.TopCenter).fillMaxWidth().fillMaxHeight(0.5f)
    } else {
        Modifier.align(Alignment.Center).fillMaxWidth(0.5f).fillMaxHeight()
    }

@Composable
private fun BoxScope.InGameTouchLayoutEditor(
    state: TouchEditorState,
    orientation: Int,
    sizeScale: Float,
    mirrored: Boolean,
    editing: TouchControlsEditing
) {
    val scope = rememberCoroutineScope()
    LaunchedEffect(state, orientation) { state.open(orientation) }
    val draft = state.draft(orientation) ?: return
    val windowLayer = rememberFullWindowLayer()

    CompositionLocalProvider(
        LocalInputDispatcher provides editing.inputDispatcher,
        LocalFullWindowLayer provides windowLayer
    ) {
        BoxWithConstraints(modifier = touchControlsArea(orientation)) {
            TouchLayoutEditor(draft, state.spec, TouchStage(DpSize(maxWidth, maxHeight), sizeScale), mirrored)
        }
        Box(modifier = touchEditorPanelArea(orientation), contentAlignment = Alignment.Center) {
            TouchEditorPanel(
                state = state,
                draft = draft,
                actions = TouchEditorPanelActions(
                    onSave = {
                        scope.launch {
                            state.save()
                            editing.onClose()
                        }
                    },
                    onClose = editing.onClose
                )
            )
        }
        FullWindowLayer(windowLayer)
    }
}
