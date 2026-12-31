package com.nendo.argosy.ui.screens.settings.components

import android.graphics.Bitmap
import android.hardware.BatteryState
import android.os.Build
import android.view.InputDevice
import android.view.KeyEvent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.graphicsLayer
import com.nendo.argosy.ui.common.PadArt
import com.nendo.argosy.ui.theme.generated.ColorTokens
import com.nendo.argosy.ui.theme.generated.MotionTokens
import com.nendo.argosy.ui.theme.loopingFloat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.nendo.argosy.DualScreenManagerHolder
import com.nendo.argosy.R
import com.nendo.argosy.core.input.VirtualPads
import com.nendo.argosy.core.input.isPhysicalGamepad
import com.nendo.argosy.core.input.pads.JoyConIds
import com.nendo.argosy.core.input.pads.JoyCons
import com.nendo.argosy.hardware.vpad.HeldJoyCon
import com.nendo.argosy.hardware.vpad.MapperSkipList
import com.nendo.argosy.ui.common.BlurredBackdrop
import com.nendo.argosy.ui.common.ControllerArt
import com.nendo.argosy.ui.components.BatteryIcon
import com.nendo.argosy.ui.components.FooterHintItem
import com.nendo.argosy.ui.components.FooterHintsWithState
import com.nendo.argosy.ui.components.HintClusterRowWithState
import com.nendo.argosy.ui.components.NavBarClearanceSpacer
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.input.GamepadEvent
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.input.LocalGamepadInputHandler
import com.nendo.argosy.ui.input.ModalPresenceEffect
import com.nendo.argosy.ui.components.Scrim
import com.nendo.argosy.ui.components.rememberOverlayDepth
import com.nendo.argosy.ui.primitives.FocusIndicators
import com.nendo.argosy.ui.primitives.argosyFocusIndicators
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.PixelLook
import com.nendo.argosy.ui.retro.RetroColors
import com.nendo.argosy.ui.retro.rememberMenuSkin
import com.nendo.argosy.ui.retro.pixelBackdrop
import com.nendo.argosy.ui.retro.pixelWindowGround
import com.nendo.argosy.ui.util.clickableNoFocus

private const val PLAYER_DOT_COUNT = 4

/**
 * Full-screen controller seating. [onDismiss] runs when a player finishes; [onCancel] runs when B
 * comes from a pad without a seat. [drawsOwnFooter] is for hosts without the app's root guide bar,
 * such as the game screen; everywhere else the hints go to that bar. [overGame] draws the seats
 * over a blur of [gameFrame], or over a shade of the game when no frame comes. While
 * [awaitingFrame], nothing draws for a moment so the blur can lead; then the backdrop fades in and
 * the seats pop in. Once [closing], the seats pop out, the backdrop fades and [onClosed] runs.
 */
@Composable
fun ControllerOrderModal(
    controller: ControllerSeatController,
    onDismiss: () -> Unit,
    onCancel: () -> Unit = onDismiss,
    drawsOwnFooter: Boolean = false,
    overGame: Boolean = false,
    gameFrame: Bitmap? = null,
    awaitingFrame: Boolean = false,
    closing: Boolean = false,
    onClosed: () -> Unit = {}
) {
    ModalPresenceEffect()
    val state by controller.state.collectAsState()
    val gamepadInputHandler = LocalGamepadInputHandler.current
    val currentOnDismiss = rememberUpdatedState(onDismiss)
    val currentOnCancel = rememberUpdatedState(onCancel)

    DisposableEffect(controller) {
        onDispose { controller.close() }
    }
    LifecycleResumeEffect(controller) {
        controller.onShown(true)
        onPauseOrDispose { controller.onShown(false) }
    }

    DisposableEffect(gamepadInputHandler, controller) {
        val listener: (KeyEvent) -> Boolean = listener@{ event ->
            val isDown = event.action == KeyEvent.ACTION_DOWN
            if (isDown && event.repeatCount > 0) return@listener true
            if (!isDown && event.action != KeyEvent.ACTION_UP) return@listener true
            val outcome = controller.onKeyEvent(event, isDown) { keyCode ->
                gamepadInputHandler?.mapKeyToEvent(keyCode, event.deviceId)
            }
            playFeedback(outcome)
            when (outcome) {
                SeatKeyOutcome.READY -> currentOnDismiss.value()
                SeatKeyOutcome.CLOSE -> currentOnCancel.value()
                else -> Unit
            }
            true
        }
        gamepadInputHandler?.setRawKeyEventListener(listener)
        onDispose { gamepadInputHandler?.setRawKeyEventListener(null) }
    }

    val theme = LocalArgosyTheme.current
    if (overGame) {
        val entrance = remember { SeatEntrance(state.seats.size) }
        OverGameStage(gameFrame, awaitingFrame, closing, onClosed, entrance) {
            SeatScreen(controller, state, onDismiss, drawsOwnFooter, Modifier.fillMaxSize(), entrance)
        }
    } else {
        val ground = if (PixelLook.isOn) Modifier.pixelBackdrop(rememberMenuSkin()) else Modifier.background(theme.surfaceBase)
        SeatScreen(controller, state, onDismiss, drawsOwnFooter, Modifier.fillMaxSize().then(ground))
    }
}

private fun ControllerSeatController.onKeyEvent(
    event: KeyEvent,
    isDown: Boolean,
    eventFor: (keyCode: Int) -> GamepadEvent?
): SeatKeyOutcome {
    val device = event.device
    val half = device?.takeIf { event.scanCode != 0 }?.let(JoyCons::halfOf)
    if (half != null) {
        val key = JoyConKey(half, JoyConIds.padName(device.name), event.scanCode, JoyCons.isOnlyPad(half))
        return onJoyConKey(key, isDown, eventFor)
    }
    return onPadKey(eventFor(event.keyCode), isDown, device?.takeIf { it.isPhysicalGamepad() || VirtualPads.physicalBehind(it) != null })
}

private class SeatEntrance(slotCount: Int) {
    val text = Animatable(0f)
    val slots = List(slotCount) { Animatable(0f) }
    val drops = List(slotCount) { Animatable(0f) }

    suspend fun enter() = coroutineScope {
        launch { text.animateTo(1f, tween(MotionTokens.Tween.contentMs)) }
        slots.forEachIndexed { port, slot ->
            launch {
                delay(port * ComponentDefaults.SeatScreen.slotStaggerMs.toLong())
                slot.animateTo(1f, MotionTokens.Spring.focus)
            }
        }
    }

    suspend fun leave() = coroutineScope {
        launch { text.animateTo(0f, tween(MotionTokens.Tween.contentMs)) }
        drops.forEachIndexed { port, drop ->
            launch {
                delay(port * ComponentDefaults.SeatScreen.slotStaggerMs.toLong() / 2)
                drop.animateTo(1f, tween(MotionTokens.Tween.contentMs))
            }
        }
    }
}

private fun Modifier.enteringText(entrance: SeatEntrance?): Modifier =
    if (entrance == null) this else graphicsLayer { alpha = entrance.text.value }

private fun Modifier.enteringSlot(entrance: SeatEntrance?, port: Int): Modifier {
    if (entrance == null) return this
    val slot = entrance.slots.getOrNull(port) ?: return this
    val drop = entrance.drops.getOrNull(port) ?: return this
    return graphicsLayer {
        val shown = slot.value
        val scale = ComponentDefaults.SeatScreen.popFromScale + (1f - ComponentDefaults.SeatScreen.popFromScale) * shown
        scaleX = scale
        scaleY = scale
        translationY = drop.value * Dimens.spacingLg.toPx()
        alpha = shown.coerceIn(0f, 1f) * (1f - drop.value)
    }
}

@Composable
private fun OverGameStage(
    gameFrame: Bitmap?,
    awaitingFrame: Boolean,
    closing: Boolean,
    onClosed: () -> Unit,
    entrance: SeatEntrance,
    content: @Composable () -> Unit
) {
    val theme = LocalArgosyTheme.current
    val depth = rememberOverlayDepth()
    val backdrop = remember { Animatable(0f) }
    val frame = remember { Animatable(0f) }
    val currentOnClosed = rememberUpdatedState(onClosed)
    val currentAwaitingFrame = rememberUpdatedState(awaitingFrame)
    LaunchedEffect(closing) {
        if (closing) {
            entrance.leave()
            backdrop.animateTo(0f, tween(MotionTokens.Tween.pageMs))
            currentOnClosed.value()
        } else {
            withTimeoutOrNull(ComponentDefaults.SeatScreen.frameWaitMs.toLong()) {
                snapshotFlow { currentAwaitingFrame.value }.first { !it }
            }
            backdrop.animateTo(1f, tween(MotionTokens.Tween.pageMs))
            entrance.enter()
        }
    }
    LaunchedEffect(gameFrame) {
        if (gameFrame == null) return@LaunchedEffect
        if (backdrop.value == 0f) frame.snapTo(1f) else frame.animateTo(1f, tween(MotionTokens.Tween.pageMs))
    }
    val frameShown = frame.value
    val shade = (if (theme.isDark) Color.Black else Color.White)
        .copy(alpha = ComponentDefaults.SeatScreen.overGameDimAlpha * (1f - frameShown) * backdrop.value)
    Box(modifier = Modifier.fillMaxSize()) {
        if (gameFrame != null) {
            BlurredBackdrop(
                model = gameFrame,
                modifier = Modifier.graphicsLayer { alpha = frameShown * backdrop.value }
            )
        }
        Scrim(color = shade, modifier = Modifier.fillMaxSize(), depth = depth) {
            content()
        }
    }
}

@Composable
private fun SeatScreen(
    controller: ControllerSeatController,
    state: ControllerSeatState,
    onDismiss: () -> Unit,
    drawsOwnFooter: Boolean,
    modifier: Modifier,
    entrance: SeatEntrance? = null
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Column(
        modifier = modifier.clickableNoFocus {},
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(R.string.settings_controller_order_title),
            style = type.sectionTitle,
            color = theme.textSecondary,
            modifier = Modifier
                .fillMaxWidth()
                .padding(Dimens.spacingLg)
                .enteringText(entrance)
        )
        Spacer(modifier = Modifier.weight(1f))
        SeatPrompt(state.looseJoyCons, Modifier.enteringText(entrance))
        Spacer(modifier = Modifier.height(Dimens.spacingXl))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Dimens.spacingXl),
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd, Alignment.CenterHorizontally)
        ) {
            state.seats.forEachIndexed { port, holder ->
                SeatCard(
                    port = port,
                    holder = holder,
                    focused = state.focus == port,
                    unplugged = holder != null && holder.controllerId in state.unplugged,
                    onRelease = { controller.releaseSeat(port) },
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .widthIn(max = Dimens.seatCardMaxWidth)
                        .fillMaxWidth()
                        .height(Dimens.seatCardHeight)
                        .enteringSlot(entrance, port)
                )
            }
        }
        Spacer(modifier = Modifier.height(Dimens.spacingXl))
        GlyphSentence(
            textRes = R.string.settings_controller_order_ready,
            glyphs = listOf(SentenceGlyph.Button(InputButton.A)),
            style = type.row,
            modifier = Modifier
                .enteringText(entrance)
                .clip(RoundedCornerShape(Dimens.radiusControl))
                .argosyFocusIndicators(state.focus == READY_FOCUS, FocusIndicators.Ring, shape = RoundedCornerShape(Dimens.radiusControl))
                .clickableNoFocus { onDismiss() }
                .padding(Dimens.spacingSm)
        )
        Spacer(modifier = Modifier.weight(1f))
        val hints = listOf(
            FooterHintItem(InputButton.Y, stringResource(R.string.settings_controller_order_hint_clear_all))
        )
        val onHintClick: (InputButton) -> Unit = { button -> if (button == InputButton.Y) controller.clearAll() }
        if (drawsOwnFooter) {
            Box(modifier = Modifier.enteringText(entrance)) {
                HintClusterRowWithState(hints = hints, onHintClick = onHintClick)
            }
        } else {
            FooterHintsWithState(hints = hints, onHintClick = onHintClick)
            NavBarClearanceSpacer()
        }
    }
}

@Composable
private fun SeatPrompt(joyCons: LooseJoyCons, modifier: Modifier) {
    val type = LocalArgosyType.current
    val anyLoose = joyCons.sides.isNotEmpty()
    val onlyJoyConsWait = anyLoose && joyCons.nothingElse
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        if (!onlyJoyConsWait) {
            GlyphSentence(R.string.settings_controller_order_prompt, ANY_PAD_GLYPHS, type.screenTitle)
        }
        if (anyLoose) {
            val style = if (onlyJoyConsWait) type.screenTitle else type.row
            if (!onlyJoyConsWait) Spacer(modifier = Modifier.height(Dimens.spacingSm))
            if (joyCons.canPair) {
                GlyphSentence(R.string.settings_controller_order_joycon_both, PAIR_GLYPHS + RAIL_GLYPHS, style)
            } else {
                GlyphSentence(R.string.settings_controller_order_joycon_single, RAIL_GLYPHS, style)
            }
        }
        rememberHeldJoyCon()?.let { held ->
            Spacer(modifier = Modifier.height(Dimens.spacingSm))
            Text(
                text = stringResource(
                    when (held) {
                        HeldJoyCon.RECONNECT -> R.string.settings_controller_order_joycon_reconnect
                        HeldJoyCon.UNKNOWN -> R.string.settings_controller_order_joycon_held
                    }
                ),
                style = type.row,
                color = LocalArgosyTheme.current.statusWarning,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun rememberHeldJoyCon(): HeldJoyCon? {
    val context = LocalContext.current.applicationContext
    @Suppress("ProduceStateDoesNotAssignValue")
    val held by produceState<HeldJoyCon?>(null, context) {
        val skipList = MapperSkipList(context)
        while (true) {
            value = withContext(Dispatchers.IO) { skipList.heldJoyCon() }
            delay(HELD_JOY_CON_CHECK_MS)
        }
    }
    return held
}

private const val HELD_JOY_CON_CHECK_MS = 1_000L

private val ANY_PAD_GLYPHS = listOf(InputButton.LB, InputButton.RB, InputButton.A).map { SentenceGlyph.Button(it) }
private val PAIR_GLYPHS = listOf(SentenceGlyph.Printed("L"), SentenceGlyph.Printed("R"))
private val RAIL_GLYPHS = listOf(SentenceGlyph.Printed("SL"), SentenceGlyph.Printed("SR"))

private fun playFeedback(outcome: SeatKeyOutcome) {
    val event = when (outcome) {
        SeatKeyOutcome.CLAIMED, SeatKeyOutcome.READY -> GamepadEvent.Confirm
        SeatKeyOutcome.CLOSE, SeatKeyOutcome.RELEASED -> GamepadEvent.Back
        SeatKeyOutcome.CLEARED -> GamepadEvent.SecondaryAction
        SeatKeyOutcome.MOVED -> GamepadEvent.Right
        SeatKeyOutcome.NONE -> return
    }
    DualScreenManagerHolder.instance?.inputFeedback?.play(event, InputResult.HANDLED)
}

private val playerColors =
    listOf(RetroColors.low, ColorTokens.Domain.RetroLook.info, RetroColors.signal, RetroColors.good)

@Composable
private fun SeatCard(
    port: Int,
    holder: SeatHolder?,
    focused: Boolean,
    unplugged: Boolean,
    onRelease: () -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val shape = RoundedCornerShape(Dimens.radiusContainer)
    val inPixels = PixelLook.isOn
    val ink = if (inPixels) playerColors[port % playerColors.size] else theme.textPrimary
    val ring = Modifier.argosyFocusIndicators(focused, FocusIndicators.Ring, shape = shape)
    val base = if (inPixels) modifier.then(ring) else modifier.clip(shape).then(ring)
    val card = if (inPixels) {
        base.pixelWindowGround().clickableNoFocus(enabled = holder != null, onClick = onRelease)
    } else if (holder != null) {
        base.background(theme.surfaceRaised.copy(alpha = ComponentDefaults.SeatScreen.seatCardAlpha))
            .clickableNoFocus(onClick = onRelease)
    } else {
        base.border(Dimens.borderThin, theme.hairlineHigh, shape)
    }
    Box(modifier = card.padding(Dimens.spacingMd), contentAlignment = Alignment.Center) {
        if (holder == null) {
            Text(
                text = (port + 1).toString(),
                style = type.hero,
                color = if (inPixels) ink else theme.textSecondary
            )
            return@Box
        }
        val context = LocalContext.current
        val device = remember(holder.deviceId) {
            holder.deviceId?.let { InputDevice.getDevice(it) }?.let { com.nendo.argosy.core.input.heldDeviceOf(it) }
        }
        val otherHalf = remember(holder.otherHalfDeviceId) { holder.otherHalfDeviceId?.let { InputDevice.getDevice(it) } }
        val kind = remember(device, holder.controllerId) {
            ControllerArt.kindOf(context, holder.controllerId, device)
        }
        val name = if (holder.builtIn) Build.MODEL else holder.name ?: stringResource(R.string.settings_controller_order_default_name)
        val flash = if (unplugged) unpluggedFlash() else 1f
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            PlayerDots(port = port)
            PadArt(
                iconRes = kind.iconRes,
                ink = ink,
                disconnected = unplugged,
                slashInk = theme.statusWarning,
                modifier = Modifier
                    .size(Dimens.seatArtSize)
                    .graphicsLayer { alpha = flash }
            )
            Text(
                text = if (unplugged) stringResource(R.string.settings_controller_order_unplugged) else name,
                style = type.body,
                color = if (unplugged) theme.statusWarning else theme.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
            if (!unplugged) PadBattery(devices = listOfNotNull(device, otherHalf), tint = theme.textSecondary)
        }
    }
}

@Composable
private fun unpluggedFlash(): Float {
    val transition = rememberInfiniteTransition(label = "seatUnplugged")
    val alpha by transition.loopingFloat(
        initialValue = ColorTokens.Text.primaryAlpha,
        targetValue = ColorTokens.Text.disabledAlpha,
        animationSpec = infiniteRepeatable(
            animation = tween(MotionTokens.Tween.pulseMs, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "seatUnpluggedAlpha"
    )
    return alpha
}

@Composable
private fun PlayerDots(port: Int) {
    val accent = LocalArgosyTheme.current.accent
    val unlit = LocalArgosyTheme.current.hairlineHigh
    Row(horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXs)) {
        repeat(PLAYER_DOT_COUNT) { index ->
            Box(
                modifier = Modifier
                    .size(Dimens.spacingSm)
                    .background(if (index == port) accent else unlit, RoundedCornerShape(Dimens.radiusSmall))
            )
        }
    }
}

private data class PadBatteryReading(val level: Int, val isCharging: Boolean)

@Composable
internal fun PadBattery(devices: List<InputDevice>, tint: Color) {
    val deviceIds = devices.map { it.id }
    var reading by remember(deviceIds) { mutableStateOf<PadBatteryReading?>(null) }
    LaunchedEffect(deviceIds) {
        reading = withContext(Dispatchers.IO) { devices.mapNotNull(::readPadBattery).minByOrNull { it.level } }
    }
    val battery = reading
    if (battery == null) {
        Spacer(modifier = Modifier.size(width = Dimens.iconMd, height = Dimens.batteryIconHeight))
        return
    }
    BatteryIcon(
        level = battery.level,
        isCharging = battery.isCharging,
        color = tint,
        modifier = Modifier.size(width = Dimens.iconMd, height = Dimens.batteryIconHeight)
    )
}

private fun readPadBattery(device: InputDevice): PadBatteryReading? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
    val battery = device.batteryState
    if (!battery.isPresent || battery.capacity.isNaN()) return null
    return PadBatteryReading((battery.capacity * 100).toInt(), battery.status == BatteryState.STATUS_CHARGING)
}
