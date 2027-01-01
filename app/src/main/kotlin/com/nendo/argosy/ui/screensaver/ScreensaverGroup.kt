package com.nendo.argosy.ui.screensaver

import android.text.format.DateFormat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.nendo.argosy.ui.common.rememberFileImageModel
import com.nendo.argosy.ui.components.GameTitle
import com.nendo.argosy.ui.screens.home.BAND_FACT_SEPARATOR
import com.nendo.argosy.ui.screens.home.carousel.scrimRamp
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.LocalBoxArtStyle
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import kotlinx.coroutines.delay
import java.util.Date

private val Tokens = ComponentDefaults.Screensaver
private val BandTokens = ComponentDefaults.HomeColumns

internal data class PlacedSlide(val slide: ScreensaverSlide, val corner: ScreenCorner)

@OptIn(ExperimentalAnimationApi::class)
@Composable
internal fun ScreensaverGroup(placed: PlacedSlide, showsTitle: Boolean, showsClock: Boolean, modifier: Modifier = Modifier) {
    if (!showsTitle && !showsClock) return
    AnimatedContent(
        targetState = placed,
        contentKey = { it.slide.game.id },
        transitionSpec = {
            fadeIn(tween(Tokens.textInMs, delayMillis = Tokens.textOutMs, easing = LinearEasing)) togetherWith
                fadeOut(tween(Tokens.textOutMs, easing = LinearEasing))
        },
        label = "screensaver-group",
        modifier = modifier.fillMaxSize()
    ) { shown ->
        Box(Modifier.fillMaxSize().cornerShade(shown.corner), contentAlignment = shown.corner.alignment) {
            GroupRow(shown, showsTitle, showsClock)
        }
    }
}

@Composable
private fun rememberClockText(): String {
    val context = LocalContext.current
    val format = remember(context) { DateFormat.getTimeFormat(context) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(MS_PER_MINUTE - now % MS_PER_MINUTE)
            now = System.currentTimeMillis()
        }
    }
    return remember(format, now) { format.format(Date(now)) }
}

private const val MS_PER_MINUTE = 60_000L

private val ScreenCorner.alignment: Alignment get() = if (isTop) Alignment.TopCenter else Alignment.BottomCenter

@Composable
private fun Modifier.cornerShade(corner: ScreenCorner): Modifier {
    val base = LocalArgosyTheme.current.surfaceBase
    return drawBehind {
        drawRect(Brush.verticalGradient(*scrimRamp(BandTokens.scrimBottomStops, BandTokens.scrimBottomAlphas, base, fromEnd = !corner.isTop)))
    }
}

@OptIn(ExperimentalAnimationApi::class)
@Composable
private fun AnimatedVisibilityScope.GroupRow(placed: PlacedSlide, showsTitle: Boolean, showsClock: Boolean) {
    val slide = placed.slide
    val coverTravel = with(LocalDensity.current) { BandTokens.bandCoverTravelDp.dp.roundToPx() }
    val textTravel = with(LocalDensity.current) { BandTokens.textSwapTravelDp.dp.roundToPx() }
    val cover: @Composable () -> Unit = {
        if (showsTitle) SlideCover(slide.coverPath, BandTokens.bandCoverWidthDp.dp, Modifier.risesIn(this, -coverTravel, 0))
    }
    val text: @Composable (Modifier) -> Unit = {
        if (showsTitle) SlideText(slide, placed.corner, it.risesIn(this, textTravel, BandTokens.textLagMs)) else Box(it)
    }
    val clock: @Composable () -> Unit = {
        if (showsClock) {
            Text(
                text = rememberClockText(),
                style = LocalArgosyType.current.sectionTitle,
                color = LocalArgosyTheme.current.textPrimary,
                maxLines = 1
            )
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = BandTokens.edgeDp.dp, vertical = Tokens.edgeVerticalDp.dp),
        horizontalArrangement = Arrangement.spacedBy(BandTokens.bandGapDp.dp),
        verticalAlignment = if (placed.corner.isTop) Alignment.Top else Alignment.Bottom
    ) {
        if (placed.corner.isLeft) {
            cover()
            text(Modifier.weight(1f))
            clock()
        } else {
            clock()
            text(Modifier.weight(1f))
            cover()
        }
    }
}

@OptIn(ExperimentalAnimationApi::class)
private fun Modifier.risesIn(scope: AnimatedVisibilityScope, fromPx: Int, lagMs: Int): Modifier = with(scope) {
    this@risesIn.animateEnterExit(
        enter = slideInVertically(tween(Tokens.textInMs, Tokens.textOutMs + lagMs, Motion.argosyEase)) { fromPx },
        exit = ExitTransition.None
    )
}

@Composable
private fun SlideCover(path: String?, width: Dp, modifier: Modifier) {
    if (path == null) return
    AsyncImage(
        model = rememberFileImageModel(path),
        contentDescription = null,
        contentScale = ContentScale.FillWidth,
        modifier = modifier
            .width(width)
            .clip(RoundedCornerShape(LocalBoxArtStyle.current.cornerRadiusDp))
            .background(LocalArgosyTheme.current.surfaceRaised)
    )
}

@Composable
private fun SlideText(slide: ScreensaverSlide, corner: ScreenCorner, modifier: Modifier) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val facts = listOfNotNull(slide.platformName.takeIf { it.isNotEmpty() }, slide.year?.toString(), slide.genre)
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(BandTokens.bandLineGapDp.dp),
        horizontalAlignment = if (corner.isLeft) Alignment.Start else Alignment.End
    ) {
        Text(
            text = facts.joinToString(BAND_FACT_SEPARATOR),
            style = type.fact,
            color = theme.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        GameTitle(
            title = slide.game.title,
            titleStyle = type.screenTitle,
            titleColor = theme.textPrimary,
            seriesScale = BandTokens.titleSeriesScale,
            maxLines = 2,
            adaptiveSize = true,
            textAlign = if (corner.isLeft) TextAlign.Start else TextAlign.End,
            horizontalAlignment = if (corner.isLeft) Alignment.Start else Alignment.End
        )
    }
}
