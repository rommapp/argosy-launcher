package com.nendo.argosy.ui.common

import com.nendo.argosy.data.preferences.NoticeCorner

/**
 * The overlays that compete for a screen corner, highest priority first: an earlier kind always
 * keeps the corner it asks for over a later one. The player list stays up for a whole session, so
 * what comes and goes makes room for it.
 */
enum class OverlayKind { SCREEN_SET_PROMPT, PLAYER_LIST, NOTICES, LAUNCH_STATUS, SAVE_WRITTEN }

data class OverlayRequest(val kind: OverlayKind, val preferred: NoticeCorner)

/**
 * Space held at each corner's edge, in dp: launcher chrome holds [topStartDp] and [topEndDp] from
 * the top edge and [bottomDp] from the bottom edge for both bottom corners; the game overlay holds
 * [gameOverlayDp] per corner. A corner's clearance is the larger of the two.
 */
data class ChromeReserve(
    val topStartDp: Float = 0f,
    val topEndDp: Float = 0f,
    val bottomDp: Float = 0f,
    val gameOverlayDp: Map<NoticeCorner, Float> = emptyMap()
) {
    fun clearanceDp(corner: NoticeCorner): Float {
        val chrome = when (corner) {
            NoticeCorner.TOP_START -> topStartDp
            NoticeCorner.TOP_END -> topEndDp
            NoticeCorner.BOTTOM_START, NoticeCorner.BOTTOM_END -> bottomDp
        }
        return maxOf(chrome, gameOverlayDp[corner] ?: 0f)
    }
}

/**
 * Where an overlay draws: its [corner], held [clearanceDp] away from that corner's top or bottom
 * edge.
 */
data class OverlayPlacement(val corner: NoticeCorner, val clearanceDp: Float = 0f)

/**
 * Gives each requested overlay its own corner. Overlays are placed in [OverlayKind] order: the
 * highest kind requested always gets the corner it asks for. A later overlay whose corner is held
 * moves to the other side of the same edge, then to the same side of the opposite edge, then to
 * the remaining corner, and is left out once all four are held. A kind requested twice keeps its
 * first request.
 */
fun allocateOverlayCorners(requests: List<OverlayRequest>): Map<OverlayKind, NoticeCorner> {
    val held = mutableSetOf<NoticeCorner>()
    return requests
        .distinctBy { it.kind }
        .sortedBy { it.kind.ordinal }
        .mapNotNull { request ->
            request.preferred.fallbackOrder().firstOrNull { it !in held }?.let { corner ->
                held += corner
                request.kind to corner
            }
        }
        .toMap()
}

/**
 * [allocateOverlayCorners] with each corner's clearance from [reserve], the one source of every
 * overlay's corner and edge offset.
 */
fun placeOverlays(
    requests: List<OverlayRequest>,
    reserve: ChromeReserve = ChromeReserve()
): Map<OverlayKind, OverlayPlacement> =
    allocateOverlayCorners(requests).mapValues { (_, corner) ->
        OverlayPlacement(corner = corner, clearanceDp = reserve.clearanceDp(corner))
    }

internal fun NoticeCorner.fallbackOrder(): List<NoticeCorner> =
    listOf(this, acrossEdge(), oppositeEdge(), acrossEdge().oppositeEdge())

internal fun NoticeCorner.acrossEdge(): NoticeCorner = cornerOf(isTop = isTop, isStart = !isStart)

internal fun NoticeCorner.oppositeEdge(): NoticeCorner = cornerOf(isTop = !isTop, isStart = isStart)

private fun cornerOf(isTop: Boolean, isStart: Boolean): NoticeCorner =
    NoticeCorner.entries.first { it.isTop == isTop && it.isStart == isStart }
