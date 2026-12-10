package com.nendo.argosy.ui.screens.gamedetail

enum class DetailSection { OVERVIEW, SCREENSHOTS, ACHIEVEMENTS, DOCUMENTS, REVIEWS, RELATED }

enum class DetailZone { RAIL, SECTION }

/**
 * A focus stop of the Overview section. Stops that share a [row] sit side by side, and a lower
 * [row] is drawn higher on the screen.
 */
enum class OverviewStop(val row: Int) {
    PLAY(1),
    FAVORITE(1),
    OPTIONS(1),
    MATCH(0),
    DESCRIPTION(2)
}

enum class AchievementFilter { ALL, UNLOCKED, LOCKED }

/**
 * Where focus sits on Game Details. [index] counts the stops of [section]: the filters and then
 * the rows in Achievements, the entries of [DetailLayout.overviewStops] in Overview, and the items
 * of every other section.
 */
data class DetailFocus(
    val section: DetailSection = DetailSection.OVERVIEW,
    val zone: DetailZone = DetailZone.SECTION,
    val index: Int = 0
) {
    /**
     * The achievement row under focus, or null while focus is on a filter, on the rail or in
     * another section.
     */
    val achievementRow: Int?
        get() = (index - ACHIEVEMENT_FILTER_STOPS)
            .takeIf { section == DetailSection.ACHIEVEMENTS && zone == DetailZone.SECTION && it >= 0 }
}

val ACHIEVEMENT_FILTER_STOPS: Int = AchievementFilter.entries.size

/**
 * What the game has to move focus over: the rail's sections in order and the size of each.
 */
data class DetailLayout(
    val sections: List<DetailSection> = listOf(DetailSection.OVERVIEW),
    val overviewStops: List<OverviewStop> = listOf(OverviewStop.PLAY, OverviewStop.FAVORITE, OverviewStop.OPTIONS),
    val screenshotCount: Int = 0,
    val screenshotColumns: Int = 1,
    val achievementRowCount: Int = 0,
    val achievementFilter: AchievementFilter = AchievementFilter.ALL,
    val documentCount: Int = 0,
    val reviewRowCount: Int = 0,
    val relatedCount: Int = 0,
    val relatedColumns: Int = 1
) {
    fun stopCount(section: DetailSection): Int = when (section) {
        DetailSection.OVERVIEW -> overviewStops.size
        DetailSection.SCREENSHOTS -> screenshotCount
        DetailSection.ACHIEVEMENTS -> ACHIEVEMENT_FILTER_STOPS + achievementRowCount
        DetailSection.DOCUMENTS -> documentCount
        DetailSection.REVIEWS -> reviewRowCount
        DetailSection.RELATED -> relatedCount
    }

    /**
     * The stop focus lands on when it enters [section]: the first achievement row ahead of the
     * filters, and the first stop anywhere else.
     */
    fun entryIndex(section: DetailSection): Int = when (section) {
        DetailSection.ACHIEVEMENTS ->
            if (achievementRowCount > 0) ACHIEVEMENT_FILTER_STOPS else achievementFilter.ordinal
        else -> 0
    }

    fun overviewStop(focus: DetailFocus): OverviewStop? =
        overviewStops.getOrNull(focus.index)
            ?.takeIf { focus.section == DetailSection.OVERVIEW && focus.zone == DetailZone.SECTION }
}

/**
 * This focus as [layout] can show it. A section the game does not have falls back to Overview, a
 * section with nothing to focus keeps focus on the rail, and the index stays inside the section.
 */
fun DetailFocus.within(layout: DetailLayout): DetailFocus {
    val shown = if (section in layout.sections) section else DetailSection.OVERVIEW
    val stops = layout.stopCount(shown)
    return DetailFocus(
        section = shown,
        zone = if (stops == 0) DetailZone.RAIL else zone,
        index = if (shown != section) layout.entryIndex(shown) else index.coerceIn(0, (stops - 1).coerceAtLeast(0))
    )
}

/**
 * Focus after one d-pad press, or null when the press moves nothing. Up and down walk the rail,
 * Right enters the section, and Left at a section's leading edge returns to the rail.
 */
fun DetailFocus.moved(dx: Int, dy: Int, layout: DetailLayout): DetailFocus? {
    val focus = within(layout)
    return when (focus.zone) {
        DetailZone.RAIL -> focus.movedOnRail(dx, dy, layout)
        DetailZone.SECTION -> when (focus.section) {
            DetailSection.OVERVIEW -> focus.movedInOverview(dx, dy, layout.overviewStops)
            DetailSection.SCREENSHOTS -> focus.movedInGrid(dx, dy, layout.screenshotCount, layout.screenshotColumns)
            DetailSection.ACHIEVEMENTS -> focus.movedInAchievements(dx, dy, layout)
            DetailSection.DOCUMENTS -> focus.movedInList(dx, dy, layout.documentCount)
            DetailSection.REVIEWS -> focus.movedInList(dx, dy, layout.reviewRowCount)
            DetailSection.RELATED -> focus.movedInGrid(dx, dy, layout.relatedCount, layout.relatedColumns)
        }
    }
}

/**
 * Focus after a shoulder press steps the rail by [delta], wrapping at either end. The zone is
 * kept. Null when the rail has one section.
 */
fun DetailFocus.steppedAlongRail(delta: Int, layout: DetailLayout): DetailFocus? {
    val focus = within(layout)
    if (layout.sections.size < 2) return null
    val next = layout.sections[(layout.sections.indexOf(focus.section) + delta).mod(layout.sections.size)]
    return DetailFocus(next, focus.zone, layout.entryIndex(next)).within(layout)
}

/**
 * Focus after Back inside a section: the rail, or null when Back leaves the screen.
 */
fun DetailFocus.steppedOut(layout: DetailLayout): DetailFocus? {
    val focus = within(layout)
    if (focus.zone != DetailZone.SECTION || layout.sections.size < 2) return null
    return focus.copy(zone = DetailZone.RAIL)
}

/**
 * Focus on the rail at [section], as a tap on its rail row leaves it.
 */
fun DetailLayout.railFocus(section: DetailSection): DetailFocus =
    DetailFocus(section, DetailZone.RAIL, entryIndex(section)).within(this)

private fun DetailFocus.movedOnRail(dx: Int, dy: Int, layout: DetailLayout): DetailFocus? {
    if (dy != 0) {
        val at = layout.sections.indexOf(section)
        val next = (at + dy).coerceIn(0, layout.sections.lastIndex)
        return if (next == at) null else layout.railFocus(layout.sections[next])
    }
    if (dx <= 0 || layout.stopCount(section) == 0) return null
    return copy(zone = DetailZone.SECTION, index = layout.entryIndex(section))
}

private fun DetailFocus.movedInOverview(dx: Int, dy: Int, stops: List<OverviewStop>): DetailFocus? {
    val current = stops.getOrNull(index) ?: return null
    if (dx != 0) {
        val row = stops.filter { it.row == current.row }
        val at = row.indexOf(current) + dx
        return when {
            at < 0 -> copy(zone = DetailZone.RAIL)
            at > row.lastIndex -> null
            else -> copy(index = stops.indexOf(row[at]))
        }
    }
    val rows = stops.map { it.row }.distinct().sorted()
    val targetRow = rows.getOrNull(rows.indexOf(current.row) + dy) ?: return null
    return copy(index = stops.indexOfFirst { it.row == targetRow })
}

private fun DetailFocus.movedInGrid(dx: Int, dy: Int, count: Int, columns: Int): DetailFocus? {
    val perRow = columns.coerceAtLeast(1)
    if (dx != 0) {
        val column = index % perRow
        return when {
            dx < 0 && column == 0 -> copy(zone = DetailZone.RAIL)
            dx > 0 && (column == perRow - 1 || index + 1 >= count) -> null
            else -> copy(index = index + dx)
        }
    }
    val target = index + dy * perRow
    return when {
        target in 0 until count -> copy(index = target)
        dy > 0 && index / perRow < (count - 1) / perRow -> copy(index = count - 1)
        else -> null
    }
}

private fun DetailFocus.movedInList(dx: Int, dy: Int, count: Int): DetailFocus? = when {
    dx < 0 -> copy(zone = DetailZone.RAIL)
    dx > 0 -> null
    else -> (index + dy).takeIf { it in 0 until count }?.let { copy(index = it) }
}

private fun DetailFocus.movedInAchievements(dx: Int, dy: Int, layout: DetailLayout): DetailFocus? {
    val filters = ACHIEVEMENT_FILTER_STOPS
    if (index < filters) {
        return when {
            dx < 0 && index == 0 -> copy(zone = DetailZone.RAIL)
            dx != 0 -> (index + dx).takeIf { it in 0 until filters }?.let { copy(index = it) }
            dy > 0 && layout.achievementRowCount > 0 -> copy(index = filters)
            else -> null
        }
    }
    return when {
        dx < 0 -> copy(zone = DetailZone.RAIL)
        dx > 0 -> null
        dy < 0 && index == filters -> copy(index = layout.achievementFilter.ordinal)
        else -> (index + dy)
            .takeIf { it in filters until filters + layout.achievementRowCount }
            ?.let { copy(index = it) }
    }
}
