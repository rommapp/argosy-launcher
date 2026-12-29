package com.nendo.argosy.data.model

import com.nendo.argosy.data.preferences.NoticeCorner

enum class OverlayDetail(val token: String) {
    COMPACT("compact"),
    EXPANDED("expanded");

    companion object {
        fun fromToken(value: String?): OverlayDetail = entries.firstOrNull { it.token == value } ?: COMPACT
    }
}

enum class OverlayStyle(val token: String) {
    PILL("pill"),
    CHIPS("chips");

    companion object {
        fun fromToken(value: String?): OverlayStyle = entries.firstOrNull { it.token == value } ?: PILL
    }
}

/**
 * [PLAYERS] is the list of a netplay or Link Play room. It has no readouts to choose, and its place
 * is the same for every game.
 */
enum class OverlayGroup(val hasReadouts: Boolean = true) {
    STATS,
    PERFORMANCE,
    PLAYERS(hasReadouts = false);

    companion object {
        val withReadouts: List<OverlayGroup> = entries.filter { it.hasReadouts }
    }
}

/**
 * Where one overlay group sits. [corner] is its anchor. A group that is not [floating] stands
 * against the left or right wall of that corner. [offsetX] and [offsetY] are fractions of the screen
 * width and height measured from the anchor corner toward the middle; a snapped group ignores
 * [offsetX].
 */
data class OverlayGroupPlacement(
    val corner: NoticeCorner,
    val floating: Boolean = true,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f
) {
    fun atCorner(corner: NoticeCorner): OverlayGroupPlacement = copy(corner = corner, offsetX = 0f, offsetY = 0f)
}

/**
 * Everything the in-game overlay shows and where. One universal layout applies to every game; a
 * game can hold its own copy that replaces the universal one for that game.
 */
data class GameOverlayLayout(
    val enabled: Boolean = false,
    val detail: OverlayDetail = OverlayDetail.COMPACT,
    val style: OverlayStyle = OverlayStyle.PILL,
    val draggable: Boolean = false,
    val showBattery: Boolean = true,
    val showClock: Boolean = true,
    val showSessionTime: Boolean = false,
    val showFps: Boolean = false,
    val showLastSave: Boolean = false,
    val showCpuGpu: Boolean = true,
    val showFramePacing: Boolean = true,
    val stats: OverlayGroupPlacement = OverlayGroupPlacement(NoticeCorner.TOP_START),
    val performance: OverlayGroupPlacement = OverlayGroupPlacement(NoticeCorner.TOP_END),
    val players: OverlayGroupPlacement = OverlayGroupPlacement(NoticeCorner.TOP_START)
) {
    fun placement(group: OverlayGroup): OverlayGroupPlacement = when (group) {
        OverlayGroup.STATS -> stats
        OverlayGroup.PERFORMANCE -> performance
        OverlayGroup.PLAYERS -> players
    }

    fun withPlacement(group: OverlayGroup, placement: OverlayGroupPlacement): GameOverlayLayout = when (group) {
        OverlayGroup.STATS -> copy(stats = placement)
        OverlayGroup.PERFORMANCE -> copy(performance = placement)
        OverlayGroup.PLAYERS -> copy(players = placement)
    }

    val showsPerformanceGroup: Boolean
        get() = detail == OverlayDetail.EXPANDED && (showCpuGpu || showFramePacing)
}

/**
 * The layout a game runs with: [layout], and whether it is that game's own ([perGame]).
 */
data class ResolvedOverlayLayout(
    val layout: GameOverlayLayout,
    val perGame: Boolean = false
)

/**
 * Reads a stored corner, accepting the current token, the older enum names and the older English
 * labels a settings backup may still carry.
 */
fun overlayCornerFromStored(value: String?): NoticeCorner = when (value) {
    null -> NoticeCorner.TOP_START
    "TOP_LEFT", "Top Left" -> NoticeCorner.TOP_START
    "TOP_RIGHT", "Top Right" -> NoticeCorner.TOP_END
    "BOTTOM_LEFT", "Bottom Left" -> NoticeCorner.BOTTOM_START
    "BOTTOM_RIGHT", "Bottom Right" -> NoticeCorner.BOTTOM_END
    else -> NoticeCorner.entries.firstOrNull { it.token == value } ?: NoticeCorner.TOP_START
}
