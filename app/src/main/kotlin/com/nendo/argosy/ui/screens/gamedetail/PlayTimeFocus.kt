package com.nendo.argosy.ui.screens.gamedetail

import com.nendo.argosy.data.model.GamePlayHistory
import com.nendo.argosy.data.repository.PlayWeekHourMatrix
import com.nendo.argosy.ui.components.playtime.waveformPeak
import com.nendo.argosy.ui.detail.StopMove
import com.nendo.argosy.ui.detail.gridStopMove
import com.nendo.argosy.ui.detail.rowStopMove

enum class PlayTimeTab { CALENDAR, HOURS }

val PLAY_TIME_TAB_STOPS: Int = PlayTimeTab.entries.size

private const val HOUR_CELLS = PlayWeekHourMatrix.DAYS * PlayWeekHourMatrix.HOURS

/**
 * What the Play Time section has to move focus over: the tabs, and then the days with play on the
 * calendar or every hour of the week on the hours chart.
 */
data class PlayTimeStops(
    val tab: PlayTimeTab = PlayTimeTab.CALENDAR,
    val dayCount: Int = 0,
    val busiestHour: Int = 0
) {
    val count: Int
        get() = when {
            dayCount == 0 -> 0
            tab == PlayTimeTab.CALENDAR -> PLAY_TIME_TAB_STOPS + dayCount
            else -> PLAY_TIME_TAB_STOPS + HOUR_CELLS
        }

    /**
     * The stop focus lands on when it enters the chart: the latest day, or the busiest hour.
     */
    val chartEntry: Int
        get() = when (tab) {
            PlayTimeTab.CALENDAR -> PLAY_TIME_TAB_STOPS + (dayCount - 1).coerceAtLeast(0)
            PlayTimeTab.HOURS -> PLAY_TIME_TAB_STOPS + busiestHour
        }

    fun moveFrom(index: Int, dx: Int, dy: Int): StopMove {
        if (index < PLAY_TIME_TAB_STOPS) {
            return if (dy > 0) StopMove.To(chartEntry) else rowStopMove(index, dx, PLAY_TIME_TAB_STOPS)
        }
        val cell = index - PLAY_TIME_TAB_STOPS
        val move = when (tab) {
            PlayTimeTab.CALENDAR -> rowStopMove(cell, dx, dayCount)
            PlayTimeTab.HOURS -> gridStopMove(cell, dx, dy, HOUR_CELLS, PlayWeekHourMatrix.HOURS)
        }
        return when {
            move is StopMove.To -> StopMove.To(move.index + PLAY_TIME_TAB_STOPS)
            move == StopMove.Blocked && dy < 0 -> StopMove.To(tab.ordinal)
            else -> move
        }
    }

    companion object {
        fun of(history: GamePlayHistory, tab: PlayTimeTab): PlayTimeStops {
            val (weekday, hour) = waveformPeak(history.weekHourMs) ?: (0 to 0)
            return PlayTimeStops(tab, history.days.size, weekday * PlayWeekHourMatrix.HOURS + hour)
        }
    }
}
