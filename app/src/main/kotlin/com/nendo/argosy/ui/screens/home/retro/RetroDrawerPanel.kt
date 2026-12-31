package com.nendo.argosy.ui.screens.home.retro

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.ui.components.formatPlayTime
import com.nendo.argosy.ui.retro.PixelCoverSize
import com.nendo.argosy.ui.retro.RetroSkin
import com.nendo.argosy.ui.screens.home.GameDownloadIndicator
import com.nendo.argosy.ui.screens.home.HomeGameUi
import com.nendo.argosy.ui.theme.motionSpec
import com.nendo.argosy.util.formatBytes
import kotlin.math.roundToInt

private const val OPEN_MS = 220
private const val SCENE_STEPS = 4
private const val PERCENT = 100

/**
 * How far the drawer has opened, and how far its preview has pushed the cards aside. [shown] keeps
 * the last drawer until it is out of sight.
 */
class RetroDrawerMotion(val lift: State<Float>, val aside: State<Float>, val shown: RetroDrawer?)

@Composable
fun rememberRetroDrawerMotion(drawer: RetroDrawer?): RetroDrawerMotion {
    val spec = motionSpec(tween<Float>(OPEN_MS))
    val lift = animateFloatAsState(if (drawer != null) 1f else 0f, spec, label = "retro-drawer")
    val aside = animateFloatAsState(if (drawer?.page == RetroDrawerPage.PREVIEW) 1f else 0f, spec, label = "retro-aside")
    var last by remember { mutableStateOf(drawer) }
    if (drawer != null) last = drawer
    val isGone by remember { derivedStateOf { lift.value == 0f } }
    return RetroDrawerMotion(lift, aside, drawer ?: last.takeUnless { isGone })
}

/**
 * [y] grid pixels down, read as the layout is placed.
 */
fun Modifier.pixelDown(y: () -> Int): Modifier = offset { IntOffset(0, y() * density.roundToInt()) }

/**
 * The screenshot under the cursor behind the cards, twice as coarse as they are.
 */
@Composable
fun RetroScene(drawer: RetroDrawer?, covers: RetroCovers, alpha: () -> Float, modifier: Modifier = Modifier) {
    val shot = drawer?.takeIf { it.page == RetroDrawerPage.PREVIEW }?.let { it.shots.getOrNull(it.shotIndex) } ?: return
    LaunchedEffect(covers, shot) { covers.preparePicture(shot, PixelCoverSize.SCENE) }
    Canvas(
        modifier
            .fillMaxWidth()
            .height((PixelCoverSize.SCENE.height * 2).dp)
            .graphicsLayer { this.alpha = (alpha() * SCENE_STEPS).roundToInt() / SCENE_STEPS.toFloat() }
    ) {
        val scene = covers.picture(shot, PixelCoverSize.SCENE) ?: return@Canvas
        val step = density.roundToInt()
        val scale = maxOf(2, (size.width / step / scene.width).roundToInt())
        val width = scene.width * scale * step
        drawImage(
            image = scene.color,
            dstOffset = IntOffset(((size.width - width) / 2 / step).roundToInt() * step, 0),
            dstSize = IntSize(width, scene.height * scale * step),
            filterQuality = FilterQuality.None
        )
    }
}

/**
 * The drawer of [game], from [RetroDrawerMotion.shown].
 */
@Composable
fun RetroDrawerPanel(
    drawer: RetroDrawer,
    game: HomeGameUi,
    indicator: GameDownloadIndicator,
    covers: RetroCovers,
    skin: RetroSkin,
    onTap: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val slots = if (drawer.asksToReplace) emptyList() else retroSlots(drawer)
    val index = if (drawer.page == RetroDrawerPage.PREVIEW) drawer.shotIndex else drawer.saveIndex
    val text = if (drawer.page == RetroDrawerPage.PREVIEW) previewText(drawer, game, indicator) else savesText(drawer)
    RetroDrawerView(slots, index.coerceIn(0, (slots.size - 1).coerceAtLeast(0)), text, covers, skin, onTap, modifier)
}

@Composable
private fun savesText(drawer: RetroDrawer): RetroDrawerText {
    val saves = drawer.saves
    val count = saves.saves.size
    val message = when {
        drawer.page == RetroDrawerPage.FAILED -> R.string.retro_drawer_failed
        drawer.asksToReplace -> R.string.retro_drawer_replace_question
        count == 0 -> R.string.retro_drawer_loading
        else -> null
    }
    return RetroDrawerText(
        title = stringResource(if (saves.channel?.isShared == true) R.string.retro_drawer_title_shared else R.string.retro_drawer_title),
        name = saves.channel?.label ?: stringResource(R.string.retro_drawer_title),
        note = if (count > 0) stringResource(R.string.retro_drawer_position, drawer.saveIndex + 1, count) else "",
        message = message?.let { stringResource(it) },
        turns = saves.channels.size > 1
    )
}

@Composable
private fun previewText(drawer: RetroDrawer, game: HomeGameUi, indicator: GameDownloadIndicator): RetroDrawerText {
    val none = stringResource(R.string.retro_drawer_fact_none)
    val isHere = game.isDownloaded || game.needsInstall
    val played = game.playTimeMinutes.takeIf { it > 0 }?.let { formatPlayTime(LocalContext.current, it) }
    val last = when {
        indicator.isShown -> stringResource(R.string.retro_drawer_fact_downloaded) to "${(indicator.progress * PERCENT).toInt()}%"
        isHere -> stringResource(R.string.retro_drawer_fact_played) to (played ?: none)
        else -> drawer.sizeBytes?.takeIf { it > 0 }?.let { stringResource(R.string.retro_drawer_fact_size) to formatBytes(it) }
    }
    return RetroDrawerText(
        title = stringResource(if (isHere) R.string.retro_drawer_no_saves else R.string.retro_drawer_not_downloaded),
        name = stringResource(R.string.retro_drawer_preview),
        note = if (drawer.shots.isEmpty()) "" else {
            stringResource(R.string.retro_drawer_position, drawer.shotIndex + 1, drawer.shots.size)
        },
        message = if (drawer.shots.isEmpty()) stringResource(R.string.retro_drawer_no_screenshots) else null,
        facts = listOfNotNull(
            game.releaseYear?.let { stringResource(R.string.retro_drawer_fact_year) to it.toString() },
            game.players?.let { stringResource(R.string.retro_drawer_fact_players) to it },
            stringResource(R.string.retro_drawer_fact_trophies) to
                (game.achievementCount.takeIf { it > 0 }?.toString() ?: none),
            last
        )
    )
}
