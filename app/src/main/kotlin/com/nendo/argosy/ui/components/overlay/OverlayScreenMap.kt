package com.nendo.argosy.ui.components.overlay

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import java.io.File
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.roundToIntRect
import com.nendo.argosy.data.model.GameOverlayLayout
import com.nendo.argosy.data.model.OverlayGroup
import com.nendo.argosy.hardware.overlay.FrameBar
import com.nendo.argosy.hardware.overlay.FramePacing
import com.nendo.argosy.hardware.overlay.FramePacingWindow
import com.nendo.argosy.libretro.ui.NetplayBorderHudSample
import com.nendo.argosy.libretro.ui.playerListPlace
import com.nendo.argosy.ui.common.OverlayPlace
import com.nendo.argosy.ui.common.OverlayPlacement
import com.nendo.argosy.ui.common.nameRes
import com.nendo.argosy.ui.components.HardwareStatsUi
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import kotlin.math.roundToInt

private const val SAMPLE_SESSION_MS = 84 * 60_000L
private const val SAMPLE_SINCE_SAVE_MS = 2 * 60_000L
private const val SAMPLE_FPS = 60
private const val SAMPLE_FRAME_NS = 16_666_667L
private const val SAMPLE_SLOW_FRAME_NS = 33_333_333L
private const val SAMPLE_SLOW_FRAME_EVERY = 23
private const val DP_PER_INCH = 160f

private val SAMPLE_HARDWARE = HardwareStatsUi(
    cpuMhz = 1_804,
    cpuLoad = 0.42f,
    cpuTempC = 54f,
    gpuMhz = 615,
    gpuLoad = 0.38f,
    gpuTempC = 49f
)

private val SAMPLE_PACING = FramePacingWindow(
    bars = List(FramePacing.WINDOW_FRAMES) { i ->
        val slow = i % SAMPLE_SLOW_FRAME_EVERY == SAMPLE_SLOW_FRAME_EVERY - 1
        FrameBar(if (slow) SAMPLE_SLOW_FRAME_NS else SAMPLE_FRAME_NS, onTarget = !slow)
    },
    targetNs = SAMPLE_FRAME_NS,
    fps = SAMPLE_FPS
)

/**
 * Readings for an overlay shown with no game running: the live clock and battery, with a sample
 * session, save time, frame rate, hardware load and frame pacing.
 */
@Composable
fun rememberOverlaySampleReadings(layout: GameOverlayLayout): GameOverlayReadings {
    val openedAt = remember { System.currentTimeMillis() }
    val live = rememberGameOverlayReadings(
        layout = layout,
        sessionStartMs = openedAt - SAMPLE_SESSION_MS,
        lastSaveAtMs = openedAt - SAMPLE_SINCE_SAVE_MS,
        counterFps = SAMPLE_FPS,
        hardwareReader = null,
        pacing = null
    )
    return live.copy(hardware = SAMPLE_HARDWARE, pacing = SAMPLE_PACING)
}

/**
 * The device screen in miniature with [layout]'s groups drawn where they stand, over the image at
 * [backdropPath] when there is one. [outlined] gets an accent outline and its name beside it,
 * toward the middle of the screen. A tap reports the place under it to [onPlaceTap].
 */
@Composable
fun OverlayScreenMap(
    layout: GameOverlayLayout,
    readings: GameOverlayReadings,
    outlined: OverlayGroup,
    backdropPath: String?,
    modifier: Modifier = Modifier,
    onPlaceTap: (OverlayPlace) -> Unit
) {
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val pxPerDp = configuration.densityDpi / DP_PER_INCH
    val screenWidth = with(density) { (configuration.screenWidthDp * pxPerDp).toDp() }
    val screenHeight = with(density) { (configuration.screenHeightDp * pxPerDp).toDp() }
    val theme = LocalArgosyTheme.current
    val frameShape = RoundedCornerShape(Dimens.radiusContainer)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val tap by rememberUpdatedState(onPlaceTap)
    var bounds by remember { mutableStateOf(emptyMap<OverlayGroup, GroupRect>()) }
    var playersBounds by remember { mutableStateOf<GroupRect?>(null) }
    val shown = remember(layout) { layout.copy(enabled = true, draggable = false) }

    BoxWithConstraints(
        modifier = modifier
            .aspectRatio(screenWidth / screenHeight)
            .clip(frameShape)
            .background(theme.surfaceBase)
            .border(Dimens.borderThin, theme.hairlineHigh, frameShape)
            .pointerInput(rtl) {
                detectTapGestures { point ->
                    tap(
                        OverlayPlace.at(
                            x = point.x / size.width,
                            y = point.y / size.height,
                            wallBand = ComponentDefaults.OverlayPage.mapWallBandRatio,
                            rtl = rtl
                        )
                    )
                }
            }
    ) {
        val scale = maxWidth / screenWidth
        if (backdropPath != null) {
            AsyncImage(
                model = File(backdropPath),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Box(
            modifier = Modifier
                .wrapContentSize(Alignment.TopStart, unbounded = true)
                .requiredSize(screenWidth, screenHeight)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin(0f, 0f)
                }
        ) {
            GameOverlay(layout = shown, readings = readings, onGroupBounds = { bounds = it })
            if (outlined == OverlayGroup.PLAYERS) {
                NetplayBorderHudSample(
                    playerListPlace(OverlayPlacement(layout.players.corner), layout.players.floating).onPlaced {
                        val at = it.positionInParent()
                        playersBounds = GroupRect(at.x.roundToInt(), at.y.roundToInt(), it.size.width, it.size.height)
                    }
                )
            }
        }
        (if (outlined == OverlayGroup.PLAYERS) playersBounds else bounds[outlined])?.let { rect ->
            val outline = Rect(
                left = rect.x * scale,
                top = rect.y * scale,
                right = rect.right * scale,
                bottom = rect.bottom * scale
            ).roundToIntRect()
            val pad = with(density) { Dimens.borderMedium.roundToPx() }
            Box(
                modifier = Modifier
                    .align(AbsoluteAlignment.TopLeft)
                    .absoluteOffset { IntOffset(outline.left - pad, outline.top - pad) }
                    .size(
                        with(density) { (outline.width + pad * 2).toDp() },
                        with(density) { (outline.height + pad * 2).toDp() }
                    )
                    .border(Dimens.borderMedium, theme.accent, RoundedCornerShape(Dimens.radiusSmall))
            )
            val labelRight = outline.center.x < constraints.maxWidth / 2
            Text(
                text = stringResource(outlined.nameRes),
                style = LocalArgosyType.current.caption,
                color = theme.accent,
                maxLines = 1,
                modifier = Modifier
                    .align(if (labelRight) AbsoluteAlignment.TopLeft else AbsoluteAlignment.TopRight)
                    .absoluteOffset {
                        val gap = Dimens.spacingXs.roundToPx()
                        if (labelRight) {
                            IntOffset(outline.right + pad + gap, outline.top)
                        } else {
                            IntOffset(outline.left - pad - gap - constraints.maxWidth, outline.top)
                        }
                    }
            )
        }
    }
}
