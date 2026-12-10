package com.nendo.argosy.libretro.ui

import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.nendo.argosy.R
import com.nendo.argosy.libretro.speedrun.SpeedrunPhase
import com.nendo.argosy.libretro.speedrun.SpeedrunRunState
import com.nendo.argosy.ui.primitives.OverlayPanel
import com.nendo.argosy.ui.theme.ArgosyType
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.reducedMotion

private const val REFERENCE_PANEL_WIDTH = 280f
private const val COMPACT_PANEL_WIDTH = 200f

internal enum class SpeedrunTimerStep { Hero, ScreenTitle, SectionTitle }

internal fun speedrunTimerStep(panelWidth: Float): SpeedrunTimerStep = when {
    panelWidth >= REFERENCE_PANEL_WIDTH -> SpeedrunTimerStep.Hero
    panelWidth >= COMPACT_PANEL_WIDTH -> SpeedrunTimerStep.ScreenTitle
    else -> SpeedrunTimerStep.SectionTitle
}

private data class SpeedrunPanelType(
    val timer: TextStyle,
    val segmentName: TextStyle,
    val digits: TextStyle,
    val label: TextStyle
)

private fun speedrunPanelType(type: ArgosyType, panelWidth: Float): SpeedrunPanelType {
    val timerSize = when (speedrunTimerStep(panelWidth)) {
        SpeedrunTimerStep.Hero -> type.hero
        SpeedrunTimerStep.ScreenTitle -> type.screenTitle
        SpeedrunTimerStep.SectionTitle -> type.sectionTitle
    }
    val compact = panelWidth < REFERENCE_PANEL_WIDTH
    return SpeedrunPanelType(
        timer = type.fact.copy(
            fontSize = timerSize.fontSize,
            lineHeight = timerSize.lineHeight,
            fontWeight = FontWeight.Bold
        ),
        segmentName = if (compact) type.caption else type.body,
        digits = if (compact) {
            type.fact.copy(fontSize = type.caption.fontSize, lineHeight = type.caption.lineHeight)
        } else {
            type.fact
        },
        label = type.caption
    )
}

@Composable
fun SpeedrunPanel(
    state: SpeedrunRunState,
    modifier: Modifier = Modifier
) {
    @Suppress("ProduceStateDoesNotAssignValue")
    val elapsedMs by produceState(0L, state) {
        value = state.elapsedAt(SystemClock.elapsedRealtime())
        if (state.phase == SpeedrunPhase.RUNNING) {
            while (true) {
                withFrameMillis { value = state.elapsedAt(SystemClock.elapsedRealtime()) }
            }
        }
    }

    OverlayPanel(modifier = modifier.fillMaxHeight(), shape = RectangleShape) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val theme = LocalArgosyTheme.current
            val baseType = LocalArgosyType.current
            val panelWidth = maxWidth.value
            val type = remember(baseType, panelWidth) { speedrunPanelType(baseType, panelWidth) }
            val compact = panelWidth < REFERENCE_PANEL_WIDTH
            val listState = rememberLazyListState()
            val reduced = reducedMotion()

            LaunchedEffect(state.currentIndex) {
                if (state.phase == SpeedrunPhase.RUNNING) {
                    val target = (state.currentIndex - 2).coerceAtLeast(0)
                    if (reduced) listState.scrollToItem(target) else listState.animateScrollToItem(target)
                }
            }

            Column(modifier = Modifier.padding(if (compact) Dimens.spacingSm else Dimens.spacingMd)) {
                Text(
                    text = state.categoryName,
                    style = type.label,
                    color = theme.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = formatRunTime(elapsedMs),
                    style = type.timer,
                    color = when (state.phase) {
                        SpeedrunPhase.FINISHED -> theme.accentInk
                        SpeedrunPhase.PAUSED -> theme.textFaint
                        else -> theme.textPrimary
                    },
                    maxLines = 1,
                    softWrap = false
                )
                if (state.phase == SpeedrunPhase.PAUSED) {
                    Text(
                        text = stringResource(R.string.ingame_speedrun_paused),
                        style = type.label,
                        color = theme.textFaint
                    )
                }
                Spacer(modifier = Modifier.height(Dimens.spacingSm))
                LazyColumn(
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs),
                    modifier = Modifier.weight(1f)
                ) {
                    itemsIndexed(state.segments, key = { index, _ -> index }) { index, name ->
                        val timeMs = state.splitTimesMs.getOrNull(index)
                        val pbMs = state.comparisonSplitTimesMs.getOrNull(index)
                        val segmentDuration = timeMs?.let { t ->
                            val previous = if (index == 0) 0L else state.splitTimesMs.getOrNull(index - 1)
                            previous?.let { t - it }
                        }
                        val best = state.bestSegmentDurationsMs.getOrNull(index)
                        SegmentRow(
                            name = name,
                            timeMs = timeMs,
                            deltaMs = if (timeMs != null && pbMs != null) timeMs - pbMs else null,
                            isGold = segmentDuration != null && best != null && segmentDuration < best,
                            isCurrent = state.phase != SpeedrunPhase.IDLE &&
                                state.phase != SpeedrunPhase.FINISHED &&
                                index == state.currentIndex,
                            isSkipped = index < state.currentIndex && timeMs == null,
                            type = type
                        )
                    }
                }
                PanelFooter(state = state, type = type)
            }
        }
    }
}

@Composable
private fun SegmentRow(
    name: String,
    timeMs: Long?,
    deltaMs: Long?,
    isGold: Boolean,
    isCurrent: Boolean,
    isSkipped: Boolean,
    type: SpeedrunPanelType
) {
    val theme = LocalArgosyTheme.current
    val rowColor = when {
        isCurrent -> theme.accentInk
        timeMs != null -> theme.textPrimary
        isSkipped -> theme.textDisabled
        else -> theme.textSecondary
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        Text(
            text = name,
            style = type.segmentName,
            fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
            color = rowColor,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (deltaMs != null) {
            Text(
                text = formatDelta(deltaMs),
                style = type.digits,
                color = when {
                    isGold -> theme.statusWarning
                    deltaMs < 0 -> theme.statusGood
                    else -> theme.statusCritical
                },
                maxLines = 1
            )
        }
        Text(
            text = when {
                timeMs != null -> formatRunTime(timeMs)
                isSkipped -> "-"
                else -> ""
            },
            style = type.digits,
            color = rowColor,
            maxLines = 1
        )
    }
}

@Composable
private fun PanelFooter(state: SpeedrunRunState, type: SpeedrunPanelType) {
    Column(modifier = Modifier.padding(top = Dimens.spacingSm)) {
        state.pbTimeMs?.let {
            FooterRow(stringResource(R.string.ingame_speedrun_personal_best), formatRunTime(it), type)
        }
        state.sessionBestMs?.let {
            FooterRow(stringResource(R.string.ingame_speedrun_session_best), formatRunTime(it), type)
        }
        state.sumOfBestMs?.let {
            FooterRow(stringResource(R.string.ingame_speedrun_sum_of_best), formatRunTime(it), type)
        }
        if (state.attemptCount > 0) {
            Text(
                text = stringResource(R.string.ingame_speedrun_attempt, state.attemptCount),
                style = type.label,
                color = LocalArgosyTheme.current.textFaint
            )
        }
    }
}

@Composable
private fun FooterRow(label: String, value: String, type: SpeedrunPanelType) {
    val theme = LocalArgosyTheme.current
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = type.label,
            color = theme.textSecondary,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = type.digits,
            color = theme.textPrimary,
            maxLines = 1
        )
    }
}

private fun formatRunTime(ms: Long): String {
    val totalTenths = ms / 100
    val tenths = totalTenths % 10
    val totalSeconds = ms / 1000
    val seconds = totalSeconds % 60
    val minutes = (totalSeconds / 60) % 60
    val hours = totalSeconds / 3600
    return if (hours > 0) {
        "%d:%02d:%02d.%d".format(hours, minutes, seconds, tenths)
    } else {
        "%d:%02d.%d".format(minutes, seconds, tenths)
    }
}

private fun formatDelta(ms: Long): String {
    val sign = if (ms < 0) "−" else "+"
    val abs = kotlin.math.abs(ms)
    val totalSeconds = abs / 1000
    val tenths = (abs / 100) % 10
    val seconds = totalSeconds % 60
    val minutes = totalSeconds / 60
    return if (minutes > 0) {
        "%s%d:%02d.%d".format(sign, minutes, seconds, tenths)
    } else {
        "%s%d.%d".format(sign, seconds, tenths)
    }
}
