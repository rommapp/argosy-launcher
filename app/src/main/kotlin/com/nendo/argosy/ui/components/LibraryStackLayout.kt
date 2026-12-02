package com.nendo.argosy.ui.components

import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import kotlin.math.floor

/**
 * What a library link tile draws as a card stack: the games its filters match, in the link's sort
 * order, read out of [games] as they resolve, and the card on top. One card past the last game is the
 * way into the library itself.
 */
data class LibraryStackContent(
    val gameIds: List<Long>,
    val games: Map<Long, com.nendo.argosy.ui.screens.home.HomeGameUi>,
    val position: Int
) {
    val cardCount: Int get() = libraryStackCardCount(gameIds.size)
}

/**
 * How a stack spreads its cards. Steps are fractions of a card's width; scale and alpha steps are
 * taken once per card away from the top.
 */
data class LibraryStackSpec(
    val earlierStepRatio: Float = ComponentDefaults.LibraryStack.earlierStepRatio,
    val laterStepRatio: Float = ComponentDefaults.LibraryStack.laterStepRatio,
    val earlierScaleStep: Float = ComponentDefaults.LibraryStack.earlierScaleStep,
    val laterScaleStep: Float = ComponentDefaults.LibraryStack.laterScaleStep,
    val earlierAlphaStep: Float = ComponentDefaults.LibraryStack.earlierAlphaStep,
    val laterAlphaStep: Float = ComponentDefaults.LibraryStack.laterAlphaStep,
    val maxEarlier: Int = ComponentDefaults.LibraryStack.maxEarlier,
    val maxLater: Int = ComponentDefaults.LibraryStack.maxLater
)

/**
 * How many cards fit either side of the top one: earlier cards to the left, later ones fanned
 * behind it to the right.
 */
data class LibraryStackReach(val earlier: Int, val later: Int)

/**
 * One card's resting place. [centerX] is in the same unit as the tile width it was laid out
 * against; [depth] counts cards away from the top, which is drawn above everything at zero.
 */
data class LibraryStackPlacement(
    val index: Int,
    val centerX: Float,
    val scale: Float,
    val alpha: Float,
    val depth: Int
)

fun libraryStackCardCount(gameCount: Int): Int = if (gameCount > 0) gameCount + 1 else 0

fun clampLibraryStackIndex(index: Int, cardCount: Int): Int =
    if (cardCount <= 0) 0 else index.coerceIn(0, cardCount - 1)

fun libraryStackReach(tileWidth: Float, cardWidth: Float, spec: LibraryStackSpec): LibraryStackReach {
    val room = ((tileWidth - cardWidth) / 2f).coerceAtLeast(0f)
    return LibraryStackReach(
        earlier = cardsInRoom(room, cardWidth * spec.earlierStepRatio, spec.maxEarlier),
        later = cardsInRoom(room, cardWidth * spec.laterStepRatio, spec.maxLater)
    )
}

private fun cardsInRoom(room: Float, step: Float, max: Int): Int =
    if (step <= 0f) 0 else floor(room / step).toInt().coerceIn(0, max)

/**
 * Where the top card's centre sits. It stays at the middle of the tile while there are cards to
 * show on both sides, and slides toward an edge as that side runs out, never letting a shown card
 * leave the tile.
 */
fun libraryStackAnchor(
    focus: Int,
    cardCount: Int,
    tileWidth: Float,
    cardWidth: Float,
    spec: LibraryStackSpec
): Float {
    val reach = libraryStackReach(tileWidth, cardWidth, spec)
    val earlierStep = cardWidth * spec.earlierStepRatio
    val laterStep = cardWidth * spec.laterStepRatio
    val shownEarlier = minOf(focus, reach.earlier).coerceAtLeast(0)
    val shownLater = minOf(cardCount - 1 - focus, reach.later).coerceAtLeast(0)
    val centre = tileWidth / 2f
    val desired = centre -
        (reach.earlier - shownEarlier) * earlierStep +
        (reach.later - shownLater) * laterStep
    val low = cardWidth / 2f + shownEarlier * earlierStep
    val high = tileWidth - cardWidth / 2f - shownLater * laterStep
    return if (low > high) centre else desired.coerceIn(low, high)
}

/**
 * The cards to draw around [focus], plus one fully transparent card past each visible end for a
 * card stepping into view to come from.
 */
fun libraryStackPlacements(
    focus: Int,
    cardCount: Int,
    tileWidth: Float,
    cardWidth: Float,
    spec: LibraryStackSpec = LibraryStackSpec()
): List<LibraryStackPlacement> {
    if (cardCount <= 0) return emptyList()
    val top = clampLibraryStackIndex(focus, cardCount)
    val reach = libraryStackReach(tileWidth, cardWidth, spec)
    val anchor = libraryStackAnchor(top, cardCount, tileWidth, cardWidth, spec)
    val first = (top - reach.earlier - 1).coerceAtLeast(0)
    val last = (top + reach.later + 1).coerceAtMost(cardCount - 1)
    return (first..last).map { index ->
        val away = index - top
        when {
            away == 0 -> LibraryStackPlacement(index, anchor, scale = 1f, alpha = 1f, depth = 0)
            away < 0 -> LibraryStackPlacement(
                index = index,
                centerX = anchor + away * cardWidth * spec.earlierStepRatio,
                scale = (1f + away * spec.earlierScaleStep).coerceAtLeast(0f),
                alpha = if (-away > reach.earlier) 0f else (1f + away * spec.earlierAlphaStep).coerceIn(0f, 1f),
                depth = -away
            )
            else -> LibraryStackPlacement(
                index = index,
                centerX = anchor + away * cardWidth * spec.laterStepRatio,
                scale = (1f - away * spec.laterScaleStep).coerceAtLeast(0f),
                alpha = if (away > reach.later) 0f else (1f - away * spec.laterAlphaStep).coerceIn(0f, 1f),
                depth = away
            )
        }
    }
}

/**
 * The games worth resolving covers for while the stack rests on [position]: every card that can be
 * drawn from there, plus [margin] cards either side.
 */
fun libraryStackWindow(
    gameIds: List<Long>,
    position: Int,
    spec: LibraryStackSpec = LibraryStackSpec(),
    margin: Int = ComponentDefaults.LibraryStack.preloadMargin
): List<Long> {
    if (gameIds.isEmpty()) return emptyList()
    val from = (position - spec.maxEarlier - margin).coerceIn(0, gameIds.size)
    val to = (position + spec.maxLater + margin + 1).coerceIn(from, gameIds.size)
    return gameIds.subList(from, to)
}
