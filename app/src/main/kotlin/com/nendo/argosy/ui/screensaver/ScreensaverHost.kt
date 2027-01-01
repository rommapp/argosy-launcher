package com.nendo.argosy.ui.screensaver

import android.os.SystemClock
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.DualScreenManagerHolder
import com.nendo.argosy.data.preferences.ScreensaverPreferencesRepository
import com.nendo.argosy.domain.model.ScreensaverSettings
import com.nendo.argosy.ui.components.screenDimmerRemainingMs
import com.nendo.argosy.ui.dualscreen.PresentOnCompanionLive
import com.nendo.argosy.ui.dualscreen.PresentationSlot
import com.nendo.argosy.ui.dualscreen.SlotOwner
import com.nendo.argosy.ui.input.LocalInputDispatcher
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.PixelLook
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.reducedMotion
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

private val Tokens = ComponentDefaults.Screensaver
private const val START_GRACE_MS = 700L

@HiltViewModel
class ScreensaverViewModel @Inject constructor(
    preferences: ScreensaverPreferencesRepository,
    val slides: ScreensaverSlides,
    val sleep: ScreensaverSleep
) : ViewModel() {
    val settings: StateFlow<ScreensaverSettings> =
        preferences.settings.stateIn(viewModelScope, SharingStarted.Eagerly, ScreensaverSettings())
}

private enum class SaverPhase { IDLE, ENTERING, SHOWING, LEAVING }

/**
 * [content], which turns into the screensaver once [lastActivityAtMs] is long enough ago and [allowed]
 * holds, and back on any input. [onOpenGame] gets the game on screen when the player confirms.
 */
@Composable
fun ScreensaverHost(
    allowed: Boolean,
    lastActivityAtMs: Long,
    onOpenGame: (gameId: Long) -> Unit,
    viewModel: ScreensaverViewModel = hiltViewModel(),
    content: @Composable () -> Unit
) {
    val settings by viewModel.settings.collectAsState()
    var phase by remember { mutableStateOf(SaverPhase.IDLE) }
    var isWanted by remember { mutableStateOf(false) }
    var scene by remember { mutableStateOf<ScreensaverScene?>(null) }
    val canRun = allowed && argosyHasEveryScreen()
    val inPixels = PixelLook.isOn
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    HoldScreenEffect(canRun, settings, lastActivityAtMs, viewModel.sleep)
    LaunchedEffect(canRun, settings.startAfterMinutes, lastActivityAtMs) {
        if (!canRun || !settings.isOn || isWanted) return@LaunchedEffect
        delay(screenDimmerRemainingMs(lastActivityAtMs, SystemClock.elapsedRealtime(), settings.startAfterMs))
        isWanted = lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) && !foreignAppShows()
    }
    val currentCanRun by rememberUpdatedState(canRun)
    LaunchedEffect(Unit) { ScreensaverStage.previews.collect { if (currentCanRun) isWanted = true } }
    LaunchedEffect(isWanted) {
        if (!isWanted) return@LaunchedEffect
        viewModel.slides.scenes(settings, inPixels).collect { next ->
            if (scene == null) {
                ScreensaverStage.markStarted(SystemClock.elapsedRealtime())
                phase = SaverPhase.ENTERING
            }
            scene = next
        }
        if (scene == null) isWanted = false
    }
    val wake = { if (phase == SaverPhase.ENTERING || phase == SaverPhase.SHOWING) phase = SaverPhase.LEAVING }
    LaunchedEffect(lastActivityAtMs, canRun) {
        if (!canRun || lastActivityAtMs > ScreensaverStage.startedAtMs.value + START_GRACE_MS) wake()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        phase = SaverPhase.IDLE
        isWanted = false
        scene = null
    }

    SaverStage(
        phase = phase,
        scene = scene,
        onEntered = { if (phase == SaverPhase.ENTERING) phase = SaverPhase.SHOWING },
        onLeft = {
            phase = SaverPhase.IDLE
            isWanted = false
            scene = null
        },
        onWake = wake,
        content = content
    )
    if (phase != SaverPhase.IDLE) {
        DisposableEffect(Unit) {
            ScreensaverStage.setShowing(true)
            onDispose { ScreensaverStage.setShowing(false) }
        }
        SaverInputEffect(onWake = wake, onOpenGame = { ScreensaverStage.shownGameId?.let(onOpenGame) })
    }
}

@Composable
private fun argosyHasEveryScreen(): Boolean {
    val manager = DualScreenManagerHolder.instance ?: return true
    val hasTwo by manager.isDualScreenDevice.collectAsState()
    val isCompanionUp by manager.isCompanionActive.collectAsState()
    val hasPresentation by manager.presentationUp.collectAsState()
    val presentationsInView by ScreensaverStage.presentationsInView.collectAsState()
    return !hasTwo || isCompanionUp && (!hasPresentation || presentationsInView > 0)
}

private fun foreignAppShows(): Boolean = DualScreenManagerHolder.instance?.isForeignAppOnSecondary() == true

@Composable
private fun HoldScreenEffect(canRun: Boolean, settings: ScreensaverSettings, lastActivityAtMs: Long, sleep: ScreensaverSleep) {
    LaunchedEffect(canRun, settings, lastActivityAtMs) {
        val idleMs = SystemClock.elapsedRealtime() - lastActivityAtMs
        val holds = canRun && settings.holdsScreen(idleMs)
        ScreensaverStage.holdScreen(holds)
        if (!holds || settings.sleepAfterMinutes == ScreensaverSettings.NEVER) return@LaunchedEffect
        delay(settings.heldForMs - idleMs)
        ScreensaverStage.holdScreen(false)
        sleep.sleepIfAndroidDoesNot()
    }
    DisposableEffect(Unit) { onDispose { ScreensaverStage.holdScreen(false) } }
}

@Composable
private fun SaverInputEffect(onWake: () -> Unit, onOpenGame: () -> Unit) {
    val dispatcher = LocalInputDispatcher.current
    val currentWake by rememberUpdatedState(onWake)
    val currentOpen by rememberUpdatedState(onOpenGame)
    val input = remember { ScreensaverInput(onWake = { currentWake() }, onOpenGame = { currentOpen() }) }
    DisposableEffect(dispatcher, input) {
        dispatcher.setInterceptHandler(input)
        onDispose { dispatcher.releaseInterceptHandler(input) }
    }
}

@Composable
private fun SaverStage(
    phase: SaverPhase,
    scene: ScreensaverScene?,
    onEntered: () -> Unit,
    onLeft: () -> Unit,
    onWake: () -> Unit,
    content: @Composable () -> Unit
) {
    var covered by remember { mutableFloatStateOf(0f) }
    val breakup = rememberPixelBreakup()
    val still = reducedMotion()
    val currentWake by rememberUpdatedState(onWake)
    LaunchedEffect(phase) {
        val goal = if (phase == SaverPhase.ENTERING) 1f else 0f
        when {
            phase == SaverPhase.IDLE || phase == SaverPhase.SHOWING -> return@LaunchedEffect
            still -> covered = goal
            PixelLook.isOn -> breakup.run { covered = goal }
            else -> animate(
                initialValue = covered,
                targetValue = goal,
                animationSpec = tween(if (phase == SaverPhase.ENTERING) Tokens.enterMs else Tokens.leaveMs, easing = Motion.argosyEase)
            ) { value, _ -> covered = value }
        }
        if (phase == SaverPhase.ENTERING) onEntered() else onLeft()
    }
    LaunchedEffect(phase == SaverPhase.IDLE) { if (phase == SaverPhase.IDLE) covered = 0f }
    val isUp = phase != SaverPhase.IDLE && scene != null
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().brokenUpBy(breakup)) {
            Box(if (isUp) Modifier.fillMaxSize().blurredAway(covered) else Modifier.fillMaxSize()) { content() }
            if (isUp && scene != null) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .blurredAway(1f - covered)
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    awaitPointerEvent().changes.forEach { it.consume() }
                                    currentWake()
                                }
                            }
                        }
                ) { SaverOnScreens(scene) }
            }
        }
        PixelBlocks(breakup)
    }
}

@Composable
private fun SaverOnScreens(scene: ScreensaverScene) {
    val hasPresentation = DualScreenManagerHolder.instance?.presentationUp?.collectAsState()?.value == true
    if (!hasPresentation) {
        ScreensaverPicture(scene, onShown = ScreensaverStage::show)
        return
    }
    PresentOnCompanionLive(SlotOwner("screensaver"), PresentationSlot.Screensaver(scene))
    Box(Modifier.fillMaxSize().background(Color.Black))
}

/**
 * The screensaver on the presentation screen, which comes out of a blur or, in the 16-bit look, out of
 * large pixels.
 */
@Composable
fun ScreensaverOnPresentation(scene: ScreensaverScene) {
    var shown by remember { mutableFloatStateOf(0f) }
    val breakup = rememberPixelBreakup()
    val still = reducedMotion()
    LaunchedEffect(Unit) {
        when {
            still -> shown = 1f
            PixelLook.isOn -> breakup.run { shown = 1f }
            else -> animate(0f, 1f, animationSpec = tween(Tokens.enterMs, easing = Motion.argosyEase)) { value, _ -> shown = value }
        }
    }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Box(Modifier.fillMaxSize().brokenUpBy(breakup)) {
            Box(Modifier.fillMaxSize().blurredAway(1f - shown)) { ScreensaverPicture(scene, onShown = ScreensaverStage::show) }
        }
        PixelBlocks(breakup)
    }
}

private fun Modifier.blurredAway(share: Float): Modifier =
    graphicsLayer { alpha = 1f - share }.blur((Tokens.blurDp * share).dp)
