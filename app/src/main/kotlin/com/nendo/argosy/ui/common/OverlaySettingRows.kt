package com.nendo.argosy.ui.common

import androidx.annotation.StringRes
import com.nendo.argosy.R
import com.nendo.argosy.data.model.GameOverlayLayout
import com.nendo.argosy.data.model.OverlayDetail
import com.nendo.argosy.data.model.OverlayGroup
import com.nendo.argosy.data.model.OverlayStyle
import com.nendo.argosy.data.preferences.NoticeCorner

@get:StringRes
val NoticeCorner.overlayCornerLabelRes: Int
    get() = when (this) {
        NoticeCorner.TOP_START -> R.string.overlay_setting_corner_top_left
        NoticeCorner.TOP_END -> R.string.overlay_setting_corner_top_right
        NoticeCorner.BOTTOM_START -> R.string.overlay_setting_corner_bottom_left
        NoticeCorner.BOTTOM_END -> R.string.overlay_setting_corner_bottom_right
    }

private val CORNERS = listOf(NoticeCorner.TOP_START, NoticeCorner.TOP_END, NoticeCorner.BOTTOM_START, NoticeCorner.BOTTOM_END)

sealed interface OverlaySettingRow {
    val key: String

    @get:StringRes
    val label: Int

    data class Toggle(
        override val key: String,
        @StringRes override val label: Int,
        @StringRes val description: Int? = null,
        val isOn: (GameOverlayLayout) -> Boolean,
        val set: (GameOverlayLayout, Boolean) -> GameOverlayLayout
    ) : OverlaySettingRow

    data class Choice(
        override val key: String,
        @StringRes override val label: Int,
        val options: List<Int>,
        val selected: (GameOverlayLayout) -> Int,
        val select: (GameOverlayLayout, Int) -> GameOverlayLayout
    ) : OverlaySettingRow

}

object OverlaySettingRows {
    val enabled = OverlaySettingRow.Toggle(
        key = "overlayEnabled",
        label = R.string.overlay_setting_enabled,
        isOn = { it.enabled },
        set = { layout, on -> layout.copy(enabled = on) }
    )
    private val detail = OverlaySettingRow.Choice(
        key = "overlayDetail",
        label = R.string.overlay_setting_detail,
        options = listOf(R.string.overlay_setting_detail_compact, R.string.overlay_setting_detail_expanded),
        selected = { it.detail.ordinal },
        select = { layout, index -> layout.copy(detail = OverlayDetail.entries[index]) }
    )
    private val style = OverlaySettingRow.Choice(
        key = "overlayStyle",
        label = R.string.overlay_setting_style,
        options = listOf(R.string.overlay_setting_style_pill, R.string.overlay_setting_style_chips),
        selected = { it.style.ordinal },
        select = { layout, index -> layout.copy(style = OverlayStyle.entries[index]) }
    )
    private val draggable = OverlaySettingRow.Toggle(
        key = "overlayDraggable",
        label = R.string.overlay_setting_draggable,
        isOn = { it.draggable },
        set = { layout, on -> layout.copy(draggable = on) }
    )

    private fun corner(group: OverlayGroup, key: String, @StringRes label: Int) = OverlaySettingRow.Choice(
        key = key,
        label = label,
        options = CORNERS.map { it.overlayCornerLabelRes },
        selected = { CORNERS.indexOf(it.placement(group).corner).coerceAtLeast(0) },
        select = { layout, index -> layout.withPlacement(group, layout.placement(group).atCorner(CORNERS[index])) }
    )

    private fun floating(group: OverlayGroup, key: String, @StringRes label: Int) = OverlaySettingRow.Toggle(
        key = key,
        label = label,
        isOn = { it.placement(group).floating },
        set = { layout, on -> layout.withPlacement(group, layout.placement(group).copy(floating = on)) }
    )

    private val statsCorner = corner(OverlayGroup.STATS, "overlayStatsCorner", R.string.overlay_setting_stats_corner)
    private val statsFloating = floating(OverlayGroup.STATS, "overlayStatsFloating", R.string.overlay_setting_stats_floating)
    private val performanceCorner =
        corner(OverlayGroup.PERFORMANCE, "overlayPerformanceCorner", R.string.overlay_setting_performance_corner)
    private val performanceFloating =
        floating(OverlayGroup.PERFORMANCE, "overlayPerformanceFloating", R.string.overlay_setting_performance_floating)

    private fun readout(
        key: String,
        @StringRes label: Int,
        @StringRes description: Int? = null,
        get: (GameOverlayLayout) -> Boolean,
        put: (GameOverlayLayout, Boolean) -> GameOverlayLayout
    ) = OverlaySettingRow.Toggle(key, label, description, get, put)

    private val battery = readout("overlayBattery", R.string.overlay_setting_battery,
        get = { it.showBattery }, put = { l, on -> l.copy(showBattery = on) })
    private val clock = readout("overlayClock", R.string.overlay_setting_clock,
        get = { it.showClock }, put = { l, on -> l.copy(showClock = on) })
    private val sessionTime = readout("overlaySessionTime", R.string.overlay_setting_session_time,
        get = { it.showSessionTime }, put = { l, on -> l.copy(showSessionTime = on) })
    private val lastSave = readout("overlayLastSave", R.string.overlay_setting_last_save,
        get = { it.showLastSave }, put = { l, on -> l.copy(showLastSave = on) })
    private fun fps(hasRoot: Boolean) = readout("overlayFps", R.string.overlay_setting_fps,
        description = R.string.overlay_setting_needs_root.takeUnless { hasRoot },
        get = { it.showFps }, put = { l, on -> l.copy(showFps = on) })
    private val cpuGpu = readout("overlayCpuGpu", R.string.overlay_setting_cpu_gpu,
        get = { it.showCpuGpu }, put = { l, on -> l.copy(showCpuGpu = on) })
    private val framePacing = readout("overlayFramePacing", R.string.overlay_setting_frame_pacing,
        get = { it.showFramePacing }, put = { l, on -> l.copy(showFramePacing = on) })

    /**
     * Every overlay setting row, in display order. Rows that tune the overlay appear only while it
     * is on, and performance rows only in expanded detail. [canDrag] false drops the drag row.
     * [hasRoot] false drops frame pacing and marks FPS.
     */
    fun visible(
        layout: GameOverlayLayout,
        canDrag: Boolean,
        hasRoot: Boolean
    ): List<OverlaySettingRow> = buildList {
        add(enabled)
        if (layout.enabled) {
            add(detail)
            add(style)
            if (canDrag) add(draggable)
            add(statsCorner)
            add(statsFloating)
            val expanded = layout.detail == OverlayDetail.EXPANDED
            if (expanded) {
                add(performanceCorner)
                add(performanceFloating)
            }
            add(battery)
            add(clock)
            add(sessionTime)
            add(lastSave)
            add(fps(hasRoot))
            if (expanded) {
                add(cpuGpu)
                if (hasRoot) add(framePacing)
            }
        }
    }
}
