package com.nendo.argosy.ui.screens.touchlayout

import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import com.nendo.argosy.R
import com.nendo.argosy.data.repository.TouchLayoutRepository
import com.nendo.argosy.libretro.LibretroCoreRegistry
import com.nendo.argosy.libretro.touch.TouchBackdropCache
import com.nendo.argosy.libretro.touch.TouchEditorPanel
import com.nendo.argosy.libretro.touch.TouchEditorPanelActions
import com.nendo.argosy.libretro.touch.TouchEditorState
import com.nendo.argosy.libretro.touch.TouchLayoutDraft
import com.nendo.argosy.libretro.touch.TouchLayoutEditor
import com.nendo.argosy.libretro.touch.TouchLayoutRegistry
import com.nendo.argosy.libretro.touch.TouchLayoutSpec
import com.nendo.argosy.libretro.touch.TouchStage
import com.nendo.argosy.libretro.touch.fitTouchStage
import com.nendo.argosy.libretro.touch.screenOrientation
import com.nendo.argosy.libretro.touch.touchControlsArea
import com.nendo.argosy.libretro.touch.touchEditorPanelArea
import com.nendo.argosy.libretro.touch.touchHotkeysFor
import com.nendo.argosy.ui.components.EnumPickerModal
import com.nendo.argosy.ui.components.InFullWindowLayer
import com.nendo.argosy.ui.input.GamepadEvent
import com.nendo.argosy.ui.input.GamepadInput
import com.nendo.argosy.ui.input.LocalInputDispatcher
import com.nendo.argosy.ui.primitives.RowValue
import com.nendo.argosy.ui.screens.settings.BuiltinControlsState
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ColorTokens.Domain.TouchControls as TouchColors
import com.nendo.argosy.ui.util.clickableNoFocus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun TouchLayoutEditorModal(
    repository: TouchLayoutRepository,
    controls: BuiltinControlsState,
    hwCoreSaveStatesEnabled: Boolean,
    onDismiss: () -> Unit
) {
    val supported = remember { LibretroCoreRegistry.getSupportedPlatforms().sorted() }
    if (supported.isEmpty()) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }
    var platformIndex by remember { mutableIntStateOf(0) }
    val platformSlug = supported[platformIndex]
    val state = remember(platformSlug, repository) {
        TouchEditorState(editorSpec(platformSlug, controls, hwCoreSaveStatesEnabled), platformSlug, repository)
    }

    InFullWindowLayer {
        val inputDispatcher = LocalInputDispatcher.current
        BackHandler(enabled = true) { inputDispatcher.dispatch(GamepadInput(GamepadEvent.Back)) }
        TouchLayoutEditorScreen(state, platformSlug, controls, onDismiss) {
            PlatformChoice(
                platforms = supported,
                selectedIndex = platformIndex,
                onSelect = { index -> if (index != platformIndex) state.leave { platformIndex = index } }
            )
        }
    }
}

private fun editorSpec(
    platformSlug: String,
    controls: BuiltinControlsState,
    hwCoreSaveStatesEnabled: Boolean
): TouchLayoutSpec = TouchLayoutRegistry.forPlatform(
    platformSlug,
    genesis6Button = controls.touchGenesis6Button,
    colouredPsx = controls.touchColouredFaceButtons
).copy(
    hotkeys = touchHotkeysFor(
        platformSlug,
        LibretroCoreRegistry.getCoresForPlatform(platformSlug).map { it.coreId },
        hwCoreSaveStatesEnabled
    )
)

@Composable
private fun TouchLayoutEditorScreen(
    state: TouchEditorState,
    platformSlug: String,
    controls: BuiltinControlsState,
    onDismiss: () -> Unit,
    leading: @Composable RowScope.() -> Unit
) {
    val scope = rememberCoroutineScope()
    var orientation by remember { mutableIntStateOf(Configuration.ORIENTATION_UNDEFINED) }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize().background(TouchColors.editorBackground).clickableNoFocus {}
    ) {
        val screen = DpSize(maxWidth, maxHeight)
        val shown = orientation.takeIf { it != Configuration.ORIENTATION_UNDEFINED } ?: screenOrientation(screen)
        LaunchedEffect(shown) { orientation = shown }
        LaunchedEffect(state, shown) { state.open(shown) }
        val draft = state.draft(shown) ?: return@BoxWithConstraints
        val matchesScreen = screenOrientation(screen) == shown

        EditorBackdrop(platformSlug, shown, matchesScreen)
        if (matchesScreen) {
            BoxWithConstraints(modifier = touchControlsArea(shown)) {
                val stage = TouchStage(DpSize(maxWidth, maxHeight), controls.touchSizeScale)
                TouchLayoutEditor(draft, state.spec, stage, controls.touchSwapHanded)
            }
        } else {
            TurnedStage(state, draft, screen, shown, controls)
        }
        Box(
            modifier = panelArea(screen, shown, matchesScreen).padding(Dimens.spacingSm),
            contentAlignment = Alignment.Center
        ) {
            TouchEditorPanel(
                state = state,
                draft = draft,
                actions = TouchEditorPanelActions(
                    onSave = { scope.launch { state.save() } },
                    onClose = onDismiss,
                    onRotate = { orientation = otherOrientation(shown) }
                ),
                leading = leading
            )
        }
    }
}

private fun otherOrientation(orientation: Int): Int =
    if (orientation == Configuration.ORIENTATION_PORTRAIT) {
        Configuration.ORIENTATION_LANDSCAPE
    } else {
        Configuration.ORIENTATION_PORTRAIT
    }

@Composable
private fun safeInsets(): DpSize {
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val insets = WindowInsets.safeDrawing
    return with(density) {
        DpSize(
            (insets.getLeft(this, direction) + insets.getRight(this, direction)).toDp(),
            (insets.getTop(this) + insets.getBottom(this)).toDp()
        )
    }
}

@Composable
private fun BoxScope.TurnedStage(
    state: TouchEditorState,
    draft: TouchLayoutDraft,
    screen: DpSize,
    orientation: Int,
    controls: BuiltinControlsState
) {
    val fit = fitTouchStage(screen, safeInsets(), orientation)
    val upright = orientation == Configuration.ORIENTATION_PORTRAIT
    val density = LocalDensity.current
    Box(
        modifier = Modifier
            .align(if (upright) Alignment.CenterEnd else Alignment.BottomCenter)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .size(fit.area * fit.zoom)
            .background(TouchColors.editorStage)
    ) {
        CompositionLocalProvider(LocalDensity provides Density(density.density * fit.zoom, density.fontScale)) {
            TouchLayoutEditor(
                draft = draft,
                spec = state.spec,
                stage = TouchStage(fit.area, controls.touchSizeScale),
                mirrored = controls.touchSwapHanded
            )
        }
    }
}

@Composable
private fun BoxScope.panelArea(screen: DpSize, orientation: Int, matchesScreen: Boolean): Modifier {
    if (matchesScreen) return touchEditorPanelArea(orientation).windowInsetsPadding(WindowInsets.safeDrawing)
    if (orientation == Configuration.ORIENTATION_LANDSCAPE) {
        return touchEditorPanelArea(screenOrientation(screen)).windowInsetsPadding(WindowInsets.safeDrawing)
    }
    val insets = safeInsets()
    val fit = fitTouchStage(screen, insets, orientation)
    val free = 1f - (fit.area.width * fit.zoom + insets.width) / screen.width
    return Modifier
        .align(Alignment.CenterStart)
        .fillMaxHeight()
        .fillMaxWidth(free)
        .windowInsetsPadding(WindowInsets.safeDrawing)
}

@Composable
private fun BoxScope.EditorBackdrop(platformSlug: String, orientation: Int, matchesScreen: Boolean) {
    if (!matchesScreen) return
    val context = LocalContext.current
    @Suppress("ProduceStateDoesNotAssignValue")
    val picture by produceState<Bitmap?>(null, platformSlug, orientation) {
        value = withContext(Dispatchers.IO) { TouchBackdropCache.load(context, platformSlug, orientation) }
    }
    val area = Modifier
        .align(Alignment.TopCenter)
        .fillMaxWidth()
        .fillMaxHeight(if (orientation == Configuration.ORIENTATION_PORTRAIT) 0.5f else 1f)
    picture?.let {
        Image(
            bitmap = it.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = area
        )
    } ?: Box(modifier = area.background(TouchColors.editorStage))
}

@Composable
private fun RowScope.PlatformChoice(platforms: List<String>, selectedIndex: Int, onSelect: (Int) -> Unit) {
    var listOpen by remember { mutableStateOf(false) }
    Text(
        text = stringResource(R.string.touchlayout_editor_title),
        style = LocalArgosyType.current.row,
        color = LocalArgosyTheme.current.textPrimary,
        modifier = Modifier.align(Alignment.CenterVertically).padding(start = Dimens.spacingSm)
    )
    RowValue(
        text = platforms[selectedIndex],
        focused = false,
        modifier = Modifier.align(Alignment.CenterVertically).padding(horizontal = Dimens.spacingSm),
        onOpen = { listOpen = true }
    )
    EnumPickerModal(
        title = stringResource(R.string.touchlayout_editor_platform_picker_title),
        options = platforms,
        selectedIndex = selectedIndex,
        onSelect = { index ->
            listOpen = false
            onSelect(index)
        },
        onDismiss = { listOpen = false },
        visible = listOpen
    )
}
