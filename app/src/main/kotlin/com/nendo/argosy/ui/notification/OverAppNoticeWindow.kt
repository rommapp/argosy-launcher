package com.nendo.argosy.ui.notification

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
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.nendo.argosy.DualScreenManagerHolder
import com.nendo.argosy.core.input.ConnectedControllerTracker
import com.nendo.argosy.core.locale.LocaleHelper
import com.nendo.argosy.core.notification.NotificationManager
import com.nendo.argosy.core.notification.ResolvedNotice
import com.nendo.argosy.core.notification.severity
import com.nendo.argosy.data.preferences.NoticeCorner
import com.nendo.argosy.data.preferences.DisplayPreferencesRepository
import com.nendo.argosy.data.preferences.SessionStateStore
import com.nendo.argosy.data.preferences.UserPreferencesRepository
import com.nendo.argosy.hardware.AmbientLedManager
import com.nendo.argosy.hardware.ComposeWindowOwner
import com.nendo.argosy.ui.common.ChromeReserve
import com.nendo.argosy.ui.common.OverlayKind
import com.nendo.argosy.ui.common.OverlayPanelState
import com.nendo.argosy.ui.common.OverlayPlacement
import com.nendo.argosy.ui.common.OverlayRequest
import com.nendo.argosy.ui.common.placeOverlays
import com.nendo.argosy.ui.notification.milestones.MilestoneBand
import com.nendo.argosy.ui.notification.milestones.isNarrowForMilestones
import com.nendo.argosy.ui.notification.milestones.runMilestoneHold
import com.nendo.argosy.ui.notification.milestones.timeline
import com.nendo.argosy.ui.theme.ArgosyDarkTheme
import com.nendo.argosy.ui.theme.ThemeViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Draws [NotificationManager.overAppNotices] one at a time in a window above whatever app is on
 * the game's display, in the corner the notice settings name, never focusable or touchable. A
 * notice with the key of the one on screen replaces it in place. The window exists only while a
 * notice is held, and needs the draw-over-apps permission. While [OverlayPanelState] has a panel
 * open on that display the band hides and its hold pauses, and later notices wait behind it.
 */
@Singleton
class OverAppNoticeWindow @Inject constructor(
    @ApplicationContext private val context: Context,
    private val notificationManager: NotificationManager,
    private val preferencesRepository: UserPreferencesRepository,
    private val displayPreferences: DisplayPreferencesRepository,
    private val ambientLedManager: AmbientLedManager,
    private val controllerTracker: ConnectedControllerTracker,
    private val gameOverlayWindow: dagger.Lazy<com.nendo.argosy.ui.overlay.GameOverlayWindow>
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val pending = ArrayDeque<ResolvedNotice>()
    private val showing = MutableStateFlow<ResolvedNotice?>(null)
    private var collector: Job? = null
    private var drain: Job? = null

    fun start() {
        if (collector != null) return
        collector = scope.launch {
            notificationManager.overAppNotices.collect { notice -> enqueue(notice) }
        }
    }

    private fun enqueue(notice: ResolvedNotice) {
        val shown = showing.value
        if (notice.key != null && shown?.key == notice.key) {
            showing.value = notice
            return
        }
        val queuedIndex = notice.key?.let { key -> pending.indexOfFirst { it.key == key } } ?: -1
        if (queuedIndex >= 0) pending[queuedIndex] = notice else pending.addLast(notice)
        if (drain?.isActive != true) drain = scope.launch { drainQueue() }
    }

    private suspend fun drainQueue() {
        while (pending.isNotEmpty()) {
            val displayId = gameDisplayId()
            OverlayPanelState.isOpenOn(displayId).first { open -> !open }
            if (!Settings.canDrawOverlays(context)) {
                pending.clear()
                return
            }
            present(pending.removeFirst(), displayId)
        }
    }

    private suspend fun present(notice: ResolvedNotice, displayId: Int) {
        val windowContext = windowContextFor(displayId) ?: return
        val windowManager = windowContext.getSystemService(WindowManager::class.java) ?: return
        val placement = placeOverlays(
            listOf(OverlayRequest(OverlayKind.NOTICES, notificationManager.preferences.value.corner)),
            ChromeReserve(gameOverlayDp = gameOverlayWindow.get().noticeClearance.value)
        ).getValue(OverlayKind.NOTICES)
        val owner = ComposeWindowOwner()
        val theme = ViewModelProvider(owner.viewModelStore, ThemeFactory())[ThemeViewModel::class.java]
        val finished = CompletableDeferred<Unit>()
        val gated = OverlayPanelState.isOpenOn(displayId)
        showing.value = notice
        owner.start()
        val view = ComposeView(windowContext).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setContent {
                ArgosyDarkTheme(viewModel = theme) {
                    OverAppNoticeBand(
                        notice = showing,
                        placement = placement,
                        gated = gated,
                        onFinished = {
                            showing.value = null
                            finished.complete(Unit)
                        }
                    )
                }
            }
        }
        val added = runCatching { windowManager.addView(view, layoutParams(placement.corner)) }
            .onFailure { Log.w(TAG, "addView failed", it) }
            .isSuccess
        if (added) finished.await()
        showing.value = null
        removeView(windowManager, view)
        owner.stop()
    }

    private fun removeView(windowManager: WindowManager, view: View) {
        runCatching { if (view.isAttachedToWindow) windowManager.removeView(view) }
            .onFailure { Log.w(TAG, "removeView failed", it) }
    }

    private fun layoutParams(corner: NoticeCorner): WindowManager.LayoutParams {
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = (if (corner.isTop) Gravity.TOP else Gravity.BOTTOM) or
                (if (corner.isStart) Gravity.START else Gravity.END)
        }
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

    private inner class ThemeFactory : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = when (modelClass) {
            ThemeViewModel::class.java -> ThemeViewModel(
                preferencesRepository = preferencesRepository,
                displayPreferences = displayPreferences,
                ambientLedManager = ambientLedManager,
                connectedControllerTracker = controllerTracker
            )
            else -> throw IllegalArgumentException("No notice window factory for ${modelClass.name}")
        } as T
    }

    private companion object {
        const val TAG = "OverAppNoticeWindow"
    }
}

@Composable
private fun InAppLanguage(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val localized = remember(context) { LocaleHelper.wrap(context, SessionStateStore(context).getAppLanguage()) }
    CompositionLocalProvider(LocalContext provides localized, content = content)
}

@Composable
private fun OverAppNoticeBand(
    notice: StateFlow<ResolvedNotice?>,
    placement: OverlayPlacement,
    gated: Flow<Boolean>,
    onFinished: () -> Unit
) {
    val shown = notice.collectAsState().value ?: return
    var frame by remember { mutableStateOf(NoticeHoldFrame.Hidden) }
    val milestones = shown.milestones
    val isNarrow = isNarrowForMilestones()
    LaunchedEffect(shown) {
        if (milestones != null) {
            runMilestoneHold(milestones, milestones.timeline(inGame = true, isNarrow), gated, onFrame = { frame = it })
        } else {
            runNoticeHold(shown.duration.ms, gated, onFrame = { frame = it })
        }
        frame = NoticeHoldFrame.Expired
        delay(NOTICE_BAND_EXIT_MS)
        onFinished()
    }
    if (milestones != null) {
        InAppLanguage {
            MilestoneBand(
                notice = milestones,
                frame = frame,
                corner = placement.corner,
                inGame = true,
                modifier = Modifier.padding(placement.bandEdgeInsets())
            )
        }
        return
    }
    NoticeBand(
        visible = frame.visible,
        corner = placement.corner,
        text = NoticeBandText(title = shown.title, subtitle = shown.body),
        art = shown.images.takeIf { it.isNotEmpty() }?.let { NoticeBandArt.Images(it, shown.imageTotal) }
            ?: shown.type.severity().fallbackArt(),
        accent = shown.accentColor?.let { Color(it) } ?: shown.type.severity().accentColor(),
        bar = frame.holdBar(durationMs = shown.duration.ms, restartKey = shown),
        modifier = Modifier.padding(placement.bandEdgeInsets())
    )
}
