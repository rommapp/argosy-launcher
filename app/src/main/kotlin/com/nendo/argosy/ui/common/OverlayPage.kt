package com.nendo.argosy.ui.common

import androidx.annotation.StringRes
import com.nendo.argosy.R
import com.nendo.argosy.data.model.GameOverlayLayout
import com.nendo.argosy.data.model.OverlayDetail
import com.nendo.argosy.data.model.OverlayGroup
import com.nendo.argosy.data.model.OverlayStyle
import com.nendo.argosy.data.model.ResolvedOverlayLayout
import com.nendo.argosy.data.preferences.MenuWrapMode
import com.nendo.argosy.data.repository.GameOverlayLayoutRepository
import com.nendo.argosy.ui.input.InputDispatcher

/**
 * Which layout the overlay page edits: the one every game shares, or the running game's own.
 */
enum class OverlayScope(@StringRes val labelRes: Int) {
    ALL_GAMES(R.string.overlay_page_scope_all),
    THIS_GAME(R.string.overlay_page_scope_this)
}

enum class OverlayReadout(
    val group: OverlayGroup,
    @StringRes val labelRes: Int,
    private val read: (GameOverlayLayout) -> Boolean,
    private val write: (GameOverlayLayout, Boolean) -> GameOverlayLayout
) {
    BATTERY(OverlayGroup.STATS, R.string.overlay_setting_battery, { it.showBattery }, { l, on -> l.copy(showBattery = on) }),
    CLOCK(OverlayGroup.STATS, R.string.overlay_setting_clock, { it.showClock }, { l, on -> l.copy(showClock = on) }),
    SESSION_TIME(
        OverlayGroup.STATS,
        R.string.overlay_setting_session_time,
        { it.showSessionTime },
        { l, on -> l.copy(showSessionTime = on) }
    ),
    FPS(OverlayGroup.STATS, R.string.overlay_setting_fps, { it.showFps }, { l, on -> l.copy(showFps = on) }),
    LAST_SAVE(OverlayGroup.STATS, R.string.overlay_setting_last_save, { it.showLastSave }, { l, on -> l.copy(showLastSave = on) }),
    CPU_GPU(OverlayGroup.PERFORMANCE, R.string.overlay_setting_cpu_gpu, { it.showCpuGpu }, { l, on -> l.copy(showCpuGpu = on) }),
    FRAME_PACING(
        OverlayGroup.PERFORMANCE,
        R.string.overlay_setting_frame_pacing,
        { it.showFramePacing },
        { l, on -> l.copy(showFramePacing = on) }
    );

    fun isOn(layout: GameOverlayLayout): Boolean = read(layout)

    fun set(layout: GameOverlayLayout, on: Boolean): GameOverlayLayout = write(layout, on)

    fun needsRoot(hasRoot: Boolean): Boolean = this == FPS && !hasRoot
}

@get:StringRes
val OverlayGroup.nameRes: Int
    get() = when (this) {
        OverlayGroup.STATS -> R.string.overlay_page_group_stats
        OverlayGroup.PERFORMANCE -> R.string.overlay_page_group_performance
        OverlayGroup.PLAYERS -> R.string.overlay_page_group_players
    }

enum class OverlayPageSection(@StringRes val titleRes: Int?) {
    SCOPE(null),
    LOOK(R.string.overlay_page_section_look),
    POSITION(R.string.overlay_page_section_position),
    READOUTS(R.string.overlay_page_section_readouts),
    MORE(null)
}

sealed interface OverlayPageRow {
    val key: String
    val section: OverlayPageSection

    data object Scope : OverlayPageRow {
        override val key = "overlayScope"
        override val section = OverlayPageSection.SCOPE
    }

    data object Detail : OverlayPageRow {
        override val key = "overlayDetail"
        override val section = OverlayPageSection.LOOK
    }

    data object Style : OverlayPageRow {
        override val key = "overlayStyle"
        override val section = OverlayPageSection.LOOK
    }

    data class Position(val group: OverlayGroup) : OverlayPageRow {
        override val key: String get() = "overlayPosition_${group.name}"
        override val section: OverlayPageSection get() = OverlayPageSection.POSITION
    }

    data class Readouts(val group: OverlayGroup) : OverlayPageRow {
        override val key: String get() = "overlayReadouts_${group.name}"
        override val section: OverlayPageSection get() = OverlayPageSection.READOUTS
    }

    data object Drag : OverlayPageRow {
        override val key = "overlayDrag"
        override val section = OverlayPageSection.MORE
    }

    data object ClearPerGame : OverlayPageRow {
        override val key = "overlayClear"
        override val section = OverlayPageSection.MORE
    }
}

fun OverlayPageRow.groupOrNull(): OverlayGroup? = when (this) {
    is OverlayPageRow.Position -> group
    is OverlayPageRow.Readouts -> group
    else -> null
}

/**
 * What the overlay page shows. [layout] is the layout [scope] edits. [inSession] is true while a
 * game runs, which is the only time [scope] can be This game. [perGame] is true when the running
 * game has its own layout. With [overlayOn] false only the player list, which has no switch, is left.
 */
data class OverlayPageUi(
    val layout: GameOverlayLayout,
    val scope: OverlayScope = OverlayScope.ALL_GAMES,
    val inSession: Boolean = false,
    val perGame: Boolean = false,
    val canDrag: Boolean = true,
    val hasRoot: Boolean = false,
    val overlayOn: Boolean = true
) {
    val groups: List<OverlayGroup>
        get() = when {
            !overlayOn -> emptyList()
            layout.detail == OverlayDetail.EXPANDED -> OverlayGroup.withReadouts
            else -> listOf(OverlayGroup.STATS)
        }

    val rows: List<OverlayPageRow>
        get() = if (overlayOn) overlayRows() else listOf(OverlayPageRow.Position(OverlayGroup.PLAYERS))

    private fun overlayRows(): List<OverlayPageRow> =
        buildList {
            if (inSession) add(OverlayPageRow.Scope)
            add(OverlayPageRow.Detail)
            add(OverlayPageRow.Style)
            (groups + OverlayGroup.PLAYERS).forEach { add(OverlayPageRow.Position(it)) }
            groups.forEach { add(OverlayPageRow.Readouts(it)) }
            if (canDrag) add(OverlayPageRow.Drag)
            if (inSession && scope == OverlayScope.THIS_GAME && perGame) add(OverlayPageRow.ClearPerGame)
        }

    fun readouts(group: OverlayGroup): List<OverlayReadout> =
        OverlayReadout.entries.filter { it.group == group && (it != OverlayReadout.FRAME_PACING || hasRoot) }

    fun chipCount(row: OverlayPageRow?): Int = (row as? OverlayPageRow.Readouts)?.let { readouts(it.group).size } ?: 0

    fun rowAt(focus: OverlayPageFocus): OverlayPageRow? = rows.getOrNull(focus.row)

    fun readoutAt(focus: OverlayPageFocus): OverlayReadout? =
        (rowAt(focus) as? OverlayPageRow.Readouts)?.let { readouts(it.group).getOrNull(focus.chip) }

    /**
     * The group whose position or readouts hold [focus], or null when focus is on any other row.
     */
    fun focusedGroup(focus: OverlayPageFocus): OverlayGroup? = rowAt(focus)?.groupOrNull()

    /**
     * True while the group under [focus] stands on the end side of the screen, where the sheet is.
     * With focus on a row of no group, true when every shown group stands on the end side.
     */
    fun focusedGroupOnSheetSide(focus: OverlayPageFocus): Boolean = onSide(focus) { it.onEndSide }

    /**
     * True while the group under [focus] stands on the start side of the screen, where the in-game
     * menu sits. With focus on a row of no group, true when every shown group stands on the start
     * side.
     */
    fun focusedGroupOnStartSide(focus: OverlayPageFocus): Boolean = onSide(focus) { it.onStartSide }

    private fun onSide(focus: OverlayPageFocus, side: (OverlayPlace) -> Boolean): Boolean {
        val focused = focusedGroup(focus)
        val placed = if (focused != null) listOf(focused) else groups
        return placed.all { side(OverlayPlace.of(layout.placement(it))) }
    }
}

/**
 * Focus on the overlay page: [row] indexes [OverlayPageUi.rows], and [chip] the readouts of a
 * readout grid row.
 */
data class OverlayPageFocus(val row: Int = 0, val chip: Int = 0)

object OverlayPageNavigation {
    const val COLUMNS = 3

    private fun lastLineStart(count: Int): Int = ((count - 1).coerceAtLeast(0) / COLUMNS) * COLUMNS

    private fun enter(page: OverlayPageUi, row: Int, column: Int, fromAbove: Boolean): OverlayPageFocus {
        val count = page.chipCount(page.rows.getOrNull(row))
        if (count == 0) return OverlayPageFocus(row)
        val lineStart = if (fromAbove) 0 else lastLineStart(count)
        return OverlayPageFocus(row, (lineStart + column).coerceAtMost(count - 1))
    }

    /**
     * Where Up from [focus] lands: the line above in a readout grid, else the row above, or null
     * at the top when [wrapMode] stops there.
     */
    fun up(page: OverlayPageUi, focus: OverlayPageFocus, wrapMode: MenuWrapMode): OverlayPageFocus? {
        val current = clamp(page, focus)
        if (page.chipCount(page.rowAt(current)) > 0 && current.chip >= COLUMNS) {
            return current.copy(chip = current.chip - COLUMNS)
        }
        val target = InputDispatcher.computeWrappedIndex(current.row, -1, page.rows.lastIndex, wrapMode)
        if (target == current.row) return null
        return enter(page, target, current.chip % COLUMNS, fromAbove = false)
    }

    /**
     * Where Down from [focus] lands: the line below in a readout grid, else the row below, or null
     * at the bottom when [wrapMode] stops there.
     */
    fun down(page: OverlayPageUi, focus: OverlayPageFocus, wrapMode: MenuWrapMode): OverlayPageFocus? {
        val current = clamp(page, focus)
        val count = page.chipCount(page.rowAt(current))
        if (count > 0 && current.chip < lastLineStart(count)) {
            return current.copy(chip = (current.chip + COLUMNS).coerceAtMost(count - 1))
        }
        val target = InputDispatcher.computeWrappedIndex(current.row, 1, page.rows.lastIndex, wrapMode)
        if (target == current.row) return null
        return enter(page, target, current.chip % COLUMNS, fromAbove = true)
    }

    /**
     * The chip left of [focus] in a readout grid, or null on the first column or any other row.
     */
    fun left(page: OverlayPageUi, focus: OverlayPageFocus): OverlayPageFocus? {
        val current = clamp(page, focus)
        if (page.chipCount(page.rowAt(current)) == 0 || current.chip % COLUMNS == 0) return null
        return current.copy(chip = current.chip - 1)
    }

    /**
     * The chip right of [focus] in a readout grid, or null past the last chip on its line or on any
     * other row.
     */
    fun right(page: OverlayPageUi, focus: OverlayPageFocus): OverlayPageFocus? {
        val current = clamp(page, focus)
        val count = page.chipCount(page.rowAt(current))
        val lastOnLine = current.chip % COLUMNS == COLUMNS - 1 || current.chip + 1 >= count
        if (count == 0 || lastOnLine) return null
        return current.copy(chip = current.chip + 1)
    }

    fun clamp(page: OverlayPageUi, focus: OverlayPageFocus): OverlayPageFocus {
        val row = focus.row.coerceIn(0, page.rows.lastIndex.coerceAtLeast(0))
        val count = page.chipCount(page.rows.getOrNull(row))
        return OverlayPageFocus(row, if (count == 0) 0 else focus.chip.coerceIn(0, count - 1))
    }

    /**
     * [focus] carried from [previous] to [next]: it stays on the same row where that row is still
     * shown, and is clamped into [next] where it is not.
     */
    fun retarget(previous: OverlayPageUi, next: OverlayPageUi, focus: OverlayPageFocus): OverlayPageFocus {
        val key = previous.rows.getOrNull(focus.row)?.key
        val kept = next.rows.indexOfFirst { it.key == key }
        return clamp(next, if (kept >= 0) focus.copy(row = kept) else focus)
    }
}

sealed interface OverlayPageCommand {
    /**
     * An edit to the layout the page's scope targets. [turnedOn] is the switch state it leaves, for
     * edits that toggle one.
     */
    data class Edit(
        val transform: (GameOverlayLayout) -> GameOverlayLayout,
        val turnedOn: Boolean? = null
    ) : OverlayPageCommand

    data class SetScope(val scope: OverlayScope) : OverlayPageCommand

    data class OpenPlaces(val group: OverlayGroup) : OverlayPageCommand

    data object AskClear : OverlayPageCommand
}

object OverlayPageActions {
    private val DETAIL_OPTIONS = listOf(R.string.overlay_setting_detail_compact, R.string.overlay_setting_detail_expanded)
    private val STYLE_OPTIONS = listOf(R.string.overlay_setting_style_pill, R.string.overlay_setting_style_chips)

    /**
     * The option labels of an enum pill row, or an empty list for any other row.
     */
    fun options(row: OverlayPageRow): List<Int> = when (row) {
        OverlayPageRow.Scope -> OverlayScope.entries.map { it.labelRes }
        OverlayPageRow.Detail -> DETAIL_OPTIONS
        OverlayPageRow.Style -> STYLE_OPTIONS
        else -> emptyList()
    }

    fun selectedIndex(row: OverlayPageRow, page: OverlayPageUi): Int = when (row) {
        OverlayPageRow.Scope -> page.scope.ordinal
        OverlayPageRow.Detail -> page.layout.detail.ordinal
        OverlayPageRow.Style -> page.layout.style.ordinal
        else -> -1
    }

    /**
     * The command that picks option [index] of the enum pill [row], or null when [index] is out of
     * range or already picked.
     */
    fun select(row: OverlayPageRow, index: Int, page: OverlayPageUi): OverlayPageCommand? {
        if (index !in options(row).indices || index == selectedIndex(row, page)) return null
        return when (row) {
            OverlayPageRow.Scope -> OverlayPageCommand.SetScope(OverlayScope.entries[index])
            OverlayPageRow.Detail -> OverlayPageCommand.Edit({ it.copy(detail = OverlayDetail.entries[index]) })
            OverlayPageRow.Style -> OverlayPageCommand.Edit({ it.copy(style = OverlayStyle.entries[index]) })
            else -> null
        }
    }

    fun pickPlace(group: OverlayGroup, place: OverlayPlace): OverlayPageCommand =
        OverlayPageCommand.Edit({ it.withPlacement(group, it.placement(group).atPlace(place)) })

    /**
     * What Left ([delta] -1) or Right (+1) does on the row under [focus], or null when it moves
     * nothing.
     */
    fun adjust(page: OverlayPageUi, focus: OverlayPageFocus, delta: Int, wrapMode: MenuWrapMode): OverlayPageCommand? =
        when (val row = page.rowAt(focus)) {
            OverlayPageRow.Scope, OverlayPageRow.Detail, OverlayPageRow.Style ->
                select(row, selectedIndex(row, page) + delta, page)
            is OverlayPageRow.Position -> {
                val current = OverlayPlace.of(page.layout.placement(row.group))
                val next = current.step(delta, wrapMode)
                if (next == current) null else pickPlace(row.group, next)
            }
            else -> null
        }

    /**
     * What Confirm does on the row under [focus], or null where the row's control answers Left and
     * Right only.
     */
    fun confirm(page: OverlayPageUi, focus: OverlayPageFocus): OverlayPageCommand? =
        when (val row = page.rowAt(focus)) {
            is OverlayPageRow.Position -> OverlayPageCommand.OpenPlaces(row.group)
            is OverlayPageRow.Readouts -> page.readoutAt(focus)?.let { toggle(it, page.layout) }
            OverlayPageRow.Drag -> {
                val on = !page.layout.draggable
                OverlayPageCommand.Edit({ it.copy(draggable = !it.draggable) }, turnedOn = on)
            }
            OverlayPageRow.ClearPerGame -> OverlayPageCommand.AskClear
            else -> null
        }

    fun toggle(readout: OverlayReadout, shown: GameOverlayLayout): OverlayPageCommand =
        OverlayPageCommand.Edit({ readout.set(it, !readout.isOn(it)) }, turnedOn = !readout.isOn(shown))

    fun setDraggable(on: Boolean): OverlayPageCommand = OverlayPageCommand.Edit({ it.copy(draggable = on) }, turnedOn = on)

    fun setReadout(readout: OverlayReadout, on: Boolean): OverlayPageCommand =
        OverlayPageCommand.Edit({ readout.set(it, on) }, turnedOn = on)
}

/**
 * Applies [transform] to the layout [scope] names: [gameId]'s own in This game, the universal one
 * in All games or outside a session.
 */
suspend fun GameOverlayLayoutRepository.editIn(
    scope: OverlayScope,
    gameId: Long?,
    transform: (GameOverlayLayout) -> GameOverlayLayout
) {
    if (scope == OverlayScope.THIS_GAME && gameId != null) editGame(gameId, transform) else editUniversal(transform)
}

/**
 * Makes [scope] the layout [gameId] shows from now on. This game gives it a layout of its own, and
 * All games takes away one that was never changed.
 */
suspend fun GameOverlayLayoutRepository.applyScope(scope: OverlayScope, gameId: Long) = when (scope) {
    OverlayScope.THIS_GAME -> startPerGame(gameId)
    OverlayScope.ALL_GAMES -> clearUnchangedPerGame(gameId)
}

/**
 * The overlay page in [chosen] scope. With no scope chosen it opens on This game when [resolved] is
 * the running game's own layout, and on All games when it is not.
 */
fun overlayPageUi(
    chosen: OverlayScope?,
    gameId: Long?,
    resolved: ResolvedOverlayLayout,
    universal: GameOverlayLayout,
    canDrag: Boolean,
    hasRoot: Boolean
): OverlayPageUi {
    val inSession = gameId != null
    val scope = when {
        !inSession -> OverlayScope.ALL_GAMES
        chosen != null -> chosen
        resolved.perGame -> OverlayScope.THIS_GAME
        else -> OverlayScope.ALL_GAMES
    }
    return OverlayPageUi(
        layout = if (scope == OverlayScope.THIS_GAME) resolved.layout else universal,
        scope = scope,
        inSession = inSession,
        perGame = resolved.perGame,
        canDrag = canDrag,
        hasRoot = hasRoot,
        overlayOn = resolved.layout.enabled
    )
}
