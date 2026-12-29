package com.nendo.argosy.ui.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.os.Build
import android.provider.Settings
import android.util.Log
import android.view.Display
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.nendo.argosy.DualScreenManagerHolder
import com.nendo.argosy.core.input.ConnectedControllerTracker
import com.nendo.argosy.data.emulator.ActiveSession
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.PlaySessionTracker
import com.nendo.argosy.data.model.GameOverlayLayout
import com.nendo.argosy.data.model.OverlayGroup
import com.nendo.argosy.data.preferences.NoticeCorner
import com.nendo.argosy.data.preferences.DisplayPreferencesRepository
import com.nendo.argosy.data.preferences.UserPreferencesRepository
import com.nendo.argosy.data.repository.GameOverlayLayoutRepository
import com.nendo.argosy.hardware.AmbientLedManager
import com.nendo.argosy.hardware.ComposeWindowOwner
import com.nendo.argosy.hardware.HardwareStatsReader
import com.nendo.argosy.hardware.overlay.FramePacingWindow
import com.nendo.argosy.hardware.overlay.GameFrameProbe
import com.nendo.argosy.hardware.overlay.gameWindowMatcher
import com.nendo.argosy.ui.common.OverlayPanelState
import com.nendo.argosy.ui.components.overlay.GroupRect
import com.nendo.argosy.ui.components.overlay.OverlayGeometry
import com.nendo.argosy.ui.components.overlay.PerformanceGroup
import com.nendo.argosy.ui.components.overlay.StatsGroup
import com.nendo.argosy.ui.components.overlay.performanceMeters
import com.nendo.argosy.ui.components.overlay.rememberGameOverlayReadings
import com.nendo.argosy.ui.components.overlay.statsReadouts
import com.nendo.argosy.ui.theme.ArgosyDarkTheme
import com.nendo.argosy.ui.theme.ThemeViewModel
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

/**
 * Draws the game overlay over an external emulator while its session's game is in front: one
 * window per group, sized to the group, so the rest of the screen keeps every touch. The windows
 * take touches only with Drag to move on. Built-in games draw the overlay themselves.
 */
@Singleton
class GameOverlayWindow @Inject constructor(
    @ApplicationContext private val context: Context,
    private val tracker: PlaySessionTracker,
    private val layouts: GameOverlayLayoutRepository,
    private val hardwareStatsReader: HardwareStatsReader,
    private val frameProbe: GameFrameProbe,
    private val preferencesRepository: UserPreferencesRepository,
    private val displayPreferences: DisplayPreferencesRepository,
    private val ambientLedManager: AmbientLedManager,
    private val controllerTracker: ConnectedControllerTracker
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var watcher: Job? = null
    private var host: Host? = null
    private val _noticeClearance = MutableStateFlow<Map<NoticeCorner, Float>>(emptyMap())

    /**
     * How far, in dp, notices in each corner must move to clear the overlay groups anchored there.
     */
    val noticeClearance: StateFlow<Map<NoticeCorner, Float>> = _noticeClearance.asStateFlow()

    private data class Shown(val session: ActiveSession, val layout: GameOverlayLayout)

    fun start() {
        if (watcher != null) return
        watcher = scope.launch {
            val displayId = gameDisplayId()
            val panelHides: Flow<Boolean> = combine(
                OverlayPanelState.isOpenOn(displayId),
                OverlayPanelState.isEditingOn(displayId)
            ) { panelOpen, editing -> panelOpen && !editing }
            combine(
                tracker.activeSession,
                tracker.gameAway,
                layouts.resolvedForActiveSession(),
                panelHides
            ) { session, away, resolved, hidden ->
                val external = session != null && !session.isStream &&
                    session.emulatorPackage != EmulatorRegistry.BUILTIN_PACKAGE
                if (external && !away && !hidden && resolved.layout.enabled) Shown(session!!, resolved.layout) else null
            }.distinctUntilChanged().collect { shown -> apply(shown) }
        }
    }

    private fun apply(shown: Shown?) {
        if (shown == null || !Settings.canDrawOverlays(context)) {
            host?.close()
            host = null
            _noticeClearance.value = emptyMap()
            return
        }
        val current = host
        if (current != null && current.session.startTime == shown.session.startTime) {
            current.layout.value = shown.layout
            return
        }
        current?.close()
        host = Host.open(this, shown)
    }

    private fun gameDisplayId(): Int =
        DualScreenManagerHolder.instance?.emulatorDisplayId ?: Display.DEFAULT_DISPLAY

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

    private class Host(
        private val owner: GameOverlayWindow,
        val session: ActiveSession,
        private val windowContext: Context,
        private val windowManager: WindowManager
    ) {
        val layout = MutableStateFlow(GameOverlayLayout())
        private val lifecycle = ComposeWindowOwner()
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        private val density = windowContext.resources.displayMetrics.density
        private val pacing: Flow<FramePacingWindow>? = owner.frameProbe
            .takeIf { it.isAvailable }
            ?.pacing(gameWindowMatcher(session.emulatorPackage))
            ?.shareIn(scope, SharingStarted.WhileSubscribed(), replay = 1)
        private val views = mutableMapOf<OverlayGroup, ComposeView>()
        private val rects = mutableMapOf<OverlayGroup, GroupRect>()
        private val dragOrigin = mutableMapOf<OverlayGroup, GroupRect>()

        private fun px(dp: Int): Int = (dp * density).roundToInt()

        private fun geometry(): OverlayGeometry {
            val bounds = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                windowManager.currentWindowMetrics.bounds.let { it.width() to it.height() }
            } else {
                windowContext.resources.displayMetrics.let { it.widthPixels to it.heightPixels }
            }
            return OverlayGeometry(
                screenWidth = bounds.first,
                screenHeight = bounds.second,
                marginPx = px(ComponentDefaults.GameOverlay.edgeMarginDp),
                rtl = windowContext.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
            )
        }

        fun attach(initial: GameOverlayLayout) {
            layout.value = initial
            lifecycle.start()
            val theme = ViewModelProvider(lifecycle.viewModelStore, owner.ThemeFactory())[ThemeViewModel::class.java]
            OverlayGroup.withReadouts.forEach { group ->
                val view = ComposeView(windowContext).apply {
                    setViewTreeLifecycleOwner(lifecycle)
                    setViewTreeSavedStateRegistryOwner(lifecycle)
                    setViewTreeViewModelStoreOwner(lifecycle)
                    setContent {
                        ArgosyDarkTheme(viewModel = theme) { GroupContent(group) }
                    }
                    addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> reposition() }
                }
                val added = runCatching { windowManager.addView(view, params(touchable = initial.draggable)) }
                    .onFailure { Log.w(TAG, "addView failed", it) }
                    .isSuccess
                if (added) views[group] = view
            }
            scope.launch {
                layout.collect { current ->
                    views.values.forEach { view ->
                        val params = view.layoutParams as? WindowManager.LayoutParams ?: return@forEach
                        val touchable = current.draggable
                        val wasTouchable = params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE == 0
                        if (touchable != wasTouchable) {
                            params.flags = flags(touchable)
                            updateLayout(view, params)
                        }
                    }
                    reposition()
                }
            }
        }

        @androidx.compose.runtime.Composable
        private fun GroupContent(group: OverlayGroup) {
            val current by layout.collectAsState()
            val clockStart by owner.tracker.playClockStart.collectAsState()
            val sessionStart = (clockStart ?: session.startTime).toEpochMilli()
            val lastSave by owner.tracker.lastSaveWrittenAtMs.collectAsState()
            val readings = rememberGameOverlayReadings(
                layout = current,
                sessionStartMs = sessionStart,
                lastSaveAtMs = lastSave,
                counterFps = null,
                hardwareReader = owner.hardwareStatsReader.takeIf { group == OverlayGroup.PERFORMANCE },
                pacing = pacing
            )
            val placement = current.placement(group)
            val drag = if (current.draggable) {
                Modifier.pointerInput(group) {
                    detectDragGestures(
                        onDragStart = { rects[group]?.let { dragOrigin[group] = it } },
                        onDragEnd = { drop(group) },
                        onDragCancel = {
                            dragOrigin.remove(group)
                            reposition()
                        }
                    ) { change, amount ->
                        change.consume()
                        moveBy(group, amount.x.roundToInt(), amount.y.roundToInt())
                    }
                }
            } else {
                Modifier
            }
            Box(drag) {
                when (group) {
                    OverlayGroup.STATS -> StatsGroup(
                        readouts = statsReadouts(current, readings),
                        style = current.style,
                        onStartSide = placement.corner.isStart,
                        snapped = !placement.floating,
                        outlined = current.draggable
                    )
                    OverlayGroup.PERFORMANCE -> PerformanceGroup(
                        meters = performanceMeters(current, readings),
                        style = current.style,
                        onStartSide = placement.corner.isStart,
                        snapped = !placement.floating,
                        outlined = current.draggable
                    )
                    OverlayGroup.PLAYERS -> Unit
                }
            }
        }

        private fun moveBy(group: OverlayGroup, dx: Int, dy: Int) {
            val view = views[group] ?: return
            val params = view.layoutParams as? WindowManager.LayoutParams ?: return
            params.x += dx
            params.y += dy
            rects[group] = GroupRect(params.x, params.y, view.width, view.height)
            updateLayout(view, params)
        }

        private fun updateLayout(view: View, params: WindowManager.LayoutParams) {
            runCatching { windowManager.updateViewLayout(view, params) }
                .onFailure { Log.w(TAG, "updateViewLayout failed", it) }
        }

        private fun drop(group: OverlayGroup) {
            dragOrigin.remove(group)
            val rect = rects[group] ?: return
            val placement = geometry().placementFor(rect, px(ComponentDefaults.GameOverlay.snapDistanceDp))
            val gameId = session.gameId
            owner.scope.launch { owner.layouts.edit(gameId) { it.withPlacement(group, placement) } }
        }

        private fun reposition() {
            val current = layout.value
            val geometry = geometry()
            val stats = views[OverlayGroup.STATS]?.takeIf { it.width > 0 && it.height > 0 }
                ?.let { geometry.place(current.stats, it.width, it.height) }
            val performance = views[OverlayGroup.PERFORMANCE]?.takeIf { it.width > 0 && it.height > 0 }?.let {
                val own = geometry.place(current.performance, it.width, it.height)
                if (stats == null) own else geometry.separate(stats, own, current.performance.corner, px(ComponentDefaults.GameOverlay.edgeMarginDp))
            }
            listOf(OverlayGroup.STATS to stats, OverlayGroup.PERFORMANCE to performance).forEach { (group, rect) ->
                if (rect == null || group in dragOrigin) return@forEach
                rects[group] = rect
                val view = views[group] ?: return@forEach
                val params = view.layoutParams as? WindowManager.LayoutParams ?: return@forEach
                if (params.x != rect.x || params.y != rect.y) {
                    params.x = rect.x
                    params.y = rect.y
                    updateLayout(view, params)
                }
            }
            owner._noticeClearance.value = geometry.noticeClearance(
                listOfNotNull(stats?.let { current.stats.corner to it }, performance?.let { current.performance.corner to it }),
                ComponentDefaults.GameOverlay.maxNoticeShiftRatio
            ).mapValues { (_, reach) -> reach / density }
        }

        private fun flags(touchable: Boolean): Int {
            val base = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
            return if (touchable) base else base or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }

        private fun params(touchable: Boolean) = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            flags(touchable),
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.LEFT
        }

        fun close() {
            scope.coroutineContext[Job]?.cancel()
            views.values.forEach { view ->
                runCatching { if (view.isAttachedToWindow) windowManager.removeView(view) }
                    .onFailure { Log.w(TAG, "removeView failed", it) }
            }
            views.clear()
            lifecycle.stop()
        }

        companion object {
            fun open(owner: GameOverlayWindow, shown: Shown): Host? {
                val windowContext = owner.windowContextFor(owner.gameDisplayId()) ?: return null
                val windowManager = windowContext.getSystemService(WindowManager::class.java) ?: return null
                return Host(owner, shown.session, windowContext, windowManager).also { it.attach(shown.layout) }
            }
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
            else -> throw IllegalArgumentException("No overlay window factory for ${modelClass.name}")
        } as T
    }

    private companion object {
        const val TAG = "GameOverlayWindow"
    }
}
