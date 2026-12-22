package com.nendo.argosy.ui.screens.home.columns

import android.graphics.Bitmap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.nendo.argosy.data.social.FriendActivity
import com.nendo.argosy.ui.common.ExpandingClipShape
import com.nendo.argosy.ui.common.rememberFileImageModel
import com.nendo.argosy.ui.components.GameTitle
import com.nendo.argosy.ui.components.GameVideoPlayer
import com.nendo.argosy.ui.screens.home.BAND_FACT_SEPARATOR
import com.nendo.argosy.ui.screens.home.HomeColumnUi
import com.nendo.argosy.ui.screens.home.HomeGameUi
import com.nendo.argosy.ui.screens.home.HomeRowItem
import com.nendo.argosy.ui.screens.home.HomeUiState
import com.nendo.argosy.ui.screens.home.delegates.VideoPreviewPhase
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.motionDuration
import com.nendo.argosy.ui.theme.motionSpec
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.clickableNoFocus
import kotlinx.coroutines.delay

private val Tokens = ComponentDefaults.HomeColumns

@Composable
internal fun ColumnsVideoTakeover(
    uiState: HomeUiState,
    muted: Boolean,
    windowBounds: () -> Rect?,
    progress: () -> Float,
    onReady: (String) -> Unit,
    onError: (String) -> Unit,
    onBeginTakeover: (String) -> Unit,
    onShowInfo: (String) -> Unit,
    onFinishRestore: () -> Unit,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    onCoverLoadFailed: (Long, String) -> Unit,
    onCoverLoaded: (Long, Bitmap) -> Unit,
    expands: Boolean,
    dimAlpha: Float,
    modifier: Modifier = Modifier
) {
    val videoClip = uiState.videoPreviewClip ?: return
    val phase = uiState.videoPreviewPhase
    if (phase == VideoPreviewPhase.IDLE) return
    val bounds = windowBounds() ?: return
    val reduced = reducedMotion()
    val expandMs = motionDuration(Motion.durationMedium)
    val beginTakeover by rememberUpdatedState(onBeginTakeover)
    val showInfo by rememberUpdatedState(onShowInfo)
    val finishRestore by rememberUpdatedState(onFinishRestore)
    LaunchedEffect(phase, videoClip.key, reduced, expands) {
        when (phase) {
            VideoPreviewPhase.PLAYING -> {
                if (!expands) return@LaunchedEffect
                if (!reduced) delay(Tokens.takeoverBeatMs.toLong())
                beginTakeover(videoClip.key)
            }
            VideoPreviewPhase.EXPANDED -> {
                delay((expandMs + Tokens.takeoverInfoDelayMs).toLong())
                showInfo(videoClip.key)
            }
            VideoPreviewPhase.RESTORING -> {
                delay(expandMs.toLong())
                finishRestore()
            }
            VideoPreviewPhase.IDLE, VideoPreviewPhase.LOADING, VideoPreviewPhase.INFO -> Unit
        }
    }
    val fade = motionSpec(tween<Float>(Motion.durationMedium, easing = Motion.argosyEase))
    val videoAlpha by animateFloatAsState(
        targetValue = if (phase == VideoPreviewPhase.PLAYING || phase.isExpanded) 1f else 0f,
        animationSpec = fade,
        label = "columns-video"
    )
    val infoShown by animateFloatAsState(
        targetValue = if (phase == VideoPreviewPhase.INFO) 1f else 0f,
        animationSpec = fade,
        label = "columns-video-info"
    )
    var origin by remember { mutableStateOf(Offset.Zero) }
    val scrim = LocalArgosyTheme.current.surfaceBase
    BoxWithConstraints(modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot() }) {
        val surfaceWidth = maxWidth
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    shape = ExpandingClipShape(bounds.translate(-origin), progress(), 0f)
                    clip = true
                    alpha = videoAlpha
                }
        ) {
            GameVideoPlayer(
                clip = videoClip,
                muted = muted,
                onReady = { onReady(videoClip.key) },
                onError = { onError(videoClip.key) },
                modifier = Modifier.fillMaxSize()
            )
            Box(
                Modifier
                    .matchParentSize()
                    .background(Color.Black.copy(alpha = dimAlpha))
                    .clickableNoFocus(onClick = onTap, onLongClick = onLongPress)
            )
        }
        val column = uiState.columns.focusedColumn
        val item = uiState.columns.focusedItem
        val game = (item as? HomeRowItem.Game)?.game
        if (column != null && item != null && game != null && infoShown > 0f) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .fillMaxHeight(Tokens.takeoverScrimHeightRatio)
                    .graphicsLayer { alpha = infoShown }
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, scrim.copy(alpha = Tokens.bottomScrimAlpha))
                        )
                    )
            )
            TakeoverInfo(
                column = column,
                item = item,
                game = game,
                friends = uiState.friendsFor(game),
                shown = { infoShown },
                surfaceWidth = surfaceWidth,
                onCoverLoadFailed = onCoverLoadFailed,
                onCoverLoaded = onCoverLoaded,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(Tokens.edgeDp.dp)
            )
        }
    }
}

@Composable
private fun TakeoverInfo(
    column: HomeColumnUi,
    item: HomeRowItem,
    game: HomeGameUi,
    friends: List<FriendActivity>,
    shown: () -> Float,
    surfaceWidth: Dp,
    onCoverLoadFailed: (Long, String) -> Unit,
    onCoverLoaded: (Long, Bitmap) -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val slide = Tokens.edgeDp.dp
    val logoPath = game.logoPath
    val dataLine = listOfNotNull(
        game.platformDisplayName.takeIf { it.isNotBlank() },
        columnItemFact(column, item, friends)
    ).distinct().joinToString(BAND_FACT_SEPARATOR)
    Column(
        modifier = modifier.graphicsLayer { alpha = shown() },
        verticalArrangement = Arrangement.spacedBy(Tokens.bandLineGapDp.dp)
    ) {
        Box(Modifier.graphicsLayer { translationX = -(1f - shown()) * slide.toPx() }) {
            if (logoPath != null) {
                AsyncImage(
                    model = rememberFileImageModel(logoPath),
                    contentDescription = game.title,
                    contentScale = ContentScale.Fit,
                    alignment = Alignment.BottomStart,
                    modifier = Modifier.width(surfaceWidth * Tokens.takeoverLogoWidthRatio)
                )
            } else {
                ColumnCover(
                    item = item,
                    onCoverLoadFailed = onCoverLoadFailed,
                    onCoverLoaded = onCoverLoaded,
                    modifier = Modifier.width(surfaceWidth * Tokens.takeoverCoverWidthRatio)
                )
            }
        }
        Text(
            text = columnName(column),
            style = type.fact,
            fontWeight = FontWeight.Bold,
            color = theme.accentInk,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (logoPath == null) {
            GameTitle(
                title = game.title,
                titleStyle = type.hero,
                titleColor = theme.textPrimary,
                seriesScale = Tokens.titleSeriesScale,
                adaptiveSize = true
            )
        }
        if (dataLine.isNotEmpty()) {
            Text(
                text = dataLine,
                style = type.fact,
                color = theme.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
