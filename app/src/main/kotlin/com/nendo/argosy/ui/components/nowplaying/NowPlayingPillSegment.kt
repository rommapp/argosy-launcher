package com.nendo.argosy.ui.components.nowplaying

import android.content.Context
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import com.nendo.argosy.ui.theme.reducedMotion
import kotlinx.coroutines.delay
import kotlin.math.ceil
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.ui.audio.AmbientAudioManager
import com.nendo.argosy.ui.audio.AmbientPlaybackState
import com.nendo.argosy.ui.audio.NowPlayingPillPolicy
import com.nendo.argosy.ui.audio.book.AudiobookPlayer
import com.nendo.argosy.ui.audio.book.BookPlaybackState
import com.nendo.argosy.ui.audio.book.asPlayback
import com.nendo.argosy.ui.navigation.Screen
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.loopingFloat
import com.nendo.argosy.ui.util.clickableNoFocus
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.StateFlow

data class NowPlayingPillUi(
    val title: String,
    val artist: String?,
    val playing: Boolean
)

fun nowPlayingPill(playback: AmbientPlaybackState, suppressed: Boolean): NowPlayingPillUi? {
    if (suppressed || playback.userPaused || !playback.hasQueue) return null
    val title = playback.displayTitle?.takeIf { it.isNotBlank() } ?: return null
    return NowPlayingPillUi(
        title = title,
        artist = playback.displayArtist?.takeIf { it.isNotBlank() },
        playing = playback.isAudible
    )
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface NowPlayingPillEntryPoint {
    fun ambientAudioManager(): AmbientAudioManager
    fun nowPlayingPillPolicy(): NowPlayingPillPolicy
    fun audiobookPlayer(): AudiobookPlayer
}

/**
 * The screen that plays what is open: the page of [book], or Now Playing without one.
 */
fun nowPlayingRoute(book: BookPlaybackState?): String =
    book?.let { Screen.Audiobook.createRoute(it.serverId, it.itemId) } ?: Screen.NowPlaying.route

internal fun isNowPlayingScreen(route: String?, isBookOpen: Boolean): Boolean =
    if (isBookOpen) route?.startsWith("${Screen.ROUTE_AUDIOBOOK}/") == true else route == Screen.ROUTE_NOW_PLAYING

private fun pillEntryPoint(context: Context): NowPlayingPillEntryPoint =
    EntryPointAccessors.fromApplication(context.applicationContext, NowPlayingPillEntryPoint::class.java)

@Composable
private fun rememberPillEntryPoint(): NowPlayingPillEntryPoint {
    val context = LocalContext.current
    return remember { pillEntryPoint(context) }
}

/**
 * Gives the route of [nowPlayingRoute] at the moment it is called.
 */
@Composable
fun rememberNowPlayingRoute(): () -> String {
    val player = rememberPillEntryPoint().audiobookPlayer()
    return remember(player) { { nowPlayingRoute(player.state.value) } }
}

/**
 * Whether the screen at [route] is the one the pill would open.
 */
@Composable
fun showsNowPlaying(route: String?): Boolean {
    val book by rememberPillEntryPoint().audiobookPlayer().state.collectAsState()
    return isNowPlayingScreen(route, book != null)
}

/**
 * Runs [onOpen] for every pill tap made on a surface that cannot navigate the control screen
 * itself. Composed once, by the host that owns navigation.
 */
@Composable
fun NowPlayingPillOpenRequests(onOpen: () -> Unit) {
    val policy = rememberPillEntryPoint().nowPlayingPillPolicy()
    val currentOnOpen by rememberUpdatedState(onOpen)
    LaunchedEffect(policy) {
        policy.openRequests.collect { currentOnOpen() }
    }
}

/**
 * The pill tap for the visual screen: it asks the control screen to open Now Playing. Null, which
 * hides the segment, while the control screen already shows Now Playing or a game owns the screen.
 */
@Composable
fun rememberPresentationNowPlayingOpener(primaryRoute: StateFlow<String?>?, inGame: Boolean): (() -> Unit)? {
    val policy = rememberPillEntryPoint().nowPlayingPillPolicy()
    val route = primaryRoute?.collectAsState()?.value
    val open: () -> Unit = remember(policy) { { policy.requestOpen() } }
    val isShown = showsNowPlaying(route)
    return open.takeIf { !inGame && !isShown }
}

@Composable
fun NowPlayingPillSegment(
    onOpen: () -> Unit,
    textColor: Color,
    textStyle: TextStyle,
    modifier: Modifier = Modifier,
    showsLabel: Boolean = true,
    glyphSize: Dp = Dimens.iconSm
) {
    val entry = rememberPillEntryPoint()
    val music by entry.ambientAudioManager().playback.collectAsState()
    val book by entry.audiobookPlayer().state.collectAsState()
    val playback = remember(book, music) { book?.asPlayback() ?: music }
    val suppressed by entry.nowPlayingPillPolicy().suppressed.collectAsState()
    val pill = nowPlayingPill(playback, suppressed) ?: return
    val label = pill.artist?.let { stringResource(R.string.ui_status_bar_now_playing_label, pill.title, it) }
        ?: pill.title
    Layout(
        modifier = modifier
            .clip(RoundedCornerShape(Dimens.radiusSmall))
            .clickableNoFocus(onClick = onOpen)
            .padding(horizontal = Dimens.spacingXs, vertical = Dimens.borderMedium),
        content = {
            EqualiserGlyph(playing = pill.playing, glyphSize = glyphSize)
            if (showsLabel) {
                MarqueeLabel(text = label, color = textColor, style = textStyle)
            }
        }
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val gapPx = Dimens.spacingXs.roundToPx()
        val glyph = measurables[0].measure(loose)
        val labelMeasurable = measurables.getOrNull(1)
        val room = if (constraints.hasBoundedWidth) constraints.maxWidth - glyph.width - gapPx else Int.MAX_VALUE
        val labelPlaceable = labelMeasurable?.let {
            val labelWidth = it.maxIntrinsicWidth(loose.maxHeight)
            val cap = ComponentDefaults.StatusPill.nowPlayingMaxWidthDp.dp.roundToPx()
            if (nowPlayingLabelFits(labelWidth, room, cap)) it.measure(loose.copy(maxWidth = minOf(labelWidth, cap))) else null
        }
        val width = glyph.width + (labelPlaceable?.let { it.width + gapPx } ?: 0)
        val height = maxOf(glyph.height, labelPlaceable?.height ?: 0)
        layout(constraints.constrainWidth(width), constraints.constrainHeight(height)) {
            glyph.placeRelative(0, (height - glyph.height) / 2)
            labelPlaceable?.let { it.placeRelative(glyph.width + gapPx, (height - it.height) / 2) }
        }
    }
}

@Composable
private fun EqualiserGlyph(playing: Boolean, glyphSize: Dp) {
    val theme = LocalArgosyTheme.current
    val spec = ComponentDefaults.StatusPill
    val color = if (playing) theme.accentInk else theme.textSecondary
    val description = stringResource(R.string.ui_status_bar_now_playing_desc)
    val phase: State<Float>? = if (playing) {
        rememberInfiniteTransition(label = "nowPlayingEqualiser").loopingFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(spec.equaliserCycleMs, easing = LinearEasing)),
            label = "nowPlayingEqualiserPhase"
        )
    } else {
        null
    }
    Canvas(
        modifier = Modifier
            .size(glyphSize)
            .semantics { contentDescription = description }
    ) {
        val count = spec.equaliserBarCount
        val barWidth = size.width * spec.equaliserBarWidthRatio
        val gap = if (count > 1) (size.width - barWidth * count) / (count - 1) else 0f
        val radius = CornerRadius(barWidth / 2f, barWidth / 2f)
        val currentPhase = phase?.value ?: 0f
        for (index in 0 until count) {
            val height = size.height * equaliserBarFraction(index, count, currentPhase, spec.equaliserMinHeightRatio)
            drawRoundRect(
                color = color,
                topLeft = Offset(index * (barWidth + gap), size.height - height),
                size = Size(barWidth, height),
                cornerRadius = radius
            )
        }
    }
}

@Composable
private fun MarqueeLabel(text: String, color: Color, style: TextStyle, modifier: Modifier = Modifier) {
    val spec = ComponentDefaults.StatusPill
    val density = LocalDensity.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val reduced = reducedMotion()
    var overflowPx by remember(text) { mutableFloatStateOf(0f) }
    var visibleWidthPx by remember(text) { mutableIntStateOf(0) }
    var scrolling by remember(text) { mutableStateOf(false) }
    val offset = remember(text) { Animatable(0f) }
    val overflowing = overflowPx > 0f
    LaunchedEffect(text, overflowing, reduced) {
        if (!overflowing || reduced) return@LaunchedEffect
        delay(spec.nowPlayingMarqueeDelayMs.toLong())
        val pxPerSecond = with(density) { spec.nowPlayingMarqueeDpPerSecond.dp.toPx() }
        scrolling = true
        offset.animateTo(
            targetValue = overflowPx,
            animationSpec = tween(marqueeDurationMs(overflowPx, pxPerSecond), easing = LinearEasing)
        )
        offset.snapTo(0f)
        scrolling = false
    }
    Box(modifier = modifier.clipToBounds()) {
        if (scrolling) {
            Text(
                text = text,
                style = style,
                color = color,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .width(with(density) { visibleWidthPx.toDp() })
                    .wrapContentWidth(align = Alignment.Start, unbounded = true)
                    .graphicsLayer { translationX = if (rtl) offset.value else -offset.value }
            )
        } else {
            Text(
                text = text,
                style = style,
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { layout ->
                    visibleWidthPx = layout.size.width
                    val hidden = ceil(layout.multiParagraph.intrinsics.maxIntrinsicWidth) - layout.size.width
                    overflowPx = if (hidden > 1f) hidden else 0f
                }
            )
        }
    }
}
