package com.nendo.argosy.ui.screens.media

import com.nendo.argosy.ui.detail.DetailZone
import com.nendo.argosy.ui.detail.StopMove
import com.nendo.argosy.ui.detail.gridStopMove
import com.nendo.argosy.ui.detail.listStopMove
import com.nendo.argosy.ui.detail.railRowAfter
import com.nendo.argosy.ui.detail.railRowStepped
import com.nendo.argosy.ui.detail.rowStopMove

enum class MediaDetailSection { OVERVIEW, EPISODES, CAST, SIMILAR }

/**
 * A focus stop of the media Overview section. The buttons share one row in declaration order and
 * [DESCRIPTION] sits under them.
 */
enum class MediaOverviewStop { OPTIONS, FAVORITE, DOWNLOAD, PLAY, DESCRIPTION }

/**
 * Where focus sits on a media detail page. [index] counts the stops of [section]: the entries of
 * [MediaDetailLayout.overviewStops] in Overview, the season strip and then the episode rows in
 * Episodes, and the tiles of Cast and More Like This.
 */
data class MediaDetailFocus(
    val section: MediaDetailSection = MediaDetailSection.OVERVIEW,
    val zone: DetailZone = DetailZone.SECTION,
    val index: Int = 0
)

/**
 * What a title has to move focus over: the rail's sections in order and the size of each.
 */
data class MediaDetailLayout(
    val sections: List<MediaDetailSection> = listOf(MediaDetailSection.OVERVIEW),
    val overviewStops: List<MediaOverviewStop> = listOf(
        MediaOverviewStop.OPTIONS,
        MediaOverviewStop.FAVORITE,
        MediaOverviewStop.PLAY
    ),
    val seasonCount: Int = 0,
    val seasonIndex: Int = 0,
    val episodeCount: Int = 0,
    val castCount: Int = 0,
    val castColumns: Int = 1,
    val similarCount: Int = 0,
    val similarColumns: Int = 1
) {
    val seasonStripStops: Int get() = if (seasonCount > 0) 1 else 0

    private val buttonStops: List<MediaOverviewStop>
        get() = overviewStops.filter { it != MediaOverviewStop.DESCRIPTION }

    fun stopCount(section: MediaDetailSection): Int = when (section) {
        MediaDetailSection.OVERVIEW -> overviewStops.size
        MediaDetailSection.EPISODES -> seasonStripStops + episodeCount
        MediaDetailSection.CAST -> castCount
        MediaDetailSection.SIMILAR -> similarCount
    }

    /**
     * The stop focus lands on when it enters [section]: Play in Overview, the first episode ahead
     * of the season strip in Episodes, and the first tile anywhere else.
     */
    fun entryIndex(section: MediaDetailSection): Int = when (section) {
        MediaDetailSection.OVERVIEW -> overviewStops.indexOf(MediaOverviewStop.PLAY).coerceAtLeast(0)
        MediaDetailSection.EPISODES -> if (episodeCount > 0) seasonStripStops else 0
        MediaDetailSection.CAST, MediaDetailSection.SIMILAR -> 0
    }

    fun overviewStop(focus: MediaDetailFocus): MediaOverviewStop? =
        overviewStops.getOrNull(focus.index)
            ?.takeIf { focus.section == MediaDetailSection.OVERVIEW && focus.zone == DetailZone.SECTION }

    /**
     * The episode row under [focus], or null while focus is on the season strip, on the rail or in
     * another section.
     */
    fun episodeRow(focus: MediaDetailFocus): Int? = (focus.index - seasonStripStops)
        .takeIf { focus.section == MediaDetailSection.EPISODES && focus.zone == DetailZone.SECTION && it >= 0 }

    fun onSeasonStrip(focus: MediaDetailFocus): Boolean =
        focus.section == MediaDetailSection.EPISODES && focus.zone == DetailZone.SECTION &&
            seasonStripStops > 0 && focus.index == 0

    fun railFocus(section: MediaDetailSection): MediaDetailFocus =
        MediaDetailFocus(section, DetailZone.RAIL, entryIndex(section)).within(this)

    internal fun overviewMove(index: Int, dx: Int, dy: Int): StopMove {
        val current = overviewStops.getOrNull(index) ?: return StopMove.Blocked
        val buttons = buttonStops
        val descriptionAt = overviewStops.indexOf(MediaOverviewStop.DESCRIPTION)
        if (current == MediaOverviewStop.DESCRIPTION) {
            return when {
                dx < 0 -> StopMove.ToRail
                dy < 0 -> StopMove.To(entryIndex(MediaDetailSection.OVERVIEW))
                else -> StopMove.Blocked
            }
        }
        if (dx != 0) {
            return when (val move = rowStopMove(buttons.indexOf(current), dx, buttons.size)) {
                is StopMove.To -> StopMove.To(overviewStops.indexOf(buttons[move.index]))
                else -> move
            }
        }
        return if (dy > 0 && descriptionAt >= 0) StopMove.To(descriptionAt) else StopMove.Blocked
    }
}

/**
 * What one d-pad press does on a media detail page: move focus, change the season under the
 * season strip, or nothing.
 */
sealed interface MediaFocusMove {
    data class Focus(val focus: MediaDetailFocus) : MediaFocusMove
    data class Season(val delta: Int) : MediaFocusMove
    data object None : MediaFocusMove
}

/**
 * This focus as [layout] can show it. A section the title does not have falls back to Overview, a
 * section with nothing to focus keeps focus on the rail, and the index stays inside the section.
 */
fun MediaDetailFocus.within(layout: MediaDetailLayout): MediaDetailFocus {
    val shown = if (section in layout.sections) section else MediaDetailSection.OVERVIEW
    val stops = layout.stopCount(shown)
    return MediaDetailFocus(
        section = shown,
        zone = if (stops == 0) DetailZone.RAIL else zone,
        index = if (shown != section) layout.entryIndex(shown) else index.coerceIn(0, (stops - 1).coerceAtLeast(0))
    )
}

/**
 * The result of one d-pad press. Up and down walk the rail, Right enters the section, and Left at
 * a section's leading edge returns to the rail.
 */
fun MediaDetailFocus.moved(dx: Int, dy: Int, layout: MediaDetailLayout): MediaFocusMove {
    val focus = within(layout)
    if (focus.zone == DetailZone.RAIL) return focus.movedOnRail(dx, dy, layout)
    return when (focus.section) {
        MediaDetailSection.OVERVIEW -> focus.after(layout.overviewMove(focus.index, dx, dy))
        MediaDetailSection.EPISODES -> focus.movedInEpisodes(dx, dy, layout)
        MediaDetailSection.CAST ->
            focus.after(gridStopMove(focus.index, dx, dy, layout.castCount, layout.castColumns))
        MediaDetailSection.SIMILAR ->
            focus.after(gridStopMove(focus.index, dx, dy, layout.similarCount, layout.similarColumns))
    }
}

/**
 * Focus after a shoulder press steps the rail by [delta], wrapping at either end. The zone is
 * kept. Null when the rail has one section.
 */
fun MediaDetailFocus.steppedAlongRail(delta: Int, layout: MediaDetailLayout): MediaDetailFocus? {
    val focus = within(layout)
    val row = railRowStepped(layout.sections.indexOf(focus.section), delta, layout.sections.size) ?: return null
    val next = layout.sections[row]
    return MediaDetailFocus(next, focus.zone, layout.entryIndex(next)).within(layout)
}

/**
 * Focus after Back inside a section: the rail, or null when Back leaves the screen.
 */
fun MediaDetailFocus.steppedOut(layout: MediaDetailLayout): MediaDetailFocus? {
    val focus = within(layout)
    if (focus.zone != DetailZone.SECTION || layout.sections.size < 2) return null
    return focus.copy(zone = DetailZone.RAIL)
}

private fun MediaDetailFocus.after(move: StopMove): MediaFocusMove = when (move) {
    StopMove.ToRail -> MediaFocusMove.Focus(copy(zone = DetailZone.RAIL))
    StopMove.Blocked -> MediaFocusMove.None
    is StopMove.To -> MediaFocusMove.Focus(copy(index = move.index))
}

private fun MediaDetailFocus.movedOnRail(dx: Int, dy: Int, layout: MediaDetailLayout): MediaFocusMove {
    if (dy != 0) {
        val next = railRowAfter(layout.sections.indexOf(section), dy, layout.sections.size)
            ?: return MediaFocusMove.None
        return MediaFocusMove.Focus(layout.railFocus(layout.sections[next]))
    }
    if (dx <= 0 || layout.stopCount(section) == 0) return MediaFocusMove.None
    return MediaFocusMove.Focus(copy(zone = DetailZone.SECTION, index = layout.entryIndex(section)))
}

private fun MediaDetailFocus.movedInEpisodes(dx: Int, dy: Int, layout: MediaDetailLayout): MediaFocusMove {
    val strip = layout.seasonStripStops
    if (strip > 0 && index == 0) {
        return when {
            dx < 0 && layout.seasonIndex == 0 -> MediaFocusMove.Focus(copy(zone = DetailZone.RAIL))
            dx < 0 -> MediaFocusMove.Season(-1)
            dx > 0 && layout.seasonIndex < layout.seasonCount - 1 -> MediaFocusMove.Season(1)
            dy > 0 && layout.episodeCount > 0 -> MediaFocusMove.Focus(copy(index = strip))
            else -> MediaFocusMove.None
        }
    }
    val row = index - strip
    if (dy < 0 && row == 0) {
        return if (strip > 0) MediaFocusMove.Focus(copy(index = 0)) else MediaFocusMove.None
    }
    return when (val move = listStopMove(row, dx, dy, layout.episodeCount)) {
        is StopMove.To -> MediaFocusMove.Focus(copy(index = move.index + strip))
        else -> after(move)
    }
}
