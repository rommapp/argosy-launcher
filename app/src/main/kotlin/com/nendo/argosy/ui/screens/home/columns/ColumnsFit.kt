package com.nendo.argosy.ui.screens.home.columns

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth

internal fun <T> dropUntilFits(parts: List<T>, dropOrder: List<T>, fits: (List<T>) -> Boolean): List<T> {
    var kept = parts
    dropOrder.forEach { next ->
        if (fits(kept)) return kept
        kept = kept - next
    }
    return kept
}

internal fun <T> firstFitting(candidates: List<T>, fallback: T, fits: (T) -> Boolean): T =
    candidates.firstOrNull(fits) ?: fallback

internal fun platformLabel(fullName: String, shortName: String, fits: (String) -> Boolean): String =
    if (shortName.isBlank()) fullName else firstFitting(listOf(fullName), shortName, fits)

enum class BandMetaPart { PLATFORM, YEAR, GENRE }

internal val BAND_META_DROP_ORDER = listOf(BandMetaPart.GENRE, BandMetaPart.YEAR)

internal data class BandMetaFit(val platformName: String, val parts: List<BandMetaPart>)

internal fun fitBandMeta(
    fullName: String,
    shortName: String,
    parts: List<BandMetaPart>,
    fits: (platformName: String, parts: List<BandMetaPart>) -> Boolean
): BandMetaFit {
    val name = platformLabel(fullName, shortName) { fits(it, parts) }
    return BandMetaFit(name, dropUntilFits(parts, BAND_META_DROP_ORDER) { fits(name, it) })
}

enum class BandBadgePart { FRIENDS, COMMUNITY_RATING, USER_RATING, DIFFICULTY, STATUS, STATUS_ICON }

internal val BAND_BADGE_DROP_ORDER = listOf(
    BandBadgePart.DIFFICULTY,
    BandBadgePart.COMMUNITY_RATING,
    BandBadgePart.USER_RATING
)

internal fun fitBandBadges(parts: List<BandBadgePart>, fits: (List<BandBadgePart>) -> Boolean): List<BandBadgePart> {
    val kept = dropUntilFits(parts, BAND_BADGE_DROP_ORDER, fits)
    if (fits(kept) || BandBadgePart.STATUS !in kept) return kept
    return kept.map { if (it == BandBadgePart.STATUS) BandBadgePart.STATUS_ICON else it }
}

internal const val DROP_FIRST = 0
internal const val DROP_SECOND = 1
internal const val DROP_THIRD = 2

internal sealed interface FitRank {
    val rank: Int
}

internal data class DropRank(override val rank: Int) : FitRank

internal data class SqueezeRank(override val rank: Int) : FitRank

internal fun Modifier.dropRank(rank: Int): Modifier = layoutId(DropRank(rank))

internal fun Modifier.squeezeRank(rank: Int): Modifier = layoutId(SqueezeRank(rank))

internal fun rowsAtStep(ranks: List<FitRank?>, step: Int): List<Int> = ranks.indices.filter { index ->
    when (val rank = ranks[index]) {
        null -> true
        is DropRank -> step <= rank.rank
        is SqueezeRank -> step > rank.rank
    }
}

internal fun fitRows(ranks: List<FitRank?>, fits: (List<Int>) -> Boolean): List<Int> {
    val lastStep = ranks.maxOfOrNull { (it?.rank ?: -1) + 1 } ?: 0
    for (step in 0 until lastStep) {
        val rows = rowsAtStep(ranks, step)
        if (fits(rows)) return rows
    }
    return rowsAtStep(ranks, lastStep)
}

@Composable
internal fun DropColumn(gap: Dp, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Layout(content = content, modifier = modifier.clipToBounds()) { measurables, constraints ->
        val gapPx = gap.roundToPx()
        val child = constraints.copy(minWidth = 0, minHeight = 0, maxHeight = Constraints.Infinity)
        val placeables = measurables.map { it.measure(child) }
        val drawn = placeables.indices.filter { placeables[it].height > 0 }
        val ranks = drawn.map { measurables[it].layoutId as? FitRank }
        val stackHeight = { rows: List<Int> ->
            rows.sumOf { placeables[it].height } + gapPx * (rows.size - 1).coerceAtLeast(0)
        }
        val picked = if (constraints.hasBoundedHeight) {
            fitRows(ranks) { rows -> stackHeight(rows.map(drawn::get)) <= constraints.maxHeight }
        } else {
            rowsAtStep(ranks, 0)
        }
        val kept = picked.map(drawn::get)
        val needed = stackHeight(kept)
        val height = constraints.constrainHeight(needed)
        val width = constraints.constrainWidth(kept.maxOfOrNull { placeables[it].width } ?: 0)
        layout(width, height) {
            var y = (height - needed).coerceAtMost(0)
            kept.forEach { index ->
                placeables[index].placeRelative(0, y)
                y += placeables[index].height + gapPx
            }
        }
    }
}

@Composable
internal fun BandBadgeRow(
    gap: Dp,
    parts: List<BandBadgePart>,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        val gapPx = gap.roundToPx()
        val byPart = measurables.mapNotNull { measurable ->
            (measurable.layoutId as? BandBadgePart)?.let { it to measurable.measure(Constraints(maxHeight = constraints.maxHeight)) }
        }.toMap()
        val rowWidth = { placed: List<BandBadgePart> ->
            placed.sumOf { byPart[it]?.width ?: 0 } + gapPx * (placed.size - 1).coerceAtLeast(0)
        }
        val kept = if (constraints.hasBoundedWidth) {
            fitBandBadges(parts) { rowWidth(it) <= constraints.maxWidth }
        } else {
            parts
        }
        val height = kept.maxOfOrNull { byPart[it]?.height ?: 0 } ?: 0
        layout(constraints.constrainWidth(rowWidth(kept)), constraints.constrainHeight(height)) {
            var x = 0
            kept.forEach { part ->
                byPart[part]?.let { placeable ->
                    placeable.placeRelative(x, (height - placeable.height) / 2)
                    x += placeable.width + gapPx
                }
            }
        }
    }
}
