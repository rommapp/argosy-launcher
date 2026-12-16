package com.nendo.argosy.ui.notification

import android.content.Context
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.os.Build
import android.util.Log
import android.view.Display
import android.view.View
import android.view.WindowManager
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.nendo.argosy.core.input.ConnectedControllerTracker
import com.nendo.argosy.data.emulator.cover.SamplePoint
import com.nendo.argosy.data.emulator.cover.coverSampleGrid
import com.nendo.argosy.data.preferences.NoticeCorner
import com.nendo.argosy.data.preferences.DisplayPreferencesRepository
import com.nendo.argosy.data.preferences.UserPreferencesRepository
import com.nendo.argosy.domain.model.LaunchProgress
import com.nendo.argosy.hardware.AmbientLedManager
import com.nendo.argosy.hardware.ComposeWindowOwner
import com.nendo.argosy.ui.common.OverlayKind
import com.nendo.argosy.ui.common.OverlayRequest
import com.nendo.argosy.ui.common.placeOverlays
import com.nendo.argosy.ui.components.launch.CalmLaunchContent
import com.nendo.argosy.ui.components.launch.LaunchArtBackdrop
import com.nendo.argosy.ui.components.launch.LaunchStatusLine
import com.nendo.argosy.ui.components.launch.LaunchStatusPhase
import com.nendo.argosy.ui.components.launchOverlayFadeMs
import com.nendo.argosy.ui.theme.ALauncherTheme
import com.nendo.argosy.ui.theme.ThemeViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

data class CoverArt(val coverPath: String?, val backdropPath: String?)

/**
 * A full-screen window over an external emulator with the launch content: cover art, title and
 * status line on the theme backdrop. It takes no focus, and takes touches only while up. While
 * [sampling] holds, [samplePoints] lists the screen points it leaves uncovered. Needs the
 * draw-over-apps permission.
 */
@Singleton
class LaunchCoverWindow @Inject constructor(
    @ApplicationContext private val context: Context,
    private val preferencesRepository: UserPreferencesRepository,
    private val displayPreferences: DisplayPreferencesRepository,
    private val ambientLedManager: AmbientLedManager,
    private val controllerTracker: ConnectedControllerTracker
) {
    private data class CoverState(
        val progress: LaunchProgress,
        val art: CoverArt,
        val visible: Boolean,
        val sampling: Boolean,
        val status: LaunchStatusPhase
    )

    private val state = MutableStateFlow<CoverState?>(null)
    private val points = MutableStateFlow<List<SamplePoint>>(emptyList())
    private var attached: Attached? = null

    private class Attached(val windowManager: WindowManager, val view: View, val owner: ComposeWindowOwner)

    val samplePoints: StateFlow<List<SamplePoint>> = points.asStateFlow()

    /**
     * Puts the cover up on [displayId], adding its window when none is attached. Call on main.
     */
    fun show(
        displayId: Int,
        progress: LaunchProgress,
        art: CoverArt,
        sampling: Boolean,
        status: LaunchStatusPhase
    ): Boolean {
        state.value = CoverState(progress, art, visible = true, sampling = sampling, status = status)
        if (attached != null) {
            setTakesTouches(true)
            return true
        }
        val windowContext = windowContextFor(displayId) ?: return false
        val windowManager = windowContext.getSystemService(WindowManager::class.java) ?: return false
        val owner = ComposeWindowOwner()
        val theme = ViewModelProvider(owner.viewModelStore, ThemeFactory())[ThemeViewModel::class.java]
        owner.start()
        val view = ComposeView(windowContext).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setContent {
                ALauncherTheme(viewModel = theme) {
                    LaunchCover(state = state, onSamplePoints = { points.value = it })
                }
            }
        }
        val added = runCatching { windowManager.addView(view, layoutParams(takesTouches = true)) }
            .onFailure { Log.w(TAG, "addView failed", it) }
            .isSuccess
        if (!added) {
            owner.stop()
            state.value = null
            return false
        }
        attached = Attached(windowManager, view, owner)
        return true
    }

    /**
     * Suspends until the attached cover's first frames, art included, are on screen. Call on main.
     */
    @RequiresApi(Build.VERSION_CODES.Q)
    suspend fun awaitDrawn() {
        val view = attached?.view ?: return
        suspendCancellableCoroutine { drawn ->
            view.viewTreeObserver.registerFrameCommitCallback { if (drawn.isActive) drawn.resume(Unit) }
            view.invalidate()
        }
        delay(ART_SETTLE_MS)
    }

    /**
     * Fades the cover out, keeping its window for a later [show]. Suspends for the fade. Call on
     * main.
     */
    suspend fun fade() {
        val shown = state.value ?: return
        state.value = shown.copy(visible = false, sampling = false)
        delay(FADE_SETTLE_MS)
        setTakesTouches(false)
    }

    /**
     * Removes the window at once. Call on main.
     */
    fun remove() {
        state.value = null
        points.value = emptyList()
        val window = attached ?: return
        attached = null
        runCatching { if (window.view.isAttachedToWindow) window.windowManager.removeView(window.view) }
            .onFailure { Log.w(TAG, "removeView failed", it) }
        window.owner.stop()
    }

    private fun setTakesTouches(takesTouches: Boolean) {
        val window = attached ?: return
        runCatching { window.windowManager.updateViewLayout(window.view, layoutParams(takesTouches)) }
            .onFailure { Log.w(TAG, "updateViewLayout failed", it) }
    }

    private fun layoutParams(takesTouches: Boolean): WindowManager.LayoutParams =
        WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            (if (takesTouches) 0 else WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE) or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) setFitInsetsTypes(0)
        }

    private fun windowContextFor(displayId: Int): Context? {
        val displayManager = context.getSystemService(DisplayManager::class.java) ?: return null
        val display = displayManager.getDisplay(displayId)
            ?: displayManager.getDisplay(Display.DEFAULT_DISPLAY)
            ?: return null
        val displayContext = context.createDisplayContext(display)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            displayContext.createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null)
        } else {
            displayContext
        }
    }

    private inner class ThemeFactory : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = when (modelClass) {
            ThemeViewModel::class.java -> ThemeViewModel(
                preferencesRepository = preferencesRepository,
                displayPreferences = displayPreferences,
                ambientLedManager = ambientLedManager,
                connectedControllerTracker = controllerTracker
            )
            else -> throw IllegalArgumentException("No cover window factory for ${modelClass.name}")
        } as T
    }

    companion object {
        const val SAMPLE_SPACING_PX = 48
        private const val FADE_SETTLE_MS = 400L
        private const val ART_SETTLE_MS = 64L
        private const val TAG = "LaunchCoverWindow"
    }

    @Composable
    private fun LaunchCover(state: StateFlow<CoverState?>, onSamplePoints: (List<SamplePoint>) -> Unit) {
        val shown = state.collectAsState().value ?: return
        val alpha by animateFloatAsState(
            targetValue = if (shown.visible) 1f else 0f,
            animationSpec = if (shown.visible) snap() else tween(launchOverlayFadeMs()),
            label = "launchCoverFade"
        )
        val placement = remember {
            placeOverlays(listOf(OverlayRequest(OverlayKind.LAUNCH_STATUS, NoticeCorner.BOTTOM_START)))
        }[OverlayKind.LAUNCH_STATUS]
        LaunchedEffect(shown.sampling) { if (!shown.sampling) onSamplePoints(emptyList()) }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { coordinates ->
                    if (!shown.sampling) return@onGloballyPositioned
                    val origin = coordinates.positionInWindow()
                    onSamplePoints(
                        coverSampleGrid(coordinates.size.width, coordinates.size.height, SAMPLE_SPACING_PX)
                            .map { SamplePoint(it.x + origin.x.toInt(), it.y + origin.y.toInt()) }
                    )
                }
                .graphicsLayer {
                    this.alpha = alpha
                    compositingStrategy = CompositingStrategy.Offscreen
                }
                .drawWithContent {
                    drawContent()
                    if (shown.sampling) {
                        coverSampleGrid(size.width.toInt(), size.height.toInt(), SAMPLE_SPACING_PX).forEach { point ->
                            drawRect(
                                color = Color.Transparent,
                                topLeft = Offset(point.x.toFloat(), point.y.toFloat()),
                                size = Size(1f, 1f),
                                blendMode = BlendMode.Clear
                            )
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            LaunchArtBackdrop(artPath = shown.art.backdropPath)
            CalmLaunchContent(progress = shown.progress, onCancel = {}, coverPath = shown.art.coverPath)
            LaunchStatusLine(phase = shown.status.takeIf { shown.visible }, placement = placement)
        }
    }
}
