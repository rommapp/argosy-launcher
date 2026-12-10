package com.nendo.argosy.ui.components

import com.nendo.argosy.ui.screens.home.HomeGameUi
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import kotlin.math.abs
import kotlin.math.sign

/**
 * Where a stack tile's games come from, which also decides its badge and where its trailing card
 * leads.
 */
enum class LibraryStackKind { LIBRARY_LINK, COLLECTION }

/**
 * What a stack tile draws: its games in order, read out of [games] as they resolve, and the card
 * resting in the middle. One card past the last game is the way into the full list.
 */
data class LibraryStackContent(
    val kind: LibraryStackKind,
    val gameIds: List<Long>,
    val games: Map<Long, HomeGameUi>,
    val position: Int
) {
    val cardCount: Int get() = libraryStackCardCount(gameIds.size)
}

/**
 * How a row piles its covers, in the unit of the tile it is laid out against. [sliver] is how much
 * of each piled cover shows and [textReserve] the width a wide row keeps for the text in its gaps.
 */
data class LibraryStackSpec(
    val sliver: Float,
    val textReserve: Float,
    val pileSlivers: Int = ComponentDefaults.LibraryStack.pileSlivers,
    val fanSlivers: Int = ComponentDefaults.LibraryStack.fanSlivers,
    val fanMaxCoverRatio: Float = ComponentDefaults.LibraryStack.fanMaxCoverRatio
)

data class LibraryStackCardSize(val width: Float, val height: Float)

/**
 * A row's resting geometry: a pile against each edge of the tile, each showing [slivers] covers
 * behind its nearest one, and the current cover centred between them.
 */
data class LibraryStackGeometry(
    val tileWidth: Float,
    val cardWidth: Float,
    val slivers: Int,
    val sliver: Float
) {
    val pileDepth: Float get() = slivers * sliver

    val frontLeft: Float get() = (tileWidth - cardWidth) / 2f

    val earlierLeft: Float get() = pileDepth

    val laterLeft: Float get() = tileWidth - cardWidth - pileDepth

    /**
     * The clear width between a pile and the current cover, the same on both sides.
     */
    val gapWidth: Float get() = (frontLeft - earlierLeft - cardWidth).coerceAtLeast(0f)
}

/**
 * One cover's resting place. [centerX] is in the unit of the tile width it was laid out against;
 * [depth] counts covers away from the current one, which draws above everything at zero. A cover
 * with no [alpha] is the one leaving the far edge of a full pile.
 */
data class LibraryStackPlacement(
    val index: Int,
    val centerX: Float,
    val alpha: Float,
    val depth: Int
)

/**
 * What a row writes in the gaps beside its current cover.
 */
enum class LibraryStackText { NONE, NAMES, FACTS }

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
 * The game resting in the middle of a stack of [gameIds] at [position], or null when the trailing
 * card is there.
 */
fun libraryStackFrontGameId(gameIds: List<Long>, position: Int): Long? =
    gameIds.getOrNull(clampLibraryStackIndex(position, libraryStackCardCount(gameIds.size)))

/**
 * A cover at the tile's full height in the box art [aspect], narrowed to the tile's width when the
 * tile is too narrow for it.
 */
fun libraryStackCardSize(tileWidth: Float, tileHeight: Float, aspect: Float): LibraryStackCardSize {
    val maxWidth = tileWidth.coerceAtLeast(0f)
    val height = tileHeight.coerceAtLeast(0f)
    val width = height * aspect
    if (width <= maxWidth || aspect <= 0f) return LibraryStackCardSize(width.coerceAtMost(maxWidth), height)
    return LibraryStackCardSize(maxWidth, maxWidth / aspect)
}

/**
 * The piles of a row [tileWidth] wide holding covers [cardWidth] wide. A row with width to spare
 * past three covers and its text fans each pile out to [LibraryStackSpec.fanSlivers] covers, never
 * deeper than [LibraryStackSpec.fanMaxCoverRatio] covers. A pile never reaches past the near edge
 * of the current cover.
 */
fun libraryStackGeometry(tileWidth: Float, cardWidth: Float, spec: LibraryStackSpec): LibraryStackGeometry {
    val tight = spec.pileSlivers * spec.sliver
    val fanned = minOf(
        cardWidth * spec.fanMaxCoverRatio,
        (tileWidth - 3f * cardWidth - spec.textReserve) / 2f
    )
    val room = ((tileWidth - cardWidth) / 2f).coerceAtLeast(0f)
    return if (fanned > tight && spec.fanSlivers > 0) {
        LibraryStackGeometry(tileWidth, cardWidth, spec.fanSlivers, minOf(fanned, room) / spec.fanSlivers)
    } else {
        val slivers = spec.pileSlivers.coerceAtLeast(1)
        LibraryStackGeometry(tileWidth, cardWidth, slivers, minOf(tight, room) / slivers)
    }
}

/**
 * The covers to draw around [focus]: the current one centred, earlier ones piled against the left
 * edge and later ones against the right, nearest on top. Each pile shows its nearest cover and
 * [LibraryStackGeometry.slivers] behind it; one more waits transparent a little past the far edge.
 */
fun libraryStackPlacements(
    focus: Int,
    cardCount: Int,
    geometry: LibraryStackGeometry,
    exitSlideRatio: Float = ComponentDefaults.LibraryStack.exitSlideRatio
): List<LibraryStackPlacement> {
    if (cardCount <= 0) return emptyList()
    val front = clampLibraryStackIndex(focus, cardCount)
    val reach = geometry.slivers + 2
    val first = (front - reach).coerceAtLeast(0)
    val last = (front + reach).coerceAtMost(cardCount - 1)
    return (first..last).map { index ->
        val away = index - front
        val depth = abs(away)
        val behind = depth - 1
        val leaving = behind > geometry.slivers
        val offset = if (leaving) {
            (geometry.slivers + exitSlideRatio) * geometry.sliver
        } else {
            behind * geometry.sliver
        }
        val left = when {
            away == 0 -> geometry.frontLeft
            away < 0 -> geometry.earlierLeft - offset
            else -> geometry.laterLeft + offset
        }
        LibraryStackPlacement(
            index = index,
            centerX = left + geometry.cardWidth / 2f,
            alpha = if (leaving) 0f else 1f,
            depth = depth
        )
    }
}

/**
 * What fits in a gap [gapWidth] wide: nothing below [namesMin], the row's name and place from
 * there, and the current game's facts from [factsMin]. [namesLine] and [factsLine] are the
 * measured widths, padding included, of the widest line each form writes without wrapping; a
 * gap narrower than its form's line takes the next form down.
 */
fun libraryStackText(
    gapWidth: Float,
    namesMin: Float,
    factsMin: Float,
    namesLine: Float = 0f,
    factsLine: Float = 0f
): LibraryStackText = when {
    gapWidth >= maxOf(factsMin, factsLine) -> LibraryStackText.FACTS
    gapWidth >= maxOf(namesMin, namesLine) -> LibraryStackText.NAMES
    else -> LibraryStackText.NONE
}

/**
 * The games worth resolving covers for while the stack rests on [position]: every cover a fanned
 * pile can draw, plus [margin] either side. The default margin also covers every cover drawn on
 * the way through a jump that lands on [position].
 */
fun libraryStackWindow(
    gameIds: List<Long>,
    position: Int,
    pileReach: Int = ComponentDefaults.LibraryStack.fanSlivers + 2,
    margin: Int = ComponentDefaults.LibraryStack.preloadMargin + ComponentDefaults.LibraryStack.jumpSpan
): List<Long> {
    if (gameIds.isEmpty()) return emptyList()
    val from = (position - pileReach - margin).coerceIn(0, gameIds.size)
    val to = (position + pileReach + margin + 1).coerceIn(from, gameIds.size)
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
    position: Int
): LibraryStackContent? {
    if (gameIds.isEmpty()) return null
    return LibraryStackContent(
        kind = kind,
        gameIds = gameIds,
        games = libraryStackWindow(gameIds, position).mapNotNull { id -> games[id]?.let { id to it } }.toMap(),
        position = position
    )
}
