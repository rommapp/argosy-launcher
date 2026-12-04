package com.nendo.argosy.ui.components

import com.nendo.argosy.ui.screens.home.HomeGameUi
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import kotlin.math.floor
import kotlin.math.sign

/**
 * Where a stack tile's games come from, which also decides its badge and where its trailing card
 * leads.
 */
enum class LibraryStackKind { LIBRARY_LINK, COLLECTION }

/**
 * What a stack tile draws: its games in order, read out of [games] as they resolve, and the card
 * resting in front. One card past the last game is the way into the full list. [paletteGame] is the
 * game whose colours the tile's focus ring takes.
 */
data class LibraryStackContent(
    val kind: LibraryStackKind,
    val gameIds: List<Long>,
    val games: Map<Long, HomeGameUi>,
    val position: Int,
    val paletteGame: HomeGameUi? = null
) {
    val cardCount: Int get() = libraryStackCardCount(gameIds.size)
}

/**
 * How a stack spreads its cards. Gap and sliver widths are fractions of a card's width; scale and
 * alpha steps are taken once per card away from the front, never below their floors.
 */
data class LibraryStackSpec(
    val gapRatio: Float = ComponentDefaults.LibraryStack.gapRatio,
    val sliverMinRatio: Float = ComponentDefaults.LibraryStack.sliverMinRatio,
    val sliverMaxRatio: Float = ComponentDefaults.LibraryStack.sliverMaxRatio,
    val sideScaleStep: Float = ComponentDefaults.LibraryStack.sideScaleStep,
    val sideMinScale: Float = ComponentDefaults.LibraryStack.sideMinScale,
    val sideAlphaStep: Float = ComponentDefaults.LibraryStack.sideAlphaStep,
    val sideMinAlpha: Float = ComponentDefaults.LibraryStack.sideMinAlpha,
    val maxSide: Int = ComponentDefaults.LibraryStack.maxSide
)

data class LibraryStackCardSize(val width: Float, val height: Float)

/**
 * One card's resting place. [centerX] is in the unit of the tile width it was laid out against;
 * [depth] counts cards away from the front card, which draws above everything at zero.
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

/**
 * The card a jump from [from] toward [delta]'s sign lands on: [span] cards along, clamped to the
 * first card and the trailing card of a stack of [cardCount]. A zero [delta] stays put.
 */
fun libraryStackJumpTarget(
    from: Int,
    delta: Int,
    cardCount: Int,
    span: Int = ComponentDefaults.LibraryStack.jumpSpan
): Int = clampLibraryStackIndex(from + delta.sign * span, cardCount)

/**
 * The next card a stack drawn on [from] shows on its way to [to]: one card closer, or [to] itself.
 */
fun libraryStackStepToward(from: Int, to: Int): Int = from + (to - from).sign

/**
 * The game resting in front of a stack of [gameIds] at [position], or null when the trailing card
 * is in front.
 */
fun libraryStackFrontGameId(gameIds: List<Long>, position: Int): Long? =
    gameIds.getOrNull(clampLibraryStackIndex(position, libraryStackCardCount(gameIds.size)))

/**
 * A card at the tile's full height less [inset] on each edge, in the box art [aspect], narrowed to
 * the tile's width when the tile is too narrow for it.
 */
fun libraryStackCardSize(tileWidth: Float, tileHeight: Float, aspect: Float, inset: Float): LibraryStackCardSize {
    val maxWidth = (tileWidth - 2f * inset).coerceAtLeast(0f)
    val height = (tileHeight - 2f * inset).coerceAtLeast(0f)
    val width = height * aspect
    if (width <= maxWidth || aspect <= 0f) return LibraryStackCardSize(width.coerceAtMost(maxWidth), height)
    return LibraryStackCardSize(maxWidth, maxWidth / aspect)
}

/**
 * The cards to draw around [focus]: earlier ones stacked in slivers to its left, later ones to its
 * right, and one transparent card past each visible end. The front card is centred while both sides
 * can fill their half, and flush against the tile's edge on the first and last card. A stack short
 * enough to show every card without reaching both edges is centred in the tile as one group.
 */
fun libraryStackPlacements(
    focus: Int,
    cardCount: Int,
    tileWidth: Float,
    cardWidth: Float,
    inset: Float,
    spec: LibraryStackSpec = LibraryStackSpec()
): List<LibraryStackPlacement> {
    if (cardCount <= 0) return emptyList()
    val front = clampLibraryStackIndex(focus, cardCount)
    val gap = cardWidth * spec.gapRatio
    val left = libraryStackFrontLeft(front, cardCount, tileWidth, cardWidth, inset, gap, spec)
    val frontCenter = left + cardWidth / 2f
    val earlier = sidePlacements(
        count = front,
        nearCenter = left - gap - cardWidth / 2f,
        farCenter = inset + cardWidth / 2f,
        direction = -1,
        cardWidth = cardWidth,
        spec = spec
    )
    val later = sidePlacements(
        count = cardCount - 1 - front,
        nearCenter = left + cardWidth + gap + cardWidth / 2f,
        farCenter = tileWidth - inset - cardWidth / 2f,
        direction = 1,
        cardWidth = cardWidth,
        spec = spec
    )
    val frontCard = LibraryStackPlacement(front, frontCenter, scale = 1f, alpha = 1f, depth = 0)
    val placements = earlier.map { it.copy(index = front - it.depth) }.reversed() +
        frontCard +
        later.map { it.copy(index = front + it.depth) }
    return centredWhenShort(placements, tileWidth, cardWidth, inset)
}

private fun centredWhenShort(
    placements: List<LibraryStackPlacement>,
    tileWidth: Float,
    cardWidth: Float,
    inset: Float
): List<LibraryStackPlacement> {
    if (placements.any { it.alpha <= 0f }) return placements
    val contentLeft = placements.minOf { it.centerX } - cardWidth / 2f
    val contentRight = placements.maxOf { it.centerX } + cardWidth / 2f
    val room = (tileWidth - 2f * inset) - (contentRight - contentLeft)
    if (room <= 0f) return placements
    val shift = inset + room / 2f - contentLeft
    return placements.map { it.copy(centerX = it.centerX + shift) }
}

private fun libraryStackFrontLeft(
    front: Int,
    cardCount: Int,
    tileWidth: Float,
    cardWidth: Float,
    inset: Float,
    gap: Float,
    spec: LibraryStackSpec
): Float {
    val half = (tileWidth - cardWidth) / 2f - inset
    val earlierSpan = sideSpan(front, cardWidth, gap, spec)
    val laterSpan = sideSpan(cardCount - 1 - front, cardWidth, gap, spec)
    val centred = (tileWidth - cardWidth) / 2f
    val leftmost = inset
    val rightmost = (tileWidth - inset - cardWidth).coerceAtLeast(leftmost)
    return when {
        earlierSpan < half -> (inset + earlierSpan).coerceIn(leftmost, rightmost)
        laterSpan < half -> (tileWidth - inset - cardWidth - laterSpan).coerceIn(leftmost, rightmost)
        else -> centred.coerceIn(leftmost, rightmost)
    }
}

private fun sideSpan(count: Int, cardWidth: Float, gap: Float, spec: LibraryStackSpec): Float =
    if (count <= 0) 0f else gap + cardWidth + (count - 1) * cardWidth * spec.sliverMaxRatio

private fun sidePlacements(
    count: Int,
    nearCenter: Float,
    farCenter: Float,
    direction: Int,
    cardWidth: Float,
    spec: LibraryStackSpec
): List<LibraryStackPlacement> {
    if (count <= 0) return emptyList()
    val outward = { from: Float, to: Float -> (to - from) * direction }
    val near = if (outward(nearCenter, farCenter) < 0f) farCenter else nearCenter
    val room = outward(near, farCenter).coerceAtLeast(0f)
    val minSliver = cardWidth * spec.sliverMinRatio
    val maxSliver = cardWidth * spec.sliverMaxRatio
    val fits = if (minSliver <= 0f) 1 else floor(room / minSliver).toInt() + 1
    val shown = minOf(count, fits, spec.maxSide.coerceAtLeast(1))
    val spread = if (shown > 1) (room / (shown - 1)).coerceAtLeast(minSliver) else 0f
    val sliver = if (count > shown) spread else spread.coerceAtMost(maxSliver)
    val hiddenOne = if (count > shown) 1 else 0
    return (1..shown + hiddenOne).map { away ->
        val hidden = away > shown
        LibraryStackPlacement(
            index = 0,
            centerX = near + direction * (away - 1) * sliver,
            scale = (1f - away * spec.sideScaleStep).coerceAtLeast(spec.sideMinScale),
            alpha = if (hidden) 0f else (1f - away * spec.sideAlphaStep).coerceAtLeast(spec.sideMinAlpha),
            depth = away
        )
    }
}

/**
 * The games worth resolving covers for while the stack rests on [position]: every card a side can
 * draw, plus [margin] cards either side. The default margin also covers every card drawn on the way
 * through a jump that lands on [position].
 */
fun libraryStackWindow(
    gameIds: List<Long>,
    position: Int,
    spec: LibraryStackSpec = LibraryStackSpec(),
    margin: Int = ComponentDefaults.LibraryStack.preloadMargin + ComponentDefaults.LibraryStack.jumpSpan
): List<Long> {
    if (gameIds.isEmpty()) return emptyList()
    val from = (position - spec.maxSide - margin).coerceIn(0, gameIds.size)
    val to = (position + spec.maxSide + margin + 1).coerceIn(from, gameIds.size)
    return gameIds.subList(from, to)
}

/**
 * A stack of [gameIds] resting on [position], drawing the covers [games] already holds, or null for
 * a stack with no games.
 */
fun libraryStackContent(
    kind: LibraryStackKind,
    gameIds: List<Long>,
    games: Map<Long, HomeGameUi>,
    position: Int,
    paletteGame: HomeGameUi?
): LibraryStackContent? {
    if (gameIds.isEmpty()) return null
    return LibraryStackContent(
        kind = kind,
        gameIds = gameIds,
        games = libraryStackWindow(gameIds, position).mapNotNull { id -> games[id]?.let { id to it } }.toMap(),
        position = position,
        paletteGame = paletteGame
    )
}
