package com.nendo.argosy.ui.components.playtime

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.nendo.argosy.ui.common.rememberFileImageModel
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.util.clickableNoFocus
import java.time.Instant
import kotlin.math.roundToInt

data class MosaicGame(
    val gameId: Long,
    val title: String,
    val activeMs: Long,
    val lastPlayed: Instant,
    val coverPath: String?
)

/**
 * One treemap tile. [gameId] is null for the Others tile, which folds [foldedCount] games that
 * were too small to stand on their own; [foldedCovers] holds their cover paths, most played
 * first, for the collage it draws.
 */
data class MosaicTile(
    val key: String,
    val gameId: Long?,
    val title: String,
    val activeMs: Long,
    val lastPlayed: Instant?,
    val coverPath: String?,
    val foldedCount: Int,
    val foldedCovers: List<String> = emptyList()
)

/**
 * Picks the games that get a tile of their own: at most [maxTiles], each holding at least
 * [minShare] of the total, largest first. Everything else folds into one Others tile at the
 * end, so tile area stays proportional to active time across the whole set.
 */
fun foldMosaic(games: List<MosaicGame>, maxTiles: Int, minShare: Float): List<MosaicTile> {
    val played = games.filter { it.activeMs > 0L }.sortedByDescending { it.activeMs }
    val total = played.sumOf { it.activeMs }
    if (total <= 0L) return emptyList()
    val kept = played.take(maxTiles.coerceAtLeast(1))
        .takeWhile { it.activeMs.toDouble() / total >= minShare }
        .ifEmpty { played.take(1) }
    val tiles = kept.map { game ->
        MosaicTile(
            key = "game_${game.gameId}",
            gameId = game.gameId,
            title = game.title,
            activeMs = game.activeMs,
            lastPlayed = game.lastPlayed,
            coverPath = game.coverPath,
            foldedCount = 0
        )
    }
    val othersMs = total - kept.sumOf { it.activeMs }
    if (othersMs <= 0L) return tiles
    val folded = played.drop(kept.size)
    return tiles + MosaicTile(
        key = "others",
        gameId = null,
        title = "",
        activeMs = othersMs,
        lastPlayed = null,
        coverPath = null,
        foldedCount = folded.size,
        foldedCovers = folded.mapNotNull { it.coverPath }
    )
}

/**
 * Whether a tile [heightPx] tall has room for its caption under [captionTopPx] of fade and
 * [paddingPx] of inset, with [linesPx] of text.
 */
fun mosaicCaptionFits(heightPx: Float, captionTopPx: Float, paddingPx: Float, linesPx: Float): Boolean =
    heightPx >= captionTopPx + paddingPx + linesPx

/**
 * Top games as a squarified cover treemap filling its bounds: tile area is proportional to
 * active time, each cover cropped to fill its tile, with the title and [valueLabel] of its time
 * on a fade at the foot. A game with no cover takes a tinted tile.
 */
@Composable
fun PlayCoverMosaic(
    tiles: List<MosaicTile>,
    othersLabel: String,
    othersCountLabel: String?,
    valueLabel: (Long) -> String,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val theme = LocalArgosyTheme.current
    val chart = ComponentDefaults.PlayTimeChart
    val shape = RoundedCornerShape(chart.mosaicTileRadius.dp)
    val fallbackTint = theme.accent.copy(alpha = chart.mosaicFallbackAlpha)

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }
        val gapPx = with(density) { chart.mosaicGap.dp.toPx() }
        val rects = remember(tiles, widthPx, heightPx, gapPx) {
            Squarify.layout(
                tiles.map { it.activeMs.toFloat() },
                TreemapRect(-gapPx / 2f, -gapPx / 2f, widthPx + gapPx, heightPx + gapPx)
            ).map { it.inset(gapPx / 2f) }
        }
        tiles.forEachIndexed { index, tile ->
            val rect = rects.getOrNull(index) ?: return@forEachIndexed
            if (rect.width <= 0f || rect.height <= 0f) return@forEachIndexed
            key(tile.key) {
                MosaicTileBox(
                    tile = tile,
                    rect = rect,
                    title = if (tile.gameId == null) othersLabel else tile.title,
                    fact = if (tile.gameId == null) othersCountLabel else valueLabel(tile.activeMs),
                    shape = shape,
                    fallbackTint = fallbackTint,
                    onTap = onOpen
                )
            }
        }
    }
}

@Composable
private fun MosaicTileBox(
    tile: MosaicTile,
    rect: TreemapRect,
    title: String,
    fact: String?,
    shape: RoundedCornerShape,
    fallbackTint: Color,
    onTap: () -> Unit
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val density = LocalDensity.current
    val chart = ComponentDefaults.PlayTimeChart
    val cover = rememberFileImageModel(tile.coverPath)
    val isOthers = tile.gameId == null
    val captionFits = with(density) {
        mosaicCaptionFits(
            heightPx = rect.height,
            captionTopPx = chart.mosaicCaptionTop.dp.toPx(),
            paddingPx = chart.mosaicCaptionPadding.dp.toPx(),
            linesPx = type.body.lineHeight.toPx() + type.fact.lineHeight.toPx()
        )
    }
    Box(
        modifier = Modifier
            .offset { IntOffset(rect.x.roundToInt(), rect.y.roundToInt()) }
            .size(with(density) { rect.width.toDp() }, with(density) { rect.height.toDp() })
            .clip(shape)
            .background(if (cover != null || isOthers) theme.surfaceSunken else fallbackTint)
            .clickableNoFocus(onClick = onTap)
    ) {
        when {
            isOthers -> OthersCollage(covers = tile.foldedCovers, widthPx = rect.width, heightPx = rect.height)
            cover != null -> AsyncImage(
                model = cover,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        if (captionFits) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Transparent,
                                theme.surfaceBase.copy(alpha = chart.mosaicCaptionFloorAlpha)
                            )
                        )
                    )
                    .padding(
                        start = chart.mosaicCaptionPadding.dp,
                        end = chart.mosaicCaptionPadding.dp,
                        top = chart.mosaicCaptionTop.dp,
                        bottom = chart.mosaicCaptionPadding.dp
                    )
            ) {
                Text(
                    text = title,
                    style = type.body.copy(fontWeight = FontWeight.SemiBold),
                    color = theme.textPrimary,
                    maxLines = if (isOthers) 1 else 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (fact != null) {
                    Text(
                        text = fact,
                        style = type.fact,
                        color = theme.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun OthersCollage(covers: List<String>, widthPx: Float, heightPx: Float) {
    val density = LocalDensity.current
    val chart = ComponentDefaults.PlayTimeChart
    val cellPx = with(density) { chart.mosaicCollageCell.dp.toPx() }
    val columns = (widthPx / cellPx).toInt().coerceAtLeast(1)
    val rows = (heightPx / cellPx).toInt().coerceAtLeast(1)
    val shown = remember(covers, columns, rows) { covers.take(columns * rows).chunked(columns) }
    Column(
        modifier = Modifier.fillMaxSize().alpha(chart.mosaicCollageAlpha),
        verticalArrangement = Arrangement.spacedBy(chart.surfaceGap.dp)
    ) {
        shown.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(chart.surfaceGap.dp)
            ) {
                row.forEach { path ->
                    key(path) {
                        AsyncImage(
                            model = rememberFileImageModel(path),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                    }
                }
                repeat(columns - row.size) { Spacer(modifier = Modifier.weight(1f)) }
            }
        }
    }
}

private fun TreemapRect.inset(amount: Float): TreemapRect {
    val w = (width - 2 * amount).coerceAtLeast(0f)
    val h = (height - 2 * amount).coerceAtLeast(0f)
    return TreemapRect(x + amount, y + amount, w, h)
}

